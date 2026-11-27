package com.hospitalar.android.ar

import android.app.Activity
import android.opengl.GLES20.*
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import android.graphics.Bitmap
import android.os.SystemClock
import android.util.Log
import com.google.ar.core.*
import com.hospitalar.android.BuildConfig
import com.google.ar.core.exceptions.NotYetAvailableException
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.sqrt

class ArScannerView(private val activity: Activity,
    private val onQr: (String) -> Unit, private val onStatus: (String) -> Unit
) : GLSurfaceView(activity), GLSurfaceView.Renderer {
    private val gl = GlScene()
    private val decoder = Executors.newSingleThreadExecutor()
    private val readerDelegate = lazy { CameraQrReader() }
    private val reader by readerDelegate
    private val busy = AtomicBoolean(false)
    private val generation = AtomicInteger(0)
    @Volatile private var closed = false
    private var session: Session? = null
    private var anchor: Anchor? = null
    private var targetLocalPose = Pose.IDENTITY
    private var displayedLocalPose = Pose.IDENTITY
    private val presence = MarkerPresence()
    private var lastRenderAt = 0L
    private var wasDrawn = false
    private var cameraRelativePose: Pose? = null
    private var cameraRelativeDisplayed: Pose? = null
    private var cameraRelativeAt = 0L
    private val cameraPoseFilter=StablePoseFilter()
    private val localPoseFilter=StablePoseFilter()
    private var lastRawMeasurement: PoseEstimate?=null
    private var lastStableMeasurement: PoseEstimate?=null
    private var noiseSamples=0
    private var rawMotion=0f
    private var filteredMotion=0f
    private var rawProjection: FloatArray? = null
    private var configuredTexture = 0
    private var configuredRotation = -1
    private var geometryDirty = true
    private var lastRenderMode = ""
    private val trackingRecovery=TrackingRecovery()
    private var widthPx = 1; private var heightPx = 1
    private var lastCapture = 0L
    private var selectedQr: String? = null
    private var referenceText: String? = null
    private var referencePoints: List<Point2> = emptyList()
    private var card: Bitmap? = null
    private var textureDirty = false
    @Volatile var qrSizeMeters = 0.10f
    private var lastStatus = ""
    private var readHint = ""
    private var readHintUntil = 0L
    private var lastImageAt = 0L

    init {
        setEGLContextClientVersion(2)
        preserveEGLContextOnPause = true
        setRenderer(this)
    }
    fun resumeSession(value: Session) {
        session = value
        configuredTexture = 0; geometryDirty = true
        lastImageAt = SystemClock.elapsedRealtime()
        value.resume()
        onResume()
    }
    fun pauseSession() {
        generation.incrementAndGet()
        onPause() // stop GL before pausing ARCore
        session?.pause()
    }
    fun reset() {
        generation.incrementAndGet()
        queueEvent {
            selectedQr = null; releaseAnchor(); presence.clear()
            cameraRelativePose=null; cameraRelativeDisplayed=null; cameraRelativeAt=0L
            clearPoseFilters()
            trackingRecovery.clear()
            readHint = ""; readHintUntil = 0L
            card?.recycle(); card = null; textureDirty = false
            status("Enfocá el QR de una cama")
        }
    }
    fun setCard(bitmap: Bitmap?) { queueEvent {
        card?.recycle(); card = bitmap; textureDirty = bitmap != null
    } }
    fun close() {
        closed = true; generation.incrementAndGet()
        decoder.execute { if (readerDelegate.isInitialized()) reader.close() }
        decoder.shutdown(); card?.recycle()
    }

    override fun onSurfaceCreated(unused: GL10?, config: EGLConfig?) {
        gl.initialize(); textureDirty = card != null
        configuredTexture = 0; geometryDirty = true
        glClearColor(0.035f,0.09f,0.13f,1f)
    }
    override fun onSurfaceChanged(unused: GL10?, width: Int, height: Int) {
        widthPx = width; heightPx = height; glViewport(0,0,width,height)
        geometryDirty = true
    }
    override fun onDrawFrame(unused: GL10?) {
        glClear(GL_COLOR_BUFFER_BIT or GL_DEPTH_BUFFER_BIT)
        val current = session ?: return
        try {
            @Suppress("DEPRECATION")
            val rotation=activity.windowManager.defaultDisplay.rotation
            if(geometryDirty || configuredRotation!=rotation) {
                current.setDisplayGeometry(rotation,widthPx,heightPx)
                configuredRotation=rotation; geometryDirty=false
            }
            if(configuredTexture!=gl.cameraTexture) {
                current.setCameraTextureName(gl.cameraTexture); configuredTexture=gl.cameraTexture
            }
            val frame = current.update()
            gl.camera(frame)
            // A QR can be decoded even before ARCore has initialized world tracking.
            capture(frame, current)
            val now = SystemClock.elapsedRealtime()
            val visible = presence.visible(now)
            if (!visible) status(if(SystemClock.elapsedRealtime()<readHintUntil) readHint
                else if (selectedQr == null) "Cámara lista. Acercá el QR completo y evitá reflejos" else "QR leído. Volvé a enfocarlo para ubicar la tarjeta")
            val target = anchor
            val worldTracked=frame.camera.trackingState==TrackingState.TRACKING && target?.trackingState==TrackingState.TRACKING
            val markerTracked=cameraRelativePose!=null && rawProjection!=null && now-cameraRelativeAt<1800
            val preferMarker=trackingRecovery.preferMarker(worldTracked,markerTracked,now)
            val drawCard = card != null && visible && (worldTracked || markerTracked)
            recordVisibility(drawCard,if(!visible) "QR outside grace period" else "no world or marker pose")
            if (drawCard) {
                status("QR localizado · mantené el código visible")
                if (textureDirty) { gl.upload(card!!); textureDirty = false }
                val alpha=PoseBlend.alpha(if(lastRenderAt==0L) 0.016f else (now-lastRenderAt)/1000f)
                val mvp=FloatArray(16)
                if(worldTracked && !preferMarker && target!=null) {
                    displayedLocalPose=blend(displayedLocalPose,targetLocalPose,alpha)
                    val model = FloatArray(16); target.pose.compose(displayedLocalPose).toMatrix(model,0)
                    val view = FloatArray(16); frame.camera.getViewMatrix(view,0)
                    val projection = FloatArray(16); frame.camera.getProjectionMatrix(projection,0,0.03f,20f)
                    val mv = FloatArray(16)
                    Matrix.multiplyMM(mv,0,view,0,model,0); Matrix.multiplyMM(mvp,0,projection,0,mv,0)
                    renderMode("world anchor")
                } else {
                    val marker=cameraRelativePose!!
                    cameraRelativeDisplayed=blend(cameraRelativeDisplayed ?: marker,marker,alpha)
                    val model=FloatArray(16); cameraRelativeDisplayed!!.toMatrix(model,0)
                    Matrix.multiplyMM(mvp,0,rawProjection!!,0,model,0)
                    renderMode("visual QR; ARCore ${frame.camera.trackingFailureReason}")
                }
                gl.card(mvp,qrSizeMeters)
            } else if(frame.camera.trackingState!=TrackingState.TRACKING) {
                status(if(SystemClock.elapsedRealtime()<readHintUntil) readHint
                    else "Buscando QR. Mové despacio el celular para ubicar la tarjeta")
            }
            lastRenderAt=now
        } catch (e: Exception) {
            Log.w("HospitalARCamera","Frame update failed: ${e.javaClass.simpleName}")
            status("No se pudo actualizar la cámara AR. Reabrí la app si persiste.")
        }
    }
    private fun capture(frame: Frame, current: Session) {
        val now = SystemClock.elapsedRealtime()
        if (now - lastCapture < 100 || !busy.compareAndSet(false,true)) return
        lastCapture = now
        val image = try { frame.acquireCameraImage() } catch (e: Exception) {
            busy.set(false)
            if(e !is NotYetAvailableException || now-lastImageAt>3000) {
                Log.w("HospitalARCamera","Camera image unavailable: ${e.javaClass.simpleName}")
                hint("La cámara no entrega imágenes para leer el QR. Cerrá y reabrí la app.")
            }
            return
        }
        val bytes: ByteArray
        val w = image.width; val h = image.height
        try {
            val plane = image.planes[0]
            bytes = LuminanceFrame.copy(plane.buffer,w,h,plane.rowStride,plane.pixelStride)
        } catch (e: Exception) {
            busy.set(false)
            Log.w("HospitalARCamera","Camera image copy failed: ${e.javaClass.simpleName}")
            hint("No se pudo leer la imagen de la cámara. Cerrá y reabrí la app.")
            return
        }
        finally { image.close() }
        lastImageAt=now
        var cameraWorld: FloatArray? = null
        var focal = floatArrayOf(0f,0f); var center = floatArrayOf(0f,0f)
        try {
            val intrinsics = frame.camera.imageIntrinsics
            focal = intrinsics.focalLength; center = intrinsics.principalPoint
            val mapped=FloatArray(6)
            frame.transformCoordinates2d(Coordinates2d.IMAGE_PIXELS,floatArrayOf(0f,0f,w.toFloat(),0f,0f,h.toFloat()),
                Coordinates2d.OPENGL_NORMALIZED_DEVICE_COORDINATES,mapped)
            rawProjection=CameraProjection.matrix(w,h,focal[0],focal[1],center[0],center[1],mapped)
            if(frame.camera.trackingState==TrackingState.TRACKING)
                cameraWorld = FloatArray(16).also { frame.camera.pose.toMatrix(it,0) }
        } catch (e: Exception) { Log.w("HospitalARCamera","Camera calibration unavailable: ${e.javaClass.simpleName}") }
        val capturedGeneration = generation.get()
        val size = qrSizeMeters.toDouble()
        val capturedProjection=rawProjection?.copyOf()
        decoder.execute {
            try {
                val qr = reader.decode(bytes,w,h) ?: return@execute
                if (!qr.text.matches(Regex("hospitalar://bed/[A-Za-z0-9_-]{1,128}"))) {
                    queueEvent { if(capturedGeneration==generation.get()) hint("QR leído, pero no pertenece a una cama de Hospital AR") }
                    return@execute
                }
                if (closed || capturedGeneration != generation.get()) return@execute
                // Notify the app before pose estimation: a positioning failure must never suppress the API query.
                queueEvent {
                    if (closed || capturedGeneration != generation.get()) return@queueEvent
                    if (selectedQr != qr.text) {
                        selectedQr = qr.text
                        releaseAnchor(); cameraRelativePose=null; cameraRelativeDisplayed=null; cameraRelativeAt=0L; presence.clear()
                        clearPoseFilters()
                        card?.recycle(); card = null; textureDirty = false
                        hint("QR leído · consultando la cama")
                        activity.runOnUiThread { if (!closed) onQr(qr.text) }
                    }
                    // A decoded QR still counts as visible when its four-point pose is momentarily noisy.
                    presence.observe(now)
                }
                val capturedWorld = cameraWorld
                if (qr.text != referenceText) {
                    referencePoints = QrDecoder.reference(qr.text); referenceText = qr.text
                }
                val cameraModel = QrGeometry.estimate(qr.reference ?: referencePoints,qr.points,
                    focal[0].toDouble(),focal[1].toDouble(),center[0].toDouble(),center[1].toDouble(),size)?.let {
                        if(capturedProjection!=null) CardOrientation.upright(it,capturedProjection) else it
                    }
                val world = if(capturedWorld!=null && cameraModel!=null)
                    FloatArray(16).also { Matrix.multiplyMM(it,0,capturedWorld,0,cameraModel,0) } else null
                if (closed || capturedGeneration != generation.get()) return@execute
                queueEvent {
                    if (closed || capturedGeneration != generation.get()) return@queueEvent
                    if(cameraModel!=null && SystemClock.elapsedRealtime()-now<700) {
                        val observedCamera=pose(cameraModel)
                        val consistent=cameraRelativePose?.let { consistentOrientation(observedCamera,it) } ?: observedCamera
                        val raw=PoseEstimate(consistent.translation,consistent.rotationQuaternion)
                        val distance=StablePoseFilter.length(raw.translation,floatArrayOf(0f,0f,0f))
                        val stable=cameraPoseFilter.update(raw,distance,now)
                        cameraRelativePose=Pose(stable.translation,stable.rotation)
                        measureNoise(raw,stable)
                        cameraRelativeAt=now
                    }
                    if (world != null && SystemClock.elapsedRealtime()-now < 500) {
                        val previousAnchor=anchor
                        val observed=pose(world)
                        if(previousAnchor==null || previousAnchor.trackingState==TrackingState.STOPPED) {
                            releaseAnchor()
                            anchor=try { current.createAnchor(observed) } catch (_: Exception) { null }
                            if(BuildConfig.DEBUG && anchor!=null) Log.d("HospitalARTracking","Created persistent QR anchor")
                        } else if(previousAnchor.trackingState==TrackingState.TRACKING) {
                            // Keep the ARCore anchor alive. Only adjust the card's local offset when the paper moves.
                            val consistent=consistentOrientation(observed,previousAnchor.pose.compose(targetLocalPose))
                            val local=previousAnchor.pose.inverse().compose(consistent)
                            val distance=sqrt(cameraModel!![12]*cameraModel[12]+cameraModel[13]*cameraModel[13]+cameraModel[14]*cameraModel[14])
                            val stable=localPoseFilter.update(PoseEstimate(local.translation,local.rotationQuaternion),distance,now)
                            targetLocalPose=Pose(stable.translation,stable.rotation)
                        }
                        if (anchor?.trackingState==TrackingState.TRACKING) {
                            hint("QR localizado · seguimiento activo")
                        } else status("Mové despacio el celular para recuperar el seguimiento")
                    } else hint("QR leído. Mantené el código completo visible para ubicar la tarjeta")
                }
            } catch (e: Exception) {
                Log.w("HospitalARCamera","QR processing failed: ${e.javaClass.simpleName}")
                if(!closed) queueEvent { if(capturedGeneration==generation.get()) hint("No se pudo procesar el QR. Acercate y evitá reflejos.") }
            }
            finally { busy.set(false) }
        }
    }
    private fun releaseAnchor() {
        anchor?.detach(); anchor=null
        localPoseFilter.clear()
        targetLocalPose=Pose.IDENTITY; displayedLocalPose=Pose.IDENTITY; lastRenderAt=0L
    }
    private fun clearPoseFilters() {
        cameraPoseFilter.clear(); localPoseFilter.clear()
        lastRawMeasurement=null; lastStableMeasurement=null; noiseSamples=0; rawMotion=0f; filteredMotion=0f
    }
    private fun measureNoise(raw: PoseEstimate,stable: PoseEstimate) {
        if(!BuildConfig.DEBUG) return
        val previousRaw=lastRawMeasurement; val previousStable=lastStableMeasurement
        if(previousRaw!=null && previousStable!=null) {
            rawMotion+=StablePoseFilter.length(raw.translation,previousRaw.translation)
            filteredMotion+=StablePoseFilter.length(stable.translation,previousStable.translation)
            noiseSamples++
            if(noiseSamples>=20) {
                Log.d("HospitalARTracking","Pose motion mm/update raw=${rawMotion*1000/noiseSamples}, filtered=${filteredMotion*1000/noiseSamples}")
                noiseSamples=0; rawMotion=0f; filteredMotion=0f
            }
        }
        lastRawMeasurement=raw; lastStableMeasurement=stable
    }
    private fun blend(from: Pose,to: Pose,alpha: Float)=Pose(
        PoseBlend.translation(from.translation,to.translation,alpha),
        PoseBlend.rotation(from.rotationQuaternion,to.rotationQuaternion,alpha))
    private fun renderMode(mode: String) {
        if(mode==lastRenderMode) return
        lastRenderMode=mode
        if(BuildConfig.DEBUG) Log.d("HospitalARTracking","Rendering: $mode")
    }
    private fun consistentOrientation(observed: Pose,previous: Pose): Pose {
        // Corner and finder detectors can report equivalent square axes rotated by a quarter turn.
        val candidates=arrayOf(floatArrayOf(0f,0f,0f,1f),floatArrayOf(0f,0f,0.70710677f,0.70710677f),
            floatArrayOf(0f,0f,1f,0f),floatArrayOf(0f,0f,-0.70710677f,0.70710677f))
        val reference=previous.rotationQuaternion
        return candidates.map { observed.compose(Pose.makeRotation(it)) }.maxBy { candidate ->
            val rotation=candidate.rotationQuaternion
            kotlin.math.abs(rotation.indices.sumOf { (rotation[it]*reference[it]).toDouble() })
        }
    }
    private fun recordVisibility(visible: Boolean,reason: String) {
        if(visible==wasDrawn) return
        wasDrawn=visible
        if(BuildConfig.DEBUG) Log.d("HospitalARTracking",if(visible) "Card visible" else "Card hidden: $reason")
    }
    private fun hint(message: String) {
        readHint=message; readHintUntil=SystemClock.elapsedRealtime()+2500
        // Internal observation updates must not replace the stable instruction while the card is visible.
        if(!wasDrawn) status(message)
    }
    private fun status(message: String) {
        if (message == lastStatus) return
        lastStatus = message
        activity.runOnUiThread { if (!closed) onStatus(message) }
    }
    private fun pose(m: FloatArray): Pose {
        // Stable matrix -> quaternion conversion, including rotations near 180 degrees.
        val q = FloatArray(4)
        val trace = m[0]+m[5]+m[10]
        if (trace > 0) {
            val s = sqrt(trace+1f)*2f
            q[3]=s/4f; q[0]=(m[6]-m[9])/s; q[1]=(m[8]-m[2])/s; q[2]=(m[1]-m[4])/s
        } else {
            val i = if (m[0]>m[5] && m[0]>m[10]) 0 else if (m[5]>m[10]) 1 else 2
            val j=(i+1)%3; val k=(i+2)%3
            val s=sqrt(1f+m[i*5]-m[j*5]-m[k*5])*2f
            q[i]=s/4f; q[j]=(m[j*4+i]+m[i*4+j])/s; q[k]=(m[k*4+i]+m[i*4+k])/s
            q[3]=(m[j*4+k]-m[k*4+j])/s
        }
        return Pose(floatArrayOf(m[12],m[13],m[14]),q)
    }
}

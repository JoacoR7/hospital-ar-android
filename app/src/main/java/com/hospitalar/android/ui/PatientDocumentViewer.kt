package com.hospitalar.android.ui

import android.app.Activity
import android.app.Dialog
import android.graphics.*
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.view.*
import android.widget.*
import com.hospitalar.android.BuildConfig
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.*

/** Internal read-only viewer; PDFs use a private temporary file that is deleted on close. */
class PatientDocumentViewer(private val activity: Activity) {
    private val worker=Executors.newSingleThreadExecutor()
    private val closed=AtomicBoolean(false)
    private val dialog=Dialog(activity)
    private var renderer: PdfRenderer?=null
    private var descriptor: ParcelFileDescriptor?=null
    private var temporary: File?=null
    private var pageIndex=0
    private var pageCount=1
    private var zoom=1f
    private var bitmap: Bitmap?=null
    private lateinit var image: ImageView
    private lateinit var counter: TextView
    private lateinit var previous: Button
    private lateinit var next: Button
    private lateinit var feedback: TextView
    private var request=0

    fun show(bytes: ByteArray,type: String,name: String) {
        val root=LinearLayout(activity).apply { orientation=LinearLayout.VERTICAL; setPadding(22,25,22,20); setBackgroundColor(Color.rgb(9,25,34)) }
        root.addView(text(name,19).apply { maxLines=2 })
        feedback=text("Abriendo archivo…",14); root.addView(feedback)
        val controls=LinearLayout(activity)
        previous=button("Anterior") { if(pageIndex>0) render(pageIndex-1) }
        next=button("Siguiente") { if(pageIndex+1<pageCount) render(pageIndex+1) }
        counter=text("",13).apply { gravity=Gravity.CENTER }
        controls.addView(previous); controls.addView(counter,LinearLayout.LayoutParams(0,-2,1f)); controls.addView(next)
        root.addView(controls)
        val zoomControls=LinearLayout(activity)
        zoomControls.addView(button("−") { zoom=(zoom-0.5f).coerceAtLeast(1f); resize() })
        zoomControls.addView(button("+") { zoom=(zoom+0.5f).coerceAtMost(3f); resize() })
        zoomControls.addView(button("Cerrar") { close() })
        root.addView(zoomControls)
        val content=LinearLayout(activity).apply { orientation=LinearLayout.VERTICAL }
        image=ImageView(activity).apply { adjustViewBounds=true; scaleType=ImageView.ScaleType.FIT_XY }
        content.addView(image)
        root.addView(ScrollView(activity).apply { addView(HorizontalScrollView(activity).apply { addView(content) }) },LinearLayout.LayoutParams(-1,0,1f))
        previous.isEnabled=false; next.isEnabled=false
        dialog.setContentView(root); dialog.setOnDismissListener { dispose() }; dialog.show()
        dialog.window?.setLayout(-1,-1)
        if(!BuildConfig.DEBUG) dialog.window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        worker.execute {
            try {
                when {
                    type=="application/pdf" -> {
                        temporary=File.createTempFile("patient-document-",".pdf",activity.cacheDir).apply { writeBytes(bytes) }
                        descriptor=ParcelFileDescriptor.open(temporary!!,ParcelFileDescriptor.MODE_READ_ONLY)
                        renderer=PdfRenderer(descriptor!!); pageCount=renderer!!.pageCount
                        activity.runOnUiThread { if(!closed.get()) render(0) }
                    }
                    type.startsWith("image/") -> {
                        val bounds=BitmapFactory.Options().apply { inJustDecodeBounds=true }
                        BitmapFactory.decodeByteArray(bytes,0,bytes.size,bounds)
                        val options=BitmapFactory.Options()
                        while(bounds.outWidth/options.inSampleSize.coerceAtLeast(1)>1800 || bounds.outHeight/options.inSampleSize.coerceAtLeast(1)>2400)
                            options.inSampleSize=options.inSampleSize.coerceAtLeast(1)*2
                        val decoded=BitmapFactory.decodeByteArray(bytes,0,bytes.size,options) ?: error("La imagen no es válida.")
                        activity.runOnUiThread { if(!closed.get()) { bitmap=decoded; image.setImageBitmap(decoded); resize(); feedback.text="Imagen del paciente"; counter.text="" } }
                    }
                    type=="text/plain" -> activity.runOnUiThread { if(!closed.get()) {
                        content.addView(text(String(bytes,Charsets.UTF_8),16).apply { setTextIsSelectable(true) }); feedback.text="Documento de texto"
                    } }
                    else -> error("Este formato no se puede visualizar.")
                }
            } catch(e: Exception) { failure(e) }
        }
    }
    private fun render(index: Int) {
        if(closed.get()) return
        val current=++request
        previous.isEnabled=false; next.isEnabled=false; feedback.text="Abriendo página…"
        worker.execute {
            try {
                val pdf=renderer ?: return@execute
                val rendered=pdf.openPage(index).use { page ->
                    val scale=min(1600f/page.width,2400f/page.height)
                    Bitmap.createBitmap(max(1,(page.width*scale).toInt()),max(1,(page.height*scale).toInt()),Bitmap.Config.ARGB_8888).also {
                        it.eraseColor(Color.WHITE); page.render(it,null,null,PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    }
                }
                activity.runOnUiThread { if(!closed.get() && current==request) {
                    pageIndex=index; bitmap=rendered; image.setImageBitmap(rendered); resize()
                    counter.text="${index+1} / $pageCount"; feedback.text="Usá + para ampliar y desplazate para leer."
                    previous.isEnabled=index>0; next.isEnabled=index+1<pageCount
                } }
            } catch(e: Exception) { failure(e) }
        }
    }
    private fun resize() {
        val b=bitmap ?: return
        val width=((activity.resources.displayMetrics.widthPixels-44)*zoom).toInt()
        image.layoutParams=LinearLayout.LayoutParams(width,(width.toFloat()*b.height/b.width).toInt())
    }
    private fun failure(e: Exception) { activity.runOnUiThread { if(!closed.get()) feedback.text=e.message ?: "No se pudo abrir el archivo." } }
    fun close() { if(dialog.isShowing) dialog.dismiss() else dispose() }
    private fun dispose() {
        if(!closed.compareAndSet(false,true)) return
        worker.execute { runCatching { renderer?.close() }; runCatching { descriptor?.close() }; temporary?.delete() }; worker.shutdown()
        if(::image.isInitialized) image.setImageDrawable(null)
        bitmap=null
    }
    private fun text(value: String,size: Int)=TextView(activity).apply { text=value; textSize=size.toFloat(); setTextColor(Color.WHITE); setPadding(0,8,0,8) }
    private fun button(value: String,action: ()->Unit)=Button(activity).apply { text=value; textSize=12f; isAllCaps=false; setOnClickListener { action() } }
}

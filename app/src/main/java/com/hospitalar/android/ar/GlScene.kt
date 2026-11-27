package com.hospitalar.android.ar

import android.graphics.Bitmap
import android.opengl.GLES11Ext
import android.opengl.GLES20.*
import android.opengl.GLUtils
import com.google.ar.core.Coordinates2d
import com.google.ar.core.Frame
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer

/** Camera and a textured world-space quad. All methods run on the GL thread. */
class GlScene {
    var cameraTexture = 0; private set
    private var cardTexture = 0
    private var cameraProgram = 0
    private var cardProgram = 0
    private val screen = buffer(floatArrayOf(-1f,-1f, 1f,-1f, -1f,1f, 1f,1f))
    private val cameraUv = buffer(FloatArray(8))
    private val cardUv = buffer(floatArrayOf(0f,1f, 1f,1f, 0f,0f, 1f,0f))
    private var quad = buffer(FloatArray(12))

    fun initialize() {
        cameraTexture = texture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES)
        cardTexture = texture(GL_TEXTURE_2D)
        cameraProgram = program("attribute vec2 aPosition; attribute vec2 aUv; varying vec2 vUv; void main(){gl_Position=vec4(aPosition,0.,1.);vUv=aUv;}",
            "#extension GL_OES_EGL_image_external : require\nprecision mediump float; uniform samplerExternalOES uTexture; varying vec2 vUv; void main(){gl_FragColor=texture2D(uTexture,vUv);}")
        cardProgram = program("attribute vec3 aPosition; attribute vec2 aUv; uniform mat4 uMvp; varying vec2 vUv; void main(){gl_Position=uMvp*vec4(aPosition,1.);vUv=aUv;}",
            "precision mediump float; uniform sampler2D uTexture; varying vec2 vUv; void main(){gl_FragColor=texture2D(uTexture,vUv);}")
    }
    fun upload(bitmap: Bitmap) {
        glBindTexture(GL_TEXTURE_2D, cardTexture)
        GLUtils.texImage2D(GL_TEXTURE_2D, 0, bitmap, 0)
    }
    fun camera(frame: Frame) {
        if (frame.timestamp == 0L) return
        screen.position(0); cameraUv.position(0)
        frame.transformCoordinates2d(Coordinates2d.OPENGL_NORMALIZED_DEVICE_COORDINATES, screen,
            Coordinates2d.TEXTURE_NORMALIZED, cameraUv)
        glDisable(GL_DEPTH_TEST)
        draw(cameraProgram, screen, 2, cameraUv, GLES11Ext.GL_TEXTURE_EXTERNAL_OES, cameraTexture)
    }
    fun card(mvp: FloatArray, qrSize: Float) {
        // A physical 24 x 20cm card for a 10cm QR. Its bottom stays above the printed code.
        val halfWidth = qrSize * 1.2f
        val bottom = qrSize * 0.65f
        val top = bottom + qrSize * 2f
        quad = buffer(floatArrayOf(-halfWidth,bottom,0.02f, halfWidth,bottom,0.02f,
            -halfWidth,top,0.02f, halfWidth,top,0.02f))
        glUseProgram(cardProgram)
        glUniformMatrix4fv(glGetUniformLocation(cardProgram,"uMvp"), 1, false, mvp, 0)
        glEnable(GL_BLEND); glBlendFunc(GL_ONE, GL_ONE_MINUS_SRC_ALPHA)
        draw(cardProgram, quad, 3, cardUv, GL_TEXTURE_2D, cardTexture)
        glDisable(GL_BLEND)
    }
    private fun draw(program: Int, vertices: FloatBuffer, components: Int, uv: FloatBuffer, target: Int, texture: Int) {
        glUseProgram(program)
        vertices.position(0); uv.position(0)
        val pos = glGetAttribLocation(program,"aPosition"); val tex = glGetAttribLocation(program,"aUv")
        glEnableVertexAttribArray(pos); glEnableVertexAttribArray(tex)
        glVertexAttribPointer(pos, components, GL_FLOAT, false, 0, vertices)
        glVertexAttribPointer(tex, 2, GL_FLOAT, false, 0, uv)
        glActiveTexture(GL_TEXTURE0); glBindTexture(target, texture)
        glUniform1i(glGetUniformLocation(program,"uTexture"), 0)
        glDrawArrays(GL_TRIANGLE_STRIP, 0, 4)
        glDisableVertexAttribArray(pos); glDisableVertexAttribArray(tex)
    }
    private fun texture(target: Int): Int {
        val textures = IntArray(1); glGenTextures(1,textures,0); glBindTexture(target,textures[0])
        glTexParameteri(target,GL_TEXTURE_MIN_FILTER,GL_LINEAR); glTexParameteri(target,GL_TEXTURE_MAG_FILTER,GL_LINEAR)
        glTexParameteri(target,GL_TEXTURE_WRAP_S,GL_CLAMP_TO_EDGE); glTexParameteri(target,GL_TEXTURE_WRAP_T,GL_CLAMP_TO_EDGE)
        return textures[0]
    }
    private fun program(v: String, f: String): Int {
        fun shader(type: Int, source: String): Int {
            val shader = glCreateShader(type); glShaderSource(shader,source); glCompileShader(shader)
            val status = IntArray(1); glGetShaderiv(shader,GL_COMPILE_STATUS,status,0)
            check(status[0] != 0) { "No se pudo compilar el renderizador." }; return shader
        }
        val vertex = shader(GL_VERTEX_SHADER,v); val fragment = shader(GL_FRAGMENT_SHADER,f)
        val p = glCreateProgram(); glAttachShader(p,vertex); glAttachShader(p,fragment); glLinkProgram(p)
        val status = IntArray(1); glGetProgramiv(p,GL_LINK_STATUS,status,0)
        glDeleteShader(vertex); glDeleteShader(fragment)
        check(status[0] != 0) { "No se pudo iniciar el renderizador." }; return p
    }
    companion object {
        fun buffer(values: FloatArray): FloatBuffer = ByteBuffer.allocateDirect(values.size*4)
            .order(ByteOrder.nativeOrder()).asFloatBuffer().apply { put(values); position(0) }
    }
}

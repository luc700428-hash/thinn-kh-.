@file:Suppress("ALL")
package android.opengl
import kotlin.jvm.JvmName

open class EGL14() {
    companion object {
        const val EGL_ALPHA_SIZE: Int = 12321
        const val EGL_BAD_NATIVE_WINDOW: Int = 12299
        const val EGL_BAD_SURFACE: Int = 12301
        const val EGL_BLUE_SIZE: Int = 12322
        const val EGL_CONTEXT_CLIENT_VERSION: Int = 12440
        const val EGL_CONTEXT_LOST: Int = 12302
        const val EGL_DEFAULT_DISPLAY: Int = 0
        const val EGL_DEPTH_SIZE: Int = 12325
        const val EGL_GREEN_SIZE: Int = 12323
        const val EGL_HEIGHT: Int = 12374
        const val EGL_NONE: Int = 12344
        const val EGL_PBUFFER_BIT: Int = 1
        const val EGL_RED_SIZE: Int = 12324
        const val EGL_RENDERABLE_TYPE: Int = 12352
        const val EGL_SURFACE_TYPE: Int = 12339
        const val EGL_WIDTH: Int = 12375
        const val EGL_WINDOW_BIT: Int = 4
        fun eglChooseConfig(a0: android.opengl.EGLDisplay?, a1: IntArray?, a2: Int, a3: Array<android.opengl.EGLConfig?>?, a4: Int, a5: Int, a6: IntArray?, a7: Int): Boolean = false
        fun eglCreateContext(a0: android.opengl.EGLDisplay?, a1: android.opengl.EGLConfig?, a2: android.opengl.EGLContext?, a3: IntArray?, a4: Int): android.opengl.EGLContext = android.opengl.EGLContext()
        fun eglCreatePbufferSurface(a0: android.opengl.EGLDisplay?, a1: android.opengl.EGLConfig?, a2: IntArray?, a3: Int): android.opengl.EGLSurface = android.opengl.EGLSurface()
        fun eglCreateWindowSurface(a0: android.opengl.EGLDisplay?, a1: android.opengl.EGLConfig?, a2: Any?, a3: IntArray?, a4: Int): android.opengl.EGLSurface = android.opengl.EGLSurface()
        fun eglDestroyContext(a0: android.opengl.EGLDisplay?, a1: android.opengl.EGLContext?): Boolean = false
        fun eglDestroySurface(a0: android.opengl.EGLDisplay?, a1: android.opengl.EGLSurface?): Boolean = false
        fun eglGetDisplay(a0: Int): android.opengl.EGLDisplay = android.opengl.EGLDisplay()
        fun eglGetError(): Int = 0
        fun eglInitialize(a0: android.opengl.EGLDisplay?, a1: IntArray?, a2: Int, a3: IntArray?, a4: Int): Boolean = false
        fun eglMakeCurrent(a0: android.opengl.EGLDisplay?, a1: android.opengl.EGLSurface?, a2: android.opengl.EGLSurface?, a3: android.opengl.EGLContext?): Boolean = false
        fun eglReleaseThread(): Boolean = false
        fun eglSwapBuffers(a0: android.opengl.EGLDisplay?, a1: android.opengl.EGLSurface?): Boolean = false
        val EGL_NO_CONTEXT: android.opengl.EGLContext by lazy { android.opengl.EGLContext() }
        val EGL_NO_SURFACE: android.opengl.EGLSurface by lazy { android.opengl.EGLSurface() }
    }
}

open class EGLConfig() {
}

open class EGLContext() {
}

open class EGLDisplay() {
}

open class EGLExt() {
    companion object {
        const val EGL_OPENGL_ES3_BIT_KHR: Int = 64
    }
}

open class EGLSurface() {
}

open class GLES20() {
    companion object {
        const val GL_ARRAY_BUFFER: Int = 34962
        const val GL_BACK: Int = 1029
        const val GL_BLEND: Int = 3042
        const val GL_BYTE: Int = 5120
        const val GL_CLAMP_TO_EDGE: Int = 33071
        const val GL_COLOR_ATTACHMENT0: Int = 36064
        const val GL_COLOR_BUFFER_BIT: Int = 16384
        const val GL_COMPILE_STATUS: Int = 35713
        const val GL_CULL_FACE: Int = 2884
        const val GL_DEPTH_ATTACHMENT: Int = 36096
        const val GL_DEPTH_BUFFER_BIT: Int = 256
        const val GL_DEPTH_COMPONENT: Int = 6402
        const val GL_DEPTH_TEST: Int = 2929
        const val GL_ELEMENT_ARRAY_BUFFER: Int = 34963
        const val GL_EXTENSIONS: Int = 7939
        const val GL_FLOAT: Int = 5126
        const val GL_FRAGMENT_SHADER: Int = 35632
        const val GL_FRAMEBUFFER: Int = 36160
        const val GL_FRAMEBUFFER_COMPLETE: Int = 36053
        const val GL_FRONT: Int = 1028
        const val GL_LEQUAL: Int = 515
        const val GL_LINEAR: Int = 9729
        const val GL_LINEAR_MIPMAP_LINEAR: Int = 9987
        const val GL_LINK_STATUS: Int = 35714
        const val GL_NEAREST: Int = 9728
        const val GL_NONE: Int = 0
        const val GL_ONE: Int = 1
        const val GL_ONE_MINUS_SRC_ALPHA: Int = 771
        const val GL_POLYGON_OFFSET_FILL: Int = 32823
        const val GL_RENDERBUFFER: Int = 36161
        const val GL_RENDERER: Int = 7937
        const val GL_REPEAT: Int = 10497
        const val GL_RGBA: Int = 6408
        const val GL_SAMPLES: Int = 32937
        const val GL_SRC_ALPHA: Int = 770
        const val GL_STATIC_DRAW: Int = 35044
        const val GL_STREAM_DRAW: Int = 35040
        const val GL_TEXTURE0: Int = 33984
        const val GL_TEXTURE_2D: Int = 3553
        const val GL_TEXTURE_MAG_FILTER: Int = 10240
        const val GL_TEXTURE_MIN_FILTER: Int = 10241
        const val GL_TEXTURE_WRAP_S: Int = 10242
        const val GL_TEXTURE_WRAP_T: Int = 10243
        const val GL_TRIANGLES: Int = 4
        const val GL_UNPACK_ALIGNMENT: Int = 3317
        const val GL_UNSIGNED_BYTE: Int = 5121
        const val GL_UNSIGNED_INT: Int = 5125
        const val GL_UNSIGNED_SHORT: Int = 5123
        const val GL_VERTEX_SHADER: Int = 35633
        const val GL_ZERO: Int = 0
        fun glActiveTexture(a0: Int) {}
        fun glAttachShader(a0: Int, a1: Int) {}
        fun glBindBuffer(a0: Int, a1: Int) {}
        fun glBindFramebuffer(a0: Int, a1: Int) {}
        fun glBindRenderbuffer(a0: Int, a1: Int) {}
        fun glBindTexture(a0: Int, a1: Int) {}
        fun glBlendFunc(a0: Int, a1: Int) {}
        fun glBlendFuncSeparate(a0: Int, a1: Int, a2: Int, a3: Int) {}
        fun glBufferData(a0: Int, a1: Int, a2: java.nio.Buffer?, a3: Int) {}
        fun glCheckFramebufferStatus(a0: Int): Int = 0
        fun glClear(a0: Int) {}
        fun glClearColor(a0: Float, a1: Float, a2: Float, a3: Float) {}
        fun glClearDepthf(a0: Float) {}
        fun glCompileShader(a0: Int) {}
        fun glCreateProgram(): Int = 0
        fun glCreateShader(a0: Int): Int = 0
        fun glCullFace(a0: Int) {}
        fun glDeleteBuffers(a0: Int, a1: IntArray?, a2: Int) {}
        fun glDeleteFramebuffers(a0: Int, a1: IntArray?, a2: Int) {}
        fun glDeleteProgram(a0: Int) {}
        fun glDeleteRenderbuffers(a0: Int, a1: IntArray?, a2: Int) {}
        fun glDeleteShader(a0: Int) {}
        fun glDeleteTextures(a0: Int, a1: IntArray?, a2: Int) {}
        fun glDepthFunc(a0: Int) {}
        fun glDepthMask(a0: Boolean) {}
        fun glDisable(a0: Int) {}
        fun glDrawArrays(a0: Int, a1: Int, a2: Int) {}
        fun glDrawElements(a0: Int, a1: Int, a2: Int, a3: Int) {}
        fun glEnable(a0: Int) {}
        fun glEnableVertexAttribArray(a0: Int) {}
        fun glFramebufferRenderbuffer(a0: Int, a1: Int, a2: Int, a3: Int) {}
        fun glFramebufferTexture2D(a0: Int, a1: Int, a2: Int, a3: Int, a4: Int) {}
        fun glGenBuffers(a0: Int, a1: IntArray?, a2: Int) {}
        fun glGenFramebuffers(a0: Int, a1: IntArray?, a2: Int) {}
        fun glGenRenderbuffers(a0: Int, a1: IntArray?, a2: Int) {}
        fun glGenTextures(a0: Int, a1: IntArray?, a2: Int) {}
        fun glGenerateMipmap(a0: Int) {}
        fun glGetError(): Int = 0
        fun glGetProgramInfoLog(a0: Int): String = ""
        fun glGetProgramiv(a0: Int, a1: Int, a2: IntArray?, a3: Int) {}
        fun glGetShaderInfoLog(a0: Int): String = ""
        fun glGetShaderiv(a0: Int, a1: Int, a2: IntArray?, a3: Int) {}
        fun glGetString(a0: Int): String = ""
        fun glGetUniformLocation(a0: Int, a1: String?): Int = 0
        fun glLinkProgram(a0: Int) {}
        fun glPixelStorei(a0: Int, a1: Int) {}
        fun glPolygonOffset(a0: Float, a1: Float) {}
        fun glReadPixels(a0: Int, a1: Int, a2: Int, a3: Int, a4: Int, a5: Int, a6: java.nio.Buffer?) {}
        fun glShaderSource(a0: Int, a1: String?) {}
        fun glTexImage2D(a0: Int, a1: Int, a2: Int, a3: Int, a4: Int, a5: Int, a6: Int, a7: Int, a8: java.nio.Buffer?) {}
        fun glTexParameteri(a0: Int, a1: Int, a2: Int) {}
        fun glTexSubImage2D(a0: Int, a1: Int, a2: Int, a3: Int, a4: Int, a5: Int, a6: Int, a7: Int, a8: java.nio.Buffer?) {}
        fun glUniform1f(a0: Int, a1: Float) {}
        fun glUniform1i(a0: Int, a1: Int) {}
        fun glUniform2f(a0: Int, a1: Float, a2: Float) {}
        fun glUniform3f(a0: Int, a1: Float, a2: Float, a3: Float) {}
        fun glUniform4f(a0: Int, a1: Float, a2: Float, a3: Float, a4: Float) {}
        fun glUniform4fv(a0: Int, a1: Int, a2: FloatArray?, a3: Int) {}
        fun glUniformMatrix4fv(a0: Int, a1: Int, a2: Boolean, a3: FloatArray?, a4: Int) {}
        fun glUseProgram(a0: Int) {}
        fun glVertexAttribPointer(a0: Int, a1: Int, a2: Int, a3: Boolean, a4: Int, a5: Int) {}
        fun glViewport(a0: Int, a1: Int, a2: Int, a3: Int) {}
    }
}

open class GLES30() {
    companion object {
        const val GL_ARRAY_BUFFER: Int = 34962
        const val GL_BACK: Int = 1029
        const val GL_BLEND: Int = 3042
        const val GL_BYTE: Int = 5120
        const val GL_CLAMP_TO_EDGE: Int = 33071
        const val GL_COLOR_ATTACHMENT0: Int = 36064
        const val GL_COLOR_BUFFER_BIT: Int = 16384
        const val GL_COMPILE_STATUS: Int = 35713
        const val GL_CULL_FACE: Int = 2884
        const val GL_DEPTH_ATTACHMENT: Int = 36096
        const val GL_DEPTH_BUFFER_BIT: Int = 256
        const val GL_DEPTH_COMPONENT: Int = 6402
        const val GL_DEPTH_TEST: Int = 2929
        const val GL_ELEMENT_ARRAY_BUFFER: Int = 34963
        const val GL_EXTENSIONS: Int = 7939
        const val GL_FLOAT: Int = 5126
        const val GL_FRAGMENT_SHADER: Int = 35632
        const val GL_FRAMEBUFFER: Int = 36160
        const val GL_FRAMEBUFFER_COMPLETE: Int = 36053
        const val GL_FRONT: Int = 1028
        const val GL_LEQUAL: Int = 515
        const val GL_LINEAR: Int = 9729
        const val GL_LINEAR_MIPMAP_LINEAR: Int = 9987
        const val GL_LINK_STATUS: Int = 35714
        const val GL_NEAREST: Int = 9728
        const val GL_NONE: Int = 0
        const val GL_ONE: Int = 1
        const val GL_ONE_MINUS_SRC_ALPHA: Int = 771
        const val GL_POLYGON_OFFSET_FILL: Int = 32823
        const val GL_RENDERBUFFER: Int = 36161
        const val GL_RENDERER: Int = 7937
        const val GL_REPEAT: Int = 10497
        const val GL_RGBA: Int = 6408
        const val GL_SAMPLES: Int = 32937
        const val GL_SRC_ALPHA: Int = 770
        const val GL_STATIC_DRAW: Int = 35044
        const val GL_STREAM_DRAW: Int = 35040
        const val GL_TEXTURE0: Int = 33984
        const val GL_TEXTURE_2D: Int = 3553
        const val GL_TEXTURE_MAG_FILTER: Int = 10240
        const val GL_TEXTURE_MIN_FILTER: Int = 10241
        const val GL_TEXTURE_WRAP_S: Int = 10242
        const val GL_TEXTURE_WRAP_T: Int = 10243
        const val GL_TRIANGLES: Int = 4
        const val GL_UNPACK_ALIGNMENT: Int = 3317
        const val GL_UNSIGNED_BYTE: Int = 5121
        const val GL_UNSIGNED_INT: Int = 5125
        const val GL_UNSIGNED_SHORT: Int = 5123
        const val GL_VERTEX_SHADER: Int = 35633
        const val GL_ZERO: Int = 0
        fun glActiveTexture(a0: Int) {}
        fun glAttachShader(a0: Int, a1: Int) {}
        fun glBindBuffer(a0: Int, a1: Int) {}
        fun glBindFramebuffer(a0: Int, a1: Int) {}
        fun glBindRenderbuffer(a0: Int, a1: Int) {}
        fun glBindTexture(a0: Int, a1: Int) {}
        fun glBlendFunc(a0: Int, a1: Int) {}
        fun glBlendFuncSeparate(a0: Int, a1: Int, a2: Int, a3: Int) {}
        fun glBufferData(a0: Int, a1: Int, a2: java.nio.Buffer?, a3: Int) {}
        fun glCheckFramebufferStatus(a0: Int): Int = 0
        fun glClear(a0: Int) {}
        fun glClearColor(a0: Float, a1: Float, a2: Float, a3: Float) {}
        fun glClearDepthf(a0: Float) {}
        fun glCompileShader(a0: Int) {}
        fun glCreateProgram(): Int = 0
        fun glCreateShader(a0: Int): Int = 0
        fun glCullFace(a0: Int) {}
        fun glDeleteBuffers(a0: Int, a1: IntArray?, a2: Int) {}
        fun glDeleteFramebuffers(a0: Int, a1: IntArray?, a2: Int) {}
        fun glDeleteProgram(a0: Int) {}
        fun glDeleteRenderbuffers(a0: Int, a1: IntArray?, a2: Int) {}
        fun glDeleteShader(a0: Int) {}
        fun glDeleteTextures(a0: Int, a1: IntArray?, a2: Int) {}
        fun glDepthFunc(a0: Int) {}
        fun glDepthMask(a0: Boolean) {}
        fun glDisable(a0: Int) {}
        fun glDrawArrays(a0: Int, a1: Int, a2: Int) {}
        fun glDrawElements(a0: Int, a1: Int, a2: Int, a3: Int) {}
        fun glEnable(a0: Int) {}
        fun glEnableVertexAttribArray(a0: Int) {}
        fun glFramebufferRenderbuffer(a0: Int, a1: Int, a2: Int, a3: Int) {}
        fun glFramebufferTexture2D(a0: Int, a1: Int, a2: Int, a3: Int, a4: Int) {}
        fun glGenBuffers(a0: Int, a1: IntArray?, a2: Int) {}
        fun glGenFramebuffers(a0: Int, a1: IntArray?, a2: Int) {}
        fun glGenRenderbuffers(a0: Int, a1: IntArray?, a2: Int) {}
        fun glGenTextures(a0: Int, a1: IntArray?, a2: Int) {}
        fun glGenerateMipmap(a0: Int) {}
        fun glGetError(): Int = 0
        fun glGetProgramInfoLog(a0: Int): String = ""
        fun glGetProgramiv(a0: Int, a1: Int, a2: IntArray?, a3: Int) {}
        fun glGetShaderInfoLog(a0: Int): String = ""
        fun glGetShaderiv(a0: Int, a1: Int, a2: IntArray?, a3: Int) {}
        fun glGetString(a0: Int): String = ""
        fun glGetUniformLocation(a0: Int, a1: String?): Int = 0
        fun glLinkProgram(a0: Int) {}
        fun glPixelStorei(a0: Int, a1: Int) {}
        fun glPolygonOffset(a0: Float, a1: Float) {}
        fun glReadPixels(a0: Int, a1: Int, a2: Int, a3: Int, a4: Int, a5: Int, a6: java.nio.Buffer?) {}
        fun glShaderSource(a0: Int, a1: String?) {}
        fun glTexImage2D(a0: Int, a1: Int, a2: Int, a3: Int, a4: Int, a5: Int, a6: Int, a7: Int, a8: java.nio.Buffer?) {}
        fun glTexParameteri(a0: Int, a1: Int, a2: Int) {}
        fun glTexSubImage2D(a0: Int, a1: Int, a2: Int, a3: Int, a4: Int, a5: Int, a6: Int, a7: Int, a8: java.nio.Buffer?) {}
        fun glUniform1f(a0: Int, a1: Float) {}
        fun glUniform1i(a0: Int, a1: Int) {}
        fun glUniform2f(a0: Int, a1: Float, a2: Float) {}
        fun glUniform3f(a0: Int, a1: Float, a2: Float, a3: Float) {}
        fun glUniform4f(a0: Int, a1: Float, a2: Float, a3: Float, a4: Float) {}
        fun glUniform4fv(a0: Int, a1: Int, a2: FloatArray?, a3: Int) {}
        fun glUniformMatrix4fv(a0: Int, a1: Int, a2: Boolean, a3: FloatArray?, a4: Int) {}
        fun glUseProgram(a0: Int) {}
        fun glVertexAttribPointer(a0: Int, a1: Int, a2: Int, a3: Boolean, a4: Int, a5: Int) {}
        fun glViewport(a0: Int, a1: Int, a2: Int, a3: Int) {}
    
        const val GL_COMPARE_REF_TO_TEXTURE: Int = 34894
        const val GL_DEPTH_COMPONENT24: Int = 33190
        const val GL_DRAW_FRAMEBUFFER: Int = 36009
        const val GL_HALF_FLOAT: Int = 5131
        const val GL_R8: Int = 33321
        const val GL_READ_FRAMEBUFFER: Int = 36008
        const val GL_RED: Int = 6403
        const val GL_RGBA16F: Int = 34842
        const val GL_RGBA8: Int = 32856
        const val GL_TEXTURE_COMPARE_FUNC: Int = 34893
        const val GL_TEXTURE_COMPARE_MODE: Int = 34892
        fun glBindVertexArray(a0: Int) {}
        fun glBlitFramebuffer(a0: Int, a1: Int, a2: Int, a3: Int, a4: Int, a5: Int, a6: Int, a7: Int, a8: Int, a9: Int) {}
        fun glDeleteVertexArrays(a0: Int, a1: IntArray?, a2: Int) {}
        fun glDrawBuffers(a0: Int, a1: IntArray?, a2: Int) {}
        fun glDrawElementsInstanced(a0: Int, a1: Int, a2: Int, a3: Int, a4: Int) {}
        fun glGenVertexArrays(a0: Int, a1: IntArray?, a2: Int) {}
        fun glGetInternalformativ(a0: Int, a1: Int, a2: Int, a3: Int, a4: IntArray?, a5: Int) {}
        fun glInvalidateFramebuffer(a0: Int, a1: Int, a2: IntArray?, a3: Int) {}
        fun glReadBuffer(a0: Int) {}
        fun glRenderbufferStorageMultisample(a0: Int, a1: Int, a2: Int, a3: Int, a4: Int) {}
        fun glVertexAttribDivisor(a0: Int, a1: Int) {}
    }
}

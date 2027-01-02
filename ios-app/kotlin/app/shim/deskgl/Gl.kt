@file:Suppress("ALL")
package android.opengl
import android.graphics.SurfaceTexture
import org.lwjgl.egl.EGL as E
import org.lwjgl.egl.EGL14 as F
import org.lwjgl.opengles.GLES30 as G

/** The 3D worlds painted for real on this machine (Mesa's software chip will do), the same way as shim/ios/Gl.kt: into a sheet of memory, read back as a picture. */
class EGLDisplay internal constructor(internal val d: Long); class EGLConfig internal constructor(internal val c: Long); class EGLContext internal constructor(internal val c: Long) { internal val own = HashSet<Long>() }
class EGLSurface internal constructor(internal val t: SurfaceTexture?, internal var w: Int, internal var h: Int) { internal var fb = 0; internal var col = 0; internal var dep = 0 }
object EGLExt { const val EGL_OPENGL_ES3_BIT_KHR = 64; fun eglPresentationTimeANDROID(d: EGLDisplay?, s: EGLSurface?, t: Long) = true }
private val now = ThreadLocal<EGLSurface?>()
private fun at(b: java.nio.Buffer?): Long = if (b == null) 0L else org.lwjgl.system.MemoryUtil.memAddress(b as java.nio.ByteBuffer)
object EGL14 { const val EGL_ALPHA_SIZE = 12321; const val EGL_BAD_NATIVE_WINDOW = 12299; const val EGL_BAD_SURFACE = 12301; const val EGL_BLUE_SIZE = 12322; const val EGL_CONTEXT_CLIENT_VERSION = 12440; const val EGL_CONTEXT_LOST = 12302; const val EGL_DEFAULT_DISPLAY = 0; const val EGL_DEPTH_SIZE = 12325; const val EGL_GREEN_SIZE = 12323; const val EGL_HEIGHT = 12374; const val EGL_NONE = 12344; const val EGL_PBUFFER_BIT = 1; const val EGL_RED_SIZE = 12324; const val EGL_RENDERABLE_TYPE = 12352; const val EGL_SURFACE_TYPE = 12339; const val EGL_WIDTH = 12375; const val EGL_WINDOW_BIT = 4; const val EGL_SAMPLES = 12337; const val EGL_SAMPLE_BUFFERS = 12338; const val EGL_SUCCESS = 12288; const val EGL_STENCIL_SIZE = 12326
    val EGL_NO_CONTEXT: EGLContext? = null; val EGL_NO_SURFACE: EGLSurface? = null; val EGL_NO_DISPLAY: EGLDisplay? = null
    private val one: EGLDisplay by lazy { val d = F.eglGetDisplay(0L); check(F.eglInitialize(d, IntArray(1), IntArray(1))) { "no egl" }; E.createDisplayCapabilities(d); F.eglBindAPI(0x30A0); EGLDisplay(d) }
    fun eglGetDisplay(i: Int): EGLDisplay = one; fun eglInitialize(d: EGLDisplay?, a: IntArray, i: Int, b: IntArray, j: Int) = true
    fun eglChooseConfig(d: EGLDisplay?, a: IntArray, o: Int, c: Array<EGLConfig?>, p: Int, n: Int, k: IntArray, q: Int): Boolean { val s = org.lwjgl.BufferUtils.createPointerBuffer(1); val m = IntArray(1); F.eglChooseConfig(d!!.d, intArrayOf(EGL_RENDERABLE_TYPE, 64, EGL_SURFACE_TYPE, EGL_PBUFFER_BIT, EGL_NONE), s, m); c[p] = EGLConfig(s[0]); k[q] = m[0]; return m[0] > 0 }
    fun eglCreateContext(d: EGLDisplay?, c: EGLConfig?, s: EGLContext?, a: IntArray, o: Int): EGLContext? { F.eglBindAPI(0x30A0); return F.eglCreateContext(d!!.d, c!!.c, 0L, intArrayOf(EGL_CONTEXT_CLIENT_VERSION, 3, EGL_NONE)).takeIf { it != 0L }?.let { EGLContext(it) } }
    fun eglCreatePbufferSurface(d: EGLDisplay?, c: EGLConfig?, a: IntArray, o: Int): EGLSurface? { var w = 1; var h = 1; var i = o; while (i + 1 < a.size && a[i] != EGL_NONE) { if (a[i] == EGL_WIDTH) w = a[i + 1]; if (a[i] == EGL_HEIGHT) h = a[i + 1]; i += 2 }; return EGLSurface(null, w, h) }
    fun eglCreateWindowSurface(d: EGLDisplay?, c: EGLConfig?, t: Any?, a: IntArray, o: Int): EGLSurface? = (t as? SurfaceTexture)?.let { EGLSurface(it, it.w, it.h) }
    fun eglMakeCurrent(d: EGLDisplay?, a: EGLSurface?, b: EGLSurface?, c: EGLContext?): Boolean { if (c == null) { F.eglMakeCurrent(one.d, 0L, 0L, 0L); now.set(null); return true }; if (F.eglGetCurrentContext() != c.c) { if (!F.eglMakeCurrent(one.d, 0L, 0L, c.c)) return false; org.lwjgl.opengles.GLES.createCapabilities() }; now.set(a); if (a != null) { sheet(a); G.glBindFramebuffer(0x8D40, a.fb) }; return true }
    private fun sheet(s: EGLSurface) { s.t?.let { if (it.w > 0 && (it.w != s.w || it.h != s.h)) { drop(s); s.w = it.w; s.h = it.h } }; if (s.fb != 0) return; s.fb = G.glGenFramebuffers(); G.glBindFramebuffer(0x8D40, s.fb); s.col = G.glGenRenderbuffers(); G.glBindRenderbuffer(0x8D41, s.col); G.glRenderbufferStorage(0x8D41, GLES30.GL_RGBA8, s.w, s.h); G.glFramebufferRenderbuffer(0x8D40, GLES30.GL_COLOR_ATTACHMENT0, 0x8D41, s.col); s.dep = G.glGenRenderbuffers(); G.glBindRenderbuffer(0x8D41, s.dep); G.glRenderbufferStorage(0x8D41, GLES30.GL_DEPTH_COMPONENT24, s.w, s.h); G.glFramebufferRenderbuffer(0x8D40, GLES30.GL_DEPTH_ATTACHMENT, 0x8D41, s.dep); G.glViewport(0, 0, s.w, s.h) }
    private fun drop(s: EGLSurface) { if (s.fb == 0) return; G.glDeleteFramebuffers(s.fb); G.glDeleteRenderbuffers(s.col); G.glDeleteRenderbuffers(s.dep); s.fb = 0 }
    /** How many pictures came out, and on which thread: on the one that paints the page it would hold that up. */ @Volatile var made = 0; @Volatile var painter = ""
    fun eglSwapBuffers(d: EGLDisplay?, s: EGLSurface?): Boolean { val t = s?.t ?: return true; val b = org.lwjgl.BufferUtils.createByteBuffer(s.w * s.h * 4); G.glBindFramebuffer(0x8CA8, s.fb); G.glPixelStorei(0x0D05, 4); G.glReadPixels(0, 0, s.w, s.h, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, b); val a = ByteArray(s.w * s.h * 4); b.get(a); t.show(org.jetbrains.skia.Image.makeRaster(org.jetbrains.skia.ImageInfo(s.w, s.h, org.jetbrains.skia.ColorType.RGBA_8888, org.jetbrains.skia.ColorAlphaType.PREMUL), a, s.w * 4), true); made++; painter = Thread.currentThread().name; t.waitTurn(); return true }
    fun eglGetError() = EGL_SUCCESS; fun eglDestroySurface(d: EGLDisplay?, s: EGLSurface?): Boolean { if (s != null) { if (F.eglGetCurrentContext() != 0L) drop(s); if (now.get() === s) now.set(null) }; return true }; fun eglDestroyContext(d: EGLDisplay?, c: EGLContext?) = true; fun eglReleaseThread(): Boolean { F.eglMakeCurrent(one.d, 0L, 0L, 0L); return true }; fun eglTerminate(d: EGLDisplay?) = true; fun eglSwapInterval(d: EGLDisplay?, i: Int) = true; fun eglQuerySurface(d: EGLDisplay?, s: EGLSurface?, k: Int, o: IntArray, i: Int): Boolean { o[i] = if (k == EGL_WIDTH) s?.w ?: 0 else s?.h ?: 0; return true } }
typealias GLES20 = GLES30
object GLES30 { const val GL_ARRAY_BUFFER = 34962; const val GL_BACK = 1029; const val GL_BLEND = 3042; const val GL_BYTE = 5120; const val GL_CLAMP_TO_EDGE = 33071; const val GL_COLOR_ATTACHMENT0 = 36064; const val GL_COLOR_BUFFER_BIT = 16384; const val GL_COMPARE_REF_TO_TEXTURE = 34894; const val GL_COMPILE_STATUS = 35713; const val GL_CULL_FACE = 2884; const val GL_DEPTH_ATTACHMENT = 36096; const val GL_DEPTH_BUFFER_BIT = 256; const val GL_DEPTH_COMPONENT24 = 33190; const val GL_DEPTH_COMPONENT = 6402; const val GL_DEPTH_TEST = 2929; const val GL_DRAW_FRAMEBUFFER = 36009; const val GL_ELEMENT_ARRAY_BUFFER = 34963; const val GL_EXTENSIONS = 7939; const val GL_FLOAT = 5126; const val GL_FRAGMENT_SHADER = 35632; const val GL_FRAMEBUFFER = 36160; const val GL_FRAMEBUFFER_COMPLETE = 36053; const val GL_FRONT = 1028; const val GL_HALF_FLOAT = 5131; const val GL_LEQUAL = 515; const val GL_LINEAR = 9729; const val GL_LINEAR_MIPMAP_LINEAR = 9987; const val GL_LINK_STATUS = 35714; const val GL_NEAREST = 9728; const val GL_NONE = 0; const val GL_ONE = 1; const val GL_ONE_MINUS_SRC_ALPHA = 771; const val GL_POLYGON_OFFSET_FILL = 32823; const val GL_R8 = 33321; const val GL_READ_FRAMEBUFFER = 36008; const val GL_RED = 6403; const val GL_RENDERBUFFER = 36161; const val GL_RENDERER = 7937; const val GL_REPEAT = 10497; const val GL_RGBA16F = 34842; const val GL_RGBA8 = 32856; const val GL_RGBA = 6408; const val GL_SAMPLES = 32937; const val GL_SRC_ALPHA = 770; const val GL_STATIC_DRAW = 35044; const val GL_STREAM_DRAW = 35040; const val GL_TEXTURE0 = 33984; const val GL_TEXTURE_2D = 3553; const val GL_TEXTURE_COMPARE_FUNC = 34893; const val GL_TEXTURE_COMPARE_MODE = 34892; const val GL_TEXTURE_MAG_FILTER = 10240; const val GL_TEXTURE_MIN_FILTER = 10241; const val GL_TEXTURE_WRAP_S = 10242; const val GL_TEXTURE_WRAP_T = 10243; const val GL_TRIANGLES = 4; const val GL_UNPACK_ALIGNMENT = 3317; const val GL_UNSIGNED_BYTE = 5121; const val GL_UNSIGNED_INT = 5125; const val GL_UNSIGNED_SHORT = 5123; const val GL_VERTEX_SHADER = 35633; const val GL_ZERO = 0
    fun glActiveTexture(a: Int) = G.glActiveTexture(a)
    fun glAttachShader(a: Int, b: Int) = G.glAttachShader(a, b)
    fun glBindBuffer(a: Int, b: Int) = G.glBindBuffer(a, b)
    fun glBindRenderbuffer(a: Int, b: Int) = G.glBindRenderbuffer(a, b)
    fun glBindTexture(a: Int, b: Int) = G.glBindTexture(a, b)
    fun glBindVertexArray(a: Int) = G.glBindVertexArray(a)
    fun glBlendFunc(a: Int, b: Int) = G.glBlendFunc(a, b)
    fun glBlendFuncSeparate(a: Int, b: Int, c: Int, d: Int) = G.glBlendFuncSeparate(a, b, c, d)
    fun glBlitFramebuffer(a: Int, b: Int, c: Int, d: Int, e: Int, f: Int, g: Int, h: Int, i: Int, j: Int) = G.glBlitFramebuffer(a, b, c, d, e, f, g, h, i, j)
    fun glCheckFramebufferStatus(a: Int) = G.glCheckFramebufferStatus(a)
    fun glClear(a: Int) = G.glClear(a)
    fun glClearColor(a: Float, b: Float, c: Float, d: Float) = G.glClearColor(a, b, c, d)
    fun glClearDepthf(a: Float) = G.glClearDepthf(a)
    fun glCompileShader(a: Int) = G.glCompileShader(a)
    fun glCreateProgram() = G.glCreateProgram()
    fun glCreateShader(a: Int) = G.glCreateShader(a)
    fun glCullFace(a: Int) = G.glCullFace(a)
    fun glDeleteProgram(a: Int) = G.glDeleteProgram(a)
    fun glDeleteShader(a: Int) = G.glDeleteShader(a)
    fun glDepthFunc(a: Int) = G.glDepthFunc(a)
    fun glDepthMask(a: Boolean) = G.glDepthMask(a)
    fun glDisable(a: Int) = G.glDisable(a)
    fun glDrawArrays(a: Int, b: Int, c: Int) = G.glDrawArrays(a, b, c)
    fun glEnable(a: Int) = G.glEnable(a)
    fun glEnableVertexAttribArray(a: Int) = G.glEnableVertexAttribArray(a)
    fun glFramebufferRenderbuffer(a: Int, b: Int, c: Int, d: Int) = G.glFramebufferRenderbuffer(a, b, c, d)
    fun glFramebufferTexture2D(a: Int, b: Int, c: Int, d: Int, e: Int) = G.glFramebufferTexture2D(a, b, c, d, e)
    fun glGenerateMipmap(a: Int) = G.glGenerateMipmap(a)
    fun glGetError() = G.glGetError()
    fun glGetUniformLocation(a: Int, b: String) = G.glGetUniformLocation(a, b)
    fun glLinkProgram(a: Int) = G.glLinkProgram(a)
    fun glPixelStorei(a: Int, b: Int) = G.glPixelStorei(a, b)
    fun glPolygonOffset(a: Float, b: Float) = G.glPolygonOffset(a, b)
    fun glReadBuffer(a: Int) = G.glReadBuffer(a)
    fun glRenderbufferStorageMultisample(a: Int, b: Int, c: Int, d: Int, e: Int) = G.glRenderbufferStorageMultisample(a, b, c, d, e)
    fun glShaderSource(a: Int, b: String) = G.glShaderSource(a, b)
    fun glTexParameteri(a: Int, b: Int, c: Int) = G.glTexParameteri(a, b, c)
    fun glUniform1f(a: Int, b: Float) = G.glUniform1f(a, b)
    fun glUniform1i(a: Int, b: Int) = G.glUniform1i(a, b)
    fun glUniform2f(a: Int, b: Float, c: Float) = G.glUniform2f(a, b, c)
    fun glUniform3f(a: Int, b: Float, c: Float, d: Float) = G.glUniform3f(a, b, c, d)
    fun glUniform4f(a: Int, b: Float, c: Float, d: Float, e: Float) = G.glUniform4f(a, b, c, d, e)
    fun glUseProgram(a: Int) = G.glUseProgram(a)
    fun glVertexAttribDivisor(a: Int, b: Int) = G.glVertexAttribDivisor(a, b)
    fun glViewport(a: Int, b: Int, c: Int, d: Int) = G.glViewport(a, b, c, d)
    fun glGenBuffers(n: Int, a: IntArray, o: Int) { for (i in 0 until n) a[o + i] = G.glGenBuffers() }
    fun glDeleteBuffers(n: Int, a: IntArray, o: Int) { for (i in 0 until n) G.glDeleteBuffers(a[o + i]) }
    fun glGenFramebuffers(n: Int, a: IntArray, o: Int) { for (i in 0 until n) a[o + i] = G.glGenFramebuffers() }
    fun glDeleteFramebuffers(n: Int, a: IntArray, o: Int) { for (i in 0 until n) G.glDeleteFramebuffers(a[o + i]) }
    fun glGenRenderbuffers(n: Int, a: IntArray, o: Int) { for (i in 0 until n) a[o + i] = G.glGenRenderbuffers() }
    fun glDeleteRenderbuffers(n: Int, a: IntArray, o: Int) { for (i in 0 until n) G.glDeleteRenderbuffers(a[o + i]) }
    fun glGenTextures(n: Int, a: IntArray, o: Int) { for (i in 0 until n) a[o + i] = G.glGenTextures() }
    fun glDeleteTextures(n: Int, a: IntArray, o: Int) { for (i in 0 until n) G.glDeleteTextures(a[o + i]) }
    fun glGenVertexArrays(n: Int, a: IntArray, o: Int) { for (i in 0 until n) a[o + i] = G.glGenVertexArrays() }
    fun glDeleteVertexArrays(n: Int, a: IntArray, o: Int) { for (i in 0 until n) G.glDeleteVertexArrays(a[o + i]) }
    fun glBindFramebuffer(t: Int, f: Int) = G.glBindFramebuffer(t, if (f == 0) now.get()?.fb ?: 0 else f)
    fun glBufferData(t: Int, n: Int, b: java.nio.Buffer?, u: Int) = G.nglBufferData(t, n.toLong(), at(b), u)
    fun glDrawBuffers(n: Int, a: IntArray, o: Int) = G.glDrawBuffers(a.copyOfRange(o, o + n))
    fun glInvalidateFramebuffer(t: Int, n: Int, a: IntArray, o: Int) = G.glInvalidateFramebuffer(t, a.copyOfRange(o, o + n))
    fun glDrawElements(m: Int, n: Int, t: Int, o: Int) = G.nglDrawElements(m, n, t, o.toLong())
    fun glDrawElementsInstanced(m: Int, n: Int, t: Int, o: Int, k: Int) = G.nglDrawElementsInstanced(m, n, t, o.toLong(), k)
    fun glGetInternalformativ(t: Int, f: Int, k: Int, n: Int, a: IntArray, o: Int) { a[o] = G.glGetInternalformati(t, f, k) }
    fun glGetProgramInfoLog(p: Int): String = G.glGetProgramInfoLog(p)
    fun glGetShaderInfoLog(p: Int): String = G.glGetShaderInfoLog(p)
    fun glGetProgramiv(p: Int, k: Int, a: IntArray, o: Int) { a[o] = G.glGetProgrami(p, k) }
    fun glGetShaderiv(p: Int, k: Int, a: IntArray, o: Int) { a[o] = G.glGetShaderi(p, k) }
    fun glGetString(k: Int): String? = G.glGetString(k)
    fun glReadPixels(x: Int, y: Int, w: Int, h: Int, f: Int, k: Int, p: java.nio.Buffer?) = G.nglReadPixels(x, y, w, h, f, k, at(p))
    fun glTexImage2D(t: Int, l: Int, i: Int, w: Int, h: Int, b: Int, f: Int, y: Int, p: java.nio.Buffer?) = G.nglTexImage2D(t, l, i, w, h, b, f, y, at(p))
    fun glTexSubImage2D(t: Int, l: Int, x: Int, y: Int, w: Int, h: Int, f: Int, k: Int, p: java.nio.Buffer?) = G.nglTexSubImage2D(t, l, x, y, w, h, f, k, at(p))
    fun glUniform4fv(l: Int, n: Int, a: FloatArray, o: Int) = G.glUniform4fv(l, a.copyOfRange(o, o + n * 4))
    fun glUniformMatrix4fv(l: Int, n: Int, t: Boolean, a: FloatArray, o: Int) = G.glUniformMatrix4fv(l, t, a.copyOfRange(o, o + n * 16))
    fun glVertexAttribPointer(i: Int, n: Int, t: Int, z: Boolean, s: Int, o: Int) = G.nglVertexAttribPointer(i, n, t, z, s, o.toLong())
}

@file:Suppress("ALL")
@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class, kotlinx.cinterop.BetaInteropApi::class)
package android.opengl
import android.graphics.SurfaceTexture
import kotlinx.cinterop.*
import platform.EAGL.*
import platform.gles3.*

class EGLDisplay; class EGLConfig; class EGLContext internal constructor(internal val c: EAGLContext?)
/** What a world is painted on: a sheet of the graphics chip, read back as a picture for the page when it is done. */
class EGLSurface internal constructor(internal val t: SurfaceTexture?, internal var w: Int, internal var h: Int) { internal var fb = 0u; internal var col = 0u; internal var dep = 0u; internal val pb = UIntArray(2); internal var turn = 0; internal var n = 0; internal var bytes = 0 }
object EGLExt { const val EGL_OPENGL_ES3_BIT_KHR = 64; fun eglPresentationTimeANDROID(d: EGLDisplay?, s: EGLSurface?, t: Long) = true }
object EGL14 { const val EGL_ALPHA_SIZE = 12321; const val EGL_BAD_NATIVE_WINDOW = 12299; const val EGL_BAD_SURFACE = 12301; const val EGL_BLUE_SIZE = 12322; const val EGL_CONTEXT_CLIENT_VERSION = 12440; const val EGL_CONTEXT_LOST = 12302; const val EGL_DEFAULT_DISPLAY = 0; const val EGL_DEPTH_SIZE = 12325; const val EGL_GREEN_SIZE = 12323; const val EGL_HEIGHT = 12374; const val EGL_NONE = 12344; const val EGL_PBUFFER_BIT = 1; const val EGL_RED_SIZE = 12324; const val EGL_RENDERABLE_TYPE = 12352; const val EGL_SURFACE_TYPE = 12339; const val EGL_WIDTH = 12375; const val EGL_WINDOW_BIT = 4; const val EGL_SAMPLES = 12337; const val EGL_SAMPLE_BUFFERS = 12338; const val EGL_SUCCESS = 12288; const val EGL_STENCIL_SIZE = 12326
    val EGL_NO_CONTEXT: EGLContext? = null; val EGL_NO_SURFACE: EGLSurface? = null; val EGL_NO_DISPLAY: EGLDisplay? = null; fun eglGetDisplay(i: Int): EGLDisplay = EGLDisplay(); fun eglInitialize(d: EGLDisplay?, a: IntArray, i: Int, b: IntArray, j: Int) = true; fun eglChooseConfig(d: EGLDisplay?, a: IntArray, o: Int, c: Array<EGLConfig?>, p: Int, n: Int, k: IntArray, q: Int): Boolean { c[p] = EGLConfig(); k[q] = 1; return true }; fun eglCreateContext(d: EGLDisplay?, c: EGLConfig?, s: EGLContext?, a: IntArray, o: Int): EGLContext? = EAGLContext(kEAGLRenderingAPIOpenGLES3).let { EGLContext(it) }; fun eglCreatePbufferSurface(d: EGLDisplay?, c: EGLConfig?, a: IntArray, o: Int): EGLSurface? { var w = 1; var h = 1; var i = o; while (i + 1 < a.size && a[i] != EGL_NONE) { if (a[i] == EGL_WIDTH) w = a[i + 1]; if (a[i] == EGL_HEIGHT) h = a[i + 1]; i += 2 }; return EGLSurface(null, w, h) }; fun eglCreateWindowSurface(d: EGLDisplay?, c: EGLConfig?, t: Any?, a: IntArray, o: Int): EGLSurface? = (t as? SurfaceTexture)?.let { EGLSurface(it, it.w, it.h) }
    fun eglMakeCurrent(d: EGLDisplay?, a: EGLSurface?, b: EGLSurface?, c: EGLContext?): Boolean { if (c?.c == null) { EAGLContext.setCurrentContext(null); now = null; return true }; if (EAGLContext.currentContext() !== c.c) EAGLContext.setCurrentContext(c.c); now = a; if (a != null) { sheet(a); glBindFramebuffer(GL_FRAMEBUFFER.convert(), a.fb) }; return true }
    private fun sheet(s: EGLSurface) { s.t?.let { if (it.w > 0 && (it.w != s.w || it.h != s.h)) { drop(s); s.w = it.w; s.h = it.h } }; if (s.fb != 0u) return; memScoped { val v = alloc<UIntVar>(); glGenFramebuffers(1, v.ptr); s.fb = v.value; glBindFramebuffer(GL_FRAMEBUFFER.convert(), s.fb); glGenRenderbuffers(1, v.ptr); s.col = v.value; glBindRenderbuffer(GL_RENDERBUFFER.convert(), s.col); glRenderbufferStorage(GL_RENDERBUFFER.convert(), GL_RGBA8.convert(), s.w, s.h); glFramebufferRenderbuffer(GL_FRAMEBUFFER.convert(), GL_COLOR_ATTACHMENT0.convert(), GL_RENDERBUFFER.convert(), s.col); glGenRenderbuffers(1, v.ptr); s.dep = v.value; glBindRenderbuffer(GL_RENDERBUFFER.convert(), s.dep); glRenderbufferStorage(GL_RENDERBUFFER.convert(), GL_DEPTH_COMPONENT24.convert(), s.w, s.h); glFramebufferRenderbuffer(GL_FRAMEBUFFER.convert(), GL_DEPTH_ATTACHMENT.convert(), GL_RENDERBUFFER.convert(), s.dep)
        s.bytes = s.w * s.h * 4; if (s.t != null) for (i in 0..1) { glGenBuffers(1, v.ptr); s.pb[i] = v.value; glBindBuffer(GL_PIXEL_PACK_BUFFER.convert(), s.pb[i]); glBufferData(GL_PIXEL_PACK_BUFFER.convert(), s.bytes.convert(), null, GL_STREAM_READ.convert()) }; glBindBuffer(GL_PIXEL_PACK_BUFFER.convert(), 0u); s.n = 0; s.turn = 0; glViewport(0, 0, s.w, s.h) } }
    private fun drop(s: EGLSurface) { if (s.fb == 0u) return; memScoped { val v = alloc<UIntVar>(); v.value = s.fb; glDeleteFramebuffers(1, v.ptr); v.value = s.col; glDeleteRenderbuffers(1, v.ptr); v.value = s.dep; glDeleteRenderbuffers(1, v.ptr); for (i in 0..1) if (s.pb[i] != 0u) { v.value = s.pb[i]; glDeleteBuffers(1, v.ptr); s.pb[i] = 0u } }; s.fb = 0u }
    /** The picture is fetched one turn later, so that the chip is never waited for. */
    fun eglSwapBuffers(d: EGLDisplay?, s: EGLSurface?): Boolean { val t = s?.t ?: return true; memScoped { val old = alloc<IntVar>(); glGetIntegerv(GL_READ_FRAMEBUFFER_BINDING.convert(), old.ptr); glBindFramebuffer(GL_READ_FRAMEBUFFER.convert(), s.fb); glReadBuffer(GL_COLOR_ATTACHMENT0.convert()); glPixelStorei(GL_PACK_ALIGNMENT.convert(), 4); glBindBuffer(GL_PIXEL_PACK_BUFFER.convert(), s.pb[s.turn]); glReadPixels(0, 0, s.w, s.h, GL_RGBA.convert(), GL_UNSIGNED_BYTE.convert(), null); val o = 1 - s.turn; if (s.n > 0) { glBindBuffer(GL_PIXEL_PACK_BUFFER.convert(), s.pb[o]); val p = glMapBufferRange(GL_PIXEL_PACK_BUFFER.convert(), 0, s.bytes.convert(), GL_MAP_READ_BIT.convert()); if (p != null) { val a = org.jetbrains.skia.Data.makeUninitialized(s.bytes); platform.posix.memcpy(interpretCPointer<ByteVar>(a.writableData()), p, s.bytes.convert()); glUnmapBuffer(GL_PIXEL_PACK_BUFFER.convert()); val im = org.jetbrains.skia.Image.makeRaster(org.jetbrains.skia.ImageInfo(s.w, s.h, org.jetbrains.skia.ColorType.RGBA_8888, org.jetbrains.skia.ColorAlphaType.PREMUL), a, s.w * 4); a.close(); t.show(im, true) } }; glBindBuffer(GL_PIXEL_PACK_BUFFER.convert(), 0u); glBindFramebuffer(GL_READ_FRAMEBUFFER.convert(), old.value.convert()); s.turn = o; s.n++; glFlush() }; t.waitTurn(); return true }
    fun eglGetError() = EGL_SUCCESS; fun eglDestroySurface(d: EGLDisplay?, s: EGLSurface?): Boolean { if (s != null) { if (EAGLContext.currentContext() != null) drop(s); if (now === s) now = null }; return true }; fun eglDestroyContext(d: EGLDisplay?, c: EGLContext?) = true; fun eglReleaseThread(): Boolean { EAGLContext.setCurrentContext(null); return true }; fun eglTerminate(d: EGLDisplay?) = true; fun eglSwapInterval(d: EGLDisplay?, i: Int) = true; fun eglQuerySurface(d: EGLDisplay?, s: EGLSurface?, k: Int, o: IntArray, i: Int): Boolean { o[i] = if (k == EGL_WIDTH) s?.w ?: 0 else s?.h ?: 0; return true } }
@kotlin.native.concurrent.ThreadLocal private var now: EGLSurface? = null
private inline fun <R> java.nio.Buffer?.at(f: (COpaquePointer?) -> R): R = if (this == null) f(null) else bytes.usePinned { f(it.addressOf((at0 + position() * step).coerceAtMost(bytes.size - 1))) }
private inline fun many(n: Int, a: IntArray, o: Int, f: (CPointer<UIntVar>) -> Unit) = memScoped { val p = allocArray<UIntVar>(n); for (i in 0 until n) p[i] = a[o + i].toUInt(); f(p); for (i in 0 until n) a[o + i] = p[i].toInt() }
typealias GLES20 = GLES30
object GLES30 { const val GL_ARRAY_BUFFER = 34962; const val GL_BACK = 1029; const val GL_BLEND = 3042; const val GL_BYTE = 5120; const val GL_CLAMP_TO_EDGE = 33071; const val GL_COLOR_ATTACHMENT0 = 36064; const val GL_COLOR_BUFFER_BIT = 16384; const val GL_COMPARE_REF_TO_TEXTURE = 34894; const val GL_COMPILE_STATUS = 35713; const val GL_CULL_FACE = 2884; const val GL_DEPTH_ATTACHMENT = 36096; const val GL_DEPTH_BUFFER_BIT = 256; const val GL_DEPTH_COMPONENT24 = 33190; const val GL_DEPTH_COMPONENT = 6402; const val GL_DEPTH_TEST = 2929; const val GL_DRAW_FRAMEBUFFER = 36009; const val GL_ELEMENT_ARRAY_BUFFER = 34963; const val GL_EXTENSIONS = 7939; const val GL_FLOAT = 5126; const val GL_FRAGMENT_SHADER = 35632; const val GL_FRAMEBUFFER = 36160; const val GL_FRAMEBUFFER_COMPLETE = 36053; const val GL_FRONT = 1028; const val GL_HALF_FLOAT = 5131; const val GL_LEQUAL = 515; const val GL_LINEAR = 9729; const val GL_LINEAR_MIPMAP_LINEAR = 9987; const val GL_LINK_STATUS = 35714; const val GL_NEAREST = 9728; const val GL_NONE = 0; const val GL_ONE = 1; const val GL_ONE_MINUS_SRC_ALPHA = 771; const val GL_POLYGON_OFFSET_FILL = 32823; const val GL_R8 = 33321; const val GL_READ_FRAMEBUFFER = 36008; const val GL_RED = 6403; const val GL_RENDERBUFFER = 36161; const val GL_RENDERER = 7937; const val GL_REPEAT = 10497; const val GL_RGBA16F = 34842; const val GL_RGBA8 = 32856; const val GL_RGBA = 6408; const val GL_SAMPLES = 32937; const val GL_SRC_ALPHA = 770; const val GL_STATIC_DRAW = 35044; const val GL_STREAM_DRAW = 35040; const val GL_TEXTURE0 = 33984; const val GL_TEXTURE_2D = 3553; const val GL_TEXTURE_COMPARE_FUNC = 34893; const val GL_TEXTURE_COMPARE_MODE = 34892; const val GL_TEXTURE_MAG_FILTER = 10240; const val GL_TEXTURE_MIN_FILTER = 10241; const val GL_TEXTURE_WRAP_S = 10242; const val GL_TEXTURE_WRAP_T = 10243; const val GL_TRIANGLES = 4; const val GL_UNPACK_ALIGNMENT = 3317; const val GL_UNSIGNED_BYTE = 5121; const val GL_UNSIGNED_INT = 5125; const val GL_UNSIGNED_SHORT = 5123; const val GL_VERTEX_SHADER = 35633; const val GL_ZERO = 0
    fun glActiveTexture(a: Int) = platform.gles3.glActiveTexture(a.convert())
    fun glAttachShader(a: Int, b: Int) = platform.gles3.glAttachShader(a.convert(), b.convert())
    fun glBindBuffer(a: Int, b: Int) = platform.gles3.glBindBuffer(a.convert(), b.convert())
    fun glBindFramebuffer(t: Int, f: Int) = platform.gles3.glBindFramebuffer(t.convert(), if (f == 0) now?.fb ?: 0u else f.toUInt())
    fun glBindRenderbuffer(a: Int, b: Int) = platform.gles3.glBindRenderbuffer(a.convert(), b.convert())
    fun glBindTexture(a: Int, b: Int) = platform.gles3.glBindTexture(a.convert(), b.convert())
    fun glBindVertexArray(a: Int) = platform.gles3.glBindVertexArray(a.convert())
    fun glBlendFunc(a: Int, b: Int) = platform.gles3.glBlendFunc(a.convert(), b.convert())
    fun glBlendFuncSeparate(a: Int, b: Int, c: Int, d: Int) = platform.gles3.glBlendFuncSeparate(a.convert(), b.convert(), c.convert(), d.convert())
    fun glBlitFramebuffer(a: Int, b: Int, c: Int, d: Int, e: Int, f: Int, g: Int, h: Int, i: Int, j: Int) = platform.gles3.glBlitFramebuffer(a, b, c, d, e, f, g, h, i.convert(), j.convert())
    fun glBufferData(t: Int, n: Int, b: java.nio.Buffer?, u: Int) = b.at { platform.gles3.glBufferData(t.convert(), n.convert(), it, u.convert()) }
    fun glCheckFramebufferStatus(t: Int): Int = platform.gles3.glCheckFramebufferStatus(t.convert()).toInt()
    fun glClear(a: Int) = platform.gles3.glClear(a.convert())
    fun glClearColor(a: Float, b: Float, c: Float, d: Float) = platform.gles3.glClearColor(a, b, c, d)
    fun glClearDepthf(a: Float) = platform.gles3.glClearDepthf(a)
    fun glCompileShader(a: Int) = platform.gles3.glCompileShader(a.convert())
    fun glCreateProgram(): Int = platform.gles3.glCreateProgram().toInt()
    fun glCreateShader(t: Int): Int = platform.gles3.glCreateShader(t.convert()).toInt()
    fun glCullFace(a: Int) = platform.gles3.glCullFace(a.convert())
    fun glDeleteBuffers(n: Int, a: IntArray, o: Int) = many(n, a, o) { platform.gles3.glDeleteBuffers(n, it) }
    fun glDeleteFramebuffers(n: Int, a: IntArray, o: Int) = many(n, a, o) { platform.gles3.glDeleteFramebuffers(n, it) }
    fun glDeleteProgram(a: Int) = platform.gles3.glDeleteProgram(a.convert())
    fun glDeleteRenderbuffers(n: Int, a: IntArray, o: Int) = many(n, a, o) { platform.gles3.glDeleteRenderbuffers(n, it) }
    fun glDeleteShader(a: Int) = platform.gles3.glDeleteShader(a.convert())
    fun glDeleteTextures(n: Int, a: IntArray, o: Int) = many(n, a, o) { platform.gles3.glDeleteTextures(n, it) }
    fun glDeleteVertexArrays(n: Int, a: IntArray, o: Int) = many(n, a, o) { platform.gles3.glDeleteVertexArrays(n, it) }
    fun glDepthFunc(a: Int) = platform.gles3.glDepthFunc(a.convert())
    fun glDepthMask(b: Boolean) = platform.gles3.glDepthMask((if (b) 1 else 0).convert())
    fun glDisable(a: Int) = platform.gles3.glDisable(a.convert())
    fun glDrawArrays(a: Int, b: Int, c: Int) = platform.gles3.glDrawArrays(a.convert(), b, c)
    fun glDrawBuffers(n: Int, a: IntArray, o: Int) = many(n, a, o) { platform.gles3.glDrawBuffers(n, it) }
    fun glDrawElements(m: Int, n: Int, t: Int, o: Int) = platform.gles3.glDrawElements(m.convert(), n, t.convert(), o.toLong().toCPointer<ByteVar>())
    fun glDrawElementsInstanced(m: Int, n: Int, t: Int, o: Int, k: Int) = platform.gles3.glDrawElementsInstanced(m.convert(), n, t.convert(), o.toLong().toCPointer<ByteVar>(), k)
    fun glEnable(a: Int) = platform.gles3.glEnable(a.convert())
    fun glEnableVertexAttribArray(a: Int) = platform.gles3.glEnableVertexAttribArray(a.convert())
    fun glFramebufferRenderbuffer(a: Int, b: Int, c: Int, d: Int) = platform.gles3.glFramebufferRenderbuffer(a.convert(), b.convert(), c.convert(), d.convert())
    fun glFramebufferTexture2D(a: Int, b: Int, c: Int, d: Int, e: Int) = platform.gles3.glFramebufferTexture2D(a.convert(), b.convert(), c.convert(), d.convert(), e)
    fun glGenBuffers(n: Int, a: IntArray, o: Int) = many(n, a, o) { platform.gles3.glGenBuffers(n, it) }
    fun glGenFramebuffers(n: Int, a: IntArray, o: Int) = many(n, a, o) { platform.gles3.glGenFramebuffers(n, it) }
    fun glGenRenderbuffers(n: Int, a: IntArray, o: Int) = many(n, a, o) { platform.gles3.glGenRenderbuffers(n, it) }
    fun glGenTextures(n: Int, a: IntArray, o: Int) = many(n, a, o) { platform.gles3.glGenTextures(n, it) }
    fun glGenVertexArrays(n: Int, a: IntArray, o: Int) = many(n, a, o) { platform.gles3.glGenVertexArrays(n, it) }
    fun glGenerateMipmap(a: Int) = platform.gles3.glGenerateMipmap(a.convert())
    fun glGetError(): Int = platform.gles3.glGetError().toInt()
    fun glGetInternalformativ(t: Int, f: Int, k: Int, n: Int, a: IntArray, o: Int) = a.usePinned { platform.gles3.glGetInternalformativ(t.convert(), f.convert(), k.convert(), n, it.addressOf(o)) }
    fun glGetProgramInfoLog(p: Int): String = memScoped { val b = allocArray<ByteVar>(2048); platform.gles3.glGetProgramInfoLog(p.convert(), 2047, null, b); b.toKString() }
    fun glGetProgramiv(p: Int, k: Int, a: IntArray, o: Int) = a.usePinned { platform.gles3.glGetProgramiv(p.convert(), k.convert(), it.addressOf(o)) }
    fun glGetShaderInfoLog(p: Int): String = memScoped { val b = allocArray<ByteVar>(2048); platform.gles3.glGetShaderInfoLog(p.convert(), 2047, null, b); b.toKString() }
    fun glGetShaderiv(p: Int, k: Int, a: IntArray, o: Int) = a.usePinned { platform.gles3.glGetShaderiv(p.convert(), k.convert(), it.addressOf(o)) }
    fun glGetString(k: Int): String? = platform.gles3.glGetString(k.convert())?.reinterpret<ByteVar>()?.toKString()
    fun glGetUniformLocation(p: Int, n: String) = platform.gles3.glGetUniformLocation(p.convert(), n)
    fun glInvalidateFramebuffer(t: Int, n: Int, a: IntArray, o: Int) = many(n, a, o) { platform.gles3.glInvalidateFramebuffer(t.convert(), n, it) }
    fun glLinkProgram(a: Int) = platform.gles3.glLinkProgram(a.convert())
    fun glPixelStorei(a: Int, b: Int) = platform.gles3.glPixelStorei(a.convert(), b)
    fun glPolygonOffset(a: Float, b: Float) = platform.gles3.glPolygonOffset(a, b)
    fun glReadBuffer(a: Int) = platform.gles3.glReadBuffer(a.convert())
    fun glReadPixels(x: Int, y: Int, w: Int, h: Int, f: Int, k: Int, p: java.nio.Buffer?) = p.at { platform.gles3.glReadPixels(x, y, w, h, f.convert(), k.convert(), it) }
    fun glRenderbufferStorageMultisample(a: Int, b: Int, c: Int, d: Int, e: Int) = platform.gles3.glRenderbufferStorageMultisample(a.convert(), b, c.convert(), d, e)
    fun glShaderSource(s: Int, t: String) = memScoped { val p = allocArray<CPointerVar<ByteVar>>(1); p[0] = t.cstr.ptr; platform.gles3.glShaderSource(s.convert(), 1, p, null) }
    fun glTexImage2D(t: Int, l: Int, i: Int, w: Int, h: Int, b: Int, f: Int, y: Int, p: java.nio.Buffer?) = p.at { platform.gles3.glTexImage2D(t.convert(), l, i, w, h, b, f.convert(), y.convert(), it) }
    fun glTexParameteri(a: Int, b: Int, c: Int) = platform.gles3.glTexParameteri(a.convert(), b.convert(), c)
    fun glTexSubImage2D(t: Int, l: Int, x: Int, y: Int, w: Int, h: Int, f: Int, k: Int, p: java.nio.Buffer?) = p.at { platform.gles3.glTexSubImage2D(t.convert(), l, x, y, w, h, f.convert(), k.convert(), it) }
    fun glUniform1f(a: Int, b: Float) = platform.gles3.glUniform1f(a, b)
    fun glUniform1i(a: Int, b: Int) = platform.gles3.glUniform1i(a, b)
    fun glUniform2f(a: Int, b: Float, c: Float) = platform.gles3.glUniform2f(a, b, c)
    fun glUniform3f(a: Int, b: Float, c: Float, d: Float) = platform.gles3.glUniform3f(a, b, c, d)
    fun glUniform4f(a: Int, b: Float, c: Float, d: Float, e: Float) = platform.gles3.glUniform4f(a, b, c, d, e)
    fun glUniform4fv(l: Int, n: Int, a: FloatArray, o: Int) = a.usePinned { platform.gles3.glUniform4fv(l, n, it.addressOf(o)) }
    fun glUniformMatrix4fv(l: Int, n: Int, t: Boolean, a: FloatArray, o: Int) = a.usePinned { platform.gles3.glUniformMatrix4fv(l, n, (if (t) 1 else 0).convert(), it.addressOf(o)) }
    fun glUseProgram(a: Int) = platform.gles3.glUseProgram(a.convert())
    fun glVertexAttribDivisor(a: Int, b: Int) = platform.gles3.glVertexAttribDivisor(a.convert(), b.convert())
    fun glVertexAttribPointer(i: Int, n: Int, t: Int, z: Boolean, s: Int, o: Int) = platform.gles3.glVertexAttribPointer(i.convert(), n, t.convert(), (if (z) 1 else 0).convert(), s, o.toLong().toCPointer<ByteVar>())
    fun glViewport(a: Int, b: Int, c: Int, d: Int) = platform.gles3.glViewport(a, b, c, d)
}

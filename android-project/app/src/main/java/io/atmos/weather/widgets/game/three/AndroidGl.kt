package io.atmos.weather.widgets.game.three

import android.opengl.GLES20
import android.opengl.GLES30
import java.nio.ByteBuffer

/** [Gl] on the graphics chip of the device. */
internal class AndroidGl : Gl {
    private val one = IntArray(1); private val exts: String = GLES30.glGetString(GLES30.GL_EXTENSIONS).orEmpty()
    private fun shader(kind: Int, text: String): Int { val s = GLES30.glCreateShader(kind); GLES30.glShaderSource(s, text); GLES30.glCompileShader(s); GLES30.glGetShaderiv(s, GLES30.GL_COMPILE_STATUS, one, 0); if (one[0] == 0) { val l = GLES30.glGetShaderInfoLog(s); GLES30.glDeleteShader(s); error("shader: $l") }; return s }
    override fun program(vertex: String, fragment: String): Int { val v = shader(GLES30.GL_VERTEX_SHADER, vertex); val f = shader(GLES30.GL_FRAGMENT_SHADER, fragment); val p = GLES30.glCreateProgram(); GLES30.glAttachShader(p, v); GLES30.glAttachShader(p, f); GLES30.glLinkProgram(p); GLES30.glDeleteShader(v); GLES30.glDeleteShader(f); GLES30.glGetProgramiv(p, GLES30.GL_LINK_STATUS, one, 0); if (one[0] == 0) error("link: " + GLES30.glGetProgramInfoLog(p)); return p }
    override fun use(program: Int) = GLES30.glUseProgram(program); override fun loc(program: Int, name: String): Int = GLES30.glGetUniformLocation(program, name)
    override fun i1(l: Int, a: Int) = GLES30.glUniform1i(l, a); override fun f1(l: Int, a: Float) = GLES30.glUniform1f(l, a); override fun f2(l: Int, a: Float, b: Float) = GLES30.glUniform2f(l, a, b); override fun f3(l: Int, a: Float, b: Float, c: Float) = GLES30.glUniform3f(l, a, b, c); override fun f4(l: Int, a: Float, b: Float, c: Float, d: Float) = GLES30.glUniform4f(l, a, b, c, d)
    override fun fv4(l: Int, count: Int, v: FloatArray) = GLES30.glUniform4fv(l, count, v, 0); override fun m4(l: Int, v: FloatArray) = GLES30.glUniformMatrix4fv(l, 1, false, v, 0)
    override fun buffer(): Int { GLES30.glGenBuffers(1, one, 0); return one[0] }
    override fun vao(): Int { GLES30.glGenVertexArrays(1, one, 0); return one[0] }
    override fun bindVao(v: Int) = GLES30.glBindVertexArray(v)
    private fun target(t: Int) = if (t == 1) GLES30.GL_ELEMENT_ARRAY_BUFFER else GLES30.GL_ARRAY_BUFFER
    override fun fill(target: Int, id: Int, data: ByteBuffer, moving: Boolean) { GLES30.glBindBuffer(target(target), id); GLES30.glBufferData(target(target), data.limit(), data, if (moving) GLES30.GL_STREAM_DRAW else GLES30.GL_STATIC_DRAW) }
    override fun bind(target: Int, id: Int) = GLES30.glBindBuffer(target(target), id)
    override fun attrib(index: Int, size: Int, type: Int, stride: Int, offset: Int, each: Int) { val k = when (type) { 1 -> GLES30.GL_BYTE; 2, 4 -> GLES30.GL_UNSIGNED_BYTE; 3 -> GLES30.GL_UNSIGNED_SHORT; else -> GLES30.GL_FLOAT }; GLES30.glEnableVertexAttribArray(index); GLES30.glVertexAttribPointer(index, size, k, type in 1..3, stride, offset); GLES30.glVertexAttribDivisor(index, each) }
    override fun drawElements(count: Int, first: Int) = GLES30.glDrawElements(GLES30.GL_TRIANGLES, count, GLES30.GL_UNSIGNED_INT, first * 4)
    override fun drawElementsInstanced(count: Int, first: Int, times: Int) = GLES30.glDrawElementsInstanced(GLES30.GL_TRIANGLES, count, GLES30.GL_UNSIGNED_INT, first * 4, times)
    override fun drawArrays(mode: Int, first: Int, count: Int) = GLES30.glDrawArrays(mode, first, count)
    override fun texture(): Int { GLES30.glGenTextures(1, one, 0); return one[0] }
    override fun bindTexture(unit: Int, id: Int) { GLES30.glActiveTexture(GLES30.GL_TEXTURE0 + unit); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, id) }
    private fun forWork(id: Int) = bindTexture(7, id)
    override fun image(id: Int, kind: Int, w: Int, h: Int, data: ByteBuffer?, repeat: Boolean, mips: Boolean, near: Boolean) {
        forWork(id); GLES30.glPixelStorei(GLES30.GL_UNPACK_ALIGNMENT, 1); val t = GLES30.GL_TEXTURE_2D
        when (kind) { 1, 4 -> GLES30.glTexImage2D(t, 0, GLES30.GL_DEPTH_COMPONENT24, w, h, 0, GLES30.GL_DEPTH_COMPONENT, GLES30.GL_UNSIGNED_INT, data); 2 -> GLES30.glTexImage2D(t, 0, GLES30.GL_R8, w, h, 0, GLES30.GL_RED, GLES30.GL_UNSIGNED_BYTE, data); 3 -> GLES30.glTexImage2D(t, 0, GLES30.GL_RGBA16F, w, h, 0, GLES30.GL_RGBA, GLES30.GL_HALF_FLOAT, data); else -> GLES30.glTexImage2D(t, 0, GLES30.GL_RGBA8, w, h, 0, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, data) }
        val wrap = if (repeat) GLES30.GL_REPEAT else GLES30.GL_CLAMP_TO_EDGE; GLES30.glTexParameteri(t, GLES30.GL_TEXTURE_WRAP_S, wrap); GLES30.glTexParameteri(t, GLES30.GL_TEXTURE_WRAP_T, if (repeat && w == h) wrap else GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(t, GLES30.GL_TEXTURE_MIN_FILTER, if (mips) GLES30.GL_LINEAR_MIPMAP_LINEAR else if (near) GLES30.GL_NEAREST else GLES30.GL_LINEAR); GLES30.glTexParameteri(t, GLES30.GL_TEXTURE_MAG_FILTER, if (near) GLES30.GL_NEAREST else GLES30.GL_LINEAR)
        if (kind == 1) { GLES30.glTexParameteri(t, GLES30.GL_TEXTURE_COMPARE_MODE, GLES30.GL_COMPARE_REF_TO_TEXTURE); GLES30.glTexParameteri(t, GLES30.GL_TEXTURE_COMPARE_FUNC, GLES30.GL_LEQUAL) }; if (mips) GLES30.glGenerateMipmap(t) }
    override fun part(id: Int, x: Int, y: Int, w: Int, h: Int, data: ByteBuffer, mips: Boolean) { forWork(id); GLES30.glPixelStorei(GLES30.GL_UNPACK_ALIGNMENT, 1); GLES30.glTexSubImage2D(GLES30.GL_TEXTURE_2D, 0, x, y, w, h, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, data); if (mips) GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D) }
    override fun frame(): Int { GLES30.glGenFramebuffers(1, one, 0); return one[0] }
    override fun bindFrame(id: Int) = GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, id)
    override fun attach(texture: Int, depth: Boolean) = GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, if (depth) GLES30.GL_DEPTH_ATTACHMENT else GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_TEXTURE_2D, texture, 0)
    /** As many samples as the chip gives for that kind of picture; steps down until the frame is whole. */
    override fun attachMulti(w: Int, h: Int, samples: Int, half: Boolean): IntArray { val f = frame(); val r = IntArray(2); GLES30.glGenRenderbuffers(2, r, 0); bindFrame(f); val kind = if (half) GLES30.GL_RGBA16F else GLES30.GL_RGBA8; val most = IntArray(1); GLES30.glGetInternalformativ(GLES30.GL_RENDERBUFFER, kind, GLES30.GL_SAMPLES, 1, most, 0); var n = minOf(samples, most[0]).coerceAtLeast(0)
        while (true) { GLES30.glBindRenderbuffer(GLES30.GL_RENDERBUFFER, r[0]); GLES30.glRenderbufferStorageMultisample(GLES30.GL_RENDERBUFFER, n, kind, w, h); GLES30.glFramebufferRenderbuffer(GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_RENDERBUFFER, r[0]); GLES30.glBindRenderbuffer(GLES30.GL_RENDERBUFFER, r[1]); GLES30.glRenderbufferStorageMultisample(GLES30.GL_RENDERBUFFER, n, GLES30.GL_DEPTH_COMPONENT24, w, h); GLES30.glFramebufferRenderbuffer(GLES30.GL_FRAMEBUFFER, GLES30.GL_DEPTH_ATTACHMENT, GLES30.GL_RENDERBUFFER, r[1]); if (complete() || n == 0) break; n = if (n > 2) 2 else 0 }
        while (GLES30.glGetError() != 0) {}; return intArrayOf(f, r[0], r[1]) }
    override fun resolve(from: Int, to: Int, w: Int, h: Int) { GLES30.glBindFramebuffer(GLES30.GL_READ_FRAMEBUFFER, from); GLES30.glBindFramebuffer(GLES30.GL_DRAW_FRAMEBUFFER, to); GLES30.glBlitFramebuffer(0, 0, w, h, 0, 0, w, h, GLES30.GL_COLOR_BUFFER_BIT, GLES30.GL_NEAREST) }
    override fun resolveDepth(from: Int, to: Int, w: Int, h: Int): Boolean { GLES30.glBindFramebuffer(GLES30.GL_READ_FRAMEBUFFER, from); GLES30.glBindFramebuffer(GLES30.GL_DRAW_FRAMEBUFFER, to); while (GLES30.glGetError() != 0) {}; GLES30.glBlitFramebuffer(0, 0, w, h, 0, 0, w, h, GLES30.GL_DEPTH_BUFFER_BIT, GLES30.GL_NEAREST); return GLES30.glGetError() == 0 }
    override fun complete(): Boolean = GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER) == GLES30.GL_FRAMEBUFFER_COMPLETE
    override fun noColor() { one[0] = GLES30.GL_NONE; GLES30.glDrawBuffers(1, one, 0); GLES30.glReadBuffer(GLES30.GL_NONE) }
    override fun viewport(x: Int, y: Int, w: Int, h: Int) = GLES30.glViewport(x, y, w, h)
    override fun clear(r: Float, g: Float, b: Float, a: Float, color: Boolean, depth: Boolean) { GLES30.glClearColor(r, g, b, a); GLES30.glClearDepthf(1f); GLES30.glClear((if (color) GLES30.GL_COLOR_BUFFER_BIT else 0) or (if (depth) GLES30.GL_DEPTH_BUFFER_BIT else 0)) }
    override fun depth(test: Boolean, write: Boolean) { if (test) GLES30.glEnable(GLES30.GL_DEPTH_TEST) else GLES30.glDisable(GLES30.GL_DEPTH_TEST); GLES30.glDepthMask(write); GLES30.glDepthFunc(GLES30.GL_LEQUAL) }
    override fun blend(mode: Int) { if (mode == 0) { GLES30.glDisable(GLES30.GL_BLEND); return }; GLES30.glEnable(GLES30.GL_BLEND); when (mode) { 1 -> GLES30.glBlendFuncSeparate(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA, GLES30.GL_ZERO, GLES30.GL_ONE); 2 -> GLES30.glBlendFuncSeparate(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE, GLES30.GL_ZERO, GLES30.GL_ONE); 4 -> GLES30.glBlendFunc(GLES30.GL_ONE, GLES30.GL_ONE_MINUS_SRC_ALPHA); else -> GLES30.glBlendFuncSeparate(GLES30.GL_ONE, GLES30.GL_ONE_MINUS_SRC_ALPHA, GLES30.GL_ZERO, GLES30.GL_ONE) } }
    override fun faces(mode: Int) { if (mode == 0) GLES30.glDisable(GLES30.GL_CULL_FACE) else { GLES30.glEnable(GLES30.GL_CULL_FACE); GLES30.glCullFace(if (mode == 1) GLES30.GL_BACK else GLES30.GL_FRONT) } }
    override fun offset(on: Boolean) { if (on) { GLES30.glEnable(GLES30.GL_POLYGON_OFFSET_FILL); GLES30.glPolygonOffset(1.6f, 2f) } else GLES30.glDisable(GLES30.GL_POLYGON_OFFSET_FILL) }
    private val drop = intArrayOf(GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_DEPTH_ATTACHMENT)
    override fun forget(depthOnly: Boolean) = GLES30.glInvalidateFramebuffer(GLES30.GL_FRAMEBUFFER, 2, drop, 0)
    override fun delete(buffers: IntArray, textures: IntArray, frames: IntArray, vaos: IntArray, programs: IntArray, renderbuffers: IntArray) { if (buffers.isNotEmpty()) GLES30.glDeleteBuffers(buffers.size, buffers, 0); if (textures.isNotEmpty()) GLES30.glDeleteTextures(textures.size, textures, 0); if (frames.isNotEmpty()) GLES30.glDeleteFramebuffers(frames.size, frames, 0); if (vaos.isNotEmpty()) GLES30.glDeleteVertexArrays(vaos.size, vaos, 0); programs.forEach { GLES30.glDeleteProgram(it) }; if (renderbuffers.isNotEmpty()) GLES30.glDeleteRenderbuffers(renderbuffers.size, renderbuffers, 0) }
    /** Deep light needs pictures of half floats one may paint on: asked for by name, then tried out. */
    override fun halfFloat(): Boolean { if ("GL_EXT_color_buffer_half_float" !in exts && "GL_EXT_color_buffer_float" !in exts) return false; val t = texture(); image(t, 3, 16, 16, null, false, false); val f = frame(); bindFrame(f); attach(t, false); val ok = complete(); bindFrame(0); delete(IntArray(0), intArrayOf(t), intArrayOf(f), IntArray(0), IntArray(0), IntArray(0)); while (GLES30.glGetError() != 0) {}; return ok }
    override fun error(): Int = GLES30.glGetError(); override fun name(): String = GLES20.glGetString(GLES20.GL_RENDERER).orEmpty()
}

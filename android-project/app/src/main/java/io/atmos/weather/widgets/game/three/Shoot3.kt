package io.atmos.weather.widgets.game.three

import android.content.Context
import android.graphics.Bitmap
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLExt
import android.opengl.EGLSurface
import android.opengl.GLES30
import io.atmos.weather.widgets.BuddyFace
import io.atmos.weather.widgets.game.Look
import io.atmos.weather.widgets.game.Mien
import io.atmos.weather.widgets.game.MienFlow
import java.nio.ByteBuffer

/**
 * A studio without a window: takes pictures of the companion on glass for the home screen. It has a chip's
 * context of its own and gives everything back when it is done; the game's stage is never touched.
 */
internal class Shoot3 private constructor(private val painter: Painter, private val models: Models3, private val side: Int, private val frame: Int) {
    /** Faces painted on the spot, for every picture anew. */
    private inner class Now : Faces3 { val all = ArrayList<One>(); override fun live(size: Int, cue: FaceCue): Faces3.Live = One(size, cue).also { all += it }
        inner class One(val size: Int, val cue: FaceCue) : Faces3.Live { override var id = 0; private val b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888); private val d = Model.direct(size * size * 4); private val flow = MienFlow(); private var fresh = true; private var since = 0f
            override fun next(dt: Float) { since += dt }
            fun paint() { val look = cue.look as? Look ?: Look(); val want = Mien.named(cue.feel); if (fresh) { fresh = false; flow.set(want) } else flow.update(want, since.coerceIn(.001f, .12f)); since = 0f; FaceArt.spirit(b, look, want, flow, if (cue.feel == null) BuddyFace.entries.firstOrNull { it.name == cue.moving } else null, cue.time, cue.lx, cue.ly, cue.detail, cue.middle); d.clear(); b.copyPixelsToBuffer(d); d.flip(); id = if (id == 0) painter.picture(size, size, d) else painter.picture(size, size, d, id) }
            fun drop() { b.recycle(); if (id != 0) GLES30.glDeleteTextures(1, intArrayOf(id), 0) } } }
    private val big = side * 2; private val bytes = Model.direct(big * big * 4); private val raw = Bitmap.createBitmap(big, big, Bitmap.Config.ARGB_8888); private val turn = android.graphics.Matrix().apply { setScale(.5f, -.5f, 0f, 0f); postTranslate(0f, side.toFloat()) }; private val paint = android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG or android.graphics.Paint.ANTI_ALIAS_FLAG)
    /** One round of [count] pictures; each is only good while [each] has it. */
    fun clip(dress: Dress3, kind: String, act: String?, count: Int, each: (Int, Bitmap) -> Unit) { val faces = Now(); val c = Card3(models, faces, dress, kind, act, 384); c.begin(); val step = c.length / count; val out = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888); val on = android.graphics.Canvas(out)
        for (i in 0 until count) { faces.all.forEach { it.paint() }; c.look(); painter.paint(c.scene, big, big, 1f, frame); GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, frame); bytes.clear(); GLES30.glReadPixels(0, 0, big, big, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, bytes); bytes.rewind(); raw.copyPixelsFromBuffer(bytes); out.eraseColor(0); on.drawBitmap(raw, turn, paint); each(i, out); var left = step; while (left > 1e-4f) { val d = minOf(left, 1 / 30f); c.move(d); left -= d } }
        faces.all.forEach { it.drop() }; out.recycle() }
    private fun close() { raw.recycle() }

    companion object {
        /** Opens the studio, lets [work] use it, and closes it again. Nothing it does or fails at concerns the game. */
        fun run(ctx: Context, side: Int, work: (Shoot3) -> Unit) { var display: EGLDisplay? = null; var context: EGLContext? = null; var tiny: EGLSurface? = null
            try { display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY); val v = IntArray(2); check(EGL14.eglInitialize(display, v, 0, v, 1)) { "no display" }; val got = arrayOfNulls<EGLConfig>(1); val n = IntArray(1)
                check(EGL14.eglChooseConfig(display, intArrayOf(EGL14.EGL_RENDERABLE_TYPE, EGLExt.EGL_OPENGL_ES3_BIT_KHR, EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT, EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_ALPHA_SIZE, 8, EGL14.EGL_NONE), 0, got, 0, 1, n, 0) && n[0] > 0) { "no config" }
                context = EGL14.eglCreateContext(display, got[0], EGL14.EGL_NO_CONTEXT, intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 3, EGL14.EGL_NONE), 0); check(context != null && context != EGL14.EGL_NO_CONTEXT) { "no context" }; tiny = EGL14.eglCreatePbufferSurface(display, got[0], intArrayOf(EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE), 0); check(EGL14.eglMakeCurrent(display, tiny, tiny, context)) { "not current" }
                val gl = AndroidGl(); val painter = Painter(gl, object : Painter.Pictures { override fun leaf(): ByteBuffer { val b = FaceArt.leaves(); val d = Model.direct(256 * 256 * 4); b.copyPixelsToBuffer(d); d.flip(); b.recycle(); return d }; override fun paper(): ByteBuffer = FaceArt.paper() }); check(painter.canCut) { "no glass on this chip" }
                val shapes = { name: String -> ctx.assets.open("buddy3d/$name.t3d").use { Model.read(it) } }; val models = Models3({ shapes("hero") }, { shapes("folk") }, { shapes("things") }, { shapes("props") })
                val picture = gl.texture(); gl.image(picture, 0, side * 2, side * 2, null, false, false); val frame = gl.frame(); gl.bindFrame(frame); gl.attach(picture, false); val s = Shoot3(painter, models, side, frame); try { work(s) } finally { s.close() }
            } finally { if (display != null) { EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT); if (tiny != null) EGL14.eglDestroySurface(display, tiny); if (context != null) EGL14.eglDestroyContext(display, context); EGL14.eglReleaseThread() } } }
    }
}

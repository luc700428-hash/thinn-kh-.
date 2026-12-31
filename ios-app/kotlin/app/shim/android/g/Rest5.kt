@file:Suppress("ALL")
package android.graphics
/** A sheet that something else paints on, picture after picture, and a page shows. */
class SurfaceTexture(i: Int = 0) { var w = 0; var h = 0; val picture = androidx.compose.runtime.mutableStateOf<org.jetbrains.skia.Image?>(null); var upsideDown = false; private var waiting = false; private val gate = android.compat.Lock()
    /** [flip]: the graphics chip counts its rows from below. */ fun show(im: org.jetbrains.skia.Image, flip: Boolean = false) { gate.use { waiting = true }; android.compat.Host.onMain { upsideDown = flip; val o = picture.value; picture.value = im; o?.close(); gate.use { waiting = false } } }
    /** Holds the painter until the page has taken the last picture, so that they never pile up. */ fun waitTurn() { var n = 0; while (gate.use { waiting } && n++ < 40) java.lang.Thread.sleep(1) }
    fun release() {}; fun setDefaultBufferSize(a: Int, b: Int) { w = a; h = b } }

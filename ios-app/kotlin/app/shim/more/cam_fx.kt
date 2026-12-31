@file:Suppress("ALL")
package androidx.camera.effects
class Frame(val overlayCanvas: android.graphics.Canvas, val cropRect: android.graphics.Rect, val rotationDegrees: Int, val isMirroring: Boolean); class OverlayEffect(t: Int, q: Int, h: android.os.Handler, e: (Throwable) -> Unit) : androidx.camera.core.CameraEffect() { internal var l: ((Frame) -> Boolean)? = null; fun setOnDrawListener(f: (Frame) -> Boolean) { l = f }; fun close() { l = null }
    /** What lies over a film of this size, as one picture. */ internal fun paint(w: Int, h: Int): android.graphics.Bitmap? { val f = l ?: return null; val b = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888); f(Frame(android.graphics.Canvas(b), android.graphics.Rect(0, 0, w, h), 0, false)); return b } }

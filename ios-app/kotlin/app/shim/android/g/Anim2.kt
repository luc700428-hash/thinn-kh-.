@file:Suppress("ALL")
package android.view.animation
import android.animation.TimeInterpolator
import kotlin.math.*
interface Interpolator : TimeInterpolator
class LinearInterpolator : Interpolator { override fun getInterpolation(t: Float) = t }; class AccelerateDecelerateInterpolator : Interpolator { override fun getInterpolation(t: Float) = (cos((t + 1) * PI) / 2 + .5).toFloat() }; class AccelerateInterpolator(private val f: Float = 1f) : Interpolator { override fun getInterpolation(t: Float) = t.pow(2 * f) }
class DecelerateInterpolator(private val f: Float = 1f) : Interpolator { override fun getInterpolation(t: Float) = 1 - (1 - t).pow(2 * f) }; class OvershootInterpolator(private val k: Float = 2f) : Interpolator { override fun getInterpolation(t: Float): Float { val x = t - 1; return x * x * ((k + 1) * x + k) + 1 } }
class PathInterpolator(private val a: Float, private val b: Float, private val c: Float, private val d: Float) : Interpolator { private fun z(t: Float, p: Float, q: Float) = 3 * (1 - t) * (1 - t) * t * p + 3 * (1 - t) * t * t * q + t * t * t; override fun getInterpolation(t: Float): Float { if (t <= 0) return 0f; if (t >= 1) return 1f; var lo = 0f; var hi = 1f; repeat(20) { val m = (lo + hi) / 2; if (z(m, a, c) < t) lo = m else hi = m }; return z(lo, b, d) } }

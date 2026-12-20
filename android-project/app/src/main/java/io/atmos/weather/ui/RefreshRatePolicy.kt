package io.atmos.weather.ui

/**
 * r132: the app asks every display for its highest refresh rate (120, 144, 165, 240 Hz…), at the
 * resolution it is using now. r104–r131 aimed at 166 Hz and took a slower mode when one was close
 * to it; the person wants the top rate the panel offers.
 */
internal object RefreshRatePolicy {
    /** Used only when the display reports no modes at all. */
    const val FALLBACK_HZ=240f
    data class Mode(val id:Int,val width:Int,val height:Int,val hz:Float)
    fun choose(modes:List<Mode>,width:Int,height:Int):Mode? =
        modes.filter {it.width==width && it.height==height && it.hz.isFinite() && it.hz>0}.maxByOrNull {it.hz}
}

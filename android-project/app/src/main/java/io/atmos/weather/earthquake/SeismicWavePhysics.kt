package io.atmos.weather.earthquake

import kotlin.math.*

/** How far the P and the S wave have come on the ground, by the same tables as the countdown ([TaiwanWaves]). */
data class Wavefront(val pSurfaceRadiusKm: Double, val sSurfaceRadiusKm: Double)
object SeismicWavePhysics {
    fun wavefront(originMs: Long, nowMs: Long, depthKm: Double, taiwan: Boolean = true): Wavefront? {
        if (originMs <= 0L || nowMs < originMs || nowMs - originMs > 240_000L) return null
        if (!depthKm.isFinite() || depthKm !in 0.0..700.0) return null
        val seconds = (nowMs - originMs) / 1000.0
        return Wavefront(TaiwanWaves.reach(seconds, depthKm, s = false, taiwan), TaiwanWaves.reach(seconds, depthKm, s = true, taiwan))
    }
    fun epicentralKm(lat1:Double,lon1:Double,lat2:Double,lon2:Double):Double {
        val a=sin(Math.toRadians(lat2-lat1)/2).pow(2)+cos(Math.toRadians(lat1))*cos(Math.toRadians(lat2))*sin(Math.toRadians(lon2-lon1)/2).pow(2)
        return 6371.0*2*atan2(sqrt(a),sqrt(max(0.0,1.0-a)))
    }
    fun intensityLabel(raw:String?):String? {
        val trimmed=raw?.replace("級","")?.trim()?.let {
            when(it){"5-","5−"->"5弱";"5+"->"5強";"6-","6−"->"6弱";"6+"->"6強";else->it}
        } ?: return null
        return trimmed.takeIf { it in setOf("0","1","2","3","4","5弱","5強","6弱","6強","7") }
    }
}

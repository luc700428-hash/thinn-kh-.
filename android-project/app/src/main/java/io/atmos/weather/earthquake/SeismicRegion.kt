package io.atmos.weather.earthquake

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Which earthquake monitor the 地震 tab shows. By default it follows the city being viewed (a city
 * in Japan opens Japan's strong-motion map, one in Malaysia the Malaysian map); the person can also
 * pick a monitor by hand from the region button at the top of the map, and that choice is kept.
 */
object SeismicRegion {
    enum class Kind(val label: String) { TAIWAN("台灣"), JAPAN("日本"), MALAYSIA("馬來西亞") }

    private const val KEY = "seismic_region"

    /** null = automatic (follows the viewed city). */
    var choice by mutableStateOf<Kind?>(null); private set
    private var loaded = false

    fun init(ctx: Context) {
        if (loaded) return
        loaded = true
        choice = ctx.getSharedPreferences("thinn_settings", 0).getString(KEY, null)?.let { n -> Kind.entries.firstOrNull { it.name == n } }
    }

    fun set(ctx: Context, kind: Kind?) {
        choice = kind
        ctx.getSharedPreferences("thinn_settings", 0).edit().apply { if (kind == null) remove(KEY) else putString(KEY, kind.name) }.apply()
    }

    /** The monitor for a place, or null where none exists (the worldwide list is shown there). */
    fun auto(lat: Double, lon: Double): Kind? = when (AbroadEew.region(lat, lon)) {
        AbroadEew.Region.JAPAN -> Kind.JAPAN
        AbroadEew.Region.MALAYSIA -> Kind.MALAYSIA
        AbroadEew.Region.CHINA -> null
        null -> if (io.atmos.weather.location.Region.of(lat, lon) == io.atmos.weather.location.Region.Area.TAIWAN) Kind.TAIWAN else null
    }

    fun resolve(lat: Double, lon: Double): Kind? = choice ?: auto(lat, lon)

    fun abroad(kind: Kind): AbroadEew.Region? = when (kind) {
        Kind.JAPAN -> AbroadEew.Region.JAPAN
        Kind.MALAYSIA -> AbroadEew.Region.MALAYSIA
        Kind.TAIWAN -> null
    }
}

package io.atmos.weather.location

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Where the person's place is, for choosing services. Taiwan (with 金門、馬祖、澎湖) keeps every
 * Taiwan service (中央氣象署, 地震速報, 水庫, 停班停課…). Japan gets 気象庁 earthquake information.
 * Everywhere else gets the worldwide services (USGS earthquakes, Open-Meteo weather) and the
 * Taiwan-only tools are hidden rather than shown empty.
 */
object Region {
    enum class Area(val label: String) { TAIWAN("臺灣"), JAPAN("日本"), OTHER("其他地區") }

    var current by mutableStateOf(Area.TAIWAN); private set

    fun of(lat: Double, lon: Double): Area = when {
        !lat.isFinite() || !lon.isFinite() -> Area.TAIWAN
        lat in 21.7..25.5 && lon in 119.2..122.2 -> Area.TAIWAN          // 本島與澎湖
        lat in 24.3..24.6 && lon in 118.1..118.6 -> Area.TAIWAN          // 金門
        lat in 25.9..26.5 && lon in 119.8..120.6 -> Area.TAIWAN          // 馬祖
        lat in 24.0..28.6 && lon in 122.9..131.5 -> Area.JAPAN           // 沖繩與南西諸島
        lat in 30.0..46.0 && lon in 128.5..146.5 && !(lat > 34.5 && lon < 129.6) && !(lat in 36.0..39.0 && lon < 130.0) -> Area.JAPAN
        else -> Area.OTHER
    }

    /** Called when the chosen city changes; kept for widgets and background work. */
    fun update(ctx: Context, lat: Double, lon: Double) {
        val area = of(lat, lon)
        if (area != current) current = area
        ctx.getSharedPreferences("thinn_settings", 0).edit().putString("region_area", area.name).apply()
    }

    fun saved(ctx: Context): Area = runCatching { Area.valueOf(ctx.getSharedPreferences("thinn_settings", 0).getString("region_area", "TAIWAN")!!) }.getOrDefault(Area.TAIWAN)

    fun init(ctx: Context) { current = saved(ctx) }

    val taiwan get() = current == Area.TAIWAN
}

package io.atmos.weather.widgets

import android.content.Context
import android.content.res.Configuration
import io.atmos.weather.domain.model.WeatherCondition

/**
 * 小工具外觀 (r89): every widget is a clean card. The look is chosen once in 設定 → 小工具 and
 * applies to all of them:
 *  - 跟隨手機: white by day, dark when the phone is in dark mode
 *  - 淺色 / 深色: always white / always dark
 *  - 天氣天空: a sky gradient that follows the weather and the time of day
 *  - 透明: no card, only the words (with a soft shadow so they read on any wallpaper)
 * The card's opacity is adjustable; the Q character can be hidden.
 */
object CardTheme {
    enum class Mode(val label: String) { SYSTEM("跟隨手機"), LIGHT("淺色"), DARK("深色"), SKY("天氣天空"), CLEAR("透明") }

    data class Settings(val mode: Mode = Mode.SYSTEM, val opacity: Float = 1f, val buddy: Boolean = true)

    /** The colours one widget is drawn with. */
    internal data class Colors(val top: Int, val bottom: Int, val fg: Int, val sub: Int, val line: Int, val track: Int, val blue: Int,
        val dark: Boolean, val clear: Boolean, val palette: Q3Resources.Palette)

    private const val MODE = "widget_card_mode"
    private const val OPACITY = "widget_card_opacity"

    fun read(ctx: Context): Settings = ctx.getSharedPreferences("thinn_settings", 0).let { p ->
        val mode = if (p.contains(MODE)) Mode.entries.getOrElse(p.getInt(MODE, 0)) { Mode.SYSTEM } else migrate(p)
        val opacity = if (p.contains(OPACITY)) p.getFloat(OPACITY, 1f)
            else if (p.getInt("widget_bg_mode", 0) == WidgetStyle.Mode.SOLID.ordinal) p.getFloat("widget_bg_alpha", 1f) else 1f
        Settings(mode, opacity.coerceIn(.3f, 1f), p.getBoolean("widget_buddy_visible", true))
    }

    /** The r88 appearance (自動 / 磨砂玻璃 / 純色 / 透明) carried over to the closest new look. */
    private fun migrate(p: android.content.SharedPreferences): Mode = when (WidgetStyle.Mode.entries.getOrElse(p.getInt("widget_bg_mode", 0)) { WidgetStyle.Mode.AUTO }) {
        WidgetStyle.Mode.AUTO, WidgetStyle.Mode.GLASS -> Mode.SYSTEM
        WidgetStyle.Mode.SOLID -> if (light(p.getInt("widget_bg_color", WidgetStyle.COLORS[0]))) Mode.LIGHT else Mode.DARK
        WidgetStyle.Mode.CLEAR -> Mode.CLEAR
    }

    fun save(ctx: Context, s: Settings) {
        ctx.getSharedPreferences("thinn_settings", 0).edit().putInt(MODE, s.mode.ordinal).putFloat(OPACITY, s.opacity.coerceIn(.3f, 1f))
            .putBoolean("widget_buddy_visible", s.buddy).apply()
        WidgetSync.refreshCached(ctx)
    }

    private fun light(c: Int): Boolean {
        val r = (c shr 16) and 255; val g = (c shr 8) and 255; val b = c and 255
        return .299 * r + .587 * g + .114 * b > 150
    }

    fun systemDark(ctx: Context): Boolean =
        (ctx.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES

    private fun alpha(c: Int, a: Float) = (c and 0xFFFFFF) or ((a * 255).toInt().coerceIn(0, 255) shl 24)

    internal fun colors(s: Settings, systemDark: Boolean, condition: WeatherCondition, day: Boolean): Colors {
        val a = s.opacity
        val mode = if (s.mode == Mode.SYSTEM) (if (systemDark) Mode.DARK else Mode.LIGHT) else s.mode
        return when (mode) {
            Mode.LIGHT -> Colors(alpha(0xFFFFFFFF.toInt(), a), alpha(0xFFF6F7F9.toInt(), a), 0xFF111214.toInt(), 0xFF7C818A.toInt(), 0xFFECEEF2.toInt(),
                0xFFE6E9EE.toInt(), 0xFF2F8DEB.toInt(), dark = false, clear = false, palette = Q3Resources.Palette.LIGHT)
            Mode.DARK -> Colors(alpha(0xFF2C2C2E.toInt(), a), alpha(0xFF1F1F21.toInt(), a), 0xFFFFFFFF.toInt(), 0xFFA1A1A8.toInt(), 0xFF3A3A3D.toInt(),
                0xFF404045.toInt(), 0xFF5AB0FF.toInt(), dark = true, clear = false, palette = Q3Resources.Palette.DARK)
            Mode.SKY -> PictureWidgets.sky(condition, day).let { sky ->
                Colors(alpha(sky[0], a), alpha(sky[1], a), 0xFFFFFFFF.toInt(), 0xE6FFFFFF.toInt(), 0x33FFFFFF, 0x40FFFFFF, 0xFFFFFFFF.toInt(),
                    dark = true, clear = false, palette = Q3Resources.Palette.DARK)
            }
            else -> Colors(0, 0, 0xFFFFFFFF.toInt(), 0xF0FFFFFF.toInt(), 0x40FFFFFF, 0x4DFFFFFF, 0xFFFFFFFF.toInt(),
                dark = true, clear = true, palette = Q3Resources.Palette.DARK)
        }
    }

    /** The colour pill under the temperature: cold blue to hot red. Takes °C. */
    fun temperatureColor(c: Double): Int = when {
        c < 10 -> 0xFF5AC8FA.toInt(); c < 18 -> 0xFF4CD9C0.toInt(); c < 24 -> 0xFFA3D65C.toInt()
        c < 28 -> 0xFFFFD60A.toInt(); c < 32 -> 0xFFFF9F0A.toInt(); else -> 0xFFFF453A.toInt()
    }

    /** US AQI colour (the scale's own colours, softened to sit on a white or dark card). */
    fun aqiColor(aqi: Int): Int = when {
        aqi <= 50 -> 0xFF3DBFA8.toInt(); aqi <= 100 -> 0xFFF2C230.toInt(); aqi <= 150 -> 0xFFFF9F0A.toInt()
        aqi <= 200 -> 0xFFFF453A.toInt(); aqi <= 300 -> 0xFFAF52DE.toInt(); else -> 0xFF8E2A3A.toInt()
    }

    fun aqiWord(aqi: Int): String = when {
        aqi <= 50 -> "良好"; aqi <= 100 -> "普通"; aqi <= 150 -> "對敏感族群不健康"; aqi <= 200 -> "不健康"; aqi <= 300 -> "非常不健康"; else -> "危害"
    }
}

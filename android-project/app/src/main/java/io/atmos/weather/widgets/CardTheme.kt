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
 *  - 自訂配色: one, two or three colours of your own (or one of the ready-made palettes),
 *    blended diagonally, top to bottom or as a glow; the words turn dark or light to suit.
 * The card's opacity is adjustable; the Q character can be hidden.
 */
object CardTheme {
    enum class Mode(val label: String) { SYSTEM("跟隨手機"), LIGHT("淺色"), DARK("深色"), SKY("天氣天空"), CLEAR("透明"), CUSTOM("自訂配色") }
    enum class Blend(val label: String) { DIAGONAL("斜向"), VERTICAL("直向"), GLOW("光暈") }

    data class Settings(val mode: Mode = Mode.SYSTEM, val opacity: Float = 1f, val buddy: Boolean = true,
        val colors: List<Int> = Palettes.duo[0].colors, val blend: Blend = Blend.DIAGONAL)

    class Palette(val name: String, val colors: List<Int>)

    /** Ready-made colours: one, two and three at a time. */
    object Palettes {
        private fun c(vararg hex: Long) = hex.map { it.toInt() }
        val solo = listOf(
            Palette("午夜黑", c(0xFF1C1C1E)), Palette("石墨", c(0xFF3A3A3C)), Palette("霧白", c(0xFFF2F2F7)), Palette("海軍藍", c(0xFF0E2A47)),
            Palette("森林綠", c(0xFF1F4D3A)), Palette("酒紅", c(0xFF5B2A45)), Palette("珊瑚", c(0xFFFF7F6E)), Palette("薰衣草", c(0xFFB9A7F5)),
            Palette("薄荷", c(0xFF9EE6CF)), Palette("奶茶", c(0xFFD9C2A7)), Palette("天藍", c(0xFF5AB0FF)), Palette("檸檬", c(0xFFFFE066)),
            Palette("櫻花", c(0xFFFFC4D6)), Palette("橄欖", c(0xFF6B7F3A)), Palette("可可", c(0xFF5A3E36)), Palette("湖水綠", c(0xFF2EC4B6)))
        val duo = listOf(
            Palette("日落", c(0xFFFF7E5F, 0xFFFEB47B)), Palette("海洋", c(0xFF2193B0, 0xFF6DD5ED)), Palette("極光", c(0xFF00C9A7, 0xFF845EC2)),
            Palette("莓果", c(0xFFC33764, 0xFF1D2671)), Palette("蜜桃汽水", c(0xFFFFDEE9, 0xFFB5FFFC)), Palette("森林", c(0xFF134E5E, 0xFF71B280)),
            Palette("葡萄", c(0xFF41295A, 0xFF2F0743)), Palette("晨曦", c(0xFFFAD0C4, 0xFFFFD1FF)), Palette("深海", c(0xFF0F2027, 0xFF2C5364)),
            Palette("橘子汽水", c(0xFFF7971E, 0xFFFFD200)), Palette("青檸", c(0xFFA8E063, 0xFF56AB2F)), Palette("紫羅蘭", c(0xFF8E2DE2, 0xFF4A00E0)),
            Palette("玫瑰", c(0xFFF4C4F3, 0xFFFC67FA)), Palette("冰川", c(0xFFE0EAFC, 0xFFCFDEF3)), Palette("暮光", c(0xFF283C86, 0xFF45A247)),
            Palette("焦糖", c(0xFFB06AB3, 0xFF4568DC)))
        val trio = listOf(
            Palette("夏日", c(0xFFF6D365, 0xFFFDA085, 0xFFF76B8A)), Palette("星空", c(0xFF0F0C29, 0xFF302B63, 0xFF24243E)),
            Palette("糖果", c(0xFFFF9A9E, 0xFFFECFEF, 0xFFA1C4FD)), Palette("晚霞", c(0xFF355C7D, 0xFF6C5B7B, 0xFFC06C84)),
            Palette("霓虹", c(0xFFFC466B, 0xFF3F5EFB, 0xFF00DBDE)), Palette("冰晶", c(0xFFE0EAFC, 0xFFCFDEF3, 0xFFA1C4FD)),
            Palette("孔雀", c(0xFF134E5E, 0xFF1A9C8D, 0xFFC6EA8D)), Palette("秋楓", c(0xFF8E0E00, 0xFFE65C00, 0xFFF9D423)),
            Palette("薰衣草田", c(0xFFE0C3FC, 0xFF8EC5FC, 0xFFB8F2E6)), Palette("熱帶", c(0xFFFF5F6D, 0xFFFFC371, 0xFF47CF73)),
            Palette("北極光", c(0xFF00F260, 0xFF0575E6, 0xFF4B2E83)), Palette("玫瑰金", c(0xFFB76E79, 0xFFE8C3A8, 0xFFF7E7CE)))
        /** The colours to mix your own from. */
        val swatches = c(0xFFFFFFFF, 0xFFF2F2F7, 0xFFC7C7CC, 0xFF8E8E93, 0xFF3A3A3C, 0xFF1C1C1E, 0xFF000000, 0xFF0E2A47,
            0xFF1D4ED8, 0xFF2F8DEB, 0xFF5AB0FF, 0xFF6DD5ED, 0xFF2EC4B6, 0xFF00C9A7, 0xFF1F4D3A, 0xFF56AB2F,
            0xFFA8E063, 0xFFC6EA8D, 0xFFFFE066, 0xFFFFD200, 0xFFF7971E, 0xFFFF7E5F, 0xFFFF7F6E, 0xFFFF453A,
            0xFFC33764, 0xFF5B2A45, 0xFFFC67FA, 0xFFFFC4D6, 0xFFB9A7F5, 0xFF845EC2, 0xFF4A00E0, 0xFF5A3E36)
    }

    /** The colours one widget is drawn with. */
    internal data class Colors(val top: Int, val bottom: Int, val fg: Int, val sub: Int, val line: Int, val track: Int, val blue: Int,
        val dark: Boolean, val clear: Boolean, val palette: Q3Resources.Palette, val stops: List<Int> = emptyList(), val blend: Blend = Blend.VERTICAL)

    /** How light a colour looks (0 black … 1 white). */
    fun luminance(c: Int): Double {
        fun ch(v: Int) = (v / 255.0).let { if (it <= .03928) it / 12.92 else Math.pow((it + .055) / 1.055, 2.4) }
        return .2126 * ch((c shr 16) and 255) + .7152 * ch((c shr 8) and 255) + .0722 * ch(c and 255)
    }

    private const val MODE = "widget_card_mode"
    private const val OPACITY = "widget_card_opacity"
    private const val COLORS = "widget_card_colors"
    private const val BLEND = "widget_card_blend"

    fun read(ctx: Context): Settings = ctx.getSharedPreferences("thinn_settings", 0).let { p ->
        val mode = if (p.contains(MODE)) Mode.entries.getOrElse(p.getInt(MODE, 0)) { Mode.SYSTEM } else migrate(p)
        val opacity = if (p.contains(OPACITY)) p.getFloat(OPACITY, 1f)
            else if (p.getInt("widget_bg_mode", 0) == WidgetStyle.Mode.SOLID.ordinal) p.getFloat("widget_bg_alpha", 1f) else 1f
        val legacy = p.getInt("widget_bg_color", WidgetStyle.COLORS[0])
        val colors = p.getString(COLORS, null)?.split(',')?.mapNotNull { it.trim().toLongOrNull(16)?.toInt() }?.take(3)?.takeIf { it.isNotEmpty() }
            ?: if (!p.contains(MODE) && p.getInt("widget_bg_mode", 0) == WidgetStyle.Mode.SOLID.ordinal) listOf(legacy) else Palettes.duo[0].colors
        Settings(mode, opacity.coerceIn(.3f, 1f), p.getBoolean("widget_buddy_visible", true), colors,
            Blend.entries.getOrElse(p.getInt(BLEND, 0)) { Blend.DIAGONAL })
    }

    /** The r88 appearance (自動 / 磨砂玻璃 / 純色 / 透明) carried over to the closest new look. */
    private fun migrate(p: android.content.SharedPreferences): Mode = when (WidgetStyle.Mode.entries.getOrElse(p.getInt("widget_bg_mode", 0)) { WidgetStyle.Mode.AUTO }) {
        WidgetStyle.Mode.AUTO, WidgetStyle.Mode.GLASS -> Mode.SYSTEM
        // A colour chosen before r89 is kept as it was.
        WidgetStyle.Mode.SOLID -> Mode.CUSTOM
        WidgetStyle.Mode.CLEAR -> Mode.CLEAR
    }

    fun save(ctx: Context, s: Settings) {
        ctx.getSharedPreferences("thinn_settings", 0).edit().putInt(MODE, s.mode.ordinal).putFloat(OPACITY, s.opacity.coerceIn(.3f, 1f))
            .putBoolean("widget_buddy_visible", s.buddy).putInt(BLEND, s.blend.ordinal)
            .putString(COLORS, s.colors.take(3).joinToString(",") { "%08X".format(it) }).apply()
        runCatching { WidgetSync.refreshCached(ctx) }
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
            Mode.CUSTOM -> {
                val stops = s.colors.ifEmpty { Palettes.duo[0].colors }.take(3)
                // Dark words on light colours, white words on deep ones (judged on the blend as a whole).
                val light = stops.map { luminance(it) }.average() > .42
                if (light) Colors(alpha(stops.first(), a), alpha(stops.last(), a), 0xFF111214.toInt(), 0xB3111214.toInt(), 0x1F000000, 0x24000000,
                    0xFF1A6FD1.toInt(), dark = false, clear = false, palette = Q3Resources.Palette.LIGHT, stops = stops.map { alpha(it, a) }, blend = s.blend)
                else Colors(alpha(stops.first(), a), alpha(stops.last(), a), 0xFFFFFFFF.toInt(), 0xD9FFFFFF.toInt(), 0x33FFFFFF, 0x3DFFFFFF,
                    0xFFBFE0FF.toInt(), dark = true, clear = false, palette = Q3Resources.Palette.DARK, stops = stops.map { alpha(it, a) }, blend = s.blend)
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

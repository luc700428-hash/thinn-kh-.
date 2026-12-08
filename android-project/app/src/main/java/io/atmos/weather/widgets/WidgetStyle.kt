package io.atmos.weather.widgets

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF

/**
 * 小工具外觀: how every widget's card is drawn, chosen in 設定 → 小工具與動態島.
 *  - 自動: each widget keeps its own look (live sky, dark, tinted or glass)
 *  - 磨砂玻璃: frosted glass for all
 *  - 純色: one solid colour, with adjustable opacity
 *  - 透明: no card at all, only the content (text gets a soft shadow so it reads on any wallpaper)
 */
object WidgetStyle {
    enum class Mode(val label: String) { AUTO("自動"), GLASS("磨砂玻璃"), SOLID("純色"), CLEAR("透明") }
    enum class Ink(val label: String) { AUTO("自動"), LIGHT("白字"), DARK("黑字") }

    /** Colours offered for 純色 (ARGB, fully opaque; opacity is a separate setting). */
    val COLORS = listOf(0xFF1C1C1E.toInt(), 0xFFFFFFFF.toInt(), 0xFF0E2A47.toInt(), 0xFF1F4D3A.toInt(), 0xFF5B2A45.toInt(),
        0xFFF4E9D8.toInt(), 0xFFDCEBF7.toInt(), 0xFFF6DCE4.toInt(), 0xFFE5F0D8.toInt(), 0xFF3A2E5C.toInt(), 0xFF6B3E26.toInt(), 0xFF2E3440.toInt())

    /**
     * [glassOpacity]: how much of the wallpaper the glass lets through (0 = clearest, 1 = densest).
     * [frost]: how milky and grainy the glass is, like frosted glass.
     */
    data class Settings(val mode: Mode = Mode.AUTO, val color: Int = COLORS[0], val alpha: Float = .86f, val ink: Ink = Ink.AUTO, val buddy: Boolean = true,
        val glassOpacity: Float = .66f, val frost: Float = .3f)

    fun read(ctx: Context): Settings = ctx.getSharedPreferences("thinn_settings", 0).let { p ->
        Settings(Mode.entries.getOrElse(p.getInt("widget_bg_mode", 0)) { Mode.AUTO }, p.getInt("widget_bg_color", COLORS[0]),
            p.getFloat("widget_bg_alpha", .86f).coerceIn(.15f, 1f), Ink.entries.getOrElse(p.getInt("widget_ink", 0)) { Ink.AUTO },
            p.getBoolean("widget_buddy_visible", true),
            p.getFloat("widget_glass_opacity", p.getFloat("v4_opacity", .66f)).coerceIn(0f, 1f), p.getFloat("widget_glass_frost", .3f).coerceIn(0f, 1f))
    }

    fun save(ctx: Context, s: Settings) {
        ctx.getSharedPreferences("thinn_settings", 0).edit().putInt("widget_bg_mode", s.mode.ordinal).putInt("widget_bg_color", s.color)
            .putFloat("widget_bg_alpha", s.alpha).putInt("widget_ink", s.ink.ordinal).putBoolean("widget_buddy_visible", s.buddy)
            .putFloat("widget_glass_opacity", s.glassOpacity.coerceIn(0f, 1f)).putFloat("widget_glass_frost", s.frost.coerceIn(0f, 1f)).apply()
        WidgetSync.refreshCached(ctx)
    }

    private fun light(c: Int): Boolean {
        val r = (c shr 16) and 255; val g = (c shr 8) and 255; val b = c and 255
        return .299 * r + .587 * g + .114 * b > 150
    }

    /** Text colours for 純色 and 透明 (other modes keep their own palettes). */
    fun palette(s: Settings, wallpaperDark: Boolean, accent: Int): WidgetGlassRenderer.Palette {
        val darkInk = when (s.ink) {
            Ink.LIGHT -> false; Ink.DARK -> true
            Ink.AUTO -> if (s.mode == Mode.SOLID) light(s.color) && s.alpha > .45f else !wallpaperDark
        }
        val ink = if (darkInk) 0xFF1C1C1E.toInt() else 0xFFFFFFFF.toInt()
        val soft = if (darkInk) 0xB31C1C1E.toInt() else 0xD9FFFFFF.toInt()
        val bg = (s.color and 0xFFFFFF) or ((s.alpha * 255).toInt().coerceIn(0, 255) shl 24)
        return WidgetGlassRenderer.Palette(if (s.mode == Mode.SOLID) bg else 0, if (s.mode == Mode.SOLID) bg else 0, ink, soft, accent)
    }

    /** The card for 純色 (a rounded rectangle) or 透明 (nothing). */
    fun background(width: Int, height: Int, corner: Float, s: Settings): Bitmap {
        val w = width.coerceIn(1, 640); val h = height.coerceIn(1, 640)
        val k = w.toFloat() / width.coerceAtLeast(1)
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        if (s.mode == Mode.SOLID) {
            val c = (s.color and 0xFFFFFF) or ((s.alpha * 255).toInt().coerceIn(0, 255) shl 24)
            Canvas(out).drawRoundRect(RectF(0f, 0f, w.toFloat(), h.toFloat()), corner * k, corner * k, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = c })
        }
        return out
    }
}

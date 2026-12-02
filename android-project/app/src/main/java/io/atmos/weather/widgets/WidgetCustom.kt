package io.atmos.weather.widgets

import android.content.Context
import android.graphics.Typeface

/**
 * 小工具進階自訂: the many small choices on top of 外觀 (WidgetStyle), saved per phone and applied
 * to every widget that can use them. Defaults reproduce the widgets exactly as they were.
 */
object WidgetCustom {
    enum class Corner(val label: String, val dp: Float?) { AUTO("自動", null), SQUARE("方角", 6f), SOFT("圓角", 18f), ROUND("大圓角", 30f) }
    enum class NumberFont(val label: String) { STANDARD("標準"), ROUNDED("圓潤"), LIGHT("纖細"), CONDENSED("窄體"), MONO("等寬"), SERIF("襯線") }
    enum class Accent(val label: String, val start: Int, val end: Int) {
        SUNSET("暖陽", 0xFFFFE08A.toInt(), 0xFFFF9F6B.toInt()), OCEAN("海藍", 0xFF9EDCFF.toInt(), 0xFF3D8BEA.toInt()),
        MINT("薄荷", 0xFFB8F5D2.toInt(), 0xFF34C38F.toInt()), SAKURA("櫻花", 0xFFFFD1E0.toInt(), 0xFFFF7AA8.toInt()),
        LAVENDER("薰衣草", 0xFFE3D5FF.toInt(), 0xFF9B7BFF.toInt()), SNOW("純白", 0xFFFFFFFF.toInt(), 0xFFE6E9EE.toInt())
    }
    enum class Backdrop(val label: String) { SKY("天空"), DUSK("暮色"), NIGHT("深夜"), PAPER("紙白"), THEME("主題色"), CLEAR("透明") }
    enum class BuddySize(val label: String, val scale: Float) { SMALL("小", .8f), MEDIUM("中", 1f), LARGE("大", 1.25f) }
    enum class Side(val label: String) { RIGHT("右邊"), LEFT("左邊") }
    enum class Tap(val label: String) { APP("打開 App"), RADAR("雷達回波"), ALERTS("警特報"), EARTHQUAKE("地震中心"), REFRESH("立即更新") }
    enum class Clock(val label: String) { SYSTEM("跟隨系統"), H12("12 小時"), H24("24 小時") }
    enum class Privacy(val label: String) { NEVER("不隱藏"), LOCKED("只在鎖定畫面隱藏"), ALWAYS("一律隱藏") }

    data class Settings(
        val corner: Corner = Corner.AUTO,
        val shadow: Boolean = true,
        val numbers: NumberFont = NumberFont.STANDARD,
        val accent: Accent = Accent.SUNSET,
        val backdrop: Backdrop = Backdrop.SKY,
        val dim: Float = 0f,
        val hours: Int = 5,
        val showFeels: Boolean = true,
        val showCurve: Boolean = true,
        val showRain: Boolean = true,
        val showGlyphs: Boolean = true,
        val showUpdated: Boolean = true,
        val showCity: Boolean = true,
        val showCondition: Boolean = true,
        val buddySize: BuddySize = BuddySize.MEDIUM,
        val buddySide: Side = Side.RIGHT,
        val tap: Tap = Tap.APP,
        val clock: Clock = Clock.SYSTEM,
        val clockScale: Float = 1f,
        val showDate: Boolean = true,
        val hidePersonal: Privacy = Privacy.LOCKED,
        val hidePlace: Privacy = Privacy.NEVER,
        val note: String = "",
    )

    private fun <E : Enum<E>> pick(all: List<E>, i: Int, d: E) = all.getOrElse(i) { d }

    fun read(ctx: Context): Settings = ctx.getSharedPreferences("thinn_settings", 0).let { p ->
        val d = Settings()
        Settings(
            pick(Corner.entries, p.getInt("wc_corner", 0), d.corner), p.getBoolean("wc_shadow", true),
            pick(NumberFont.entries, p.getInt("wc_numbers", 0), d.numbers), pick(Accent.entries, p.getInt("wc_accent", 0), d.accent),
            pick(Backdrop.entries, p.getInt("wc_backdrop", 0), d.backdrop), p.getFloat("wc_dim", 0f).coerceIn(0f, .6f),
            p.getInt("wc_hours", 5).coerceIn(3, 8), p.getBoolean("wc_feels", true), p.getBoolean("wc_curve", true),
            p.getBoolean("wc_rain", true), p.getBoolean("wc_glyphs", true), p.getBoolean("wc_updated", true),
            p.getBoolean("wc_city", true), p.getBoolean("wc_condition", true),
            pick(BuddySize.entries, p.getInt("wc_buddy_size", 1), d.buddySize), pick(Side.entries, p.getInt("wc_buddy_side", 0), d.buddySide),
            pick(Tap.entries, p.getInt("wc_tap", 0), d.tap), pick(Clock.entries, p.getInt("wc_clock", 0), d.clock),
            p.getFloat("wc_clock_scale", 1f).coerceIn(.8f, 1.5f), p.getBoolean("wc_date", true),
            pick(Privacy.entries, p.getInt("wc_hide_personal", 1), d.hidePersonal), pick(Privacy.entries, p.getInt("wc_hide_place", 0), d.hidePlace),
            p.getString("wc_note", "")?.take(40) ?: "")
    }

    fun save(ctx: Context, s: Settings) {
        ctx.getSharedPreferences("thinn_settings", 0).edit()
            .putInt("wc_corner", s.corner.ordinal).putBoolean("wc_shadow", s.shadow).putInt("wc_numbers", s.numbers.ordinal)
            .putInt("wc_accent", s.accent.ordinal).putInt("wc_backdrop", s.backdrop.ordinal).putFloat("wc_dim", s.dim)
            .putInt("wc_hours", s.hours).putBoolean("wc_feels", s.showFeels).putBoolean("wc_curve", s.showCurve)
            .putBoolean("wc_rain", s.showRain).putBoolean("wc_glyphs", s.showGlyphs).putBoolean("wc_updated", s.showUpdated)
            .putBoolean("wc_city", s.showCity).putBoolean("wc_condition", s.showCondition)
            .putInt("wc_buddy_size", s.buddySize.ordinal).putInt("wc_buddy_side", s.buddySide.ordinal).putInt("wc_tap", s.tap.ordinal)
            .putInt("wc_clock", s.clock.ordinal).putFloat("wc_clock_scale", s.clockScale).putBoolean("wc_date", s.showDate)
            .putInt("wc_hide_personal", s.hidePersonal.ordinal).putInt("wc_hide_place", s.hidePlace.ordinal).putString("wc_note", s.note.take(40))
            .apply()
        WidgetSync.refreshCached(ctx)
    }

    /** Corner radius in dp for a widget of [wDp] × [hDp]. */
    fun cornerDp(s: Settings, wDp: Float, hDp: Float): Float = s.corner.dp ?: minOf(26f, wDp * .16f, hDp * .16f)

    /** The typeface for the big numbers. */
    fun typeface(s: Settings, bold: Boolean): Typeface = when (s.numbers) {
        NumberFont.STANDARD -> Typeface.create("sans-serif", if (bold) Typeface.BOLD else Typeface.NORMAL)
        NumberFont.ROUNDED -> Typeface.create(Typeface.create("sans-serif-rounded", Typeface.NORMAL).takeIf { it != Typeface.DEFAULT } ?: Typeface.create("sans-serif-medium", Typeface.NORMAL),
            if (bold) Typeface.BOLD else Typeface.NORMAL)
        NumberFont.LIGHT -> Typeface.create("sans-serif-light", Typeface.NORMAL)
        NumberFont.CONDENSED -> Typeface.create("sans-serif-condensed", if (bold) Typeface.BOLD else Typeface.NORMAL)
        NumberFont.MONO -> Typeface.create(Typeface.MONOSPACE, if (bold) Typeface.BOLD else Typeface.NORMAL)
        NumberFont.SERIF -> Typeface.create(Typeface.SERIF, if (bold) Typeface.BOLD else Typeface.NORMAL)
    }

    /** The card colours for picture widgets ([sky] is the live-weather sky). */
    fun backdrop(s: Settings, sky: IntArray, themeArgb: Int): IntArray = when (s.backdrop) {
        Backdrop.SKY -> sky
        Backdrop.DUSK -> intArrayOf(0xFF2B2550.toInt(), 0xFF7A4B7E.toInt(), 0xFFE39A7B.toInt())
        Backdrop.NIGHT -> intArrayOf(0xFF0B0F1A.toInt(), 0xFF161C2B.toInt(), 0xFF222A3D.toInt())
        Backdrop.PAPER -> intArrayOf(0xFFF7F4EE.toInt(), 0xFFEFEAE0.toInt(), 0xFFE6DFD2.toInt())
        Backdrop.THEME -> intArrayOf(themeArgb, blend(themeArgb, 0xFF000000.toInt(), .25f), blend(themeArgb, 0xFF000000.toInt(), .45f))
        Backdrop.CLEAR -> intArrayOf(0, 0, 0)
    }

    /** Text on 紙白 is dark; on everything else it is white. */
    fun darkInk(s: Settings) = s.backdrop == Backdrop.PAPER

    private fun blend(a: Int, b: Int, t: Float): Int {
        fun ch(x: Int, sh: Int) = (x shr sh) and 255
        fun mix(sh: Int) = (ch(a, sh) + (ch(b, sh) - ch(a, sh)) * t).toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (mix(16) shl 16) or (mix(8) shl 8) or mix(0)
    }

    /** Hide [hidePersonal]/[hidePlace] here? [locked]: the widget sits on the lock screen. */
    fun hides(p: Privacy, locked: Boolean) = p == Privacy.ALWAYS || (p == Privacy.LOCKED && locked)

    /** The same data with alarm and to-do titles, and optionally the place, kept private. */
    fun private(d: OpticalWidgetData, s: Settings, locked: Boolean): OpticalWidgetData {
        var out = d
        if (hides(s.hidePersonal, locked)) out = out.copy(
            alarm = if (d.alarmAt != null) d.alarm.substringBefore(" · ") + " · 鬧鐘" else d.alarm,
            task = if (d.task.contains(" · ")) d.task.substringBefore(" · ") + " · 私人事項" else d.task)
        if (hides(s.hidePlace, locked)) out = out.copy(city = "目前位置")
        return out
    }

    /** What a tap on the widget opens. */
    fun tapIntent(ctx: Context, s: Settings): android.content.Intent =
        android.content.Intent(ctx, io.atmos.weather.MainActivity::class.java).apply {
            when (s.tap) {
                Tap.RADAR -> putExtra("open_radar", true)
                Tap.ALERTS -> putExtra("open_alerts", true)
                Tap.EARTHQUAKE -> putExtra("open_earthquake_center", true)
                Tap.REFRESH -> putExtra("widget_refresh", true)
                Tap.APP -> {}
            }
        }
}

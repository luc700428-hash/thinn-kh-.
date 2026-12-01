package io.atmos.weather.transit

import android.content.Context
import android.media.ToneGenerator

/**
 * 駕車模式的聲音: the chime before each alert, the voice's speed and pitch, how loud, and how early
 * to warn. Kept with the app's settings and read each time the voice starts.
 */
object DriveSound {
    enum class Chime(val label: String, val tone: Int?, val ms: Int) {
        BEEP("嗶嗶", ToneGenerator.TONE_PROP_BEEP2, 180), DING("叮咚", ToneGenerator.TONE_PROP_ACK, 260),
        RADAR("雷達", ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 380), SOFT("輕柔", ToneGenerator.TONE_CDMA_PIP, 200),
        TRIPLE("三連音", ToneGenerator.TONE_SUP_CONFIRM, 420), ALARM("警示", ToneGenerator.TONE_CDMA_HIGH_PBX_SS, 450), NONE("無提示音", null, 0)
    }
    enum class Pace(val label: String, val rate: Float) { SLOW("慢", .85f), NORMAL("標準", 1f), FAST("快", 1.2f) }
    enum class Pitch(val label: String, val pitch: Float) { LOW("低沉", .85f), NORMAL("標準", 1f), HIGH("清亮", 1.15f) }
    enum class Early(val label: String, val metres: Int) { NEAR("600 公尺", 600), NORMAL("1 公里", 1000), FAR("1.5 公里", 1500) }

    data class Settings(val chime: Chime = Chime.BEEP, val pace: Pace = Pace.NORMAL, val pitch: Pitch = Pitch.NORMAL,
                        val volume: Int = 70, val early: Early = Early.NORMAL, val slowDown: Boolean = true, val overSpeedBeep: Boolean = true)

    fun read(ctx: Context): Settings = ctx.getSharedPreferences("thinn_settings", 0).let { p ->
        Settings(Chime.entries.getOrElse(p.getInt("drive_chime", 0)) { Chime.BEEP }, Pace.entries.getOrElse(p.getInt("drive_pace", 1)) { Pace.NORMAL },
            Pitch.entries.getOrElse(p.getInt("drive_pitch", 1)) { Pitch.NORMAL }, p.getInt("drive_volume", 70).coerceIn(10, 100),
            Early.entries.getOrElse(p.getInt("drive_early", 1)) { Early.NORMAL }, p.getBoolean("drive_slow_down", true), p.getBoolean("drive_over_beep", true))
    }

    fun save(ctx: Context, s: Settings) {
        ctx.getSharedPreferences("thinn_settings", 0).edit().putInt("drive_chime", s.chime.ordinal).putInt("drive_pace", s.pace.ordinal)
            .putInt("drive_pitch", s.pitch.ordinal).putInt("drive_volume", s.volume).putInt("drive_early", s.early.ordinal)
            .putBoolean("drive_slow_down", s.slowDown).putBoolean("drive_over_beep", s.overSpeedBeep).apply()
    }
}

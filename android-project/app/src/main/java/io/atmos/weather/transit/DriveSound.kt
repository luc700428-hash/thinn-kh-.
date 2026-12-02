package io.atmos.weather.transit

import android.content.Context

/**
 * 駕車模式的聲音: the chime before each alert, the voice's speed and pitch, how loud, and how early
 * to warn. Kept with the app's settings and read each time the voice starts.
 */
object DriveSound {
    /**
     * Original chimes recorded for thinn-khì (tools: glass bells and a marimba with soft attacks
     * and natural decay), replacing the old telephone tones that sounded harsh in a car.
     */
    enum class Chime(val label: String, val sound: Int?) {
        BEEP("晶亮雙音", io.atmos.weather.R.raw.drive_chime_beep), DING("叮咚", io.atmos.weather.R.raw.drive_chime_ding),
        RADAR("三聲提示", io.atmos.weather.R.raw.drive_chime_radar), SOFT("木琴", io.atmos.weather.R.raw.drive_chime_soft),
        TRIPLE("上行和弦", io.atmos.weather.R.raw.drive_chime_triple), ALARM("警示", io.atmos.weather.R.raw.drive_chime_alarm), NONE("無提示音", null)
    }
    /** How much the voice says: everything, the usual, the bare minimum, or chimes only (no voice). */
    enum class Style(val label: String) { DETAILED("詳細"), NORMAL("普通"), BRIEF("精簡"), TONES("只有音效") }
    enum class Pace(val label: String, val rate: Float) { SLOW("慢", .85f), NORMAL("標準", 1f), FAST("快", 1.2f) }
    enum class Pitch(val label: String, val pitch: Float) { LOW("低沉", .85f), NORMAL("標準", 1f), HIGH("清亮", 1.15f) }
    enum class Early(val label: String, val metres: Int) { NEAR("600 公尺", 600), NORMAL("1 公里", 1000), FAR("1.5 公里", 1500) }

    data class Settings(val chime: Chime = Chime.BEEP, val pace: Pace = Pace.NORMAL, val pitch: Pitch = Pitch.NORMAL,
                        val volume: Int = 70, val early: Early = Early.NORMAL, val slowDown: Boolean = true, val overSpeedBeep: Boolean = true,
                        /** Ticks that speed up over the last 200 m, as radar detectors do. */
                        val approachTicks: Boolean = true,
                        /** "已通過" after each camera and the zone summary at its end. */
                        val passed: Boolean = true,
                        val style: Style = Style.NORMAL,
                        /** The heading-up map beside the speed, and the marker on it. */
                        val map: Boolean = true, val arrow: DriveMap.Arrow = DriveMap.Arrow.NAV, val look: DriveMap.Look = DriveMap.Look.AUTO, val tilt: Boolean = true)

    fun read(ctx: Context): Settings = ctx.getSharedPreferences("thinn_settings", 0).let { p ->
        Settings(Chime.entries.getOrElse(p.getInt("drive_chime", 0)) { Chime.BEEP }, Pace.entries.getOrElse(p.getInt("drive_pace", 1)) { Pace.NORMAL },
            Pitch.entries.getOrElse(p.getInt("drive_pitch", 1)) { Pitch.NORMAL }, p.getInt("drive_volume", 70).coerceIn(10, 100),
            Early.entries.getOrElse(p.getInt("drive_early", 1)) { Early.NORMAL }, p.getBoolean("drive_slow_down", true), p.getBoolean("drive_over_beep", true),
            p.getBoolean("drive_approach_ticks", true), p.getBoolean("drive_passed_voice", true),
            Style.entries.getOrElse(p.getInt("drive_voice_style", 1)) { Style.NORMAL },
            p.getBoolean("drive_map", true), DriveMap.Arrow.entries.getOrElse(p.getInt("drive_arrow", 0)) { DriveMap.Arrow.NAV },
            p.getString("drive_map_look_name", null)?.let { n -> DriveMap.Look.entries.firstOrNull { it.name == n } } ?: DriveMap.Look.AUTO,
            p.getBoolean("drive_map_3d", true))
    }

    fun save(ctx: Context, s: Settings) {
        ctx.getSharedPreferences("thinn_settings", 0).edit().putInt("drive_chime", s.chime.ordinal).putInt("drive_pace", s.pace.ordinal)
            .putInt("drive_pitch", s.pitch.ordinal).putInt("drive_volume", s.volume).putInt("drive_early", s.early.ordinal)
            .putBoolean("drive_slow_down", s.slowDown).putBoolean("drive_over_beep", s.overSpeedBeep)
            .putBoolean("drive_approach_ticks", s.approachTicks).putBoolean("drive_passed_voice", s.passed)
            .putInt("drive_voice_style", s.style.ordinal).putBoolean("drive_map", s.map).putInt("drive_arrow", s.arrow.ordinal).putString("drive_map_look_name", s.look.name).putBoolean("drive_map_3d", s.tilt).apply()
    }

    /**
     * Plays the chimes the way navigation apps do: as navigation guidance, so music and podcasts
     * duck for a moment instead of being cut, and in the car's speakers over Bluetooth.
     */
    class Player(ctx: Context, private val volume: Int) {
        private val app = ctx.applicationContext
        private val attributes = android.media.AudioAttributes.Builder()
            .setUsage(android.media.AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
            .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
        private val pool = android.media.SoundPool.Builder().setMaxStreams(2).setAudioAttributes(attributes).build()
        private val loaded = HashMap<Int, Int>()
        private val ready = java.util.Collections.synchronizedSet(HashSet<Int>())
        private val audio = app.getSystemService(android.media.AudioManager::class.java)
        private val focus = android.media.AudioFocusRequest.Builder(android.media.AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
            .setAudioAttributes(attributes).build()
        init {
            pool.setOnLoadCompleteListener { _, id, status -> if (status == 0) ready += id }
            (Chime.entries.mapNotNull { it.sound } + io.atmos.weather.R.raw.drive_overspeed + io.atmos.weather.R.raw.drive_tick).forEach { res -> loaded[res] = pool.load(app, res, 1) }
        }
        fun play(res: Int?) {
            val id = res?.let { loaded[it] } ?: return
            if (id !in ready) return
            val v = (volume / 100f).coerceIn(.1f, 1f)
            pool.play(id, v, v, 1, 0, 1f)
        }
        /** Ducks other audio while the voice speaks. */
        fun duck() { runCatching { audio?.requestAudioFocus(focus) } }
        fun release() { runCatching { audio?.abandonAudioFocusRequest(focus) } }
        fun close() { release(); runCatching { pool.release() } }
        val attributesForSpeech get() = attributes
    }
}

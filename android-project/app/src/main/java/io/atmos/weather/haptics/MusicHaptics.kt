package io.atmos.weather.haptics

import android.content.Context
import android.media.AudioAttributes
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import java.io.DataInputStream

/** The beats of one tune: when (ms from its start) and how hard (0 to 1). */
class BeatScore(val lengthMs: Int, val at: IntArray, val strength: FloatArray) {
    companion object {
        @Volatile private var all: Map<String, BeatScore>? = null

        /** Beats of a bundled tune (tools/make_beat_scores.py), or null for the user's own music. */
        fun of(context: Context, resource: Int): BeatScore? = runCatching {
            table(context)[context.resources.getResourceEntryName(resource)]?.takeIf { it.at.isNotEmpty() }
        }.getOrNull()

        private fun table(context: Context): Map<String, BeatScore> = all ?: synchronized(this) {
            all ?: context.assets.open("haptics/beats.bin").use(::parse).also { all = it }
        }

        internal fun parse(stream: java.io.InputStream): Map<String, BeatScore> {
            val d = DataInputStream(stream.buffered())
            require(d.readInt() == 0x54484231) { "not a beat file" } // "THB1"
            return List(d.readUnsignedShort()) {
                val name = ByteArray(d.readUnsignedShort()).also(d::readFully).toString(Charsets.UTF_8)
                val length = d.readInt(); val n = d.readUnsignedShort()
                val at = IntArray(n); val strength = FloatArray(n); var t = 0
                for (i in 0 until n) { t += d.readUnsignedShort(); at[i] = t; strength[i] = d.readUnsignedByte() / 255f }
                name to BeatScore(length, at, strength)
            }.toMap()
        }
    }
}

/**
 * 26.1: vibrates with a looping tune. A few seconds of beats are sent at a time, always worked out
 * from where the player really is, so the vibration never drifts from the drums; between far-apart
 * beats of a quiet passage it adds soft ones, because an alarm must still wake you.
 */
class MusicHaptics private constructor(private val vibrator: Vibrator, private val score: BeatScore, private val strong: Boolean,
                                       private val position: () -> Int?) {
    private val handler = Handler(Looper.getMainLooper())
    private var closed = false
    private val step = object : Runnable {
        override fun run() {
            if (closed) return
            val now = position() ?: return
            val (timings, amplitudes) = window(score, now, WINDOW_MS, strong)
            runCatching { send(VibrationEffect.createWaveform(timings, amplitudes, -1)) }
            handler.postDelayed(this, WINDOW_MS.toLong())
        }
    }

    private fun send(effect: VibrationEffect) {
        if (Build.VERSION.SDK_INT >= 33) vibrator.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM))
        else @Suppress("DEPRECATION") vibrator.vibrate(effect, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build())
    }

    fun close() { if (closed) return; closed = true; handler.removeCallbacks(step); runCatching { vibrator.cancel() } }

    companion object {
        internal const val WINDOW_MS = 4000
        /** Never quieter than this for longer: a sleeper needs it. */
        internal const val LONGEST_REST_MS = 900

        /** Starts with the tune of [resource]; null when its beats are not known, the setting is off or there is no motor. */
        fun start(context: Context, resource: Int, position: () -> Int?): MusicHaptics? {
            val settings = HapticSettings.load(context)
            if (!settings.music) return null
            val vibrator = (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator?.takeIf { it.hasVibrator() } ?: return null
            val score = BeatScore.of(context, resource) ?: return null
            return MusicHaptics(vibrator, score, settings.strong, position).also { it.step.run() }
        }

        /** The waveform (pause, pulse, pause, pulse…) for [span] ms of the looping tune from [from]. */
        internal fun window(score: BeatScore, from: Int, span: Int, strong: Boolean): Pair<LongArray, IntArray> {
            val length = score.lengthMs.coerceAtLeast(1)
            val start = Math.floorMod(from, length)
            // The beats of this window, across the loop's seam when it falls inside.
            val beats = ArrayList<Pair<Int, Float>>()
            var lap = 0
            while (lap * length < start + span) {
                for (i in score.at.indices) { val t = lap * length + score.at[i] - start; if (t in 0 until span) beats += t to score.strength[i] }
                lap++
            }
            val filled = ArrayList<Pair<Int, Float>>(); var last = 0
            for ((t, s) in beats + (span to 0f)) {
                while (t - last > LONGEST_REST_MS) { last += LONGEST_REST_MS * 2 / 3; filled += last to .35f }
                if (t < span) { filled += t to s; last = t }
            }
            val timings = ArrayList<Long>(); val amplitudes = ArrayList<Int>(); var end = 0
            filled.forEachIndexed { i, (t, s) ->
                val room = (filled.getOrNull(i + 1)?.first ?: span) - t
                val pulse = ((if (strong) 48 + 84 * s else 18 + 40 * s).toInt()).coerceAtMost(room - 28).coerceAtLeast(12)
                timings += (t - end).coerceAtLeast(0).toLong(); amplitudes += 0
                timings += pulse.toLong(); amplitudes += (if (strong) 150 + 105 * s else 70 + 150 * s).toInt().coerceIn(1, 255)
                end = maxOf(end, t) + pulse
            }
            return timings.toLongArray() to amplitudes.toIntArray()
        }
    }
}

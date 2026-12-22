package io.atmos.weather.haptics

import android.content.Context
import android.media.AudioManager
import android.os.PowerManager
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Fine-grained adaptive haptics: prefer the device's calibrated haptic primitives.
 * Fine motor support is hardware-specific. Every event has a safe amplitude fallback.
 * This engine is only invoked by foreground UI interactions / sampled weather frames.
 */
class HapticEngine(context: Context) {
    /**
     * 26.1: a whole vocabulary, so every kind of moment has a feel of its own (asked for on
     * 2026-12-22: crisp and strong like the best game apps). TAP to ALERT are the originals;
     * SELECT is a detent, TOGGLE_ON/OFF latch, SUCCESS rises in two snaps, WARNING double-knocks,
     * ERROR is two heavy thuds, CELEBRATE climbs a ladder, OPEN and LAND frame a page.
     * 自然觸感: GEAR is a tooth of a wheel falling into place (pickers), BUBBLE swells and pops (a
     * long press), SNAP is the crisp two-part click that ends a delete or a clear.
     */
    enum class Event { TAP, DRAG, RELEASE, RAIN_DROP, THUNDER, ALERT, SELECT, TOGGLE_ON, TOGGLE_OFF, SUCCESS, WARNING, ERROR, CELEBRATE, OPEN, LAND, GEAR, BUBBLE, SNAP }

    private val app = context.applicationContext
    /** Asked for on [Line] only: every question to it is a call into the system's vibration service. */
    private val vibrator: Vibrator? by lazy {
        (app.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
    }
    private val power = app.getSystemService(Context.POWER_SERVICE) as? PowerManager
    private val audio = app.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    @Volatile private var settings = HapticSettings.load(app)
    private val lastPlayed = LongArray(Event.entries.size)
    private var lastGlobal: Long = 0L
    private val lock = Any()

    val available: Boolean get() = vibrator?.hasVibrator() == true
    val amplitudeSupported: Boolean get() = vibrator?.hasAmplitudeControl() == true
    val precisePrimitivesSupported: Boolean get() = supports(
        VibrationEffect.Composition.PRIMITIVE_LOW_TICK,
        VibrationEffect.Composition.PRIMITIVE_TICK
    )

    fun configure(value: HapticSettings) { settings = value }
    fun reload() { settings = HapticSettings.load(app) }

    /** Normalised visible-drop size, used for rare rain-on-glass impacts. */
    fun rainImpact(size: Float) {
        play(Event.RAIN_DROP, variation = (0.22f + 0.78f * size.coerceIn(0f, 1f)))
    }

    fun play(event: Event, preview: Boolean = false, variation: Float = 1f) {
        val prefs = settings
        if (prefs.enabled) Line.run { feel(event, preview, variation, prefs) }
    }

    private fun feel(event: Event, preview: Boolean, variation: Float, prefs: HapticSettings) {
        if (!prefs.natural) when (event) {
            Event.GEAR -> return feel(Event.SELECT, preview, variation, prefs)
            Event.BUBBLE -> return feel(Event.RELEASE, preview, variation, prefs)
            Event.SNAP -> return feel(Event.TAP, preview, variation, prefs)
            else -> {}
        }
        if (!prefs.enabled || !available) return
        if (!preview && event == Event.RAIN_DROP && !prefs.rainDrops) return
        if (!preview && event == Event.THUNDER && !prefs.thunder) return
        // Like iPhone: touch feedback still works on silent; only rain and thunder effects go quiet.
        val touch = event !in setOf(Event.RAIN_DROP, Event.THUNDER, Event.ALERT)
        if (prefs.respectSilentMode && audio?.ringerMode == AudioManager.RINGER_MODE_SILENT && !(prefs.strong && touch)) return
        if (prefs.reduceInPowerSaver && power?.isPowerSaveMode == true &&
            event in setOf(Event.DRAG, Event.RAIN_DROP, Event.THUNDER, Event.LAND)) return

        val force = HapticSignatures.force(event, prefs.master, prefs.strong, variation)
        if (force < 0.003f) return

        // iOS ticks every detent of a picker: in 超強震動 the spacing only stops pulses from merging.
        val strongGap = if (prefs.strong && (event == Event.DRAG || event == Event.SELECT || event == Event.GEAR)) 28L else null
        val now = SystemClock.elapsedRealtime()
        synchronized(lock) {
            // Do not accumulate background queues or overwhelm a device's actuator.
            if (now - lastPlayed[event.ordinal] < (strongGap ?: HapticSignatures.minimumInterval(event))) return
            // A pattern (success, celebrate…) is never cut by the tap that caused it.
            if (now - lastGlobal < (if (strongGap != null) 20L else 36L) && !HapticSignatures.pattern(event)) return
            lastPlayed[event.ordinal] = now
            lastGlobal = now
        }

        val effect = makePrimitive(event, force, prefs.strong) ?: makeWaveform(event, force)
        try {
            vibrator?.vibrate(effect)
        } catch (_: SecurityException) {
            // Respect OEM/security restrictions; never crash the forecast UI.
        } catch (_: IllegalArgumentException) {
            // Defensive fallback for devices rejecting a waveform.
        } catch (_: UnsupportedOperationException) {
            // Some vendor haptic stacks expose capabilities but reject specific compositions.
        }
    }

    /**
     * 26.1: plays a score: beats at exact moments (milliseconds from now). A phone's own primitives
     * take time themselves (a thud about a third of a second), so each pause is what is left until
     * the next beat is due; that keeps the vibration on the picture's and the music's time.
     */
    fun playScore(score: List<HapticSignatures.Cue>, background: Boolean = false) {
        if (score.isEmpty()) return
        val asked = SystemClock.elapsedRealtime()
        Line.run { if (SystemClock.elapsedRealtime() - asked < 400L) score(score, background) }
    }

    private fun score(score: List<HapticSignatures.Cue>, background: Boolean) {
        val kinds = score.map { it.primitive }.distinct().toIntArray()
        val real = if (supports(*kinds)) runCatching { vibrator?.getPrimitiveDurations(*kinds) }.getOrNull() else null
        beats(HapticSignatures.beats(score) { p ->
            real?.getOrNull(kinds.indexOf(p))?.toLong()?.takeIf { it > 0 } ?: HapticSignatures.pulseMs(p) }, background)
    }

    /** Stops whatever is playing (leaving a page in the middle of a scene). */
    fun stop() { Line.run { runCatching { vibrator?.cancel() } } }

    /**
     * 26.1: plays a rhythm of its own (the Q buddy's acts, the vibration samples). [background]: the
     * touch came from a home-screen widget, where the app is not in front; Android drops ordinary
     * touch vibrations then, so it is sent as the feel of a physical object.
     */
    fun playBeats(plan: List<HapticSignatures.Beat>, background: Boolean = false) {
        if (plan.isNotEmpty()) Line.run { beats(plan, background) }
    }

    private fun beats(plan: List<HapticSignatures.Beat>, background: Boolean) {
        val prefs = settings
        if (!prefs.enabled || !available || plan.isEmpty()) return
        val force = HapticSignatures.force(Event.TAP, prefs.master, prefs.strong)
        if (force < 0.003f) return
        val effect = compose(plan, force) ?: waveform(plan, force)
        try {
            if (background) {
                if (android.os.Build.VERSION.SDK_INT >= 33) vibrator?.vibrate(effect,
                    android.os.VibrationAttributes.createForUsage(android.os.VibrationAttributes.USAGE_PHYSICAL_EMULATION))
                else @Suppress("DEPRECATION") vibrator?.vibrate(effect, android.media.AudioAttributes.Builder()
                    .setUsage(android.media.AudioAttributes.USAGE_NOTIFICATION_EVENT).build())
            } else vibrator?.vibrate(effect)
        } catch (_: RuntimeException) {
            // A vendor stack that refuses a rhythm must never disturb the page or the widget.
        }
    }

    // Always called with PRIMITIVE_ constants; lint cannot follow them through the array.
    @android.annotation.SuppressLint("WrongConstant")
    private fun supports(vararg primitive: Int): Boolean = try {
        vibrator?.areAllPrimitivesSupported(*primitive) == true
    } catch (_: Exception) { false }

    private val heavyClickSupported: Boolean by lazy {
        vibrator?.areAllEffectsSupported(VibrationEffect.EFFECT_HEAVY_CLICK) == Vibrator.VIBRATION_EFFECT_SUPPORT_YES
    }

    /** The event's signature from the phone maker's calibrated primitives, when the motor has them all. */
    private fun makePrimitive(event: Event, force: Float, strong: Boolean): VibrationEffect? {
        // 超強震動: a single tap is the maker's own heavy click, the hardest clean transient there is.
        if (strong && force >= .9f && (event == Event.TAP || event == Event.RELEASE) && heavyClickSupported)
            return VibrationEffect.createPredefined(VibrationEffect.EFFECT_HEAVY_CLICK)
        return compose(HapticSignatures.of(event), force)
    }

    private fun compose(plan: List<HapticSignatures.Beat>, force: Float): VibrationEffect? {
        if (!supports(*plan.map { it.primitive }.distinct().toIntArray())) return null
        val builder = VibrationEffect.startComposition()
        plan.forEach { builder.addPrimitive(it.primitive, (it.scale * force).coerceIn(.02f, 1f), it.delayMs) }
        return builder.compose()
    }

    /** The same signature on a plain motor: very short full pulses, so it snaps instead of buzzing. */
    private fun makeWaveform(event: Event, force: Float): VibrationEffect = waveform(HapticSignatures.of(event), force)

    private fun waveform(plan: List<HapticSignatures.Beat>, force: Float): VibrationEffect {
        val timings = ArrayList<Long>(); val amplitudes = ArrayList<Int>()
        plan.forEach { b ->
            timings += b.delayMs.toLong(); amplitudes += 0
            timings += HapticSignatures.pulseMs(b.primitive)
            amplitudes += if (amplitudeSupported) (255 * b.scale * force).roundToInt().coerceIn(1, 255) else VibrationEffect.DEFAULT_AMPLITUDE
        }
        if (!amplitudeSupported) return VibrationEffect.createWaveform(timings.toLongArray(), -1)
        return VibrationEffect.createWaveform(timings.toLongArray(), amplitudes.toIntArray(), -1)
    }
}

/**
 * 2026-12-23: the one place vibrations are sent from. Asking the vibration service what the motor can do,
 * and starting a rhythm, waits for that service; on the main thread a touch waited with it, and if the
 * service was busy with a long rhythm the whole app stood still. In order, one at a time; what has waited
 * too long to belong to its touch is dropped instead of buzzing later.
 */
private object Line {
    private const val STALE_MS = 220L
    private val direct = android.os.Build.FINGERPRINT == "robolectric"
    private val handler by lazy { android.os.Handler(android.os.HandlerThread("thinn-haptics", android.os.Process.THREAD_PRIORITY_DISPLAY).apply { start() }.looper) }
    fun run(work: () -> Unit) {
        if (direct || android.os.Looper.myLooper() === handler.looper) { work(); return }
        val asked = SystemClock.uptimeMillis()
        handler.post { if (SystemClock.uptimeMillis() - asked < STALE_MS) runCatching(work) }
    }
}

/**
 * 26.1: what each event feels like. Short, hard transients that stop dead (never a long buzz);
 * patterns are spaced so each beat is felt on its own, the way the best game apps do it.
 */
object HapticSignatures {
    data class Beat(val primitive: Int, val scale: Float, val delayMs: Int = 0)
    /** A beat at a moment: [atMs] from the start of its score. */
    data class Cue(val atMs: Int, val primitive: Int, val scale: Float)

    /** A score as beats with pauses, given how long each primitive itself lasts. */
    fun beats(score: List<Cue>, lasts: (Int) -> Long): List<Beat> {
        var end = 0L
        return score.sortedBy { it.atMs }.map { c ->
            val pause = (c.atMs - end).coerceAtLeast(0L)
            end += pause + lasts(c.primitive)
            Beat(c.primitive, c.scale, pause.toInt())
        }
    }
    const val CLICK = VibrationEffect.Composition.PRIMITIVE_CLICK
    const val TICK = VibrationEffect.Composition.PRIMITIVE_TICK
    const val LOW = VibrationEffect.Composition.PRIMITIVE_LOW_TICK
    const val THUD = VibrationEffect.Composition.PRIMITIVE_THUD
    const val RISE = VibrationEffect.Composition.PRIMITIVE_QUICK_RISE
    const val FALL = VibrationEffect.Composition.PRIMITIVE_QUICK_FALL
    const val SLOW = VibrationEffect.Composition.PRIMITIVE_SLOW_RISE

    fun of(event: HapticEngine.Event): List<Beat> = when (event) {
        HapticEngine.Event.TAP -> listOf(Beat(CLICK, 1f))
        HapticEngine.Event.DRAG -> listOf(Beat(LOW, 1f))
        HapticEngine.Event.SELECT -> listOf(Beat(TICK, 1f))
        HapticEngine.Event.RELEASE -> listOf(Beat(CLICK, .85f), Beat(TICK, .5f, 24))
        HapticEngine.Event.RAIN_DROP -> listOf(Beat(LOW, .8f))
        HapticEngine.Event.THUNDER -> listOf(Beat(SLOW, .5f), Beat(THUD, 1f, 40), Beat(THUD, .7f, 110))
        HapticEngine.Event.ALERT -> listOf(Beat(CLICK, 1f), Beat(CLICK, 1f, 90))
        // A latch: a quick rise that snaps shut; off is the same in reverse.
        HapticEngine.Event.TOGGLE_ON -> listOf(Beat(RISE, .55f), Beat(CLICK, 1f, 8))
        HapticEngine.Event.TOGGLE_OFF -> listOf(Beat(CLICK, .8f), Beat(FALL, .45f, 6))
        // Two snaps, the second harder: 答對了.
        HapticEngine.Event.SUCCESS -> listOf(Beat(CLICK, .7f), Beat(TICK, .45f, 55), Beat(CLICK, 1f, 30))
        HapticEngine.Event.WARNING -> listOf(Beat(CLICK, 1f), Beat(LOW, .7f, 70), Beat(CLICK, 1f, 70))
        HapticEngine.Event.ERROR -> listOf(Beat(THUD, 1f), Beat(THUD, .9f, 95))
        // A ladder that climbs and lands: 完成了.
        HapticEngine.Event.CELEBRATE -> listOf(Beat(TICK, .45f), Beat(TICK, .6f, 45), Beat(CLICK, .75f, 45), Beat(CLICK, .9f, 45),
            Beat(RISE, .6f, 30), Beat(CLICK, 1f, 10))
        HapticEngine.Event.OPEN -> listOf(Beat(RISE, .45f), Beat(TICK, .8f, 6))
        HapticEngine.Event.LAND -> listOf(Beat(LOW, .9f))
        // 噠-喀: the tooth drops, the wheel behind it answers.
        HapticEngine.Event.GEAR -> listOf(Beat(TICK, 1f), Beat(LOW, .5f, 9))
        // It swells under the finger, then pops.
        HapticEngine.Event.BUBBLE -> listOf(Beat(RISE, .4f), Beat(CLICK, 1f, 4), Beat(TICK, .35f, 30))
        // 咔嚓.
        HapticEngine.Event.SNAP -> listOf(Beat(CLICK, 1f), Beat(TICK, .8f, 36))
    }

    /** True for multi-beat moments that must not be dropped right after a tap. */
    fun pattern(event: HapticEngine.Event) = event in setOf(HapticEngine.Event.ALERT, HapticEngine.Event.SUCCESS, HapticEngine.Event.WARNING,
        HapticEngine.Event.ERROR, HapticEngine.Event.CELEBRATE, HapticEngine.Event.TOGGLE_ON, HapticEngine.Event.TOGGLE_OFF, HapticEngine.Event.BUBBLE, HapticEngine.Event.SNAP)

    fun minimumInterval(event: HapticEngine.Event): Long = when (event) {
        HapticEngine.Event.TAP -> 55L
        HapticEngine.Event.DRAG -> 135L
        HapticEngine.Event.SELECT -> 45L
        HapticEngine.Event.RELEASE -> 120L
        HapticEngine.Event.RAIN_DROP -> 1000L
        HapticEngine.Event.THUNDER -> 5500L
        HapticEngine.Event.ALERT -> 3500L
        HapticEngine.Event.TOGGLE_ON, HapticEngine.Event.TOGGLE_OFF -> 90L
        HapticEngine.Event.SUCCESS, HapticEngine.Event.WARNING, HapticEngine.Event.ERROR -> 400L
        HapticEngine.Event.CELEBRATE -> 1200L
        HapticEngine.Event.OPEN -> 250L
        HapticEngine.Event.LAND -> 250L
        HapticEngine.Event.GEAR -> 30L
        HapticEngine.Event.BUBBLE, HapticEngine.Event.SNAP -> 120L
    }

    /** How hard: the 觸覺強度 slider times the event's own weight; 超強震動 maps the slider straight onto the motor. */
    fun force(event: HapticEngine.Event, master: Float, strong: Boolean, variation: Float = 1f): Float {
        val m = master.coerceIn(0f, 1f)
        if (strong) return m.pow(.5f) * (if (event == HapticEngine.Event.RAIN_DROP) .45f + .55f * variation.coerceIn(0f, 1f) else 1f)
        val weight = when (event) {
            HapticEngine.Event.TAP -> .9f
            HapticEngine.Event.DRAG -> .55f
            HapticEngine.Event.SELECT -> .8f
            HapticEngine.Event.RELEASE -> .8f
            HapticEngine.Event.RAIN_DROP -> .38f
            HapticEngine.Event.THUNDER -> .96f
            HapticEngine.Event.ALERT -> .95f
            HapticEngine.Event.LAND -> .6f
            else -> .92f
        }
        // Crisper than before (r1-r147 used ^1.25 and lighter weights): a tap at the default strength is a real snap.
        return (m * weight * variation.coerceIn(0f, 1f)).pow(.9f)
    }

    /** Pulse length on a plain motor for each primitive. */
    fun pulseMs(primitive: Int): Long = when (primitive) {
        CLICK -> 12L; TICK -> 7L; LOW -> 6L; THUD -> 26L; RISE -> 14L; FALL -> 10L; SLOW -> 30L; else -> 10L
    }
}

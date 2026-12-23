package io.atmos.weather.haptics

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import io.atmos.weather.R

/**
 * Short sounds that belong to a touch: the feels in 設定 → 震動回饋 and 我的 Q 版夥伴. Each was made for
 * the vibration it goes with (the same beats at the same moments). They play on the media stream, so the
 * volume keys set how loud; loading and playing happen away from the main thread.
 */
enum class Fx(val res: Int, val volume: Float) {
    TAP(R.raw.buddy_fx_tap, .7f), GEAR(R.raw.buddy_fx_gear, .6f), TOGGLE_ON(R.raw.buddy_fx_toggle_on, .7f), TOGGLE_OFF(R.raw.buddy_fx_toggle_off, .65f), BUBBLE(R.raw.buddy_fx_bubble, .75f), SNAP(R.raw.buddy_fx_snap, .7f),
    SUCCESS(R.raw.buddy_fx_success, .7f), CELEBRATE(R.raw.buddy_fx_celebrate, .7f), WARNING(R.raw.buddy_fx_warning, .7f), ERROR(R.raw.buddy_fx_error, .6f), RAIN(R.raw.buddy_fx_rain, .7f), THUNDER(R.raw.buddy_fx_thunder, .9f),
    HEART(R.raw.buddy_fx_heart, 1f), DRUM(R.raw.buddy_fx_drum, .9f), BEAT(R.raw.buddy_fx_beat, .8f), COIN(R.raw.buddy_fx_coin, .55f), MUNCH(R.raw.buddy_fx_munch, .7f), SPLASH(R.raw.buddy_fx_splash, .6f), FOAM(R.raw.buddy_fx_foam, .55f),
    JUMP(R.raw.buddy_fx_jump, .55f), LAND(R.raw.buddy_fx_land, .7f), SLASH(R.raw.buddy_fx_slash, .6f), HIT(R.raw.buddy_fx_hit, .85f), CRIT(R.raw.buddy_fx_crit, 1f), GUARD(R.raw.buddy_fx_guard, .75f), CAST(R.raw.buddy_fx_cast, .65f),
    HEAL(R.raw.buddy_fx_heal, .7f), LEVEL(R.raw.buddy_fx_level, .8f), CAPSULE(R.raw.buddy_fx_capsule, .7f), REVEAL_R(R.raw.buddy_fx_reveal_r, .6f), REVEAL_SR(R.raw.buddy_fx_reveal_sr, .7f), REVEAL_SSR(R.raw.buddy_fx_reveal_ssr, .9f),
    CARD(R.raw.buddy_fx_card, .6f), WIN(R.raw.buddy_fx_win, .8f), LOSE(R.raw.buddy_fx_lose, .7f), CHARGE(R.raw.buddy_fx_charge, .55f), POOF(R.raw.buddy_fx_poof, .6f),
    /** Steps by what is underfoot, what falls and rolls, the voices of the story (tools/music/effects.py). */
    STEP_GRASS(R.raw.buddy_fx_step_grass, .5f), STEP_STONE(R.raw.buddy_fx_step_stone, .5f), STEP_SAND(R.raw.buddy_fx_step_sand, .5f), STEP_SNOW(R.raw.buddy_fx_step_snow, .5f), STEP_WOOD(R.raw.buddy_fx_step_wood, .5f), STEP_WATER(R.raw.buddy_fx_step_water, .5f), COINS(R.raw.buddy_fx_coins, .6f), CLINK(R.raw.buddy_fx_clink, .55f), STONE(R.raw.buddy_fx_stone, .7f), BALL(R.raw.buddy_fx_ball, .65f), BLADE(R.raw.buddy_fx_blade, .75f), SPARKLE(R.raw.buddy_fx_sparkle, .55f), PAGE(R.raw.buddy_fx_page, .55f), WHOOSH(R.raw.buddy_fx_whoosh, .6f), PLOP(R.raw.buddy_fx_plop, .6f), ROAR(R.raw.buddy_fx_roar, .85f), SAY_MATE(R.raw.buddy_fx_say_mate, .42f), SAY_LOW(R.raw.buddy_fx_say_low, .42f), SAY_HIGH(R.raw.buddy_fx_say_high, .42f), SAY_SELF(R.raw.buddy_fx_say_self, .42f), SAY_BEAST(R.raw.buddy_fx_say_beast, .6f), CHEER(R.raw.buddy_fx_cheer, .6f), SIGH(R.raw.buddy_fx_sigh, .5f), GASP(R.raw.buddy_fx_gasp, .55f);
    companion object {
        /** The sound of a feel. */
        fun of(event: HapticEngine.Event): Fx = when (event) {
            HapticEngine.Event.GEAR, HapticEngine.Event.SELECT, HapticEngine.Event.DRAG -> GEAR; HapticEngine.Event.TOGGLE_ON -> TOGGLE_ON; HapticEngine.Event.TOGGLE_OFF -> TOGGLE_OFF; HapticEngine.Event.BUBBLE -> BUBBLE; HapticEngine.Event.SNAP -> SNAP
            HapticEngine.Event.SUCCESS -> SUCCESS; HapticEngine.Event.CELEBRATE -> CELEBRATE; HapticEngine.Event.WARNING, HapticEngine.Event.ALERT -> WARNING; HapticEngine.Event.ERROR -> ERROR; HapticEngine.Event.RAIN_DROP -> RAIN; HapticEngine.Event.THUNDER -> THUNDER
            HapticEngine.Event.LAND -> LAND; else -> TAP
        }
    }
}

/** Plays [Fx]. Open while a page that uses them is on screen ([FxSounds]). */
object FxSound {
    private var pool: SoundPool? = null
    private val ids = HashMap<Fx, Int>(); private val ready = HashSet<Int>(); private var users = 0
    private val line by lazy { java.util.concurrent.Executors.newSingleThreadExecutor { r -> Thread(r, "thinn-fx").apply { isDaemon = true; priority = Thread.MAX_PRIORITY } } }
    /** Asked for before it had loaded: played as soon as it has, unless that takes too long. */
    private var wanted: Triple<Fx, Float, Long>? = null

    fun open(ctx: Context) { val app = ctx.applicationContext; users++; line.execute { runCatching {
        if (pool != null) return@runCatching
        val p = SoundPool.Builder().setMaxStreams(14).setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()).build()
        p.setOnLoadCompleteListener { _, id, status -> line.execute { if (status == 0) { ready += id; wanted?.let { (fx, gain, at) -> if (ids[fx] == id) { wanted = null; if (android.os.SystemClock.uptimeMillis() - at < 350L) start(fx, gain, 1f) } } } } }
        pool = p; Fx.entries.forEach { ids[it] = p.load(app, it.res, 1) }
    } } }
    fun close() { users--; line.execute { if (users <= 0) { runCatching { pool?.release() }; pool = null; ids.clear(); ready.clear(); wanted = null } } }
    /** [gain] 0…1 of the sound's own loudness, [pitch] .5…2. */
    fun play(fx: Fx, gain: Float = 1f, pitch: Float = 1f) { if (gain <= .01f) return; line.execute { runCatching { start(fx, gain, pitch) } } }
    /** 0…1, from the slider in the buddy's world. */
    @Volatile var loud = 1f
    private fun start(fx: Fx, gain: Float, pitch: Float) {
        val p = pool ?: return; val id = ids[fx] ?: return
        if (id !in ready) { wanted = Triple(fx, gain, android.os.SystemClock.uptimeMillis()); return }
        val v = (fx.volume * gain).coerceIn(0f, 1f); p.play(id, v, v, 1, 0, pitch.coerceIn(.5f, 2f))
    }
}

/** Keeps the sounds loaded while this is on screen. */
@androidx.compose.runtime.Composable
fun FxSounds() {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    androidx.compose.runtime.DisposableEffect(Unit) { FxSound.open(ctx); onDispose { FxSound.close() } }
}

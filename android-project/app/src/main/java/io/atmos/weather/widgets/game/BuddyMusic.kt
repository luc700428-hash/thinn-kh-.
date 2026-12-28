package io.atmos.weather.widgets.game

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import io.atmos.weather.R
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sin

/** The songs of the buddy's world, all written for it (tools/music). Each has two layers: what always plays, and what joins in when it grows exciting. */
internal enum class Tune(val res: Int, val gain: Float = 1f) {
    HOME(R.raw.buddy_music_home), NIGHT(R.raw.buddy_music_night), WALK(R.raw.buddy_music_walk), FIELD(R.raw.buddy_music_field), CAMP(R.raw.buddy_music_camp),
    BATTLE(R.raw.buddy_music_battle), BOSS(R.raw.buddy_music_boss), MEET(R.raw.buddy_music_meet), TRUTH(R.raw.buddy_music_truth), PLAY(R.raw.buddy_music_play)
}

/**
 * Plays [Tune]s. The page on top says which song and how exciting it is; one song passes into the next, the
 * second layer comes and goes with the excitement, and every song loops without a gap. Everything happens
 * on a thread of its own: decode, mix, play. Silent while the phone is set to silent, while somebody
 * else's music plays, during calls, and as soon as the page is not in front.
 */
internal object BuddyMusic {
    private class Wish(val who: Any, var tune: Tune, var heat: Float)
    private val wishes = ArrayList<Wish>(); private var thread: Thread? = null; private var app: Context? = null
    /** 0…1, from the slider. */ @Volatile var loud = .7f
    /** In front of the user. */ @Volatile var awake = true
    /** Softer for a moment while something is being said or won. */ @Volatile var dip = 0f
    private const val RATE = 44100; private const val BLOCK = 1024

    fun ask(ctx: Context, who: Any, tune: Tune, heat: Float) { synchronized(wishes) { val w = wishes.firstOrNull { it.who === who }; if (w == null) wishes += Wish(who, tune, heat) else { w.tune = tune; w.heat = heat } }; app = ctx.applicationContext; wake() }
    fun drop(who: Any) { synchronized(wishes) { wishes.removeAll { it.who === who } } }
    private fun wanted(): Pair<Tune, Float>? = synchronized(wishes) { wishes.lastOrNull()?.let { it.tune to it.heat } }
    private fun wake() { synchronized(this) { if (thread?.isAlive == true || loud <= .005f) return; thread = Thread({ runCatching { run() }; synchronized(this) { thread = null } }, "thinn-music").apply { isDaemon = true; start() } } }

    /** One song being decoded: hands out blocks of four channels, over and over. */
    private class Deck(ctx: Context, val tune: Tune) {
        private val from = MediaExtractor(); private val codec: MediaCodec; private val info = MediaCodec.BufferInfo(); private var ended = false; private var wide = 4; private var held = ShortArray(4 * 16384); private var start = 0; private var stop = 0; var level = 0f; var heat = 0f
        init { val fd = ctx.resources.openRawResourceFd(tune.res); fd.use { from.setDataSource(it.fileDescriptor, it.startOffset, it.length) }; check(from.trackCount > 0); val f = from.getTrackFormat(0); from.selectTrack(0); codec = MediaCodec.createDecoderByType(f.getString(MediaFormat.KEY_MIME)!!); codec.configure(f, null, null, 0); codec.start() }
        private fun decode(): Boolean {
            if (!ended) { val i = codec.dequeueInputBuffer(0); if (i >= 0) { val b = codec.getInputBuffer(i)!!; val n = from.readSampleData(b, 0); if (n < 0) { codec.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM); ended = true } else { codec.queueInputBuffer(i, 0, n, from.sampleTime, 0); from.advance() } } }
            val o = codec.dequeueOutputBuffer(info, 4000)
            if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) { wide = codec.outputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT); return true }
            if (o < 0) return false
            if (info.size > 0) { val b = codec.getOutputBuffer(o)!!; b.position(info.offset); b.limit(info.offset + info.size); val s = b.order(java.nio.ByteOrder.nativeOrder()).asShortBuffer(); val frames = s.remaining() / wide; room(frames * 4)
                if (wide == 4) { s.get(held, stop, frames * 4); stop += frames * 4 } else for (k in 0 until frames) { for (c in 0 until 4) held[stop + c] = if (c < wide) s.get(k * wide + c) else if (wide == 1 && c == 1) s.get(k) else 0; stop += 4 } }
            codec.releaseOutputBuffer(o, false)
            if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) { codec.flush(); from.seekTo(0, MediaExtractor.SEEK_TO_CLOSEST_SYNC); ended = false }
            return true }
        private fun room(n: Int) { if (stop + n <= held.size) return; System.arraycopy(held, start, held, 0, stop - start); stop -= start; start = 0; if (stop + n > held.size) held = held.copyOf(stop + n + 8192) }
        /** The next [n] frames; false if the decoder could not keep up. */
        fun pull(out: ShortArray, n: Int): Boolean { var tries = 0; while (stop - start < n * 4) { if (!decode() && ++tries > 60) return false }; System.arraycopy(held, start, out, 0, n * 4); start += n * 4; if (start == stop) { start = 0; stop = 0 }; return true }
        fun close() { runCatching { codec.stop() }; runCatching { codec.release() }; runCatching { from.release() } }
    }

    private fun run() {
        android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_AUDIO); val ctx = app ?: return; val audio = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val attributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()
        // Somebody is listening to their own music: this waits until it is over.
        while (audio.isMusicActive && !io.atmos.weather.audio.GameSound.ambience) { if (wanted() == null || loud <= .005f) return; Thread.sleep(500) }
        var lost = false; var away = false; val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN).setAudioAttributes(attributes).setOnAudioFocusChangeListener({ k -> when (k) { AudioManager.AUDIOFOCUS_LOSS -> lost = true; AudioManager.AUDIOFOCUS_LOSS_TRANSIENT, AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> away = true; AudioManager.AUDIOFOCUS_GAIN -> away = false } }, android.os.Handler(android.os.Looper.getMainLooper())).build()
        if (audio.requestAudioFocus(focus) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) return
        val format = AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_FLOAT).setSampleRate(RATE).setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build(); val least = AudioTrack.getMinBufferSize(RATE, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_FLOAT); val track = AudioTrack.Builder().setAudioAttributes(attributes).setAudioFormat(format).setTransferMode(AudioTrack.MODE_STREAM).setBufferSizeInBytes(maxOf(least, BLOCK * 8 * 6)).build()
        val decks = ArrayList<Deck>(); val failed = HashSet<Tune>(); val raw = ShortArray(BLOCK * 4); val mix = FloatArray(BLOCK * 2); var master = 0f; var quiet = 0; var playing = false; var silent = false; var look = 0; val step = BLOCK / RATE.toFloat()
        try { while (!lost) {
            // The switch at the phone's side is asked about once in a while, not for every block.
            if (--look < 0) { silent = io.atmos.weather.notifications.DoNotDisturb.silenced(ctx); look = 12 }
            val want = wanted(); val heard = want != null && awake && !away && loud > .005f && !silent
            // Nobody has asked for a while: everything is put away until somebody does again.
            if (!heard && master <= .001f) { if (playing) { track.pause(); playing = false }; if (want == null && ++quiet > 12) break; if (loud <= .005f) break; Thread.sleep(60); continue }; quiet = 0
            if (want != null && heard && decks.lastOrNull()?.tune != want.first && want.first !in failed) { val back = decks.firstOrNull { it.tune == want.first }; if (back != null) { decks.remove(back); decks += back } else runCatching { Deck(ctx, want.first) }.onSuccess { decks += it }.onFailure { failed += want.first }; while (decks.size > 3) decks.removeAt(0).close() }
            java.util.Arrays.fill(mix, 0f); val goal = if (heard) loud * loud * (1f - .45f * dip) else 0f; val next = master + (goal - master) * min(1f, step / (if (goal > master) .35f else .16f)); val fast = want?.first == Tune.BATTLE || want?.first == Tune.BOSS; var i = 0
            while (i < decks.size) { val d = decks[i]; val top = d === decks.last(); val was = d.level; val hot = d.heat; val slide = step / (if (fast) .7f else 1.8f); d.level = if (top) min(1f, was + slide) else maxOf(0f, was - slide); val h = if (top) want?.second ?: hot else hot; d.heat += (h - hot).coerceIn(-step / 2.2f, step / 1.1f)
                if (!d.pull(raw, BLOCK)) { failed += d.tune; d.close(); decks.removeAt(i); continue }
                // Equal power, so the change from one song to the next has no hole in the middle.
                val a0 = sin(was * 1.5708f) * d.tune.gain / 32768f; val a1 = sin(d.level * 1.5708f) * d.tune.gain / 32768f; for (k in 0 until BLOCK) { val u = k / BLOCK.toFloat(); val a = a0 + (a1 - a0) * u; val b = a * (hot + (d.heat - hot) * u); mix[k * 2] += raw[k * 4] * a + raw[k * 4 + 2] * b; mix[k * 2 + 1] += raw[k * 4 + 1] * a + raw[k * 4 + 3] * b }
                if (!top && d.level <= 0f) { d.close(); decks.removeAt(i) } else i++ }
            for (k in 0 until BLOCK) { val g = master + (next - master) * k / BLOCK; for (c in 0..1) { val x = mix[k * 2 + c] * g; val y = abs(x); mix[k * 2 + c] = if (y < .8f) x else (if (x < 0f) -1f else 1f) * (1f - .2f / (1f + (y - .8f) * 5f)) } }; master = if (next < .0006f) 0f else next
            if (!playing) { track.play(); playing = true }; if (track.write(mix, 0, mix.size, AudioTrack.WRITE_BLOCKING) < 0) break
        } } finally { decks.forEach { it.close() }; runCatching { track.pause(); track.flush(); track.release() }; runCatching { audio.abandonAudioFocusRequest(focus) } }
    }
}

/** The song of the page this stands on, for as long as it is shown; [heat] 0…1 brings in the second layer. */
@Composable internal fun House.Song(tune: Tune, heat: Float = 0f) {
    val ctx = LocalContext.current; val who = remember { Any() }; val loud = if (save.sound) save.musicLoud else 0f
    SideEffect { BuddyMusic.loud = loud; BuddyMusic.ask(ctx, who, tune, heat) }; DisposableEffect(Unit) { onDispose { BuddyMusic.drop(who) } }
}
/** Tells the music whether the game is in front, and the weather's own sounds to rest meanwhile. */
@Composable internal fun MusicStage() {
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(owner) { val o = androidx.lifecycle.LifecycleEventObserver { _, _ -> BuddyMusic.awake = owner.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED) }; owner.lifecycle.addObserver(o); BuddyMusic.awake = true; io.atmos.weather.audio.GameSound.stage++; onDispose { owner.lifecycle.removeObserver(o); BuddyMusic.awake = false; io.atmos.weather.audio.GameSound.stage-- } }
}

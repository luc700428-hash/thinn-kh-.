package io.atmos.weather.widgets

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Rect
import android.graphics.RectF
import android.util.Log
import android.widget.RemoteViews
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import io.atmos.weather.R
import io.atmos.weather.widgets.game.BuddyGame
import io.atmos.weather.widgets.game.BuddySave
import io.atmos.weather.widgets.game.three.Engine3
import io.atmos.weather.widgets.game.three.Shoot3
import io.atmos.weather.widgets.game.widgetDress
import java.io.File
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * The companion of the game on the home screen: the very one that was shaped there, with its face, colours,
 * size and clothes. A widget cannot show a living 3D world, so the phone films it once for each weather, a
 * round of [COUNT] pictures for standing about and one for each thing it does when patted, and keeps them.
 * Until they are there (the first moments after it was changed) the widgets show what they showed before.
 */
internal object BuddyFrames {
    const val COUNT = 36; private const val ACROSS = 6; private const val VERSION = 3; private const val KEEP = 4; private const val WORK = "thinn-buddy-frames"
    /** One round of pictures. [box]: left, top, right and bottom of what they hold, of the whole scene (0…1); the empty rest is not kept. */ class Clip(val frames: List<Bitmap>, val box: FloatArray)
    /** The whole scene as it is filmed. */ private const val SCENE = 300
    private val held = object : LinkedHashMap<String, Clip>(8, .75f, true) { override fun removeEldestEntry(e: MutableMap.MutableEntry<String, Clip>?) = size > 3 }
    /** What one widget may weigh in all, in bytes; a heavier one is refused and leaves an empty place on the home screen. */
    fun most(ctx: Context): Long { val d = ctx.resources.displayMetrics; return most(d.widthPixels, d.heightPixels) }
    fun most(w: Int, h: Int): Long = 6L * w * h
    /** Dots for one picture, so that a whole round is a quarter of that. */
    fun dots(most: Long): Int = (most / 4 / COUNT / 4).toInt().coerceAtMost(210 * 210)
    private fun root(ctx: Context) = File(ctx.filesDir, "buddy3")
    /** What it looks like, in a word: other clothes, another face or another size mean new pictures. */
    fun key(ctx: Context, s: BuddySave, kind: Q3Resources.Kind): String { val worn = s.worn.entries.filter { it.key.name != "SCENE" }.sortedBy { it.key.name }.joinToString { it.key.name + it.value }; val text = "$VERSION|${dots(most(ctx))}|$kind|${s.look.json()}|$worn|${s.level.let { l -> io.atmos.weather.widgets.game.grownSize(l) }}"; return java.security.MessageDigest.getInstance("SHA-1").digest(text.toByteArray()).take(9).joinToString("") { "%02x".format(it) } }
    private fun file(ctx: Context, key: String, act: String?) = File(File(root(ctx), key), (act ?: "IDLE") + ".webp")

    /** The pictures for [act] (null: standing about), or null while they are still to be made, which this sets going. */
    fun get(ctx: Context, kind: Q3Resources.Kind, act: String?): Clip? = runCatching {
        val s = saved(ctx); val key = key(ctx, s, kind); val clip = read(ctx, key, act); if (clip == null || !file(ctx, key, Q3Resources.Reaction.entries.last().name).exists()) want(ctx, kind); clip
    }.onFailure { Log.w("BuddyFrames", "read", it) }.getOrNull()
    private fun saved(ctx: Context) = BuddyGame.peek(ctx)
    @Synchronized private fun read(ctx: Context, key: String, act: String?): Clip? { val name = "$key/$act"; held[name]?.let { return it }; val f = file(ctx, key, act); if (!f.exists()) return null
        val sheet = BitmapFactory.decodeFile(f.path) ?: run { f.delete(); return null }; val box = runCatching { File(f.path + ".box").readText().split(' ').map { it.toFloat() }.toFloatArray() }.getOrNull()?.takeIf { it.size == 4 } ?: run { sheet.recycle(); f.delete(); return null }
        val w = sheet.width / ACROSS; val h = sheet.height / (COUNT / ACROSS); val clip = Clip(List(COUNT) { i -> Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { b -> val x = i % ACROSS * w; val y = i / ACROSS * h; Canvas(b).drawBitmap(sheet, Rect(x, y, x + w, y + h), Rect(0, 0, w, h), null) } }, box); sheet.recycle(); f.parentFile?.setLastModified(System.currentTimeMillis()); held[name] = clip; return clip }
    private fun notes(ctx: Context) = ctx.getSharedPreferences("thinn_buddy_frames", 0)
    /** A phone whose chip cannot do it is asked three times, not for ever. */
    private fun want(ctx: Context, kind: Q3Resources.Kind) { if (notes(ctx).getInt("failed$VERSION", 0) >= 3) return; runCatching { WorkManager.getInstance(ctx).enqueueUniqueWork(WORK, ExistingWorkPolicy.KEEP, OneTimeWorkRequestBuilder<Film>().setInputData(androidx.work.workDataOf("kind" to kind.name)).build()) }.onFailure { Log.w("BuddyFrames", "want", it) } }

    /** Films what is missing for [kind], standing about first. True: something new is there. */
    fun film(ctx: Context, kind: Q3Resources.Kind, told: () -> Unit): Boolean { if (Engine3.busy) return false; val s = saved(ctx); val key = key(ctx, s, kind); val todo = (listOf<String?>(null) + Q3Resources.Reaction.entries.map { it.name }).filter { !file(ctx, key, it).exists() }; if (todo.isEmpty()) return false
        val n = SCENE; val dots = dots(most(ctx)); val dress = widgetDress(s, kind.name); var made = false
        Shoot3.run(ctx, n) { shoot -> for (act in todo) { if (Engine3.busy) return@run; val sheet = Bitmap.createBitmap(n * ACROSS, n * (COUNT / ACROSS), Bitmap.Config.ARGB_8888); val c = Canvas(sheet); shoot.clip(dress, kind.name, act, COUNT) { i, b -> c.drawBitmap(b, (i % ACROSS * n).toFloat(), (i / ACROSS * n).toFloat(), null) }
            val f = file(ctx, key, act); f.parentFile?.mkdirs(); val half = File(f.path + ".part"); val (small, box) = trim(sheet, n, dots); if (small !== sheet) sheet.recycle(); File(f.path + ".box").writeText(box.joinToString(" ")); half.outputStream().use { @Suppress("DEPRECATION") small.compress(Bitmap.CompressFormat.WEBP, 92, it) }; small.recycle(); if (!half.renameTo(f)) half.delete(); made = true; if (act == null) told() } }
        // Only the last few looks and weathers are kept.
        root(ctx).listFiles()?.filter { it.isDirectory }?.sortedByDescending { it.lastModified() }?.drop(KEEP)?.forEach { it.deleteRecursively() }; return made }

    class Film(c: Context, p: WorkerParameters) : Worker(c, p) { override fun doWork(): Result { val kind = Q3Resources.Kind.entries.firstOrNull { it.name == inputData.getString("kind") } ?: return Result.success()
        if (Engine3.busy) return if (runAttemptCount < 8) Result.retry() else Result.success()
        val notes = notes(applicationContext); runCatching { film(applicationContext, kind) { WidgetSync.refreshCached(applicationContext) } }.onSuccess { if (it) notes.edit().remove("failed$VERSION").apply() }.onFailure { Log.w("BuddyFrames", "film", it); notes.edit().putInt("failed$VERSION", notes.getInt("failed$VERSION", 0) + 1).apply() }; return if (Engine3.busy && runAttemptCount < 8) Result.retry() else Result.success() } }

    /** Cuts away what is empty in all pictures of the round, and brings each down to at most [dots]. */
    internal fun trim(sheet: Bitmap, n: Int, dots: Int): Pair<Bitmap, FloatArray> { var l = n; var t = n; var r = -1; var b = -1; val row = IntArray(sheet.width)
        for (y in 0 until sheet.height) { sheet.getPixels(row, 0, sheet.width, 0, y, sheet.width, 1); val v = y % n; for (x in row.indices) if ((row[x] ushr 24) > 10) { val u = x % n; if (u < l) l = u; if (u > r) r = u; if (v < t) t = v; if (v > b) b = v } }
        if (r < l || b < t) { l = 0; t = 0; r = n - 1; b = n - 1 }; l = (l - 1).coerceAtLeast(0); t = (t - 1).coerceAtLeast(0); r = (r + 2).coerceAtMost(n); b = (b + 2).coerceAtMost(n); val k = sqrt(dots / ((r - l) * (b - t)).toFloat()).coerceAtMost(1f); val w = ((r - l) * k).toInt().coerceAtLeast(1); val h = ((b - t) * k).toInt().coerceAtLeast(1)
        val out = Bitmap.createBitmap(w * ACROSS, h * (COUNT / ACROSS), Bitmap.Config.ARGB_8888); val c = Canvas(out); val p = android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG); for (i in 0 until COUNT) { val x = i % ACROSS; val y = i / ACROSS; c.drawBitmap(sheet, Rect(x * n + l, y * n + t, x * n + r, y * n + b), Rect(x * w, y * h, x * w + w, y * h + h), p) }
        return out to floatArrayOf(l / n.toFloat(), t / n.toFloat(), r / n.toFloat(), b / n.toFloat()) }

    /** Where a round of pictures goes on a place [side] wide, in dp: standing about, it fills the place; whatever it does, it keeps that size, its feet stay on the ground, and arms, balls and hops reach beyond. [down]: room kept free above for its words. */
    internal class Spot(val x: Float, val y: Float, val w: Float, val h: Float)
    /** The actor at [at] of its box, on a card where it also [says] something there. What would stand beyond the card's edge is not there. */
    private fun RemoteViews.put(at: Spot, place: BuddyPlace, says: RectF?): FloatArray { val whole = RectF(at.x, at.y, at.x + at.w, at.y + at.h); val seen = place.onCard(whole); place.hold(seen, says)
        CardShare.run { share(CardShare.ACTOR, place.inside(seen), place.region.width(), place.region.height()) }; val x = place.box.x + at.x; val y = place.box.y + at.y
        return floatArrayOf((seen.left - x) / at.w, (seen.top - y) / at.h, (seen.right - x) / at.w, (seen.bottom - y) / at.h) }
    private val cuts = object : LinkedHashMap<String, List<Bitmap>>(4, .75f, true) { override fun removeEldestEntry(e: MutableMap.MutableEntry<String, List<Bitmap>>?) = size > 2 }
    /** The [frames] without what stands beyond the card; the same pictures for every size a card is offered in. */
    @Synchronized private fun cut(frames: List<Bitmap>, part: FloatArray): List<Bitmap> { val w = frames[0].width; val h = frames[0].height; val l = (part[0] * w).roundToInt().coerceIn(0, w - 1); val t = (part[1] * h).roundToInt().coerceIn(0, h - 1); val r = (part[2] * w).roundToInt().coerceIn(l + 1, w); val b = (part[3] * h).roundToInt().coerceIn(t + 1, h)
        if (l == 0 && t == 0 && r == w && b == h) return frames; return cuts.getOrPut("${System.identityHashCode(frames[0])}/$l,$t,$r,$b") { frames.map { Bitmap.createBitmap(it, l, t, r - l, b - t) } } }
    internal fun spot(idle: FloatArray, box: FloatArray, side: Float, down: Float = 0f): Spot { val u = (side - down) / maxOf(idle[2] - idle[0], idle[3] - idle[1]).coerceAtLeast(.05f); return Spot(side / 2f + (box[0] - (idle[0] + idle[2]) / 2f) * u, side - (idle[3] - box[1]) * u, (box[2] - box[0]) * u, (box[3] - box[1]) * u) }

    /**
     * The widget's view of it; [act] null: standing about. Null: no pictures yet. [other]: what else the widget
     * weighs, in bytes. When all pictures would be too much every third is taken, or one that stands still:
     * a widget over the limit is thrown out by the phone, and its place on the home screen stays empty.
     */
    fun remote(ctx: Context, kind: Q3Resources.Kind, act: String?, motion: Boolean, side: Float, down: Float = 0f, other: Long = 0L, words: Boolean = false,
               place: BuddyPlace = BuddyPlace.alone(side, 0f), says: RectF? = null): RemoteViews? { val idle = get(ctx, kind, null) ?: return null; val clip = (if (act != null) get(ctx, kind, act) else null) ?: idle
        val each = clip.frames[0].byteCount.toLong(); val room = most(ctx) * 85 / 100 - other; val reach = spot(idle.box, clip.box, side, down).let { RectF(it.x, it.y, it.x + it.w, it.y + it.h) }; val kept = place.onCard(reach)
        // What reaches beyond the card is cut for the card upright and for the card lying down: two rounds instead of one.
        val round = each * COUNT * (if (kept.width() < reach.width() - .5f || kept.height() < reach.height() - .5f) 2 else 1); val skip = if (round <= room && light < 1) 1 else if (round / 3 <= room && light < 2) 3 else 0
        // Words need no motion: standing still (battery saver, or no room for more pictures) it answers all the same.
        if (words && (!motion || skip == 0)) return RemoteViews(ctx.packageName, R.layout.widget_buddy3_act).apply { put(spot(idle.box, idle.box, side, down), place, says); removeAllViews(R.id.q3_actor); addView(R.id.q3_actor, RemoteViews(ctx.packageName, R.layout.widget_buddy3_frame).apply { setImageViewBitmap(R.id.buddy3_frame, idle.frames[0]) }) }
        if (!motion || skip == 0) return RemoteViews(ctx.packageName, R.layout.widget_q3_still).apply { setImageViewBitmap(R.id.q3_still, idle.frames[0]) }
        val at = spot(idle.box, clip.box, side, down)
        return RemoteViews(ctx.packageName, if (clip === idle) R.layout.widget_buddy3 else R.layout.widget_buddy3_act).apply { val part = put(at, place, says); if (skip > 1) setInt(R.id.q3_actor, "setFlipInterval", (if (clip === idle) 66 else 53) * skip)
            removeAllViews(R.id.q3_actor); cut(clip.frames, part).filterIndexed { i, _ -> i % skip == 0 }.forEach { b -> addView(R.id.q3_actor, RemoteViews(ctx.packageName, R.layout.widget_buddy3_frame).apply { setImageViewBitmap(R.id.buddy3_frame, b) }) } } }
    /** 0: every picture; 1: every third; 2: one. Raised for another try when the phone has refused a widget. */
    @Volatile var light = 0
    /** For the preview in the app: the same pictures as a drawable. */
    fun drawable(ctx: Context, kind: Q3Resources.Kind, act: String?): android.graphics.drawable.AnimationDrawable? { val clip = get(ctx, kind, act) ?: return null; return android.graphics.drawable.AnimationDrawable().apply { isOneShot = false; clip.frames.forEach { addFrame(android.graphics.drawable.BitmapDrawable(ctx.resources, it).apply { setFilterBitmap(true) }, if (act == null) 66 else 53) } } }
    fun forget() { synchronized(this) { held.clear(); cuts.clear() } }
}

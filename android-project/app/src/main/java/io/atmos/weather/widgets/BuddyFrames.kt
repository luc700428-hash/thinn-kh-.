package io.atmos.weather.widgets

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Rect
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
import kotlin.math.sqrt

/**
 * The companion of the game on the home screen: the very one that was shaped there, with its face, colours,
 * size and clothes. A widget cannot show a living 3D world, so the phone films it once for each weather, a
 * round of [COUNT] pictures for standing about and one for each thing it does when patted, and keeps them.
 * Until they are there (the first moments after it was changed) the widgets show what they showed before.
 */
internal object BuddyFrames {
    const val COUNT = 36; private const val ACROSS = 6; private const val VERSION = 1; private const val KEEP = 4; private const val WORK = "thinn-buddy-frames"
    /** One round of pictures. */ class Clip(val frames: List<Bitmap>)
    private val held = object : LinkedHashMap<String, Clip>(8, .75f, true) { override fun removeEldestEntry(e: MutableMap.MutableEntry<String, Clip>?) = size > 3 }
    /** So large that all of them together stay well under what a widget may weigh (one and a half screens). */
    fun side(ctx: Context): Int { val d = ctx.resources.displayMetrics; return side(d.widthPixels, d.heightPixels) }
    fun side(w: Int, h: Int): Int = sqrt(1.5f * w * h * .26f / COUNT).toInt().coerceIn(96, 208)
    private fun root(ctx: Context) = File(ctx.filesDir, "buddy3")
    /** What it looks like, in a word: other clothes, another face or another size mean new pictures. */
    fun key(ctx: Context, s: BuddySave, kind: Q3Resources.Kind): String { val worn = s.worn.entries.filter { it.key.name != "SCENE" }.sortedBy { it.key.name }.joinToString { it.key.name + it.value }; val text = "$VERSION|${side(ctx)}|$kind|${s.look.json()}|$worn|${s.level.let { l -> io.atmos.weather.widgets.game.grownSize(l) }}"; return java.security.MessageDigest.getInstance("SHA-1").digest(text.toByteArray()).take(9).joinToString("") { "%02x".format(it) } }
    private fun file(ctx: Context, key: String, act: String?) = File(File(root(ctx), key), (act ?: "IDLE") + ".webp")

    /** The pictures for [act] (null: standing about), or null while they are still to be made, which this sets going. */
    fun get(ctx: Context, kind: Q3Resources.Kind, act: String?): Clip? = runCatching {
        val s = saved(ctx); val key = key(ctx, s, kind); val clip = read(ctx, key, act); if (clip == null || !file(ctx, key, Q3Resources.Reaction.entries.last().name).exists()) want(ctx, kind); clip
    }.onFailure { Log.w("BuddyFrames", "read", it) }.getOrNull()
    private fun saved(ctx: Context) = BuddyGame.peek(ctx)
    @Synchronized private fun read(ctx: Context, key: String, act: String?): Clip? { val name = "$key/$act"; held[name]?.let { return it }; val f = file(ctx, key, act); if (!f.exists()) return null
        val sheet = BitmapFactory.decodeFile(f.path) ?: run { f.delete(); return null }; val n = sheet.width / ACROSS; val clip = Clip(List(COUNT) { i -> Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888).also { b -> val x = i % ACROSS * n; val y = i / ACROSS * n; Canvas(b).drawBitmap(sheet, Rect(x, y, x + n, y + n), Rect(0, 0, n, n), null) } }); sheet.recycle(); f.parentFile?.setLastModified(System.currentTimeMillis()); held[name] = clip; return clip }
    private fun notes(ctx: Context) = ctx.getSharedPreferences("thinn_buddy_frames", 0)
    /** A phone whose chip cannot do it is asked three times, not for ever. */
    private fun want(ctx: Context, kind: Q3Resources.Kind) { if (notes(ctx).getInt("failed$VERSION", 0) >= 3) return; runCatching { WorkManager.getInstance(ctx).enqueueUniqueWork(WORK, ExistingWorkPolicy.KEEP, OneTimeWorkRequestBuilder<Film>().setInputData(androidx.work.workDataOf("kind" to kind.name)).build()) }.onFailure { Log.w("BuddyFrames", "want", it) } }

    /** Films what is missing for [kind], standing about first. True: something new is there. */
    fun film(ctx: Context, kind: Q3Resources.Kind, told: () -> Unit): Boolean { if (Engine3.busy) return false; val s = saved(ctx); val key = key(ctx, s, kind); val todo = (listOf<String?>(null) + Q3Resources.Reaction.entries.map { it.name }).filter { !file(ctx, key, it).exists() }; if (todo.isEmpty()) return false
        val n = side(ctx); val dress = widgetDress(s, kind.name); var made = false
        Shoot3.run(ctx, n) { shoot -> for (act in todo) { if (Engine3.busy) return@run; val sheet = Bitmap.createBitmap(n * ACROSS, n * (COUNT / ACROSS), Bitmap.Config.ARGB_8888); val c = Canvas(sheet); shoot.clip(dress, kind.name, act, COUNT) { i, b -> c.drawBitmap(b, (i % ACROSS * n).toFloat(), (i / ACROSS * n).toFloat(), null) }
            val f = file(ctx, key, act); f.parentFile?.mkdirs(); val half = File(f.path + ".part"); half.outputStream().use { @Suppress("DEPRECATION") sheet.compress(Bitmap.CompressFormat.WEBP, 92, it) }; sheet.recycle(); if (!half.renameTo(f)) half.delete(); made = true; if (act == null) told() } }
        // Only the last few looks and weathers are kept.
        root(ctx).listFiles()?.filter { it.isDirectory }?.sortedByDescending { it.lastModified() }?.drop(KEEP)?.forEach { it.deleteRecursively() }; return made }

    class Film(c: Context, p: WorkerParameters) : Worker(c, p) { override fun doWork(): Result { val kind = Q3Resources.Kind.entries.firstOrNull { it.name == inputData.getString("kind") } ?: return Result.success()
        if (Engine3.busy) return if (runAttemptCount < 8) Result.retry() else Result.success()
        val notes = notes(applicationContext); runCatching { film(applicationContext, kind) { WidgetSync.refreshCached(applicationContext) } }.onSuccess { if (it) notes.edit().remove("failed$VERSION").apply() }.onFailure { Log.w("BuddyFrames", "film", it); notes.edit().putInt("failed$VERSION", notes.getInt("failed$VERSION", 0) + 1).apply() }; return if (Engine3.busy && runAttemptCount < 8) Result.retry() else Result.success() } }

    /** The widget's view of it; [act] null: standing about. Null: no pictures yet. */
    fun remote(ctx: Context, kind: Q3Resources.Kind, act: String?, motion: Boolean): RemoteViews? { val clip = get(ctx, kind, act) ?: (if (act != null) get(ctx, kind, null) else null) ?: return null
        if (!motion) return RemoteViews(ctx.packageName, R.layout.widget_q3_still).apply { setImageViewBitmap(R.id.q3_still, clip.frames[0]) }
        return RemoteViews(ctx.packageName, if (act == null) R.layout.widget_buddy3 else R.layout.widget_buddy3_act).apply { removeAllViews(R.id.q3_actor); clip.frames.forEach { b -> addView(R.id.q3_actor, RemoteViews(ctx.packageName, R.layout.widget_buddy3_frame).apply { setImageViewBitmap(R.id.buddy3_frame, b) }) } } }
    /** For the preview in the app: the same pictures as a drawable. */
    fun drawable(ctx: Context, kind: Q3Resources.Kind, act: String?): android.graphics.drawable.AnimationDrawable? { val clip = get(ctx, kind, act) ?: return null; return android.graphics.drawable.AnimationDrawable().apply { isOneShot = false; clip.frames.forEach { addFrame(android.graphics.drawable.BitmapDrawable(ctx.resources, it).apply { setFilterBitmap(true) }, if (act == null) 66 else 53) } } }
    fun forget() { synchronized(this) { held.clear() } }
}

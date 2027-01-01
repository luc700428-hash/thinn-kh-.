@file:Suppress("ALL")
package android.compat

import android.content.*
import android.net.Uri
import android.os.Bundle
import androidx.compose.ui.graphics.asComposeCanvas
import androidx.compose.ui.graphics.asComposeImageBitmap
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.graphics.asSkiaPath
import kotlin.jvm.JvmName

// --- Compose's drawing handed to Android's classes and back
val androidx.compose.ui.graphics.Canvas.nativeCanvas: android.graphics.Canvas get() = android.graphics.Canvas((this as Any).let { androidx.compose.ui.graphics.nativeCanvasOf(this) })
fun android.graphics.Bitmap.asImageBitmap(): androidx.compose.ui.graphics.ImageBitmap = freeze().skia().asComposeImageBitmap()
/** A picture that is finished: from now on it is shown as it is, not copied anew for every frame. */
fun androidx.compose.ui.graphics.ImageBitmap.still(): androidx.compose.ui.graphics.ImageBitmap = also { androidx.compose.ui.graphics.stillBitmapOf(it).setImmutable() }
fun androidx.compose.ui.graphics.ImageBitmap.asAndroidBitmap(): android.graphics.Bitmap = asSkiaBitmap().let { android.graphics.Bitmap(it, null, mutable = !it.isImmutable) }
fun androidx.compose.ui.graphics.Path.asAndroidPath(): android.graphics.Path = android.graphics.Path(asSkiaPath())
fun android.graphics.Path.asComposePath(): androidx.compose.ui.graphics.Path = sk.asComposePath()
fun android.graphics.RenderEffect.asComposeRenderEffect(): androidx.compose.ui.graphics.RenderEffect = filter.asComposeRenderEffect()
fun androidx.compose.ui.graphics.Paint.asAndroidPaint(): android.graphics.Paint = android.graphics.Paint(androidx.compose.ui.graphics.nativePaintOf(this))
fun androidx.compose.ui.graphics.ColorFilter.asAndroidColorFilter(): android.graphics.ColorFilter = android.graphics.ColorFilter(androidx.compose.ui.graphics.skiaFilterOf(this))
fun ShaderBrush(s: android.graphics.Shader): androidx.compose.ui.graphics.ShaderBrush = androidx.compose.ui.graphics.ShaderBrush(s.skia())

fun androidx.compose.ui.graphics.TileMode.toAndroidTileMode(): android.graphics.Shader.TileMode = when (this) { androidx.compose.ui.graphics.TileMode.Repeated -> android.graphics.Shader.TileMode.REPEAT; androidx.compose.ui.graphics.TileMode.Mirror -> android.graphics.Shader.TileMode.MIRROR; androidx.compose.ui.graphics.TileMode.Decal -> android.graphics.Shader.TileMode.DECAL; else -> android.graphics.Shader.TileMode.CLAMP }
fun androidx.compose.ui.graphics.RenderEffect.asAndroidRenderEffect(): android.graphics.RenderEffect = android.graphics.RenderEffect(androidx.compose.ui.graphics.skiaEffectOf(this))
fun androidx.compose.ui.node.DelegatableNode.requireView(): android.view.View = android.view.View(android.app.Application.current)
fun FontFamily(t: android.graphics.Typeface): androidx.compose.ui.text.font.FontFamily = androidx.compose.ui.text.font.fontOf(t)
fun PlatformTextStyle(includeFontPadding: Boolean): androidx.compose.ui.text.PlatformTextStyle? = null
object MainExecutor : java.util.concurrent.Executor { override fun execute(r: java.lang.Runnable) { Host.mainQueue.post(this, r, 0) } }

/** Saved settings, one small file each, as Android keeps them: read once, written behind the app's back, never half. */
class Prefs private constructor(private val name: String) : SharedPreferences {
    private val file = java.io.File(java.io.File(Host.filesDir, "../shared_prefs"), "$name.json"); private val lock = Lock(); private val m = LinkedHashMap<String, Any>(); private val ears = LinkedHashSet<SharedPreferences.OnSharedPreferenceChangeListener>()
    init { runCatching { if (file.exists()) { val j = org.json.JSONObject(file.readText()); for (k in j.keys()) { val e = j.getJSONArray(k); m[k] = when (e.getString(0)) { "b" -> e.getBoolean(1); "i" -> e.getInt(1); "l" -> e.getString(1).toLong(); "f" -> Float.fromBits(e.getInt(1)); "x" -> LinkedHashSet<String>().also { s -> val a = e.getJSONArray(1); for (i in 0 until a.length()) s += a.getString(i) }; else -> e.getString(1) } } } } }
    override val all: Map<String, *> get() = lock.use { LinkedHashMap(m) }
    override fun contains(k: String) = lock.use { k in m }
    private inline fun <reified T> g(k: String): T? { val v = lock.use { m[k] } ?: return null; return v as? T ?: throw ClassCastException("$k is ${v::class.simpleName}") }
    override fun getBoolean(k: String, d: Boolean) = g<Boolean>(k) ?: d; override fun getFloat(k: String, d: Float) = g<Float>(k) ?: d; override fun getInt(k: String, d: Int) = g<Int>(k) ?: d; override fun getLong(k: String, d: Long) = g<Long>(k) ?: d; override fun getString(k: String, d: String?) = g<String>(k) ?: d; override fun getStringSet(k: String, d: Set<String>?): MutableSet<String>? = (g<Set<String>>(k) ?: d)?.let { LinkedHashSet(it) }
    override fun registerOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener) { lock.use { ears += l } }; override fun unregisterOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener) { lock.use { ears -= l } }
    private val io = Lock()
    private fun save() = io.use { val j = org.json.JSONObject(); for ((k, v) in all) j.put(k, org.json.JSONArray().apply { when (v) { is Boolean -> { put("b"); put(v) }; is Int -> { put("i"); put(v) }; is Long -> { put("l"); put(v.toString()) }; is Float -> { put("f"); put(v.toRawBits()) }; is Set<*> -> { put("x"); put(org.json.JSONArray().also { a -> v.forEach { a.put(it) } }) }; else -> { put("s"); put(v) } } })
        runCatching { file.parentFile?.mkdirs(); val t = java.io.File(file.path + ".new"); t.writeText(j.toString()); if (!t.renameTo(file)) { file.delete(); t.renameTo(file) } }.isSuccess }
    private var waiting = false
    override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor {
        private val c = LinkedHashMap<String, Any?>(); private var wipe = false; private fun p(k: String, v: Any?) = apply { c[k] = v }
        override fun clear() = apply { wipe = true }; override fun remove(k: String) = p(k, null); override fun putBoolean(k: String, v: Boolean) = p(k, v); override fun putFloat(k: String, v: Float) = p(k, v); override fun putInt(k: String, v: Int) = p(k, v); override fun putLong(k: String, v: Long) = p(k, v); override fun putString(k: String, v: String?) = p(k, v); override fun putStringSet(k: String, v: Set<String>?) = p(k, v?.let { LinkedHashSet(it) })
        private fun lay(): Boolean { val (ch, l) = lock.use { val ch = ArrayList<String>(); if (wipe) { ch += m.keys; m.clear() }; for ((k, v) in c) { if (v == null) { if (m.remove(k) != null) ch += k } else if (m.put(k, v) != v) ch += k }; ch.distinct() to ears.toList() }; if (ch.isNotEmpty() && l.isNotEmpty()) Host.onMain { for (k in ch) l.forEach { it.onSharedPreferenceChanged(this@Prefs, k) } }; return ch.isNotEmpty() }
        override fun commit(): Boolean { return !lay() || save() }
        override fun apply() { if (lay()) { val go = lock.use { if (waiting) false else { waiting = true; true } }; if (go) Host.later(60) { lock.use { waiting = false }; save() } } }
    }
    companion object { private val l = Lock(); private val a = HashMap<String, Prefs>(); fun of(n: String) = l.use { a.getOrPut(n) { Prefs(n) } }; fun flush() = l.use { a.values.toList() }.forEach { if (it.lock.use { it.waiting }) it.save() } }
}

object Services {
    private val made = HashMap<String, Any?>()
    fun of(n: String): Any? = made.getOrPut(n) { when (n) { "performance_hint" -> android.os.PerformanceHintManager(); Context.ACTIVITY_SERVICE -> android.app.ActivityManager(); Context.ALARM_SERVICE -> android.app.AlarmManager(); Context.AUDIO_SERVICE -> android.media.AudioManager(); Context.CAMERA_SERVICE -> android.hardware.camera2.CameraManager(); Context.CLIPBOARD_SERVICE -> ClipboardManager(); Context.CONNECTIVITY_SERVICE -> android.net.ConnectivityManager(); Context.DISPLAY_SERVICE -> android.hardware.display.DisplayManager(); Context.KEYGUARD_SERVICE -> android.app.KeyguardManager(); Context.LOCATION_SERVICE -> android.location.LocationManager(); Context.NOTIFICATION_SERVICE -> android.app.NotificationManager(); Context.POWER_SERVICE -> android.os.PowerManager(); Context.SENSOR_SERVICE -> android.hardware.SensorManager(); Context.VIBRATOR_SERVICE -> android.os.Vibrator(); Context.VIBRATOR_MANAGER_SERVICE -> android.os.VibratorManager(); Context.WINDOW_SERVICE -> android.view.WindowManager; else -> null } }
    private val names = mapOf("PerformanceHintManager" to "performance_hint", "ActivityManager" to "activity", "AlarmManager" to "alarm", "AudioManager" to "audio", "CameraManager" to "camera", "ClipboardManager" to "clipboard", "ConnectivityManager" to "connectivity", "DisplayManager" to "display", "KeyguardManager" to "keyguard", "LocationManager" to "location", "NotificationManager" to "notification", "PowerManager" to "power", "SensorManager" to "sensor", "Vibrator" to "vibrator", "VibratorManager" to "vibrator_manager", "WindowManager" to "window")
    fun of(c: java.lang.Class<*>): Any? = names[c.simpleName]?.let(::of)
}
object Permissions { fun granted(p: String): Boolean = Host.permission(p) == 1 }

/** What an Intent opens: a page of the app, a service or receiver of its own, or something of the device's. */
object Doors {
    val callbacks = ArrayList<ComponentCallbacks>(); private val ears = ArrayList<Pair<BroadcastReceiver, IntentFilter>>(); private val running = HashMap<String, android.app.Service>()
    fun open(c: Context, i: Intent) {
        val name = i.component?.className ?: if (i.action == Intent.ACTION_MAIN && i.`package` != null || i.data?.scheme == "thinn") "io.atmos.weather.MainActivity" else null
        if (name != null) { android.app.Stage.push(name, i); return }
        when (i.action) {
            "android.intent.action.CHOOSER" -> i.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)?.let { open(c, it) }
            Intent.ACTION_SEND -> Host.share(i.getStringExtra(Intent.EXTRA_TEXT) ?: i.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString(), i.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)?.let(Shelf::file), i.type)
            else -> { if (i.data != null && i.data!!.scheme !in listOf("package")) { if (!Host.openUrl(i.data.toString())) throw ActivityNotFoundException(i.toString()) } else if (i.action.orEmpty().startsWith("android.settings")) Host.openSettings() else throw ActivityNotFoundException("no page for " + i.action) }
        }
    }
    fun serve(c: Context, i: Intent): ComponentName? { val n = i.component?.className ?: return null; Host.onMain { val s = running.getOrPut(n) { (Registry.make(n) as? android.app.Service ?: return@onMain).also { it.begin() } }; s.onStartCommand(i, 0, ++ids) }; return i.component }
    private var ids = 0; private val holding = HashSet<android.app.Service>()
    /** A service that keeps on while the app is not in front (the quakes' line, driving) keeps the app awake. */ fun hold(s: android.app.Service, on: Boolean) { Host.onMain { if (if (on) holding.add(s) else holding.remove(s)) Host.stay(holding.isNotEmpty()) } }
    fun stop(i: Intent): Boolean { val s = running.remove(i.component?.className) ?: return false; hold(s, false); Host.onMain { s.onDestroy() }; return true }
    fun ended(s: android.app.Service) { val k = running.entries.firstOrNull { it.value === s }?.key ?: return; running.remove(k); hold(s, false); Host.onMain { s.onDestroy() } }
    fun broadcast(c: Context, i: Intent) { val n = i.component?.className; Host.onMain { if (n != null) (Registry.make(n) as? BroadcastReceiver)?.onReceive(c.applicationContext, i) else ears.filter { i.action in it.second.actions }.forEach { it.first.onReceive(c.applicationContext, i) } } }
    fun listen(r: BroadcastReceiver?, f: IntentFilter): Intent? { if (r != null) ears += r to f; return if ("android.intent.action.BATTERY_CHANGED" in f.actions) Host.battery() else null }
    fun unlisten(r: BroadcastReceiver) { ears.removeAll { it.first === r } }
}

/** Files behind a content address: what the person picked, what the app shares, and new pictures on their way to the photo library. */
object Shelf {
    private val made = HashMap<String, Pair<java.io.File, ContentValues?>>(); private var n = 0; private var picks = Prefs.of("compat_picked")
    fun add(f: java.io.File, keep: Boolean = false): Uri { val u = Uri.parse("content://thinn/${++n}-" + Uri.encode(f.name)); made[u.toString()] = f to null; return u }
    fun file(u: Uri): java.io.File? = if (u.scheme == "file") java.io.File(u.path!!) else made[u.toString()]?.first ?: picks.getString(u.toString(), null)?.let { java.io.File(Host.filesDir, it) }
    fun read(u: Uri): java.io.InputStream? = if (u.scheme == "android.resource") java.io.FileInputStream(Res.file(u.lastPathSegment!!.toIntOrNull() ?: Res.id("raw", u.lastPathSegment!!))) else file(u)?.let { java.io.FileInputStream(it) }
    fun write(u: Uri): java.io.OutputStream? = file(u)?.let { it.parentFile?.mkdirs(); java.io.FileOutputStream(it) }
    fun insert(u: Uri, v: ContentValues?): Uri? { val name = v?.m?.get("_display_name")?.toString() ?: "thinn-${++n}"; val f = java.io.File(java.io.File(Host.cacheDir, "shelf").also { it.mkdirs() }, name); f.writeBytes(ByteArray(0)); val a = add(f); made[a.toString()] = f to v; if (v?.m?.get("is_pending") == null) Host.later(4000) { publish(a) }; return a }
    fun update(u: Uri, v: ContentValues?): Int { if (v?.m?.get("is_pending") == 0) publish(u); return 1 }
    private fun publish(u: Uri) { val f = made[u.toString()]?.first ?: return; if (f.exists() && f.length() > 0) Host.toPhotos(f) }
    fun delete(u: Uri): Int { file(u)?.delete(); made.remove(u.toString()); return 1 }
    fun keep(u: Uri) { val f = file(u) ?: return; val d = java.io.File(java.io.File(Host.filesDir, "picked").also { it.mkdirs() }, f.name); if (!d.exists()) f.copyTo(d); picks.edit().putString(u.toString(), "picked/" + f.name).apply() }
    fun type(u: Uri) = when (file(u)?.name?.substringAfterLast('.')?.lowercase()) { "png" -> "image/png"; "jpg", "jpeg" -> "image/jpeg"; "heic" -> "image/heic"; "gif" -> "image/gif"; "mp4", "mov" -> "video/mp4"; "m4a" -> "audio/mp4"; "mp3" -> "audio/mpeg"; "wav" -> "audio/wav"; else -> null }
    fun query(u: Uri, p: Array<String>?, s: String?, a: Array<String>?, o: String?): android.database.Cursor? = if (u.authority == "com.android.calendar") Host.calendar(u, p) else file(u)?.let { f -> val c = p ?: arrayOf("_display_name", "_size"); android.database.ListCursor(c, listOf(c.map { when (it) { "_display_name" -> f.name; "_size" -> f.length(); else -> null } })) }
}

object Res {
    private class E(val type: String, val name: String, val path: String)
    private val all: Map<Int, E> by lazy { val m = HashMap<Int, E>(); java.io.File(Host.assetsDir.substringBeforeLast('/') + "/res/index.txt").readText().lineSequence().forEach { l -> val p = l.split('\t'); if (p.size == 4) m[p[0].toInt()] = E(p[1], p[2], p[3]) }; m }
    private val ids: Map<String, Int> by lazy { all.entries.associate { it.value.type + "/" + it.value.name to it.key } }
    fun id(t: String, n: String) = ids["$t/$n"] ?: 0; fun name(id: Int) = all[id]?.name ?: ""; fun type(id: Int) = all[id]?.type ?: ""
    fun file(id: Int) = java.io.File(Host.assetsDir.substringBeforeLast('/') + "/res/" + (all[id]?.path ?: throw android.content.res.Resources.NotFoundException("#$id")))
    fun string(id: Int) = all[id]?.path ?: ""; fun color(id: Int) = runCatching { android.graphics.Color.parseColor(all[id]!!.path) }.getOrDefault(0)
    fun isXml(id: Int) = all[id]?.path?.endsWith(".xml") == true
    fun drawable(id: Int): android.graphics.drawable.Drawable? = if (all[id] == null) null else if (isXml(id)) android.graphics.drawable.VectorPicture.read(file(id).readText()) else android.graphics.BitmapFactory.decodeFile(file(id).path)?.let { android.graphics.drawable.BitmapDrawable(android.content.res.Resources.getSystem(), it) }
}

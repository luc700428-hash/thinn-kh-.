@file:Suppress("ALL")
package android.os

import android.compat.Host
import kotlin.jvm.JvmName

interface Parcelable { fun writeToParcel(d: Parcel, f: Int) {}; fun describeContents() = 0; interface Creator<T> }
open class Parcel; interface IBinder; open class Binder : IBinder
class Fd(val file: java.io.File)
open class UserHandle : Parcelable
open class BaseBundle { internal val m = LinkedHashMap<String, Any?>()
    val isEmpty get() = m.isEmpty(); fun size() = m.size; fun containsKey(k: String) = k in m; fun keySet(): MutableSet<String> = m.keys; fun get(k: String): Any? = m[k]; fun remove(k: String) { m.remove(k) }; fun clear() = m.clear()
    private inline fun <reified T> g(k: String, d: T): T = m[k] as? T ?: d
    fun getBoolean(k: String, d: Boolean = false) = g(k, d); fun getInt(k: String, d: Int = 0) = g(k, d); fun getLong(k: String, d: Long = 0) = g(k, d); fun getDouble(k: String, d: Double = 0.0) = g(k, d); fun getFloat(k: String, d: Float = 0f) = g(k, d)
    fun getString(k: String): String? = m[k] as? String; fun getString(k: String, d: String) = g(k, d); fun getStringArray(k: String) = m[k] as? Array<String>; fun getIntArray(k: String) = m[k] as? IntArray; fun getLongArray(k: String) = m[k] as? LongArray
    fun putBoolean(k: String, v: Boolean) { m[k] = v }; fun putInt(k: String, v: Int) { m[k] = v }; fun putLong(k: String, v: Long) { m[k] = v }; fun putDouble(k: String, v: Double) { m[k] = v }; fun putString(k: String, v: String?) { m[k] = v }; fun putStringArray(k: String, v: Array<String>?) { m[k] = v }; fun putIntArray(k: String, v: IntArray?) { m[k] = v } }
class Bundle() : BaseBundle(), Parcelable { constructor(b: Bundle?) : this() { b?.let { m.putAll(it.m) } }; constructor(n: Int) : this()
    fun getCharSequence(k: String) = m[k] as? CharSequence; fun getCharSequenceArray(k: String) = m[k] as? Array<CharSequence>; fun getBundle(k: String) = m[k] as? Bundle; fun <T> getParcelable(k: String): T? = m[k] as? T; fun <T : Any> getParcelable(k: String, c: java.lang.Class<T>): T? = m[k] as? T; fun <T : Parcelable> getParcelableArrayList(k: String): ArrayList<T>? = m[k] as? ArrayList<T>; fun getStringArrayList(k: String) = m[k] as? ArrayList<String>; fun getFloatArray(k: String) = m[k] as? FloatArray
    fun putBundle(k: String, v: Bundle?) { m[k] = v }; fun putCharSequence(k: String, v: CharSequence?) { m[k] = v }; fun putCharSequenceArray(k: String, v: Array<CharSequence>?) { m[k] = v }; fun putFloat(k: String, v: Float) { m[k] = v }; fun putParcelable(k: String, v: Parcelable?) { m[k] = v }; fun putParcelableArrayList(k: String, v: ArrayList<out Parcelable>?) { m[k] = v }; fun putStringArrayList(k: String, v: ArrayList<String>?) { m[k] = v }; fun putAll(b: Bundle) { m.putAll(b.m) }
    companion object { val EMPTY = Bundle() } }
/** Android's version, for what asks for it: the newest, so that every effect the app can draw is drawn. */
open class Build { companion object { val BRAND = Host.brand; val FINGERPRINT = Host.model; val HARDWARE = Host.model; val MANUFACTURER = Host.brand; val MODEL = Host.model; val DEVICE = Host.model; val PRODUCT = Host.model; val BOARD = ""; val ID = ""; val DISPLAY = ""; val SUPPORTED_ABIS = arrayOf("arm64-v8a"); val SOC_MODEL = ""; val SOC_MANUFACTURER = "" }
    open class VERSION { companion object { const val SDK_INT = 36; val RELEASE = Host.version; const val MEDIA_PERFORMANCE_CLASS = 35; const val CODENAME = "REL"; const val SECURITY_PATCH = ""; const val INCREMENTAL = ""; const val SDK_INT_FULL = 3600000 } }
    open class VERSION_CODES { companion object { const val M = 23; const val N = 24; const val N_MR1 = 25; const val O = 26; const val O_MR1 = 27; const val P = 28; const val Q = 29; const val R = 30; const val S = 31; const val S_V2 = 32; const val TIRAMISU = 33; const val UPSIDE_DOWN_CAKE = 34; const val VANILLA_ICE_CREAM = 35; const val BAKLAVA = 36 } } }
class Looper internal constructor(internal val q: Host.Queue) { val thread: java.lang.Thread get() = q.thread; val isCurrentThread get() = q.isCurrent; @JvmName("quit_") fun quit() = q.stop(); fun quitSafely() = q.stop()
    companion object { private val main by lazy { Looper(Host.mainQueue) }; fun getMainLooper() = main; fun myLooper(): Looper? = if (Host.mainQueue.isCurrent) main else Host.currentQueue()?.let { Looper(it) } }
    override fun equals(other: Any?) = other is Looper && other.q === q; override fun hashCode() = q.hashCode() }
open class Message { var what = 0; var arg1 = 0; var arg2 = 0; var obj: Any? = null }
open class Handler(val looper: Looper, private val cb: Any? = null) { constructor() : this(Looper.getMainLooper())
    fun post(r: java.lang.Runnable) = looper.q.post(this, r, 0); fun postDelayed(r: java.lang.Runnable, ms: Long) = looper.q.post(this, r, ms); fun postDelayed(r: java.lang.Runnable, token: Any?, ms: Long) = looper.q.post(token ?: this, r, ms); fun postAtFrontOfQueue(r: java.lang.Runnable) = post(r)
    fun post(r: () -> Unit) = post(java.lang.Runnable { r() }); fun postDelayed(r: () -> Unit, ms: Long) = postDelayed(java.lang.Runnable { r() }, ms)
    fun removeCallbacks(r: java.lang.Runnable) { looper.q.drop(null, r) }; fun removeCallbacksAndMessages(t: Any?) { looper.q.drop(t ?: this, null) }
    companion object { fun createAsync(l: Looper) = Handler(l) } }
open class HandlerThread(private val n: String, private val p: Int = 0) { private var q: Host.Queue? = null; var name = n; fun start() { if (q == null) q = Host.newThread(n, p < 0) }; val looper: Looper get() { start(); return Looper(q!!) }; fun quitSafely(): Boolean { q?.stop(); return true }; fun quit() = quitSafely(); fun isAlive() = q != null; fun join() {}; fun interrupt() {} }
open class SystemClock { companion object { fun elapsedRealtime() = Host.uptime(); fun uptimeMillis() = Host.uptime(); fun elapsedRealtimeNanos() = Host.uptimeNanos(); fun currentNetworkTimeClock(): java.time.Clock = java.time.Clock.systemUTC(); fun sleep(ms: Long) = java.lang.Thread.sleep(ms) } }
open class Process { companion object { const val THREAD_PRIORITY_AUDIO = -16; const val THREAD_PRIORITY_DISPLAY = -4; const val THREAD_PRIORITY_BACKGROUND = 10; const val THREAD_PRIORITY_URGENT_DISPLAY = -8; const val THREAD_PRIORITY_DEFAULT = 0; const val THREAD_PRIORITY_URGENT_AUDIO = -19
    private val began = Host.uptime(); fun getStartElapsedRealtime() = began; fun getStartUptimeMillis() = began; fun killProcess(p: Int) { Host.quit() }; fun myPid() = 1; fun myTid() = 1; fun myUid() = 1; fun setThreadPriority(p: Int) {}; fun setThreadPriority(t: Int, p: Int) {} } }
class CancellationSignal { private var f: (() -> Unit)? = null; var isCanceled = false; private set; fun cancel() { isCanceled = true; f?.invoke() }; fun interface OnCancelListener { fun onCancel() }; @JvmName("l_") fun setOnCancelListener(l: OnCancelListener?) { f = { l?.onCancel() } } }
class ParcelFileDescriptor internal constructor(val file: java.io.File) : java.io.Closeable, Parcelable { val fileDescriptor get() = Fd(file); override fun close() {}; companion object { const val MODE_READ_ONLY = 1; fun open(f: java.io.File, m: Int) = ParcelFileDescriptor(f) } }
open class PerformanceHintManager { fun createHintSession(t: IntArray, n: Long): Session? = null; open class Session : java.io.Closeable { fun reportActualWorkDuration(n: Long) {}; fun updateTargetWorkDuration(n: Long) {}; override fun close() {} } }
open class PowerManager { fun isIgnoringBatteryOptimizations(p: String) = true; val isInteractive get() = Host.awake; val isPowerSaveMode get() = Host.lowPower; val isDeviceIdleMode = false; val currentThermalStatus get() = 0; fun newWakeLock(f: Int, t: String) = WakeLock(); class WakeLock { fun acquire(ms: Long = 0) {}; fun release() {}; var isHeld = false; @JvmName("rc_") fun setReferenceCounted(b: Boolean) {} }
    companion object { const val PARTIAL_WAKE_LOCK = 1; const val THERMAL_STATUS_SEVERE = 3; const val THERMAL_STATUS_MODERATE = 2 } }
class VibrationAttributes(val usage: Int) : Parcelable { companion object { const val USAGE_ALARM = 17; const val USAGE_PHYSICAL_EMULATION = 34; const val USAGE_TOUCH = 18; const val USAGE_NOTIFICATION = 49; const val USAGE_HARDWARE_FEEDBACK = 50; const val USAGE_MEDIA = 19; fun createForUsage(u: Int) = VibrationAttributes(u) } }
/** A tremor as a list of moments: when, how strong, how long, how crisp. The device plays it with its own engine. */
class VibrationEffect(val beats: List<Beat>, val repeatFrom: Int = -1) : Parcelable { class Beat(val at: Long, val length: Long, val power: Float, val crisp: Float)
    companion object { const val DEFAULT_AMPLITUDE = -1; const val EFFECT_CLICK = 0; const val EFFECT_DOUBLE_CLICK = 1; const val EFFECT_TICK = 2; const val EFFECT_HEAVY_CLICK = 5
        fun createPredefined(e: Int) = VibrationEffect(when (e) { EFFECT_TICK -> listOf(Beat(0, 0, .45f, .7f)); EFFECT_HEAVY_CLICK -> listOf(Beat(0, 0, 1f, .5f)); EFFECT_DOUBLE_CLICK -> listOf(Beat(0, 0, .8f, .6f), Beat(120, 0, .8f, .6f)); else -> listOf(Beat(0, 0, .75f, .6f)) })
        fun createOneShot(ms: Long, a: Int) = VibrationEffect(listOf(Beat(0, ms, if (a < 0) .8f else a / 255f, .5f)))
        fun createWaveform(t: LongArray, r: Int): VibrationEffect { var at = 0L; val o = ArrayList<Beat>(); t.forEachIndexed { i, d -> if (i % 2 == 1 && d > 0) o += Beat(at, d, .9f, .5f); at += d }; return VibrationEffect(o, r) }
        fun createWaveform(t: LongArray, a: IntArray, r: Int): VibrationEffect { var at = 0L; val o = ArrayList<Beat>(); t.forEachIndexed { i, d -> if (a[i] != 0 && d > 0) o += Beat(at, d, if (a[i] < 0) .8f else a[i] / 255f, .5f); at += d }; return VibrationEffect(o, r) }
        fun startComposition() = Composition() }
    class Composition { private val b = ArrayList<Beat>(); private var at = 0L
        fun addPrimitive(p: Int, s: Float = 1f, d: Int = 0): Composition { at += d; val (len, pw, cr) = when (p) { PRIMITIVE_TICK -> Triple(0L, .5f, .8f); PRIMITIVE_LOW_TICK -> Triple(0L, .45f, .25f); PRIMITIVE_THUD -> Triple(90L, .95f, .1f); PRIMITIVE_SPIN -> Triple(60L, .7f, .35f); PRIMITIVE_QUICK_RISE -> Triple(110L, .65f, .5f); PRIMITIVE_SLOW_RISE -> Triple(280L, .5f, .4f); PRIMITIVE_QUICK_FALL -> Triple(70L, .6f, .5f); else -> Triple(0L, .85f, .65f) }; b += Beat(at, len, (pw * s).coerceIn(0f, 1f), cr); at += len.coerceAtLeast(12); return this }
        fun compose() = VibrationEffect(b.toList())
        companion object { const val PRIMITIVE_CLICK = 1; const val PRIMITIVE_THUD = 2; const val PRIMITIVE_SPIN = 3; const val PRIMITIVE_QUICK_RISE = 4; const val PRIMITIVE_SLOW_RISE = 5; const val PRIMITIVE_QUICK_FALL = 6; const val PRIMITIVE_TICK = 7; const val PRIMITIVE_LOW_TICK = 8 } } }
open class Vibrator { fun hasVibrator() = Host.canTremble; fun hasAmplitudeControl() = Host.canTremble; fun areAllEffectsSupported(vararg e: Int) = VIBRATION_EFFECT_SUPPORT_YES; fun areAllPrimitivesSupported(vararg e: Int) = true; fun arePrimitivesSupported(vararg e: Int) = BooleanArray(e.size) { true }; fun getPrimitiveDurations(vararg p: Int) = IntArray(p.size) { 20 }; fun vibrate(e: VibrationEffect) = Host.tremble(e, false); fun vibrate(e: VibrationEffect, a: VibrationAttributes) = Host.tremble(e, a.usage == VibrationAttributes.USAGE_ALARM); fun vibrate(e: VibrationEffect, a: android.media.AudioAttributes?) = Host.tremble(e, true); fun cancel() = Host.still()
    companion object { const val VIBRATION_EFFECT_SUPPORT_UNKNOWN = 0; const val VIBRATION_EFFECT_SUPPORT_YES = 1; const val VIBRATION_EFFECT_SUPPORT_NO = 2 } }
open class VibratorManager { val defaultVibrator = Vibrator() }
open class Environment { companion object { const val DIRECTORY_PICTURES = "Pictures"; const val DIRECTORY_MOVIES = "Movies"; const val DIRECTORY_DCIM = "DCIM"; const val DIRECTORY_MUSIC = "Music"; const val DIRECTORY_DOWNLOADS = "Download" } }
open class StrictMode
open class Debug { companion object { fun getNativeHeapAllocatedSize() = 0L; fun getPss() = 0L } }

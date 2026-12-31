@file:Suppress("ALL")
package android.util

import kotlin.jvm.JvmName

open class LruCache<K, V>(private var limit: Int) {
    private val m = LinkedHashMap<K, V>(); private var held = 0; private val lock = android.compat.Lock()
    protected open fun sizeOf(key: K, value: V): Int = 1
    protected open fun entryRemoved(evicted: Boolean, key: K, old: V, new: V?) {}
    fun get(k: K): V? = lock.use { val v = m.remove(k); if (v != null) m[k] = v; v }
    fun put(k: K, v: V): V? { val old = lock.use { val o = m.remove(k); if (o != null) held -= sizeOf(k, o); m[k] = v; held += sizeOf(k, v); o }; if (old != null) entryRemoved(false, k, old, v); trimToSize(limit); return old }
    fun remove(k: K): V? { val o = lock.use { m.remove(k)?.also { held -= sizeOf(k, it) } }; if (o != null) entryRemoved(false, k, o, null); return o }
    fun trimToSize(n: Int) { while (true) { val e = lock.use { if (held <= n || m.isEmpty()) null else m.entries.first().let { x -> val p = x.key to x.value; m.remove(p.first); held -= sizeOf(p.first, p.second); p } } ?: return; entryRemoved(true, e.first, e.second, null) } }
    fun resize(n: Int) { limit = n; trimToSize(n) }
    fun evictAll() = trimToSize(-1); fun size() = held; fun maxSize() = limit; fun snapshot(): Map<K, V> = lock.use { LinkedHashMap(m) }
}
class SparseArray<E> { private val m = LinkedHashMap<Int, E>(); fun get(i: Int): E? = m[i]; fun put(i: Int, e: E) { m[i] = e }; fun size() = m.size; fun clear() = m.clear() }
open class Log { companion object {
    private fun p(l: String, t: String?, m: String?, e: Throwable? = null): Int { android.compat.Host.log("$l/$t: ${m ?: ""}${if (e != null) "\n" + e.stackTraceToString() else ""}"); return 0 }
    fun v(t: String?, m: String?) = 0; fun d(t: String?, m: String?) = 0; fun d(t: String?, m: String?, e: Throwable?) = 0; fun i(t: String?, m: String?) = p("I", t, m); fun i(t: String?, m: String?, e: Throwable?) = p("I", t, m, e)
    fun w(t: String?, m: String?) = p("W", t, m); fun w(t: String?, m: String?, e: Throwable?) = p("W", t, m, e); fun w(t: String?, e: Throwable?) = p("W", t, null, e); fun e(t: String?, m: String?) = p("E", t, m); fun e(t: String?, m: String?, e: Throwable?) = p("E", t, m, e)
    fun getStackTraceString(e: Throwable?) = e?.stackTraceToString() ?: "" } }
@OptIn(kotlin.io.encoding.ExperimentalEncodingApi::class)
open class Base64 { companion object {
    const val DEFAULT = 0; const val NO_PADDING = 1; const val NO_WRAP = 2; const val CRLF = 4; const val URL_SAFE = 8
    fun decode(s: String, f: Int): ByteArray { val t = s.filterNot { it.isWhitespace() || it == '=' }.replace('-', '+').replace('_', '/'); return kotlin.io.encoding.Base64.Default.decode(t + "=".repeat((4 - t.length % 4) % 4)) }
    fun decode(b: ByteArray, f: Int) = decode(b.decodeToString(), f)
    fun encodeToString(b: ByteArray, f: Int): String { var s = (if (f and URL_SAFE != 0) kotlin.io.encoding.Base64.UrlSafe else kotlin.io.encoding.Base64.Default).encode(b); if (f and NO_PADDING != 0) s = s.trimEnd('='); if (f and NO_WRAP == 0) s = s.chunked(76).joinToString("") { it + "\n" }; return s }
    fun encode(b: ByteArray, f: Int) = encodeToString(b, f).encodeToByteArray() } }
open class DisplayMetrics { var density = 1f; var densityDpi = 160; var scaledDensity = 1f; var heightPixels = 0; var widthPixels = 0; var xdpi = 160f; var ydpi = 160f; companion object { const val DENSITY_DEFAULT = 160 } }
class Size(val width: Int, val height: Int) { override fun equals(other: Any?) = other is Size && other.width == width && other.height == height; override fun hashCode() = width * 31 + height; override fun toString() = "${width}x$height" }
class SizeF(val width: Float, val height: Float) : android.os.Parcelable { override fun equals(other: Any?) = other is SizeF && other.width == width && other.height == height; override fun hashCode() = width.toBits() * 31 + height.toBits(); override fun toString() = "${width}x$height" }
class Range<T : Comparable<T>>(val lower: T, val upper: T) { fun contains(v: T) = v >= lower && v <= upper; fun clamp(v: T) = v.coerceIn(lower, upper); override fun equals(other: Any?) = other is Range<*> && other.lower == lower && other.upper == upper; override fun hashCode() = lower.hashCode() * 31 + upper.hashCode() }
class Rational(val numerator: Int, val denominator: Int) { @JvmName("f_") fun floatValue() = numerator.toFloat() / denominator; fun toFloat() = floatValue() }
open class TypedValue { companion object { const val COMPLEX_UNIT_PX = 0; const val COMPLEX_UNIT_DIP = 1; const val COMPLEX_UNIT_SP = 2; fun applyDimension(u: Int, v: Float, m: DisplayMetrics) = when (u) { 1 -> v * m.density; 2 -> v * m.scaledDensity; else -> v } } }
class AtomicFile(private val f: java.io.File) {
    private val t = java.io.File(f.path + ".new"); val baseFile get() = f
    fun startWrite(): java.io.FileOutputStream { f.parentFile?.mkdirs(); return java.io.FileOutputStream(t) }
    fun finishWrite(o: java.io.FileOutputStream?) { o?.close(); if (!t.renameTo(f)) { f.delete(); t.renameTo(f) } }
    fun failWrite(o: java.io.FileOutputStream?) { o?.close(); t.delete() }
    fun openRead() = java.io.FileInputStream(f); fun readFully() = f.readBytes(); fun delete() { f.delete(); t.delete() }
}
open class Xml { companion object { fun newPullParser(): org.xmlpull.v1.XmlPullParser = org.xmlpull.v1.XmlPullParser() } }
interface AttributeSet

@file:Suppress("ALL")
package kotlin.text
import java.util.Locale
import java.lang.str.String
import java.lang.str.codePointAt
import java.lang.str.appendCodePoint
import kotlin.math.*

object Charsets { val UTF_8 = java.nio.charset.Charset("UTF-8"); val US_ASCII = java.nio.charset.Charset("US-ASCII"); val ISO_8859_1 = java.nio.charset.Charset("ISO-8859-1"); val UTF_16 = java.nio.charset.Charset("UTF-16") }
fun String.toByteArray(c: java.nio.charset.Charset = Charsets.UTF_8): ByteArray = if (c.name == "ISO-8859-1") ByteArray(length) { this[it].code.toByte() } else encodeToByteArray()
fun ByteArray.toString(c: java.nio.charset.Charset): String = String(this, c)
fun String.lowercase(l: Locale): String = lowercase(); fun String.uppercase(l: Locale): String = uppercase(); fun Char.titlecase(l: Locale) = titlecase()
fun String.codePointCount(a: Int, b: Int): Int { var n = 0; var i = a; while (i < b) { if (this[i].isHighSurrogate() && i + 1 < b && this[i + 1].isLowSurrogate()) i++; i++; n++ }; return n }
fun String.offsetByCodePoints(a: Int, k: Int): Int { var i = a; repeat(k) { if (i >= length) throw IndexOutOfBoundsException(); if (this[i].isHighSurrogate() && i + 1 < length) i++; i++ }; return i }
fun StringBuilder.setLength(n: Int) { kotlin.text.StringBuilder().let { }; while (length > n) deleteAt(length - 1) }
fun String.Companion.format(f: String, vararg a: Any?): String = Fmt.format(f, a); fun String.Companion.format(l: Locale?, f: String, vararg a: Any?): String = Fmt.format(f, a)
fun String.format(vararg a: Any?): String = Fmt.format(this, a); fun String.format(l: Locale?, vararg a: Any?): String = Fmt.format(this, a)
/** java.util.Formatter's rules for the signs the app uses: %s %d %f %x %X %c %b %e %% with flags, width and precision. */
object Fmt { private val re = Regex("%(?:(\\d+)\\$)?([-+ 0,#(]*)(\\d+)?(?:\\.(\\d+))?([a-zA-Z%])")
    fun format(f: String, a: Array<out Any?>): String { var n = 0; return re.replace(f) { m -> val (ix, fl, w, p, c) = m.destructured; if (c == "%") return@replace pad("%", fl, w); if (c == "n") return@replace "\n"; val v = if (ix.isNotEmpty()) a[ix.toInt() - 1] else a[n++]
        when (c) { "s", "S" -> { var s = v.toString(); if (p.isNotEmpty()) s = s.take(p.toInt()); if (c == "S") s = s.uppercase(); pad(s, fl, w) }; "c" -> pad(if (v is Int) v.toChar().toString() else v.toString(), fl, w); "b" -> pad((v != null && v != false).toString(), fl, w)
            "x", "X" -> { var s = when (v) { is Byte -> (v.toInt() and 255).toString(16); is Int -> v.toUInt().toString(16); is Long -> v.toULong().toString(16); is Short -> (v.toInt() and 65535).toString(16); null -> "null"; else -> throw IllegalArgumentException("x != ${v::class.simpleName}") }; if ('#' in fl) s = "0x$s"; if (c == "X") s = s.uppercase(); num(s, "", fl, w) }
            "d" -> if (v == null) pad("null", fl, w) else { val l = when (v) { is Int -> v.toLong(); is Long -> v; is Short -> v.toLong(); is Byte -> v.toLong(); else -> throw IllegalArgumentException("d != ${v::class.simpleName}") }; val s = l.toString().removePrefix("-"); num(if (',' in fl) group(s) else s, if (l < 0) "-" else if ('+' in fl) "+" else if (' ' in fl) " " else "", fl, w) }
            "f", "e", "E", "g" -> if (v == null) pad("null", fl, w) else { val d = when (v) { is Double -> v; is Float -> v.toDouble(); else -> throw IllegalArgumentException("f != ${v::class.simpleName}") }; val neg = d < 0 || (d == 0.0 && 1 / d < 0); val sg = if (neg) "-" else if ('+' in fl) "+" else if (' ' in fl) " " else ""; if (d.isNaN()) pad("NaN", fl, w) else if (d.isInfinite()) pad(sg + "Infinity", fl, w) else { val k = if (p.isEmpty()) 6 else p.toInt(); if (c == "f") { val s = fixed(abs(d), k); num(if (',' in fl) group(s) else s, sg, fl, w) } else { var e = if (d == 0.0) 0 else floor(log10(abs(d))).toInt(); var s = fixed(abs(d) / 10.0.pow(e), k); if (s.startsWith("10")) { e++; s = fixed(abs(d) / 10.0.pow(e), k) }; num(s + "e" + (if (e < 0) "-" else "+") + abs(e).toString().padStart(2, '0'), sg, fl, w) } } }
            else -> throw IllegalArgumentException("unknown sign $c") } } }
    private fun pad(s: String, f: String, w: String) = if (w.isEmpty()) s else if ('-' in f) s.padEnd(w.toInt()) else s.padStart(w.toInt()); private fun num(s: String, g: String, f: String, w: String): String = if (w.isNotEmpty() && '0' in f) g + s.padStart(w.toInt() - g.length, '0') else pad(g + s, f, w)
    private fun group(s: String): String { val i = s.substringBefore('.'); return i.reversed().chunked(3).joinToString(",").reversed() + s.drop(i.length) }
    /** Rounds half up on the shortest decimal that names the number, as Java does. */
    fun fixed(d: Double, k: Int): String { var s = d.toString(); var e = 0; if ('E' in s || 'e' in s) { e = s.substringAfterLast('E').substringAfterLast('e').toInt(); s = s.substringBefore('E').substringBefore('e') }; var i = s.substringBefore('.'); var f = s.substringAfter('.', ""); if (e > 0) { f = f.padEnd(e, '0'); i += f.take(e); f = f.drop(e) } else if (e < 0) { i = i.padStart(-e + 1, '0'); f = i.takeLast(-e) + f; i = i.dropLast(-e) }; i = i.trimStart('0').ifEmpty { "0" }
        if (f.length > k) { val up = f[k] >= '5'; f = f.take(k); if (up) { val t = (i + f).toCharArray(); var j = t.size - 1; while (j >= 0) { if (t[j] == '9') { t[j] = '0'; j-- } else { t[j]++; break } }; var r = t.concatToString(); if (j < 0) r = "1$r"; i = r.dropLast(k); f = r.takeLast(k).let { if (k == 0) "" else it } } } else f = f.padEnd(k, '0'); return if (k == 0) i else "$i.$f" } }

@file:Suppress("ALL")
package android.text
import android.graphics.Canvas
import android.graphics.Paint
import kotlin.math.*
open class TextPaint(f: Int = 1) : Paint(f) { constructor(p: Paint) : this(1) { set(p); textSize = p.textSize; typeface = p.typeface } }
interface Spanned : CharSequence { companion object { const val SPAN_EXCLUSIVE_EXCLUSIVE = 33; const val SPAN_INCLUSIVE_EXCLUSIVE = 17; const val SPAN_INCLUSIVE_INCLUSIVE = 18 } }
open class SpannableString(private val s: CharSequence) : Spanned { internal val spans = ArrayList<Triple<Any, Int, Int>>(); fun setSpan(w: Any, a: Int, b: Int, f: Int) { spans += Triple(w, a, b) }; override val length get() = s.length; override fun get(index: Int) = s[index]; override fun subSequence(startIndex: Int, endIndex: Int) = s.subSequence(startIndex, endIndex); override fun toString() = s.toString() }
open class TextUtils { enum class TruncateAt { START, MIDDLE, END, MARQUEE }
    companion object { fun isEmpty(s: CharSequence?) = s.isNullOrEmpty(); fun equals(a: CharSequence?, b: CharSequence?) = a?.toString() == b?.toString(); fun join(d: CharSequence, l: Iterable<*>) = l.joinToString(d)
        fun ellipsize(s: CharSequence, p: TextPaint, w: Float, t: TruncateAt): CharSequence { if (p.measureText(s.toString()) <= w) return s; val n = p.breakText(s.toString(), true, w - p.measureText("…"), null); return s.substring(0, n).trimEnd() + "…" } } }
abstract class Layout(val text: CharSequence, val paint: TextPaint, val width: Int) { enum class Alignment { ALIGN_NORMAL, ALIGN_OPPOSITE, ALIGN_CENTER }
    abstract val height: Int; abstract val lineCount: Int; abstract fun draw(c: Canvas); abstract fun getLineWidth(i: Int): Float; abstract fun getLineBaseline(i: Int): Int; abstract fun getEllipsisCount(i: Int): Int; abstract fun getLineTop(i: Int): Int; abstract fun getLineEnd(i: Int): Int; fun getLineBottom(i: Int) = getLineTop(i + 1)
    companion object { const val BREAK_STRATEGY_SIMPLE = 0; const val BREAK_STRATEGY_HIGH_QUALITY = 1; const val BREAK_STRATEGY_BALANCED = 2; const val HYPHENATION_FREQUENCY_NONE = 0; const val HYPHENATION_FREQUENCY_NORMAL = 1; fun getDesiredWidth(s: CharSequence, p: TextPaint) = s.toString().split('\n').maxOf { p.measureText(it) } } }
class StaticLayout private constructor(s: CharSequence, p: TextPaint, w: Int, private val al: Alignment, private val add: Float, private val mult: Float, max: Int, cut: TextUtils.TruncateAt?) : Layout(s, p, w) {
    constructor(s: CharSequence, p: TextPaint, w: Int, a: Alignment, m: Float, x: Float, pad: Boolean) : this(s, p, w, a, x, m, Int.MAX_VALUE, null)
    private class L(val s: String, val w: Float, val end: Int, val cut: Int); private val fm = p.fontMetrics; private val lh = ceil((fm.descent - fm.ascent) * mult + add).toInt(); private val lines = ArrayList<L>()
    init {
        val t = s.toString(); var i = 0
        while (i <= t.length) {
            val nl = t.indexOf('\n', i).let { if (it < 0) t.length else it }; var from = i
            do {
                var to = nl
                if (p.measureText(t.substring(from, nl)) > w) {
                    var n = p.breakText(t.substring(from, nl), true, w.toFloat(), null).coerceAtLeast(1); to = from + n
                    // Chinese and Japanese may break between any two signs, words of letters only at a space; closing marks never start a line.
                    fun ok(k: Int) = t[k - 1] == ' ' || t[k - 1] == '-' || ((t[k - 1].code > 0x2E7F || t[k].code > 0x2E7F) && t[k] !in "，。、！？；：）」』》】…·%,.!?;:)" && t[k - 1] !in "（「『《【(")
                    if (to < nl) { var k = to; while (k > from + 1 && !ok(k)) k--; if (k > from + 1 || ok(k)) to = k }
                }
                val line = t.substring(from, to).trimEnd(' '); lines += L(line, p.measureText(line), to, 0); from = to
                if (lines.size > max) break
            } while (from < nl)
            i = nl + 1; if (lines.size > max) break
        }
        if (lines.size > max) { val keep = lines[max - 1]; while (lines.size >= max && lines.isNotEmpty()) lines.removeAt(lines.size - 1); if (max > 0) { val st = lines.lastOrNull()?.end ?: 0; val rest = t.substring(st).replace('\n', ' ').trimStart(); val e = if (cut != null) TextUtils.ellipsize(rest, p, w.toFloat(), cut).toString() else keep.s; lines += L(e, p.measureText(e), t.length, if (cut != null) 1 else 0) } }
    }
    override val lineCount get() = lines.size; override val height get() = lh * lines.size; override fun getLineWidth(i: Int) = lines[i].w; override fun getLineTop(i: Int) = lh * i; override fun getLineBaseline(i: Int) = lh * i + ceil(-fm.ascent).toInt(); override fun getEllipsisCount(i: Int) = lines[i].cut; override fun getLineEnd(i: Int) = lines[i].end
    override fun draw(c: Canvas) { val keep = paint.textAlign; paint.textAlign = Paint.Align.LEFT; lines.forEachIndexed { i, l -> c.drawText(l.s, when (al) { Alignment.ALIGN_NORMAL -> 0f; Alignment.ALIGN_CENTER -> (width - l.w) / 2; else -> width - l.w }, lh * i - fm.ascent, paint) }; paint.textAlign = keep }
    class Builder private constructor(private val s: CharSequence, private val p: TextPaint, private val w: Int) { private var a = Alignment.ALIGN_NORMAL; private var x = 0f; private var m = 1f; private var n = Int.MAX_VALUE; private var e: TextUtils.TruncateAt? = null
        fun setAlignment(v: Alignment) = apply { a = v }; fun setEllipsize(v: TextUtils.TruncateAt?) = apply { e = v }; fun setIncludePad(v: Boolean) = this; fun setMaxLines(v: Int) = apply { n = v }; fun setLineSpacing(b: Float, c: Float) = apply { x = b; m = c }; fun setBreakStrategy(v: Int) = this; fun setHyphenationFrequency(v: Int) = this; fun setEllipsizedWidth(v: Int) = this; fun setUseLineSpacingFromFallbacks(v: Boolean) = this
        fun build() = StaticLayout(s, p, w, a, x, m, n, e); companion object { fun obtain(s: CharSequence, a: Int, b: Int, p: TextPaint, w: Int) = Builder(s.subSequence(a, b), p, w) } } }

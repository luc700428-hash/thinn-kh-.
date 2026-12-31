@file:Suppress("ALL")
package android.graphics

import kotlin.jvm.JvmName
import kotlin.math.*
import org.jetbrains.skia.Font
import org.jetbrains.skia.FontMgr
import org.jetbrains.skia.FontStyle
import org.jetbrains.skia.ImageFilter
import org.jetbrains.skia.PaintMode
import org.jetbrains.skia.TextLine
import org.jetbrains.skia.Canvas as SkCanvas
import org.jetbrains.skia.Paint as SkPaint
import org.jetbrains.skia.Typeface as SkFace

open class Paint internal constructor(internal val q: SkPaint) {
    constructor(flags: Int) : this(SkPaint().apply { isAntiAlias = flags and ANTI_ALIAS_FLAG != 0 }) { isFilterBitmap = flags and FILTER_BITMAP_FLAG != 0 }
    constructor() : this(ANTI_ALIAS_FLAG or FILTER_BITMAP_FLAG)
    constructor(p: Paint) : this(p.q.makeClone()) { copy(p) }
    enum class Align { LEFT, CENTER, RIGHT }
    enum class Cap(internal val sk: org.jetbrains.skia.PaintStrokeCap) { BUTT(org.jetbrains.skia.PaintStrokeCap.BUTT), ROUND(org.jetbrains.skia.PaintStrokeCap.ROUND), SQUARE(org.jetbrains.skia.PaintStrokeCap.SQUARE) }
    enum class Join(internal val sk: org.jetbrains.skia.PaintStrokeJoin) { MITER(org.jetbrains.skia.PaintStrokeJoin.MITER), ROUND(org.jetbrains.skia.PaintStrokeJoin.ROUND), BEVEL(org.jetbrains.skia.PaintStrokeJoin.BEVEL) }
    enum class Style(internal val sk: PaintMode) { FILL(PaintMode.FILL), STROKE(PaintMode.STROKE), FILL_AND_STROKE(PaintMode.STROKE_AND_FILL) }
    open class FontMetrics { var top = 0f; var ascent = 0f; var descent = 0f; var bottom = 0f; var leading = 0f }
    companion object { const val ANTI_ALIAS_FLAG = 1; const val FILTER_BITMAP_FLAG = 2; const val DITHER_FLAG = 4; const val UNDERLINE_TEXT_FLAG = 8; const val SUBPIXEL_TEXT_FLAG = 128; const val LINEAR_TEXT_FLAG = 64 }
    private var shade: Shader? = null; private var tint: ColorFilter? = null; private var mode: Xfermode? = null; private var soft: MaskFilter? = null; private var dash: PathEffect? = null
    private fun copy(p: Paint) { shade = p.shade; tint = p.tint; mode = p.mode; soft = p.soft; dash = p.dash; textSize = p.textSize; typeface = p.typeface; textAlign = p.textAlign; letterSpacing = p.letterSpacing; textSkewX = p.textSkewX; textScaleX = p.textScaleX; isFakeBoldText = p.isFakeBoldText; isFilterBitmap = p.isFilterBitmap }
    fun set(p: Paint) { q.reset(); val c = p.q; q.color = c.color; q.mode = c.mode; q.strokeWidth = c.strokeWidth; q.strokeCap = c.strokeCap; q.strokeJoin = c.strokeJoin; q.isAntiAlias = c.isAntiAlias; q.blendMode = c.blendMode; q.colorFilter = c.colorFilter; q.maskFilter = c.maskFilter; q.pathEffect = c.pathEffect; q.imageFilter = c.imageFilter; copy(p) }
    internal fun sk(): SkPaint { shade?.let { val s = it.skia(); if (q.shader !== s) q.shader = s }; return q }
    fun reset() { q.reset(); q.isAntiAlias = true; shade = null; tint = null; mode = null; soft = null; dash = null; textSize = 12f; typeface = null; textAlign = Align.LEFT; letterSpacing = 0f; textSkewX = 0f; textScaleX = 1f; isFakeBoldText = false }
    var color: Int get() = q.color; set(v) { q.color = v }
    @JvmName("setColor_") fun setColor(v: Int) { q.color = v }
    var alpha: Int get() = q.alpha; set(v) { q.alpha = v.coerceIn(0, 255) }
    @JvmName("setAlpha_") fun setAlpha(v: Int) { alpha = v }
    fun setARGB(a: Int, r: Int, g: Int, b: Int) { q.color = Color.argb(a, r, g, b) }
    var style: Style get() = Style.entries.first { it.sk == q.mode }; set(v) { q.mode = v.sk }
    @JvmName("setStyle_") fun setStyle(v: Style) { style = v }
    var strokeWidth: Float get() = q.strokeWidth; set(v) { q.strokeWidth = v }
    @JvmName("setStrokeWidth_") fun setStrokeWidth(v: Float) { strokeWidth = v }
    var strokeCap: Cap get() = Cap.entries.first { it.sk == q.strokeCap }; set(v) { q.strokeCap = v.sk }
    var strokeJoin: Join get() = Join.entries.first { it.sk == q.strokeJoin }; set(v) { q.strokeJoin = v.sk }
    var strokeMiter: Float get() = q.strokeMiter; set(v) { q.strokeMiter = v }
    var isAntiAlias: Boolean get() = q.isAntiAlias; set(v) { q.isAntiAlias = v }
    var isDither: Boolean get() = q.isDither; set(v) { q.isDither = v }
    var isFilterBitmap = true
    var isSubpixelText = true; var isLinearText = false; var hinting = 0; var flags = 1
    var shader: Shader? get() = shade; set(v) { shade = v; if (v == null) q.shader = null }
    @JvmName("setShader_") fun setShader(v: Shader?): Shader? { shader = v; return v }
    var colorFilter: ColorFilter? get() = tint; set(v) { tint = v; q.colorFilter = v?.f }
    @JvmName("setColorFilter_") fun setColorFilter(v: ColorFilter?): ColorFilter? { colorFilter = v; return v }
    var xfermode: Xfermode? get() = mode; set(v) { mode = v; q.blendMode = v?.sk ?: org.jetbrains.skia.BlendMode.SRC_OVER }
    @JvmName("setXfermode_") fun setXfermode(v: Xfermode?): Xfermode? { xfermode = v; return v }
    var blendMode: BlendMode? get() = BlendMode.entries.firstOrNull { it.sk == q.blendMode }; set(v) { q.blendMode = v?.sk ?: org.jetbrains.skia.BlendMode.SRC_OVER }
    var maskFilter: MaskFilter? get() = soft; set(v) { soft = v; q.maskFilter = v?.f }
    @JvmName("setMaskFilter_") fun setMaskFilter(v: MaskFilter?): MaskFilter? { maskFilter = v; return v }
    var pathEffect: PathEffect? get() = dash; set(v) { dash = v; q.pathEffect = v?.f }
    @JvmName("setPathEffect_") fun setPathEffect(v: PathEffect?): PathEffect? { pathEffect = v; return v }
    @JvmName("setShadowLayer_") fun setShadowLayer(r: Float, x: Float, y: Float, c: Int) { q.imageFilter = if (r <= 0) null else ImageFilter.makeDropShadow(x, y, sigma(r), sigma(r), c) }
    fun clearShadowLayer() { q.imageFilter = null }

    var textSize = 12f; var typeface: Typeface? = null; var textAlign = Align.LEFT; var letterSpacing = 0f; var textSkewX = 0f; var textScaleX = 1f; var isFakeBoldText = false; var isUnderlineText = false; var isStrikeThruText = false
    var fontFeatureSettings: String? = null; var textLocale: java.util.Locale? = null
    @JvmName("setTypeface_") fun setTypeface(v: Typeface?): Typeface? { typeface = v; return v }
    internal fun font() = Font((typeface ?: Typeface.DEFAULT).sk, textSize).also { f -> f.isSubpixel = true; f.isEmboldened = isFakeBoldText; if (textSkewX != 0f) f.skewX = textSkewX; if (textScaleX != 1f) f.scaleX = textScaleX }
    val fontMetrics: FontMetrics get() = FontMetrics().also { getFontMetrics(it) }
    @JvmName("getFontMetrics_") fun getFontMetrics(o: FontMetrics?): Float { val m = font().metrics; o?.let { it.top = m.top; it.ascent = m.ascent; it.descent = m.descent; it.bottom = m.bottom; it.leading = m.leading }; return m.descent - m.ascent + m.leading }
    fun ascent() = font().metrics.ascent; fun descent() = font().metrics.descent; val fontSpacing get() = getFontMetrics(null)
    fun measureText(s: String) = Words.width(s, this); fun measureText(s: CharSequence, a: Int, b: Int) = Words.width(s.substring(a, b), this); fun measureText(s: String, a: Int, b: Int) = Words.width(s.substring(a, b), this)
    fun breakText(s: String, forward: Boolean, max: Float, got: FloatArray?): Int { var n = s.length; while (n > 0) { val w = measureText(s.substring(0, n)); if (w <= max) { got?.set(0, w); return n }; n-- }; got?.set(0, 0f); return 0 }
    fun getTextBounds(s: String, a: Int, b: Int, r: Rect) { val p = Path(); getTextPath(s, a, b, 0f, 0f, p); val f = RectF(); p.computeBounds(f, true); r.set(floor(f.left).toInt(), floor(f.top).toInt(), ceil(f.right).toInt(), ceil(f.bottom).toInt()) }
    fun getTextPath(s: String, a: Int, b: Int, x: Float, y: Float, o: Path) = Words.path(s.substring(a, b), x, y, this, o)
}

class Typeface internal constructor(internal val sk: SkFace, val style: Int = 0) {
    val isBold get() = style and BOLD != 0; val isItalic get() = style and ITALIC != 0; val weight get() = sk.fontStyle.weight
    companion object {
        const val NORMAL = 0; const val BOLD = 1; const val ITALIC = 2; const val BOLD_ITALIC = 3
        private val made = HashMap<String, SkFace>()
        private fun face(family: String?, weight: Int, italic: Boolean): SkFace = made.getOrPut("$family/$weight/$italic") {
            val st = FontStyle(weight, org.jetbrains.skia.FontWidth.NORMAL, if (italic) org.jetbrains.skia.FontSlant.ITALIC else org.jetbrains.skia.FontSlant.UPRIGHT)
            for (f in android.compat.System_.families(family)) FontMgr.default.matchFamilyStyle(f, st)?.let { return@getOrPut it }
            FontMgr.default.legacyMakeTypeface("", st) ?: SkFace.makeEmpty()
        }
        val DEFAULT by lazy { Typeface(face(null, 400, false)) }; val DEFAULT_BOLD by lazy { Typeface(face(null, 700, false), BOLD) }
        val MONOSPACE by lazy { Typeface(face("monospace", 400, false)) }; val SANS_SERIF by lazy { DEFAULT }; val SERIF by lazy { Typeface(face("serif", 400, false)) }
        internal fun weightOf(n: String?, st: Int) = when { n == null -> if (st and 1 != 0) 700 else 400; "black" in n -> 900; "medium" in n -> if (st and 1 != 0) 700 else 500; "light" in n -> if (st and 1 != 0) 700 else 300; "thin" in n -> if (st and 1 != 0) 700 else 100; st and 1 != 0 -> 700; else -> 400 }
        fun create(n: String?, st: Int) = Typeface(face(n, weightOf(n, st), st and 2 != 0), st)
        fun create(t: Typeface?, st: Int): Typeface = create(t, if (st and 1 != 0) 700 else 400, st and 2 != 0)
        fun create(t: Typeface?, w: Int, i: Boolean): Typeface = (t ?: DEFAULT).sk.let { b -> val st = FontStyle(w, org.jetbrains.skia.FontWidth.NORMAL, if (i) org.jetbrains.skia.FontSlant.ITALIC else org.jetbrains.skia.FontSlant.UPRIGHT); Typeface(made.getOrPut("${b.familyName}/$w/$i") { FontMgr.default.matchFamilyStyle(b.familyName, st) ?: b }, (if (w >= 600) 1 else 0) or (if (i) 2 else 0)) }
        fun createFromFile(f: java.io.File) = createFromFile(f.path); fun createFromFile(p: String) = Typeface(FontMgr.default.makeFromData(org.jetbrains.skia.Data.makeFromBytes(java.io.File(p).readBytes())) ?: DEFAULT.sk)
        fun defaultFromStyle(st: Int) = create(null as String?, st)
    }
}

/** Words on a bare canvas: Android looks for another font by itself where one lacks a character, and so does this. */
internal object Words {
    private class Key(val s: String, val f: Int, val z: Float, val k: Float, val x: Float, val b: Boolean) { override fun hashCode() = 31 * (31 * s.hashCode() + f) + z.toBits(); override fun equals(other: Any?) = other is Key && other.s == s && other.f == f && other.z == z && other.k == k && other.x == x && other.b == b }
    private val lines = android.util.LruCache<Key, TextLine>(600)
    private fun line(s: String, p: Paint): TextLine { val k = Key(s, (p.typeface ?: Typeface.DEFAULT).sk.uniqueId, p.textSize, p.textSkewX, p.textScaleX, p.isFakeBoldText); return lines.get(k) ?: TextLine.make(s, p.font()).also { lines.put(k, it) } }
    private fun parts(s: String): List<String> { val o = ArrayList<String>(); var i = 0; while (i < s.length) { var n = if (s[i].isHighSurrogate() && i + 1 < s.length) 2 else 1; while (i + n < s.length && (s[i + n] == '\uFE0F' || s[i + n] == '\u200D' || s[i + n - 1] == '\u200D' || s[i + n].isLowSurrogate())) n++; o += s.substring(i, i + n); i += n }; return o }
    fun width(s: String, p: Paint): Float = if (s.isEmpty()) 0f else if (p.letterSpacing == 0f) line(s, p).width else parts(s).sumOf { (line(it, p).width + p.letterSpacing * p.textSize).toDouble() }.toFloat()
    private fun left(s: String, x: Float, p: Paint) = when (p.textAlign) { Paint.Align.LEFT -> x; Paint.Align.CENTER -> x - width(s, p) / 2; Paint.Align.RIGHT -> x - width(s, p) }
    fun draw(c: SkCanvas, s: String, x: Float, y: Float, p: Paint) {
        if (s.isEmpty()) return; var at = left(s, x, p); val q = p.sk()
        if (p.letterSpacing == 0f) c.drawTextLine(line(s, p), at, y, q) else { at += p.letterSpacing * p.textSize / 2; for (t in parts(s)) { val l = line(t, p); c.drawTextLine(l, at, y, q); at += l.width + p.letterSpacing * p.textSize } }
    }
    private val spare = HashMap<Int, SkFace?>()
    fun path(s: String, x: Float, y: Float, p: Paint, o: Path) {
        o.reset(); val base = p.font(); var at = left(s, x, p); var i = 0
        while (i < s.length) {
            val cp = if (s[i].isHighSurrogate() && i + 1 < s.length) 0x10000 + ((s[i].code - 0xD800) shl 10) + (s[i + 1].code - 0xDC00) else s[i].code; i += if (cp > 0xFFFF) 2 else 1
            var f = base; var g = f.getUTF32Glyph(cp)
            if (g.toInt() == 0) spare.getOrPut(cp * 2 + (if ((p.typeface?.weight ?: 400) >= 600) 1 else 0)) { FontMgr.default.matchFamilyStyleCharacter(null, base.typeface?.fontStyle ?: FontStyle.NORMAL, arrayOf("zh-Hant"), cp) }?.let { f = Font(it, p.textSize); g = f.getUTF32Glyph(cp) }
            f.getPath(g)?.let { o.sk.addPath(it, at, y) }; at += f.getWidths(shortArrayOf(g))[0] + p.letterSpacing * p.textSize
        }
    }
}

@file:Suppress("ALL")
package android.graphics

import android.os.Parcelable
import kotlin.jvm.JvmName
import kotlin.math.*
import org.jetbrains.skia.FilterMipmap
import org.jetbrains.skia.FilterMode
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageFilter
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.MipmapMode
import org.jetbrains.skia.SamplingMode
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.Matrix33
import org.jetbrains.skia.Bitmap as SkBitmap
import org.jetbrains.skia.Canvas as SkCanvas
import org.jetbrains.skia.Paint as SkPaint
import org.jetbrains.skia.Path as SkPath
import org.jetbrains.skia.Rect as SkRect
import org.jetbrains.skia.Shader as SkShader
import org.jetbrains.skia.BlendMode as SkBlend
import org.jetbrains.skia.ColorFilter as SkFilter

// The drawing half of Android, on the same engine it uses itself (Skia).

class Bitmap internal constructor(private var pixels: SkBitmap?, private var picture: Image?, private val conf: Config = Config.ARGB_8888, private var mutable: Boolean = true) : Parcelable {
    enum class CompressFormat { JPEG, PNG, WEBP, WEBP_LOSSLESS, WEBP_LOSSY }
    enum class Config { ALPHA_8, ARGB_4444, ARGB_8888, HARDWARE, RGBA_1010102, RGBA_F16, RGB_565 }
    val width: Int = pixels?.width ?: picture!!.width
    val height: Int = pixels?.height ?: picture!!.height
    var isRecycled = false; private set
    val config: Config get() = conf
    val isMutable get() = mutable
    var density = 0
    val rowBytes get() = if (conf == Config.ALPHA_8) width else width * 4
    val byteCount get() = rowBytes * height
    val allocationByteCount get() = byteCount
    fun hasAlpha() = picture?.imageInfo?.isOpaque != true
    @JvmName("setHasAlpha_") fun setHasAlpha(v: Boolean) {}
    var generationId = 0; private set

    /** What changes the pixels tells the picture made of them to go. */
    internal fun touch() { if (pixels != null) { picture = null; generationId++ } }
    /** Shown on a page as it is now: the page need not take a copy every time it is drawn. Painted on again, it gets pixels of its own once more, and stays as it was made. */
    internal var frozen = false; private set; private var lively = false
    internal fun freeze(): Bitmap { if (mutable && !lively && !frozen) { skia().setImmutable(); picture = null; frozen = true }; return this }
    internal fun thaw() { if (!frozen) return; frozen = false; lively = true; val b = pixels!!; val old = b.readPixels(b.imageInfo, b.rowBytes, 0, 0)!!; b.installPixels(b.imageInfo, old, b.rowBytes); picture = null }
    fun skia(): SkBitmap = pixels ?: SkBitmap().also { b ->
        b.allocPixels(ImageInfo(width, height, ColorType.RGBA_8888, ColorAlphaType.PREMUL)); val im = picture!!
        if (!im.readPixels(b, 0, 0)) SkCanvas(b).drawImage(im, 0f, 0f)
        if (!mutable) b.setImmutable(); pixels = b
    }
    fun image(): Image = picture ?: Image.makeFromBitmap(pixels!!).also { picture = it }
    fun recycle() { isRecycled = true; }
    fun prepareToDraw() {}
    @JvmName("setHasMipMap_") fun setHasMipMap(v: Boolean) { mip = v }
    internal var mip = false
    fun copy(c: Config?, m: Boolean): Bitmap = SkBitmap().let { b -> b.allocPixels(info(width, height, c ?: conf)); SkCanvas(b).drawImage(image(), 0f, 0f, SkPaint().apply { blendMode = SkBlend.SRC }); if (!m) b.setImmutable(); Bitmap(b, null, c ?: conf, m) }
    fun eraseColor(c: Int) { thaw(); skia().erase(c); touch() }
    fun getPixel(x: Int, y: Int): Int = skia().getColor(x, y)
    fun setPixel(x: Int, y: Int, c: Int) { setPixels(intArrayOf(c), 0, 1, x, y, 1, 1) }
    fun getPixels(out: IntArray, offset: Int, stride: Int, x: Int, y: Int, w: Int, h: Int) {
        val b = image().let { im -> SkBitmap().also { t -> t.allocPixels(ImageInfo(w, h, ColorType.BGRA_8888, ColorAlphaType.UNPREMUL)); im.readPixels(t, x, y) } }.readPixels() ?: return
        for (r in 0 until h) { var i = r * w * 4; var o = offset + r * stride; repeat(w) { out[o++] = (b[i].toInt() and 255) or (b[i + 1].toInt() and 255 shl 8) or (b[i + 2].toInt() and 255 shl 16) or (b[i + 3].toInt() shl 24); i += 4 } }
    }
    fun setPixels(src: IntArray, offset: Int, stride: Int, x: Int, y: Int, w: Int, h: Int) {
        val b = ByteArray(w * h * 4); var i = 0
        for (r in 0 until h) { var o = offset + r * stride; repeat(w) { val c = src[o++]; b[i] = c.toByte(); b[i + 1] = (c shr 8).toByte(); b[i + 2] = (c shr 16).toByte(); b[i + 3] = (c ushr 24).toByte(); i += 4 } }
        val im = Image.makeRaster(ImageInfo(w, h, ColorType.BGRA_8888, ColorAlphaType.UNPREMUL), b, w * 4)
        thaw(); SkCanvas(skia()).drawImage(im, x.toFloat(), y.toFloat(), SkPaint().apply { blendMode = SkBlend.SRC }); touch()
    }
    fun copyPixelsToBuffer(b: java.nio.Buffer) { val a = skia().readPixels()!!; (b as java.nio.ByteBuffer).put(a) }
    fun copyPixelsFromBuffer(b: java.nio.Buffer) { val a = ByteArray(byteCount); (b as java.nio.ByteBuffer).get(a); thaw(); skia().installPixels(info(width, height, conf), a, rowBytes); touch() }
    fun compress(f: CompressFormat, q: Int, out: java.io.OutputStream): Boolean {
        val fmt = when (f) { CompressFormat.JPEG -> org.jetbrains.skia.EncodedImageFormat.JPEG; CompressFormat.PNG -> org.jetbrains.skia.EncodedImageFormat.PNG; else -> org.jetbrains.skia.EncodedImageFormat.WEBP }
        val d = image().encodeToData(fmt, if (f == CompressFormat.WEBP_LOSSLESS) 100 else q) ?: image().encodeToData(org.jetbrains.skia.EncodedImageFormat.PNG, 100) ?: return false
        out.write(d.bytes); return true
    }
    override fun writeToParcel(d: android.os.Parcel, f: Int) {}
    companion object {
        internal fun info(w: Int, h: Int, c: Config) = if (c == Config.ALPHA_8) ImageInfo(w, h, ColorType.ALPHA_8, ColorAlphaType.PREMUL) else ImageInfo(w, h, ColorType.RGBA_8888, ColorAlphaType.PREMUL)
        internal fun of(im: Image) = Bitmap(null, im, Config.ARGB_8888, false)
        fun createBitmap(w: Int, h: Int, c: Config): Bitmap { require(w > 0 && h > 0) { "width and height must be > 0" }; return Bitmap(SkBitmap().apply { allocPixels(info(w, h, c)); erase(0) }, null, c) }
        fun createBitmap(px: IntArray, w: Int, h: Int, c: Config) = createBitmap(w, h, c).apply { setPixels(px, 0, w, 0, 0, w, h) }
        fun createBitmap(s: Bitmap) = s.copy(s.config, true)
        fun createBitmap(s: Bitmap, x: Int, y: Int, w: Int, h: Int) = createBitmap(s, x, y, w, h, null, false)
        fun createBitmap(s: Bitmap, x: Int, y: Int, w: Int, h: Int, m: Matrix?, filter: Boolean): Bitmap {
            val r = RectF(0f, 0f, w.toFloat(), h.toFloat()); val mm = Matrix(m); mm.mapRect(r)
            val o = createBitmap(r.width().roundToInt().coerceAtLeast(1), r.height().roundToInt().coerceAtLeast(1), s.config)
            val c = Canvas(o); c.translate(-r.left, -r.top); c.concat(mm)
            c.drawBitmap(s, Rect(x, y, x + w, y + h), RectF(0f, 0f, w.toFloat(), h.toFloat()), Paint(if (filter) Paint.FILTER_BITMAP_FLAG else 0)); return o
        }
        fun createScaledBitmap(s: Bitmap, w: Int, h: Int, filter: Boolean): Bitmap {
            if (w == s.width && h == s.height) return s
            val o = createBitmap(w, h, s.config); val smooth: SamplingMode = if (!filter) SamplingMode.DEFAULT else if (w * 2 < s.width || h * 2 < s.height) FilterMipmap(FilterMode.LINEAR, MipmapMode.LINEAR) else SamplingMode.LINEAR
            SkCanvas(o.skia()).drawImageRect(s.image(), SkRect.makeWH(s.width.toFloat(), s.height.toFloat()), SkRect.makeWH(w.toFloat(), h.toFloat()), smooth, null, true); o.touch(); return o
        }
    }
}

open class BitmapFactory {
    class Options {
        var inJustDecodeBounds = false; var inPreferredConfig: Bitmap.Config? = Bitmap.Config.ARGB_8888; var inSampleSize = 1; var inScaled = true; var inMutable = false; var inBitmap: Bitmap? = null
        var inDensity = 0; var inTargetDensity = 0; var outHeight = -1; var outWidth = -1; var outMimeType: String? = null
    }
    companion object {
        fun decodeByteArray(b: ByteArray, off: Int, len: Int, o: Options? = null): Bitmap? = runCatching {
            val data = if (off == 0 && len == b.size) b else b.copyOfRange(off, off + len)
            if (o?.inJustDecodeBounds == true) { val c = org.jetbrains.skia.Codec.makeFromData(org.jetbrains.skia.Data.makeFromBytes(data)); o.outWidth = c.width; o.outHeight = c.height; o.outMimeType = "image/" + c.encodedImageFormat.name.lowercase(); return null }
            val im = Image.makeFromEncoded(data); val s = (o?.inSampleSize ?: 1).coerceAtLeast(1)
            val w = max(1, im.width / s); val h = max(1, im.height / s)
            // Decoded once and kept as pixels, as Android does: a picture that stayed packed would be unpacked while it is being drawn.
            val r = SkBitmap().apply { allocPixels(ImageInfo(w, h, ColorType.RGBA_8888, ColorAlphaType.PREMUL)); erase(0) }
            if (s == 1) { if (!im.readPixels(r, 0, 0)) SkCanvas(r).drawImage(im, 0f, 0f) } else SkCanvas(r).drawImageRect(im, SkRect.makeWH(im.width.toFloat(), im.height.toFloat()), SkRect.makeWH(w.toFloat(), h.toFloat()), FilterMipmap(FilterMode.LINEAR, MipmapMode.NEAREST), null, true)
            im.close(); o?.let { it.outWidth = w; it.outHeight = h }; val m = o?.inMutable == true; if (!m) r.setImmutable(); Bitmap(r, null, Bitmap.Config.ARGB_8888, m)
        }.getOrNull()
        fun decodeFile(p: String, o: Options? = null): Bitmap? = runCatching { decodeStream(java.io.FileInputStream(java.io.File(p)), null, o) }.getOrNull()
        fun decodeStream(i: java.io.InputStream?, r: Rect? = null, o: Options? = null): Bitmap? = i?.let { val b = it.readBytes(); decodeByteArray(b, 0, b.size, o) }
        fun decodeResource(r: android.content.res.Resources, id: Int, o: Options? = null): Bitmap? = r.openRawResource(id).use { decodeStream(it, null, o) }
    }
}
class BitmapRegionDecoder private constructor(private val im: Image) {
    val width get() = im.width; val height get() = im.height; var isRecycled = false; private set
    fun recycle() { isRecycled = true; im.close() }
    fun decodeRegion(r: Rect, o: BitmapFactory.Options?): Bitmap? {
        val s = (o?.inSampleSize ?: 1).coerceAtLeast(1); val out = Bitmap.createBitmap(max(1, r.width() / s), max(1, r.height() / s), Bitmap.Config.ARGB_8888)
        SkCanvas(out.skia()).drawImageRect(im, r.sk(), SkRect.makeWH(out.width.toFloat(), out.height.toFloat()), if (s > 1) FilterMipmap(FilterMode.LINEAR, MipmapMode.NEAREST) else SamplingMode.LINEAR, null, true); out.touch(); return out
    }
    companion object {
        fun newInstance(p: String): BitmapRegionDecoder = BitmapRegionDecoder(Image.makeFromEncoded(java.io.File(p).readBytes()))
        fun newInstance(p: String, s: Boolean): BitmapRegionDecoder = newInstance(p)
        fun newInstance(b: ByteArray, off: Int, len: Int): BitmapRegionDecoder = BitmapRegionDecoder(Image.makeFromEncoded(b.copyOfRange(off, off + len)))
    }
}

open class Color {
    companion object {
        const val BLACK = -16777216; const val DKGRAY = -12303292; const val GRAY = -7829368; const val LTGRAY = -3355444; const val WHITE = -1; const val RED = -65536; const val GREEN = -16711936
        const val BLUE = -16776961; const val YELLOW = -256; const val CYAN = -16711681; const val MAGENTA = -65281; const val TRANSPARENT = 0
        fun alpha(c: Int) = c ushr 24; fun red(c: Int) = c shr 16 and 255; fun green(c: Int) = c shr 8 and 255; fun blue(c: Int) = c and 255
        fun rgb(r: Int, g: Int, b: Int) = argb(255, r, g, b)
        fun argb(a: Int, r: Int, g: Int, b: Int) = (a shl 24) or (r shl 16) or (g shl 8) or b
        fun argb(a: Float, r: Float, g: Float, b: Float) = argb((a * 255 + .5f).toInt(), (r * 255 + .5f).toInt(), (g * 255 + .5f).toInt(), (b * 255 + .5f).toInt())
        fun luminance(c: Int): Float { fun l(v: Int): Double { val s = v / 255.0; return if (s <= .04045) s / 12.92 else ((s + .055) / 1.055).pow(2.4) }; return (.2126 * l(red(c)) + .7152 * l(green(c)) + .0722 * l(blue(c))).toFloat() }
        fun valueOf(c: Int) = Color().also { it.v = c }
        fun parseColor(s: String): Int { require(s.startsWith("#")) { "Unknown color" }; val v = s.drop(1).toLong(16); return if (s.length == 7) (v or 0xff000000).toInt() else { require(s.length == 9) { "Unknown color" }; v.toInt() } }
        fun RGBToHSV(r: Int, g: Int, b: Int, o: FloatArray) { val mx = maxOf(r, g, b) / 255f; val mn = minOf(r, g, b) / 255f; val d = mx - mn; val rf = r / 255f; val gf = g / 255f; val bf = b / 255f
            o[2] = mx; o[1] = if (mx == 0f) 0f else d / mx; var h = if (d == 0f) 0f else if (mx == rf) (gf - bf) / d else if (mx == gf) 2 + (bf - rf) / d else 4 + (rf - gf) / d; h *= 60; if (h < 0) h += 360; o[0] = h }
        fun colorToHSV(c: Int, o: FloatArray) = RGBToHSV(red(c), green(c), blue(c), o)
        fun HSVToColor(h: FloatArray) = HSVToColor(255, h)
        fun HSVToColor(a: Int, h: FloatArray): Int { val s = h[1].coerceIn(0f, 1f); val v = h[2].coerceIn(0f, 1f); val x = (h[0].let { if (it < 0 || it >= 360) 0f else it }) / 60; val i = floor(x).toInt(); val f = x - i; val p = v * (1 - s); val q = v * (1 - s * f); val t = v * (1 - s * (1 - f))
            val (r, g, b) = when (i) { 0 -> Triple(v, t, p); 1 -> Triple(q, v, p); 2 -> Triple(p, v, t); 3 -> Triple(p, q, v); 4 -> Triple(t, p, v); else -> Triple(v, p, q) }; return argb(a, (r * 255 + .5f).toInt(), (g * 255 + .5f).toInt(), (b * 255 + .5f).toInt()) }
    }
    private var v = 0
    fun toArgb() = v; fun luminance() = luminance(v)
}

open class ColorFilter internal constructor(internal val f: SkFilter? = null)
class ColorMatrix(src: FloatArray? = null) {
    constructor(m: ColorMatrix) : this(m.array)
    val array: FloatArray = src?.copyOf() ?: ONE.copyOf()
    fun reset() { ONE.copyInto(array) }
    fun set(a: FloatArray) { a.copyInto(array, 0, 0, 20) }
    fun set(m: ColorMatrix) = set(m.array)
    fun setScale(r: Float, g: Float, b: Float, a: Float) { array.fill(0f); array[0] = r; array[6] = g; array[12] = b; array[18] = a }
    fun setSaturation(s: Float) { reset(); val i = 1 - s; val r = .213f * i; val g = .715f * i; val b = .072f * i; array[0] = r + s; array[1] = g; array[2] = b; array[5] = r; array[6] = g + s; array[7] = b; array[10] = r; array[11] = g; array[12] = b + s }
    fun setConcat(a: ColorMatrix, b: ColorMatrix) { val x = a.array; val y = b.array; val t = FloatArray(20); for (j in 0 until 20 step 5) { for (i in 0 until 4) t[j + i] = x[j] * y[i] + x[j + 1] * y[i + 5] + x[j + 2] * y[i + 10] + x[j + 3] * y[i + 15]; t[j + 4] = x[j] * y[4] + x[j + 1] * y[9] + x[j + 2] * y[14] + x[j + 3] * y[19] + x[j + 4] }; t.copyInto(array) }
    fun postConcat(m: ColorMatrix) = setConcat(m, this)
    fun preConcat(m: ColorMatrix) = setConcat(this, m)
    private companion object { val ONE = FloatArray(20).also { it[0] = 1f; it[6] = 1f; it[12] = 1f; it[18] = 1f } }
}
class ColorMatrixColorFilter(a: FloatArray) : ColorFilter(SkFilter.makeMatrix(org.jetbrains.skia.ColorMatrix(*FloatArray(20) { if (it % 5 == 4) a[it] / 255f else a[it] }))) { constructor(m: ColorMatrix) : this(m.array) }
class PorterDuffColorFilter(c: Int, m: PorterDuff.Mode) : ColorFilter(SkFilter.makeBlend(c, m.sk))
class BlendModeColorFilter(c: Int, m: BlendMode) : ColorFilter(SkFilter.makeBlend(c, m.sk))

enum class BlendMode(internal val sk: SkBlend) { CLEAR(SkBlend.CLEAR), SRC(SkBlend.SRC), DST(SkBlend.DST), SRC_OVER(SkBlend.SRC_OVER), DST_OVER(SkBlend.DST_OVER), SRC_IN(SkBlend.SRC_IN), DST_IN(SkBlend.DST_IN), SRC_OUT(SkBlend.SRC_OUT), DST_OUT(SkBlend.DST_OUT), SRC_ATOP(SkBlend.SRC_ATOP), DST_ATOP(SkBlend.DST_ATOP), XOR(SkBlend.XOR), PLUS(SkBlend.PLUS), MODULATE(SkBlend.MODULATE), SCREEN(SkBlend.SCREEN), OVERLAY(SkBlend.OVERLAY), DARKEN(SkBlend.DARKEN), LIGHTEN(SkBlend.LIGHTEN), COLOR_DODGE(SkBlend.COLOR_DODGE), COLOR_BURN(SkBlend.COLOR_BURN), HARD_LIGHT(SkBlend.HARD_LIGHT), SOFT_LIGHT(SkBlend.SOFT_LIGHT), DIFFERENCE(SkBlend.DIFFERENCE), EXCLUSION(SkBlend.EXCLUSION), MULTIPLY(SkBlend.MULTIPLY), HUE(SkBlend.HUE), SATURATION(SkBlend.SATURATION), COLOR(SkBlend.COLOR), LUMINOSITY(SkBlend.LUMINOSITY) }
open class PorterDuff { enum class Mode(internal val sk: SkBlend) { CLEAR(SkBlend.CLEAR), SRC(SkBlend.SRC), DST(SkBlend.DST), SRC_OVER(SkBlend.SRC_OVER), DST_OVER(SkBlend.DST_OVER), SRC_IN(SkBlend.SRC_IN), DST_IN(SkBlend.DST_IN), SRC_OUT(SkBlend.SRC_OUT), DST_OUT(SkBlend.DST_OUT), SRC_ATOP(SkBlend.SRC_ATOP), DST_ATOP(SkBlend.DST_ATOP), XOR(SkBlend.XOR), DARKEN(SkBlend.DARKEN), LIGHTEN(SkBlend.LIGHTEN), MULTIPLY(SkBlend.MODULATE), SCREEN(SkBlend.SCREEN), ADD(SkBlend.PLUS), OVERLAY(SkBlend.OVERLAY) } }
open class Xfermode internal constructor(internal val sk: SkBlend = SkBlend.SRC_OVER)
class PorterDuffXfermode(m: PorterDuff.Mode) : Xfermode(m.sk)
open class MaskFilter internal constructor(internal val f: org.jetbrains.skia.MaskFilter? = null)
class BlurMaskFilter(r: Float, b: Blur) : MaskFilter(org.jetbrains.skia.MaskFilter.makeBlur(b.sk, sigma(r))) { enum class Blur(internal val sk: org.jetbrains.skia.FilterBlurMode) { NORMAL(org.jetbrains.skia.FilterBlurMode.NORMAL), SOLID(org.jetbrains.skia.FilterBlurMode.SOLID), OUTER(org.jetbrains.skia.FilterBlurMode.OUTER), INNER(org.jetbrains.skia.FilterBlurMode.INNER) } }
internal fun sigma(r: Float) = if (r > 0) .57735f * r + .5f else 0f
open class PathEffect internal constructor(internal val f: org.jetbrains.skia.PathEffect? = null)
class DashPathEffect(i: FloatArray, p: Float) : PathEffect(org.jetbrains.skia.PathEffect.makeDash(i, p))
class CornerPathEffect(r: Float) : PathEffect(org.jetbrains.skia.PathEffect.makeCorner(r))

class Matrix(src: Matrix? = null) {
    enum class ScaleToFit { FILL, START, CENTER, END }
    internal val v: FloatArray = src?.v?.copyOf() ?: floatArrayOf(1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f)
    internal fun sk() = Matrix33(*v)
    val isIdentity get() = v.contentEquals(floatArrayOf(1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f))
    fun reset() { v.fill(0f); v[0] = 1f; v[4] = 1f; v[8] = 1f }
    fun set(m: Matrix?) { if (m == null) reset() else m.v.copyInto(v) }
    @JvmName("getValues_") fun getValues(o: FloatArray) { v.copyInto(o) }
    @JvmName("setValues_") fun setValues(o: FloatArray) { o.copyInto(v, 0, 0, 9) }
    private fun mul(a: FloatArray, b: FloatArray) = FloatArray(9) { val r = it / 3 * 3; val c = it % 3; a[r] * b[c] + a[r + 1] * b[c + 3] + a[r + 2] * b[c + 6] }
    private fun post(m: FloatArray): Boolean { mul(m, v).copyInto(v); return true }
    private fun pre(m: FloatArray): Boolean { mul(v, m).copyInto(v); return true }
    private fun t(x: Float, y: Float) = floatArrayOf(1f, 0f, x, 0f, 1f, y, 0f, 0f, 1f)
    private fun s(x: Float, y: Float, px: Float, py: Float) = floatArrayOf(x, 0f, px - x * px, 0f, y, py - y * py, 0f, 0f, 1f)
    private fun r(d: Float, px: Float, py: Float): FloatArray { val a = d * PI.toFloat() / 180; val c = cos(a); val n = sin(a); return floatArrayOf(c, -n, px - c * px + n * py, n, c, py - n * px - c * py, 0f, 0f, 1f) }
    private fun k(x: Float, y: Float, px: Float, py: Float) = floatArrayOf(1f, x, -x * py, y, 1f, -y * px, 0f, 0f, 1f)
    fun setTranslate(x: Float, y: Float) { t(x, y).copyInto(v) }
    fun setScale(x: Float, y: Float, px: Float = 0f, py: Float = 0f) { s(x, y, px, py).copyInto(v) }
    fun setRotate(d: Float, px: Float = 0f, py: Float = 0f) { r(d, px, py).copyInto(v) }
    fun setSkew(x: Float, y: Float, px: Float = 0f, py: Float = 0f) { k(x, y, px, py).copyInto(v) }
    fun setConcat(a: Matrix, b: Matrix): Boolean { mul(a.v, b.v).copyInto(v); return true }
    fun postTranslate(x: Float, y: Float) = post(t(x, y)); fun preTranslate(x: Float, y: Float) = pre(t(x, y))
    fun postScale(x: Float, y: Float, px: Float = 0f, py: Float = 0f) = post(s(x, y, px, py)); fun preScale(x: Float, y: Float, px: Float = 0f, py: Float = 0f) = pre(s(x, y, px, py))
    fun postRotate(d: Float, px: Float = 0f, py: Float = 0f) = post(r(d, px, py)); fun preRotate(d: Float, px: Float = 0f, py: Float = 0f) = pre(r(d, px, py))
    fun postSkew(x: Float, y: Float, px: Float = 0f, py: Float = 0f) = post(k(x, y, px, py)); fun preSkew(x: Float, y: Float, px: Float = 0f, py: Float = 0f) = pre(k(x, y, px, py))
    fun postConcat(m: Matrix) = post(m.v); fun preConcat(m: Matrix) = pre(m.v)
    fun invert(o: Matrix): Boolean {
        val d = v[0] * (v[4] * v[8] - v[5] * v[7]) - v[1] * (v[3] * v[8] - v[5] * v[6]) + v[2] * (v[3] * v[7] - v[4] * v[6]); if (d == 0f || d.isNaN()) return false; val i = 1 / d
        floatArrayOf((v[4] * v[8] - v[5] * v[7]) * i, (v[2] * v[7] - v[1] * v[8]) * i, (v[1] * v[5] - v[2] * v[4]) * i, (v[5] * v[6] - v[3] * v[8]) * i, (v[0] * v[8] - v[2] * v[6]) * i, (v[2] * v[3] - v[0] * v[5]) * i, (v[3] * v[7] - v[4] * v[6]) * i, (v[1] * v[6] - v[0] * v[7]) * i, (v[0] * v[4] - v[1] * v[3]) * i).copyInto(o.v); return true
    }
    fun mapPoints(p: FloatArray) { for (i in 0 until p.size - 1 step 2) { val x = p[i]; val y = p[i + 1]; val w = v[6] * x + v[7] * y + v[8]; p[i] = (v[0] * x + v[1] * y + v[2]) / w; p[i + 1] = (v[3] * x + v[4] * y + v[5]) / w } }
    fun mapRect(r: RectF): Boolean { val p = floatArrayOf(r.left, r.top, r.right, r.top, r.right, r.bottom, r.left, r.bottom); mapPoints(p); r.set(minOf(p[0], p[2], min(p[4], p[6])), minOf(p[1], p[3], min(p[5], p[7])), maxOf(p[0], p[2], max(p[4], p[6])), maxOf(p[1], p[3], max(p[5], p[7]))); return true }
    fun setRectToRect(a: RectF, b: RectF, f: ScaleToFit): Boolean {
        if (a.width() <= 0) return false; var sx = b.width() / a.width(); var sy = b.height() / a.height(); var tx = b.left; var ty = b.top
        if (f != ScaleToFit.FILL) { val wide = sx > sy; if (wide) sx = sy else sy = sx; if (f != ScaleToFit.START) { val rest = if (wide) b.width() - a.width() * sx else b.height() - a.height() * sy; val d = if (f == ScaleToFit.CENTER) rest / 2 else rest; if (wide) tx += d else ty += d } }
        floatArrayOf(sx, 0f, tx - a.left * sx, 0f, sy, ty - a.top * sy, 0f, 0f, 1f).copyInto(v); return true
    }
    override fun equals(other: Any?) = other is Matrix && other.v.contentEquals(v); override fun hashCode() = v.contentHashCode()
}

open class PointF(var x: Float = 0f, var y: Float = 0f) : Parcelable { fun set(a: Float, b: Float) { x = a; y = b }; fun length() = hypot(x, y); override fun equals(other: Any?) = other is PointF && other.x == x && other.y == y; override fun hashCode() = 31 * x.toBits() + y.toBits() }
open class Point(var x: Int = 0, var y: Int = 0) : Parcelable { fun set(a: Int, b: Int) { x = a; y = b }; override fun equals(other: Any?) = other is Point && other.x == x && other.y == y; override fun hashCode() = 31 * x + y }
class Rect(var left: Int = 0, var top: Int = 0, var right: Int = 0, var bottom: Int = 0) : Parcelable {
    constructor(r: Rect) : this(r.left, r.top, r.right, r.bottom)
    fun width() = right - left; fun height() = bottom - top; fun centerX() = left + right shr 1; fun centerY() = top + bottom shr 1; fun exactCenterX() = (left + right) * .5f; fun exactCenterY() = (top + bottom) * .5f
    val isEmpty get() = left >= right || top >= bottom
    fun set(l: Int, t: Int, r: Int, b: Int) { left = l; top = t; right = r; bottom = b }; fun set(o: Rect) = set(o.left, o.top, o.right, o.bottom)
    fun contains(x: Int, y: Int) = left < right && top < bottom && x >= left && x < right && y >= top && y < bottom
    fun offset(x: Int, y: Int) { left += x; right += x; top += y; bottom += y }; fun inset(x: Int, y: Int) { left += x; right -= x; top += y; bottom -= y }
    internal fun sk() = SkRect(left.toFloat(), top.toFloat(), right.toFloat(), bottom.toFloat())
    override fun equals(other: Any?) = other is Rect && other.left == left && other.top == top && other.right == right && other.bottom == bottom; override fun hashCode() = 31 * (31 * (31 * left + top) + right) + bottom
}
class RectF(var left: Float = 0f, var top: Float = 0f, var right: Float = 0f, var bottom: Float = 0f) : Parcelable {
    constructor(r: RectF?) : this(r?.left ?: 0f, r?.top ?: 0f, r?.right ?: 0f, r?.bottom ?: 0f)
    constructor(r: Rect) : this(r.left.toFloat(), r.top.toFloat(), r.right.toFloat(), r.bottom.toFloat())
    fun width() = right - left; fun height() = bottom - top; fun centerX() = (left + right) * .5f; fun centerY() = (top + bottom) * .5f
    val isEmpty get() = left >= right || top >= bottom
    fun set(l: Float, t: Float, r: Float, b: Float) { left = l; top = t; right = r; bottom = b }; fun set(o: RectF) = set(o.left, o.top, o.right, o.bottom); fun set(o: Rect) = set(o.left.toFloat(), o.top.toFloat(), o.right.toFloat(), o.bottom.toFloat())
    fun setEmpty() = set(0f, 0f, 0f, 0f)
    fun offset(x: Float, y: Float) { left += x; right += x; top += y; bottom += y }; fun inset(x: Float, y: Float) { left += x; right -= x; top += y; bottom -= y }
    fun contains(x: Float, y: Float) = left < right && top < bottom && x >= left && x < right && y >= top && y < bottom
    fun union(x: Float, y: Float) { if (x < left) left = x else if (x > right) right = x; if (y < top) top = y else if (y > bottom) bottom = y }
    fun union(o: RectF) { if (o.isEmpty) return; if (isEmpty) set(o) else set(min(left, o.left), min(top, o.top), max(right, o.right), max(bottom, o.bottom)) }
    fun intersect(o: RectF): Boolean { if (!intersects(this, o)) return false; set(max(left, o.left), max(top, o.top), min(right, o.right), min(bottom, o.bottom)); return true }
    internal fun sk() = SkRect(min(left, right), min(top, bottom), max(left, right), max(top, bottom))
    override fun equals(other: Any?) = other is RectF && other.left == left && other.top == top && other.right == right && other.bottom == bottom; override fun hashCode() = 31 * (31 * (31 * left.toBits() + top.toBits()) + right.toBits()) + bottom.toBits()
    override fun toString() = "RectF($left, $top, $right, $bottom)"
    companion object { fun intersects(a: RectF, b: RectF) = a.left < b.right && b.left < a.right && a.top < b.bottom && b.top < a.bottom }
}

class Path internal constructor(val sk: SkPath) {
    constructor() : this(SkPath())
    constructor(p: Path?) : this(p?.sk?.let { SkPath().addPath(it).apply { fillMode = it.fillMode } } ?: SkPath())
    enum class Direction(internal val sk: org.jetbrains.skia.PathDirection) { CW(org.jetbrains.skia.PathDirection.CLOCKWISE), CCW(org.jetbrains.skia.PathDirection.COUNTER_CLOCKWISE) }
    enum class FillType(internal val sk: org.jetbrains.skia.PathFillMode) { WINDING(org.jetbrains.skia.PathFillMode.WINDING), EVEN_ODD(org.jetbrains.skia.PathFillMode.EVEN_ODD), INVERSE_WINDING(org.jetbrains.skia.PathFillMode.INVERSE_WINDING), INVERSE_EVEN_ODD(org.jetbrains.skia.PathFillMode.INVERSE_EVEN_ODD) }
    enum class Op(internal val sk: org.jetbrains.skia.PathOp) { DIFFERENCE(org.jetbrains.skia.PathOp.DIFFERENCE), INTERSECT(org.jetbrains.skia.PathOp.INTERSECT), UNION(org.jetbrains.skia.PathOp.UNION), XOR(org.jetbrains.skia.PathOp.XOR), REVERSE_DIFFERENCE(org.jetbrains.skia.PathOp.REVERSE_DIFFERENCE) }
    var fillType: FillType get() = FillType.entries.first { it.sk == sk.fillMode }; set(v) { sk.fillMode = v.sk }
    val isEmpty get() = sk.isEmpty
    fun set(p: Path) { sk.reset(); sk.addPath(p.sk); sk.fillMode = p.sk.fillMode }
    fun reset() { val f = sk.fillMode; sk.reset(); sk.fillMode = f }; fun rewind() { sk.rewind() }
    fun moveTo(x: Float, y: Float) { sk.moveTo(x, y) }; fun lineTo(x: Float, y: Float) { sk.lineTo(x, y) }; fun rMoveTo(x: Float, y: Float) { sk.rMoveTo(x, y) }; fun rLineTo(x: Float, y: Float) { sk.rLineTo(x, y) }
    fun quadTo(a: Float, b: Float, x: Float, y: Float) { sk.quadTo(a, b, x, y) }; fun rQuadTo(a: Float, b: Float, x: Float, y: Float) { sk.rQuadTo(a, b, x, y) }
    fun cubicTo(a: Float, b: Float, c: Float, d: Float, x: Float, y: Float) { sk.cubicTo(a, b, c, d, x, y) }; fun rCubicTo(a: Float, b: Float, c: Float, d: Float, x: Float, y: Float) { sk.rCubicTo(a, b, c, d, x, y) }
    fun close() { sk.closePath() }
    fun arcTo(l: Float, t: Float, r: Float, b: Float, s: Float, w: Float, force: Boolean) { sk.arcTo(SkRect(l, t, r, b), s, w, force) }
    fun arcTo(o: RectF, s: Float, w: Float, force: Boolean = false) { sk.arcTo(o.sk(), s, w, force) }
    fun addArc(l: Float, t: Float, r: Float, b: Float, s: Float, w: Float) { sk.addArc(SkRect(l, t, r, b), s, w) }; fun addArc(o: RectF, s: Float, w: Float) { sk.addArc(o.sk(), s, w) }
    fun addCircle(x: Float, y: Float, r: Float, d: Direction) { if (r > 0) sk.addCircle(x, y, r, d.sk) }
    fun addOval(l: Float, t: Float, r: Float, b: Float, d: Direction) { sk.addOval(RectF(l, t, r, b).sk(), d.sk) }; fun addOval(o: RectF, d: Direction) { sk.addOval(o.sk(), d.sk) }
    fun addRect(l: Float, t: Float, r: Float, b: Float, d: Direction) { sk.addRect(RectF(l, t, r, b).sk(), d.sk) }; fun addRect(o: RectF, d: Direction) { sk.addRect(o.sk(), d.sk) }
    fun addRoundRect(l: Float, t: Float, r: Float, b: Float, rx: Float, ry: Float, d: Direction) { sk.addRRect(rr(RectF(l, t, r, b).sk(), rx, ry), d.sk) }
    fun addRoundRect(o: RectF, rx: Float, ry: Float, d: Direction) { sk.addRRect(rr(o.sk(), rx, ry), d.sk) }
    fun addRoundRect(o: RectF, r: FloatArray, d: Direction) { val s = o.sk(); sk.addRRect(org.jetbrains.skia.RRect.makeComplexLTRB(s.left, s.top, s.right, s.bottom, r), d.sk) }
    fun addPath(p: Path) { sk.addPath(p.sk) }; fun addPath(p: Path, x: Float, y: Float) { sk.addPath(p.sk, x, y) }; fun addPath(p: Path, m: Matrix) { sk.addPath(p.sk, m.sk()) }
    fun offset(x: Float, y: Float) { sk.offset(x, y) }
    fun transform(m: Matrix) { sk.transform(m.sk()) }; fun transform(m: Matrix, o: Path?) { if (o == null) sk.transform(m.sk()) else sk.transform(m.sk(), o.sk) }
    fun computeBounds(r: RectF, exact: Boolean = true) { val b = if (exact) sk.computeTightBounds() else sk.bounds; r.set(b.left, b.top, b.right, b.bottom) }
    private fun take(r: SkPath?): Boolean { if (r == null) return false; val c = SkPath().addPath(r); c.fillMode = r.fillMode; sk.reset(); sk.addPath(c); sk.fillMode = c.fillMode; return true }
    fun op(p: Path, o: Op) = take(SkPath.makeCombining(sk, p.sk, o.sk)); fun op(a: Path, b: Path, o: Op) = take(SkPath.makeCombining(a.sk, b.sk, o.sk))
}
internal fun rr(r: SkRect, x: Float, y: Float): org.jetbrains.skia.RRect = org.jetbrains.skia.RRect.makeLTRB(r.left, r.top, r.right, r.bottom, x.coerceIn(0f, max(0f, r.width / 2)), y.coerceIn(0f, max(0f, r.height / 2)))
class PathMeasure(p: Path? = null, closed: Boolean = false) {
    private val m = org.jetbrains.skia.PathMeasure(p?.sk ?: SkPath(), closed)
    val length get() = m.length; val isClosed get() = m.isClosed
    @JvmName("setPath_") fun setPath(p: Path?, c: Boolean) { m.setPath(p?.sk, c) }
    fun nextContour() = m.nextContour()
    fun getSegment(a: Float, b: Float, o: Path, start: Boolean) = m.getSegment(a, b, o.sk, start)
    fun getPosTan(d: Float, pos: FloatArray?, tan: FloatArray?): Boolean { if (length <= 0) return false; val e = d.coerceIn(0f, length); m.getPosition(e)?.let { pos?.set(0, it.x); pos?.set(1, it.y) } ?: return false; m.getTangent(e)?.let { tan?.set(0, it.x); tan?.set(1, it.y) }; return true }
}
class Region(var l: Int = 0, var t: Int = 0, var r: Int = 0, var b: Int = 0) : Parcelable { private var p: SkPath? = null
    @JvmName("setPath_") fun setPath(a: Path, clip: Region): Boolean { p = a.sk; l = clip.l; t = clip.t; r = clip.r; b = clip.b; return !a.isEmpty }
    fun contains(x: Int, y: Int) = x >= l && x < r && y >= t && y < b && (p?.contains(x + .5f, y + .5f) ?: true) }

abstract class Shader {
    enum class TileMode(internal val sk: org.jetbrains.skia.FilterTileMode) { CLAMP(org.jetbrains.skia.FilterTileMode.CLAMP), REPEAT(org.jetbrains.skia.FilterTileMode.REPEAT), MIRROR(org.jetbrains.skia.FilterTileMode.MIRROR), DECAL(org.jetbrains.skia.FilterTileMode.DECAL) }
    private var m: Matrix? = null; private var made: SkShader? = null
    protected abstract fun make(m: Matrix33?): SkShader
    protected fun stale() { made = null }
    fun setLocalMatrix(v: Matrix?) { m = v?.let { Matrix(it) }; made = null }
    fun getLocalMatrix(o: Matrix): Boolean { o.set(m); return m != null }
    fun skia(): SkShader = made ?: make(m?.sk()).also { made = it }
}
private fun style(t: Shader.TileMode, m: Matrix33?) = org.jetbrains.skia.GradientStyle(t.sk, true, m)
class LinearGradient(private val x0: Float, private val y0: Float, private val x1: Float, private val y1: Float, private val c: IntArray, private val p: FloatArray?, private val t: TileMode) : Shader() {
    constructor(x0: Float, y0: Float, x1: Float, y1: Float, a: Int, b: Int, t: TileMode) : this(x0, y0, x1, y1, intArrayOf(a, b), null, t)
    override fun make(m: Matrix33?) = if (x0 == x1 && y0 == y1) SkShader.makeColor(c.last()) else SkShader.makeLinearGradient(x0, y0, x1, y1, c, p, style(t, m))
}
class RadialGradient(private val x: Float, private val y: Float, private val r: Float, private val c: IntArray, private val p: FloatArray?, private val t: TileMode) : Shader() {
    constructor(x: Float, y: Float, r: Float, a: Int, b: Int, t: TileMode) : this(x, y, r, intArrayOf(a, b), null, t)
    init { require(r > 0) { "radius must be > 0" } }
    override fun make(m: Matrix33?) = SkShader.makeRadialGradient(x, y, r, c, p, style(t, m))
}
class SweepGradient(private val x: Float, private val y: Float, private val c: IntArray, private val p: FloatArray?) : Shader() { constructor(x: Float, y: Float, a: Int, b: Int) : this(x, y, intArrayOf(a, b), null)
    override fun make(m: Matrix33?) = SkShader.makeSweepGradient(x, y, 0f, 360f, c, p, style(TileMode.CLAMP, m)) }
class BitmapShader(private val b: Bitmap, private val x: TileMode, private val y: TileMode) : Shader() { override fun make(m: Matrix33?): SkShader = b.image().makeShader(x.sk, y.sk, SamplingMode.LINEAR, m) }
class RuntimeShader(code: String) : Shader() {
    private val effect = effects.getOrPut(code) { org.jetbrains.skia.RuntimeEffect.makeForShader(code) }
    internal val builder = org.jetbrains.skia.RuntimeShaderBuilder(effect)
    override fun make(m: Matrix33?): SkShader = builder.makeShader(m)
    fun setFloatUniform(n: String, a: Float) { builder.uniform(n, a); stale() }
    fun setFloatUniform(n: String, a: Float, b: Float) { builder.uniform(n, a, b); stale() }
    fun setFloatUniform(n: String, a: Float, b: Float, c: Float) { builder.uniform(n, a, b, c); stale() }
    fun setFloatUniform(n: String, a: Float, b: Float, c: Float, d: Float) { builder.uniform(n, a, b, c, d); stale() }
    fun setFloatUniform(n: String, a: FloatArray) { builder.uniform(n, a); stale() }
    fun setIntUniform(n: String, a: Int) { builder.uniform(n, a); stale() }
    fun setColorUniform(n: String, c: Int) = setFloatUniform(n, Color.red(c) / 255f, Color.green(c) / 255f, Color.blue(c) / 255f, Color.alpha(c) / 255f)
    fun setInputShader(n: String, s: Shader) { builder.child(n, s.skia()); stale() }
    private companion object { val effects = HashMap<String, org.jetbrains.skia.RuntimeEffect>() }
}
class RenderEffect internal constructor(val filter: ImageFilter) {
    companion object {
        fun createBlurEffect(x: Float, y: Float, i: RenderEffect?, t: Shader.TileMode) = RenderEffect(ImageFilter.makeBlur(sigma(x), sigma(y), t.sk, i?.filter, null))
        fun createBlurEffect(x: Float, y: Float, t: Shader.TileMode) = createBlurEffect(x, y, null, t)
        fun createChainEffect(o: RenderEffect, i: RenderEffect) = RenderEffect(ImageFilter.makeCompose(o.filter, i.filter))
        fun createColorFilterEffect(f: ColorFilter, i: RenderEffect? = null) = RenderEffect(ImageFilter.makeColorFilter(f.f!!, i?.filter, null))
        fun createOffsetEffect(x: Float, y: Float, i: RenderEffect? = null) = RenderEffect(ImageFilter.makeOffset(x, y, i?.filter, null))
        fun createBlendModeEffect(d: RenderEffect, s: RenderEffect, m: BlendMode) = RenderEffect(ImageFilter.makeBlend(m.sk, d.filter, s.filter, null))
        fun createShaderEffect(s: Shader) = RenderEffect(ImageFilter.makeShader(s.skia(), false, null))
        fun createRuntimeShaderEffect(s: RuntimeShader, n: String): RenderEffect = RenderEffect(ImageFilter.makeRuntimeShader(s.builder, n, null))
    }
}
open class PixelFormat { companion object { const val TRANSLUCENT = -3; const val TRANSPARENT = -2; const val OPAQUE = -1; const val RGBA_8888 = 1 } }

class Canvas internal constructor(k: SkCanvas, private val on: Bitmap? = null) {
    var sk: SkCanvas = k; private set
    constructor(b: Bitmap) : this(SkCanvas(b.also { it.thaw() }.skia()), b)
    constructor() : this(SkCanvas(SkBitmap()))
    enum class VertexMode(internal val sk: org.jetbrains.skia.VertexMode) { TRIANGLES(org.jetbrains.skia.VertexMode.TRIANGLES), TRIANGLE_STRIP(org.jetbrains.skia.VertexMode.TRIANGLE_STRIP), TRIANGLE_FAN(org.jetbrains.skia.VertexMode.TRIANGLE_FAN) }
    val isHardwareAccelerated get() = on == null
    val width get() = on?.width ?: sk.getDeviceClip().width; val height get() = on?.height ?: sk.getDeviceClip().height
    val saveCount get() = sk.saveCount
    private fun SkCanvas.getDeviceClip() = org.jetbrains.skia.IRect.makeWH(Int.MAX_VALUE, Int.MAX_VALUE)
    private inline fun d(f: () -> Unit) { if (on != null && on.frozen) { on.thaw(); val m = sk.localToDeviceAsMatrix33; sk = SkCanvas(on.skia()); sk.setMatrix(m) }; f(); on?.touch() }
    fun save() = sk.save(); fun restore() { if (sk.saveCount > 1) sk.restore() }; fun restoreToCount(n: Int) { sk.restoreToCount(n) }
    fun saveLayer(r: RectF?, p: Paint?) = if (r == null) sk.saveLayer(null, p?.sk()) else sk.saveLayer(r.sk(), p?.sk())
    fun saveLayer(l: Float, t: Float, r: Float, b: Float, p: Paint?) = sk.saveLayer(l, t, r, b, p?.sk())
    fun saveLayerAlpha(l: Float, t: Float, r: Float, b: Float, a: Int) = sk.saveLayer(l, t, r, b, SkPaint().apply { alpha = a }); fun saveLayerAlpha(r: RectF?, a: Int) = sk.saveLayer(r?.sk(), SkPaint().apply { alpha = a })
    fun translate(x: Float, y: Float) { sk.translate(x, y) }; fun scale(x: Float, y: Float) { sk.scale(x, y) }; fun scale(x: Float, y: Float, px: Float, py: Float) { sk.translate(px, py); sk.scale(x, y); sk.translate(-px, -py) }
    fun rotate(a: Float) { sk.rotate(a) }; fun rotate(a: Float, x: Float, y: Float) { sk.rotate(a, x, y) }; fun skew(x: Float, y: Float) { sk.skew(x, y) }; fun concat(m: Matrix?) { if (m != null) sk.concat(m.sk()) }
    fun clipPath(p: Path): Boolean { sk.clipPath(p.sk, true); return true }; fun clipOutPath(p: Path): Boolean { sk.clipPath(p.sk, org.jetbrains.skia.ClipMode.DIFFERENCE, true); return true }
    fun clipRect(l: Float, t: Float, r: Float, b: Float): Boolean { sk.clipRect(SkRect(l, t, max(l, r), max(t, b)), false); return true }; fun clipRect(r: RectF) = clipRect(r.left, r.top, r.right, r.bottom); fun clipRect(r: Rect) = clipRect(RectF(r)); fun clipRect(l: Int, t: Int, r: Int, b: Int) = clipRect(l.toFloat(), t.toFloat(), r.toFloat(), b.toFloat())
    fun drawColor(c: Int) = d { sk.drawPaint(SkPaint().apply { color = c }) }
    fun drawColor(c: Int, m: PorterDuff.Mode) = d { sk.drawPaint(SkPaint().apply { color = c; blendMode = m.sk }) }; fun drawColor(c: Int, m: BlendMode) = d { sk.drawPaint(SkPaint().apply { color = c; blendMode = m.sk }) }
    fun drawPaint(p: Paint) = d { sk.drawPaint(p.sk()) }
    fun drawRect(l: Float, t: Float, r: Float, b: Float, p: Paint) = d { sk.drawRect(RectF(l, t, r, b).sk(), p.sk()) }; fun drawRect(r: RectF, p: Paint) = d { sk.drawRect(r.sk(), p.sk()) }; fun drawRect(r: Rect, p: Paint) = d { sk.drawRect(r.sk(), p.sk()) }
    fun drawRoundRect(l: Float, t: Float, r: Float, b: Float, x: Float, y: Float, p: Paint) = d { sk.drawRRect(rr(RectF(l, t, r, b).sk(), x, y), p.sk()) }; fun drawRoundRect(r: RectF, x: Float, y: Float, p: Paint) = d { sk.drawRRect(rr(r.sk(), x, y), p.sk()) }
    fun drawOval(l: Float, t: Float, r: Float, b: Float, p: Paint) = d { sk.drawOval(RectF(l, t, r, b).sk(), p.sk()) }; fun drawOval(r: RectF, p: Paint) = d { sk.drawOval(r.sk(), p.sk()) }
    fun drawCircle(x: Float, y: Float, r: Float, p: Paint) = d { if (r > 0) sk.drawCircle(x, y, r, p.sk()) }
    fun drawArc(l: Float, t: Float, r: Float, b: Float, s: Float, w: Float, c: Boolean, p: Paint) = d { sk.drawArc(l, t, r, b, s, w, c, p.sk()) }; fun drawArc(o: RectF, s: Float, w: Float, c: Boolean, p: Paint) = drawArc(o.left, o.top, o.right, o.bottom, s, w, c, p)
    fun drawLine(a: Float, b: Float, c: Float, e: Float, p: Paint) = d { sk.drawLine(a, b, c, e, p.sk()) }
    fun drawLines(a: FloatArray, p: Paint) = drawLines(a, 0, a.size, p); fun drawLines(a: FloatArray, o: Int, n: Int, p: Paint) = d { sk.drawLines(if (o == 0 && n == a.size) a else a.copyOfRange(o, o + n), p.sk()) }
    fun drawPoint(x: Float, y: Float, p: Paint) = d { sk.drawPoint(x, y, p.sk()) }; fun drawPoints(a: FloatArray, p: Paint) = drawPoints(a, 0, a.size, p); fun drawPoints(a: FloatArray, o: Int, n: Int, p: Paint) = d { sk.drawPoints(if (o == 0 && n == a.size) a else a.copyOfRange(o, o + n), p.sk()) }
    fun drawPath(q: Path, p: Paint) = d { sk.drawPath(q.sk, p.sk()) }
    private fun sm(p: Paint?, b: Bitmap): SamplingMode = if (b.mip) FilterMipmap(FilterMode.LINEAR, MipmapMode.LINEAR) else if (p == null || p.isFilterBitmap || on == null) SamplingMode.LINEAR else SamplingMode.DEFAULT
    fun drawBitmap(b: Bitmap, x: Float, y: Float, p: Paint?) = drawBitmap(b, null, RectF(x, y, x + b.width, y + b.height), p)
    fun drawBitmap(b: Bitmap, m: Matrix, p: Paint?) { sk.save(); concat(m); drawBitmap(b, 0f, 0f, p); sk.restore() }
    fun drawBitmap(b: Bitmap, s: Rect?, o: Rect, p: Paint?) = drawBitmap(b, s, RectF(o), p)
    fun drawBitmap(b: Bitmap, s: Rect?, o: RectF, p: Paint?) = d { sk.drawImageRect(b.image(), s?.sk() ?: SkRect.makeWH(b.width.toFloat(), b.height.toFloat()), o.sk(), sm(p, b), p?.sk(), true) }
    fun drawBitmapMesh(b: Bitmap, mw: Int, mh: Int, v: FloatArray, off: Int, c: IntArray?, co: Int, p: Paint?) {
        val n = (mw + 1) * (mh + 1); val tex = FloatArray(n * 2); val ix = ShortArray(mw * mh * 6); var k = 0
        for (y in 0..mh) for (x in 0..mw) { tex[k++] = b.width * x / mw.toFloat(); tex[k++] = b.height * y / mh.toFloat() }; k = 0
        for (y in 0 until mh) for (x in 0 until mw) { val a = y * (mw + 1) + x; for (i in intArrayOf(a, a + 1, a + mw + 1, a + 1, a + mw + 2, a + mw + 1)) ix[k++] = i.toShort() }
        val q = (p ?: Paint()).sk().makeClone().apply { shader = b.image().makeShader(org.jetbrains.skia.FilterTileMode.CLAMP, org.jetbrains.skia.FilterTileMode.CLAMP, SamplingMode.LINEAR, null) }
        d { sk.drawVertices(org.jetbrains.skia.VertexMode.TRIANGLES, v.copyOfRange(off, off + n * 2), c?.copyOfRange(co, co + n), tex, ix, SkBlend.MODULATE, q) }
    }
    fun drawVertices(m: VertexMode, vc: Int, v: FloatArray, vo: Int, t: FloatArray?, to: Int, c: IntArray?, co: Int, i: ShortArray?, io: Int, ic: Int, p: Paint) = d {
        fun f(a: FloatArray, o: Int) = if (o == 0 && a.size == vc) a else a.copyOfRange(o, o + vc)
        sk.drawVertices(m.sk, f(v, vo), c?.let { if (co == 0 && it.size == vc / 2) it else it.copyOfRange(co, co + vc / 2) }, t?.let { f(it, to) }, i?.let { if (io == 0 && it.size == ic) it else it.copyOfRange(io, io + ic) }, if (p.shader == null) SkBlend.DST else SkBlend.MODULATE, p.sk())
    }
    fun drawText(s: String, x: Float, y: Float, p: Paint) = d { Words.draw(sk, s, x, y, p) }
    fun drawText(s: CharSequence, a: Int, b: Int, x: Float, y: Float, p: Paint) = drawText(s.substring(a, b), x, y, p)
}

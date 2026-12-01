package io.atmos.weather.life

import android.graphics.Bitmap
import android.graphics.PointF
import android.os.Build
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * 美顏 — skin smoothing that keeps edges, brighter and rosier skin, and face shaping (slimmer
 * cheeks, larger and brighter eyes). Faces are found with Android's own detector (no download,
 * nothing leaves the phone). The live viewfinder uses the GPU shader in [previewEffect]; saved
 * photos go through the same steps here so what you see is what you get.
 */
object BeautyFx {
    /** Strengths 0…1. */
    data class Settings(
        val smooth: Float = 0f, val whiten: Float = 0f, val rosy: Float = 0f, val slim: Float = 0f,
        val eyes: Float = 0f, val brightEyes: Float = 0f, val contour: Float = 0f,
    ) {
        val any get() = smooth > 0f || whiten > 0f || rosy > 0f || slim > 0f || eyes > 0f || brightEyes > 0f || contour > 0f
        val shapes get() = slim > 0f || eyes > 0f || brightEyes > 0f || contour > 0f
    }

    /** One-tap looks, like a beauty camera's presets. */
    enum class Preset(val label: String, val s: Settings) {
        OFF("原相", Settings()),
        NATURAL("自然", Settings(smooth = .35f, whiten = .2f, rosy = .15f, slim = .1f, eyes = .1f, brightEyes = .2f)),
        CLEAR("清透", Settings(smooth = .5f, whiten = .4f, rosy = .2f, slim = .15f, eyes = .15f, brightEyes = .3f)),
        REFINED("精緻", Settings(smooth = .65f, whiten = .35f, rosy = .3f, slim = .3f, eyes = .3f, brightEyes = .4f, contour = .3f)),
        MAN("型男", Settings(smooth = .25f, whiten = .05f, rosy = 0f, slim = .1f, eyes = 0f, brightEyes = .2f, contour = .4f)),
    }

    /** A face: the midpoint between the eyes and the distance between them (pixels). */
    data class Face(val mid: PointF, val eyeDistance: Float)

    /** Finds up to 4 faces with android.media.FaceDetector (works on a small copy, results scaled back). */
    fun faces(src: Bitmap): List<Face> = runCatching {
        val scale = min(1f, 720f / max(src.width, src.height))
        var w = (src.width * scale).roundToInt(); if (w % 2 == 1) w-- // the detector wants an even width
        val h = (src.height * scale).roundToInt()
        if (w < 32 || h < 32) return emptyList()
        val small = Bitmap.createScaledBitmap(src, w, h, true).copy(Bitmap.Config.RGB_565, false)
        val found = arrayOfNulls<android.media.FaceDetector.Face>(4)
        val n = android.media.FaceDetector(w, h, 4).findFaces(small, found)
        small.recycle()
        (0 until n).mapNotNull { i ->
            val f = found[i] ?: return@mapNotNull null
            if (f.confidence() < .3f) return@mapNotNull null
            val p = PointF(); f.getMidPoint(p)
            Face(PointF(p.x / scale, p.y / scale), f.eyesDistance() / scale)
        }
    }.getOrDefault(emptyList())

    /** Applies [s] to a mutable bitmap in place. [faces] locate the shaping; skin tools work without them. */
    fun apply(b: Bitmap, s: Settings, faces: List<Face>) {
        if (!s.any) return
        val w = b.width; val h = b.height
        val px = IntArray(w * h); b.getPixels(px, 0, w, 0, 0, w, h)
        if (s.smooth > 0f || s.whiten > 0f || s.rosy > 0f) skin(px, w, h, s)
        if (s.contour > 0f) faces.forEach { contour(px, w, h, it, s.contour) }
        if (s.brightEyes > 0f) faces.forEach { f -> eyePoints(f).forEach { e -> brighten(px, w, h, e, f.eyeDistance * .28f, s.brightEyes) } }
        var out = px
        if (s.slim > 0f || s.eyes > 0f) {
            out = px.copyOf()
            faces.forEach { f ->
                if (s.eyes > 0f) eyePoints(f).forEach { e -> bulge(px, out, w, h, e, f.eyeDistance * .42f, .38f * s.eyes); System.arraycopy(out, 0, px, 0, px.size) }
                if (s.slim > 0f) { slim(px, out, w, h, f, s.slim); System.arraycopy(out, 0, px, 0, px.size) }
            }
        }
        b.setPixels(out, 0, w, 0, 0, w, h)
    }

    private fun eyePoints(f: Face) = listOf(PointF(f.mid.x - f.eyeDistance / 2, f.mid.y), PointF(f.mid.x + f.eyeDistance / 2, f.mid.y))

    /** How skin-like a colour is (YCbCr skin range, soft edges), 0…1. */
    fun skinness(r: Int, g: Int, b: Int): Float {
        val y = .299f * r + .587f * g + .114f * b
        val cb = 128f - .168736f * r - .331264f * g + .5f * b
        val cr = 128f + .5f * r - .418688f * g - .081312f * b
        if (y < 35f) return 0f
        val dcb = abs(cb - 110f) / 22f; val dcr = abs(cr - 152f) / 22f
        return (1f - (dcb * dcb + dcr * dcr) * .55f).coerceIn(0f, 1f)
    }

    /** Edge-keeping smoothing (a blurred copy blended in where the picture is flat and skin-like), whitening and rosiness. */
    private fun skin(px: IntArray, w: Int, h: Int, s: Settings) {
        val radius = max(2, (min(w, h) / 220f * (.6f + s.smooth)).roundToInt())
        val blur = if (s.smooth > 0f) boxBlur(px, w, h, radius) else null
        val threshold = 26f + 30f * s.smooth
        for (i in px.indices) {
            val c = px[i]
            var r = ((c shr 16) and 255).toFloat(); var g = ((c shr 8) and 255).toFloat(); var bl = (c and 255).toFloat()
            val sk = skinness(r.toInt(), g.toInt(), bl.toInt())
            if (sk <= 0f) continue
            if (blur != null) {
                val q = blur[i]
                val br = ((q shr 16) and 255).toFloat(); val bg = ((q shr 8) and 255).toFloat(); val bb = (q and 255).toFloat()
                val diff = (abs(br - r) + abs(bg - g) + abs(bb - bl)) / 3f
                val k = s.smooth * sk * (1f - (diff / threshold).coerceIn(0f, 1f)) * .92f
                r += (br - r) * k; g += (bg - g) * k; bl += (bb - bl) * k
            }
            if (s.whiten > 0f) {
                val k = s.whiten * sk * .5f
                r += (255f - r) * k * .55f; g += (255f - g) * k * .6f; bl += (255f - bl) * k * .62f
            }
            if (s.rosy > 0f) {
                val k = s.rosy * sk * .12f
                r += (255f - r) * k; bl -= bl * k * .25f
            }
            px[i] = (c and -0x1000000) or (r.roundToInt().coerceIn(0, 255) shl 16) or (g.roundToInt().coerceIn(0, 255) shl 8) or bl.roundToInt().coerceIn(0, 255)
        }
    }

    /** Separable running-sum box blur (fast at any radius). */
    fun boxBlur(src: IntArray, w: Int, h: Int, r: Int): IntArray {
        val tmp = IntArray(w * h); val out = IntArray(w * h)
        fun pass(a: IntArray, b: IntArray, len: Int, lines: Int, stride: Int, step: Int) {
            for (l in 0 until lines) {
                var sr = 0; var sg = 0; var sb = 0
                val base = l * stride
                fun at(k: Int) = a[base + k.coerceIn(0, len - 1) * step]
                for (k in -r..r) { val c = at(k); sr += (c shr 16) and 255; sg += (c shr 8) and 255; sb += c and 255 }
                val n = 2 * r + 1
                for (k in 0 until len) {
                    b[base + k * step] = -0x1000000 or ((sr / n) shl 16) or ((sg / n) shl 8) or (sb / n)
                    val add = at(k + r + 1); val sub = at(k - r)
                    sr += ((add shr 16) and 255) - ((sub shr 16) and 255); sg += ((add shr 8) and 255) - ((sub shr 8) and 255); sb += (add and 255) - (sub and 255)
                }
            }
        }
        pass(src, tmp, w, h, w, 1)
        pass(tmp, out, h, w, 1, w)
        return out
    }

    /** Pushes pixels outward from [c] (a lens bulge), for larger eyes. */
    private fun bulge(src: IntArray, dst: IntArray, w: Int, h: Int, c: PointF, radius: Float, amount: Float) {
        val r2 = radius * radius
        val x0 = max(0, (c.x - radius).toInt()); val x1 = min(w - 1, (c.x + radius).toInt())
        val y0 = max(0, (c.y - radius).toInt()); val y1 = min(h - 1, (c.y + radius).toInt())
        for (y in y0..y1) for (x in x0..x1) {
            val dx = x - c.x; val dy = y - c.y; val d2 = dx * dx + dy * dy
            if (d2 >= r2) continue
            val t = d2 / r2
            val k = 1f - amount * (1f - t) * (1f - t) // sample closer to the centre → enlarges
            dst[y * w + x] = sample(src, w, h, c.x + dx * k, c.y + dy * k)
        }
    }

    /** Draws the cheeks in towards the face's centre line, below the eyes. */
    private fun slim(src: IntArray, dst: IntArray, w: Int, h: Int, f: Face, amount: Float) {
        val d = f.eyeDistance
        for (side in listOf(-1f, 1f)) {
            val c = PointF(f.mid.x + side * d * 1.05f, f.mid.y + d * .95f)
            val radius = d * .95f; val r2 = radius * radius
            val pull = side * -d * .16f * amount
            val x0 = max(0, (c.x - radius).toInt()); val x1 = min(w - 1, (c.x + radius).toInt())
            val y0 = max(0, (c.y - radius).toInt()); val y1 = min(h - 1, (c.y + radius).toInt())
            for (y in y0..y1) for (x in x0..x1) {
                val dx = x - c.x; val dy = y - c.y; val d2 = dx * dx + dy * dy
                if (d2 >= r2) continue
                val k = (1f - d2 / r2).let { it * it }
                dst[y * w + x] = sample(src, w, h, x - pull * k, y.toFloat())
            }
        }
    }

    /** Lifts the eyes' brightness and contrast a little. */
    private fun brighten(px: IntArray, w: Int, h: Int, c: PointF, radius: Float, amount: Float) {
        val r2 = radius * radius
        val x0 = max(0, (c.x - radius).toInt()); val x1 = min(w - 1, (c.x + radius).toInt())
        val y0 = max(0, (c.y - radius * .7f).toInt()); val y1 = min(h - 1, (c.y + radius * .7f).toInt())
        for (y in y0..y1) for (x in x0..x1) {
            val dx = x - c.x; val dy = (y - c.y) / .7f; val d2 = dx * dx + dy * dy
            if (d2 >= r2) continue
            val k = amount * .35f * (1f - d2 / r2)
            val i = y * w + x; val p = px[i]
            fun ch(v: Int) = (v + (v - 128) * k * .6f + 18f * k).roundToInt().coerceIn(0, 255)
            px[i] = (p and -0x1000000) or (ch((p shr 16) and 255) shl 16) or (ch((p shr 8) and 255) shl 8) or ch(p and 255)
        }
    }

    /** Soft shading along the jaw and a highlight down the nose (立體). */
    private fun contour(px: IntArray, w: Int, h: Int, f: Face, amount: Float) {
        val d = f.eyeDistance
        fun shade(cx: Float, cy: Float, rx: Float, ry: Float, k: Float) {
            val x0 = max(0, (cx - rx).toInt()); val x1 = min(w - 1, (cx + rx).toInt())
            val y0 = max(0, (cy - ry).toInt()); val y1 = min(h - 1, (cy + ry).toInt())
            for (y in y0..y1) for (x in x0..x1) {
                val dx = (x - cx) / rx; val dy = (y - cy) / ry; val q = dx * dx + dy * dy
                if (q >= 1f) continue
                val m = k * exp(-q * 2.5f)
                val i = y * w + x; val p = px[i]
                fun ch(v: Int) = (v * (1f + m)).roundToInt().coerceIn(0, 255)
                px[i] = (p and -0x1000000) or (ch((p shr 16) and 255) shl 16) or (ch((p shr 8) and 255) shl 8) or ch(p and 255)
            }
        }
        shade(f.mid.x - d * 1.15f, f.mid.y + d * 1.2f, d * .35f, d * .7f, -.18f * amount)
        shade(f.mid.x + d * 1.15f, f.mid.y + d * 1.2f, d * .35f, d * .7f, -.18f * amount)
        shade(f.mid.x, f.mid.y + d * .55f, d * .12f, d * .55f, .1f * amount)
    }

    private fun sample(src: IntArray, w: Int, h: Int, x: Float, y: Float): Int {
        val xi = x.toInt().coerceIn(0, w - 2); val yi = y.toInt().coerceIn(0, h - 2)
        val fx = (x - xi).coerceIn(0f, 1f); val fy = (y - yi).coerceIn(0f, 1f)
        val a = src[yi * w + xi]; val b = src[yi * w + xi + 1]; val c = src[(yi + 1) * w + xi]; val d = src[(yi + 1) * w + xi + 1]
        fun ch(s: Int): Int {
            val va = (a shr s) and 255; val vb = (b shr s) and 255; val vc = (c shr s) and 255; val vd = (d shr s) and 255
            return (va * (1 - fx) * (1 - fy) + vb * fx * (1 - fy) + vc * (1 - fx) * fy + vd * fx * fy).roundToInt()
        }
        return -0x1000000 or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
    }

    // ------------------------------------------------------------------ live viewfinder

    /** The viewfinder's look: smoothing, whitening and rosiness on the GPU (Android 13+), then a colour matrix. */
    private const val SHADER = """
        uniform shader content;
        uniform float smooth;
        uniform float whiten;
        uniform float rosy;
        uniform float radius;
        half skin(half3 c) {
            float y = dot(c, half3(0.299, 0.587, 0.114));
            float cb = 0.5 - 0.168736 * c.r - 0.331264 * c.g + 0.5 * c.b;
            float cr = 0.5 + 0.5 * c.r - 0.418688 * c.g - 0.081312 * c.b;
            float dcb = abs(cb - 0.431) / 0.086; float dcr = abs(cr - 0.596) / 0.086;
            float s = clamp(1.0 - (dcb * dcb + dcr * dcr) * 0.55, 0.0, 1.0);
            return half(y < 0.14 ? 0.0 : s);
        }
        half4 main(float2 p) {
            half4 o = content.eval(p);
            half k = skin(o.rgb);
            if (k <= 0.0) return o;
            half3 sum = o.rgb; half wsum = 1.0;
            for (int i = 0; i < 12; i++) {
                float a = float(i) * 0.5236;
                float r = radius * (mod(float(i), 2.0) < 0.5 ? 1.0 : 0.55);
                half3 c = content.eval(p + float2(cos(a), sin(a)) * r).rgb;
                half d = length(c - o.rgb);
                half wgt = exp(-d * d * 28.0);
                sum += c * wgt; wsum += wgt;
            }
            half3 col = mix(o.rgb, sum / wsum, smooth * k * 0.92);
            col += (half3(1.0) - col) * whiten * k * half3(0.27, 0.3, 0.31);
            col.r += (1.0 - col.r) * rosy * k * 0.12;
            return half4(col, o.a);
        }
    """

    /** A RenderEffect for the live viewfinder, or null when nothing is on. */
    fun previewEffect(s: Settings, colour: android.graphics.ColorMatrix?): android.graphics.RenderEffect? {
        val filter = colour?.let { android.graphics.RenderEffect.createColorFilterEffect(android.graphics.ColorMatrixColorFilter(it)) }
        val skinOn = s.smooth > 0f || s.whiten > 0f || s.rosy > 0f
        if (!skinOn || Build.VERSION.SDK_INT < 33) return filter
        // A shader the phone's GPU driver cannot build must never take the camera down: fall back to the colour.
        val beauty = runCatching {
            val shader = android.graphics.RuntimeShader(SHADER)
            shader.setFloatUniform("smooth", s.smooth); shader.setFloatUniform("whiten", s.whiten); shader.setFloatUniform("rosy", s.rosy)
            shader.setFloatUniform("radius", 3f + 5f * s.smooth)
            android.graphics.RenderEffect.createRuntimeShaderEffect(shader, "content")
        }.getOrNull() ?: return filter
        return if (filter != null) android.graphics.RenderEffect.createChainEffect(filter, beauty) else beauty
    }

}

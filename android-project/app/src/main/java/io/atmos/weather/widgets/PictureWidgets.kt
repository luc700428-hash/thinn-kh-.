package io.atmos.weather.widgets

import io.atmos.weather.ui.locale

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.format.DateFormat
import android.util.TypedValue
import android.widget.RemoteViews
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.Preferences
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.AndroidRemoteViews
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.state.getAppWidgetState
import androidx.glance.appwidget.provideContent
import androidx.glance.currentState
import androidx.glance.layout.Box
import androidx.glance.layout.fillMaxSize
import androidx.glance.state.PreferencesGlanceStateDefinition
import io.atmos.weather.MainActivity
import io.atmos.weather.R
import io.atmos.weather.alerts.WarningCountyAtlas
import io.atmos.weather.alerts.WarningMapViewport
import io.atmos.weather.domain.model.WeatherCondition
import io.atmos.weather.ui.tr
import io.atmos.weather.visual.drawLandmarks
import androidx.compose.ui.graphics.asAndroidBitmap
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * Two picture widgets in thinn-khì's own style, drawn whole into one bitmap so they look the same
 * on every launcher and at every size from 2×2 to 10×10:
 *
 *  城市地標 – the city's landmarks on the horizon under the real sky (stars at night, sun or moon,
 *             rain and fog thinning the scene), the Q buddy standing in front, a live clock, the
 *             temperature and, when there is room, the next hours along the bottom.
 *  天氣警報 – a dark card that leads with what matters where you are: a coloured strip with the
 *             warning, the headline, the other warnings in effect and a map of Taiwan with your
 *             county lit and a dot where you are. With nothing in effect it says so calmly.
 *
 * All words go through the app's language, so the widgets follow 設定 › 語言.
 */
internal object PictureWidgets {
    /** Bitmaps are drawn at most this many pixels on the long side, then stretched by the launcher. */
    private const val MAX_SIDE = 1100f

    data class Canvasing(val width: Int, val height: Int, val scale: Float)

    /** Pixel size for [wDp] × [hDp], bounded so RemoteViews stays well under its memory budget. */
    fun canvasing(wDp: Float, hDp: Float, density: Float): Canvasing {
        val w = wDp.coerceAtLeast(40f) * density; val h = hDp.coerceAtLeast(40f) * density
        val k = min(1f, MAX_SIDE / max(w, h))
        return Canvasing((w * k).roundToInt().coerceAtLeast(40), (h * k).roundToInt().coerceAtLeast(40), density * k)
    }

    private fun text(size: Float, color: Int, bold: Boolean = false, medium: Boolean = false) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = size; this.color = color
        typeface = Typeface.create(Typeface.SANS_SERIF, if (bold) Typeface.BOLD else Typeface.NORMAL).let {
            if (medium && !bold) Typeface.create("sans-serif-medium", Typeface.NORMAL) else it
        }
    }

    /** Draws [s] cut with "…" to [width]. */
    private fun Canvas.line(s: String, x: Float, y: Float, width: Float, p: Paint) {
        if (width <= 0f) return
        var shown = s
        if (p.measureText(shown) > width) {
            while (shown.isNotEmpty() && p.measureText("$shown…") > width) shown = shown.dropLast(1)
            shown = "$shown…"
        }
        drawText(shown, x, y, p)
    }

    /** Word wrap (by character for Han text) into at most [lines] lines. */
    private fun wrap(s: String, p: Paint, width: Float, lines: Int): List<String> {
        if (width <= 0f || lines <= 0) return emptyList()
        val words = if (s.contains(' ')) s.split(' ') else s.map { it.toString() }
        val joiner = if (s.contains(' ')) " " else ""
        val out = ArrayList<String>(); var cur = ""
        for (w in words) {
            val next = if (cur.isEmpty()) w else cur + joiner + w
            if (p.measureText(next) <= width || cur.isEmpty()) cur = next
            else { out += cur; cur = w; if (out.size == lines) break }
        }
        if (out.size < lines && cur.isNotEmpty()) out += cur
        if (out.size == lines && out.joinToString(joiner).length < s.length) {
            var last = out.last()
            while (last.isNotEmpty() && p.measureText("$last…") > width) last = last.dropLast(1)
            out[out.lastIndex] = "$last…"
        }
        return out
    }

    private fun pad0(u: Float) = 10f * u

    private fun rounded(c: Canvas, w: Float, h: Float, r: Float) {
        c.clipPath(Path().apply { addRoundRect(RectF(0f, 0f, w, h), r, r, Path.Direction.CW) })
    }

    // ── 城市地標 ─────────────────────────────────────────────────────────────

    internal fun sky(condition: WeatherCondition, day: Boolean): IntArray = when {
        condition in listOf(WeatherCondition.RAIN, WeatherCondition.THUNDERSTORM, WeatherCondition.FREEZING_RAIN, WeatherCondition.HAIL, WeatherCondition.SLEET) ->
            if (day) intArrayOf(0xFF5F7389.toInt(), 0xFF8C9DB0.toInt(), 0xFFB5C2CF.toInt()) else intArrayOf(0xFF141B27.toInt(), 0xFF253144.toInt(), 0xFF3A4659.toInt())
        condition in listOf(WeatherCondition.FOG, WeatherCondition.HAZE, WeatherCondition.DUST, WeatherCondition.DUST_STORM) ->
            if (day) intArrayOf(0xFF9AA7B3.toInt(), 0xFFC3CBD2.toInt(), 0xFFDCE1E5.toInt()) else intArrayOf(0xFF1E232B.toInt(), 0xFF333A44.toInt(), 0xFF4A515B.toInt())
        condition == WeatherCondition.CLOUDY ->
            if (day) intArrayOf(0xFF6F92B8.toInt(), 0xFFA3BCD4.toInt(), 0xFFCFDCE8.toInt()) else intArrayOf(0xFF111A2E.toInt(), 0xFF22304A.toInt(), 0xFF35435E.toInt())
        else -> if (day) intArrayOf(0xFF3C86D8.toInt(), 0xFF7DB6EC.toInt(), 0xFFC4E1F7.toInt()) else intArrayOf(0xFF0A1330.toInt(), 0xFF16244C.toInt(), 0xFF2B3D6B.toInt())
    }

    /** Where the live Q buddy stands on the last picture drawn (pixels), or null where there is no room. */
    private val buddySpot = ThreadLocal<RectF?>()
    /** Where the live Q buddy stands on the last picture drawn on this thread (pixels), or null. */
    var buddyAt: RectF?
        get() = buddySpot.get()
        set(v) = buddySpot.set(v)

    /**
     * [textBottom] / [textRight]: where the launcher's clock, date and city lines end (px, measured
     * generously), so the moon and the buddy are placed clear of them instead of under the words.
     */
    fun city(ctx: Context, c: Canvasing, d: OpticalWidgetData, lat: Double, lon: Double, textBottom: Float, liveBuddy: Boolean = false,
             textRight: Float = c.width * .55f): Bitmap {
        val w = c.width.toFloat(); val h = c.height.toFloat(); val u = c.scale
        val bmp = Bitmap.createBitmap(c.width, c.height, Bitmap.Config.ARGB_8888)
        val cv = Canvas(bmp)
        rounded(cv, w, h, min(26f * u, min(w, h) * .16f))
        val colors = sky(d.condition, d.day)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.shader = LinearGradient(0f, 0f, 0f, h, colors, floatArrayOf(0f, .55f, 1f), Shader.TileMode.CLAMP)
        cv.drawRect(0f, 0f, w, h, paint); paint.shader = null
        val rnd = Random(d.city.hashCode())
        if (!d.day && d.condition in listOf(WeatherCondition.CLEAR, WeatherCondition.PARTLY_CLOUDY, WeatherCondition.UNKNOWN)) {
            paint.color = 0xFFFFFFFF.toInt()
            repeat(36) {
                paint.alpha = 90 + rnd.nextInt(150)
                cv.drawCircle(rnd.nextFloat() * w, rnd.nextFloat() * h * .55f, (.6f + rnd.nextFloat() * 1.1f) * u, paint)
            }
            paint.alpha = 255
        }
        // Sun or moon, high on the right where the clock is not.
        val disc = min(w, h) * .085f
        val dx = w * .8f
        val groundY = h * .906f
        // Beside the clock when there is room; below the words when the clock runs under it.
        val dy = if (textRight < dx - disc * 1.4f) h * .46f
            else maxOf(h * .46f, textBottom + disc * 1.5f).coerceAtMost(groundY - disc * 1.2f)
        if (d.condition !in listOf(WeatherCondition.RAIN, WeatherCondition.THUNDERSTORM, WeatherCondition.FOG)) {
            val glow = if (d.day) 0x66FFE8A8 else 0x44DCE6FF
            paint.shader = RadialGradient(dx, dy, disc * 2.6f, intArrayOf(glow, 0), null, Shader.TileMode.CLAMP)
            cv.drawCircle(dx, dy, disc * 2.6f, paint); paint.shader = null
            paint.color = if (d.day) 0xFFFFE08A.toInt() else 0xFFF2F0E6.toInt()
            cv.drawCircle(dx, dy, disc, paint)
            if (!d.day) { paint.color = colors[0]; cv.drawCircle(dx + disc * .45f, dy - disc * .2f, disc * .86f, paint) }
        }
        // Landmarks on the horizon, painted by the same artwork as the weather page.
        val picks = io.atmos.weather.visual.landmarksFor(d.city, lat, lon)
        val sceneTop = h * .34f; val sceneH = h - sceneTop
        val haze = when (d.condition) { WeatherCondition.FOG, WeatherCondition.HAZE -> .7f; WeatherCondition.RAIN, WeatherCondition.THUNDERSTORM -> .45f; else -> 0f }
        if (picks.isNotEmpty() && sceneH > 20f) {
            val scene = androidx.compose.ui.graphics.ImageBitmap(c.width, sceneH.roundToInt().coerceAtLeast(1))
            androidx.compose.ui.graphics.drawscope.CanvasDrawScope().draw(androidx.compose.ui.unit.Density(u), androidx.compose.ui.unit.LayoutDirection.Ltr,
                androidx.compose.ui.graphics.Canvas(scene), androidx.compose.ui.geometry.Size(w, sceneH)) {
                drawLandmarks(picks, androidx.compose.ui.graphics.Color(colors[1]), androidx.compose.ui.graphics.Color(colors[2]), !d.day, haze, fadeGround = false)
            }
            cv.drawBitmap(scene.asAndroid(), 0f, sceneTop, null)
        }
        // The ground band and the buddy standing on it.
        val ground = h * .906f
        paint.color = if (d.day) 0x33000000 else 0x55000000
        cv.drawRect(0f, ground, w, h, paint)
        val kind = WeatherBuddyArt.kind(d.condition, d.day)
        // With the hourly ticker along the bottom, the buddy stands on top of it, never over its labels.
        val tickerH = if (w / u >= 240f && h / u >= 150f && d.hours.isNotEmpty()) (h * .17f).coerceIn(28f * u, 46f * u) else 0f
        val stand = if (tickerH > 0f) h - tickerH - 3f * u else ground
        // The buddy never stands over the clock, date or city: under them when there is height,
        // otherwise in the free space to the right of them (left of the moon).
        val wanted = min(w, h) * .3f
        val below = (stand - textBottom - 2f * u).coerceAtLeast(0f)
        val besideLeft = textRight + 6f * u
        val besideRight = dx - disc * 1.6f
        val beside = (besideRight - besideLeft).coerceAtLeast(0f)
        val besideSide = min(wanted, min(beside, stand - pad0(u)))
        val useBeside = below < wanted * .8f && besideSide > below
        val buddySide = (if (useBeside) besideSide else min(wanted, below)).roundToInt()
        buddyAt = null
        if (kind != WeatherBuddyArt.Kind.UNKNOWN && buddySide >= 24) {
            val x = if (useBeside) besideLeft + (beside - buddySide) / 2f else (w * .34f - buddySide / 2f).coerceAtLeast(pad0(u))
            val at = RectF(x, stand - buddySide * (if (tickerH > 0f) 1f else .92f), x + buddySide, stand + (if (tickerH > 0f) 0f else buddySide * .08f))
            // The animated buddy (an overlay of launcher views) stands here instead of a painted one.
            if (liveBuddy) buddyAt = at else cv.drawBitmap(WeatherBuddyArt.still(kind, d.day, buddySide), null, at, null)
        }
        // Rain and snow fall over everything.
        if (d.condition in listOf(WeatherCondition.RAIN, WeatherCondition.THUNDERSTORM, WeatherCondition.SNOW, WeatherCondition.SLEET)) {
            val snow = d.condition == WeatherCondition.SNOW
            paint.color = 0xB3FFFFFF.toInt(); paint.strokeWidth = 1.2f * u; paint.strokeCap = Paint.Cap.ROUND
            repeat(70) {
                val x = rnd.nextFloat() * w; val y = rnd.nextFloat() * h
                if (snow) cv.drawCircle(x, y, 1.6f * u, paint) else cv.drawLine(x, y, x - 2.5f * u, y + 8f * u, paint)
            }
        }
        // Words: city under the clock, temperature on the right.
        val pad = 14f * u
        val ink = 0xFFFFFFFF.toInt(); val soft = 0xE6FFFFFF.toInt()
        val shadow = { p: Paint -> p.setShadowLayer(3f * u, 0f, 1f * u, 0x55000000); p }
        // The city is a line of the launcher's own text stack (under the date), not painted here:
        // painted at a guessed height it landed on the date when the launcher drew the text taller.
        val tempFont = (min(w, h) * .12f).coerceIn(14f * u, 40f * u)
        val tempPaint = shadow(text(tempFont, ink, bold = true)).apply { textAlign = Paint.Align.RIGHT }
        cv.drawText(d.temperature, w - pad, pad + tempFont, tempPaint)
        val condPaint = shadow(text(tempFont * .42f, soft)).apply { textAlign = Paint.Align.RIGHT }
        cv.drawText(tr(d.description()), w - pad, pad + tempFont + tempFont * .62f, condPaint)
        // Wide widgets: the next hours along the bottom, like a ticker.
        val hours = d.hours.take(if (w / u > 300f) 5 else 4)
        if (w / u >= 240f && h / u >= 150f && hours.isNotEmpty()) {
            val stripH = (h * .17f).coerceIn(28f * u, 46f * u)
            paint.color = 0x99141A24.toInt()
            cv.drawRect(0f, h - stripH, w, h, paint)
            val col = (w - pad * 2) / hours.size
            val small = text(stripH * .3f, soft).apply { textAlign = Paint.Align.CENTER }
            val big = text(stripH * .36f, ink, bold = true).apply { textAlign = Paint.Align.CENTER }
            hours.forEachIndexed { i, hr ->
                val cx = pad + col * (i + .5f)
                cv.drawText(hr.time, cx, h - stripH * .55f, small)
                cv.drawText(hr.temperature, cx, h - stripH * .14f, big)
            }
        }
        return bmp
    }

    // ── 天氣警報 ─────────────────────────────────────────────────────────────

    private fun accent(e: WidgetEvent.Event?): Int = when {
        e == null -> 0xFF3FB68B.toInt()
        e.kind == WidgetEvent.Kind.EEW -> 0xFFE5484D.toInt()
        e.kind == WidgetEvent.Kind.QUAKE -> 0xFFF2B33D.toInt()
        e.title.contains("颱風") -> 0xFFE5484D.toInt()
        e.title.contains("低溫") || e.title.contains("寒") -> 0xFF3D8BEA.toInt()
        e.title.contains("強風") -> 0xFFF2B33D.toInt()
        else -> 0xFFF2994A.toInt()
    }

    fun alert(ctx: Context, c: Canvasing, d: OpticalWidgetData, atlas: WarningCountyAtlas?, county: String?, lat: Double, lon: Double, place: String, liveBuddy: Boolean = false): Bitmap {
        buddyAt = null
        val w = c.width.toFloat(); val h = c.height.toFloat(); val u = c.scale
        val bmp = Bitmap.createBitmap(c.width, c.height, Bitmap.Config.ARGB_8888)
        val cv = Canvas(bmp)
        rounded(cv, w, h, min(26f * u, min(w, h) * .16f))
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.color = 0xFF16191F.toInt(); cv.drawRect(0f, 0f, w, h, paint)
        val events = d.events
        val e = events.firstOrNull()
        val color = accent(e)
        val pad = 14f * u
        val compact = w / u < 200f || h / u < 120f
        var top = 0f
        // The coloured strip: what is in effect, until when, and how many more.
        if (e != null && !compact) {
            val stripH = (h * .15f).coerceIn(24f * u, 34f * u)
            paint.color = color; cv.drawRect(0f, 0f, w, stripH, paint)
            val sp = text(stripH * .5f, 0xFF1A1206.toInt(), bold = true)
            val more = if (events.size > 1) "+${events.size - 1}" else ""
            val right = text(stripH * .44f, 0xCC1A1206.toInt()).apply { textAlign = Paint.Align.RIGHT }
            val detail = tr(e.detail.substringBefore(" · 另有"))
            val rightText = listOf(detail, more).filter { it.isNotBlank() }.joinToString("  ")
            val rightW = right.measureText(rightText)
            cv.line(tr(e.title), pad, stripH * .68f, w - pad * 3 - rightW, sp)
            cv.drawText(rightText, w - pad, stripH * .66f, right)
            top = stripH
        }
        // Map of Taiwan on the right (or below when tall).
        val tall = h > w * 1.15f
        val mapRect = if (tall) RectF(w * .18f, h * .46f, w * .92f, h - pad * 1.6f)
            else RectF(w * (if (compact) .56f else .58f), top + pad * .5f, w - pad * .6f, h - pad * 1.8f)
        if (atlas != null && mapRect.width() > 20f && mapRect.height() > 20f) {
            val view = WarningMapViewport(androidx.compose.ui.geometry.Rect(mapRect.left, mapRect.top, mapRect.right, mapRect.bottom), 119.95, 21.85, 122.1, 25.35)
            val m = view.matrix()
            // One pixel of the map, in degrees (east–west degrees are the shorter on screen).
            val onePixel = (.8 / view.scale).toFloat()
            val own = county?.replace('台', '臺')
            val wholeIsland = e?.title?.contains("颱風") == true || e?.kind == WidgetEvent.Kind.EEW
            // Your county last, so a neighbour that surrounds it (新北市 around 臺北市) never covers it.
            atlas.counties.filter { it.name !in setOf("金門縣", "連江縣") }.sortedBy { it.name.replace('台', '臺') == own }.forEach { shape ->
                // The county outlines are survey-grade; a widget map is a few hundred pixels wide, so
                // points closer than about a pixel are skipped and islets smaller than one are left out.
                val path = Path()
                shape.rings.forEach { r ->
                    var minX = r[0]; var maxX = r[0]; var minY = r[1]; var maxY = r[1]
                    var j = 2; while (j < r.size) { minX = min(minX, r[j]); maxX = max(maxX, r[j]); minY = min(minY, r[j + 1]); maxY = max(maxY, r[j + 1]); j += 2 }
                    if (maxX - minX < onePixel && maxY - minY < onePixel) return@forEach
                    path.moveTo(r[0], r[1]); var lx = r[0]; var ly = r[1]
                    var i = 2
                    while (i < r.size) {
                        if (abs(r[i] - lx) + abs(r[i + 1] - ly) >= onePixel || i == r.size - 2) { path.lineTo(r[i], r[i + 1]); lx = r[i]; ly = r[i + 1] }
                        i += 2
                    }
                    path.close()
                }
                path.transform(m)
                val name = shape.name.replace('台', '臺')
                val lit = name == own || (wholeIsland && e != null)
                paint.style = Paint.Style.FILL
                paint.color = when {
                    lit && name == own -> color
                    lit -> (color and 0x00FFFFFF) or 0xB0000000.toInt()
                    else -> 0xFF39404B.toInt()
                }
                cv.drawPath(path, paint)
                paint.style = Paint.Style.STROKE; paint.strokeWidth = .6f * u; paint.color = 0x55161A20
                cv.drawPath(path, paint)
            }
            paint.style = Paint.Style.FILL
            // The Q buddy keeps watch from the strait, north-west of the island (open sea on the map).
            if (liveBuddy) {
                val side = min(mapRect.width(), mapRect.height()) * .34f
                val sea = view.project(120.05, 24.9)
                if (side >= 30f * u) buddyAt = RectF(sea.x - side * .55f, sea.y - side * .5f, sea.x + side * .45f, sea.y + side * .5f)
                    .apply { offset(max(0f, mapRect.left - left - side * .1f), max(0f, mapRect.top - top)) }
            }
            if (lat.isFinite() && lon.isFinite() && lat in 21.5..25.6 && lon in 119.3..122.3) {
                val p = view.project(lon, lat)
                paint.color = 0xFFFFFFFF.toInt(); cv.drawCircle(p.x, p.y, 6.5f * u, paint)
                paint.color = 0xFF2F7CF6.toInt(); cv.drawCircle(p.x, p.y, 4.8f * u, paint)
            }
        }
        // Words on the left.
        val textW = (if (tall) w else mapRect.left) - pad * 1.4f
        val headFont = (min(w, h) * .12f).coerceIn(15f * u, 46f * u)
        var y = top + pad + headFont
        val ink = 0xFFF5F6F8.toInt(); val soft = 0xFFA9B0BB.toInt()
        if (e != null) {
            val head = text(headFont, ink, bold = true)
            val headline = when (e.kind) {
                WidgetEvent.Kind.EEW -> tr("地震速報")
                WidgetEvent.Kind.QUAKE -> tr("最新地震")
                else -> tr(e.title)
            }
            // The headline shrinks until it fits on one line (two at most), never one letter per line.
            var hf = headFont
            while (hf > 12f * u && wrap(headline, head.apply { textSize = hf }, textW, 3).size > 1 && head.measureText(headline) > textW) hf *= .9f
            wrap(headline, head, textW, 2).forEach { cv.drawText(it, pad, y - headFont + hf, head); y += hf * 1.18f }
            y += hf - headFont
            val sub = text(headFont * .52f, soft)
            val detail = tr(if (e.kind == WidgetEvent.Kind.WARNING) e.detail else e.title + " · " + e.detail)
            wrap(detail, sub, textW, 2).forEach { cv.drawText(it, pad, y, sub); y += headFont * .7f }
            if (!compact && events.size > 1) {
                y += headFont * .2f
                val item = text(headFont * .5f, ink, medium = true)
                events.drop(1).take(3).forEach { other ->
                    if (y + headFont * .5f > h - pad * 2.2f) return@forEach
                    paint.color = accent(other); cv.drawCircle(pad + 4f * u, y - headFont * .17f, 4f * u, paint)
                    cv.line(tr(other.title), pad + 14f * u, y, textW - 14f * u, item); y += headFont * .72f
                }
            }
        } else {
            val head = text(headFont * .9f, ink, bold = true)
            wrap(tr("目前沒有警特報"), head, textW, 2).forEach { cv.drawText(it, pad, y, head); y += headFont * 1.1f }
            val sub = text(headFont * .52f, soft)
            listOf("${d.temperature} · ${tr(d.description())}", tr("降雨") + " " + d.rain).forEach {
                if (y < h - pad * 2.2f) { cv.line(it, pad, y, textW, sub); y += headFont * .72f }
            }
            paint.color = color; cv.drawCircle(w - pad, pad, 4f * u, paint)
        }
        // The next hours' chance of rain as small bars, like a radar strip, when there is room.
        val hours = d.hours.take(6).mapNotNull { hr -> hr.rain.removeSuffix("%").toIntOrNull()?.let { hr.time to it } }
        val barsH = (headFont * 1.1f).coerceAtLeast(18f * u)
        val barsTop = h - pad * 2.2f - barsH - headFont * .95f
        if (!compact && hours.size >= 3 && barsTop > y + headFont * .3f && textW > 90f * u) {
            val cap = text((headFont * .4f).coerceAtLeast(10f * u), soft)
            val capText = tr("接下來幾小時的降雨機率")
            // The caption stays beside the map: it shrinks to fit the text column, never runs over the island.
            while (cap.textSize > 9f * u && cap.measureText(capText) > textW) cap.textSize *= .92f
            cv.line(capText, pad, barsTop - headFont * .2f, textW, cap)
            val gap = 4f * u; val bw = ((textW - gap * (hours.size - 1)) / hours.size).coerceAtMost(30f * u)
            hours.forEachIndexed { i, (_, p) ->
                val x = pad + i * (bw + gap)
                paint.color = 0x22FFFFFF; cv.drawRoundRect(RectF(x, barsTop, x + bw, barsTop + barsH), 3f * u, 3f * u, paint)
                val fill = barsH * (p.coerceIn(5, 100) / 100f)
                paint.color = when { p >= 70 -> 0xFF3D8BEA.toInt(); p >= 40 -> 0xFFF2C94C.toInt(); else -> 0xFF4CC38A.toInt() }
                cv.drawRoundRect(RectF(x, barsTop + barsH - fill, x + bw, barsTop + barsH), 3f * u, 3f * u, paint)
            }
            val ticks = text((headFont * .36f).coerceAtLeast(9f * u), soft).apply { textAlign = Paint.Align.LEFT }
            cv.drawText(hours.first().first, pad, barsTop + barsH + headFont * .45f, ticks)
            ticks.textAlign = Paint.Align.RIGHT
            cv.drawText(hours.last().first, pad + hours.size * (bw + gap) - gap, barsTop + barsH + headFont * .45f, ticks)
        }
        // Footer: where and when.
        val foot = text((headFont * .42f).coerceAtLeast(10f * u), soft)
        val at = if (d.stamp > 0) DateTimeFormatter.ofPattern("HH:mm").format(Instant.ofEpochMilli(d.stamp).atZone(ZoneId.systemDefault())) else "—"
        cv.line("➤ ${tr(place)} · ${tr("更新 $at")}", pad, h - pad * .9f, w - pad * 2, foot)
        return bmp
    }
}

private fun androidx.compose.ui.graphics.ImageBitmap.asAndroid(): Bitmap = asAndroidBitmap()


/** Widget motion: the app setting, reduce motion, battery saver and the system animator scale. */
internal fun widgetMotion(context: Context): Boolean {
    val prefs = context.getSharedPreferences("thinn_settings", Context.MODE_PRIVATE)
    val power = context.getSystemService(Context.POWER_SERVICE) as android.os.PowerManager
    return prefs.getBoolean("widget_motion_enabled", true) && !prefs.getBoolean("reduce_motion", false) && !power.isPowerSaveMode &&
        runCatching { android.provider.Settings.Global.getFloat(context.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f }.getOrDefault(true)
}

/**
 * Puts the live Q buddy (floating, blinking, rain at its feet, a pat makes it hop) over a picture
 * widget at [at] (pixels of a bitmap drawn at [pxPerDp]). Tapping the buddy is a pat; the rest of
 * the widget still opens the app.
 */
internal fun RemoteViews.placeBuddy(context: Context, d: OpticalWidgetData, at: RectF?, pxPerDp: Float) {
    removeAllViews(R.id.picture_buddy)
    if (at == null || !WidgetStyle.read(context).buddy) { setViewVisibility(R.id.picture_buddy, android.view.View.GONE); return }
    val unit = TypedValue.COMPLEX_UNIT_DIP
    val side = at.width() / pxPerDp
    setViewVisibility(R.id.picture_buddy, android.view.View.VISIBLE)
    setViewLayoutWidth(R.id.picture_buddy, side, unit); setViewLayoutHeight(R.id.picture_buddy, at.height() / pxPerDp, unit)
    setViewLayoutMargin(R.id.picture_buddy, RemoteViews.MARGIN_LEFT, at.left / pxPerDp, unit)
    setViewLayoutMargin(R.id.picture_buddy, RemoteViews.MARGIN_TOP, at.top / pxPerDp, unit)
    val seed = (d.stamp xor (d.stamp ushr 32)).toInt()
    addView(R.id.picture_buddy, buddyRemote(context, d, widgetMotion(context), seed, side))
}

/** Where the widgets are pointed: (lat, lon), county and the place name shown in the footer. */
internal data class WidgetPlace(val lat: Double, val lon: Double, val county: String?, val name: String)

internal fun widgetPlace(ctx: Context): WidgetPlace {
    val p = ctx.getSharedPreferences("weather_cache", Context.MODE_PRIVATE)
    val lat = if (p.contains("widget_target_lat")) Double.fromBits(p.getLong("widget_target_lat", 0L)) else Double.NaN
    val lon = if (p.contains("widget_target_lon")) Double.fromBits(p.getLong("widget_target_lon", 0L)) else Double.NaN
    val county = p.getString("widget_county", null)?.takeIf { it.isNotBlank() }
    val locality = p.getString("widget_locality", null)?.takeIf { it.isNotBlank() }
    val city = p.getString("widget_city", "") ?: ""
    return WidgetPlace(lat, lon, county, locality ?: io.atmos.weather.location.LocationLabels.microcity(city).ifBlank { city })
}

/** 城市地標與時間 */
class ThinnCityWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact
    override val stateDefinition = PreferencesGlanceStateDefinition
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val revision0 = runCatching { getAppWidgetState<Preferences>(context, PreferencesGlanceStateDefinition, id)[WidgetSync.VIEW_REVISION] }.getOrNull() ?: 0L
        val data0 = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { OpticalWidgetData.read(context) }
        WidgetPictures.prepare(context, id) { size -> cityJob(context, data0, size.width.value, size.height.value, revision0) }
        provideContent {
            val revision = currentState<Preferences>()[WidgetSync.VIEW_REVISION] ?: 0L
            val size = LocalSize.current
            val data = remember(revision, size) { if (revision == revision0) data0 else OpticalWidgetData.read(context) }
            CityContent(context, data, size.width.value, size.height.value, revision)
        }
    }
}

/** The city widget's launcher views (picture plus the launcher's own clock, date and city), also used by tests. */
internal fun cityRemote(context: Context, d: OpticalWidgetData, wDp: Float, hDp: Float): RemoteViews =
    cityRemote(context, d, wDp, hDp, cityPicture(context, d, wDp, hDp))

/** The city picture alone (the slow part), so it can be drawn off the main thread. */
internal fun cityPicture(context: Context, d: OpticalWidgetData, wDp: Float, hDp: Float): Pair<Bitmap, RectF?> {
    val cs = WidgetCustom.read(context)
    val c = PictureWidgets.canvasing(wDp, hDp, context.resources.displayMetrics.density)
    val place = widgetPlace(context)
    val f = cityFonts(wDp, hDp, cs)
    val bitmap = PictureWidgets.city(context, c, d, place.lat, place.lon, f.textBottomDp * c.scale, liveBuddy = WidgetStyle.read(context).buddy,
        textRight = f.textRightDp * c.scale)
    return bitmap to PictureWidgets.buddyAt
}

private class CityFonts(val clock: Float, val date: Float, val city: Float, val pad: Float, val textBottomDp: Float, val textRightDp: Float)

private fun cityFonts(wDp: Float, hDp: Float, cs: WidgetCustom.Settings): CityFonts {
    // The clock leads: about a quarter of the short side.
    val clockFont = (min(wDp, hDp) * .26f * cs.clockScale).coerceIn(30f, 110f)
    val dateFont = (clockFont * .3f).coerceIn(11f, 18f)
    val padDp = 14f
    val cityFont = (min(wDp, hDp) * .085f).coerceIn(12f, 20f)
    // Generous line heights (CJK fonts run about 1.45× their size), so nothing is placed under the words.
    val textBottomDp = padDp * .8f + clockFont * 1.2f + (if (cs.showDate) dateFont * 1.5f else 0f) + cityFont * 1.5f
    val textRightDp = padDp + maxOf(clockFont * 2.7f, dateFont * 7.5f, cityFont * 6f)
    return CityFonts(clockFont, dateFont, cityFont, padDp, textBottomDp, textRightDp)
}

internal fun cityRemote(context: Context, d: OpticalWidgetData, wDp: Float, hDp: Float, picture: Pair<Bitmap, RectF?>): RemoteViews {
    val cs = WidgetCustom.read(context)
    val c = PictureWidgets.canvasing(wDp, hDp, context.resources.displayMetrics.density)
    val f = cityFonts(wDp, hDp, cs)
    val clockFont = f.clock; val dateFont = f.date; val cityFont = f.city; val padDp = f.pad
    val (bitmap, buddyAt) = picture
    return RemoteViews(context.packageName, R.layout.widget_city_clock).apply {
            setImageViewBitmap(R.id.city_bg, bitmap)
            setContentDescription(R.id.city_bg, io.atmos.weather.ui.tr("${d.city} · ${d.temperature} · ${d.description()}"))
            setTextViewTextSize(R.id.city_time, TypedValue.COMPLEX_UNIT_DIP, clockFont)
            setTextViewTextSize(R.id.city_date, TypedValue.COMPLEX_UNIT_DIP, dateFont)
            val locale = io.atmos.weather.ui.I18n.locale
            val datePattern = DateFormat.getBestDateTimePattern(locale, "MMMdEEE")
            setCharSequence(R.id.city_date, "setFormat12Hour", datePattern)
            setCharSequence(R.id.city_date, "setFormat24Hour", datePattern)
            when (cs.clock) {
                WidgetCustom.Clock.H12 -> { setCharSequence(R.id.city_time, "setFormat12Hour", "h:mm"); setCharSequence(R.id.city_time, "setFormat24Hour", "h:mm") }
                WidgetCustom.Clock.H24 -> { setCharSequence(R.id.city_time, "setFormat12Hour", "HH:mm"); setCharSequence(R.id.city_time, "setFormat24Hour", "HH:mm") }
                WidgetCustom.Clock.SYSTEM -> {}
            }
            setViewVisibility(R.id.city_date, if (cs.showDate) android.view.View.VISIBLE else android.view.View.GONE)
            setTextViewText(R.id.city_name, io.atmos.weather.ui.tr(io.atmos.weather.location.LocationLabels.microcity(d.city).ifBlank { d.city }))
            setTextViewTextSize(R.id.city_name, TypedValue.COMPLEX_UNIT_DIP, cityFont)
            val unit = TypedValue.COMPLEX_UNIT_DIP
            setViewLayoutMargin(R.id.city_clock_box, RemoteViews.MARGIN_LEFT, padDp, unit)
            setViewLayoutMargin(R.id.city_clock_box, RemoteViews.MARGIN_TOP, padDp * .8f, unit)
            placeBuddy(context, d, buddyAt, c.scale)
        }

}

@Composable private fun CityContent(context: Context, d: OpticalWidgetData, wDp: Float, hDp: Float, revision: Long) {
    val cs = WidgetCustom.read(context)
    val reacting = BuddyMood.reaction(context) != null
    val picture = rememberWidgetPicture(cityJob(context, d, wDp, hDp, revision))
    val remote = remember(picture, revision, wDp, hDp, I18n_rev(), reacting, cs) { cityRemote(context, d, wDp, hDp, picture) }

    val open = WidgetCustom.tapIntent(context, cs)
    Box(GlanceModifier.fillMaxSize().cornerRadius(WidgetCustom.cornerDp(cs, wDp, hDp).dp).clickable(actionStartActivity(open))) {
        AndroidRemoteViews(remote, GlanceModifier.fillMaxSize())
    }
}

/** 天氣警報 */
class ThinnAlertWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact
    override val stateDefinition = PreferencesGlanceStateDefinition
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val atlas = runCatching { WarningCountyAtlas.load(context) }.getOrNull()
        val revision0 = runCatching { getAppWidgetState<Preferences>(context, PreferencesGlanceStateDefinition, id)[WidgetSync.VIEW_REVISION] }.getOrNull() ?: 0L
        val data0 = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { OpticalWidgetData.read(context) }
        WidgetPictures.prepare(context, id) { size -> alertJob(context, atlas, data0, revision0, size) }
        provideContent {
            val revision = currentState<Preferences>()[WidgetSync.VIEW_REVISION] ?: 0L
            val size = LocalSize.current
            val data = remember(revision, size) { if (revision == revision0) data0 else OpticalWidgetData.read(context) }
            val density = context.resources.displayMetrics.density
            val c = PictureWidgets.canvasing(size.width.value, size.height.value, density)
            val (bitmap, buddyAt) = rememberWidgetPicture(alertJob(context, atlas, data, revision, size))
            val reacting = BuddyMood.reaction(context) != null
            val remote = remember(bitmap, reacting, buddyAt) {
                RemoteViews(context.packageName, R.layout.widget_picture).apply {
                    setImageViewBitmap(R.id.picture_bg, bitmap)
                    placeBuddy(context, data, buddyAt, c.scale)
                    val e = data.event
                    setContentDescription(R.id.picture_bg, io.atmos.weather.ui.tr(if (e != null) "${e.title} · ${e.detail}" else "目前沒有警特報"))
                }
            }
            val open = Intent(context, MainActivity::class.java).apply {
                if (data.event?.kind == WidgetEvent.Kind.EEW || data.event?.kind == WidgetEvent.Kind.QUAKE) putExtra("open_earthquake_center", true)
            }
            Box(GlanceModifier.fillMaxSize().cornerRadius(minOf(26f, size.width.value * .16f, size.height.value * .16f).dp).clickable(actionStartActivity(open))) {
                AndroidRemoteViews(remote, GlanceModifier.fillMaxSize())
            }
        }
    }
}

/** The city picture: drawn off the main thread (see [WidgetPictures]); the key lists everything it shows. */
private fun cityJob(context: Context, d: OpticalWidgetData, wDp: Float, hDp: Float, revision: Long): WidgetPictures.Job<Pair<Bitmap, RectF?>> {
    val key = listOf("city", revision, wDp, hDp, I18n_rev(), WidgetCustom.read(context), widgetPlace(context), WidgetStyle.read(context).buddy,
        context.resources.displayMetrics.density)
    return WidgetPictures.Job(key) { cityPicture(context, d, wDp, hDp) }
}

/** The warnings picture: drawn off the main thread (see [WidgetPictures]); the key lists everything it shows. */
private fun alertJob(context: Context, atlas: WarningCountyAtlas?, data: OpticalWidgetData, revision: Long, size: androidx.compose.ui.unit.DpSize): WidgetPictures.Job<Pair<Bitmap, RectF?>> {
    val c = PictureWidgets.canvasing(size.width.value, size.height.value, context.resources.displayMetrics.density)
    val place = widgetPlace(context)
    val buddy = WidgetStyle.read(context).buddy
    return WidgetPictures.Job(listOf("alert", revision, c, I18n_rev(), place, buddy, atlas != null)) {
        PictureWidgets.alert(context, c, data, atlas, place.county, place.lat, place.lon, place.name, liveBuddy = buddy) to PictureWidgets.buddyAt
    }
}

private fun I18n_rev(): String = io.atmos.weather.ui.I18n.current.code

class ThinnCityWidgetReceiver : SyncedWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = ThinnCityWidget() }
class ThinnAlertWidgetReceiver : SyncedWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = ThinnAlertWidget() }

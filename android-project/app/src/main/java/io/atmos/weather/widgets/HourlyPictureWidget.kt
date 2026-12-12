package io.atmos.weather.widgets

import io.atmos.weather.ui.locale

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.format.DateFormat
import android.widget.RemoteViews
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
import androidx.glance.appwidget.provideContent
import androidx.glance.currentState
import androidx.glance.layout.Box
import androidx.glance.layout.fillMaxSize
import androidx.glance.state.PreferencesGlanceStateDefinition
import io.atmos.weather.MainActivity
import io.atmos.weather.R

import io.atmos.weather.ui.tr
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * 逐時天氣: thinn-khì's own take on the "now and the next hours" widget.
 *
 * Not a grid of identical cells: the sky behind it is the sky outside (colour by weather and day or
 * night), the hero is the temperature with what it feels like, and the hours are one glass shelf with
 * a smooth temperature curve running through them, each point labelled, a weather glyph under it and
 * the chance of rain as a little filled drop gauge. Small sizes keep the hero and humidity / rain.
 */
internal object HourlyPicture {
    private fun paint(size: Float, color: Int, bold: Boolean = false) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = size; this.color = color
        typeface = if (bold) Typeface.create("sans-serif", Typeface.BOLD) else Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }

    private fun Canvas.fit(s: String, x: Float, y: Float, width: Float, p: Paint, align: Paint.Align = Paint.Align.LEFT) {
        if (width <= 0f) return
        var shown = s
        if (p.measureText(shown) > width) {
            while (shown.isNotEmpty() && p.measureText("$shown…") > width) shown = shown.dropLast(1)
            shown = "$shown…"
        }
        p.textAlign = align
        drawText(shown, x, y, p)
        p.textAlign = Paint.Align.LEFT
    }

    private fun degrees(s: String) = s.filter { it.isDigit() || it == '-' }.toIntOrNull()

    /** "上午 11:00" style in the app's language. */
    fun clock(stamp: Long, zone: ZoneId): String {
        if (stamp <= 0) return tr("待同步")
        val locale = io.atmos.weather.ui.I18n.locale
        return Instant.ofEpochMilli(stamp).atZone(zone).format(DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "hmm"), locale))
    }

    /** [liveBuddy]: leave the hero spot empty for the animated Q buddy, reported in [PictureWidgets.buddyAt]. */
    fun render(c: PictureWidgets.Canvasing, d: OpticalWidgetData, feels: Int?, updated: String, liveBuddy: Boolean = false,
               cs: WidgetCustom.Settings = WidgetCustom.Settings()): Bitmap {
        PictureWidgets.buddyAt = null
        val buddy = liveBuddy && WeatherBuddyArt.kind(d.condition, d.day) != WeatherBuddyArt.Kind.UNKNOWN
        val w = c.width.toFloat(); val h = c.height.toFloat(); val u = c.scale
        val bmp = Bitmap.createBitmap(c.width, c.height, Bitmap.Config.ARGB_8888)
        val cv = Canvas(bmp)
        val r = WidgetCustom.cornerDp(cs, w / u, h / u) * u
        cv.clipPath(Path().apply { addRoundRect(RectF(0f, 0f, w, h), r, r, Path.Direction.CW) })
        // The sky outside, darkened at the bottom so white text always reads.
        val sky = WidgetCustom.backdrop(cs, PictureWidgets.sky(d.condition, d.day), cs.accent.end)
        if (cs.backdrop != WidgetCustom.Backdrop.CLEAR) {
            cv.drawRect(0f, 0f, w, h, Paint().apply { shader = LinearGradient(0f, 0f, w * .35f, h, sky, null, Shader.TileMode.CLAMP) })
            if (!WidgetCustom.darkInk(cs)) cv.drawRect(0f, 0f, w, h, Paint().apply { shader = LinearGradient(0f, h * .25f, 0f, h, 0x00000000, 0x59000000, Shader.TileMode.CLAMP) })
        }
        if (cs.dim > 0f) cv.drawColor(((cs.dim * 255).toInt().coerceIn(0, 255) shl 24))
        val pad = (if (min(w, h) / u < 190f) 12f else 15f) * u
        val ink = WidgetCustom.darkInk(cs)
        val white = if (ink) 0xFF1C2430.toInt() else 0xFFFFFFFF.toInt(); val soft = if (ink) 0xD91C2430.toInt() else 0xD9FFFFFF.toInt()
        val faint = if (ink) 0xA61C2430.toInt() else 0xA6FFFFFF.toInt()
        val shadow = cs.shadow && !ink
        fun Paint.lift(): Paint { if (shadow) setShadowLayer(3f * u, 0f, 1f * u, 0x55000000); return this }
        val wDp = w / u; val hDp = h / u
        val compact = hDp < 165f || wDp < 200f

        // Header: place and when it was updated.
        val title = paint(min(17f * u, h * .1f), white, bold = true)
        val small = paint(min(13.5f * u, h * .085f), faint)
        val updW = small.measureText(updated)
        val top = pad + title.textSize * .9f
        val showUpd = cs.showUpdated && (!compact || wDp >= 150f)
        if (showUpd) cv.fit(updated, w - pad, top, updW + 2, small, Paint.Align.RIGHT)
        if (cs.showCity) cv.fit(d.city, pad, top, w - pad * 2 - (if (showUpd) updW + 8 * u else 0f), title.lift())

        val glyphSize: Float
        if (compact) {
            // Small: glyph top right under the time, the temperature large at the bottom, then humidity and rain.
            glyphSize = min(h * .34f, w * .36f) * (if (buddy) cs.buddySize.scale else 1f)
            val spot = if (cs.buddySide == WidgetCustom.Side.LEFT && buddy) RectF(pad, top + 4 * u, pad + glyphSize, top + 4 * u + glyphSize)
                else RectF(w - pad - glyphSize, top + 4 * u, w - pad, top + 4 * u + glyphSize)
            if (buddy) PictureWidgets.buddyAt = RectF(spot).apply { inset(-glyphSize * .08f, -glyphSize * .08f) }
            else cv.drawBitmap(WidgetWeatherArt.render(d.condition, d.day, glyphSize.roundToInt(), 0), null, spot, null)
            val label = paint(min(13.5f * u, h * .08f), soft)
            if (cs.showCondition) cv.fit(tr(d.description()), spot.centerX(), top + glyphSize + 4 * u + label.textSize, glyphSize + pad, label, Paint.Align.CENTER)
            val metaY = h - pad
            val meta = paint(min(14f * u, h * .085f), soft)
            val hero = paint(min(h * .34f, w * .3f), white, bold = true).apply { typeface = WidgetCustom.typeface(cs, true) }.lift()
            cv.fit(d.temperature, pad - 2 * u, metaY - meta.textSize * 1.5f, w - pad * 2, hero)
            // Tall and narrow: the next hours as a short list in the middle.
            if (hDp >= 260f && d.hours.isNotEmpty()) {
                val rowsTop = top + glyphSize + 4 * u + label.textSize + 14 * u
                val rowsBottom = metaY - meta.textSize * 1.5f - hero.textSize - 8 * u
                val rowP = paint(min(14f * u, w * .08f), white); val rowSoft = paint(min(13f * u, w * .075f), faint)
                val rowH = max(rowP.textSize * 1.9f, 22f * u)
                val n = ((rowsBottom - rowsTop) / rowH).toInt().coerceIn(0, d.hours.size)
                d.hours.take(n).forEachIndexed { i, hr ->
                    val y = rowsTop + rowH * i + rowH * .65f
                    cv.fit(if (i == 0) tr("現在") else hr.time, pad, y, w * .4f, rowSoft)
                    val gs = rowH * .8f
                    val gl = WidgetWeatherArt.render(WidgetWeatherArt.condition(hr.code), hr.day, gs.roundToInt(), 0)
                    cv.drawBitmap(gl, null, RectF(w * .5f - gs / 2, y - gs * .72f, w * .5f + gs / 2, y + gs * .28f), null)
                    cv.fit(hr.temperature, w - pad, y, w * .3f, rowP, Paint.Align.RIGHT)
                }
            }
            val line = cs.note.takeIf { it.isNotBlank() } ?: listOfNotNull(d.humidity.takeIf { it != "—" }?.let { tr("濕度") + " " + it },
                d.rain.takeIf { it != "—" && cs.showRain }?.let { tr("降雨") + " " + it }).joinToString("   ")
            cv.fit(line, pad, metaY, w - pad * 2, meta)
            return bmp
        }

        // Hero: the temperature, what it feels like and the sky in words, the glyph on the right.
        val heroTop = top + 6 * u
        val shelfH = min(h * (if (hDp < 200f) .5f else .56f), 190f * u)
        val heroH = (h - pad - shelfH - heroTop - 6 * u).coerceAtLeast(28f * u)
        val hero = paint(min(heroH * .95f, w * .2f), white, bold = true).apply { typeface = WidgetCustom.typeface(cs, true) }.lift()
        val heroBase = heroTop + hero.textSize * .92f
        cv.drawText(d.temperature, pad - 2 * u, heroBase, hero)
        val heroW = hero.measureText(d.temperature)
        val sub = paint(min(14.5f * u, hero.textSize * .36f), soft)
        // The buddy needs a little more room than a glyph to float and hop.
        glyphSize = min(heroH * (if (buddy) 1.25f * cs.buddySize.scale else 1.05f), w * .26f)
        val label = paint(min(16f * u, heroH * .34f), white)
        val labelText = if (cs.showCondition) tr(d.description()) else ""
        val labelW = if (labelText.isEmpty()) 0f else min(label.measureText(labelText), w * .26f)
        val gx = w - pad - labelW - 6 * u - glyphSize
        // 體感 sits beside the temperature only when it fits whole; a clipped "體…" is never drawn.
        feels?.takeIf { cs.showFeels }?.let { val x = pad + heroW + 8 * u; val t = tr("體感") + " ${io.atmos.weather.ui.Temp.of(it)}°"
            if (sub.measureText(t) <= gx - x - 6 * u) cv.fit(t, x, heroBase, gx - x - 6 * u, sub) }
        if (cs.note.isNotBlank()) cv.fit(cs.note, pad, heroBase + sub.textSize * 1.3f, gx - pad - 6 * u, sub)
        val spot = RectF(gx, heroTop + (heroH - glyphSize) / 2, gx + glyphSize, heroTop + (heroH + glyphSize) / 2)
        if (buddy) PictureWidgets.buddyAt = spot
        else cv.drawBitmap(WidgetWeatherArt.render(d.condition, d.day, glyphSize.roundToInt(), 0), null, spot, null)
        cv.fit(labelText, w - pad - labelW, heroTop + heroH / 2 + label.textSize * .36f, labelW + 1, label)

        // The glass shelf with the hours.
        val shelf = RectF(pad * .7f, h - pad * .7f - shelfH, w - pad * .7f, h - pad * .7f)
        cv.drawRoundRect(shelf, 18f * u, 18f * u, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x24FFFFFF })
        cv.drawRoundRect(shelf, 18f * u, 18f * u, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1f * u; color = 0x33FFFFFF })
        val hours = d.hours.take(min(cs.hours, if (wDp > 420) 8 else if (wDp > 300) 6 else 5))
        if (hours.isEmpty()) {
            val p = paint(14f * u, soft)
            cv.fit(tr("開啟 App 同步逐時預報"), shelf.centerX(), shelf.centerY(), shelf.width() - 20 * u, p, Paint.Align.CENTER)
            return bmp
        }
        val col = shelf.width() / hours.size
        val timeP = paint(min(12.5f * u, shelfH * .1f), faint)
        val tempP = paint(min(15f * u, shelfH * .12f), white, bold = true)
        val rainP = paint(min(11.5f * u, shelfH * .09f), 0xFFBFE3FF.toInt())
        val timeY = shelf.top + 10 * u + timeP.textSize
        val curveTop = timeY + 6 * u + tempP.textSize + 4 * u
        val glyph = min(col * .5f, shelfH * .24f)
        val rainY = shelf.bottom - 9 * u
        val glyphTop = rainY - rainP.textSize - 5 * u - glyph
        val curveBottom = glyphTop - 6 * u
        val temps = hours.map { degrees(it.temperature) }
        val lo = temps.filterNotNull().minOrNull() ?: 0; val hi = temps.filterNotNull().maxOrNull() ?: 0
        fun yOf(t: Int) = if (hi == lo) (curveTop + curveBottom) / 2 else curveBottom - (t - lo).toFloat() / (hi - lo) * (curveBottom - curveTop)
        val pts = hours.indices.mapNotNull { i -> temps[i]?.let { shelf.left + col * (i + .5f) to yOf(it) } }
        if (pts.size >= 2 && cs.showCurve) {
            // A smooth curve (Catmull–Rom as cubic Béziers) with a soft fill under it.
            val path = Path().apply { moveTo(pts[0].first, pts[0].second) }
            for (i in 0 until pts.size - 1) {
                val p0 = pts[max(i - 1, 0)]; val p1 = pts[i]; val p2 = pts[i + 1]; val p3 = pts[min(i + 2, pts.size - 1)]
                path.cubicTo(p1.first + (p2.first - p0.first) / 6, p1.second + (p2.second - p0.second) / 6,
                    p2.first - (p3.first - p1.first) / 6, p2.second - (p3.second - p1.second) / 6, p2.first, p2.second)
            }
            val fill = Path(path).apply { lineTo(pts.last().first, curveBottom + 4 * u); lineTo(pts[0].first, curveBottom + 4 * u); close() }
            cv.drawPath(fill, Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = LinearGradient(0f, curveTop, 0f, curveBottom + 4 * u,
                (cs.accent.start and 0x00FFFFFF) or 0x55000000, cs.accent.start and 0x00FFFFFF, Shader.TileMode.CLAMP) })
            cv.drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE; strokeWidth = 2.4f * u; strokeCap = Paint.Cap.ROUND
                shader = LinearGradient(shelf.left, 0f, shelf.right, 0f, cs.accent.start, cs.accent.end, Shader.TileMode.CLAMP)
            })
        }
        hours.forEachIndexed { i, hr ->
            val cx = shelf.left + col * (i + .5f)
            cv.fit(if (i == 0) tr("現在") else hr.time, cx, timeY, col - 4 * u, timeP, Paint.Align.CENTER)
            temps[i]?.let { t ->
                val y = yOf(t)
                cv.drawCircle(cx, y, 3.6f * u, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = white })
                cv.fit(hr.temperature, cx, y - 7 * u, col, tempP, Paint.Align.CENTER)
            }
            if (cs.showGlyphs) {
                val gl = WidgetWeatherArt.render(WidgetWeatherArt.condition(hr.code), hr.day, glyph.roundToInt(), 0)
                cv.drawBitmap(gl, null, RectF(cx - glyph / 2, glyphTop, cx + glyph / 2, glyphTop + glyph), null)
            }
            if (!cs.showRain) return@forEachIndexed
            // Rain chance: a little drop that fills up, then the number.
            val pct = hr.rain.filter { it.isDigit() }.toIntOrNull()
            val dropR = rainP.textSize * .32f
            val text = hr.rain
            val tw = rainP.measureText(text)
            val dx = cx - (tw + dropR * 2 + 3 * u) / 2 + dropR
            val dy = rainY - rainP.textSize * .34f
            val drop = Path().apply {
                moveTo(dx, dy - dropR * 1.7f); cubicTo(dx + dropR * .4f, dy - dropR, dx + dropR, dy - dropR * .3f, dx + dropR, dy + dropR * .2f)
                arcTo(RectF(dx - dropR, dy - dropR * .8f, dx + dropR, dy + dropR * 1.2f), 0f, 180f)
                cubicTo(dx - dropR, dy - dropR * .3f, dx - dropR * .4f, dy - dropR, dx, dy - dropR * 1.7f); close()
            }
            cv.drawPath(drop, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1f * u; color = 0xFFBFE3FF.toInt() })
            if (pct != null && pct > 0) {
                cv.save(); cv.clipRect(dx - dropR, dy + dropR * 1.2f - (dropR * 2.9f) * pct / 100f, dx + dropR, dy + dropR * 1.2f)
                cv.drawPath(drop, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF7CC4FF.toInt() }); cv.restore()
            }
            cv.drawText(text, dx + dropR + 3 * u, rainY, rainP)
        }
        return bmp
    }
}

/** 逐時天氣 */
class ThinnHourlyWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact
    override val stateDefinition = PreferencesGlanceStateDefinition
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val revision0 = runCatching { androidx.glance.appwidget.state.getAppWidgetState<Preferences>(context, PreferencesGlanceStateDefinition, id)[WidgetSync.VIEW_REVISION] }.getOrNull() ?: 0L
        val data0 = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { OpticalWidgetData.read(context) }
        val locked0 = runCatching {
            val wid = androidx.glance.appwidget.GlanceAppWidgetManager(context).getAppWidgetId(id)
            android.appwidget.AppWidgetManager.getInstance(context).getAppWidgetOptions(wid)
                .getInt(android.appwidget.AppWidgetManager.OPTION_APPWIDGET_HOST_CATEGORY, 1) == android.appwidget.AppWidgetProviderInfo.WIDGET_CATEGORY_KEYGUARD
        }.getOrDefault(false)
        WidgetPictures.prepare(context, id) { size -> hourlyJob(context, data0, revision0, size, locked0) }
        provideContent {
            val revision = currentState<Preferences>()[WidgetSync.VIEW_REVISION] ?: 0L
            val size = LocalSize.current
            val data = remember(revision, size) { if (revision == revision0) data0 else OpticalWidgetData.read(context) }
            val density = context.resources.displayMetrics.density
            val c = PictureWidgets.canvasing(size.width.value, size.height.value, density)
            val reacting = BuddyMood.reaction(context) != null
            val cs = WidgetCustom.read(context)
            val locked = androidx.glance.appwidget.LocalAppWidgetOptions.current.getInt(android.appwidget.AppWidgetManager.OPTION_APPWIDGET_HOST_CATEGORY, 1) ==
                android.appwidget.AppWidgetProviderInfo.WIDGET_CATEGORY_KEYGUARD
            val (bitmap, buddyAt) = rememberWidgetPicture(hourlyJob(context, data, revision, size, locked))
            val remote = remember(bitmap, reacting, buddyAt) {
                RemoteViews(context.packageName, R.layout.widget_picture).apply {
                    setImageViewBitmap(R.id.picture_bg, bitmap)
                    placeBuddy(context, data, buddyAt, c.scale)
                    setContentDescription(R.id.picture_bg, tr("${data.city} · ${data.temperature} · ${data.description()}"))
                }
            }
            Box(GlanceModifier.fillMaxSize().cornerRadius(WidgetCustom.cornerDp(cs, size.width.value, size.height.value).dp)
                .clickable(actionStartActivity(WidgetCustom.tapIntent(context, cs)))) {
                AndroidRemoteViews(remote, GlanceModifier.fillMaxSize())
            }
        }
    }
}

/** The hourly picture: drawn off the main thread (see [WidgetPictures]); the key lists everything it shows. */
private fun hourlyJob(context: Context, data: OpticalWidgetData, revision: Long, size: androidx.compose.ui.unit.DpSize, locked: Boolean): WidgetPictures.Job<Pair<Bitmap, android.graphics.RectF?>> {
    val c = PictureWidgets.canvasing(size.width.value, size.height.value, context.resources.displayMetrics.density)
    val lang = io.atmos.weather.ui.I18n.current.code
    val cs = WidgetCustom.read(context)
    val buddy = WidgetStyle.read(context).buddy
    return WidgetPictures.Job(listOf("hourly", revision, c, lang, cs, locked, buddy)) {
        val shown = WidgetCustom.private(data, cs, locked)
        val p = context.getSharedPreferences("weather_cache", Context.MODE_PRIVATE)
        val feels = p.getInt("widget_feels", Int.MIN_VALUE).takeIf { it != Int.MIN_VALUE && data.temperature != "—" }
        val zone = runCatching { ZoneId.of(p.getString("widget_zone", null)) }.getOrDefault(ZoneId.systemDefault())
        HourlyPicture.render(c, shown, feels, HourlyPicture.clock(data.stamp, zone), liveBuddy = buddy, cs = cs) to PictureWidgets.buddyAt
    }
}

class ThinnHourlyWidgetReceiver : SyncedWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = ThinnHourlyWidget() }


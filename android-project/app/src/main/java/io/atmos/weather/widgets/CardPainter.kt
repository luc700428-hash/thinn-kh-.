package io.atmos.weather.widgets

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import io.atmos.weather.alerts.WarningCountyAtlas
import io.atmos.weather.alerts.WarningMapViewport
import io.atmos.weather.domain.model.WeatherCondition
import io.atmos.weather.ui.Temp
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

/** The eight widgets (r89). Each keeps its receiver; all are drawn by [CardPainter]. */
internal enum class CardKind { WEATHER, CLOCK, FORECAST, OUTING, CITY, ALERT, HOURLY, AIR }

/** What the cards show beyond [OpticalWidgetData]: raw numbers in °C for colours and ranges, and the air. */
internal data class CardData(val d: OpticalWidgetData, val tempC: Int?, val feelsC: Int?, val highC: Int?, val lowC: Int?,
    val aqi: Int?, val pm25: Double?, val o3: Double?, val rainPct: Int?, val uv: Double?, val place: WidgetPlace, val wbgt: Double? = null) {
    companion object {
        fun read(ctx: Context, d: OpticalWidgetData): CardData {
            val p = ctx.getSharedPreferences("weather_cache", Context.MODE_PRIVATE)
            val ok = d.temperature != "—"
            fun int(key: String, none: Int) = p.getInt(key, none).takeIf { ok && it != none }
            fun float(key: String) = p.getFloat(key, -1f).takeIf { ok && it >= 0f }?.toDouble()
            return CardData(d, int("widget_temp", Int.MIN_VALUE), int("widget_feels", Int.MIN_VALUE),
                if (ok && p.contains("widget_high")) p.getInt("widget_high", 0) else null, if (ok && p.contains("widget_low")) p.getInt("widget_low", 0) else null,
                int("widget_air", -1), float("widget_pm25"), float("widget_o3"), int("widget_rain", -1), float("widget_uv"),
                // 隱私: with the place hidden (WidgetCustom.private) no name, county, map dot or landmark gives it away.
                if (d.city == "目前位置") WidgetPlace(Double.NaN, Double.NaN, null, "目前位置") else widgetPlace(ctx), float("widget_wbgt"))
        }
    }
}

/** Where the launcher's live views go on a card (dp from the card's top-left). */
internal data class CardSpot(val x: Float, val y: Float, val w: Float, val h: Float, val font: Float = 0f, val color: Int = 0) {
    /** The same place on a card shown [f] times as large. */
    operator fun times(f: Float) = if (f == 1f) this else copy(x = x * f, y = y * f, w = w * f, h = h * f, font = font * f)
}

/** The choices of 小工具進階自訂 that the cards follow. */
internal data class CardOptions(val showCity: Boolean = true, val showCondition: Boolean = true, val showFeels: Boolean = true, val showRain: Boolean = true,
    val showGlyphs: Boolean = true, val showCurve: Boolean = true, val showUpdated: Boolean = true, val agenda: Boolean = true, val hours: Int = 6,
    val clockScale: Float = 1f, val buddyScale: Float = 1f, val curve: Pair<Int, Int>? = null, val note: String = "") {
    companion object {
        fun of(ctx: Context, c: WidgetCustom.Settings) = CardOptions(c.showCity, c.showCondition, c.showFeels, c.showRain, c.showGlyphs, c.showCurve,
            c.showUpdated && ctx.getSharedPreferences("thinn_settings", 0).getBoolean("widget_show_updated", true),
            ctx.getSharedPreferences("thinn_settings", 0).getBoolean("widget_show_agenda", true), c.hours.coerceIn(3, 8), c.clockScale.coerceIn(.8f, 1.5f),
            c.buddySize.scale, c.accent.start to c.accent.end, c.note)
    }
}

internal class CardPicture(val bitmap: Bitmap, val buddy: CardSpot?, val buddyKind: Q3Resources.Kind, val time: CardSpot?, val date: CardSpot?,
    val countdown: CardSpot?, val badge: CardSpot?, val shadow: Boolean, val description: String, val palette: Q3Resources.Palette,
    /** The card's background, apart from what stands on it: it may be stretched to any edge. Null: nothing behind the words. */
    val back: Bitmap? = null, val corner: Float = 0f,
    /** The card as it was painted, in dp: the live views are placed as shares of it. */
    val wide: Float = 0f, val high: Float = 0f)

/**
 * The place name that fits: the whole name if there is room, otherwise without the country, then
 * just the district (「台灣 · 嘉義市東區」 → 「嘉義市東區」 → 「東區」), rather than a name cut with 「…」.
 */
internal fun fitPlaceName(raw: String, county: String?, fits: (String) -> Boolean): String {
    val parts = raw.split(" · ", "·", "，", ", ").map { it.trim() }.filter { it.isNotBlank() }
    val countries = setOf("台灣", "臺灣", "Taiwan", "中華民國", tr("台灣"), tr("臺灣"))
    val local = parts.filter { it !in countries }
    val last = local.lastOrNull() ?: raw
    val district = when {
        county != null && last.startsWith(county) && last.length > county.length -> last.removePrefix(county).trim()
        else -> Regex("^.{2,3}[市縣](.+[區鄉鎮市])$").find(last)?.groupValues?.get(1)
    }
    val options = listOfNotNull(raw, local.joinToString(" · ").ifBlank { null }, last, district, county).distinct()
    return options.firstOrNull(fits) ?: options.minByOrNull { it.length } ?: raw
}

/** The Q character for the weather (and the air): a mask when the air is bad, sunglasses in the heat, a scarf in the cold. */
internal fun q3Kind(condition: WeatherCondition, day: Boolean, tempC: Int? = null, aqi: Int? = null): Q3Resources.Kind {
    val masked = aqi != null && aqi > 100
    return when (condition) {
        WeatherCondition.THUNDERSTORM, WeatherCondition.HAIL -> Q3Resources.Kind.STORM
        WeatherCondition.RAIN, WeatherCondition.FREEZING_RAIN -> Q3Resources.Kind.RAIN
        WeatherCondition.SNOW, WeatherCondition.SLEET -> Q3Resources.Kind.SNOW
        WeatherCondition.FOG -> Q3Resources.Kind.FOG
        WeatherCondition.HAZE, WeatherCondition.DUST, WeatherCondition.DUST_STORM -> if (day) Q3Resources.Kind.SUN_MASK else Q3Resources.Kind.CLOUD_MASK
        WeatherCondition.CLEAR -> when {
            !day -> Q3Resources.Kind.MOON
            masked -> Q3Resources.Kind.SUN_MASK
            tempC != null && tempC >= 31 -> Q3Resources.Kind.SUN_HOT
            else -> Q3Resources.Kind.SUN
        }
        WeatherCondition.PARTLY_CLOUDY -> when {
            masked -> if (day) Q3Resources.Kind.SUN_MASK else Q3Resources.Kind.CLOUD_MASK
            else -> if (day) Q3Resources.Kind.PARTLY_DAY else Q3Resources.Kind.PARTLY_NIGHT
        }
        else -> when {
            masked -> Q3Resources.Kind.CLOUD_MASK
            tempC != null && tempC < 14 -> Q3Resources.Kind.CLOUD_COLD
            else -> Q3Resources.Kind.CLOUD
        }
    }
}

internal object CardPainter {
    private class Ink(val ctx: Context, val cv: Canvas, val u: Float, val c: CardTheme.Colors, val numbers: Typeface) {
        val shadow = c.clear
        /** Where words, numbers and icons stand, in dp: the companion keeps clear of all of them. */
        val taken = ArrayList<RectF>()
        fun paint(size: Float, color: Int, weight: Int = 0, align: Paint.Align = Paint.Align.LEFT, number: Boolean = false) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size * u; this.color = color; textAlign = align
            typeface = if (number) numbers else when (weight) {
                1 -> Typeface.create("sans-serif-medium", Typeface.NORMAL)
                2 -> Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                3 -> Typeface.create("sans-serif-light", Typeface.NORMAL)
                else -> Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            }
            if (shadow) setShadowLayer(3f * u, 0f, 1f * u, 0x73000000)
        }
        /** Text at ([x], baseline [y]) in dp, cut with "…" to [width] dp. Returns its width in dp. */
        fun text(s: String, x: Float, y: Float, size: Float, color: Int = c.fg, weight: Int = 0, align: Paint.Align = Paint.Align.LEFT,
                 width: Float = Float.MAX_VALUE, number: Boolean = false): Float {
            val p = paint(size, color, weight, align, number)
            var shown = s
            val max = width * u
            if (p.measureText(shown) > max) {
                while (shown.isNotEmpty() && p.measureText("$shown…") > max) shown = shown.dropLast(1)
                shown = "$shown…"
            }
            cv.drawText(shown, x * u, y * u, p)
            val wide = p.measureText(shown) / u
            if (shown.isNotBlank()) { val l = when (align) { Paint.Align.CENTER -> x - wide / 2; Paint.Align.RIGHT -> x - wide; else -> x }; taken += RectF(l, y - size * .92f, l + wide, y + size * .13f) }
            return wide
        }
        fun measure(s: String, size: Float, weight: Int = 0, number: Boolean = false) = paint(size, 0, weight, number = number).measureText(s) / u
        fun pill(x: Float, y: Float, w: Float, h: Float, color: Int) {
            if (w <= 0f) return
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
            cv.drawRoundRect(RectF(x * u, y * u, (x + max(w, h)) * u, (y + h) * u), h * u / 2, h * u / 2, p)
            taken += RectF(x, y, x + max(w, h), y + h)
        }
        fun round(x: Float, y: Float, w: Float, h: Float, r: Float, color: Int) {
            cv.drawRoundRect(RectF(x * u, y * u, (x + w) * u, (y + h) * u), r * u, r * u, Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color })
        }
        /** The little location arrow after a place name. */
        fun arrow(x: Float, y: Float, s: Float, color: Int) {
            val p = Path().apply {
                moveTo((x + s) * u, y * u); lineTo(x * u, (y + s * .46f) * u); lineTo((x + s * .46f) * u, (y + s * .54f) * u)
                lineTo((x + s * .54f) * u, (y + s) * u); close()
            }
            val fill = Paint(Paint.ANTI_ALIAS_FLAG)
            fill.color = color
            if (shadow) fill.setShadowLayer(2f * u, 0f, .5f * u, 0x73000000)
            cv.drawPath(p, fill)
            taken += RectF(x, y, x + s, y + s)
        }
        fun q3(kind: Q3Resources.Kind, x: Float, y: Float, side: Float) {
            val dr = ctx.getDrawable(Q3Resources.of(kind, c.palette).still)?.mutate() ?: return
            dr.setBounds((x * u).roundToInt(), (y * u).roundToInt(), ((x + side) * u).roundToInt(), ((y + side) * u).roundToInt())
            dr.draw(cv)
            taken += RectF(x + side * .1f, y + side * .1f, x + side * .9f, y + side * .85f)
        }
    }

    private fun deg(c: Int?) = if (c == null) "—" else "${Temp.of(c)}°"
    private fun range(cd: CardData) = if (cd.lowC != null && cd.highC != null) "${deg(cd.lowC)} ~ ${deg(cd.highC)}" else ""

    fun paint(ctx: Context, kind: CardKind, cd: CardData, wDp: Float, hDp: Float, theme: CardTheme.Colors, corner: Float,
              buddyOn: Boolean, atlas: WarningCountyAtlas? = null, now: Long = System.currentTimeMillis(), opts: CardOptions = CardOptions()): CardPicture {
        val canvasing = PictureWidgets.canvasing(wDp, hDp, ctx.resources.displayMetrics.density)
        val bmp = Bitmap.createBitmap(canvasing.width, canvasing.height, Bitmap.Config.ARGB_8888)
        val cv = Canvas(bmp)
        val u = canvasing.scale
        val w = canvasing.width / u; val h = canvasing.height / u
        // The background is a picture of its own: gradients across need few dots, a band down the card all of them.
        val ground = Ground(canvasing.width, canvasing.height)
        if (!theme.clear) {
            val W = canvasing.width.toFloat(); val H = canvasing.height.toFloat()
            val stops = theme.stops.ifEmpty { listOf(theme.top, theme.bottom) }.let { if (it.size == 1) listOf(it[0], it[0]) else it }.toIntArray()
            ground.canvas.drawPaint(Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG).apply {
                shader = when (theme.blend) {
                    CardTheme.Blend.DIAGONAL -> LinearGradient(0f, 0f, W, H, stops, null, Shader.TileMode.CLAMP)
                    CardTheme.Blend.VERTICAL -> LinearGradient(0f, 0f, 0f, H, stops, null, Shader.TileMode.CLAMP)
                    CardTheme.Blend.GLOW -> android.graphics.RadialGradient(W * .18f, H * .12f, kotlin.math.hypot(W, H) * .95f, stops, null, Shader.TileMode.CLAMP)
                }
            })
            if (theme.stops.isNotEmpty()) {
                // A soft sheen across the top so a custom colour reads as a lit surface, not flat paint.
                ground.canvas.drawPaint(Paint().apply { shader = LinearGradient(0f, 0f, 0f, H * .55f, 0x24FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP) })
            }
        }
        val ink = Ink(ctx, cv, u, theme, WidgetCustom.typeface(WidgetCustom.read(ctx), false))
        val q = q3Kind(cd.d.condition, cd.d.day, cd.tempC, cd.aqi)
        val out = Layout(ink, cd, w, h, q, buddyOn, now, opts, ground)
        when {
            // A one-row widget (4×1, 2×1): the essentials in a line, whatever the kind.
            h < 110f && kind != CardKind.ALERT -> out.strip(kind)
            else -> when (kind) {
            CardKind.WEATHER -> out.weather()
            CardKind.CLOCK -> out.clock()
            CardKind.FORECAST -> out.forecast()
            CardKind.OUTING -> out.outing()
            CardKind.CITY -> out.city()
            CardKind.ALERT -> out.alert(atlas)
            CardKind.HOURLY -> out.hourly()
            CardKind.AIR -> out.air()
        }
        }
        if (kind != CardKind.ALERT) out.keepClear()
        val description = listOf(cd.place.name.ifBlank { cd.d.city }, cd.d.temperature, cd.d.description()).filter { it.isNotBlank() }.joinToString(" · ")
        return CardPicture(bmp, out.buddy, out.buddyKind, out.time, out.date, out.countdown, out.badge, theme.clear, tr(description), theme.palette, ground.made, corner, w, h)
    }

    /** The background of a card, an eighth as wide as the card and just as high, made only when something is painted on it. */
    private class Ground(val w: Int, val h: Int) {
        var made: Bitmap? = null
        val canvas: Canvas by lazy {
            val b = Bitmap.createBitmap((w / 8).coerceAtLeast(16), h, Bitmap.Config.ARGB_8888); made = b
            Canvas(b).apply { scale(b.width / w.toFloat(), 1f) }
        }
        fun band(height: Float, color: Int) = canvas.drawRect(0f, 0f, w.toFloat(), height, Paint().apply { this.color = color })
    }

    /** One card being laid out: [k] scales the design (drawn for a 170 dp tall card) to the real size. */
    private class Layout(val ink: Ink, val cd: CardData, val w: Float, val h: Float, var buddyKind: Q3Resources.Kind, val buddyOn: Boolean, val now: Long,
                         val o: CardOptions, val ground: Ground) {
        val d = cd.d
        val c = ink.c
        var buddy: CardSpot? = null
        var time: CardSpot? = null
        var date: CardSpot? = null
        var countdown: CardSpot? = null
        var badge: CardSpot? = null
        val small = w < 250f
        /** 2027-01-01, a tablet: as wide as two of its heights. The tall design left it small letters and an empty foot; the wide one, larger, fills it. */
        val tablet = w >= 520f && w >= h * 1.6f
        val large = h >= 250f && !tablet
        val k = if (small) min(w, h) / 170f else min(h / 170f, w / 360f).let { if (large) min(w, h) / 360f * 1.06f else it }
            .coerceIn(.72f, if (tablet) 2.6f else 1.32f)
        fun s(v: Float) = v * if (small) min(w, h) / 170f else k
        val pad: Float get() = s(16f)

        /** The Q character, alive on the launcher when it may be shown, otherwise painted. */
        fun character(x: Float, y: Float, side: Float, kind: Q3Resources.Kind = buddyKind) {
            // Hidden in 設定 › 小工具: no character at all (the hours and days keep their small icons).
            if (side < 22f || !buddyOn) return
            buddyKind = kind
            val sized = side * o.buddyScale
            buddy = CardSpot((x + (side - sized) / 2f).coerceIn(0f, max(0f, w - sized)), (y + side - sized).coerceIn(0f, max(0f, h - sized)), sized, sized)
        }

        /**
         * r116: the Q character in the card's top-right corner, held to its right and top edges. It
         * never reaches left of [minLeft] (where the words end), even at a larger 角色大小, so no
         * word is ever under it; with too little room it gets smaller, or is left out.
         */
        fun cornerCharacter(top: Float, side: Float, minLeft: Float, kind: Q3Resources.Kind = buddyKind, floor: Float = h - s(6f)) {
            if (!buddyOn) return
            val right = w - s(10f)
            // 26.1.009 stood on the hours at 角色大小 大: never below [floor], where the next words begin.
            val sized = min(side * o.buddyScale, min(right - minLeft, floor - top))
            if (sized < 22f) return
            buddyKind = kind
            buddy = CardSpot(right - sized, top, sized, sized)
        }

        /**
         * 26.1.010 (「我的小工具？？？」): the companion fills its place since 26.1.009 and at 角色大小 大 stood on
         * the hours. Now that everything is drawn, it takes the largest place at or near its own that covers
         * no word, number or icon, whatever the card, its size, the language and the size chosen.
         */
        fun keepClear() {
            val b = buddy ?: return
            val no = ink.taken + listOfNotNull(badge, countdown).map { RectF(it.x, it.y, it.x + it.w, it.y + it.h) } +
                listOfNotNull(time, date).map { RectF(it.x, it.y, it.x + min(it.w, it.font * 2.9f), it.y + it.h) }
            fun free(x: Float, y: Float, a: Float) = x >= 0f && y >= 0f && x + a <= w && y + a <= h && no.none { r -> r.left < x + a * .97f && r.right > x + a * .03f && r.top < y + a && r.bottom > y + a * .02f }
            if (free(b.x, b.y, b.w)) return
            val cx = b.x + b.w / 2; val cy = b.y + b.h / 2
            var a = b.w
            while (a > 22f) {
                var best: CardSpot? = null; var far = Float.MAX_VALUE; val reach = b.w * .45f; val step = max(1.5f, reach / 9f)
                var dy = -reach
                while (dy <= reach) {
                    var dx = -reach
                    while (dx <= reach) {
                        val x = (cx + dx - a / 2).coerceIn(s(4f), max(s(4f), w - a - s(4f))); val y = (cy + dy - a / 2).coerceIn(s(4f), max(s(4f), h - a - s(4f))); val d = abs(x + a / 2 - cx) + abs(y + a / 2 - cy)
                        if (d < far && free(x, y, a)) { far = d; best = CardSpot(x, y, a, a) }
                        dx += step
                    }
                    dy += step
                }
                if (best != null) { buddy = best; return }
                a *= .95f
            }
        }

        /** Where the words drawn so far end on the right (r116, so the corner character keeps clear of them). */
        var wordsRight = 0f

        /** Place name + arrow, or (with something in effect) the warning badge in its place. */
        fun place(x: Float, baseline: Float, size: Float, maxW: Float) {
            if (d.events.isNotEmpty()) {
                val bh = size * 1.5f
                badge = CardSpot(x - 2f, baseline - size * 1.12f, maxW + 2f, bh, size * .86f)
                wordsRight = max(wordsRight, x + maxW)
                return
            }
            if (!o.showCity) return
            val tw = ink.text(fitPlace(size, maxW - size), x, baseline, size, c.fg, 2, width = maxW - size)
            ink.arrow(x + tw + size * .35f, baseline - size * .72f, size * .5f, c.fg)
            wordsRight = max(wordsRight, x + tw + size)
        }

        /**
         * The place name that fits: the whole name if there is room, otherwise without the country,
         * then just the district (「台灣 · 嘉義市東區」 → 「嘉義市東區」 → 「東區」), never cut mid-word if a shorter form fits.
         */
        fun fitPlace(size: Float, maxW: Float, full: String? = null): String =
            fitPlaceName(tr(full ?: cd.place.name.ifBlank { d.city }), cd.place.county?.let { tr(it) }) { ink.measure(it, size, 2) <= maxW }

        /** Big temperature, 體感 beside it and the colour pill. Returns the pill's bottom. */
        fun hero(x: Float, top: Float, size: Float): Float {
            val baseline = top + size * .86f
            val tw = ink.text(d.temperature, x - size * .04f, baseline, size, c.fg, number = true)
            wordsRight = max(wordsRight, x - size * .04f + tw)
            cd.feelsC?.takeIf { o.showFeels }?.let { f ->
                val fx = x + tw + size * .14f
                wordsRight = max(wordsRight, fx + ink.text(tr("體感") + " " + deg(f), fx, top + size * .3f, size * .25f, c.fg, 1))
            }
            val pillY = baseline + size * .16f
            ink.pill(x + size * .06f, pillY, size * .44f, size * .12f, cd.tempC?.let { CardTheme.temperatureColor(it.toDouble()) } ?: c.track)
            return pillY + size * .12f
        }

        fun hours(left: Float, right: Float, top: Float, rowH: Float, count: Int, iconShare: Float = .52f) {
            val hours = d.hours.take(count)
            if (hours.isEmpty()) { ink.text(tr("等待同步"), left, top + rowH * .55f, rowH * .2f, c.sub); return }
            val col = (right - left) / hours.size
            // The icon runs from 22% of the row; at most 58% keeps it above the temperature (from about 83%).
            val icon = min(rowH * iconShare.coerceAtMost(.58f), col * .8f)
            hours.forEachIndexed { i, hr ->
                val cx = left + col * (i + .5f)
                val label = if (i == 0 && d.hours.size > 1) tr("現在") else hr.time
                ink.text(label, cx, top + rowH * .18f, rowH * .17f, c.sub, align = Paint.Align.CENTER, width = col)
                if (o.showGlyphs) ink.q3(q3Kind(WidgetWeatherArt.condition(hr.code), hr.day), cx - icon / 2f, top + rowH * .22f, icon)
                ink.text(hr.temperature, cx, top + rowH * .98f, rowH * .19f, c.fg, 1, Paint.Align.CENTER)
            }
        }

        /** The coming hours as a list, one per row (tall narrow widgets). */
        fun hourList(left: Float, right: Float, top: Float, bottom: Float, most: Int) {
            val hours = d.hours.take(min(most, ((bottom - top) / s(30f)).toInt()))
            if (hours.isEmpty()) return
            val rowH = (bottom - top) / hours.size
            val font = (rowH * .36f).coerceIn(10f, s(14f))
            val icon = (rowH * .82f).coerceAtMost(s(30f))
            val span = right - left
            hours.forEachIndexed { i, hr ->
                val mid = top + rowH * (i + .5f)
                ink.text(if (i == 0 && d.hours.size > 1) tr("現在") else hr.time, left, mid + font * .36f, font, c.sub, width = span * .34f)
                if (o.showGlyphs) ink.q3(q3Kind(WidgetWeatherArt.condition(hr.code), hr.day), left + span * .36f, mid - icon / 2f, icon)
                val rain = hr.rain.removeSuffix("%").toIntOrNull()
                if (o.showRain && rain != null && rain >= 20) ink.text(hr.rain, left + span * .36f + icon + s(2f), mid + font * .32f, font * .82f, c.blue, 1)
                ink.text(hr.temperature, right, mid + font * .36f, font, c.fg, 1, Paint.Align.RIGHT)
            }
        }

        fun days(left: Float, right: Float, top: Float, bottom: Float, count: Int) {
            val days = d.days.take(count)
            if (days.isEmpty()) return
            val rowH = (bottom - top) / days.size
            val lows = days.mapNotNull { day -> day.low }
            val highs = days.mapNotNull { day -> day.high }
            val lo = (lows.minOrNull() ?: 0); val hi = max(highs.maxOrNull() ?: 1, lo + 1)
            val font = (rowH * .34f).coerceIn(10f, s(if (small) 13.5f else 15f))
            val span = right - left
            val labelW = max(span * .2f, days.maxOf { ink.measure(tr(it.label), font, 1) } + s(4f)).coerceAtMost(span * .3f)
            days.forEachIndexed { i, day ->
                val y = top + rowH * i
                val mid = y + rowH * .5f
                ink.text(tr(day.label), left, mid + font * .36f, font, c.fg, 1, width = labelW)
                val icon = (rowH * .8f).coerceAtMost(s(34f))
                if (o.showGlyphs) ink.q3(q3Kind(WidgetWeatherArt.condition(day.code), true), left + labelW, mid - icon / 2f, icon)
                val a = day.low; val b = day.high
                val x0 = left + span * (if (small) .62f else .58f); val x1 = right - font * 2.2f
                // The chance of rain beside the icon, only where it clears the low temperature.
                val rainX = left + labelW + icon + s(3f)
                if (o.showRain && day.rain.isNotBlank() && rainX + ink.measure(day.rain, font * .8f, 1) < x0 - s(6f) - ink.measure("${a ?: 0}°", font) - s(3f))
                    ink.text(day.rain, rainX, mid + font * .32f, font * .8f, c.blue, 1)
                ink.text(if (a != null) "$a°" else "", x0 - s(6f), mid + font * .36f, font, c.sub, align = Paint.Align.RIGHT)
                ink.pill(x0, mid - s(2.5f), x1 - x0, s(5f), c.track)
                if (a != null && b != null) {
                    val sa = x0 + (a - lo).toFloat() / (hi - lo) * (x1 - x0); val sb = x0 + (b - lo).toFloat() / (hi - lo) * (x1 - x0)
                    // The bar's colour follows the day's middle temperature (converted back to °C for °F users).
                    val midC = if (Temp.fahrenheit) ((a + b) / 2.0 - 32) / 1.8 else (a + b) / 2.0
                    ink.pill(sa, mid - s(2.5f), sb - sa, s(5f), CardTheme.temperatureColor(midC))
                }
                ink.text(if (b != null) "$b°" else "", right, mid + font * .36f, font, c.fg, 1, Paint.Align.RIGHT)
            }
        }

        fun updated(x: Float, baseline: Float, size: Float, maxW: Float) {
            val at = if (d.stamp > 0) DateTimeFormatter.ofPattern("HH:mm").format(Instant.ofEpochMilli(d.stamp).atZone(ZoneId.systemDefault())) else "—"
            ink.text(tr("更新 $at"), x, baseline, size, c.sub, width = maxW)
        }

        // ── one row ─────────────────────────────────────────────────────────
        fun strip(kind: CardKind) {
            val r = h / 64f
            val side = min(h - 8f, 58f * r)
            character(w - side - 8f * r, (h - side) / 2f, side)
            val right = w - (if (buddy != null) side + 14f * r else 12f * r)
            if (kind == CardKind.CLOCK) {
                time = CardSpot(12f * r, h / 2f - 19f * r, right * .6f, 38f * r, 34f * r, c.fg)
                ink.text(d.temperature, right, h / 2f + 4f * r, 22f * r, c.fg, align = Paint.Align.RIGHT, number = true)
                ink.text(tr(d.description()), right, h / 2f + 22f * r, 11f * r, c.sub, align = Paint.Align.RIGHT, width = right * .38f)
                return
            }
            val big = if (kind == CardKind.AIR) cd.aqi?.toString() ?: "—" else d.temperature
            val tw = ink.text(big, 12f * r, h / 2f + 14f * r, 36f * r, c.fg, number = true)
            val x = 12f * r + tw + 10f * r
            if (d.events.isNotEmpty()) badge = CardSpot(x, h / 2f - 22f * r, right - x, 20f * r, 11f * r)
            else {
                val nw = ink.text(fitPlace(13f * r, right - x - 12f * r), x, h / 2f - 4f * r, 13f * r, c.fg, 2, width = right - x - 12f * r)
                ink.arrow(x + nw + 4f * r, h / 2f - 13f * r, 7f * r, c.fg)
            }
            val second = when (kind) {
                CardKind.AIR -> cd.aqi?.let { tr(CardTheme.aqiWord(it)) } ?: tr("等待同步")
                CardKind.OUTING -> tr(d.outlook.ifBlank { d.description() })
                else -> listOf(tr(d.description()), range(cd)).filter { it.isNotBlank() }.joinToString(" · ")
            }
            ink.text(second, x, h / 2f + 14f * r, 12f * r, c.sub, width = right - x)
            val pillColor = if (kind == CardKind.AIR) cd.aqi?.let { CardTheme.aqiColor(it) } else cd.tempC?.let { CardTheme.temperatureColor(it.toDouble()) }
            ink.pill(14f * r, h / 2f + 21f * r, 18f * r, 5f * r, pillColor ?: c.track)
        }

        // ── 天氣 ────────────────────────────────────────────────────────────
        fun weather() {
            if (small) {
                place(pad, s(30f), s(15f), w - pad * 2)
                hero(s(15f), s(38f), s(52f))
                if (h >= 250f) hourList(pad, w - pad, s(118f), h - s(92f), 6)
                val lines = listOf(tr(if (d.day) "今天白天" else "今晚") to c.sub, range(cd) to c.fg, (if (o.showCondition) tr(d.description()) else "") to c.fg).filter { it.first.isNotBlank() }
                val side = s(66f)
                lines.forEachIndexed { i, (t, col) -> ink.text(t, pad, h - s(10f) - s(17f) * (lines.size - 1 - i), s(if (i == 0) 12f else 13f), col, if (i == 0) 0 else 1, width = w - pad - side - s(6f)) }
                character(w - side - s(6f), h - side - s(8f), side)
                return
            }
            val headH = s(100f)
            place(pad + s(2f), s(30f), s(15f), w * .45f)
            hero(pad, s(36f), s(48f))
            character(w * .48f, s(12f), s(80f))
            listOf(tr(if (d.day) "今天白天" else "今晚") to c.sub, range(cd) to c.fg, (if (o.showCondition) tr(d.description()) else "") to c.fg).forEachIndexed { i, (t, col) ->
                ink.text(t, w - pad, s(30f) + s(19f) * i, s(if (i == 0) 12f else 13f), col, if (i == 0) 0 else 1, Paint.Align.RIGHT, w * .3f)
            }
            if (!large) {
                if (h - headH > s(50f)) hours(pad, w - pad, h - s(66f), s(60f), min(o.hours, ((w - pad * 2) / s(48f)).toInt().coerceAtLeast(3)))
                return
            }
            hours(pad, w - pad, headH, s(62f), min(o.hours, ((w - pad * 2) / s(48f)).toInt().coerceAtLeast(3)))
            val top = headH + s(70f)
            ink.round(pad, top, w - pad * 2, s(.8f), 0f, c.line)
            days(pad, w - pad, top + s(6f), h - s(10f), ((h - top) / s(40f)).toInt().coerceIn(2, 6))
        }

        // ── 時鐘 ────────────────────────────────────────────────────────────
        fun clock() {
            val agenda = o.agenda && d.alarmAt != null && d.alarmAt > now
            if (small) {
                time = CardSpot(s(14f), s(10f), w - s(24f), s(48f), s(42f) * o.clockScale.coerceAtMost(1.15f), c.fg)
                date = CardSpot(s(17f), s(60f), w - s(24f), s(20f), s(13f), c.fg)
                val side = s(62f)
                character(w - side - s(6f), h - side - s(8f), side)
                if (h >= 250f) hourList(pad, w - pad, s(92f), h - s(80f), 6)
                ink.text(d.temperature, pad, h - s(40f), s(26f), c.fg, number = true)
                ink.pill(pad + s(2f), h - s(34f), s(16f), s(5f), cd.tempC?.let { CardTheme.temperatureColor(it.toDouble()) } ?: c.track)
                if (agenda) {
                    ink.text("⏰", pad, h - s(12f), s(12f), c.sub)
                    countdown = CardSpot(pad + s(18f), h - s(25f), w - pad - side - s(22f), s(16f), s(12f), c.blue)
                } else if (o.showCondition) ink.text(tr(d.description()), pad, h - s(12f), s(12f), c.sub, width = w - pad - side - s(8f))
                return
            }
            time = CardSpot(s(16f), s(8f), w * .62f, s(70f), s(60f) * o.clockScale.coerceAtMost(1.15f), c.fg)
            date = CardSpot(s(20f), s(84f), w * .6f, s(20f), s(14f), c.fg)
            ink.text(listOf(if (o.showCondition) tr(d.description()) else "", range(cd)).filter { it.isNotBlank() }.joinToString(" · "), s(20f), s(124f), s(12f), c.sub, width = w * .6f)
            if (agenda) {
                ink.text("⏰ " + tr("鬧鐘"), s(20f), s(146f), s(12f), c.sub)
                countdown = CardSpot(s(20f) + ink.measure("⏰ " + tr("鬧鐘"), s(12f)) + s(6f), s(134f), s(110f), s(16f), s(12f), c.blue)
            } else place(s(20f), s(146f), s(12f), w * .5f)
            val side = s(92f)
            character(w - side - s(18f), s(10f), side)
            ink.text(d.temperature, w - pad - s(4f), s(140f), s(26f), c.fg, align = Paint.Align.RIGHT, number = true)
            if (o.showRain && d.rain != "—") ink.text(tr("降雨") + " " + d.rain, w - pad - s(4f), s(160f), s(11f), c.sub, align = Paint.Align.RIGHT)
            if (large) {
                hours(pad, w - pad, s(172f), s(62f), min(o.hours, ((w - pad * 2) / s(48f)).toInt().coerceAtLeast(3)))
                var y = s(258f)
                (if (o.agenda) listOf(d.alarm, d.task) else emptyList()).forEach { line ->
                    if (y < h - s(10f)) { ink.text(tr(line), pad, y, s(13f), c.fg, 1, width = w - pad * 2); y += s(24f) }
                }
            }
        }

        // ── 5 天預報 ─────────────────────────────────────────────────────────
        fun forecast() {
            if (small) {
                place(pad, s(28f), s(14f), w - pad * 2 - s(44f))
                ink.text(d.temperature, s(14f), s(70f), s(38f), c.fg, number = true)
                character(w - s(56f), s(8f), s(48f))
                days(pad, w - pad, s(80f), h - s(8f), ((h - s(88f)) / s(30f)).toInt().coerceIn(3, 7))
                return
            }
            place(pad + s(2f), s(30f), s(15f), w * .5f)
            hero(pad, s(36f), s(48f))
            if (large) {
                character(w - s(86f), s(14f), s(72f))
                val note = d.tomorrow.ifBlank { d.outlook }
                val tw = ink.measure(d.temperature, s(48f), number = true)
                if (note.isNotBlank()) ink.text(tr(note), pad + tw + s(10f), s(80f), s(12f), c.blue, 1, width = w - pad - tw - s(10f) - s(92f))
                ink.round(pad, s(112f), w - pad * 2, s(.8f), 0f, c.line)
                days(pad, w - pad, s(118f), h - s(8f), ((h - s(118f)) / s(44f)).toInt().coerceIn(3, 7))
                return
            }
            // Wide: the coming days as columns beside the temperature.
            character(w * .27f, s(46f), s(56f))
            val days = d.days.take(5)
            val left = w * .45f; val col = (w - pad - left) / max(1, days.size)
            days.forEachIndexed { i, day ->
                val cx = left + col * (i + .5f)
                ink.text(tr(day.label), cx, s(32f), s(12f), c.sub, align = Paint.Align.CENTER, width = col)
                if (o.showGlyphs) ink.q3(q3Kind(WidgetWeatherArt.condition(day.code), true), cx - s(15f), s(42f), s(30f))
                ink.text(day.high?.let { "$it°" } ?: day.range, cx, s(96f), s(14f), c.fg, 1, Paint.Align.CENTER)
                ink.text(day.low?.let { "$it°" } ?: "", cx, s(116f), s(12f), c.sub, align = Paint.Align.CENTER)
                if (o.showRain && day.rain.isNotBlank()) ink.text(day.rain, cx, s(136f), s(11f), c.blue, 1, Paint.Align.CENTER)
            }
            if (o.showCondition) ink.text(tr(d.description()), pad, s(130f), s(13f), c.fg, 1, width = w * .4f)
            ink.text(range(cd), pad, s(150f), s(12f), c.sub, width = w * .4f)
        }

        // ── 出門小幫手 ───────────────────────────────────────────────────────
        fun outing() {
            val headline = tr(d.outlook.ifBlank { d.description() })
            // 熱傷害 joins the chips on hot days (注意 and above), first so it is never cut off.
            val heat = cd.wbgt?.let { io.atmos.weather.insights.HeatStress.level(it) }?.takeIf { it != io.atmos.weather.insights.HeatStress.Level.LOW }
            val chips = listOfNotNull(heat?.let { "熱傷害${it.word}" }) + d.bring.split(" · ").map { it.trim() }.filter { it.isNotBlank() }
            if (small) {
                place(pad, s(28f), s(14f), w - pad * 2 - s(48f))
                character(w - s(58f), s(6f), s(52f))
                var y = s(66f)
                wrapLines(headline, s(15f), 2, w - pad * 2).forEach { ink.text(it, pad, y, s(15f), c.fg, 2); y += s(20f) }
                chips.take(2).forEach { chip -> if (y + s(26f) < h) { chip(chip, pad, y - s(6f), w - pad * 2, s(12f)); y += s(30f) } }
                if (h >= 250f && h - y > s(110f)) metrics(pad, y + s(4f), w - pad * 2, 2)
                return
            }
            place(pad + s(2f), s(30f), s(15f), w * .5f)
            val side = s(76f)
            character(s(12f), s(40f), side)
            val left = s(100f)
            var y = s(58f)
            wrapLines(headline, s(16f), 2, w - left - pad).forEach { ink.text(it, left, y, s(16f), c.fg, 2); y += s(21f) }
            if (d.tomorrow.isNotBlank()) { ink.text(tr(d.tomorrow), left, y + s(2f), s(12f), c.sub, width = w - left - pad); y += s(18f) }
            var x = left
            chips.take(3).forEach { chip ->
                val cw = ink.measure(tr(chip), s(13f), 2) + s(26f)
                if (x + cw <= w - pad && y + s(34f) <= h) { chip(chip, x, y + s(6f), cw, s(13f)); x += cw + s(8f) }
            }
            if (!large) { if (o.showUpdated) updated(pad + s(2f), h - s(10f), s(11f), s(80f)); return }
            // Large: today's numbers and what is coming up.
            val top = s(176f)
            metrics(pad, top, w - pad * 2, 4)
            var ay = top + s(86f)
            (if (o.agenda) listOf(d.alarm, d.task) else emptyList()).forEach { line -> if (ay < h - s(26f)) { ink.text(tr(line), pad, ay, s(13f), c.fg, 1, width = w - pad * 2); ay += s(24f) } }
            if (o.showUpdated) updated(pad, h - s(10f), s(11f), s(120f))
        }

        /** Today's numbers in little tiles, [perRow] to a row. */
        fun metrics(x: Float, top: Float, width: Float, perRow: Int) {
            val items = listOf("降雨" to d.rain, "紫外線" to d.uv, "風速" to d.wind, "濕度" to d.humidity)
            val gap = s(8f)
            val cw = (width - gap * (perRow - 1)) / perRow
            items.forEachIndexed { i, (label, value) ->
                val x0 = x + (i % perRow) * (cw + gap); val y0 = top + (i / perRow) * (s(58f) + gap)
                ink.round(x0, y0, cw, s(58f), s(14f), if (c.clear) 0x40000000 else c.track)
                ink.text(tr(label), x0 + cw / 2, y0 + s(20f), s(11f), c.sub, align = Paint.Align.CENTER, width = cw - s(6f))
                ink.text(value, x0 + cw / 2, y0 + s(44f), s(15f), c.fg, 1, Paint.Align.CENTER, cw - s(6f))
            }
        }

        fun chip(label: String, x: Float, y: Float, width: Float, size: Float) {
            if (label.startsWith("熱傷害")) {
                val lvl = io.atmos.weather.insights.HeatStress.Level.entries.firstOrNull { label.endsWith(it.word) } ?: io.atmos.weather.insights.HeatStress.Level.CAUTION
                val text = tr(label)
                val cw = min(width, ink.measure(text, size, 2) + size * 2)
                ink.round(x, y, cw, size * 2.15f, size * 1.07f, if (c.clear) 0x59000000 else ((lvl.color.toInt() and 0xFFFFFF) or (if (c.dark) 0x55000000 else 0x33000000)))
                ink.text(text, x + cw / 2, y + size * 1.45f, size, if (c.clear || c.dark) 0xFFFFFFFF.toInt() else 0xFF7A2E00.toInt(), 2, Paint.Align.CENTER, cw - size)
                return
            }
            val umbrella = label.contains("傘")
            val fg = if (umbrella) (if (c.dark) 0xFF7CC0FF.toInt() else 0xFF2F8DEB.toInt()) else (if (c.dark) 0xFFFFC266.toInt() else 0xFFE08600.toInt())
            val bg = if (umbrella) (if (c.dark) 0x402F8DEB else 0xFFDCEBFB.toInt()) else (if (c.dark) 0x40E08600 else 0xFFFCEBD3.toInt())
            val text = tr(label)
            val cw = min(width, ink.measure(text, size, 2) + size * 2)
            ink.round(x, y, cw, size * 2.15f, size * 1.07f, if (c.clear) 0x59000000 else bg)
            ink.text(text, x + cw / 2, y + size * 1.45f, size, if (c.clear) 0xFFFFFFFF.toInt() else fg, 2, Paint.Align.CENTER, cw - size)
        }

        fun wrapLines(s0: String, size: Float, lines: Int, width: Float): List<String> {
            val p = ink.paint(size, 0, 2)
            val max = width * ink.u
            val words = if (s0.contains(' ')) s0.split(' ') else s0.map { it.toString() }
            val joiner = if (s0.contains(' ')) " " else ""
            val out = ArrayList<String>(); var cur = ""
            for (word in words) {
                val next = if (cur.isEmpty()) word else cur + joiner + word
                if (p.measureText(next) <= max || cur.isEmpty()) cur = next else { out += cur; cur = word; if (out.size == lines) break }
            }
            if (out.size < lines && cur.isNotEmpty()) out += cur
            if (out.size == lines && out.joinToString(joiner).length < s0.length) {
                var last = out.last(); while (last.isNotEmpty() && p.measureText("$last…") > max) last = last.dropLast(1); out[out.lastIndex] = "$last…"
            }
            return out
        }

        // ── 城市地標 ─────────────────────────────────────────────────────────
        fun city() {
            val picks = io.atmos.weather.visual.landmarksFor(d.city, cd.place.lat, cd.place.lon)
            // The skyline stands on the right (beside the words), or along the bottom of a small card.
            val scene = if (small) RectF(0f, h * .36f, w, h) else RectF(w * .36f, 0f, w, if (large) h - s(76f) else h)
            // 2027-01-02, on a tablet: the companion hung in the air before the tower, and under the ground the card was empty.
            // On a wide card it stands on the same ground beside the landmarks, and the ground reaches the card's edge.
            val wide = !small && !large
            val floor = h - s(15f)
            val side = if (wide && buddyOn) min(s(92f) * o.buddyScale, min(floor - s(30f), w * .3f)) else 0f
            val edge = if (side > 0f) w - s(10f) - side else w - s(8f)
            val stand = when {
                wide -> io.atmos.weather.visual.LandmarkStand(floor / h, ((w * .42f - scene.left) / scene.width()), ((edge - scene.left) / scene.width()), min(.62f, s(104f) / h))
                small -> io.atmos.weather.visual.LandmarkStand(.9f, .04f, .96f, .5f)
                else -> null
            }
            if (picks.isNotEmpty()) {
                val u = ink.u
                val pw = (scene.width() * u).roundToInt().coerceAtLeast(1); val ph = (scene.height() * u).roundToInt().coerceAtLeast(1)
                val bmp = androidx.compose.ui.graphics.ImageBitmap(pw, ph)
                val mid = if (c.dark) 0xFF8E8E96.toInt() else 0xFFDDE2E8.toInt()
                val ground = if (c.dark || c.clear) 0xFFFFFFFF.toInt() else 0xFF8E98A6.toInt()
                androidx.compose.ui.graphics.drawscope.CanvasDrawScope().draw(androidx.compose.ui.unit.Density(u), androidx.compose.ui.unit.LayoutDirection.Ltr,
                    androidx.compose.ui.graphics.Canvas(bmp), androidx.compose.ui.geometry.Size(pw.toFloat(), ph.toFloat())) {
                    drawLandmarks(picks, androidx.compose.ui.graphics.Color(mid), androidx.compose.ui.graphics.Color(ground), false, 0f, fadeGround = false, stand = stand)
                }
                val area = RectF(scene.left * u, scene.top * u, scene.right * u, scene.bottom * u)
                // On whole dots: between two of them its edge stayed behind as a hairline.
                area.offset(kotlin.math.floor(area.left) - area.left, kotlin.math.floor(area.top) - area.top)
                val layer = ink.cv.saveLayer(area.left - 2f, area.top - 2f, area.right + 2f, area.bottom + 2f, null)
                ink.cv.drawBitmap(bmp.asAndroidBitmap(), area.left, area.top, null)
                // The skyline fades in from the words' side instead of starting at a hard edge.
                if (!small) ink.cv.drawRect(area.left - 2f, area.top - 2f, area.right + 2f, area.bottom + 2f, Paint().apply {
                    xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_IN)
                    shader = LinearGradient(area.left, 0f, area.left + area.width() * .3f, 0f, 0x00000000, 0xFF000000.toInt(), Shader.TileMode.CLAMP)
                })
                ink.cv.restoreToCount(layer)
            }
            place(pad + s(2f), s(30f), s(15f), if (small) w - pad * 2 - s(4f) else w * .42f)
            if (small) {
                // r116: the place (or warning) runs across the top; the character sits in the top-right
                // corner just under it, beside the temperature and time, never over them.
                val tw = ink.text(d.temperature, s(14f), s(76f), s(42f), c.fg, number = true)
                val buddyTop = s(38f); val side = s(58f)
                val timeW = (w - s(10f) - side - s(6f) - pad).coerceIn(s(60f), w * .6f)
                time = CardSpot(pad, s(84f), timeW, s(18f), s(12f), c.sub)
                wordsRight = max(s(14f) + tw, pad + timeW)
                cornerCharacter(buddyTop, side, wordsRight + s(6f))
                return
            }
            hero(pad, s(36f), s(48f))
            val info = listOf(if (o.showCondition) tr(d.description()) else "", range(cd)).filter { it.isNotBlank() }.joinToString(" · ")
            // r116: the condition and range are never cut short: a long line first gets a little smaller,
            // then may run on over the (faded) skyline, which the character no longer stands on.
            val infoSize = if (ink.measure(info, s(13f), 1) <= w * .4f) s(13f) else s(11.5f)
            val told = listOf(if (o.showCondition) tr(d.description()) else "", range(cd)).filter { it.isNotBlank() }
            // Too long for the words' side: one under the other, so that neither reaches the companion.
            if (wide && told.size > 1 && ink.measure(info, infoSize, 1) > w * .4f) told.forEachIndexed { i, t -> ink.text(t, s(18f), s(110f + 15f * i), s(12f), c.fg, 1, width = w * .5f) }
            else ink.text(info, s(18f), s(122f), infoSize, c.fg, 1, width = if (ink.measure(info, infoSize, 1) <= w * .4f) w * .4f else w - s(18f) - pad)
            time = CardSpot(s(18f), s(130f), w * .38f, s(18f), s(12f), c.sub)
            // r116: the Q character keeps watch from the top-right corner, a little larger than before
            // (it used to stand on the ground among the landmarks, over the skyline). It sits level with
            // the place and the temperature, so it only has to keep clear of those words.
            if (wide) { if (side > 22f) buddy = CardSpot(w - s(10f) - side, floor + s(3f) - side, side, side) }
            else cornerCharacter(s(8f), s(88f), wordsRight + s(8f))
            if (large) hours(pad, w - pad, h - s(72f), s(64f), min(o.hours, ((w - pad * 2) / s(48f)).toInt().coerceAtLeast(3)))
        }

        // ── 天氣警報 ─────────────────────────────────────────────────────────
        fun alert(atlas: WarningCountyAtlas?) {
            val e = d.events.firstOrNull()
            val accent = accent(e)
            val compact = small || h < s(150f)
            var top = s(12f)
            if (e != null) {
                val stripH = s(34f)
                // The coloured strip belongs to the background: it always reaches both edges of the card.
                ground.band(stripH * ink.u, accent)
                val more = if (d.events.size > 1) tr("另 ${d.events.size - 1} 則") else ""
                val right = listOf(tr(e.detail.substringBefore(" · 另有")).take(if (compact) 0 else 24), more).filter { it.isNotBlank() }.joinToString(" · ")
                val rw = if (right.isBlank()) 0f else ink.text(right, w - pad, s(22f), s(11f), 0xFFFFFFFF.toInt(), 1, Paint.Align.RIGHT, w * .45f)
                ink.text(tr(e.title), pad, s(23f), s(14f), 0xFFFFFFFF.toInt(), 2, width = w - pad * 2 - rw - s(8f))
                if (e.kind == WidgetEvent.Kind.EEW && (e.intensity != null || e.arrivalAt != null)) badge = CardSpot(pad - 2f, s(6f), w - pad * 2, s(22f), s(12f))
                top = stripH + s(6f)
            }
            val tallMap = compact && h >= 250f
            val mapRect = if (tallMap) RectF(w * .1f, top + s(62f), w * .9f, h - s(96f)) else if (compact) null else RectF(w * .66f, top, w - s(10f), h - s(10f))
            // Without room for the map the Q character keeps watch from the bottom corner instead.
            val corner = if (compact && !tallMap) min(s(54f), (h - top) * .5f) else 0f
            if (corner > 0f) character(w - corner - s(6f), h - corner - s(6f), corner)
            val textW = (if (tallMap) w else mapRect?.left ?: w) - pad * 1.5f
            ink.text(fitPlace(s(15f), textW, cd.place.county?.let { county -> if (cd.place.name.isNotBlank() && cd.place.name != county) "$county · ${cd.place.name}" else county }),
                pad, top + s(18f), s(15f), c.fg, 2, width = textW)
            var y = top + s(40f)
            if (e != null) {
                wrapLines(tr(if (e.kind == WidgetEvent.Kind.WARNING) e.detail else e.title + " · " + e.detail), s(12f), if (compact) 2 else 1, textW)
                    .forEach { ink.text(it, pad, y, s(12f), c.sub); y += s(16f) }
            } else {
                ink.round(pad, y - s(9f), s(8f), s(8f), s(4f), accent)
                ink.text(tr("目前沒有警特報"), pad + s(14f), y, s(13f), c.fg, 1, width = textW - s(14f))
                y += s(18f)
                ink.text("${d.temperature} · ${tr(d.description())}", pad, y, s(12f), c.sub, width = textW); y += s(16f)
            }
            val hours = d.hours.take(6).mapNotNull { hr -> hr.rain.removeSuffix("%").toIntOrNull()?.let { hr.time to it } }
            val barsBottom = h - s(22f)
            val barsTop = max(y + s(14f), barsBottom - s(40f))
            if (hours.size >= 3 && barsBottom - barsTop >= s(16f)) {
                ink.text(tr("接下來的降雨機率"), pad, barsTop - s(4f), s(11f), c.sub, width = textW)
                val barsW = textW - (if (corner > 0f) corner + s(4f) else 0f)
                val gap = s(8f); val bw = ((barsW - gap * (hours.size - 1)) / hours.size).coerceAtMost(s(20f))
                hours.forEachIndexed { i, (_, pct) ->
                    val x = pad + i * (bw + gap)
                    ink.round(x, barsTop + s(2f), bw, barsBottom - barsTop - s(2f), s(5f), c.track)
                    val fill = (barsBottom - barsTop - s(2f)) * (pct.coerceIn(6, 100) / 100f)
                    ink.round(x, barsBottom - fill, bw, fill, s(5f), if (pct >= 60) 0xFFFF9F0A.toInt() else 0xFF3E9DF5.toInt())
                }
                ink.text(hours.first().first, pad, h - s(8f), s(10f), c.sub)
                ink.text(hours.last().first, pad + hours.size * (bw + gap) - gap, h - s(8f), s(10f), c.sub, align = Paint.Align.RIGHT)
            }
            if (mapRect != null && atlas != null) map(atlas, mapRect, e, accent)
        }

        private fun accent(e: WidgetEvent.Event?): Int = when {
            e == null -> 0xFF34C38F.toInt()
            e.kind == WidgetEvent.Kind.EEW -> 0xFFFF453A.toInt()
            e.kind == WidgetEvent.Kind.QUAKE -> 0xFFF2B33D.toInt()
            e.title.contains("颱風") -> 0xFFFF453A.toInt()
            e.title.contains("低溫") || e.title.contains("寒") -> 0xFF3D8BEA.toInt()
            else -> 0xFFFF9F0A.toInt()
        }

        private fun map(atlas: WarningCountyAtlas, r: RectF, e: WidgetEvent.Event?, accent: Int) {
            val u = ink.u
            val px = RectF(r.left * u, r.top * u, r.right * u, r.bottom * u)
            val view = WarningMapViewport(androidx.compose.ui.geometry.Rect(px.left, px.top, px.right, px.bottom), 119.95, 21.85, 122.1, 25.35)
            val m = view.matrix()
            val onePixel = (.8 / view.scale).toFloat()
            val own = cd.place.county?.replace('台', '臺')
            val wholeIsland = e?.title?.contains("颱風") == true || e?.kind == WidgetEvent.Kind.EEW
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            atlas.counties.filter { it.name !in setOf("金門縣", "連江縣") }.sortedBy { it.name.replace('台', '臺') == own }.forEach { shape ->
                val path = Path()
                shape.rings.forEach { ring ->
                    var minX = ring[0]; var maxX = ring[0]; var minY = ring[1]; var maxY = ring[1]
                    var j = 2; while (j < ring.size) { minX = min(minX, ring[j]); maxX = max(maxX, ring[j]); minY = min(minY, ring[j + 1]); maxY = max(maxY, ring[j + 1]); j += 2 }
                    if (maxX - minX < onePixel && maxY - minY < onePixel) return@forEach
                    path.moveTo(ring[0], ring[1]); var lx = ring[0]; var ly = ring[1]
                    var i = 2
                    while (i < ring.size) {
                        if (abs(ring[i] - lx) + abs(ring[i + 1] - ly) >= onePixel || i == ring.size - 2) { path.lineTo(ring[i], ring[i + 1]); lx = ring[i]; ly = ring[i + 1] }
                        i += 2
                    }
                    path.close()
                }
                path.transform(m)
                val name = shape.name.replace('台', '臺')
                paint.style = Paint.Style.FILL
                paint.color = when {
                    e != null && name == own -> accent
                    e != null && wholeIsland -> (accent and 0xFFFFFF) or 0x99000000.toInt()
                    name == own -> if (c.dark) 0xFF5B5B63.toInt() else 0xFFC9D0DA.toInt()
                    else -> c.track
                }
                ink.cv.drawPath(path, paint)
                paint.style = Paint.Style.STROKE; paint.strokeWidth = .6f * u; paint.color = if (c.clear) 0x33000000 else c.top or 0xFF000000.toInt()
                ink.cv.drawPath(path, paint)
            }
            paint.style = Paint.Style.FILL
            val lat = cd.place.lat; val lon = cd.place.lon
            if (lat.isFinite() && lon.isFinite() && lat in 21.5..25.6 && lon in 119.3..122.3) {
                val p = view.project(lon, lat)
                paint.color = 0xFFFFFFFF.toInt(); ink.cv.drawCircle(p.x, p.y, 5.5f * u, paint)
                paint.color = 0xFF0A84FF.toInt(); ink.cv.drawCircle(p.x, p.y, 3.8f * u, paint)
            }
            // The Q character keeps watch from the strait, north-west of the island.
            val side = min(r.width(), r.height()) * .42f
            val sea = view.project(120.0, 24.95)
            if (side >= 26f) character((sea.x / u - side * .62f).coerceAtLeast(r.left - side * .25f), (sea.y / u - side * .55f).coerceAtLeast(r.top), side)
        }

        // ── 逐時 ────────────────────────────────────────────────────────────
        fun hourly() {
            if (small) {
                place(pad, s(28f), s(14f), w - pad * 2 - s(54f))
                wordsRight = max(wordsRight, s(14f) + ink.text(d.temperature, s(14f), s(70f), s(38f), c.fg, number = true))
                // r117: a little larger (46 → 52), held to the top-right corner, clear of the words.
                cornerCharacter(s(6f), s(62f), wordsRight + s(6f))
                hours(s(8f), w - s(8f), h - s(76f), s(68f), 3, iconShare = .58f)
                return
            }
            place(pad + s(2f), s(30f), s(15f), w * .5f)
            ink.text(d.temperature, pad, s(74f), s(40f), c.fg, number = true)
            val tw = ink.measure(d.temperature, s(40f), number = true)
            wordsRight = max(wordsRight, pad + tw)
            cd.feelsC?.takeIf { o.showFeels }?.let {
                wordsRight = max(wordsRight, pad + tw + s(8f) + ink.text(tr("體感") + " " + deg(it), pad + tw + s(8f), s(56f), s(12f), c.fg, 1))
            }
            val line = o.note.ifBlank { if (o.showCondition) tr(d.description()) else "" }
            // r117: the line gets more room than before (it is cut with … only past it); the character
            // then takes what is left in the corner, up to a little larger than before (58 → 66),
            // never less than its old size.
            wordsRight = max(wordsRight, pad + tw + s(8f) + ink.text(line, pad + tw + s(8f), s(74f), s(12f), c.sub, width = w - pad - tw - s(8f) - s(60f)))
            // 26.1.009 (「小工具的Q版夥伴也太小」): all the height above the hours.
            // A larger one (大) moves the hours down as far as the icons and the curve allow, and is never larger than that.
            val lowest = max(s(88f), h - s(if (large) 50f else 16f) - s(10f) - s(20f) - s(if (large) 40f else 30f) - s(16f))
            cornerCharacter(s(6f), s(82f), wordsRight + s(6f), floor = lowest - s(4f))
            val hours = d.hours.take(min(o.hours, ((w - pad * 2) / s(46f)).toInt().coerceAtLeast(3)))
            if (hours.size < 2) { hours(pad, w - pad, h - s(70f), s(64f), 6); return }
            val left = pad; val right = w - pad
            val col = (right - left) / hours.size
            val rowTop = max(s(88f), buddy?.let { it.y + it.h + s(4f) } ?: 0f)
            val bottom = h - s(10f)
            // Times on top, the icon, then a temperature curve whose dots carry the numbers.
            // r117: larger weather icons (24 → 34, large cards 34 → 44). They take the room the card
            // has: never wider than 80% of a column (no touching the next hour), and never so tall that
            // the curve has under 10 units to rise and fall or a number above a dot reaches an icon.
            // A very short card keeps the old size, as before.
            val curveFloor = bottom - s(if (large) 40f else 6f)
            val icon = min(s(if (large) 44f else 34f), min(col * .8f, curveFloor - s(10f) - rowTop - s(16f) - s(20f)))
                .coerceAtLeast(min(s(if (large) 34f else 24f), col * .8f))
            val curveTop = rowTop + s(16f) + icon + s(20f)
            val curveBottom = max(curveTop, curveFloor)
            val temps = hours.map { it.temperature.filter { ch -> ch.isDigit() || ch == '-' }.toIntOrNull() }
            val lo = temps.filterNotNull().minOrNull() ?: 0; val hi = max(temps.filterNotNull().maxOrNull() ?: 1, lo + 1)
            fun yOf(t: Int) = curveBottom - (t - lo).toFloat() / (hi - lo) * (curveBottom - curveTop)
            val pts = hours.indices.mapNotNull { i -> temps[i]?.let { t -> (left + col * (i + .5f)) to yOf(t) } }
            if (o.showCurve && pts.size >= 2) {
                val path = Path().apply {
                    moveTo(pts[0].first * ink.u, pts[0].second * ink.u)
                    for (i in 1 until pts.size) {
                        val (x0, y0) = pts[i - 1]; val (x1, y1) = pts[i]; val mx = (x0 + x1) / 2
                        cubicTo(mx * ink.u, y0 * ink.u, mx * ink.u, y1 * ink.u, x1 * ink.u, y1 * ink.u)
                    }
                }
                val toC = { t: Int -> if (Temp.fahrenheit) (t - 32) / 1.8 else t.toDouble() }
                ink.cv.drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE; strokeWidth = s(3f) * ink.u; strokeCap = Paint.Cap.ROUND
                    val (from, to) = o.curve ?: (CardTheme.temperatureColor(toC(temps.first { it != null }!!)) to CardTheme.temperatureColor(toC(temps.last { it != null }!!)))
                    shader = LinearGradient(pts.first().first * ink.u, 0f, pts.last().first * ink.u, 0f, from, to, Shader.TileMode.CLAMP)
                })
            }
            hours.forEachIndexed { i, hr ->
                val cx = left + col * (i + .5f)
                ink.text(if (i == 0) tr("現在") else hr.time, cx, rowTop + s(10f), s(11f), c.sub, align = Paint.Align.CENTER)
                if (o.showGlyphs) ink.q3(q3Kind(WidgetWeatherArt.condition(hr.code), hr.day), cx - icon / 2, rowTop + s(14f), icon)
                temps[i]?.let { t ->
                    val y = yOf(t)
                    ink.cv.drawCircle(cx * ink.u, y * ink.u, s(4f) * ink.u, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = if (c.clear) 0xFFFFFFFF.toInt() else c.top or 0xFF000000.toInt() })
                    ink.cv.drawCircle(cx * ink.u, y * ink.u, s(2.6f) * ink.u, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = c.fg })
                    ink.text("$t°", cx, y - s(8f), s(12f), c.fg, 1, Paint.Align.CENTER)
                }
                if (large && o.showRain && hr.rain.removeSuffix("%").toIntOrNull()?.let { it >= 20 } == true) ink.text(hr.rain, cx, bottom - s(8f), s(11f), c.blue, 1, Paint.Align.CENTER)
            }
        }

        // ── 空氣品質 ─────────────────────────────────────────────────────────
        fun air() {
            val aqi = cd.aqi
            val color = aqi?.let { CardTheme.aqiColor(it) } ?: c.track
            val masked = q3Kind(d.condition, d.day, cd.tempC, aqi)
            val pm = cd.pm25; val o3 = cd.o3
            fun bars(x: Float, top: Float, width: Float, gap: Float) {
                listOf(Triple("PM2.5", pm, 75.0), Triple("O₃", o3, 200.0)).forEachIndexed { i, (label, v, full) ->
                    val y = top + gap * i
                    ink.text(label, x, y, s(12f), c.sub)
                    val bx = x + s(48f); val bw = width - s(48f) - s(34f)
                    ink.pill(bx, y - s(7f), bw, s(5f), c.track)
                    if (v != null) ink.pill(bx, y - s(7f), (bw * (v / full)).toFloat().coerceIn(s(5f), bw), s(5f), if (i == 0) color else 0xFF4BA3F5.toInt())
                    ink.text(v?.roundToInt()?.toString() ?: "—", x + width, y, s(13f), c.fg, 1, Paint.Align.RIGHT)
                }
            }
            val word = aqi?.let { tr(CardTheme.aqiWord(it)) } ?: tr("等待同步")
            val advice = tr(when {
                aqi == null -> "空氣品質資料同步中"
                aqi <= 50 -> "空氣很好，適合戶外活動"
                aqi <= 100 -> "大致良好，特別敏感的人留意"
                aqi <= 150 -> "敏感族群減少長時間戶外活動"
                else -> "減少外出，外出記得戴口罩"
            })
            /** The US AQI scale in its six colours, with a marker where the air is now. */
            fun scale(x: Float, top: Float, width: Float) {
                val stops = listOf(0, 50, 100, 150, 200, 300)
                val seg = width / 6f
                for (i in 0 until 6) {
                    val col = CardTheme.aqiColor(if (i < 5) stops[i] + 1 else 301)
                    ink.round(x + seg * i + (if (i > 0) s(1f) else 0f), top, seg - (if (i in 1..4) s(2f) else s(1f)), s(8f), s(4f), col)
                }
                aqi?.let { a ->
                    val pos = when {
                        a <= 200 -> a / 50f
                        a <= 300 -> 4f + (a - 200) / 100f
                        else -> 5f + ((a - 300) / 200f).coerceAtMost(1f)
                    }
                    val mx = x + seg * pos
                    ink.round(mx - s(2.5f), top - s(3f), s(5f), s(14f), s(2.5f), c.fg)
                }
                listOf("0", "50", "100", "150", "200", "300").forEachIndexed { i, t ->
                    ink.text(t, x + seg * i, top + s(22f), s(10f), c.sub, align = if (i == 0) Paint.Align.LEFT else Paint.Align.CENTER)
                }
            }
            if (small) {
                place(pad, s(28f), s(14f), w - pad * 2 - s(44f))
                ink.text("AQI", pad, s(50f), s(13f), c.sub)
                ink.text(aqi?.toString() ?: "—", s(14f), s(94f), s(44f), c.fg, number = true)
                ink.pill(pad + s(1f), s(104f), s(56f), s(6f), c.track)
                if (aqi != null) ink.pill(pad + s(1f), s(104f), (s(56f) * aqi / 300f).coerceIn(s(6f), s(56f)), s(6f), color)
                ink.text(word, pad + s(64f), s(111f), s(14f), c.fg, 2, width = w - pad * 2 - s(64f))
                // On a card taller than it is wide the two bars sit at the bottom instead of leaving a gap.
                bars(pad, if (h < 250f) max(s(136f), h - s(34f)) else s(136f), w - pad * 2, s(20f))
                if (h >= 250f) {
                    // Tall: the scale, what it means for today, and a bigger character.
                    scale(pad, s(172f), w - pad * 2)
                    var y = s(222f)
                    wrapLines(advice, s(13f), 3, w - pad * 2).forEach { ink.text(it, pad, y, s(13f), c.fg, 1); y += s(18f) }
                    val side = min(s(96f), h - y - s(8f))
                    if (side > s(40f)) character(w - side - s(10f), h - side - s(8f), side, masked) else character(w - s(56f), s(32f), s(48f), masked)
                } else character(w - s(56f), s(32f), s(48f), masked)
                return
            }
            place(pad + s(2f), s(30f), s(15f), w * .5f)
            ink.text("AQI", pad, s(52f), s(13f), c.sub)
            ink.text(aqi?.toString() ?: "—", s(14f), s(100f), s(48f), c.fg, number = true)
            ink.pill(pad + s(1f), s(110f), s(70f), s(6f), c.track)
            if (aqi != null) ink.pill(pad + s(1f), s(110f), (s(70f) * aqi / 300f).coerceIn(s(6f), s(70f)), s(6f), color)
            ink.text(word, pad + s(80f), s(117f), s(15f), c.fg, 2, width = w * .5f - pad - s(80f))
            bars(pad, s(142f), w * .5f - pad, s(18f))
            val side = s(if (large) 104f else 80f)
            character(w - side - s(16f), s(10f), side, masked)
            var y = s(if (large) 140f else 112f)
            wrapLines(advice, s(13f), 2, w * .44f).forEach { ink.text(it, w * .54f, y, s(13f), c.fg, 1); y += s(18f) }
            if (large) {
                ink.round(pad, s(176f), w - pad * 2, s(.8f), 0f, c.line)
                ink.text(tr("空氣品質分級"), pad, s(204f), s(12f), c.sub)
                scale(pad, s(216f), w - pad * 2)
                var ly = s(268f)
                listOf(0 to "良好", 51 to "普通", 101 to "對敏感族群不健康", 151 to "不健康").chunked(2).forEach { row ->
                    row.forEachIndexed { i, (v, label) ->
                        val x = pad + i * (w - pad * 2) / 2f
                        if (ly < h - s(28f)) {
                            ink.round(x, ly - s(9f), s(10f), s(10f), s(5f), CardTheme.aqiColor(v + 1))
                            ink.text(tr(label), x + s(16f), ly, s(12f), c.fg, width = (w - pad * 2) / 2f - s(20f))
                        }
                    }
                    ly += s(22f)
                }
            }
            ink.text(tr("美國 AQI · 模型估計"), w - pad, h - s(10f), s(10f), c.sub, align = Paint.Align.RIGHT, width = w * .44f)
        }
    }
}

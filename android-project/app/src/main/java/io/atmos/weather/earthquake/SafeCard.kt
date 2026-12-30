package io.atmos.weather.earthquake

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.FileProvider
import androidx.lifecycle.lifecycleScope
import io.atmos.weather.isle.IsleStage
import io.atmos.weather.ui.trd
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** 報平安: a picture for the family instead of a bare sentence. It says where one is and what is known about the earthquake, and nothing that is not. */
object SafeCard {
    /** [measured]: the grades come from a report, not from a calculation. [grades] by county, 臺北市 to 3. */
    class Quake(val place: String, val magnitude: Double?, val depthKm: Double?, val lat: Double?, val lon: Double?, val at: Long?, val grades: Map<String, String>, val measured: Boolean)
    const val W = 1080; const val H = 1350
    private val BOLD = Typeface.create(Typeface.DEFAULT, Typeface.BOLD); private val MEDIUM = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    private val ZONE = ZoneId.of("Asia/Taipei")

    internal fun of(e: EewIncident): Quake { val v = SeismicCountyEstimate.view(e); return Quake(shortEpicentre(e.epicenter), e.magnitude, e.depthKm, e.latitude, e.longitude, e.originAtMs, v.values, false) }
    internal fun of(n: RecentEarthquakeNotice) = Quake(shortEpicentre(n.location), n.magnitude, n.depthKm, n.latitude, n.longitude, n.originAt.takeIf { it > 0 }, n.grades, n.grades.isNotEmpty())

    /** [county] is all that is told of where the person is: the dot stands in the middle of it. */
    internal suspend fun draw(c: Context, quake: Quake?, county: String?, now: Long, dark: Boolean): Bitmap {
        val b = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888); val k = Canvas(b); val p = Paint(Paint.ANTI_ALIAS_FLAG); val ink = if (dark) -1 else 0xFF16232E.toInt(); val soft = if (dark) 0xB3FFFFFF.toInt() else 0xB816232E.toInt(); val good = if (dark) 0xFF4FE3A5.toInt() else 0xFF0E9F6E.toInt()
        p.shader = LinearGradient(0f, 0f, 0f, H.toFloat(), if (dark) 0xFF000000.toInt() else 0xFFFBFDFC.toInt(), if (dark) 0xFF05080A.toInt() else 0xFFE4EFF3.toInt(), Shader.TileMode.CLAMP); k.drawRect(0f, 0f, W.toFloat(), H.toFloat(), p)
        fun glow(x: Float, y: Float, r: Float, color: Int, a: Int) { p.shader = RadialGradient(x, y, r, intArrayOf((a shl 24) or (color and 0xFFFFFF), (a / 3 shl 24) or (color and 0xFFFFFF), color and 0xFFFFFF), floatArrayOf(0f, .5f, 1f), Shader.TileMode.CLAMP); k.drawRect(0f, 0f, W.toFloat(), H.toFloat(), p); p.shader = null }
        glow(200f, 120f, 900f, good, if (dark) 92 else 78)
        fun words(t: String, x: Float, y: Float, size: Float, color: Int, face: Typeface = MEDIUM, wide: Float = W - x - 80f): Float { p.shader = null; p.typeface = face; p.color = color; p.textSize = size; val w = p.measureText(t); if (w > wide) p.textSize = (size * wide / w).coerceAtLeast(26f); k.drawText(t, x, y, p); return p.measureText(t) }
        // The sign and the one thing that matters; without an earthquake to tell of it stands in the middle.
        k.save(); if (quake == null) k.translate(0f, 330f)
        p.shader = LinearGradient(0f, 84f, 0f, 172f, if (dark) 0xFF7BF0BE.toInt() else 0xFF2CC48D.toInt(), good, Shader.TileMode.CLAMP); k.drawCircle(124f, 128f, 44f, p); p.shader = null
        p.style = Paint.Style.STROKE; p.strokeWidth = 9f; p.strokeCap = Paint.Cap.ROUND; p.strokeJoin = Paint.Join.ROUND; p.color = if (dark) 0xFF04281A.toInt() else -1; k.drawPath(Path().apply { moveTo(105f, 129f); lineTo(119f, 143f); lineTo(145f, 114f) }, p); p.style = Paint.Style.FILL
        words(trd("報平安"), 192f, 144f, 46f, soft); words(trd("我平安"), 74f, 340f, 160f, ink, BOLD)
        val here = county?.let { trd(it) }; words(if (here == null) trd("這裡一切都好") else here + " · " + trd("這裡一切都好"), 82f, 414f, 46f, soft); k.restore()

        val known = quake != null && SeismicGeo.visible(quake.lat, quake.lon); val panel = if (quake == null) 0f else 232f; val low = H - 118f - panel
        if (quake != null && known) runCatching {
            val e = EewIncident("card", 0, "", now, quake.place, quake.magnitude, quake.depthKm, quake.lat, quake.lon, false, true); val top = 440; val h = (low - top - 18).toInt(); val own = IslandPaint.owners(c)
            val art = IslandPaint.art(IsleStage.land(c), W, h, 330f, dark, e, quake.grades, own); val v = art.view; k.save(); k.translate(0f, top.toFloat())
            art.glow?.let { p.alpha = 110; p.isFilterBitmap = true; k.drawBitmap(it.asAndroidBitmap(), null, RectF(0f, 0f, W.toFloat(), h.toFloat()), p); p.alpha = 255 }; k.drawBitmap(art.shaken.asAndroidBitmap(), 0f, 0f, null)
            val red = if (dark) 0xFFFF5A46.toInt() else 0xFFE5263C.toInt(); val o = v.at(v.land.x(quake.lon!!), 0f, v.land.z(quake.lat!!)); p.style = Paint.Style.STROKE
            for (i in 1..4) { p.strokeWidth = 3.4f; p.color = ((200 - i * 42) shl 24) or (red and 0xFFFFFF); k.drawOval(o.x - i * 26f, o.y - i * 21.5f, o.x + i * 26f, o.y + i * 21.5f, p) }; p.style = Paint.Style.FILL; p.color = red; k.drawCircle(o.x, o.y, 9f, p)
            val shape = county?.let { n -> io.atmos.weather.alerts.WarningCountyAtlas.load(c).counties.firstOrNull { it.name.replace('台', '臺') == n } }
            if (shape != null) { val m = v.place(shape.label.second, shape.label.first); if (m.x in 0f..W.toFloat() && m.y in 0f..h.toFloat()) { p.color = 0x553B93FF; k.drawCircle(m.x, m.y, 30f, p); p.color = -1; k.drawCircle(m.x, m.y, 18f, p); p.color = 0xFF2D86FF.toInt(); k.drawCircle(m.x, m.y, 12.5f, p) } }
            k.restore()
        }
        if (quake != null) { val box = RectF(56f, low, W - 56f, low + panel); p.shader = LinearGradient(0f, box.top, 0f, box.bottom, if (dark) 0xFF26282C.toInt() else -1, if (dark) 0xFF17191C.toInt() else 0xFFF4F9FB.toInt(), Shader.TileMode.CLAMP); if (!dark) p.setShadowLayer(26f, 0f, 10f, 0x26335773); k.drawRoundRect(box, 58f, 58f, p); p.clearShadowLayer()
            p.style = Paint.Style.STROKE; p.strokeWidth = 2f; p.shader = LinearGradient(0f, box.top, 0f, box.bottom, if (dark) 0x80FFFFFF.toInt() else -1, if (dark) 0x26FFFFFF else 0x22335773, Shader.TileMode.CLAMP); k.drawRoundRect(box, 58f, 58f, p); p.style = Paint.Style.FILL; p.shader = null
            val grade = county?.let { quake.grades[it] }; var x = box.left + 44f
            if (grade != null) { val t = RectF(box.left + 34f, box.top + 34f, box.left + 34f + 164f, box.bottom - 34f); val f = ShakingInk.grade(grade, true); val d = f.copy(red = f.red * .86f, green = f.green * .82f, blue = f.blue * .8f); p.shader = LinearGradient(0f, t.top, 0f, t.bottom, f.toArgb(), d.toArgb(), Shader.TileMode.CLAMP); k.drawRoundRect(t, 42f, 42f, p); p.shader = null
                val s = label(grade); p.typeface = BOLD; p.textSize = if (s.length > 1) 74f else 108f; p.color = ShakingInk.on(d).toArgb(); k.drawText(s, t.centerX() - p.measureText(s) / 2, t.centerY() - (p.fontMetrics.ascent + p.fontMetrics.descent) / 2, p); x = t.right + 36f }
            val wide = box.right - 36f - x
            words(if (grade != null) trd(if (quake.measured) "我這裡的震度" else "我這裡的推算震度") else trd("剛剛的地震"), x, box.top + 78f, 34f, soft, wide = wide)
            words(trd(quake.place) + (quake.magnitude?.let { " " + trd("規模") + " %.1f".format(java.util.Locale.ROOT, it) } ?: ""), x, box.top + 134f, 46f, ink, BOLD, wide)
            val line = listOfNotNull(quake.at?.let { DateTimeFormatter.ofPattern("yyyy/MM/dd HH:mm").withZone(ZONE).format(Instant.ofEpochMilli(it)) }, quake.depthKm?.let { trd("深度") + " " + SeismicDisplayFormat.depth(it) }).joinToString(" · "); if (line.isNotEmpty()) words(line, x, box.top + 186f, 34f, soft, wide = wide) }
        words("thinn-khì", 76f, H - 52f, 38f, soft, BOLD); val sent = DateTimeFormatter.ofPattern("HH:mm").withZone(ZONE).format(Instant.ofEpochMilli(now)) + " " + trd("發送"); p.typeface = MEDIUM; p.textSize = 34f; p.color = soft; k.drawText(sent, W - 76f - p.measureText(sent), H - 54f, p)
        return b
    }

    internal fun words(quake: Quake?) = if (quake == null) trd("我平安，我這裡沒事。（thinn-khì 報平安）") else trd("我平安。剛剛${quake.place}附近發生地震，我這裡沒事。（thinn-khì 報平安）")

    /** The place the person chose or is at, as a county; null when it is not known. */
    internal fun county(c: Context): String? = SeismicUserLocation.current(c)?.name?.replace('台', '臺')?.removeSuffix("附近")?.trim()?.takeIf { it in SeismicWarningCounties.counties }

    fun open(c: Context) { runCatching { c.startActivity(intent(c)) } }
    internal fun intent(c: Context, quake: Quake? = null): Intent = Intent(c, SafeCardActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).apply { quake?.let { q ->
        putExtra("place", q.place); q.magnitude?.let { putExtra("magnitude", it) }; q.depthKm?.let { putExtra("depth", it) }; q.lat?.let { putExtra("lat", it) }; q.lon?.let { putExtra("lon", it) }; q.at?.let { putExtra("at", it) }; putExtra("measured", q.measured); putExtra("grades", pack(q.grades)) } }
    internal fun read(i: Intent): Quake? { val place = i.getStringExtra("place") ?: return null; fun d(n: String) = if (i.hasExtra(n)) i.getDoubleExtra(n, Double.NaN).takeIf { it.isFinite() } else null
        return Quake(place, d("magnitude"), d("depth"), d("lat"), d("lon"), i.getLongExtra("at", 0L).takeIf { it > 0 }, unpack(i.getStringExtra("grades")), i.getBooleanExtra("measured", false)) }
    internal fun pack(g: Map<String, String>) = g.entries.joinToString(",") { it.key + "=" + it.value }
    internal fun unpack(s: String?): Map<String, String> = s.orEmpty().split(',').mapNotNull { val p = it.split('='); if (p.size == 2 && p[0] in SeismicWarningCounties.counties) SeismicWavePhysics.intensityLabel(p[1])?.let { g -> p[0] to g } else null }.toMap()

    /** Writes the picture down and lets the person choose whom to send it to; without a picture the sentence goes alone. */
    internal suspend fun send(a: Activity, quake: Quake?) {
        val night = a.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES; val now = SeismicClock.now()
        val uri = withContext(Dispatchers.Default) { runCatching { val b = draw(a, quake, county(a), now, night); val dir = File(a.cacheDir, "share").apply { mkdirs() }; val f = File(dir, "thinn-khi-safe.png"); f.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }; b.recycle(); FileProvider.getUriForFile(a, "${a.packageName}.update.files", f) }.getOrNull() }
        val send = Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_TEXT, words(quake)); if (uri == null) send.type = "text/plain" else { send.type = "image/png"; send.putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION); send.clipData = android.content.ClipData.newRawUri("", uri) }
        runCatching { a.startActivity(Intent.createChooser(send, trd("報平安")).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)) }
    }
}

/** Draws the card and opens the choice of whom to send it to; it has no page of its own. */
class SafeCardActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) { super.onCreate(savedInstanceState); if (savedInstanceState != null) { finish(); return }
        lifecycleScope.launch { SafeCard.send(this@SafeCardActivity, SafeCard.read(intent) ?: RecentEarthquakeNoticeStore.current(this@SafeCardActivity)?.let(SafeCard::of)); finish() } }
}

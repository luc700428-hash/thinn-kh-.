package io.atmos.weather.earthquake

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.atmos.weather.location.Region
import io.atmos.weather.ui.AppText as Text
import io.atmos.weather.ui.ThinnOpticalMaterial
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.URL
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import javax.net.ssl.HttpsURLConnection
import kotlin.math.roundToInt

/**
 * 地震 outside Taiwan. Japan: 気象庁の地震情報 (震度) through the P2P地震情報 open API; everywhere:
 * the USGS worldwide list, nearest first within 2,000 km, then the world's largest. These are
 * reports after the fact — there is no public early-warning feed for most countries, and the page
 * says so plainly instead of pretending.
 */
object WorldQuakes {
    data class Quake(val place: String, val at: Instant, val magnitude: Double?, val depthKm: Double?, val lat: Double, val lon: Double,
                     val shindo: String?, val url: String?, val tsunami: Boolean, val source: String)

    private fun get(url: String): String? = runCatching {
        val c = (URL(url).openConnection() as HttpsURLConnection).apply { connectTimeout = 10_000; readTimeout = 15_000; setRequestProperty("User-Agent", "thinn-khi") }
        try { check(c.responseCode == 200); c.inputStream.bufferedReader().use { it.readText() } } finally { c.disconnect() }
    }.getOrNull()

    /** USGS, magnitude 2.5+ in the past week. */
    suspend fun usgs(): List<Quake> = withContext(Dispatchers.IO) {
        val text = get("https://earthquake.usgs.gov/earthquakes/feed/v1.0/summary/2.5_week.geojson") ?: return@withContext emptyList()
        runCatching {
            val f = JSONObject(text).getJSONArray("features")
            (0 until f.length()).mapNotNull { i ->
                val o = f.getJSONObject(i); val p = o.getJSONObject("properties"); val g = o.getJSONObject("geometry").getJSONArray("coordinates")
                Quake(p.optString("place", "—"), Instant.ofEpochMilli(p.optLong("time")), p.optDouble("mag").takeIf { it.isFinite() },
                    g.optDouble(2).takeIf { it.isFinite() }, g.getDouble(1), g.getDouble(0), null, p.optString("url").ifBlank { null },
                    p.optInt("tsunami", 0) == 1, "USGS")
            }
        }.getOrDefault(emptyList())
    }

    private fun shindo(scale: Int) = when (scale) { 10 -> "1"; 20 -> "2"; 30 -> "3"; 40 -> "4"; 45 -> "5-"; 46 -> "5-"; 50 -> "5+"; 55 -> "6-"; 60 -> "6+"; 70 -> "7"; else -> null }

    /** 気象庁 earthquake information (code 551) through P2P地震情報. */
    suspend fun jma(): List<Quake> = withContext(Dispatchers.IO) {
        val text = get("https://api.p2pquake.net/v2/history?codes=551&limit=40") ?: return@withContext emptyList()
        runCatching {
            val a = JSONArray(text)
            val fmt = DateTimeFormatter.ofPattern("yyyy/MM/dd HH:mm:ss")
            (0 until a.length()).mapNotNull { i ->
                val e = a.getJSONObject(i).optJSONObject("earthquake") ?: return@mapNotNull null
                val h = e.optJSONObject("hypocenter") ?: return@mapNotNull null
                val lat = h.optDouble("latitude"); val lon = h.optDouble("longitude")
                if (!lat.isFinite() || !lon.isFinite() || lat < -90) return@mapNotNull null
                val at = runCatching { LocalDateTime.parse(e.optString("time"), fmt).atZone(ZoneId.of("Asia/Tokyo")).toInstant() }.getOrNull() ?: return@mapNotNull null
                Quake(h.optString("name", "—"), at, h.optDouble("magnitude").takeIf { it.isFinite() && it > 0 }, h.optDouble("depth").takeIf { it.isFinite() && it >= 0 },
                    lat, lon, shindo(e.optInt("maxScale", -1)), null, e.optString("domesticTsunami") !in listOf("None", "Unknown", ""), "気象庁")
            }
        }.getOrDefault(emptyList())
    }

    fun km(aLat: Double, aLon: Double, bLat: Double, bLon: Double) = io.atmos.weather.transit.RailMode.km(aLat, aLon, bLat, bLon)
}

@Composable
fun WorldQuakePage(lat: Double, lon: Double) {
    val p = MaterialTheme.colorScheme
    val uri = LocalUriHandler.current
    val japan = Region.current == Region.Area.JAPAN
    var quakes by remember { mutableStateOf<List<WorldQuakes.Quake>?>(null) }
    var refresh by remember { mutableIntStateOf(0) }
    LaunchedEffect(refresh, japan) {
        val world = WorldQuakes.usgs()
        val local = if (japan) WorldQuakes.jma() else emptyList()
        val near = world.filter { WorldQuakes.km(lat, lon, it.lat, it.lon) < 2000 }.sortedByDescending { it.at }
        val big = world.filter { (it.magnitude ?: 0.0) >= 5.5 && it !in near }.sortedByDescending { it.at }
        quakes = (local + near + big).take(60)
    }
    val clock = DateTimeFormatter.ofPattern("MM/dd HH:mm").withZone(ZoneId.systemDefault())
    LazyColumn(Modifier.fillMaxSize().background(p.background).statusBarsPadding(), contentPadding = PaddingValues(16.dp, 12.dp, 16.dp, 140.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("地震資訊", color = p.onSurface, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                    Text(if (japan) "気象庁地震情報 · USGS 全球地震" else "USGS 全球地震 · 你附近 2,000 公里內", color = p.onSurfaceVariant, fontSize = 14.sp)
                }
                Text("更新", color = p.primary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clip(RoundedCornerShape(99.dp)).clickable { quakes = null; refresh++ }.padding(horizontal = 12.dp, vertical = 6.dp))
            }
        }
        item {
            Text(if (japan) "緊急地震速報請以手機系統與日本氣象廳的推播為準；這裡顯示震後的地震資訊。"
                else "這個地區沒有公開的地震速報（預警）來源，這裡顯示的是發生後的地震報告。地震時請先保護自己。",
                color = p.onSurfaceVariant, fontSize = 14.sp, lineHeight = 20.sp,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(ThinnOpticalMaterial.surface).padding(14.dp))
        }
        val list = quakes
        if (list == null) item { Text("正在取得地震資料…", color = p.onSurfaceVariant, fontSize = 15.sp) }
        else if (list.isEmpty()) item { Text("目前沒有資料，請稍後再試。", color = p.onSurfaceVariant, fontSize = 15.sp) }
        else items(list) { q ->
            val dist = WorldQuakes.km(lat, lon, q.lat, q.lon).roundToInt()
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(ThinnOpticalMaterial.surface)
                .clickable(enabled = q.url != null) { q.url?.let { runCatching { uri.openUri(it) } } }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                val tile = q.shindo ?: q.magnitude?.let { "%.1f".format(java.util.Locale.US, it) } ?: "—"
                val strength = q.shindo?.let { it.take(1).toIntOrNull() ?: 0 } ?: (q.magnitude?.let { (it - 2).roundToInt() } ?: 0)
                Box(Modifier.size(52.dp).clip(RoundedCornerShape(14.dp)).background(when { strength >= 5 -> Color(0xFFE5484D); strength >= 4 -> Color(0xFFFF9F0A); strength >= 3 -> Color(0xFFFFD60A); else -> Color(0xFF34C759) }),
                    contentAlignment = Alignment.Center) { Text(tile, color = if (strength in 3..3) Color(0xFF2A2200) else Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold) }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(q.place, color = p.onSurface, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 2)
                    Text(listOfNotNull(clock.format(q.at), q.magnitude?.let { "M%.1f".format(java.util.Locale.US, it) }, q.depthKm?.let { "深度 ${it.roundToInt()} 公里" },
                        "距你 $dist 公里").joinToString(" · "), color = p.onSurfaceVariant, fontSize = 14.sp)
                    if (q.tsunami) Text("可能有海嘯，請注意當地官方資訊", color = Color(0xFFE5484D), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                }
                Text(if (q.shindo != null) "震度" else q.source, color = p.onSurfaceVariant, fontSize = 14.sp)
            }
        }
        item { Text("資料來源：USGS Earthquake Hazards Program" + if (japan) "、気象庁（P2P地震情報 API）" else "", color = p.onSurfaceVariant, fontSize = 14.sp) }
    }
}

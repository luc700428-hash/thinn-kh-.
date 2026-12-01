package io.atmos.weather.transit

import android.content.Context
import io.atmos.weather.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.URL
import java.net.URLEncoder
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import javax.net.ssl.HttpsURLConnection
import kotlin.math.abs

/**
 * 你搭的是哪一班車. With the station just passed and the next one (from [RailMode]), today's
 * timetable between the two (TDX, 交通部運輸資料流通服務) leaves very few candidates; the one that
 * left the first station before now and has not yet reached the second is the train. Then its own
 * stop list gives every station still to come with its scheduled time.
 *
 * Needs the TDX_CLIENT_ID / TDX_CLIENT_SECRET repository secrets (free from tdx.transportdata.tw);
 * without them, or offline, the app keeps its own estimate from position and speed.
 */
object TrainService {
    data class Stop(val station: String, val arrive: LocalTime?, val depart: LocalTime?)
    data class Train(val number: String, val type: String, val from: String, val to: String, val stops: List<Stop>)

    private const val BASE = "https://tdx.transportdata.tw/api/basic"
    private val zone: ZoneId = ZoneId.of("Asia/Taipei")
    val configured get() = BuildConfig.THINN_TDX_CLIENT_ID.isNotBlank() && BuildConfig.THINN_TDX_CLIENT_SECRET.isNotBlank()

    @Volatile private var token: Pair<String, Long>? = null

    private fun accessToken(): String? {
        token?.let { (t, until) -> if (System.currentTimeMillis() < until) return t }
        if (!configured) return null
        return runCatching {
            val c = (URL("https://tdx.transportdata.tw/auth/realms/TDXConnect/protocol/openid-connect/token").openConnection() as HttpsURLConnection).apply {
                requestMethod = "POST"; doOutput = true; connectTimeout = 10_000; readTimeout = 15_000
                setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
            }
            try {
                val body = "grant_type=client_credentials&client_id=" + URLEncoder.encode(BuildConfig.THINN_TDX_CLIENT_ID, "UTF-8") +
                    "&client_secret=" + URLEncoder.encode(BuildConfig.THINN_TDX_CLIENT_SECRET, "UTF-8")
                c.outputStream.use { it.write(body.toByteArray()) }
                check(c.responseCode == 200)
                val o = JSONObject(c.inputStream.bufferedReader().use { it.readText() })
                val t = o.getString("access_token"); val life = o.optLong("expires_in", 3600L)
                token = t to (System.currentTimeMillis() + (life - 120) * 1000L)
                t
            } finally { c.disconnect() }
        }.getOrNull()
    }

    private fun get(path: String): String? {
        val t = accessToken() ?: return null
        return runCatching {
            val c = (URL(BASE + path).openConnection() as HttpsURLConnection).apply {
                connectTimeout = 10_000; readTimeout = 20_000
                setRequestProperty("Authorization", "Bearer $t"); setRequestProperty("Accept-Encoding", "identity")
            }
            try { check(c.responseCode == 200); c.inputStream.bufferedReader().use { it.readText() } } finally { c.disconnect() }
        }.getOrNull()
    }

    /** 台 and 臺 are the same station. */
    fun norm(name: String) = name.replace('台', '臺').removeSuffix("站").trim()

    /** Every JSON object anywhere inside [any] (TDX nests differently between API versions). */
    private fun objects(any: Any?, out: MutableList<JSONObject> = mutableListOf()): List<JSONObject> {
        when (any) {
            is JSONObject -> { out += any; any.keys().forEach { objects(any.opt(it), out) } }
            is JSONArray -> for (i in 0 until any.length()) objects(any.opt(i), out)
        }
        return out
    }
    private fun parse(text: String): Any? = runCatching { if (text.trimStart().startsWith("[")) JSONArray(text) else JSONObject(text) }.getOrNull()
    private fun zh(o: JSONObject?, key: String) = o?.optJSONObject(key)?.optString("Zh_tw").orEmpty()
    private fun time(s: String?) = runCatching { s?.takeIf { it.isNotBlank() }?.let { LocalTime.parse(if (it.length == 5) "$it:00" else it) } }.getOrNull()

    /** Station name → TDX StationID for the line, cached on the phone for a month. */
    private suspend fun stations(ctx: Context, hsr: Boolean): Map<String, String> = withContext(Dispatchers.IO) {
        val file = File(ctx.filesDir, if (hsr) "tdx_hsr_stations.json" else "tdx_tra_stations.json")
        val text = file.takeIf { it.isFile && System.currentTimeMillis() - it.lastModified() < 30L * 86_400_000L }?.readText()
            ?: get(if (hsr) "/v2/Rail/THSR/Station?%24format=JSON" else "/v3/Rail/TRA/Station?%24format=JSON")?.also { runCatching { file.writeText(it) } }
            ?: return@withContext emptyMap()
        objects(parse(text)).mapNotNull { o ->
            val id = o.optString("StationID").takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val name = zh(o, "StationName").takeIf { it.isNotBlank() } ?: return@mapNotNull null
            norm(name) to id
        }.toMap()
    }

    /** Which train is between [passed] and [next] right now (null when unknown). */
    suspend fun identify(ctx: Context, hsr: Boolean, passed: String, next: String, now: ZonedDateTime = ZonedDateTime.now(zone)): Train? = withContext(Dispatchers.IO) {
        if (!configured) return@withContext null
        val ids = stations(ctx, hsr)
        val a = ids[norm(passed)] ?: return@withContext null; val b = ids[norm(next)] ?: return@withContext null
        val date = now.toLocalDate().toString()
        val text = get(if (hsr) "/v2/Rail/THSR/DailyTimetable/OD/$a/to/$b/$date?%24format=JSON" else "/v3/Rail/TRA/DailyTrainTimetable/OD/$a/to/$b/$date?%24format=JSON")
            ?: return@withContext null
        val t = now.toLocalTime()
        data class Cand(val no: String, val type: String, val from: String, val to: String, val dep: LocalTime, val arr: LocalTime)
        val cands = objects(parse(text)).mapNotNull { o ->
            // THSR: DailyTrainInfo + OriginStopTime/DestinationStopTime. TRA v3: TrainInfo + StopTimes.
            val info = o.optJSONObject("DailyTrainInfo") ?: o.optJSONObject("TrainInfo") ?: return@mapNotNull null
            val no = info.optString("TrainNo").takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val type = zh(info, "TrainTypeName").ifBlank { if (hsr) "高鐵" else "" }
            val dep: LocalTime?; val arr: LocalTime?
            val origin = o.optJSONObject("OriginStopTime"); val dest = o.optJSONObject("DestinationStopTime")
            if (origin != null && dest != null) { dep = time(origin.optString("DepartureTime")); arr = time(dest.optString("ArrivalTime")) }
            else {
                val stops = o.optJSONArray("StopTimes") ?: return@mapNotNull null
                val list = (0 until stops.length()).map { stops.getJSONObject(it) }
                dep = list.firstOrNull { it.optString("StationID") == a }?.let { time(it.optString("DepartureTime")) }
                arr = list.firstOrNull { it.optString("StationID") == b }?.let { time(it.optString("ArrivalTime")) }
            }
            if (dep == null || arr == null) null else Cand(no, type, zh(info, "StartingStationName"), zh(info, "EndingStationName"), dep, arr)
        }
        // Left the first station (up to 3 minutes late) and not yet due at the second (up to 5 minutes late).
        val running = cands.filter { !t.isBefore(it.dep.minusMinutes(1)) && !t.isAfter(it.arr.plusMinutes(5)) }
        val pick = running.minByOrNull { abs(java.time.Duration.between(it.arr, t).toMinutes()) } ?: return@withContext null
        val stopsText = get(if (hsr) "/v2/Rail/THSR/DailyTimetable/Today/TrainNo/${pick.no}?%24format=JSON" else "/v3/Rail/TRA/DailyTrainTimetable/Today/TrainNo/${pick.no}?%24format=JSON")
        val stops = stopsText?.let { st -> objects(parse(st)).filter { it.has("StationName") && (it.has("ArrivalTime") || it.has("DepartureTime")) }
            .map { Stop(zh(it, "StationName"), time(it.optString("ArrivalTime")), time(it.optString("DepartureTime"))) }
            .distinctBy { it.station } } ?: emptyList()
        Train(pick.no, pick.type, pick.from, pick.to, stops)
    }

    /** The scheduled arrival at [station] for [train], when the timetable has it. */
    fun arrival(train: Train?, station: String): LocalTime? = train?.stops?.firstOrNull { norm(it.station) == norm(station) }?.let { it.arrive ?: it.depart }

    @Suppress("unused") private fun today(): LocalDate = LocalDate.now(zone)
}

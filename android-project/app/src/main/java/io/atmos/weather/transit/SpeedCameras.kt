package io.atmos.weather.transit

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * 測速與科技執法 for 駕車模式.
 *
 * Fixed speed cameras: 內政部警政署「測速執法設置點」(1,900 points with the direction they watch and
 * the limit), built in and re-downloaded weekly. 路口科技執法, 區間測速, red-light and level-crossing
 * cameras: every county's own list plus 國道公路警察局, normalised into enforcement.csv (refreshed
 * at each release) and OpenStreetMap zones. Mobile cameras and patrol spots have no public data in Taiwan, so those are
 * the places the driver marks (kept on the phone only).
 *
 * Precision comes from three checks: the camera must watch the car's direction of travel, it must
 * lie on the line ahead (within ~40 m sideways, so a parallel street or the other carriageway does
 * not count), and on 國道/快速公路 the distance is measured along the road itself.
 */
object SpeedCameras {
    enum class Kind(val label: String) {
        SPEED("固定測速"), ZONE("區間測速"), TECH("路口科技執法"), RED_LIGHT("闖紅燈照相"), RAIL("平交道照相"), MOBILE("流動測速"), POLICE("警車常出沒")
    }

    /** [dirs]: travel bearings the camera watches, null for both ways. */
    data class Camera(val kind: Kind, val lat: Double, val lon: Double, val dirs: IntArray?, val limit: Int?, val label: String,
                      val zone: Zone? = null, val alsoRedLight: Boolean = false, val markedAt: Long = 0L, val items: String = "") {
        /** What it catches, short: "闖紅燈、不停讓行人" (at most three). */
        val catches: String get() = items.split('、', ';', '；', ',', '，').map { it.trim() }
            .filter { it.isNotEmpty() && !it.contains("執法") && !it.contains("照相") && it != "超速" }.take(3).joinToString("、")
        override fun equals(other: Any?) = other is Camera && other.kind == kind && other.lat == lat && other.lon == lon && other.label == label
        override fun hashCode() = (lat * 1e6).toInt() * 31 + (lon * 1e6).toInt() + kind.ordinal
    }
    data class Zone(val id: Int, val limit: Int, val name: String, val fromLat: Double, val fromLon: Double, val toLat: Double, val toLon: Double)

    // ---------------------------------------------------------------- parsing

    private val compass = listOf("東北" to 45, "東南" to 135, "西北" to 315, "西南" to 225, "北" to 0, "南" to 180, "東" to 90, "西" to 270)
    private fun compassAt(t: String, i: Int): Pair<Int, Int>? = compass.firstOrNull { t.startsWith(it.first, i) }?.let { it.second to it.first.length }

    /**
     * The travel bearing a camera watches from the source's wording: 北向南 / 北往南 → 180,
     * 往南 / 南向 / 南下 → 180, 北上 → 0, 西南向東北 → 45; 雙向, 南北雙向, 往某地方向 → both ways.
     */
    fun direction(raw: String): IntArray? {
        val t = raw.replace(" ", "").replace("　", "").substringBefore("(").substringBefore("（")
        // Two limits for two directions ("南向60北向70") or an unclear wording: watch both ways.
        if (t.isEmpty() || listOf("雙向", "相向", "多向", "單向").any { it in t } || t.any { it.isDigit() }) return null
        if (t.contains("北上")) return intArrayOf(0)
        if (t.contains("南下")) return intArrayOf(180)
        // Every compass word in order.
        val found = ArrayList<Pair<Int, Int>>() // (bearing, position)
        var i = 0
        while (i < t.length) { val c = compassAt(t, i); if (c != null) { found += c.first to i; i += c.second } else i++ }
        if (found.isEmpty()) return null
        if (found.size == 2) {
            val (a, ia) = found[0]; val (b, ib) = found[1]
            val between = t.substring(ia, ib)
            // "南北" / "東西" / "南北向" side by side name an axis, not a direction.
            if (!between.contains("向") && !between.contains("往") && !between.contains("至")) return null
            if (abs(((a - b + 540) % 360) - 180) < 90) return null
            return intArrayOf(b)
        }
        if (found.size == 1) return intArrayOf(found[0].first)
        return null
    }

    /** Rows of 測速執法設置點 (the file as the source publishes it). */
    fun parseMoi(text: String): List<Camera> {
        val out = ArrayList<Camera>()
        records(text.removePrefix("\uFEFF")).drop(1).forEach { f ->
            if (f.size < 9) return@forEach
            val lon = f[5].trim().toDoubleOrNull() ?: return@forEach; val lat = f[6].trim().toDoubleOrNull() ?: return@forEach
            if (lat !in 21.5..26.5 || lon !in 118.0..122.5) return@forEach
            val raw = f[7]
            val zone = raw.contains("區間")
            out += Camera(if (zone) Kind.ZONE else Kind.SPEED, lat, lon, direction(raw), f[8].trim().toIntOrNull()?.takeIf { it in 10..130 },
                f[2].trim().ifBlank { f[1] }, alsoRedLight = raw.contains("闖紅燈"))
        }
        return out
    }

    /** assets/roads/enforcement.csv: every other official list, normalised by tools/build_enforcement_asset.py. */
    fun parseUnified(text: String): List<Camera> {
        val out = ArrayList<Camera>()
        var zoneId = 0
        records(text.removePrefix("\uFEFF")).drop(1).forEach { f ->
            if (f.size < 10) return@forEach
            val lat = f[1].toDoubleOrNull() ?: return@forEach; val lon = f[2].toDoubleOrNull() ?: return@forEach
            val limit = f[4].toIntOrNull()
            val label = f[5].ifBlank { f[6] }
            val endLat = f[8].toDoubleOrNull(); val endLon = f[9].toDoubleOrNull()
            val dirs = direction(f[3])
            out += when (f[0]) {
                "ZONE" -> {
                    val zone = if (endLat != null && endLon != null && limit != null) Zone(++zoneId, limit, label, lat, lon, endLat, endLon) else null
                    // Entered from its start: watch the way toward the end when that is known.
                    val toward = zone?.let { intArrayOf(DrivingMode.bearing(lat, lon, endLat!!, endLon!!).roundToInt()) }
                    Camera(Kind.ZONE, lat, lon, if (f[3].contains("雙向") || zone == null) dirs else toward, limit, label, zone = zone, items = f[6])
                }
                "SPEED" -> Camera(Kind.SPEED, lat, lon, dirs, limit, label, items = f[6])
                "RED" -> Camera(Kind.RED_LIGHT, lat, lon, dirs, null, label, items = f[6])
                "RAIL" -> Camera(Kind.RAIL, lat, lon, null, null, label, items = "闖越平交道")
                else -> Camera(Kind.TECH, lat, lon, dirs, limit, label, alsoRedLight = f[6].contains("闖紅燈"), items = f[6])
            }
        }
        return out
    }

    /** RFC 4180 rows: quoted fields may hold commas, doubled quotes and line breaks (some official rows do). */
    internal fun records(text: String): Sequence<List<String>> = sequence {
        var row = ArrayList<String>(); val b = StringBuilder(); var q = false; var i = 0; var broken = false
        fun cell(): String { val v = b.toString().trim(); b.clear(); return if (broken) { broken = false; v.split(Regex("\\s+")).joinToString(" ") } else v }
        while (i < text.length) {
            val c = text[i]
            when {
                q && c == '"' && i + 1 < text.length && text[i + 1] == '"' -> { b.append('"'); i++ }
                c == '"' -> q = !q
                q && (c == '\n' || c == '\r') -> { b.append(' '); broken = true }
                c == ',' && !q -> row += cell()
                c == '\n' || c == '\r' -> {
                    if (c == '\r' && i + 1 < text.length && text[i + 1] == '\n') i++
                    row += cell()
                    if (row.size > 1 || row[0].isNotEmpty()) yield(row)
                    row = ArrayList()
                }
                else -> b.append(c)
            }
            i++
        }
        if (b.isNotEmpty() || row.isNotEmpty()) { row += cell(); yield(row) }
    }

    // ---------------------------------------------------------------- personal marks

    private const val MARKS = "thinn_drive_marks"
    fun marks(ctx: Context): List<Camera> {
        val now = System.currentTimeMillis()
        return ctx.getSharedPreferences(MARKS, Context.MODE_PRIVATE).getStringSet("marks", emptySet()).orEmpty().mapNotNull { s ->
            val p = s.split('|')
            runCatching {
                val at = p[4].toLong()
                if (now - at > 120L * 86_400_000L) null
                else Camera(Kind.valueOf(p[0]), p[1].toDouble(), p[2].toDouble(), intArrayOf(p[3].toInt()), null, "你標記的${Kind.valueOf(p[0]).label}", markedAt = at)
            }.getOrNull()
        }
    }
    fun mark(ctx: Context, kind: Kind, lat: Double, lon: Double, heading: Double) {
        val prefs = ctx.getSharedPreferences(MARKS, Context.MODE_PRIVATE)
        val set = prefs.getStringSet("marks", emptySet()).orEmpty().toMutableSet()
        set += "${kind.name}|${"%.6f".format(java.util.Locale.US, lat)}|${"%.6f".format(java.util.Locale.US, lon)}|${heading.roundToInt()}|${System.currentTimeMillis()}"
        prefs.edit().putStringSet("marks", set).apply()
        cached = null
    }
    fun unmark(ctx: Context, c: Camera) {
        val prefs = ctx.getSharedPreferences(MARKS, Context.MODE_PRIVATE)
        val set = prefs.getStringSet("marks", emptySet()).orEmpty().filterNot { s -> s.split('|').let { it.size > 2 && it[1].toDoubleOrNull() == c.lat && it[2].toDoubleOrNull() == c.lon } }.toSet()
        prefs.edit().putStringSet("marks", set).apply()
        cached = null
    }

    /** What the driver can report from the dashboard. */
    enum class Report(val label: String, val kind: Kind?) {
        MOBILE("流動測速", Kind.MOBILE), POLICE("警車臨檢", Kind.POLICE), NEW_CAMERA("新增測速", Kind.SPEED), GONE("已無測速", null)
    }

    private const val HIDDEN = "hidden"
    /** Places the driver said have no camera (any kind), kept 120 days. */
    private fun hidden(ctx: Context): List<Pair<Double, Double>> {
        val now = System.currentTimeMillis()
        return ctx.getSharedPreferences(MARKS, Context.MODE_PRIVATE).getStringSet(HIDDEN, emptySet()).orEmpty().mapNotNull { s ->
            val p = s.split('|'); runCatching { if (now - p[2].toLong() > 120L * 86_400_000L) null else p[0].toDouble() to p[1].toDouble() }.getOrNull()
        }
    }

    /**
     * A report from the dashboard. 流動測速, 警車 and a new camera become personal marks announced
     * like any camera from then on; "這裡沒有測速" hides [current] (the camera ahead or just
     * passed) or, without one, any camera within 60 m. The last report can be undone.
     */
    fun report(ctx: Context, r: Report, lat: Double, lon: Double, heading: Double, current: Camera?) {
        val prefs = ctx.getSharedPreferences(MARKS, Context.MODE_PRIVATE)
        if (r.kind != null) {
            mark(ctx, r.kind, lat, lon, heading)
            prefs.edit().putString("last_report", "mark|${"%.6f".format(java.util.Locale.US, lat)}|${"%.6f".format(java.util.Locale.US, lon)}").apply()
        } else {
            val target = current ?: load(ctx).near(lat, lon, 80.0).minByOrNull { Freeways.metres(lat, lon, it.lat, it.lon) }
                ?.takeIf { Freeways.metres(lat, lon, it.lat, it.lon) < 60 } ?: return
            if (target.markedAt > 0L) unmark(ctx, target)
            val entry = "${"%.6f".format(java.util.Locale.US, target.lat)}|${"%.6f".format(java.util.Locale.US, target.lon)}|${System.currentTimeMillis()}"
            prefs.edit().putStringSet(HIDDEN, prefs.getStringSet(HIDDEN, emptySet()).orEmpty() + entry).putString("last_report", "hide|$entry").apply()
        }
        cached = null
    }

    fun undoLastReport(ctx: Context) {
        val prefs = ctx.getSharedPreferences(MARKS, Context.MODE_PRIVATE)
        val last = prefs.getString("last_report", null) ?: return
        val p = last.split('|')
        if (p[0] == "mark") {
            val lat = p[1].toDoubleOrNull(); val lon = p[2].toDoubleOrNull()
            val set = prefs.getStringSet("marks", emptySet()).orEmpty()
            val newest = set.filter { s -> s.split('|').let { it.size > 4 && it[1] == p[1] && it[2] == p[2] } }.maxByOrNull { it.split('|')[4].toLongOrNull() ?: 0L }
            if (lat != null && lon != null && newest != null) prefs.edit().putStringSet("marks", set - newest).apply()
        } else prefs.edit().putStringSet(HIDDEN, prefs.getStringSet(HIDDEN, emptySet()).orEmpty() - last.removePrefix("hide|")).apply()
        prefs.edit().remove("last_report").apply()
        cached = null
    }

    /** How many places the driver has marked or hidden (shown in the report panel). */
    fun reportCount(ctx: Context): Int = marks(ctx).size + hidden(ctx).size

    // ---------------------------------------------------------------- index

    /** Cameras in 0.02° cells (about 2 km), plus their place along a freeway chain when they sit on one. */
    class Index(val all: List<Camera>, net: Freeways.Network?) {
        private val cells = HashMap<Long, MutableList<Camera>>()
        val onChain = HashMap<Camera, Freeways.Spot>()
        init {
            all.forEach { c -> cells.getOrPut(key(c.lat, c.lon)) { ArrayList() } += c }
            if (net != null) all.forEach { c ->
                val dirs = c.dirs ?: return@forEach
                dirs.asSequence().mapNotNull { d -> Freeways.match(net, c.lat, c.lon, d.toDouble(), within = 60.0) }.firstOrNull()?.let { onChain[c] = it }
            }
        }
        private fun key(lat: Double, lon: Double) = ((lat / .02).toLong() shl 32) + (lon / .02).toLong()
        fun near(lat: Double, lon: Double, metres: Double): List<Camera> {
            val r = (metres / 2000.0).toInt() + 1
            val ky = (lat / .02).toLong(); val kx = (lon / .02).toLong()
            val out = ArrayList<Camera>()
            for (dy in -r..r) for (dx in -r..r) cells[((ky + dy) shl 32) + (kx + dx)]?.let { out += it }
            return out
        }
    }

    @Volatile private var cached: Index? = null
    private const val MOI_URL = "https://opdadm.moi.gov.tw/api/v1/no-auth/resource/api/dataset/EA5E6FCD-B82D-43B7-A5CF-E9893253187E/resource/1C3D4C5D-44D4-418C-8CD8-0971D4BE9BE2/download"

    fun load(ctx: Context): Index {
        cached?.let { return it }
        val fresh = File(ctx.filesDir, "roads/speed_cameras.csv")
        val moi = (if (fresh.isFile) runCatching { parseMoi(fresh.readText()) }.getOrNull()?.takeIf { it.size > 1000 } else null)
            ?: runCatching { parseMoi(ctx.assets.open("roads/speed_cameras.csv").bufferedReader().use { it.readText() }) }.getOrDefault(emptyList())
        val freshAll = File(ctx.filesDir, "roads/enforcement.csv")
        val extra = (if (freshAll.isFile) runCatching { parseUnified(freshAll.readText()) }.getOrNull()?.takeIf { it.size > 100 } else null)
            ?: runCatching { parseUnified(ctx.assets.open("roads/enforcement.csv").bufferedReader().use { it.readText() }) }.getOrDefault(emptyList())
        val gone = hidden(ctx)
        val all = (moi + extra + marks(ctx)).filter { c -> gone.none { (la, lo) -> Freeways.metres(la, lo, c.lat, c.lon) < 30 } }
        return Index(all, Freeways.load(ctx)).also { cached = it }
    }

    /** Built every day by the repository's road-data workflow from every county's list. */
    private const val NATIONWIDE_URL = "https://github.com/luc700428-hash/thinn-kh-./releases/download/road-data/enforcement.csv"
    private const val CHECK_EVERY_MS = 12L * 3_600_000L

    private fun get(url: String): String? = runCatching {
        val c = (URL(url).openConnection() as HttpURLConnection).apply { connectTimeout = 10_000; readTimeout = 25_000; instanceFollowRedirects = true }
        try { if (c.responseCode == 200) c.inputStream.use { it.readBytes() }.takeIf { it.size < 8_000_000 }?.toString(Charsets.UTF_8) else null } finally { c.disconnect() }
    }.getOrNull()

    /**
     * Called in the background each time the app opens (at most every 12 hours): the police's
     * own fixed-camera list, and the nationwide file with every county's 科技執法 and 區間測速.
     * Each is kept only when it parses and is at least as big as most of what we have.
     */
    suspend fun refresh(ctx: Context, force: Boolean = false): Boolean = withContext(Dispatchers.IO) {
        val dir = File(ctx.filesDir, "roads").apply { mkdirs() }
        val stamp = File(dir, ".checked")
        if (!force && stamp.isFile && System.currentTimeMillis() - stamp.lastModified() < CHECK_EVERY_MS) return@withContext false
        stamp.writeText(System.currentTimeMillis().toString()); stamp.setLastModified(System.currentTimeMillis())
        var changed = false
        get(MOI_URL)?.let { text ->
            if (text.removePrefix("\uFEFF").startsWith("CityName,") && parseMoi(text).size >= 1000) { File(dir, "speed_cameras.csv").writeText(text); changed = true }
        }
        get(NATIONWIDE_URL)?.let { text ->
            val now = parseUnified(text).size
            val before = runCatching { parseUnified(ctx.assets.open("roads/enforcement.csv").bufferedReader().use { it.readText() }).size }.getOrDefault(0)
            if (text.startsWith("kind,lat,lon,") && now >= before * .7) { File(dir, "enforcement.csv").writeText(text); changed = true }
        }
        if (changed) cached = null
        changed
    }

    // ---------------------------------------------------------------- what lies ahead

    data class Alert(val camera: Camera, val metres: Double)

    private fun turn(a: Double, b: Double) = abs(((a - b + 540) % 360) - 180)
    private fun watches(c: Camera, heading: Double) = c.dirs == null || c.dirs.any { turn(it.toDouble(), heading) <= 50 }

    /**
     * The nearest enforcement point ahead within [lookahead] metres. On a freeway chain, cameras
     * assigned to the road are measured along it (and only those count); elsewhere a camera must
     * be in front and within 40 m (plus 8% of the distance, for gentle bends) of the line of travel.
     */
    fun ahead(index: Index, net: Freeways.Network?, spot: Freeways.Spot?, lat: Double, lon: Double, heading: Double, lookahead: Double): Alert? {
        if (spot != null && net != null) {
            val byId = net.chains.associateBy { it.id }
            var best: Alert? = null
            index.onChain.forEach { (c, s) ->
                // Walk from the car's chain to the camera's, the way Freeways.ahead does.
                var chain: Freeways.Chain? = spot.chain; var base = -spot.at; val seen = HashSet<Int>()
                while (chain != null && seen.add(chain.id) && base < lookahead) {
                    if (chain.id == s.chain.id) { val m = base + s.at; if (m > 0 && m <= lookahead && (best == null || m < best!!.metres)) best = Alert(c, m); break }
                    base += chain.length; chain = byId[chain.next]
                }
            }
            // Ramp and toll cameras beside the road still count when right in front.
            return best ?: straight(index, lat, lon, heading, minOf(lookahead, 400.0), freeway = true)
        }
        return straight(index, lat, lon, heading, lookahead, freeway = false)
    }

    private fun straight(index: Index, lat: Double, lon: Double, heading: Double, lookahead: Double, freeway: Boolean): Alert? {
        var best: Alert? = null
        for (c in index.near(lat, lon, lookahead)) {
            if (freeway && index.onChain.containsKey(c)) continue
            if (!watches(c, heading)) continue
            val d = Freeways.metres(lat, lon, c.lat, c.lon)
            if (d > lookahead || d < 15) continue
            val rel = Math.toRadians(turn(DrivingMode.bearing(lat, lon, c.lat, c.lon), heading))
            val along = d * cos(rel); val side = abs(d * sin(rel))
            if (along <= 0 || side > 40 + along * .08) continue
            if (best == null || along < best.metres) best = Alert(c, along)
        }
        return best
    }

    /** How far ahead to warn: about 30 seconds at this speed, 300 m to 1.5 km. */
    fun lookahead(speedKmh: Int) = (speedKmh / 3.6 * 30).coerceIn(300.0, 1500.0)

    /** Average-speed zone in progress: distance and time since its start. */
    data class ZoneRun(val zone: Zone, val startMs: Long, val metres: Double, val lastLat: Double, val lastLon: Double) {
        fun averageKmh(nowMs: Long): Int? = ((nowMs - startMs) / 1000.0).takeIf { it >= 5 }?.let { (metres / it * 3.6).roundToInt() }
    }

    /** Starts a zone when the car passes its start, follows it, ends it at the far end (or 2 km past it). */
    fun followZone(run: ZoneRun?, index: Index, lat: Double, lon: Double, nowMs: Long): ZoneRun? {
        if (run != null) {
            val moved = Freeways.metres(run.lastLat, run.lastLon, lat, lon)
            val next = run.copy(metres = run.metres + moved, lastLat = lat, lastLon = lon)
            val toEnd = Freeways.metres(lat, lon, run.zone.toLat, run.zone.toLon)
            val span = Freeways.metres(run.zone.fromLat, run.zone.fromLon, run.zone.toLat, run.zone.toLon)
            return if (toEnd < 50 || toEnd > span + 2000 || nowMs - run.startMs > 45 * 60_000L) null else next
        }
        val start = index.near(lat, lon, 200.0).firstOrNull { it.zone != null && Freeways.metres(lat, lon, it.lat, it.lon) < 45 } ?: return null
        return ZoneRun(start.zone!!, nowMs, 0.0, lat, lon)
    }

    /** The first announcement for a camera, in the chosen amount of detail. */
    fun speech(a: Alert, style: DriveSound.Style): String {
        val m = ((a.metres / 100).roundToInt() * 100).coerceAtLeast(100)
        val c = a.camera
        val normal = "注意，前方 $m 公尺，${c.kind.label}" + (c.limit?.let { "，速限 $it 公里" } ?: "") +
            when { c.kind == Kind.TECH && c.catches.isNotEmpty() -> "，${c.catches}"; c.alsoRedLight -> "，兼闖紅燈照相"; else -> "" }
        return when (style) {
            DriveSound.Style.BRIEF -> c.kind.label + (c.limit?.let { "，限速 $it" } ?: "")
            DriveSound.Style.DETAILED -> detailed(c)
            else -> normal
        }
    }

    /** The 詳細 sentences, as a dedicated radar detector words them. */
    fun detailed(c: Camera): String {
        val lim = c.limit?.let { "，限速 $it 公里" } ?: ""
        val radar = c.items.contains("雷達")
        return when (c.kind) {
            Kind.SPEED -> (if (radar) "前方有雷達測速照相" else "前方有固定測速照相") + lim
            Kind.ZONE -> "前方為區間測速路段起點" + (c.limit?.let { "，本路段速限 $it 公里，請依速限行駛" } ?: "，請依速限行駛")
            Kind.TECH -> (if (radar) "前方有雷達測速照相" else "前方有路口科技執法") +
                (c.catches.takeIf { it.isNotEmpty() }?.let { "，取締$it" } ?: "") + lim
            Kind.RED_LIGHT -> "前方有闖紅燈照相，請依號誌行駛"
            Kind.RAIL -> "前方有平交道照相，請停看聽"
            Kind.MOBILE -> "前方常有流動測速" + (c.limit?.let { "，限速 $it 公里" } ?: "，請注意車速")
            Kind.POLICE -> "前方常有警車臨檢，請注意車速"
        }
    }

    /** Near the far end of a 區間測速. */
    fun zoneEnd(z: Zone, style: DriveSound.Style, avg: Int?): String = when (style) {
        DriveSound.Style.DETAILED -> "前方為區間測速路段終點，本路段速限 ${z.limit} 公里，請依速限行駛"
        DriveSound.Style.BRIEF -> "區間終點"
        else -> "前方區間測速終點" + (avg?.let { "，平均時速 $it" } ?: "")
    }

    /** What is left of a 區間測速 at [nowMs]: metres to go, seconds you must still take, the fastest average for the rest. */
    data class ZoneLeft(val metres: Double, val waitSeconds: Int, val maxKmh: Int?)
    fun zoneLeft(run: ZoneRun, nowMs: Long): ZoneLeft {
        val span = Freeways.metres(run.zone.fromLat, run.zone.fromLon, run.zone.toLat, run.zone.toLon)
        val toGo = Freeways.metres(run.lastLat, run.lastLon, run.zone.toLat, run.zone.toLon).coerceAtMost(span)
        val elapsed = (nowMs - run.startMs) / 1000.0
        // At the limit the whole zone takes span / limit; arriving sooner means the average was too high.
        val wait = (span / (run.zone.limit / 3.6) - elapsed).roundToInt().coerceAtLeast(0)
        return ZoneLeft(toGo, wait, if (wait > 0) (toGo / wait * 3.6).roundToInt().coerceAtMost(run.zone.limit * 2) else null)
    }

    /** "前方 400 公尺，固定測速，速限 60" for the card. */
    fun speech(a: Alert): String {
        val m = ((a.metres / 100).roundToInt() * 100).coerceAtLeast(100)
        val c = a.camera
        return "前方 $m 公尺，${c.kind.label}" + (c.limit?.let { "，速限 $it" } ?: "") +
            when { c.kind == Kind.TECH && c.catches.isNotEmpty() -> "，${c.catches}"; c.alsoRedLight -> "，兼闖紅燈照相"; else -> "" }
    }
}

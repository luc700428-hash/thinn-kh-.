package io.atmos.weather.transit

import org.junit.Assert.*
import org.junit.Test
import java.io.File

class SpeedCamerasTest {
    private val net = Freeways.parse(File("src/main/assets/roads/freeways.txt").readText())
    private val moi = SpeedCameras.parseMoi(File("src/main/assets/roads/speed_cameras.csv").readText())
    private val extra = SpeedCameras.parseUnified(File("src/main/assets/roads/enforcement.csv").readText())
    private val index = SpeedCameras.Index(moi + extra, net)

    @Test fun directionsReadTheWayThePoliceWriteThem() {
        fun d(s: String) = SpeedCameras.direction(s)?.toList()
        assertEquals(listOf(180), d("北向南")); assertEquals(listOf(0), d("南往北")); assertEquals(listOf(180), d("往南"))
        assertEquals(listOf(180), d("南向")); assertEquals(listOf(0), d("北向")); assertEquals(listOf(45), d("西南向東北"))
        assertEquals(listOf(270), d("東往西(區間測速)")); assertEquals(listOf(180), d("南下車道")); assertEquals(listOf(0), d("北上方向"))
        assertEquals(listOf(90), d(" 往東"))
        listOf("雙向", "南北雙向", "東西雙向(區間測速)", "南北向", "東西向", "往大溪方向", "南向60北向70", "單向", "往南北").forEach { assertNull(it, d(it)) }
    }

    @Test fun theOfficialListIsCompleteAndOnTheMap() {
        assertTrue(moi.size > 1800)
        assertTrue(moi.all { it.lat in 21.5..26.5 && it.lon in 118.0..122.5 })
        // The source is refreshed at every release, so pick by kind, not by one name.
        val fwy = moi.filter { it.label.startsWith("國道一號南向") }
        assertTrue(fwy.size > 10)
        assertTrue(fwy.count { it.dirs?.toList() == listOf(180) } >= fwy.size * .9); assertTrue(fwy.count { (it.limit ?: 0) >= 90 } >= fwy.size * .8)
        assertTrue("freeway cameras sit on their carriageway", index.onChain.size > 120)
        assertTrue(extra.count { it.kind == SpeedCameras.Kind.ZONE } >= 10)
        // County lists: Taipei's intersection cameras, Taoyuan's and Taichung's, level crossings.
        assertTrue(extra.count { it.kind == SpeedCameras.Kind.TECH } > 300)
        assertTrue(extra.count { it.kind == SpeedCameras.Kind.TECH && it.catches.contains("闖紅燈") } > 100)
        assertTrue(extra.any { it.kind == SpeedCameras.Kind.RAIL })
        assertTrue(extra.all { it.lat in 21.5..26.5 && it.lon in 118.0..122.5 })
        assertFalse(moi.any { it.label.contains("中國") })
    }

    @Test fun noOfficialRowIsDroppedEvenWhenAFieldSpansLines() {
        // Some rows quote a field across a line break ("超速\n(東向21.4K)"); every one must still parse.
        val text = File("src/main/assets/roads/enforcement.csv").readText()
        val rows = SpeedCameras.records(text).drop(1).count { it.size >= 10 && it[1].toDoubleOrNull() != null }
        assertEquals(rows, extra.size)
        assertTrue(extra.any { it.kind == SpeedCameras.Kind.ZONE && it.label.contains("台64") })
        val rec = SpeedCameras.records("a,b\n\"x, \"\"y\"\"\n z\",2\r\nlast,3").toList()
        assertEquals(listOf(listOf("a", "b"), listOf("x, \"y\" z", "2"), listOf("last", "3")), rec)
        // Every national row with coordinates (the file also repeats its header in Chinese).
        assertEquals(SpeedCameras.records(File("src/main/assets/roads/speed_cameras.csv").readText()).count { it.size >= 9 && it[5].toDoubleOrNull() != null }, moi.size)
    }

    @Test fun onTheFreewayTheCameraAheadIsMeasuredAlongTheRoadAndOnlyForItsDirection() {
        val (cam, at) = index.onChain.entries.filter { it.key.label.startsWith("國道一號南向") && it.value.at > 1500 }.maxBy { it.value.at }.let { it.key to it.value }
        val spot = Freeways.Spot(at.chain, (at.at - 800).coerceAtLeast(0.0), 0.0)
        val p = Freeways.pointAlong(net, spot, 0.0)!!; val q = Freeways.pointAlong(net, spot, 200.0)!!
        val heading = DrivingMode.bearing(p.first, p.second, q.first, q.second)
        val car = Freeways.match(net, p.first, p.second, heading)!!
        val a = SpeedCameras.ahead(index, net, car, p.first, p.second, heading, 1500.0)!!
        assertEquals(cam, a.camera)
        assertTrue("${a.metres}", a.metres in 760.0..840.0)
        // Northbound at the same place: this southbound camera is not yours.
        val back = Freeways.match(net, p.first, p.second, (heading + 180) % 360)
        val b = SpeedCameras.ahead(index, net, back, p.first, p.second, (heading + 180) % 360, 1500.0)
        assertNotEquals(cam, b?.camera)
        // Already past it: nothing from it.
        val past = Freeways.Spot(at.chain, at.at + 50, 0.0)
        assertNotEquals(cam, SpeedCameras.ahead(index, net, past, cam.lat, cam.lon, heading, 1500.0)?.camera)
    }

    @Test fun inTownTheCameraMustWatchYourWayAndBeOnYourLine() {
        val cam = moi.first { it.dirs != null && it.label.contains("臺北市").not() && it.lat in 24.9..25.2 && !index.onChain.containsKey(it) }
        val dir = cam.dirs!![0].toDouble()
        val (lat, lon) = DrivingMode.pointAhead(cam.lat, cam.lon, (dir + 180) % 360, .3)
        val a = SpeedCameras.ahead(index, null, null, lat, lon, dir, 600.0)!!
        assertEquals(cam, a.camera); assertTrue(a.metres in 280.0..320.0)
        // Driving the other way past it: it does not watch you.
        val (lat2, lon2) = DrivingMode.pointAhead(cam.lat, cam.lon, dir, .3)
        assertNotEquals(cam, SpeedCameras.ahead(index, null, null, lat2, lon2, (dir + 180) % 360, 600.0)?.camera)
        // A parallel street 120 m to the side: not on your line.
        val (lat3, lon3) = DrivingMode.pointAhead(lat, lon, (dir + 90) % 360, .12)
        assertNotEquals(cam, SpeedCameras.ahead(index, null, null, lat3, lon3, dir, 600.0)?.camera)
    }

    @Test fun aZoneAveragesFromItsStartToItsEnd() {
        val z = extra.first { it.zone != null }.zone!!
        val d = Freeways.metres(z.fromLat, z.fromLon, z.toLat, z.toLon)
        var run = SpeedCameras.followZone(null, index, z.fromLat, z.fromLon, 0L)
        assertNotNull(run)
        // Halfway after the time 60 km/h would take.
        val mid = (z.fromLat + z.toLat) / 2 to (z.fromLon + z.toLon) / 2
        run = SpeedCameras.followZone(run, index, mid.first, mid.second, (d / 2 / (60 / 3.6) * 1000).toLong())
        assertEquals(60.0, run!!.averageKmh((d / 2 / (60 / 3.6) * 1000).toLong())!!.toDouble(), 2.0)
        assertNull(SpeedCameras.followZone(run, index, z.toLat, z.toLon, 600_000L))
    }

    @Test fun theVoiceSaysWhatAndHowFar() {
        val c = SpeedCameras.Camera(SpeedCameras.Kind.SPEED, 25.0, 121.5, intArrayOf(0), 60, "x")
        assertEquals("前方 400 公尺，固定測速，速限 60", SpeedCameras.speech(SpeedCameras.Alert(c, 380.0)))
        assertEquals(300.0, SpeedCameras.lookahead(30), .1); assertEquals(1500.0, SpeedCameras.lookahead(200), .1)
        assertEquals(916.7, SpeedCameras.lookahead(110), .1)
    }

    @Test fun theAnnouncementFollowsTheChosenStyle() {
        val cam = SpeedCameras.Camera(SpeedCameras.Kind.SPEED, 25.0, 121.5, null, 110, "國道一號南向 100K")
        val a = SpeedCameras.Alert(cam, 812.0)
        assertEquals("固定測速，限速 110", SpeedCameras.speech(a, DriveSound.Style.BRIEF))
        assertEquals("注意，前方 800 公尺，固定測速，速限 110 公里", SpeedCameras.speech(a, DriveSound.Style.NORMAL))
        assertEquals("前方有固定測速照相，限速 110 公里", SpeedCameras.speech(a, DriveSound.Style.DETAILED))
        assertEquals("前方有雷達測速照相，限速 80 公里", SpeedCameras.detailed(cam.copy(limit = 80, items = "雷達測速照相")))
        val zone = SpeedCameras.Zone(1, 80, "台64區間", 25.0, 121.5, 25.0, 121.52)
        assertEquals("前方為區間測速路段起點，本路段速限 80 公里，請依速限行駛",
            SpeedCameras.detailed(cam.copy(kind = SpeedCameras.Kind.ZONE, limit = 80, zone = zone)))
        assertEquals("前方為區間測速路段終點，本路段速限 80 公里，請依速限行駛", SpeedCameras.zoneEnd(zone, DriveSound.Style.DETAILED, 78))
        // 2 km at 80 km/h takes 90 s at least: after 30 s, 60 s are left for the remaining distance.
        val run = SpeedCameras.ZoneRun(zone, 0L, 1000.0, 25.0, 121.51)
        val left = SpeedCameras.zoneLeft(run, 30_000L)
        assertTrue("${left.waitSeconds}", left.waitSeconds in 58..64)
        assertTrue("${left.maxKmh}", left.maxKmh in 55..65)
    }

    @Test fun theAutomaticMapFollowsTheSun() {
        // Taipei, 2 Dec 2026: noon local (04:00 UTC) is day, midnight (16:00 UTC) is night.
        val noon = java.time.Instant.parse("2026-12-02T04:00:00Z").toEpochMilli()
        val midnight = java.time.Instant.parse("2026-12-02T16:00:00Z").toEpochMilli()
        assertTrue(DriveMap.sunAltitude(25.03, 121.56, noon) in 35.0..50.0)
        assertTrue(DriveMap.sunAltitude(25.03, 121.56, midnight) < -30)
        assertEquals(DriveMap.Look.DAY, DriveMap.Look.AUTO.resolve(25.03, 121.56, noon))
        assertEquals(DriveMap.Look.NIGHT, DriveMap.Look.AUTO.resolve(25.03, 121.56, midnight))
        assertEquals(DriveMap.Look.PHOTO, DriveMap.Look.PHOTO.resolve(25.03, 121.56, midnight))
    }
}

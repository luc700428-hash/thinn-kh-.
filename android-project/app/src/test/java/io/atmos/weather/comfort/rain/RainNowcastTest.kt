package io.atmos.weather.comfort.rain

import io.atmos.weather.alerts.LiveNotices
import io.atmos.weather.comfort.RainGauges
import io.atmos.weather.comfort.RainNow
import io.atmos.weather.comfort.RainSoon
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant
import java.util.zip.GZIPInputStream
import kotlin.math.abs

/**
 * 26.1.006: rain worked out from radar and gauges. The data are CWA's own of 2026-12-23 08:00, when the
 * app told somebody in Taichung 「正在下雨」 under a blue sky; the expected chances come from the
 * program the algorithm was measured with (tools/rain).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class RainNowcastTest {
    private fun open(n: String) = javaClass.classLoader!!.getResourceAsStream("rain/$n")!!
    private val frames: List<ByteArray> by lazy { val b = GZIPInputStream(open("radar.gz")).use { it.readBytes() }; val n = RainNowcast.W * RainNowcast.H; assertEquals(4 * n, b.size); List(4) { b.copyOfRange(it * n, (it + 1) * n) } }
    private val at = Instant.parse("2026-12-23T00:00:00Z")
    private val gauges by lazy { GZIPInputStream(open("gauges.csv.gz")).bufferedReader().readLines().map { l -> val f = l.split(','); RainGauges.Gauge(f[0], f[0], f[1].toDouble(), f[2].toDouble(), at, f[3].toDouble(), f[4].toDouble()) } }
    private fun cells() = gauges.map { RainNowcast.Gauge(RainNowcast.cellX(it.lon), RainNowcast.cellY(it.lat), it.past10MinMm.toFloat(), it.pastHourMm.toFloat()) }

    @Test fun givesTheSameChancesAsTheProgramItWasMeasuredWith() {
        val g = cells(); val t0 = System.nanoTime(); val m = RainNowcast.motion(frames); val e = RainNowcast.underEcho(frames[0], g); println("motion ms " + (System.nanoTime() - t0) / 1_000_000)
        val leads = floatArrayOf(10f, 30f, 60f, 120f); var worst = 0.0; var sum = 0.0; var n = 0
        open("expected.csv").bufferedReader().readLines().forEach { l -> val f = l.split(',').map { it.toDouble() }; val x = RainNowcast.cellX(f[1]); val y = RainNowcast.cellY(f[0]); val p = RainNowcast.chances(frames, m, g, x, y, leads, RainNowcast.features(frames, m, g, e, x, y, leads)); for (k in 0..3) { val d = abs(p[k] - f[2 + k]); worst = maxOf(worst, d); sum += d; n++ } }
        println("chance: worst difference $worst, mean ${sum / n}"); assertTrue("worst $worst", worst < .05); assertTrue("mean ${sum / n}", sum / n < .004)
    }

    @Test fun theBlueSkyOverTaichungIsNotCalledRain() {
        val now = at.plusSeconds(120); val wetModel = List(9) { RainSoon.Slot(now.plusSeconds(it * 900L - 120), .4, 70) }
        val o = RainNow.answer(frames, at, gauges, 24.122, 120.664, now, wetModel)
        assertFalse(o.rainingNow); assertFalse(o.maybe); assertTrue("chance now ${o.slots[0].chance}", o.slots[0].chance!! <= 10); assertNotNull(o.radarAt)
        val n = LiveNotices.rain(o, now, now); assertTrue(n == null || LiveNotices.headline(n, now) != "正在下雨")
    }

    @Test fun whereItReallyRainsItSaysSo() {
        // The wettest gauges of that hour, away from the reading itself.
        val wet = gauges.filter { it.past10MinMm >= .5 && it.pastHourMm >= 2.0 }; assertTrue("${wet.size}", wet.isNotEmpty()); val now = at.plusSeconds(420)
        val said = wet.count { RainNow.answer(frames, at, gauges, it.lat, it.lon, now, null).let { o -> o.rainingNow || o.maybe } }; assertTrue("$said of ${wet.size}", said * 3 >= wet.size * 2)
    }

    @Test fun readsThePictureLikeTheNumbersBehindIt() {
        val got = RainRadar.picture(open("picture.png").readBytes())!!; val want = frames[0]; var echo = 0; var same = 0
        for (i in got.indices) if (got[i] >= 0 || want[i] >= 0) { echo++; if (abs(got[i] - want[i]) <= 3) same++ }
        assertTrue("$same of $echo", echo > 20_000 && same > echo * .97)
    }

    @Test fun findsHowTheRainMoves() {
        // One shower that goes 4 cells east and 2 north in ten minutes.
        val f = List(4) { k -> ByteArray(RainNowcast.W * RainNowcast.H) { i -> val x = i % RainNowcast.W - (240 - 4 * k); val y = i / RainNowcast.W - (200 - 2 * k); val d = x * x + y * y + (x * y) / 3; if (d < 320) (45 - d / 9).toByte() else RainNowcast.NONE } }
        val m = RainNowcast.motion(f); val o = FloatArray(2); RainNowcast.upstream(m, 260f, 210f, 50f, o); assertEquals(240f, o[0], 2.5f); assertEquals(200f, o[1], 2.5f)
    }

    @Test fun aStrongCellOverheadCountsBeforeTheFirstGaugeTips() {
        val f = List(4) { k -> ByteArray(RainNowcast.W * RainNowcast.H) { i -> val x = i % RainNowcast.W - (RainNowcast.cellX(120.68).toInt() - 4 * k); val y = i / RainNowcast.W - RainNowcast.cellY(24.15).toInt(); val d = x * x + y * y; if (d < 200) (52 - d / 8).toByte() else RainNowcast.NONE } }
        val dry = gauges.map { it.copy(past10MinMm = 0.0, pastHourMm = 0.0) }; val o = RainNow.answer(f, at, dry, 24.15, 120.68, at.plusSeconds(300), null)
        assertTrue(o.rainingNow); assertTrue("${o.peakMmPerHour}", o.peakMmPerHour >= 15); assertNotNull(o.stopsInMin)
        // And with no gauge file at all the radar still answers.
        assertTrue(RainNow.answer(f, at, emptyList(), 24.15, 120.68, at.plusSeconds(300), null).rainingNow)
        assertFalse(RainNow.answer(f, at, emptyList(), 22.6, 120.3, at.plusSeconds(300), null).rainingNow)
    }

    @Test fun whoStandsThereIsBelieved() {
        val now = at; val slots = List(9) { RainSoon.Slot(now.plusSeconds(it * 900L), if (it in 4..6) .5 else if (it < 3) .4 else 0.0, if (it < 3) 70 else if (it in 4..6) 55 else 5) }
        val o = RainSoon.Outlook(slots, true, null, 45, 1.6, chance = 70, radarAt = at)
        val no = RainNow.correct(o, false, now)!!; assertFalse(no.rainingNow); assertEquals(30, no.startsInMin); assertTrue(no.told)
        val dry = RainSoon.Outlook(slots.map { it.copy(mm = 0.0) }, false, null, null, 0.0, chance = 5, radarAt = at)
        val yes = RainNow.correct(dry, true, now)!!; assertTrue(yes.rainingNow); assertTrue(LiveNotices.rain(yes, now, now)!!.told); assertSame(o, RainNow.correct(o, null, now))
    }

    @Test fun saysHowSureItIs() {
        val now = at; val slots = List(9) { RainSoon.Slot(now.plusSeconds(it * 900L), 0.0, 10) }
        val soon = RainSoon.Outlook(slots, false, 30, 60, 2.0, chance = 60, radarAt = at)
        assertEquals("約 30 分鐘後可能開始下小雨，機率 60%", soon.sentence()); val n = LiveNotices.rain(soon, now, now)!!; assertEquals("30 分鐘後可能下雨", LiveNotices.headline(n, now)); assertEquals("小雨，機率 60%", n.sentence)
        val near = RainSoon.Outlook(slots, false, null, null, 0.0, chance = 40, maybe = true, radarAt = at)
        assertEquals("附近有雨，這裡可能飄幾滴，機率 40%", near.sentence()); assertEquals("附近有雨", LiveNotices.headline(LiveNotices.rain(near, now, now)!!, now))
        val model = RainSoon.Outlook(slots, false, null, null, 0.0, guess = true, maybe = true); assertEquals("可能有雨", LiveNotices.headline(LiveNotices.rain(model, now, now)!!, now)); assertFalse(model.sentence().contains("正在下"))
        assertEquals("接下來兩小時不會下雨", RainSoon.Outlook(slots, false, null, null, 0.0, chance = 10, radarAt = at).sentence()); assertEquals("接下來兩小時降雨機率 35%", RainSoon.Outlook(slots, false, null, null, 0.0, chance = 35, radarAt = at).sentence())
    }

    @Test fun asksForPicturesThatExist() {
        val t = RainRadar.newest(Instant.parse("2026-12-23T00:12:00Z")); assertEquals(at, t); assertEquals("https://www.cwa.gov.tw/Data/radar/CV1_TW_1000_202612230800.png", RainRadar.address(t))
        assertEquals(at, RainRadar.newest(Instant.parse("2026-12-23T00:04:00Z"))); assertEquals(at.minusSeconds(600), RainRadar.newest(Instant.parse("2026-12-23T00:03:00Z")))
        assertTrue(RainNowcast.covers(25.04, 121.56)); assertFalse(RainNowcast.covers(35.7, 139.7))
    }

    @Test fun readsTheTwoMinuteRadar() {
        val site = FastRadar.siteFor(24.122, 120.664)!!; assertEquals("RCNT", site.id); assertEquals("RCSL", FastRadar.siteFor(25.04, 121.56)!!.id); assertEquals("RCLY", FastRadar.siteFor(22.63, 120.30)!!.id); assertNull(FastRadar.siteFor(23.57, 119.58))
        val got = FastRadar.picture(open("nantun.png").readBytes(), site)!!; val want = GZIPInputStream(open("nantun.gz")).use { it.readBytes() }; var echo = 0; var same = 0; var seen = 0; var agree = 0
        for (i in got.indices) { if (got[i] >= 0 || want[i] >= 0) { echo++; if (abs(got[i] - want[i]) <= 3) same++ }; if (want[i].toInt() != -128) { seen++; if (got[i] != FastRadar.UNSEEN) agree++ } }
        assertTrue("$same of $echo", echo > 1000 && same > echo * .95); assertTrue("$agree of $seen", agree > seen * .97)
        val list = "'CV1_RCNT_1000/CV1_RCNT_1000_20261223134139_00c70f99b8d4066070569c22.png' x 'CV1_RCNT_1000/CV1_RCNT_1000_20261223134549_aac70f99b8d4066070569c22.png' 'CV1_RCNT_3600/CV1_RCNT_3600_20261223134749_aac70f99b8d4066070569c22.png'"
        val n = FastRadar.newest(list, "RCNT")!!; assertEquals(Instant.parse("2026-12-23T05:45:49Z"), n.second); assertTrue(n.first.endsWith("134549_aac70f99b8d4066070569c22.png")); assertNull(FastRadar.newest(list, "RCSL"))
    }

    @Test fun theFastRadarMovesTheMinutesButMakesNoRain() {
        val slots = List(9) { RainSoon.Slot(at.plusSeconds(it * 900L), 0.0, 10) }; val soon = RainSoon.Outlook(slots, false, 30, 60, 2.0, chance = 60, radarAt = at)
        val o = RainNow.timed(soon, BooleanArray(60) { it in 18..40 }, at); assertEquals(18, o.startsInMin); assertEquals("約 18 分鐘後可能開始下小雨，機率 60%", o.sentence())
        assertSame(soon, RainNow.timed(soon, BooleanArray(60), at)); val dry = RainSoon.Outlook(slots, false, null, null, 0.0, chance = 10, radarAt = at); assertSame(dry, RainNow.timed(dry, BooleanArray(60) { true }, at))
        val now = RainSoon.Outlook(slots, true, null, null, 2.0, chance = 80, stopUnknown = true, radarAt = at); val end = RainNow.timed(now, BooleanArray(60) { it < 22 }, at); assertEquals(22, end.stopsInMin); assertFalse(end.stopUnknown); assertEquals("正在下小雨，約 22 分鐘後停", end.sentence())
    }

    @Test fun anEchoOnItsWayIsTimedToTheMinute() {
        // Thirty cells west of the place, moving one cell a minute: here in about half an hour less its own radius.
        val m = RainNowcast.Motion(FloatArray(1600) { 10f }, FloatArray(1600), true); val x = 220f; val y = 290f; val q = ByteArray(RainNowcast.W * RainNowcast.H) { i -> val dx = i % RainNowcast.W - (x - 30); val dy = i / RainNowcast.W - y; if (dx * dx + dy * dy <= 25f) 30 else RainNowcast.NONE }
        val over = FastRadar.passing(FastRadar.Shot(at, q), m, x, y, at.plusSeconds(120))!!; val first = over.indexOfFirst { it }; assertTrue("$first", first in 21..25); assertTrue(over.indexOfLast { it } in 31..35)
        assertNull(FastRadar.passing(FastRadar.Shot(at, ByteArray(RainNowcast.W * RainNowcast.H) { FastRadar.UNSEEN }), m, x, y, at))
    }
}

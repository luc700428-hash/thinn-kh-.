package io.atmos.weather.ui

import io.atmos.weather.radar.RadarMotionField
import io.atmos.weather.update.PlayUpdates
import org.junit.Assert.*
import org.junit.Test

/** 26.1: the continuous page motion, the version names and the shared radar motion. */
class FluidMotionTest {
    private val row = androidx.compose.ui.geometry.Rect(40f, 600f, 960f, 760f)
    private fun pose(p: Float, held: Float = 0f, x: Float = 0f, y: Float = 0f, box: androidx.compose.ui.geometry.Rect? = row, reduce: Boolean = false) = FluidMotion.pose(p, box, 1000f, 2000f, 3f, held, x, y, reduce)

    /** 2026-12-23: pages opened out of the whole row, a strip across the screen; they spread out of the spot under the finger now. */
    @Test fun aPageSpreadsOutOfTheSpotUnderTheFinger() {
        val at = androidx.compose.ui.geometry.Offset(300f, 700f); val spot = FluidMotion.spot(row, at, 3f)
        assertEquals(160f, spot.width, .01f); assertEquals(160f, spot.height, .01f); assertEquals(300f, spot.center.x, .01f)
        // At the end of a row it stays inside it; a large card gives a spot, not itself; a small icon gives a finger's width.
        assertEquals(960f, FluidMotion.spot(row, androidx.compose.ui.geometry.Offset(955f, 700f), 3f).right, .01f)
        assertEquals(FluidMotion.SPOT_MAX_DP * 3f, FluidMotion.spot(androidx.compose.ui.geometry.Rect(0f, 0f, 900f, 900f), at, 3f).width, .01f)
        assertEquals(FluidMotion.SPOT_MIN_DP * 3f, FluidMotion.spot(androidx.compose.ui.geometry.Rect(280f, 690f, 320f, 710f), at, 3f).width, .01f)
        val closed = pose(0f, box = spot)
        assertEquals(spot.left, closed.left, .1f); assertEquals(spot.bottom, closed.bottom, .1f); assertEquals(0f, closed.alpha, 0f); assertEquals(80f, closed.corners.most, .1f)
        val open = pose(1f, box = spot)
        assertEquals(0f, open.left, 0f); assertEquals(0f, open.top, 0f); assertEquals(1000f, open.right, 0f); assertEquals(2000f, open.bottom, 0f); assertEquals(1f, open.scale, 0f); assertEquals(0f, open.x, 0f); assertEquals(0f, open.y, 0f)
        assertEquals(1f, open.alpha, 0f); assertEquals(0f, open.corners.most, 0f); assertTrue(open.still)
        // Nothing jumps, the page only ever grows, and the whole width of it is in the picture at every moment.
        var last = closed
        for (i in 1..200) { val now = pose(i / 200f, box = spot); assertTrue("jump at $i", kotlin.math.abs(last.left - now.left) < 20f && kotlin.math.abs(now.bottom - last.bottom) < 45f && kotlin.math.abs(now.corners.most - last.corners.most) < 12f)
            assertTrue(now.scale >= last.scale); assertEquals(1000f * now.scale, now.width, .1f); assertEquals(now.left, now.x, .1f); assertEquals(now.top, now.y, .1f); if (i > 9) assertEquals("it is the page, not a blank drop", 1f, now.alpha, 0f); last = now }
        // As it lands it swings a little past its size and covers the screen all the while.
        val past = FluidMotion.pose(FluidMotion.Grown(1f, 1.02f), spot, androidx.compose.ui.geometry.Rect(0f, 0f, 1000f, 2000f), 3f)
        assertTrue(past.scale in 1.005f..1.02f && past.left <= 0f && past.right >= 1000f && past.top <= 0f && past.bottom >= 2000f)
        // Without a recent tap it opens from the middle; with reduced motion it only fades.
        assertEquals(500f, pose(.05f, box = null).let { (it.left + it.right) / 2 }, .5f)
        pose(.3f, reduce = true).let { assertEquals(0f, it.left, 0f); assertEquals(1000f, it.width, 0f); assertEquals(.3f, it.alpha, 0f) }
    }

    /** 2026-12-24: 「拋物線不見了」: from any place on the screen the page flies along a parabola, up and over, and home along the same one. */
    @Test fun aPageFliesAlongAParabola() {
        val whole = androidx.compose.ui.geometry.Rect(0f, 0f, 1000f, 2000f); val middle = whole.center
        for (a in listOf(120f to 1800f, 880f to 1700f, 500f to 1900f, 200f to 200f, 900f to 300f, 480f to 100f).map { androidx.compose.ui.geometry.Offset(it.first, it.second) }) {
            val p = List(101) { FluidMotion.arc(a, middle, it / 100f, whole) }; val d = middle - a; val far = d.getDistance()
            assertEquals(a, p[0]); assertTrue((p[100] - middle).getDistance() < .01f)
            val off = p.maxOf { q -> kotlin.math.abs((q.x - a.x) * d.y - (q.y - a.y) * d.x) / far }; assertTrue("a straight line from $a: $off", off > 60f)
            // A parabola: its second difference never changes.
            val bend = p[2] - p[1] * 2f + p[0]; for (i in 1..99) assertTrue((p[i + 1] - p[i] * 2f + p[i - 1] - bend).getDistance() < .01f)
        }
        val v = FluidTravel(); val seen = FluidMotion.pose(FluidMotion.Grown(.5f, .2f), FluidMotion.spot(row, androidx.compose.ui.geometry.Offset(100f, 700f), 3f), whole, 3f); assertEquals(0f, v.value, 0f)
        assertTrue("small while it flies", seen.width < 400f && seen.alpha == 1f)
    }

    /** 2026-12-23: the page's edge runs parallel to the edge of the glass on every phone, tablet and foldable, corner by corner. */
    @Test fun aPageWearsTheScreensOwnCorners() {
        val window = androidx.compose.ui.geometry.Size(1000f, 2000f); val phone = ScreenCorners(130f, 130f, 90f, 90f); val whole = androidx.compose.ui.geometry.Rect(0f, 0f, 1000f, 2000f)
        val near = FluidMotion.pose(FluidMotion.Grown(1f), null, whole, 3f, screen = phone.of(whole, window)).corners
        assertEquals(phone, near)
        // Held back it keeps them; a square screen rounds off a little instead.
        assertEquals(phone, FluidMotion.pose(FluidMotion.Grown(1f), null, whole, 3f, held = .5f, screen = phone.of(whole, window)).corners)
        assertEquals(FluidMotion.HELD_CORNER_DP * 3f, FluidMotion.pose(FluidMotion.Grown(1f), null, whole, 3f, held = .5f).corners.rb, .01f)
        // Beside a sidebar only the outer corners are the screen's; a sheet in the middle has none of them.
        assertEquals(ScreenCorners(0f, 130f, 90f, 0f), phone.of(androidx.compose.ui.geometry.Rect(300f, 0f, 1000f, 2000f), window))
        assertEquals(ScreenCorners.NONE, phone.of(androidx.compose.ui.geometry.Rect(200f, 300f, 800f, 1500f), window))
    }

    /** 2026-12-22: the back swipe used to push the whole page out to the right before it shrank. */
    @Test fun theBackSwipeHoldsThePageAndNeverPushesItAside() {
        for (x in listOf(-1000f, 0f, 1000f)) for (y in listOf(-900f, 0f, 900f)) for (i in 0..50) {
            val p = pose(1f, i / 50f, x, y)
            assertTrue("leaves the screen at $x $y ${i / 50f}", p.left >= -.01f && p.top >= -.01f && p.right <= 1000.01f && p.bottom <= 2000.01f)
            assertTrue("pushed aside", kotlin.math.abs((p.left + p.right) / 2 - 500f) <= 45f); assertTrue(p.width >= 1000f * (1f - FluidMotion.HELD) - .5f); assertEquals(1f, p.alpha, 0f)
        }
        // Let go, it carries on from exactly there into the row it came from.
        val held = pose(1f, 1f, 300f, 200f); val on = pose(.995f, 1f, 300f, 200f)
        assertTrue(kotlin.math.abs(held.left - on.left) < 14f && kotlin.math.abs(held.top - on.top) < 30f && kotlin.math.abs(held.corners.lt - on.corners.lt) < 6f)
        pose(0f, 1f, 300f, 200f).let { assertEquals(row.center.x, (it.left + it.right) / 2, .1f); assertEquals(row.center.y, (it.top + it.bottom) / 2, .1f) }
    }

    /** Tablets and foldables held sideways: the page is pulled out of what was tapped, the near side first, and ends exactly there. */
    @Test fun theLiquidPageIsDrawnIntoWhatWasTapped() {
        val page = androidx.compose.ui.geometry.Rect(0f, 0f, 2400f, 1600f); val box = androidx.compose.ui.geometry.Rect(1000f, 1200f, 1300f, 1300f)
        assertEquals(FluidWarp.Way(false, false), FluidWarp.way(box, page)); assertEquals(FluidWarp.Way(true, true), FluidWarp.way(androidx.compose.ui.geometry.Rect(20f, 700f, 200f, 800f), page))
        assertEquals(FluidWarp.Way(false, true), FluidWarp.way(androidx.compose.ui.geometry.Rect(1100f, 20f, 1300f, 100f), page))
        for ((u, v) in listOf(0f to 0f, 1f to 0f, 0f to 1f, 1f to 1f, .5f to .5f)) {
            val open = FluidWarp.point(u, v, 0f, page, box); assertEquals(2400f * u, open.x, .01f); assertEquals(1600f * v, open.y, .01f)
            val shut = FluidWarp.point(u, v, 1f, page, box); assertEquals(1000f + 300f * u, shut.x, .01f); assertEquals(1200f + 100f * v, shut.y, .01f)
        }
        // Half way it has a neck: narrow at the near end, still wide at the far one.
        fun wide(v: Float) = FluidWarp.point(1f, v, .5f, page, box).x - FluidWarp.point(0f, v, .5f, page, box).x
        assertTrue("${wide(.98f)} ${wide(.02f)}", wide(.98f) < 700f && wide(.02f) > 1500f)
        // Nothing jumps from one step to the next.
        for (v in listOf(0f, .3f, .7f, 1f)) for (i in 1..100) { val a = FluidWarp.point(0f, v, (i - 1) / 100f, page, box); val b = FluidWarp.point(0f, v, i / 100f, page, box); assertTrue((b - a).getDistance() < 90f) }
    }

    /** A frame that comes late (a page being built) must not make the motion skip the part nobody saw. */
    @Test fun theClockNeverLeaps() = kotlinx.coroutines.runBlocking {
        val times = ArrayDeque(listOf(0L, 8L, 16L, 216L, 224L).map { it * 1_000_000L })
        val clock = SteadyClock(object : androidx.compose.runtime.MonotonicFrameClock { override suspend fun <R> withFrameNanos(onFrame: (Long) -> R): R = onFrame(times.removeFirst()) })
        assertEquals(listOf(0L, 8L, 16L, 40L, 48L), List(5) { clock.withFrameNanos { it / 1_000_000L } })
    }

    @Test fun versionNamesOfTheNewSeries() {
        assertEquals("26.0.410", PlayUpdates.versionName(26000410))
        assertEquals("26.1.000", PlayUpdates.versionName(26001000))
        assertEquals("26.1.012", PlayUpdates.versionName(26001012))
        assertTrue(26001000 > 26000999)
    }

    @Test fun motionBackIsTheInverseOfTheMotionForward() {
        val columns = 9; val rows = 9; val step = 8
        val dx = FloatArray(columns * rows) { 6f }; val dy = FloatArray(columns * rows) { -3f }
        val (bx, by) = RadarMotionField.inverse(dx, dy, columns, rows, step)
        for (i in bx.indices) { assertEquals(-6f, bx[i], 1e-3f); assertEquals(3f, by[i], 1e-3f) }
    }

    /** In flight a page hovers: it casts a shadow, catches the light and is round; under the finger and once it lies there it is flat, so nothing dark ever stands in its place. */
    @Test fun aPageHoversOnlyWhileItFlies() {
        assertEquals(0f,FluidMotion.lift(0f,0f),0f);assertEquals(0f,FluidMotion.lift(.08f,0f),1e-4f);assertEquals(0f,FluidMotion.lift(1f,0f),1e-4f);assertTrue(FluidMotion.lift(.5f,0f)>.95f)
        assertTrue(FluidMotion.lift(1f,.4f)>.6f)
        var last=0f;for(n in 0..200){val l=FluidMotion.lift(n/200f,0f);assertTrue("$n",kotlin.math.abs(l-last)<.06f);last=l}
        val box=androidx.compose.ui.geometry.Rect(300f,1500f,420f,1620f)
        val half=FluidMotion.pose(.6f,box,1080f,2400f,3f);assertTrue(half.corners.most>=60f)
        assertEquals(0f,FluidMotion.pose(1f,box,1080f,2400f,3f).corners.most,0f)
    }
}

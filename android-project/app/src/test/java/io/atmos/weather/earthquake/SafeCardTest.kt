package io.atmos.weather.earthquake

import android.app.Application
import android.graphics.Bitmap
import io.atmos.weather.ui.I18n
import io.atmos.weather.ui.set
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Instant

/** 報平安 is a picture: with what is known of the earthquake, and without anything that is not. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "zh-rTW", application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SafeCardTest {
    private val c get() = RuntimeEnvironment.getApplication()
    private val at = 1_798_560_554_000L
    private fun save(b: Bitmap, name: String) { File("build/share-card").mkdirs(); File("build/share-card/$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }

    @Test fun theCard() = runBlocking {
        val e = EewIncident("a", 5, "CWA", at, "花蓮縣政府東方 15.2 公里 (位於花蓮近海)", 6.2, 18.0, 23.9, 121.75, false, false, originAtMs = at)
        for (dark in listOf(true, false)) { val b = SafeCard.draw(c, SafeCard.of(e), "臺北市", at + 60_000, dark); assertEquals(1080, b.width); assertEquals(1350, b.height); save(b, "safe-$dark"); save(SafeCard.draw(c, null, null, at, dark), "safe-bare-$dark") }
        I18n.set(c, I18n.Lang.EN); try { save(SafeCard.draw(c, SafeCard.of(e), "臺北市", at + 60_000, true), "safe-en") } finally { I18n.set(c, I18n.Lang.ZH_TW) }
    }

    @Test fun whatTheReportSaidIsKept() {
        val now = System.currentTimeMillis(); val r = EarthquakeReport("115079", Instant.ofEpochMilli(now - 60_000), "臺東縣政府東方 30 公里 (位於臺灣東部海域)", 5.4, 12.5, 22.8, 121.5, "4級", "", "", "", listOf("臺東縣地區" to "4級", "花蓮縣" to "3級"))
        RecentEarthquakeNoticeStore.save(c, r, true, now); val n = RecentEarthquakeNoticeStore.current(c, now)!!; assertEquals(mapOf("臺東縣" to "4", "花蓮縣" to "3"), n.grades); assertEquals(12.5, n.depthKm!!, 0.0); assertEquals(22.8, n.latitude!!, 0.0)
        val q = SafeCard.read(SafeCard.intent(c, SafeCard.of(n)))!!; assertEquals("臺灣東部海域", q.place); assertTrue(q.measured); assertEquals(n.grades, q.grades); assertEquals(5.4, q.magnitude!!, 0.0)
        // A warning's grades are calculated and are never passed off as measured.
        assertFalse(SafeCard.of(EewIncident("a", 5, "CWA", at, "花蓮近海", 6.2, 18.0, 23.9, 121.75, false, false)).measured); assertNull(SafeCard.read(SafeCard.intent(c)))
    }
}

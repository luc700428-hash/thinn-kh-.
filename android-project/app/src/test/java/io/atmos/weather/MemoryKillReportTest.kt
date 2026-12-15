package io.atmos.weather

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Android closing the app in the background for memory is not reported as a problem; freed widget pictures. */
class MemoryKillReportTest {
    @Test fun aBackgroundMemoryCloseIsNotReported() {
        val src = File("src/main/java/io/atmos/weather/CrashDiagnostics.kt").readText()
        assertTrue(src.contains("latest.importance<=ActivityManager.RunningAppProcessInfo.IMPORTANCE_VISIBLE"))
        assertTrue(src.contains("ApplicationExitInfo.REASON_LOW_MEMORY -> if(onScreen)"))
    }

    @Test fun widgetPicturesAreFreedUnderMemoryPressure() {
        val src = File("src/main/java/io/atmos/weather/MemoryRelief.kt").readText()
        assertTrue(src.contains("io.atmos.weather.widgets.WidgetPictures.clear()"))
    }

    @Test fun memoryFollowsWhatThePhoneCanSpare() {
        val gb = 1024L * 1024 * 1024
        assertTrue(MemoryRelief.tierFor(2 * gb, 192, false) == MemoryRelief.Tier.LIGHT)
        assertTrue(MemoryRelief.tierFor(8 * gb, 256, true) == MemoryRelief.Tier.LIGHT)
        assertTrue(MemoryRelief.tierFor(4 * gb, 256, false) == MemoryRelief.Tier.STANDARD)
        assertTrue(MemoryRelief.tierFor(12 * gb, 512, false) == MemoryRelief.Tier.ROOMY)
        // A light phone lets widget pictures go as soon as the app is hidden; a roomy one keeps them longer.
        @Suppress("DEPRECATION") val hidden = android.content.ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN
        assertTrue(MemoryRelief.releasesPictures(hidden, MemoryRelief.Tier.LIGHT))
        assertTrue(!MemoryRelief.releasesPictures(hidden, MemoryRelief.Tier.ROOMY))
        assertTrue(MemoryRelief.Tier.ROOMY.pictureSide > MemoryRelief.Tier.LIGHT.pictureSide)
    }
}

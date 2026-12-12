package io.atmos.weather

import io.atmos.weather.data.remote.conditionFromWmo
import io.atmos.weather.domain.model.GeoPoint
import io.atmos.weather.domain.model.WeatherCondition
import io.atmos.weather.location.LocationLabels
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** The Android app now takes conditions, skies, units and place names from :core (shared with the iPhone app). */
class SharedCoreBridgeTest {
    @Test fun storedConditionNamesStillRead() {
        // Widgets and caches store the enum's name; it must read back the same after the move.
        WeatherCondition.entries.forEach { assertEquals(it, WeatherCondition.valueOf(it.name)) }
        assertEquals(WeatherCondition.RAIN, conditionFromWmo(61))
        assertEquals(GeoPoint(25.0, 121.5), GeoPoint(25.0, 121.5).copy())
    }

    @Test fun placeNamesKeepTheirRules() {
        assertEquals("台灣 · 臺北市", LocationLabels.name("TW", "Taiwan, Province of China", "臺北市", null))
        assertEquals("香港", LocationLabels.name("HK", "中國", "香港特別行政區", null))
        assertEquals("台灣 · 釣魚台", LocationLabels.fallback(GeoPoint(25.75, 123.5)))
    }

    @Test fun warmedSettingsFilesAreRealOnes() {
        val sources = File("src/main/java").walkTopDown().filter { it.extension == "kt" }.joinToString("\n") { it.readText() }
        ThinnApplication.WARM_PREFERENCES.forEach { name ->
            assertTrue("$name is not a settings file the app reads", sources.contains("getSharedPreferences(\"$name\""))
        }
    }

    @Test fun composeTreatsSharedTypesAsStable() {
        val conf = File("../compose-stability.conf").readText()
        assertTrue(conf.lines().any { it.trim() == "io.atmos.weather.core.*" })
        assertTrue(File("build.gradle.kts").readText().contains("compose-stability.conf"))
    }
}

package io.atmos.weather.permission

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Google Play's prominent-disclosure rules for background location. */
class BackgroundLocationDisclosureTest {
    private val src = File("src/main/java/io/atmos/weather")

    @Test fun saysWhatIsCollectedWhenAndWhy() {
        val d = BackgroundLocationDisclosure
        // What (location data), when (closed or not in use) and why (each use) must all be said.
        assertTrue(d.BODY.contains("位置資料") && d.BODY.contains("關閉") && d.BODY.contains("沒有在使用"))
        assertTrue(d.USES.size >= 2 && d.USES.any { it.contains("地震速報") })
        assertTrue(d.PRIVACY.contains("不會出售"))
        assertTrue(d.AGREE.isNotBlank() && d.DECLINE.isNotBlank())
    }

    @Test fun isShownBeforeEveryRequest() {
        val guide = File(src, "permission/FirstRunGuide.kt").readText()
        // The checklist stops at the disclosure first; only 「同意並繼續」 asks again with disclosed = true.
        assertTrue(guide.contains("if (item == Item.BACKGROUND_LOCATION && !disclosed) { disclose = true; return }"))
        assertTrue(guide.contains("ask(Item.BACKGROUND_LOCATION, disclosed = true)"))
        val settings = File(src, "presentation/home/SettingsDiagnosticsPage.kt").readText()
        val ask = settings.indexOf("askBackground.launch(android.Manifest.permission.ACCESS_BACKGROUND_LOCATION)")
        val dialog = settings.indexOf("BackgroundLocationDisclosureDialog(")
        assertTrue(ask > 0 && dialog in 0 until ask)
        assertTrue("askBackground.launch(" + " must only appear inside the dialog's 同意",
            Regex("askBackground\\.launch\\(").findAll(settings).count() == 1)
        // No other screen asks for it on its own.
        src.walkTopDown().filter { it.extension == "kt" }.forEach { f ->
            val t = f.readText()
            if (t.contains("Manifest.permission.ACCESS_BACKGROUND_LOCATION") && (t.contains(".launch(") || t.contains("requestPermissions(")))
                assertTrue("${f.name} asks for background location without the disclosure",
                    f.name in setOf("SettingsDiagnosticsPage.kt", "OnboardingPermissions.kt"))
        }
    }
}

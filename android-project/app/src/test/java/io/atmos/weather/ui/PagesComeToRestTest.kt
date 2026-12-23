package io.atmos.weather.ui

import android.app.Application
import android.content.Context
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * What stopped 26.1.005 on the emulator: with the clock standing still half way, a page has to be at
 * rest. If anything keeps asking for another frame, waitForIdle never returns and the release waits.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "zh-rTW-w411dp-h914dp-420dpi", application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PagesComeToRestTest {
    @get:Rule val compose = createComposeRule()
    private val context: Context get() = RuntimeEnvironment.getApplication()
    @Before fun prepare() {
        org.robolectric.util.ReflectionHelpers.setStaticField(android.os.Build::class.java, "HARDWARE", "ranchu")
        compose.mainClock.autoAdvance = false
        context.getSharedPreferences("thinn_settings", 0).edit().putBoolean("reduce_motion", false).putBoolean("sound_enabled", false).commit()
        I18n.set(context, I18n.Lang.ZH_TW)
    }
    private fun frame(ms: Long = 650) { compose.mainClock.advanceTimeBy(ms); compose.waitForIdle() }

    @Test(timeout = 90_000) fun theWorldClockOpensAndCloses() {
        compose.setContent { ThinnAppTheme { AppGlassToolsPage(onBriefings = {}, onUpdates = {}, onDiagnostics = {}, onSeismic = {}) } }
        frame()
        compose.onNode(hasSetTextAction()).performTextInput("世界時鐘"); frame()
        val clock = hasText("世界時鐘") and hasClickAction() and !hasSetTextAction()
        compose.onNode(clock).performClick()
        // Every stretch of the way is a place to stand still in.
        repeat(40) { frame(32) }; frame()
        compose.onNodeWithText("東京").assertIsDisplayed()
        compose.onNodeWithText("×").performClick(); frame()
        compose.onNodeWithText("臺北").assertDoesNotExist()
        compose.onNode(hasSetTextAction()).performTextClearance(); frame()
        compose.onNodeWithText("海洋與天文").assertExists()
    }
}

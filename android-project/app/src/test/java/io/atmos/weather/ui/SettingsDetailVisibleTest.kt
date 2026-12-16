package io.atmos.weather.ui

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Duration

/**
 * Regression: the settings tab's own pages (外觀, 主題顏色, 小工具, 動態島, 語言) open inside the tabs.
 * Once fully open they must still be drawn: hiding the tabs under a detail page hid them too, and
 * people saw a blank page.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xhdpi", application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SettingsDetailVisibleTest {
    @Test fun settingsDetailInsideTheTabsStaysVisible() {
        val c = Robolectric.buildActivity(ComponentActivity::class.java).setup(); val a = c.get()
        io.atmos.weather.stillAnimations(a)
        val view = ComposeView(a)
        view.setContent {
            ThinnAppTheme {
                Box(Modifier.fillMaxSize().hiddenUnderDetail()) {
                    WorkspaceSettingsStack(nested = true, onBack = {}, root = { Box(Modifier.fillMaxSize().background(Color.Blue)) },
                        detail = { Box(Modifier.fillMaxSize().background(Color.Red)) })
                }
            }
        }
        val w = 822; val h = 1782
        val parent = FrameLayout(a).apply { addView(view, ViewGroup.LayoutParams(w, h)) }; a.setContentView(parent)
        repeat(10) {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(200))
            parent.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)); parent.layout(0, 0, w, h)
        }
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { parent.draw(Canvas(it)) }
        assertEquals(android.graphics.Color.RED, bmp.getPixel(w / 2, h / 2))
        c.pause().stop().destroy()
    }
}

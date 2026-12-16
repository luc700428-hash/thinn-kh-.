package io.atmos.weather.permission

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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import io.atmos.weather.permission.OnboardingPermissions.Item
import io.atmos.weather.ui.ThinnAppTheme
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Duration

/** The sheet that asks for what the alerts need when it is switched off. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "zh-rTW-w411dp-h891dp-mdpi", application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PermissionPromptTest {
    @Test fun showsWhenSomethingIsMissingAndRestsAfterLater() {
        val now = 10_000_000_000L
        val missing = listOf(Item.NOTIFICATIONS, Item.FULL_SCREEN)
        assertFalse(PermissionPrompt.shouldShow(emptyList(), 0L, emptySet(), now))
        assertTrue(PermissionPrompt.shouldShow(missing, 0L, emptySet(), now))
        // 之後再說: quiet for three days…
        assertFalse(PermissionPrompt.shouldShow(missing, now - 3600_000L, missing.map { it.name }.toSet(), now))
        assertTrue(PermissionPrompt.shouldShow(missing, now - PermissionPrompt.REST_MS, missing.map { it.name }.toSet(), now))
        // …unless something else went missing meanwhile.
        assertTrue(PermissionPrompt.shouldShow(missing + Item.LOCATION, now - 3600_000L, missing.map { it.name }.toSet(), now))
    }

    @Test fun backgroundLocationIsExplainedBeforeItIsAsked() {
        val src = File("src/main/java/io/atmos/weather/permission/PermissionPrompt.kt").readText()
        assertTrue(src.contains("if (item == Item.BACKGROUND_LOCATION && !disclosed) { disclose = true; return }"))
        assertTrue(src.contains("ask(Item.BACKGROUND_LOCATION, disclosed = true)"))
    }

    @Test fun theSheetDraws() {
        val c = Robolectric.buildActivity(ComponentActivity::class.java).setup(); val a = c.get()
        // The hero ripples forever; drawn still, the test takes seconds instead of minutes (and no longer runs out of memory on CI).
        a.getSharedPreferences("thinn_settings", android.content.Context.MODE_PRIVATE).edit().putBoolean("reduce_motion", true).commit()
        // The hero ripples forever. With animations at 0× (Android's 'animations off') Compose shows
        // their resting frame instead of computing frames without end, which ran CI out of memory.
        android.provider.Settings.Global.putFloat(a.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
        val view = ComposeView(a)
        view.setContent {
            ThinnAppTheme {
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF6F9CC8), Color(0xFFB98FB0))))) {
                    PermissionPromptSheet(listOf(Item.NOTIFICATIONS, Item.FULL_SCREEN, Item.BACKGROUND_LOCATION, Item.EXACT_ALARM), onClose = {}, inDialog = false)
                }
            }
        }
        val w = 411; val h = 891
        val parent = FrameLayout(a).apply { addView(view, ViewGroup.LayoutParams(w, h)) }; a.setContentView(parent)
        repeat(6) {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(200))
            parent.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)); parent.layout(0, 0, w, h)
        }
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { parent.draw(Canvas(it)) }
        File("build/card-renders").mkdirs()
        File("build/card-renders/permission-prompt.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        c.pause().stop().destroy()
    }
}

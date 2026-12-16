package io.atmos.weather.update

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.compose.ui.platform.ComposeView
import io.atmos.weather.next.NextOtaState
import io.atmos.weather.ui.IOS27AppearanceMode
import io.atmos.weather.ui.ThinnAppTheme
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.LooperMode
import java.io.File
import java.time.Duration

/** The software update page in each state, light and dark (build/update-center/). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "zh-rTW-w360dp-h800dp-mdpi", application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
class UpdateCenterRenderingTest {
    private val notes = InstalledReleaseNotes.parse("""
        <!-- THINN_INCREMENTAL_CHANGES -->
        此更新在天氣首頁加入三張新卡片：
        ### 新功能
        - 「接下來 2 小時降雨」：每 15 分鐘一根長條
        - 「熱傷害指數」：依溫度、濕度估算中暑風險
        ### 錯誤修正與改進
        - 延續修正桌面小工具文字重疊並提升流暢度，並且抓了幾隻臭蟲
        <!-- END_THINN_INCREMENTAL_CHANGES -->
    """.trimIndent())

    @Test fun everyStateRendersInLightAndDark() {
        val ctx = RuntimeEnvironment.getApplication()
        val states = listOf(
            "uptodate" to NextOtaState.UpToDate,
            "available" to NextOtaState.Available("26.0.500", emptyList()),
            "downloading" to NextOtaState.Downloading(.42f),
            "ready" to NextOtaState.ReadyToInstall,
            "failed" to NextOtaState.Failed("Google Play 下載失敗，請稍後再試。"),
            "checking" to NextOtaState.Checking,
        )
        val out = File("build/update-center").apply { mkdirs() }
        for (mode in listOf("light", "dark")) {
            IOS27AppearanceMode.update(ctx, mode)
            for ((name, state) in states) {
                val c = Robolectric.buildActivity(ComponentActivity::class.java).setup(); val a = c.get()
                io.atmos.weather.stillAnimations(a)
                val view = ComposeView(a)
                view.setContent {
                    ThinnAppTheme {
                        UpdateCenterContent(state, "26.0.410", if (state == NextOtaState.UpToDate || state == NextOtaState.Checking) null else "26.0.500",
                            18_400_000L, true, {}, {}, {}, {}, {}, false, notes, "6c8fb3c0ab", {})
                    }
                }
                val w = 360; val h = 1500
                val parent = FrameLayout(a).apply { addView(view, ViewGroup.LayoutParams(w, h)) }; a.setContentView(parent)
                repeat(4) {
                    shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(300))
                    parent.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)); parent.layout(0, 0, w, h)
                }
                val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { parent.draw(Canvas(it)) }
                File(out, "$mode-$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
                c.pause().stop().destroy()
            }
        }
        assertTrue(File(out, "dark-available.png").length() > 0)
    }
}

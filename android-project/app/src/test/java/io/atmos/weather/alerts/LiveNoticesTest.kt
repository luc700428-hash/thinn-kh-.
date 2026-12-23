package io.atmos.weather.alerts

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.compose.ui.platform.ComposeView
import io.atmos.weather.comfort.RainSoon
import io.atmos.weather.ui.IOS27AppearanceMode
import io.atmos.weather.ui.ThinnAppTheme
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
import java.time.Instant
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "zh-rTW-w380dp-h900dp-mdpi", application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
class LiveNoticesTest {
    private val zone = ZoneId.of("Asia/Taipei")
    private val now = Instant.parse("2026-12-16T12:05:00Z") // 20:05 in Taiwan
    private fun slots(vararg mm: Double) = mm.mapIndexed { i, v -> RainSoon.Slot(now.plusSeconds(i * 900L), v, null) }
    private val storm = CwaCountyHazard("大雷雨特報", "大雷雨", "臺南市", Instant.parse("2026-12-16T11:43:00Z"),
        Instant.parse("2026-12-16T13:43:00Z"), Instant.parse("2026-12-16T11:43:00Z"))

    private fun notices(): List<LiveNotices.Notice> {
        val rain = LiveNotices.rain(RainSoon.outlook(slots(0.0, 0.0, .4, .5, 0.0, 0.0, 0.0, 0.0, 0.0), now), now.minusSeconds(120), now)
        return LiveNotices.all(rain, LiveNotices.severe(listOf(storm), emptyList(), now), now)
    }

    /** 通知設定: how early and how heavy decide whether rain is announced; 「雨快停了」 only for a real stop. */
    @Test fun rainSettingsDecideTheNotification() {
        val light = slots(0.0, 0.0, .3, .3, .3, 0.0, 0.0, 0.0, 0.0) // 1.2 mm/h in 30 min
        assertEquals(30, RainSoon.decide(light, now)!!.minutes)
        assertNull(RainSoon.decide(light, now, leadMinutes = 15))           // too far ahead
        assertNull(RainSoon.decide(light, now, minMmPerHour = 4.0))         // too light for 明顯的雨以上
        val heavy = slots(0.0, 0.0, 1.0, 4.5, 2.0, 0.0, 0.0, 0.0, 0.0)
        assertEquals(30, RainSoon.decide(heavy, now, 60, 15.0)!!.minutes)  // 18 mm/h at its worst: 大雨
        // Raining now, dry in 15 minutes and staying dry: 雨快停了.
        assertEquals(15, RainSoon.stopping(slots(.5, 0.0, 0.0, 0.0, 0.0), now))
        assertNull(RainSoon.stopping(slots(.5, 0.0, .6, 0.0, 0.0), now))   // only a pause
        assertNull(RainSoon.stopping(slots(.5, .5, .5, 0.0, 0.0), now))    // stops later than 20 minutes
        // Official notices are red on the home card; our own forecast notices are not.
        val list = notices()
        assertTrue(LiveNotices.official(list.first { it.id.startsWith("cwa-") }))
        assertTrue(!LiveNotices.official(list.first { it.id == "rain" }))
        // History keeps each notice once and drops what is older than two days.
        val merged = LiveNoticeHistory.merge(emptyList(), list, now)
        assertEquals(2, LiveNoticeHistory.merge(merged, list, now).size)
        assertEquals(0, LiveNoticeHistory.merge(merged, emptyList(), now.plusSeconds(3 * 86_400L)).size)
    }

    @Test fun eachNoticeSaysWhenItStartsAndEnds() {
        val list = notices()
        assertEquals(listOf("cwa-大雷雨特報", "rain"), list.map { it.id }) // happening now comes first
        assertEquals("98 分鐘後結束", LiveNotices.countdown(list[0], now))
        assertEquals("2 小時", LiveNotices.length(list[0]))
        assertTrue(LiveNotices.countdown(list[1], now).endsWith("分鐘後開始"))
        assertNull(LiveNotices.rain(RainSoon.outlook(slots(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0), now), now, now))
        assertEquals(LiveNotices.Kind.STORM, LiveNotices.kindOf("大雷雨"))
        assertEquals(LiveNotices.Kind.RAIN, LiveNotices.kindOf("豪雨"))
        assertEquals("98 分鐘後結束", LiveNotices.headline(list[0], now))
        assertTrue(LiveNotices.headline(list[1], now).endsWith("後開始下雨"))
        // Bulletins for the county that the hazards don't cover; typhoons and quakes have their own pages.
        val b = CwaBulletin("大雷雨即時訊息", "臺南市有雷雨胞移入，請注意強降雨。持續約一小時。", listOf("臺南市"),
            now.minusSeconds(300), now.minusSeconds(300), now.plusSeconds(3600))
        val extra = LiveNotices.bulletins(listOf(b), "台南市", emptyList(), now)
        assertEquals(1, extra.size); assertEquals(LiveNotices.Kind.STORM, extra[0].kind)
        assertEquals("臺南市有雷雨胞移入，請注意強降雨。", extra[0].sentence)
        assertTrue(LiveNotices.bulletins(listOf(b), "台北市", emptyList(), now).isEmpty())
        // Official texts are tidied: no numbering, no dangling 「、」, cut at a comma when long.
        assertEquals("東北風偏強，17日上午至18日晚上新北市、桃園市、新竹縣、苗栗縣、臺中市、彰化縣、雲林縣、嘉義縣、臺南市、屏東縣…",
            LiveNotices.clean("一、概述：東北風偏強，17日上午至18日晚上新北市、桃園市、新竹縣、苗栗縣、臺中市、彰化縣、雲林縣、嘉義縣、臺南市、屏東縣、臺東縣、澎湖縣、。二、注意事項"))
        assertEquals("東北風偏強，沿海有強陣風。", LiveNotices.clean("一、概述：東北風偏強，沿海有強陣風、。"))
        val long = LiveNotices.Notice("w", LiveNotices.Kind.WIND, "陸上強風特報", "", now, now, now.plusSeconds(36 * 3600 + 34 * 60))
        assertEquals("36 小時", LiveNotices.length(long))
        // Once over, a notice leaves the list.
        assertTrue(LiveNotices.all(null, LiveNotices.severe(listOf(storm), emptyList(), now.plusSeconds(3 * 3600)), now.plusSeconds(3 * 3600)).isEmpty())
    }

    @Test fun thePageDrawsInLightAndDark() {
        val ctx = RuntimeEnvironment.getApplication()
        val out = File("build/live-notices").apply { mkdirs() }
        for (mode in listOf("light", "dark")) {
            IOS27AppearanceMode.update(ctx, mode)
            val more = notices() + listOf(
                LiveNotices.Notice("uv", LiveNotices.Kind.UV, "紫外線過量", "中午前後紫外線很強，避免曝曬，出門記得防曬。", now, now.plusSeconds(14 * 3600), now.plusSeconds(18 * 3600)),
                LiveNotices.Notice("air", LiveNotices.Kind.AIR, "空氣品質不良", "敏感族群減少戶外活動，外出記得戴口罩。", now, now, null))
            for ((name, list) in listOf("cards" to more, "calm" to emptyList(), "banner" to emptyList())) {
                val c = Robolectric.buildActivity(ComponentActivity::class.java).setup(); val a = c.get()
                io.atmos.weather.stillAnimations(a);io.atmos.weather.steadyFrames()
                val view = ComposeView(a)
                view.setContent { ThinnAppTheme {
                    if (name == "banner") androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.background(androidx.compose.ui.graphics.Color(0xFFD7EEF0)).padding(16.dp)) {
                        HomeLiveNoticesBanner(null, notices() to now) {}
                    } else LiveNoticesContent("臺南市安南區", list, now, zone) {}
                } }
                val w = 380; val h = 1700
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
        assertTrue(File(out, "dark-cards.png").length() > 0)
    }

    /** Tablets and unfolded foldables: the page fills the pane, cards stay a readable width. */
    @Test fun thePageFitsTabletsAndFoldables() {
        val out = File("build/live-notices").apply { mkdirs() }
        for ((name, size) in listOf("tablet" to (1280 to 800), "fold" to (673 to 841), "tablet-portrait" to (800 to 1280))) {
            val (w, h) = size
            val c = Robolectric.buildActivity(ComponentActivity::class.java).setup(); val a = c.get()
            io.atmos.weather.stillAnimations(a);io.atmos.weather.steadyFrames()
            val view = ComposeView(a)
            view.setContent { ThinnAppTheme {
                androidx.compose.runtime.CompositionLocalProvider(io.atmos.weather.ui.LocalWorkspaceLayout provides
                    io.atmos.weather.ui.WorkspaceLayout(w.toFloat(), h.toFloat(), 1f, device = if (name == "fold") io.atmos.weather.ui.DeviceKind.FOLDABLE else io.atmos.weather.ui.DeviceKind.TABLET)) {
                    io.atmos.weather.ui.WorkspacePageDialog({}, androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
                        LiveNoticesContent("苗栗縣苗栗市", notices(), now, zone) {}
                    }
                }
            } }
            val parent = FrameLayout(a).apply { addView(view, ViewGroup.LayoutParams(w, h)) }; a.setContentView(parent)
            repeat(4) {
                shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(300))
                parent.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)); parent.layout(0, 0, w, h)
            }
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { parent.draw(Canvas(it)) }
            File(out, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            c.pause().stop().destroy()
        }
    }
}

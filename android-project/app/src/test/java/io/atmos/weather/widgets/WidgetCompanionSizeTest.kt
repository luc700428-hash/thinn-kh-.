package io.atmos.weather.widgets

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import io.atmos.weather.widgets.game.BuddyGame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** 2026-12-24: 「小工具的Q版夥伴也太小」. How large the companion really is on each card, seen on the pixels. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "zh-rTW-w411dp-h914dp-420dpi", application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WidgetCompanionSizeTest {
    private val app: Application get() = RuntimeEnvironment.getApplication()
    /** A figure where the filmed one stands in its scene, or the filmed one itself (THINN_SHEET: a folder with IDLE.png, 6 × 6 scenes of 300). */
    private fun scene(act: String): Bitmap { System.getenv("THINN_SHEET")?.let { File(it, "$act.png") }?.takeIf { it.exists() }?.let { return BitmapFactory.decodeFile(it.path) }; val b = Bitmap.createBitmap(1800, 1800, Bitmap.Config.ARGB_8888); val c = Canvas(b); val p = android.graphics.Paint().apply { color = -0xff01 }; for (i in 0 until 36) c.drawRect(i % 6 * 300 + 90f, i / 6 * 300 + 105f, i % 6 * 300 + 210f, i / 6 * 300 + 265f, p); return b }
    private fun film(kind: Q3Resources.Kind, act: String) { val f = File(app.filesDir, "buddy3/${BuddyFrames.key(app, BuddyGame.peek(app), kind)}/$act.webp"); f.parentFile!!.mkdirs(); val s = scene(act); val (small, box) = BuddyFrames.trim(s, s.width / 6, BuddyFrames.dots(BuddyFrames.most(app))); @Suppress("DEPRECATION") f.outputStream().use { small.compress(Bitmap.CompressFormat.WEBP, 92, it) }; File(f.path + ".box").writeText(box.joinToString(" ")) }
    private fun all(v: View): List<View> = listOf(v) + (if (v is ViewGroup) (0 until v.childCount).flatMap { all(v.getChildAt(it)) } else emptyList())
    private fun data() = OpticalWidgetData("嘉義市東區", "20°", io.atmos.weather.domain.model.WeatherCondition.CLEAR, true, System.currentTimeMillis(), WidgetPresentationRules.Freshness.FRESH, "10%", "最高 26°  最低 18°", "68%", "2.8 m/s", "40", "3.2", List(6) { WidgetHour("${12 + it}:00", "${22 - it}°", "10%", it % 4, true) }, "尚未設定鬧鐘", null, "", "", "", false, 2, List(6) { WidgetDay("週四", "16–21°", "", 1, 16, 21 + it % 3) }, "", "明天 17~22°", "", null, emptyList())
    @Test fun itIsLargeOnEveryCard() { app.getSharedPreferences("thinn_settings", 0).edit().putBoolean("reduce_motion", false).putBoolean("widget_motion_enabled", true).putBoolean("widget_buddy_visible", true).commit(); BuddyFrames.forget(); val den = app.resources.displayMetrics.density; val bad = ArrayList<String>(); val d = data()
        for ((name, w, h) in listOf(Triple("wide", 360f, 170f), Triple("small", 170f, 170f))) for (kind in listOf(CardKind.HOURLY, CardKind.WEATHER, CardKind.CITY)) { val pic = cardPicture(app, kind, d, w, h, null); val spot = pic.buddy ?: continue; film(pic.buddyKind, "IDLE"); film(pic.buddyKind, "NOD"); BuddyFrames.forget()
            fun draw(say: String?): Bitmap { val v = cardRemote(app, d, pic, say, motion = true).apply(app, FrameLayout(app)); val pw = (w * den).toInt(); val ph = (h * den).toInt(); v.measure(View.MeasureSpec.makeMeasureSpec(pw, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(ph, View.MeasureSpec.EXACTLY)); v.layout(0, 0, pw, ph); val turn = all(v).filterIsInstance<android.widget.ViewFlipper>().single(); if (say == null) { val at = android.graphics.Rect(); at.set(0, 0, turn.width, turn.height); (v as ViewGroup).offsetDescendantRectToMyCoords(turn, at); if (at.left < -2 || at.top < -2 || at.right > pw + 2 || at.bottom > ph + 2) bad += "$name $kind leaves the card: $at of $pw×$ph"; if (maxOf(turn.width, turn.height) < spot.w * den * .97f) bad += "$name $kind fills ${turn.width}×${turn.height} of ${spot.w * den}"; if (turn.height < 52 * den) bad += "$name $kind only ${turn.height / den} dp tall" }; return Bitmap.createBitmap(pw, ph, Bitmap.Config.ARGB_8888).also { v.draw(Canvas(it)) } }
            val still = draw(null); val told = draw("今天也很好"); if (System.getenv("THINN_SHEET") != null) { File("build/card-renders").mkdirs(); for ((n, b) in listOf("" to still, "-say" to told)) File("build/card-renders/size-$name-$kind$n.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } } }
        assertTrue(bad.joinToString("\n"), bad.isEmpty()) }
}

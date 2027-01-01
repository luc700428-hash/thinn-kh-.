package io.atmos.weather.widgets

import android.app.Application
import android.graphics.Bitmap
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ViewFlipper
import io.atmos.weather.widgets.game.BuddyGame
import io.atmos.weather.widgets.game.BuddySave
import io.atmos.weather.widgets.game.Trait
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** 26.1.008: the companion from the game on the home screen. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h914dp-420dpi", application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class BuddyFramesTest {
    private val app: Application get() = RuntimeEnvironment.getApplication()
    private fun sheet(kind: Q3Resources.Kind, act: String, w: Int = 150, h: Int = 160) { val key = BuddyFrames.key(app, BuddyGame.peek(app), kind); val f = File(app.filesDir, "buddy3/$key/$act.webp"); f.parentFile!!.mkdirs(); val b = Bitmap.createBitmap(w * 6, h * 6, Bitmap.Config.ARGB_8888); b.eraseColor(0xFFFFC24A.toInt()); @Suppress("DEPRECATION") f.outputStream().use { b.compress(Bitmap.CompressFormat.WEBP, 90, it) }; File(f.path + ".box").writeText("0.25 0.35 0.75 0.9") }
    private fun all(v: View): List<View> = listOf(v) + (if (v is ViewGroup) (0 until v.childCount).flatMap { all(v.getChildAt(it)) } else emptyList())

    @Test fun theWidgetShowsTheVeryCompanionOfTheGame() { BuddyFrames.forget(); val kind = Q3Resources.Kind.SUN; val entry = Q3Resources.of(kind, Q3Resources.Palette.LIGHT)
        // Until it has been filmed the drawn character stands in, with everything it does.
        assertNull(BuddyFrames.remote(app, kind, null, true, 96f)); assertNotNull(buddyRemote(app, kind, entry, "你好", true, 96f).apply(app, FrameLayout(app)))
        sheet(kind, "IDLE"); val idle = buddyRemote(app, kind, entry, null, true, 96f).apply(app, FrameLayout(app)); val turn = all(idle).filterIsInstance<ViewFlipper>().single(); assertEquals(BuddyFrames.COUNT, turn.childCount); assertTrue(turn.isAutoStart)
        // Patted it answers in words, also while that act is not filmed yet.
        val pat = buddyRemote(app, kind, entry, "你好", true, 96f, 40f).apply(app, FrameLayout(app)); val told = all(pat).filterIsInstance<android.widget.ImageView>().single { it.id == io.atmos.weather.R.id.buddy3_say }; assertEquals(View.VISIBLE, told.visibility); assertTrue("the words are in it", (told.drawable as android.graphics.drawable.BitmapDrawable).bitmap.let { b -> (0 until b.width).any { x -> (b.getPixel(x, b.height / 2) and 255) < 90 && (b.getPixel(x, b.height / 2) ushr 24) > 200 } }); assertEquals(BuddyFrames.COUNT, all(pat).filterIsInstance<ViewFlipper>().single().childCount)
        // Still when motion is off: one picture and nothing that turns.
        assertTrue(all(buddyRemote(app, kind, entry, null, false, 96f).apply(app, FrameLayout(app))).none { it is ViewFlipper }) }
    @Test fun anotherFaceOrOtherClothesAreFilmedAnew() { val s = BuddySave().apply { born = true }; val k = Q3Resources.Kind.MOON; val a = BuddyFrames.key(app, s, k); assertEquals(a, BuddyFrames.key(app, BuddySave.from(s.json()), k)); s.look.set(Trait.EYE_SIZE, 1.3f); val b = BuddyFrames.key(app, s, k); assertNotEquals(a, b); s.coins += 500; assertEquals("money changes nothing", b, BuddyFrames.key(app, s, k)); assertNotEquals(b, BuddyFrames.key(app, s, Q3Resources.Kind.RAIN)) }
    /** 2026-12-24: 「會有突然整個小工具消失的Bug」. A widget may weigh one and a half screens at four bytes a dot; more and the phone throws it out whole. */
    @Test fun aWidgetIsNeverTooHeavy() { for ((w, h) in listOf(720 to 1600, 1080 to 2400, 1220 to 2712, 1440 to 3200, 1840 to 2208, 1600 to 2560)) { val most = BuddyFrames.most(w, h); assertTrue(BuddyFrames.dots(most) * 4L * BuddyFrames.COUNT <= most / 4); assertTrue(BuddyFrames.dots(most) >= 100 * 100) }
        BuddyFrames.forget(); val kind = Q3Resources.Kind.CLOUD; sheet(kind, "IDLE"); val most = BuddyFrames.most(app); fun turning(other: Long): Int = all(BuddyFrames.remote(app, kind, null, true, 80f, other = other)!!.apply(app, FrameLayout(app))).filterIsInstance<ViewFlipper>().firstOrNull()?.childCount ?: 1
        val whole = 150 * 160 * 4L * 36; assertEquals(36, turning(most * 85 / 100 - whole)); assertEquals("fewer when the card is large", 12, turning(most * 85 / 100 - whole + 1)); assertEquals("one when there is no room at all", 1, turning(most)) }
    /** The other half of it: pats only bring words; pictures added in place piled up until the widget was too heavy. */
    @Test fun aPatInPlaceBringsNoPictures() { BuddyFrames.forget(); val kind = Q3Resources.Kind.CLOUD; sheet(kind, "IDLE"); val t = File("src/main/java/io/atmos/weather/widgets/WeatherBuddyWidget.kt").takeIf { it.exists() } ?: File("app/src/main/java/io/atmos/weather/widgets/WeatherBuddyWidget.kt"); val show = t.readText().substringAfter("fun show(context").substringBefore("partiallyUpdateAppWidget"); assertFalse(show.contains("buddyRemote(")); assertTrue(show.contains("bubbleFor(context,line,side,place-SPEECH_EDGE,stand)")) }
    /** 「小工具的Q版夥伴也太小」: standing about it fills its place; acting it keeps that size and its feet on the ground. */
    @Test fun itFillsItsPlace() { val idle = floatArrayOf(.25f, .35f, .75f, .90f); val a = BuddyFrames.spot(idle, idle, 80f); assertEquals(80f, a.h, .01f); assertEquals(80f, a.y + a.h, .01f); assertEquals(40f, a.x + a.w / 2, .01f); val hop = floatArrayOf(.20f, .10f, .85f, .90f); val b = BuddyFrames.spot(idle, hop, 80f); assertEquals("the same scale", a.h / .55f, b.h / .80f, .01f); assertEquals(80f, b.y + b.h, .01f); assertTrue(b.y < 0f); val c = BuddyFrames.spot(idle, idle, 80f, 20f); assertEquals(60f, c.h, .01f); assertEquals(80f, c.y + c.h, .01f) }
    @Test fun onlyTheEmptyRestIsCutAway() { val n = 40; val s = Bitmap.createBitmap(n * 6, n * 6, Bitmap.Config.ARGB_8888); val c = android.graphics.Canvas(s); val p = android.graphics.Paint().apply { color = -0x10000 }; for (i in 0 until 36) { val x = i % 6 * n; val y = i / 6 * n; c.drawRect(x + 10f + i % 3, y + 12f, x + 24f, y + 36f, p) }; val (out, box) = BuddyFrames.trim(s, n, 99_999); assertEquals(9 / 40f, box[0], .001f); assertEquals(11 / 40f, box[1], .001f); assertEquals(25 / 40f, box[2], .001f); assertEquals(37 / 40f, box[3], .001f); assertEquals(16 * 6, out.width); assertEquals(26 * 6, out.height) }
}

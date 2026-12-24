package io.atmos.weather.widgets

import android.app.Application
import android.graphics.Bitmap
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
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
@Config(sdk = [35], application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class BuddyFramesTest {
    private val app: Application get() = RuntimeEnvironment.getApplication()
    private fun sheet(kind: Q3Resources.Kind, act: String) { val n = BuddyFrames.side(app); val key = BuddyFrames.key(app, BuddyGame.peek(app), kind); val f = File(app.filesDir, "buddy3/$key/$act.webp"); f.parentFile!!.mkdirs(); val b = Bitmap.createBitmap(n * 6, n * 6, Bitmap.Config.ARGB_8888); b.eraseColor(0xFFFFC24A.toInt()); @Suppress("DEPRECATION") f.outputStream().use { b.compress(Bitmap.CompressFormat.WEBP, 90, it) } }
    private fun all(v: View): List<View> = listOf(v) + (if (v is ViewGroup) (0 until v.childCount).flatMap { all(v.getChildAt(it)) } else emptyList())

    @Test fun theWidgetShowsTheVeryCompanionOfTheGame() { BuddyFrames.forget(); val kind = Q3Resources.Kind.SUN; val entry = Q3Resources.of(kind, Q3Resources.Palette.LIGHT)
        // Until it has been filmed the drawn character stands in, with everything it does.
        assertNull(BuddyFrames.remote(app, kind, null, true)); assertNotNull(buddyRemote(app, kind, entry, "你好", true, 96f).apply(app, FrameLayout(app)))
        sheet(kind, "IDLE"); val idle = buddyRemote(app, kind, entry, null, true, 96f).apply(app, FrameLayout(app)); val turn = all(idle).filterIsInstance<ViewFlipper>().single(); assertEquals(BuddyFrames.COUNT, turn.childCount); assertTrue(turn.isAutoStart)
        // Patted it answers in words, also while that act is not filmed yet.
        val pat = buddyRemote(app, kind, entry, "你好", true, 96f, 40f).apply(app, FrameLayout(app)); assertEquals(View.VISIBLE, all(pat).filterIsInstance<TextView>().single().visibility); assertEquals(BuddyFrames.COUNT, all(pat).filterIsInstance<ViewFlipper>().single().childCount)
        // Still when motion is off: one picture and nothing that turns.
        assertTrue(all(buddyRemote(app, kind, entry, null, false, 96f).apply(app, FrameLayout(app))).none { it is ViewFlipper }) }
    @Test fun anotherFaceOrOtherClothesAreFilmedAnew() { val s = BuddySave().apply { born = true }; val k = Q3Resources.Kind.MOON; val a = BuddyFrames.key(app, s, k); assertEquals(a, BuddyFrames.key(app, BuddySave.from(s.json()), k)); s.look.set(Trait.EYE_SIZE, 1.3f); val b = BuddyFrames.key(app, s, k); assertNotEquals(a, b); s.coins += 500; assertEquals("money changes nothing", b, BuddyFrames.key(app, s, k)); assertNotEquals(b, BuddyFrames.key(app, s, Q3Resources.Kind.RAIN)) }
    /** A widget may weigh one and a half screens at four bytes a dot; more and the launcher refuses it whole. */
    @Test fun allPicturesTogetherStayWellUnderWhatAWidgetMayWeigh() { for ((w, h) in listOf(720 to 1600, 1080 to 2400, 1220 to 2712, 1440 to 3200, 1840 to 2208, 1600 to 2560)) { val n = BuddyFrames.side(w, h); assertTrue("$w x $h: $n", n * n * 4L * BuddyFrames.COUNT <= 1.5 * w * h * 4 * .27); assertTrue(n >= 96) } }
}

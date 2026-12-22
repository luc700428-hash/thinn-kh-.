package io.atmos.weather.ui

import android.app.Activity
import android.app.Application
import android.content.Intent
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode
import java.time.Duration

/** Whatever happens to the opening film, the app behind it opens. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31, 35], application = Application::class)
@LooperMode(LooperMode.Mode.PAUSED)
class AppIntroFilmTest {
    private class Start(val activity: Activity, val page: View) {
        val content = page.parent as ViewGroup
        val film: View? get() = (0 until content.childCount).map { content.getChildAt(it) }.firstOrNull { it !== page }
    }
    private fun start(intent: Intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)): Start {
        val c = Robolectric.buildActivity(Activity::class.java, intent).create(); val a = c.get(); val page = FrameLayout(a); a.setContentView(page)
        AppIntro.attachIfAppropriate(a, intent, null); c.start().resume().visible(); idle(0); return Start(a, page)
    }
    /** On a phone the window is visible; Robolectric's says it is not, which once hid a loop that froze every phone. */
    private fun visible(v: View) {
        val info = View::class.java.getDeclaredField("mAttachInfo").apply { isAccessible = true }.get(v)!!
        info.javaClass.getDeclaredField("mWindowVisibility").apply { isAccessible = true }.setInt(info, View.VISIBLE)
        assertEquals(View.VISIBLE, v.windowVisibility)
    }
    private fun idle(ms: Long) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))
    @After fun reset() { AppIntro.playing.value = false }

    @Test fun aPhoneThatCannotPlayItOpensAnyway() {
        val s = start(); assertNotNull(s.film); assertTrue(AppIntro.playing.value)
        idle(2_700); assertNull(s.film); assertFalse(AppIntro.playing.value); assertEquals(1f, s.page.alpha, 0f)
    }
    @Test fun aTapOpensTheAppAtOnce() {
        val s = start(); s.film!!.performClick(); idle(10); assertNull(s.film); assertEquals(1f, s.page.alpha, 0f); assertFalse(AppIntro.playing.value)
    }
    @Test fun alertsAndLinksNeverWait() {
        val s = start(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).putExtra("open_live", true)); assertNull(s.film); assertEquals(1f, s.page.alpha, 0f); assertFalse(AppIntro.playing.value)
    }

    /**
     * 26.1.002 and 26.1.003 froze here, on every start with the film: taking the film off the window tells it
     * that it is no longer visible, and it answered by taking itself off again, and again, thousands deep
     * (the phone's own freeze records of 2026-12-22 show the loop 1997 times). It comes off once.
     */
    @Test fun theFilmIsTakenOffExactlyOnce() {
        for (way in listOf("cannot play", "tap", "app left", "tap after it showed")) {
            val s = start(); val film = s.film!!; var off = 0; visible(film)
            // Counts every time it is told that it leaves the window: on the faulty versions once per turn of the loop.
            film.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: View) = Unit
                override fun onViewDetachedFromWindow(v: View) { off++ }
            })
            if (way == "tap after it showed") film.javaClass.getDeclaredField("shown").apply { isAccessible = true }.setBoolean(film, true)
            idle(700)
            val from = System.nanoTime()
            when (way) { "cannot play" -> idle(2_300); "app left" -> { film.performClick(); film.dispatchWindowVisibilityChanged(View.GONE); idle(1_000) }; else -> { film.performClick(); idle(4_000) } }
            assertNull("$way: still there", s.film); assertEquals("$way: taken off again and again", 1, off)
            assertTrue("$way took ${(System.nanoTime() - from) / 1_000_000} ms", System.nanoTime() - from < 3_000_000_000L)
            assertFalse(AppIntro.playing.value)
        }
    }

    /** A start that never got past the film: the next one opens directly, and after two the film stays off. */
    @Test fun aStartThatFrozeIsNotRepeated() {
        val prefs = org.robolectric.RuntimeEnvironment.getApplication().getSharedPreferences("guard", 0)
        fun guard(version: Int = 7) = AppIntro.Guard(prefs, version)
        assertTrue(guard().allows()); guard().begins(); guard().ended()
        assertTrue(guard().allows()); guard().begins()
        assertFalse("frozen once", guard().allows()); assertTrue("then tried again", guard().allows()); guard().begins()
        assertFalse(guard().allows()); assertFalse("off after two", guard().allows()); assertFalse(guard().allows())
        assertTrue("a new version starts afresh", guard(8).allows())
    }
    @Test fun aFilmThatEndedLeavesNothingBehind() {
        val s = start(); idle(3_000); assertNull(s.film)
        assertFalse(s.activity.getSharedPreferences("thinn_settings", 0).getBoolean("app_intro_open", false))
        assertNotNull(start().film)
    }
}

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

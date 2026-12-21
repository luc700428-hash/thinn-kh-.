package io.atmos.weather.widgets

import android.app.Application
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * r142: a pat on the widget buddy shows even when the widget redraw comes late. Before, the 3.2 s
 * were counted from the tap, and WorkManager often started the redraw after that, so the buddy
 * neither hopped nor answered.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35],application=Application::class)
class BuddyReactionTimingTest {
    private val ctx get()=RuntimeEnvironment.getApplication()
    @Before fun clear(){ctx.getSharedPreferences("thinn_buddy_mood",0).edit().clear().commit()}

    @Test fun aLateRedrawStillShowsThePat() {
        val t0=1_000_000L
        BuddyMood.startReaction(ctx,"謝謝你摸摸我",t0)
        // The first redraw comes 6 s after the tap: the buddy answers then, for 3.2 s.
        assertEquals("謝謝你摸摸我",BuddyMood.reaction(ctx,t0+6_000))
        assertEquals("謝謝你摸摸我",BuddyMood.reaction(ctx,t0+6_000+BuddyMood.REACTION_MS-100))
        assertNull(BuddyMood.reaction(ctx,t0+6_000+BuddyMood.REACTION_MS+1))
        assertEquals(0L,BuddyMood.reactionLeft(ctx,t0+6_000+BuddyMood.REACTION_MS+1))
    }

    @Test fun aPatNobodySawExpires() {
        val t0=2_000_000L
        BuddyMood.startReaction(ctx,"嗯～",t0)
        assertNull(BuddyMood.reaction(ctx,t0+BuddyMood.SHOW_WITHIN_MS+1))
    }

    @Test fun thePatsOwnRedrawHoldsTheReactionUntilItIsDone() {
        val t0=3_000_000L
        BuddyMood.startReaction(ctx,"陪我玩！",t0)
        assertTrue(BuddyMood.holdReaction(ctx,t0+2_000))
        // However long the eight widgets take, each of them shows the reaction.
        assertEquals("陪我玩！",BuddyMood.reaction(ctx,t0+9_000))
        assertTrue(BuddyMood.reactionLeft(ctx,t0+9_000)>0L)
        BuddyMood.releaseReaction(ctx,t0+9_000)
        assertEquals("陪我玩！",BuddyMood.reaction(ctx,t0+9_000+BuddyMood.REACTION_MS-100))
        assertNull(BuddyMood.reaction(ctx,t0+9_000+BuddyMood.REACTION_MS+1))
        // Nothing to hold once it is over.
        assertFalse(BuddyMood.holdReaction(ctx,t0+20_000))
    }
}

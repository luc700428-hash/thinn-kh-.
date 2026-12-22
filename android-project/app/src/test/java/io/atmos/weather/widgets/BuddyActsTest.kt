package io.atmos.weather.widgets

import android.app.Application
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** r148: the buddy's feelings pick its acts, and each act has its catchphrase and animation. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class BuddyActsTest {
    @Test fun everyActHasLinesAndAnAnimation() {
        for (f in BuddyActs.Feeling.entries) for (a in Q3Resources.Reaction.entries) assertTrue(BuddyActs.lines(a, f).isNotEmpty())
        for (k in Q3Resources.Kind.entries) for (p in Q3Resources.Palette.entries)
            assertEquals(Q3Resources.Reaction.entries.size, Q3Resources.of(k, p).reactions.size)
    }

    @Test fun feelingsChooseFittingActsWithoutRepeating() {
        for (f in BuddyActs.Feeling.entries) for (seed in 0L until 200L) {
            val (act, line) = BuddyActs.choose(f, seed, Q3Resources.Reaction.KICK.ordinal)
            assertTrue(act in BuddyActs.pool(f)); assertTrue(line in BuddyActs.lines(act, f))
            if (BuddyActs.pool(f).any { it != Q3Resources.Reaction.KICK }) assertNotEquals(Q3Resources.Reaction.KICK, act)
        }
        val excited = (0L until 300L).map { BuddyActs.choose(BuddyActs.Feeling.SHOW_OFF, it).first }.toSet()
        assertTrue(Q3Resources.Reaction.KICK in excited && Q3Resources.Reaction.SIX_SEVEN in excited)
        assertEquals("看我浪子踢球！", BuddyActs.lines(Q3Resources.Reaction.KICK, BuddyActs.Feeling.SHOW_OFF)[0])
        val sleepy = BuddyMood.State(happy = 70f, energy = 10f)
        assertEquals(BuddyActs.Feeling.SLEEPY, BuddyActs.feeling(sleepy, null))
    }

    @Test fun aPatRemembersItsActForEveryWidget() {
        val ctx = RuntimeEnvironment.getApplication()
        val line = BuddyActs.pat(ctx)
        BuddyMood.startReaction(ctx, line)
        val act = BuddyActs.current(ctx)
        assertTrue(act in Q3Resources.Reaction.entries.indices)
        val reactions = Q3Resources.of(Q3Resources.Kind.SUN, Q3Resources.Palette.LIGHT).reactions
        assertEquals(reactions[act], q3Pick(ctx, reactions))
    }
}

package io.atmos.weather.widgets.game

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import io.atmos.weather.widgets.BuddyMood
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.random.Random

/** 26.1.007: everybody begins anew, once; stars that can be won; nothing to be had from tapping on and on. */
@RunWith(RobolectricTestRunner::class) @Config(sdk = [34])
class FreshStartTest {
    private val c: Context get() = ApplicationProvider.getApplicationContext()

    @Test fun anOldGameBeginsAnewOnceAndIsKeptAside() {
        val old = BuddySave().apply { coins = 98_765; xp = BuddyGame.startOf(50); tickets = 40; sound = false; season = 1 }
        c.getSharedPreferences("thinn_buddy_game", 0).edit().clear().apply(); BuddyGame.store(c, old)
        val s = BuddyGame.load(c)
        assertEquals(1, s.level); assertTrue(s.coins < 1000); assertFalse(s.born); assertTrue(s.again); assertFalse("the sound stays as it was set", s.sound); assertEquals(BuddyGame.SEASON, s.season)
        s.born = true; s.coins = 4321; BuddyGame.store(c, s)
        val next = BuddyGame.load(c); assertEquals("only once", 4321, next.coins); assertTrue(next.born)
    }

    @Test fun aNewPlayerIsNotToldAboutAnotherBeginning() { c.deleteSharedPreferences("thinn_buddy_game"); val s = BuddyGame.load(c); assertFalse(s.again); assertFalse(s.born) }

    @Test fun tappingOnAndOnPaysNothing() {
        val s = BuddySave().apply { today = 20_000 }
        repeat(30) { assertEquals(0, BuddyGame.pet(s).coins) }
        repeat(6) { BuddyGame.hug(s) }; repeat(5) { BuddyGame.ball(s) }; BuddyGame.sleep(s)
        s.clean = 100f; BuddyGame.bath(s); val coins = s.coins; val xp = s.xp
        repeat(50) { BuddyGame.sleep(s); BuddyGame.hug(s); BuddyGame.ball(s); BuddyGame.bath(s); BuddyGame.pet(s) }
        assertEquals(coins, s.coins); assertEquals(xp, s.xp)
    }

    @Test fun sleepRestsOnceAndWakingNever() {
        BuddyMood.anew(c); val now = 1_800_000_000_000L; repeat(9) { BuddyMood.care(c, BuddyMood.Care.PLAY, now) }
        val tired = BuddyMood.read(c).energy; BuddyMood.care(c, BuddyMood.Care.SLEEP, now); val rested = BuddyMood.read(c).energy; assertTrue(rested > tired)
        repeat(10) { BuddyMood.care(c, BuddyMood.Care.WAKE, now + 1000L * it); BuddyMood.care(c, BuddyMood.Care.SLEEP, now + 1000L * it + 500) }
        assertEquals(rested, BuddyMood.read(c).energy, .6f)
        val later = now + 5 * 3_600_000L; val before = BuddyMood.advance(BuddyMood.read(c), later).energy; BuddyMood.care(c, BuddyMood.Care.SLEEP, later); assertTrue(BuddyMood.read(c).energy > before || before >= 99f)
    }

    @Test fun threeStarsAreWithinReach() {
        var three = 0; var won = 0
        for (seed in 1..40) { val s = FightTest.hero(5); val f = Fight(Journey.stats(s), Foe(Beast.PUFF, 4), Sky.CLEAR, Journey.known(5).takeLast(3), Random(seed))
            FightTest.play(f, .6f, Random(seed)); if (!f.won) continue; won++; val x = Journey.won(s, f, Random(seed)); assertEquals(3, x.goals!!.size); assertEquals(x.stars, x.goals!!.count { it }); assertTrue(x.stars >= 1); if (x.stars == 3) three++ }
        println("three stars $three of $won won"); assertTrue("$three of $won", won >= 25 && three >= won / 2)
    }

    @Test fun whatWasLostBeforeTheFightCostsNoStar() {
        val s = FightTest.hero(5); val me = Journey.stats(s); val f = Fight(me, Foe(Beast.PUFF, 1), Sky.CLEAR, Journey.known(5).takeLast(3), Random(2), startHp = me.hp * .3f)
        FightTest.play(f, 1f, Random(2)); assertTrue(f.won); assertTrue(Journey.goals(f)[1])
    }

    @Test fun raisingShapesItAndSurvivesTheSave() {
        val s = BuddySave().apply { today = 20_000; days = 3 }
        assertNull("the evening comes later", Growth.learn(s, 2, Growth.offers(s, 2).first(), Sky.CLEAR, 9))
        for (day in 0..25) { s.today = 20_000L + day; for (part in 0..2) { val l = Growth.offers(s, part).first(); assertNotNull(Growth.learn(s, part, l, Sky.CLEAR, 21)); assertNull("once a part", Growth.learn(s, part, l, Sky.CLEAR, 21)) } }
        assertNotNull(Growth.nature(s)); assertTrue(Virtue.entries.all { Growth.help(s, it) in 0f..0.25f }); assertTrue(Virtue.entries.any { Growth.help(s, it) > 0f })
        val again = BuddySave.from(s.json()); assertArrayEquals(s.growth.points, again.growth.points); assertEquals(s.growth.nature, again.growth.nature); assertEquals(s.growth.diary.size, again.growth.diary.size)
    }

    @Test fun itGrowsWithItsLevel() { assertEquals(Age.entries.first(), Age.of(1)); assertEquals(Age.entries.last(), Age.of(80)); assertTrue(Age.entries.zipWithNext().all { (a, b) -> a.from < b.from && a.size < b.size }) }
}

package io.atmos.weather.widgets.game

import java.time.LocalDate
import java.time.ZoneId
import kotlin.random.Random
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 26.1.008: surprises, the week, the garden, dreams, wishes and talents; coins and difficulty; and that nobody loses a game again. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class NurtureTest {
    private val zone = ZoneId.of("Asia/Taipei"); private val day0 = LocalDate.of(2026, 12, 24)
    private fun at(day: Long, minute: Int) = day0.plusDays(day).atStartOfDay(zone).toInstant().toEpochMilli() + minute * 60_000L
    private fun save(day: Long = 0L) = BuddySave().apply { born = true; coins = 1000; today = day0.plusDays(day).toEpochDay(); updated = at(day, 600); full = 80f }

    /** 2026-12-24: 「這次之後就不再刪除遊戲數據」. Whoever raises this number wipes everybody's game: never again. */
    @Test fun nobodysGameIsWipedAgain() { assertEquals(3, BuddyGame.SEASON)
        val s = save().apply { xp = 12_345L; name = "小雲"; nurture.hearts = 7; nurture.talents += Talent.LEARN; nurture.plots[1].seed = Seed.MOON; live.points = 33; live.week = 9; hero.boy = true }
        val b = BuddySave.from(s.json()); assertEquals(12_345L, b.xp); assertEquals(7, b.nurture.hearts); assertTrue(Talent.LEARN in b.nurture.talents); assertEquals(Seed.MOON, b.nurture.plots[1].seed); assertEquals(33, b.live.points); assertTrue(b.hero.boy)
        // A save from before all this opens with everything it had.
        val old = org.json.JSONObject(s.json()).apply { remove("nurture"); remove("live") }.toString(); assertEquals("小雲", BuddySave.from(old).name) }

    @Test fun surprisesComeUnannouncedAndGoAgain() { var on = 0; var days = 0; val kinds = HashSet<Surprise>(); val starts = HashSet<Int>()
        for (d in 0L until 60L) { val seen = HashSet<String>(); for (m in 0 until 1440 step 5) { val l = Happenings.now(at(d, m), Sky.CLEAR, zone) ?: continue; on++; assertTrue(l.until > at(d, m) && l.from <= at(d, m)); assertTrue("at night one sleeps", m >= 360); assertTrue((l.until - l.from) / 60_000 in 50..110); if (seen.add(l.key)) { kinds += l.what; starts += ((l.from / 60_000) % 60).toInt() } }; if (seen.size >= 2) days++ }
        assertTrue("$days of 60 days have two or more", days >= 55); assertTrue("not always on: $on", on < 60 * 288 / 2); assertEquals("all of them come round", Surprise.entries.count { !it.byWeather }, kinds.size); assertTrue("at any minute", starts.size > 40)
        for ((sky, w) in listOf(Sky.RAIN to Surprise.RAINMAN, Sky.SNOW to Surprise.FLAKE, Sky.FOG to Surprise.PRINTS, Sky.STORM to Surprise.THUNDER, Sky.SAND to Surprise.KITES)) assertTrue((0 until 1440 step 5).any { Happenings.now(at(3, it), sky, zone)?.what == w }) }
    @Test fun aSurpriseIsEarnedOnceAndOnlyByWhatIsDoneWhileItLasts() { val s = save(); val l = Live(Surprise.PARTY, "k", at(0, 600), at(0, 660)); BuddyGame.count(s, "game", 5); s.live.key = "k"; s.live.from = 5; assertFalse(Happenings.ready(s, l)); BuddyGame.count(s, "game", 2); assertTrue(Happenings.ready(s, l)); assertNull("too late", Happenings.take(s, l, at(0, 661))); val h = s.nurture.hearts; assertNotNull(Happenings.take(s, l, at(0, 610))); assertEquals(h + 1, s.nurture.hearts); assertNull("only once", Happenings.take(s, l, at(0, 611)))
        val stall = Live(Surprise.STALL, "z", at(0, 600), at(0, 660)); s.live.key = "z"; val c = s.coins; Happenings.take(s, stall, at(0, 601)); assertTrue(s.coins in (c - 160)..(c - 100)) }
    @Test fun aWeekHasAThemeAndFiveSteps() { val s = save(); val th = Happenings.theme(s.today); val key = th.counts.keys.first(); repeat(200) { BuddyGame.count(s, key) }; assertEquals("no more than so much a day", Happenings.DAILY, Happenings.points(s)); assertEquals(Happenings.rungs.count { it.at <= Happenings.DAILY }, Happenings.waiting(s)); while (Happenings.waiting(s) > 0) assertNotNull(Happenings.climb(s)); assertNull(Happenings.climb(s))
        val w = Happenings.week(s.today); assertEquals("Monday begins it", java.time.DayOfWeek.MONDAY, (0L..6L).map { LocalDate.ofEpochDay(s.today + it) }.first { Happenings.week(it.toEpochDay()) != w }.dayOfWeek); assertEquals(8, (0L until 8L).map { Happenings.theme(s.today + it * 7) }.toSet().size); s.today += 7; assertEquals(0, Happenings.points(s)) }

    @Test fun theGardenGrowsAndRainWatersIt() { val s = save(); val t = at(0, 600); assertTrue(Nurture.plant(s, 0, Seed.SUN, t)); assertFalse("taken", Nurture.plant(s, 0, Seed.MOON, t)); assertNull(Nurture.pick(s, 0, t + 3_600_000L)); val p = s.nurture.plots[0]; val before = Nurture.left(s, p, t); assertEquals(1, Nurture.rain(s, t)); assertEquals("a sixth sooner", before * 5 / 6, Nurture.left(s, p, t)); assertEquals(0, Nurture.rain(s, t + 60_000L)); val got = Nurture.pick(s, 0, t + 7 * 3_600_000L)!!; assertTrue(got.first && got.points > 0); assertTrue(s.growth.points[Virtue.BRAVE.ordinal] > 0); assertNull(p.seed) }
    @Test fun aDreamTakesItsTimeAndBringsSomethingHome() { val s = save(); val t = at(0, 1300); val d = Nurture.offers(s); assertEquals(listOf(2, 4, 8), d.map { it.hours }); assertTrue(Nurture.dream(s, d[1], t)); assertFalse(Nurture.dream(s, d[0], t)); assertNull(Nurture.wake(s, t + 3 * 3_600_000L)); val w = Nurture.wake(s, t + 4 * 3_600_000L, Random(1))!!; assertTrue(w.first); assertTrue(d[1] in s.nurture.album); assertNotEquals("another one next time", d[1], Nurture.offers(s)[1]) }
    @Test fun wishesAndTalents() { val s = save(); val w = Nurture.wish(s); assertNull(Nurture.fulfil(s)); BuddyGame.count(s, w.key, w.goal); assertNotNull(Nurture.fulfil(s)); assertNull(Nurture.fulfil(s)); assertEquals(2, s.nurture.hearts); assertFalse("it needs a star", Nurture.take(s, Talent.FIRST)); Growth.teach(s, Virtue.BRAVE, 95); s.nurture.hearts = 20; assertFalse("one after the other", Nurture.can(s, Talent.AGAIN)); val a = Journey.stats(s).attack; assertTrue(Nurture.take(s, Talent.FIRST)); assertTrue(Journey.stats(s).attack > a * 1.04f); assertTrue(Nurture.take(s, Talent.AGAIN)); Journey.lost(s); assertEquals(.85f, s.trip.life, .001f); for (v in Virtue.entries) assertEquals(3, Talent.entries.count { it.virtue == v }); assertEquals(Nurture.wishes.size, (0L until 14L).map { Nurture.wish(save(it)) }.toSet().size) }

    /** 「錢有點太好取得但也不要太難」: a full day brings what a few capsules cost, not dozens. */
    @Test fun aDaysCoinsAreEnoughButNotTooMany() { val s = save().apply { coins = 0 }; BuddyGame.checkIn(s); repeat(6) { BuddyGame.hug(s) }; repeat(5) { BuddyGame.ball(s) }; repeat(3) { BuddyGame.walk(s, 55, 0, 300) }; repeat(4) { BuddyGame.play(s, "stars", 30, 40) }; s.clean = 20f; BuddyGame.bath(s); BuddyGame.quests(s.today).forEach { q -> BuddyGame.count(s, q.key, q.goal); BuddyGame.claim(s, q) }; BuddyGame.chest(s); assertTrue("a day brings ${s.coins}", s.coins in 450..900) }
    /** 「難度要有相對應的提升」 */
    @Test fun beastsKeepUp() { assertTrue(Journey.foeLevel(3, 1, 16) >= 11); assertTrue("never below the chapter", Journey.foeLevel(20, 1, 5) >= 36); for (c in 0 until 30) { assertTrue(Journey.foeLevel(c + 1, 3, 20) >= Journey.foeLevel(c, 3, 20)); assertTrue(Journey.patience(c + 1) <= Journey.patience(c)); assertTrue(Journey.foeLevel(c, 7, 30) <= maxOf(32, (c * 1.75f + 4).toInt())) }; assertEquals("a beginner meets beginners", 1, Journey.foeLevel(0, 1, 1)) }
    /** Both have the same face studio: everything a girl can shape a boy can. */
    @Test fun aBoyIsShapedLikeAGirl() { val g = HeroStyle.fresh(false); val b = HeroStyle.fresh(true); assertTrue(b.boy && !g.boy); for (t in Trait.entries) { b.look.set(t, t.high); g.look.set(t, t.high); assertEquals(g.look[t], b.look[t], 0f) }; val back = HeroStyle.from(b.json()); assertTrue(back.boy); val r = Random(4); repeat(40) { assertTrue(HeroStyle.random(r, true).boy); assertFalse(HeroStyle.random(r, false).boy) } }
}

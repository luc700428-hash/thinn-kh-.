package io.atmos.weather.widgets.game

import org.junit.Assert.*
import org.junit.Test
import kotlin.random.Random

/** Whole fights, played by a player who is careful, average or asleep. */
class FightTest {
    companion object {
        /** Plays one fight. [skill] 0…1: how often the right thing is done in time. */
        fun play(f: Fight, skill: Float, r: Random = Random(3), limit: Float = 180f, each: (Float) -> Unit = {}): Float {
            var t = 0f; var react = false; var decided = false; var wait = 0f; val dt = 1 / 60f
            while (!f.over && t < limit) {
                val due = f.due
                if (due in 0f..0.6f && !decided) { decided = true; react = r.nextFloat() < skill }
                if (due < 0f || due > .6f) decided = false
                if (decided && react) { if (f.blow.sly) { if (due < .14f && f.doing != Doing.ROLL) f.press(Press.ROLL) } else if (due < .11f && f.doing != Doing.GUARD && f.doing != Doing.PARRY) f.press(Press.GUARD) }
                else { if (f.doing == Doing.GUARD) f.press(Press.GUARD_UP); wait -= dt
                    if (wait <= 0f && skill > 0f && due < 0f) { wait = .20f + r.nextFloat() * .16f
                        if (f.resonance >= 100f) f.press(Press.BURST) else { val s = f.skills.indices.firstOrNull { f.waits[it] <= 0f && f.mp >= f.skills[it].mp && (f.skills[it] != Skill.HEAL || f.hp < f.me.hp * .6f) }
                            if (s != null && r.nextInt(4) == 0) f.press(Press.entries[Press.SKILL1.ordinal + s]) else if (f.foeState == Fight.FoeState.BROKEN || f.doing == Doing.LIGHT3) f.press(Press.HEAVY) else f.press(Press.LIGHT) } } }
                f.update(dt); each(t); t += dt
                assertTrue(f.hp in 0f..f.me.hp && f.foeHp <= f.foe.hp && f.stamina in 0f..f.me.stamina + .01f && f.mp in 0f..f.me.mp + .01f && f.resonance in 0f..100f && f.balance in 0f..f.foe.poise + .01f)
            }
            return t
        }
        fun hero(level: Int): BuddySave = BuddySave().apply { xp = BuddyGame.startOf(level); today = 20000; Journey.spread(this) }
    }

    @Test fun carefulPlayersWinAndSleepersLose() {
        for (sky in Sky.entries) for (beast in Beast.entries) {
            val s = hero(6); val good = Fight(Journey.stats(s), Foe(beast, 8), sky, listOf(Skill.RAIN, Skill.HEAL), Random(beast.ordinal * 7 + sky.ordinal)); val took = play(good, .92f, Random(5))
            assertTrue("$sky $beast lost by a careful player after $took s, foe at ${good.foeHp / good.foe.hp}", good.won); assertTrue("$sky $beast over in $took s", took in 3f..100f)
            val idle = Fight(Journey.stats(s), Foe(beast, 8), sky, listOf(Skill.RAIN), Random(1)); play(idle, 0f); assertTrue("$sky $beast: doing nothing must lose", idle.over && !idle.won)
        }
    }
    /** The whole story at about the strength one has by then: winnable, never a walk-over at the end of a chapter. */
    @Test fun theStoryStaysWinnable() {
        val out = StringBuilder(); var level = 1
        for (chapter in 0 until 40) { level = (1 + chapter * 2).coerceAtMost(99); val s = hero(level); s.trip.story.chapter = chapter; s.trip.story.seed = 77L; val told = Story.chapter(chapter, s.trip.story); val boss = Journey.foe(s, told, Journey.map(s.trip.story)[7][0])
            if (chapter >= 2) { Journey.give(s, Journey.gears[(chapter / 6).coerceAtMost(5)])!!.plus = (chapter / 3).coerceAtMost(10); Journey.give(s, Journey.gears[7 + (chapter / 7).coerceAtMost(5)])!!.plus = (chapter / 3).coerceAtMost(10) }
            var half = 0; repeat(6) { k -> val f = Fight(Journey.stats(s), boss, Sky.entries[(chapter + k) % 7], Journey.known(level).takeLast(3), Random(k * 37 + chapter)); play(f, .50f, Random(k + 9)); if (f.won) half++ }
            var wins = 0; var time = 0f; repeat(6) { k -> val f = Fight(Journey.stats(s), boss, Sky.entries[(chapter + k) % 7], Journey.known(level).takeLast(3), Random(k * 31 + chapter)); time += play(f, .82f, Random(k)); if (f.won) wins++ }
            out.append("chapter ${chapter + 1} Lv$level ${boss.beast} Lv${boss.level}: $wins/6 (careless $half/6), ${(time / 6).toInt()} s\n"); assertTrue("chapter ${chapter + 1}: $wins of 6\n$out", wins >= 3) }
        java.io.File("build/game-sheets").mkdirs(); java.io.File("build/game-sheets/balance.txt").writeText(out.toString())
    }
    @Test fun parryRollAndGuardDoWhatTheySay() {
        val me = Stats(500f, 20f, 20f, 5f, 0f, 200f, 1f, 5f, 0f); fun until(f: Fight, at: Float, p: Press) { var n = 0; while (n++ < 9000 && !(f.due in 0f..at && f.blow.lands.size == 1 && !f.blow.sly && !f.blow.far)) f.update(1 / 120f); f.press(p) }
        val a = Fight(me, Foe(Beast.PUFF, 5), Sky.CLEAR, emptyList(), Random(2)); until(a, .08f, Press.GUARD); val full = a.hp; repeat(30) { a.update(1 / 120f) }; assertEquals("a guard raised at the last moment takes nothing", full, a.hp, 0f); assertEquals(1, a.parries)
        val b = Fight(me, Foe(Beast.PUFF, 5), Sky.CLEAR, emptyList(), Random(2)); until(b, .45f, Press.GUARD); val before = b.hp; repeat(70) { b.update(1 / 120f) }; assertTrue("an early guard only softens", b.hp < before && b.parries == 0)
        val c = Fight(me, Foe(Beast.PUFF, 5), Sky.CLEAR, emptyList(), Random(2)); until(c, .10f, Press.ROLL); val was = c.hp; repeat(40) { c.update(1 / 120f) }; assertEquals("rolled through", was, c.hp, 0f); assertEquals(1, c.dodges)
    }
}

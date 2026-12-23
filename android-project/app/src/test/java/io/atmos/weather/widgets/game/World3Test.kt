package io.atmos.weather.widgets.game

import io.atmos.weather.widgets.game.three.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import kotlin.random.Random

/** The 3D world without a chip: every model reads, every world steps, whole fights are directed, and nothing gets lost on the way. */
@RunWith(RobolectricTestRunner::class) @Config(sdk = [36], application = android.app.Application::class)
class World3Test {
    companion object {
        private fun read(n: String): Map<String, Model> { val f = listOf("src/main/assets/buddy3d/$n.t3d", "app/src/main/assets/buddy3d/$n.t3d").map(::File).first { it.exists() }; return Model.read(f.inputStream()) }
        val models by lazy { Models3(read("hero"), read("folk"), read("things"), read("props")) }
        val faces = object : Faces3 { override fun live(size: Int, cue: FaceCue): Faces3.Live = object : Faces3.Live { override val id = 0; override fun next(dt: Float) {} } }
        fun dress(hair: Int = 0, body: Int = 0, worn: Map<String, String> = emptyMap(), weapon: String? = "blade") = Dress3(body, intArrayOf(0xF2FAFF, 0xF6FBFF, 0x6DB3E8, 0xFFFFFF), null, worn, 1f, 1f, 1f, 1f, IntArray(11) { 0x808080 + it }, null, hair, 0, true, false, weapon)
        val places = listOf("meadow", "beach", "peaks", "frost", "market", "onsen", "sakura", "castle", "aurora", "ocean", "space", "desert", "camp", "cabin", "valley", "moon", "mist", "eye", "upside", "unknown")
    }
    private fun sound(s: Scene3) { val e = s.eye; assertTrue("the camera is lost", listOf(e.x, e.y, e.z, e.tx, e.ty, e.tz).all { it.isFinite() }); assertTrue(s.figures.isNotEmpty()); assertTrue("too many figures: ${s.figures.size}", s.figures.size < 160) }

    @Test fun everyShapeIsWhole() {
        for ((k, all) in mapOf("hero" to models.hero, "folk" to models.folk, "things" to models.things, "props" to models.props)) { assertTrue(k, all.isNotEmpty()); for (m in all.values) { assertTrue("${m.name} is empty", m.pointCount > 2 && m.indexCount > 2 && m.indexCount % 3 == 0); assertTrue(m.name, m.parts.all { it.first >= 0 && it.first + it.count <= m.indexCount }); assertTrue(m.name, m.bones.withIndex().all { (i, b) -> b.parent < i }) } }
        for (b in Beast.entries) assertTrue("no shape for $b", BattleWorld.idOf(b) in models.folk)
    }
    @Test fun everythingOneCanWearHasAShapeAndAPicture() {
        val pics = listOf("src/main/assets/buddy3d/pic", "app/src/main/assets/buddy3d/pic").map(::File).first { it.exists() }.list()!!.map { it.substringBeforeLast('.') }.toSet()
        val missing = BuddyItems.all.map { when (it.slot) { Slot.HAT -> "hat_"; Slot.GLASSES -> "glasses_"; Slot.NECK -> "neck_"; Slot.HAND -> "hold_"; Slot.AURA -> "aura_"; Slot.SCENE -> "place_" } + (if (it.slot == Slot.SCENE) Weather3.place(it.id, Sky.CLEAR) else it.id) }.filter { it !in pics }
        assertEquals("things without a picture", emptyList<String>(), missing)
        val state = StorySave().apply { seed = 5L }; for (c in 0 until 60) assertTrue("no picture of ${Story.chapter(c, state).chapter.place}", "place_" + Story.chapter(c, state).chapter.place in pics)
        for (b in Beast.entries) assertTrue("no picture for $b", "beast_" + b.name.lowercase() in pics)
    }
    @Test fun everyPlaceAndShotHolds() {
        val w = Stage3World(); w.dress = dress(); w.enter(models, faces); val r = Random(4)
        for ((i, p) in places.withIndex()) { w.place = p; w.sky = Sky.entries[i % Sky.entries.size]; w.night = i % 3 == 0; w.shot = Shot3.entries[i % Shot3.entries.size]; w.dress = dress(i % 8, i % 3); repeat(12) { w.step(if (it == 5) .4f else 1 / 60f, if (i % 2 == 0) 1080 else 2560, 1600) }; sound(w.scene) }
        repeat(60) { w.place = places[r.nextInt(places.size)]; w.shot = Shot3.entries[r.nextInt(Shot3.entries.size)]; w.step(1 / 120f, 1080, 2000); sound(w.scene) }
    }
    @Test fun wholeFightsAreDirected() {
        for (beast in Beast.entries) for (phone in listOf(true, false)) {
            val s = FightTest.hero(12); val f = Fight(Journey.stats(s), Foe(beast, 12, boss = beast.ordinal % 2 == 0), Sky.entries[beast.ordinal % Sky.entries.size], listOf(Skill.RAIN, Skill.BOLT, Skill.HEAL), Random(9)); val w = BattleWorld(f, BattleWorld.idOf(beast), { it }, { _, _, _ -> }, {}); w.place = places[beast.ordinal % places.size]; w.dress = dress(); w.enter(models, faces); var steps = 0
            FightTest.play(f, .8f, Random(2), 60f) { w.step(1 / 60f, if (phone) 1080 else 2560, if (phone) 2300 else 1600); if (steps++ % 30 == 0) sound(w.scene) }
            repeat(240) { w.step(1 / 60f, 1080, 2300) }; sound(w.scene)
        }
    }
    @Test fun theGamesHold() {
        fun run(w: Base3, each: (Float) -> Unit) { w.dress = dress(); w.enter(models, faces); var t = 0f; while (t < 4f) { each(t); w.step(1 / 60f, 1080, 2000); t += 1 / 60f }; sound(w.scene); w.enter(models, faces); w.step(1 / 60f, 2560, 1600); sound(w.scene) }
        val walk = WalkWorld(); walk.place = "sakura"; run(walk) { t -> walk.gone = t; walk.things = List(20) { Lay3(it % 6, .6f + it * .25f, .1f * (it % 4)) }; walk.fever = t > 2f }
        val stars = StarsWorld(); stars.place = "camp"; run(stars) { t -> stars.drops = List(9) { Drop3(.1f * it, (t * .3f + it * .1f) % 1f, it % 5, t) } }
        val jump = JumpWorld(); jump.place = "castle"; run(jump) { t -> jump.cam = t * 6f; jump.y = jump.cam + .5f; jump.steps = List(9) { Step3(.1f * it, jump.cam + .12f * it, it % 4, if (it == 3) t % 1f else -1f) }; jump.coins = listOf(Step3(.4f, jump.cam + .4f, 0, 0f)) }
        val bath = BathWorld(); run(bath) { t -> bath.foam = List((t * 40).toInt()) { Foam3(-.3f + .01f * (it % 60), .2f + .01f * (it % 50), .05f) }; bath.act = if (t > 2f) Act.IDLE else Act.SCRUB }
        val caps = CapsuleWorld(); run(caps) { t -> caps.phase = if (t < 1.4f) 1 else 2; caps.time = if (t < 1.4f) t else t - 1.4f; caps.rarity = 3; caps.top = 3; caps.thing = "hat_dragon"; if (caps.phase == 2 && caps.time > .6f) caps.opened = 1 }
    }
    @Test fun theTravellerIsKept() {
        val r = Random(11); repeat(40) { val s = BuddySave(); s.hero = HeroStyle.random(r); val b = BuddySave.from(s.json()).hero; val a = s.hero
            assertEquals(a.json().toString(), b.json().toString()); assertEquals(listOf(a.rear, a.bang, a.side, a.ears, a.tail, a.hairColor, a.skin, a.outfit, a.cape) + a.dye.toList(), listOf(b.rear, b.bang, b.side, b.ears, b.tail, b.hairColor, b.skin, b.outfit, b.cape) + b.dye.toList()) }
        assertEquals(0, BuddySave.from("{}").hero.rear)
        // A traveller from before the hair was made of pieces keeps the same style.
        val old = HeroStyle.from(org.json.JSONObject("""{"hair":3,"hairColor":2}""")); assertEquals(listOf(3, 2, 2, 2), listOf(old.rear, old.bang, old.side, old.hairColor))
    }
}

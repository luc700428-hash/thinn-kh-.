package io.atmos.weather.widgets.game

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import io.atmos.weather.widgets.BuddyExpression
import io.atmos.weather.widgets.WeatherBuddyArt.Kind
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.random.Random

/** Films whole fights (THINN_FILM=1: frames in build/game-sheets/fight-*) and checks that the stage can follow every one. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class BattleFilmTest {
    private fun film(name: String, sky: Sky, place: String, foe: Foe, kind: Kind, look: Look, weapon: String, skills: List<Skill>, resonance: Float = 0f, from: Float = 0f, to: Float = 9f, every: Int = 4) {
        BuddyExpression.load(RuntimeEnvironment.getApplication()); val w = 900; val h = 760; val dir = File("build/game-sheets/fight-$name").apply { deleteRecursively(); mkdirs() }; val filming = System.getenv("THINN_FILM") != null
        val s = FightTest.hero(20); val f = Fight(Journey.stats(s), foe, sky, skills, Random(4)); f.resonance = resonance; val p = Puppet(kind).apply { this.look = look; this.weapon = weapon; worn[Slot.HAT] = "wizard"; worn[Slot.NECK] = "cape" }; val show = BattleShow(f, p, place); show.resize(w.toFloat(), h.toFloat())
        val back = Scenes.still(place, w, h, sky == Sky.NIGHT, sky); val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); val pen = Pen(); var n = 0; var shown = 0
        fun frame(t: Float) { show.update(1 / 60f); if (n++ % every == 0 && t in from..to) { show.draw(pen.on(Canvas(b)), back, sky == Sky.NIGHT); if (filming) File(dir, "%04d.png".format(shown++)).outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 60, it) } } }
        // The stage runs the fight itself (it slows and freezes time), so the player only presses.
        val r = Random(8); var t = 0f; var wait = 1.2f
        while (t < to + 1f && show.ended < 2.4f) { val due = f.due; if (due in 0f..0.10f) { f.press(if (f.blow.sly) Press.ROLL else Press.GUARD) } else if (f.doing == Doing.GUARD && due < 0f) f.press(Press.GUARD_UP); wait -= 1 / 60f
            if (wait <= 0f && due !in 0f..0.35f) { wait = .24f; if (f.resonance >= 100f && t > 1.4f) f.press(Press.BURST) else { val i = f.skills.indices.firstOrNull { f.waits[it] <= 0f && f.mp >= f.skills[it].mp }; if (i != null && r.nextInt(3) == 0) f.press(Press.entries[Press.SKILL1.ordinal + i]) else if (f.foeState == Fight.FoeState.BROKEN || f.doing == Doing.LIGHT3) f.press(Press.HEAVY) else f.press(Press.LIGHT) } }
            frame(t); t += 1 / 60f }
        assertTrue(n > 100); b.recycle(); back.recycle()
    }
    @Test fun rain() = film("rain", Sky.RAIN, "meadow", Foe(Beast.PUFF, 16), Kind.RAIN, Look(), "umbrella", listOf(Skill.RAIN, Skill.BOLT, Skill.FROST))
    @Test fun burst() = film("burst", Sky.NIGHT, "aurora", Foe(Beast.TYPHOON, 22, boss = true), Kind.SUN, Look.presets[4].second, "blade", listOf(Skill.METEOR, Skill.FLAME, Skill.RAINBOW), 100f)
    @Test fun storm() = film("storm", Sky.STORM, "valley", Foe(Beast.SPIKE, 10, elite = true), Kind.CLOUD, Look.presets[1].second, "thunder", listOf(Skill.GUST, Skill.HEAL, Skill.SHIELD))
    @Test fun everyBeastEverywhere() {
        val pen = Pen(); val cell = 420; val b = Bitmap.createBitmap(cell * 4, cell * Beast.entries.size, Bitmap.Config.ARGB_8888); val c = Canvas(b); c.drawColor(0xFF5E7A98.toInt()); pen.on(c)
        for ((i, beast) in Beast.entries.withIndex()) for (k in 0 until 4) { c.save(); c.translate(k * cell.toFloat(), i * cell.toFloat()); val a = BeastActor(beast, boss = k == 3, elite = k == 2); a.blow = if (k == 1) Blow.SWIPE else Blow.SPIT; for (n in 0 until 50) { a.state = when (k) { 0 -> Fight.FoeState.REST; 1 -> Fight.FoeState.WARN; 2 -> Fight.FoeState.FROZEN; else -> Fight.FoeState.BROKEN }; a.stateTime = n / 60f; a.warn = .7f; a.update(1 / 60f) }; if (k == 1) { a.state = Fight.FoeState.STRIKE; for (n in 0 until 6) { a.stateTime = n / 60f; a.update(1 / 60f) } }; a.draw(pen, cell / 2f, cell * .86f, cell * .62f); c.restore() }
        File("build/game-sheets").mkdirs(); File("build/game-sheets/beasts.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 80, it) }; b.recycle()
        val ids = listOf("weather", "meadow", "beach", "peaks", "frost", "market", "onsen", "sakura", "ocean", "space", "aurora", "camp", "castle", "cabin", "upside", "moon", "desert", "eye", "mist", "valley"); val sw = 480; val sh = 400; val m = Bitmap.createBitmap(sw * 5, sh * 4, Bitmap.Config.ARGB_8888); val mc = Canvas(m)
        for ((i, id) in ids.withIndex()) { val s = Scenes.still(id, sw, sh, i % 3 == 1, Sky.entries[i % 7]); mc.save(); mc.translate((i % 5) * sw.toFloat(), (i / 5) * sh.toFloat()); mc.clipRect(0, 0, sw, sh); mc.drawBitmap(s, 0f, 0f, null); pen.on(mc); Scenes.live(pen, id, sw.toFloat(), sh.toFloat(), 3.7f, i % 3 == 1); Scenes.weather(pen, Sky.entries[i % 7], sw.toFloat(), sh.toFloat(), 3.7f); mc.restore(); s.recycle() }
        File("build/game-sheets/places.png").outputStream().use { m.compress(Bitmap.CompressFormat.PNG, 80, it) }; m.recycle()
        val look = Bitmap.createBitmap(300 * 6, 330 * 3, Bitmap.Config.ARGB_8888); val lc = Canvas(look); lc.drawColor(0xFFB9D8EE.toInt()); pen.on(lc)
        for (i in 0 until 18) { lc.save(); lc.translate((i % 6) * 300f, (i / 6) * 330f); val p = Puppet(Kind.entries[i % 7]); p.look = if (i < 6) Look.presets[i].second else if (i < 12) Look.random(Random(i)) else Look.presets[i - 12].second; p.feeling = if (i < 12) Feeling.CALM else listOf(Feeling.HAPPY, Feeling.FIERCE, Feeling.LOVE, Feeling.SHOCK, Feeling.SAD, Feeling.HURT)[i - 12]; repeat(30) { p.update(1 / 60f) }; p.draw(pen, 150f, 300f, 230f); lc.restore() }
        File("build/game-sheets/looks.png").outputStream().use { look.compress(Bitmap.CompressFormat.PNG, 80, it) }; look.recycle()
    }
}

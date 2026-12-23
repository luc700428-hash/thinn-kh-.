package io.atmos.weather.widgets.game

import io.atmos.weather.widgets.game.three.Hero3
import io.atmos.weather.widgets.game.three.Model
import io.atmos.weather.widgets.game.three.Moves
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import kotlin.math.abs

/** Walking looked as if on ice: the steps did not match the way covered. A foot on the ground now stays where it was put. */
class GaitTest {
    private fun model(n: String) = File("src/main/assets/buddy3d/$n.t3d").inputStream().use { Model.read(it) }
    @Test fun aFootOnTheGroundStaysWhereItIs() {
        val folk = model("hero"); val things = model("things")
        for ((name, speeds) in listOf("walk" to listOf(.55f, .7f, 1.0f), "run" to listOf(2.6f, 3.0f, 3.5f, 4.5f))) for (v in speeds) {
            val h = Hero3(folk, things); h.play(name, name); val dt = 1 / 120f; val bones = listOf("footR", "footL").map { h.figure.model.bone(it) }
            var slid = 0f; var on = 0; var air = 0; var z = 0f; val was = FloatArray(2); val low = BooleanArray(2)
            for (i in 0 until 720) { z += v * dt; h.z = z; h.update(dt)
                var down = 0; bones.forEachIndexed { k, b -> val m = h.figure.bone(b); val fz = z + m[14]; val y = m[13]; val now = y < .0885f; if (now) down++; if (i > 240 && now && low[k]) { slid += abs(fz - was[k]); on++ }; was[k] = fz; low[k] = now }
                if (i > 240 && down == 0) air++ }
            val rate = slid / on / dt; println("$name at $v: foot slides ${"%.2f".format(rate)} m/s while down, in the air ${air * 100 / 479}% of the time")
            assertTrue("$name at $v slides at $rate", on > 60 && rate < v * .14f)
            assertTrue("a run leaves the ground, a walk does not", if (name == "run") air > 40 else true)
        }
        assertTrue(Moves.pace.getValue("run") > Moves.pace.getValue("walk") * 2.5f)
    }
}

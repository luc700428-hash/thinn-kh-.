package io.atmos.weather.widgets.game

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Weapons, drawn upright with (0, 0) in the palm. */
internal object Arms {
    fun draw(p: Pen, id: String, t: Float) = with(p) {
        when (id) {
            "stick" -> { line(0f, 8f, 1f, -27f, 4.4f, 0xFF8A5A33.toInt()); line(-.6f, 6f, .2f, -26f, 1.3f, 0xFFBE8A58.toInt()); line(1f, -20f, 6f, -25f, 2.6f, 0xFF8A5A33.toInt()); oval(8f, -27f, 4f, 2.4f, 0xFF63B95A.toInt()) }
            "hammer" -> { line(0f, 9f, 0f, -24f, 3.4f, 0xFF6E4B2E.toInt()); line(-.7f, 7f, -.7f, -22f, 1f, 0xFFA67B52.toInt()); star(0f, -33f, 16f, 0xFFD98A10.toInt(), inner = .60f); star(0f, -33f, 13.4f, 0xFFFFD84D.toInt(), inner = .60f); star(-2f, -36f, 5f, 0x80FFFFFF.toInt(), inner = .6f) }
            "umbrella" -> { line(0f, 9f, 0f, -6f, 3f, 0xFF3B4256.toInt()); arc(-3f, 9f, 3f, 3.4f, 0f, 180f, 2.4f, 0xFF3B4256.toInt()); shape(Pen.down(-46f, -4f, 0xFF8FD8FF.toInt(), 0xFF2B6FD0.toInt())) { moveTo(0f, -50f); quadTo(6f, -26f, 5.4f, -6f); quadTo(0f, -2f, -5.4f, -6f); quadTo(-6f, -26f, 0f, -50f); close() }; line(-1.6f, -38f, -2f, -9f, .9f, 0x80FFFFFF.toInt()); line(-5f, -14f, 5f, -11f, 1.6f, 0xFFFFD34D.toInt()) }
            "thunder" -> { line(0f, 9f, 0f, -20f, 3.4f, 0xFF4A3F7A.toInt()); glow(0f, -32f, 24f, 0xFFFFE14A.toInt(), .5f + .2f * wave(t, .5f)); rect(-13f, -40f, 13f, -22f, Pen.down(-40f, -22f, 0xFFC9B7FF.toInt(), 0xFF6A55C8.toInt()), 5f); shape(0xFFFFE14A.toInt()) { moveTo(2f, -38f); lineTo(-6f, -29.6f); lineTo(-.6f, -29.6f); lineTo(-3f, -23.6f); lineTo(6f, -32.6f); lineTo(.8f, -32.6f); close() } }
            "ice" -> { rect(-1.9f, -4f, 1.9f, 9f, 0xFF4C6E9A.toInt(), 1.4f); rect(-7f, -7f, 7f, -3.6f, 0xFF8FB7E0.toInt(), 1.6f); shape(Pen.slant(-5f, -50f, 5f, -6f, 0xFFFFFFFF.toInt(), 0xFFA6E8FF.toInt(), 0xFF4FA8E8.toInt())) { moveTo(0f, -52f); lineTo(5.4f, -42f); lineTo(4.4f, -7f); lineTo(-4.4f, -7f); lineTo(-5.4f, -42f); close() }; line(0f, -48f, 0f, -9f, .8f, 0xB3FFFFFF.toInt()); glow(0f, -30f, 9f, 27f, 0xFF7FDCFF.toInt(), .35f) }
            "rainbow" -> { val cols = intArrayOf(0xFFFF6464.toInt(), 0xFFFFA64D.toInt(), 0xFFFFE066.toInt(), 0xFF6EDB8F.toInt(), 0xFF5AB8FF.toInt(), 0xFFB083FF.toInt()); glow(0f, -30f, 17f, 34f, 0xFFFFF0C8.toInt(), .55f); rect(-1.9f, -4f, 1.9f, 9f, 0xFFD79A1E.toInt(), 1.4f); rect(-8f, -7.4f, 8f, -3.6f, 0xFFFFD34D.toInt(), 1.8f); for (i in 0 until 6) { val x = -5.4f + i * 1.8f; shape(cols[i]) { moveTo(x, -7f); lineTo(x + 1.9f, -7f); lineTo(x * .9f + 1.7f, -44f); lineTo(0f, -54f); lineTo(x * .9f, -44f); close() } }; for (i in 0 until 3) { val a = t * 2f + i * 2.094f; star(cos(a) * 9f, -34f + sin(a * 1.3f) * 14f, 2.4f, 0xFFFFFFFF.toInt(), 4, .2f, a) } }
            "blade" -> { rect(-1.9f, -4f, 1.9f, 9f, 0xFF3A2F5C.toInt(), 1.4f); shape(0xFFB59BFF.toInt()) { moveTo(-9f, -6f); quadTo(0f, -2f, 9f, -6f); quadTo(0f, -9f, -9f, -6f); close() }; glow(0f, -32f, 15f, 32f, 0xFF8A6BFF.toInt(), .6f + .1f * wave(t, 1.4f)); shape(Pen.down(-56f, -6f, 0xFFFFF6D0.toInt(), 0xFFB59BFF.toInt(), 0xFF4A35B0.toInt())) { moveTo(1f, -58f); quadTo(8f, -34f, 4.6f, -7f); lineTo(-4.6f, -7f); quadTo(-5f, -36f, 1f, -58f); close() }; for (i in 0..3) star(chance(i, 5) * 4f - 1.4f, -14f - i * 10f, 1.7f, 0xE6FFFFFF.toInt(), 4, .25f, t + i) }
        }
        Unit
    }
}

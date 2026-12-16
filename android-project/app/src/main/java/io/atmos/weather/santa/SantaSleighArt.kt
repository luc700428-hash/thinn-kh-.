package io.atmos.weather.santa

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin

private val Fur = Color(0xFF8B5A2B)
private val FurDark = Color(0xFF5E3B1C)
private val Belly = Color(0xFFD2A877)
private val Antler = Color(0xFFE8D2A8)
private val Coat = Color(0xFFD62828)
private val CoatDark = Color(0xFF9E1B1B)
private val Trim = Color(0xFFFFFFFF)
private val Gold = Color(0xFFFFC94D)
private val Skin = Color(0xFFFFD7BA)
private val Wood = Color(0xFFB3202A)

/**
 * The detailed sleigh, seen from the side and flying to the right, drawn around [at].
 * One unit is [s] dp: the whole team is about 250 units long.
 *
 * - Nine reindeer: four pairs and Rudolph in front with his glowing nose; each gallops on its
 *   own beat (legs swinging, the body rising and falling) and wears a collar with a bell.
 * - The sleigh: red with gold trim and curled runners, the sack of presents behind the seat.
 * - Santa: beard, rosy cheeks, the hat's pompom swinging, one arm waving, the other on the reins.
 * - Behind it a trail of gold and white stardust; while he is on a roof, presents fall from it.
 *
 * [t] is the animation clock in seconds; [angle] the screen direction of travel (the sleigh stays
 * upright, facing left or right and tilting at most 30°).
 */
internal fun DrawScope.drawSleighArt(at: Offset, s: Float, t: Float, angle: Float = 0f, delivering: Boolean = false) {
    val u = density * s
    val a = ((angle % 360f) + 540f) % 360f - 180f
    val flip = a > 90f || a < -90f
    val tilt = (if (flip) (if (a > 0) a - 180f else a + 180f) else a).coerceIn(-30f, 30f)
    val bob = sin(t * 1.6f) * 3f * u
    val pitch = sin(t * 1.1f) * 2f
    translate(at.x, at.y + bob) {
        rotate(tilt + pitch, Offset.Zero) {
            scale(if (flip) -1f else 1f, 1f, Offset.Zero) {
                // A soft golden aura around the whole team.
                drawCircle(Brush.radialGradient(listOf(Gold.copy(alpha = .28f), Gold.copy(alpha = .08f), Color.Transparent), Offset(30 * u, -6 * u), 120 * u), 120 * u, Offset(30 * u, -6 * u))
                stardust(u, t)
                if (delivering) fallingGifts(u, t)
                harness(u, t)
                // The far reindeer of each pair first (darker, a little higher), then the near ones.
                val columns = listOf(52f, 74f, 96f, 118f)
                columns.forEachIndexed { i, x -> reindeer(u, t, x + 3f, -5.5f, i * .23f + .5f, far = true, lead = false) }
                columns.forEachIndexed { i, x -> reindeer(u, t, x, -2f, i * .23f, far = false, lead = false) }
                reindeer(u, t, 142f, -4f, .9f, far = false, lead = true)
                sleigh(u, t)
            }
        }
    }
}

private fun DrawScope.stardust(u: Float, t: Float) {
    val n = 44
    for (i in 0 until n) {
        val age = ((t * .55f + i / n.toFloat()) % 1f)
        val x = (-44f - age * 170f) * u
        val y = (14f + sin(i * 1.7f + t * 2f) * 7f * age + age * 14f - (i % 3) * 4f) * u
        val fade = (1f - age).pow(1.4f)
        val color = if (i % 3 == 0) Color.White else Gold
        val r = (2.4f * (1f - age) + .5f) * u
        drawCircle(color.copy(alpha = fade * .85f), r, Offset(x, y))
        if (i % 5 == 0) {
            // A four-point twinkle.
            val l = r * 3.2f
            drawLine(color.copy(alpha = fade * .7f), Offset(x - l, y), Offset(x + l, y), .6f * u, StrokeCap.Round)
            drawLine(color.copy(alpha = fade * .7f), Offset(x, y - l), Offset(x, y + l), .6f * u, StrokeCap.Round)
        }
    }
}

private fun DrawScope.fallingGifts(u: Float, t: Float) {
    val colors = listOf(Color(0xFF2FB277) to Color(0xFFE5383B), Color(0xFF3D7BFF) to Gold, Color(0xFFE5383B) to Color.White, Color(0xFFFFC94D) to Color(0xFF2FB277))
    for (k in 0 until 4) {
        val v = ((t * .45f + k / 4f) % 1f)
        val x = (-18f + k * 9f + sin(v * 6f + k) * 6f) * u
        val y = (22f + v * 90f) * u
        rotate(v * 220f + k * 40f, Offset(x, y)) {
            val (box, ribbon) = colors[k]
            val half = 4.2f * u
            drawRect(box.copy(alpha = 1f - v), Offset(x - half, y - half), Size(half * 2, half * 2))
            drawRect(ribbon.copy(alpha = 1f - v), Offset(x - .9f * u, y - half), Size(1.8f * u, half * 2))
            drawRect(ribbon.copy(alpha = 1f - v), Offset(x - half, y - .9f * u), Size(half * 2, 1.8f * u))
        }
    }
}

private fun DrawScope.harness(u: Float, t: Float) {
    // The main trace from the sleigh's front to Rudolph, sagging a little between the pairs.
    val path = Path().apply {
        moveTo(28f * u, -4f * u)
        var x = 28f
        listOf(52f, 74f, 96f, 118f, 142f).forEachIndexed { i, nx ->
            val y = -6f + sin(t * 8f + i) * .6f
            quadraticTo((x + nx) / 2 * u, (y + 2.5f) * u, (nx + 4f) * u, (y - 1f) * u)
            x = nx
        }
    }
    drawPath(path, Gold.copy(alpha = .9f), style = Stroke(1.1f * u, cap = StrokeCap.Round, join = StrokeJoin.Round))
    // The reins up to Santa's hand.
    drawLine(Color(0xFF6B3A1E), Offset(6f * u, -14f * u), Offset(52f * u, -9f * u), .8f * u, StrokeCap.Round)
}

private fun DrawScope.reindeer(u: Float, t: Float, x0: Float, y0: Float, phase: Float, far: Boolean, lead: Boolean) {
    val beat = (t * 2.3f + phase) * 2f * PI.toFloat()
    val lift = -max(0f, sin(beat)) * 2.2f
    val x = x0; val y = y0 + lift
    val shade = if (far) .72f else 1f
    fun c(col: Color) = Color(col.red * shade, col.green * shade, col.blue * shade, col.alpha)
    fun p(dx: Float, dy: Float) = Offset((x + dx) * u, (y + dy) * u)
    // Legs: a thigh and a shin each, the front and hind pairs swinging opposite.
    fun leg(hx: Float, swing: Float, bendBack: Boolean, color: Color) {
        val hip = p(hx, 2.2f)
        val a1 = (PI / 2 + swing).toFloat()
        val knee = Offset(hip.x + cos(a1) * 4.2f * u, hip.y + sin(a1) * 4.2f * u)
        val bend = if (bendBack) -.9f * max(0f, swing) else .7f * max(0f, -swing)
        val a2 = a1 + bend + swing * .5f
        val hoof = Offset(knee.x + cos(a2) * 3.8f * u, knee.y + sin(a2) * 3.8f * u)
        drawLine(color, hip, knee, 1.7f * u, StrokeCap.Round)
        drawLine(color, knee, hoof, 1.3f * u, StrokeCap.Round)
        drawCircle(Color(0xFF2B1A0E), .8f * u, hoof)
    }
    val sw = sin(beat) * .75f
    leg(4.5f, -sw - .2f, true, c(FurDark)); leg(-4.5f, sw + .1f, false, c(FurDark))
    // Body, belly, tail.
    drawOval(c(Fur), Offset((x - 7f) * u, (y - 3.6f) * u), Size(14f * u, 7.2f * u))
    drawOval(c(Belly), Offset((x - 4.5f) * u, (y + .4f) * u), Size(9f * u, 2.8f * u))
    drawCircle(c(Color(0xFFF3E6D2)), 1.4f * u, p(-7.2f, -1.6f))
    // Neck and head.
    val neck = Path().apply {
        moveTo((x + 3.5f) * u, (y - 3f) * u); lineTo((x + 8.5f) * u, (y - 8.5f) * u)
        lineTo((x + 10.8f) * u, (y - 6.8f) * u); lineTo((x + 6.5f) * u, (y + .5f) * u); close()
    }
    drawPath(neck, c(Fur))
    drawOval(c(Fur), Offset((x + 7.6f) * u, (y - 10.6f) * u), Size(6.2f * u, 3.9f * u))
    drawOval(c(Belly), Offset((x + 11.6f) * u, (y - 9.6f) * u), Size(2.8f * u, 2.2f * u))
    drawCircle(Color(0xFF1B1209), .55f * u, p(9.6f, -9.6f))
    drawLine(c(FurDark), p(8.4f, -10.2f), p(6.9f, -11.6f), 1f * u, StrokeCap.Round)
    // Antlers, branching.
    val ant = c(Antler)
    for (dx in listOf(0f, 1.3f)) {
        drawLine(ant, p(8.6f + dx, -10.6f), p(7.4f + dx, -15f), .75f * u, StrokeCap.Round)
        drawLine(ant, p(7.4f + dx, -15f), p(5.6f + dx, -17f), .65f * u, StrokeCap.Round)
        drawLine(ant, p(7.9f + dx, -13.2f), p(9.8f + dx, -14.8f), .6f * u, StrokeCap.Round)
        drawLine(ant, p(7.4f + dx, -15f), p(8.6f + dx, -17.6f), .55f * u, StrokeCap.Round)
    }
    // Collar and bell.
    drawLine(c(Coat), p(5.2f, -4.6f), p(8.6f, -2.6f), 1.5f * u, StrokeCap.Round)
    drawCircle(c(Gold), 1.05f * u, p(7.6f, -2.2f))
    leg(3.2f, sw * .9f, true, c(Fur)); leg(-5.8f, -sw * .9f, false, c(Fur))
    if (lead) {
        val glow = .55f + .45f * sin(t * 5f)
        drawCircle(Color(0xFFFF3B30).copy(alpha = .35f * glow), 4.2f * u, p(13.9f, -8.6f))
        drawCircle(Color(0xFFFF3B30), 1.2f * u, p(13.9f, -8.6f))
        drawCircle(Color.White.copy(alpha = .8f), .35f * u, p(13.6f, -8.9f))
    }
}

private fun DrawScope.sleigh(u: Float, t: Float) {
    fun o(x: Float, y: Float) = Offset(x * u, y * u)
    // Runners with a curl at the front, and their struts.
    val runner = Path().apply {
        moveTo(-40f * u, 17f * u); lineTo(26f * u, 17f * u)
        cubicTo(38f * u, 17f * u, 40f * u, 6f * u, 32f * u, 5f * u)
        cubicTo(28f * u, 4.5f * u, 28f * u, 9f * u, 31f * u, 9.5f * u)
    }
    drawPath(runner, Gold, style = Stroke(2.1f * u, cap = StrokeCap.Round, join = StrokeJoin.Round))
    for (x in listOf(-28f, -6f, 16f)) drawLine(Gold, o(x, 9f), o(x - 2f, 17f), 1.6f * u, StrokeCap.Round)
    // The sack of presents behind the seat.
    drawCircle(Color(0xFF7A4A22), 12f * u, o(-30f, -16f))
    drawCircle(Color(0xFF94602F), 9f * u, o(-32f, -19f))
    drawRect(Color(0xFF2FB277), o(-41f, -36f), Size(9f * u, 9f * u))
    drawRect(Color(0xFFE5383B), o(-37.3f, -36f), Size(1.6f * u, 9f * u))
    drawRect(Color(0xFF3D7BFF), o(-29f, -38f), Size(8f * u, 8f * u))
    drawRect(Gold, o(-25.8f, -38f), Size(1.5f * u, 8f * u))
    drawLine(Gold, o(-25f, -38f), o(-23f, -40.5f), 1f * u, StrokeCap.Round)
    drawLine(Gold, o(-25f, -38f), o(-27.5f, -40.5f), 1f * u, StrokeCap.Round)
    drawLine(Color(0xFFD9B26A), o(-34f, -28f), o(-27f, -29f), 1.3f * u, StrokeCap.Round)
    // Santa, seated.
    santa(u, t)
    // The sleigh body, in front of Santa's legs: high back, curled front, gold trim.
    val body = Path().apply {
        moveTo(-38f * u, -20f * u)
        cubicTo(-44f * u, -4f * u, -38f * u, 9f * u, -28f * u, 9f * u)
        lineTo(18f * u, 9f * u)
        cubicTo(28f * u, 9f * u, 32f * u, 0f, 30f * u, -8f * u)
        cubicTo(29f * u, -13f * u, 23f * u, -13f * u, 23f * u, -9f * u)
        cubicTo(23f * u, -6f * u, 20f * u, -5f * u, 16f * u, -5f * u)
        lineTo(-20f * u, -5f * u)
        cubicTo(-24f * u, -5f * u, -26f * u, -12f * u, -28f * u, -18f * u)
        cubicTo(-30f * u, -23f * u, -36f * u, -24f * u, -38f * u, -20f * u)
        close()
    }
    drawPath(body, Brush.verticalGradient(listOf(Color(0xFFE83A42), Wood, Color(0xFF7D1219)), -24f * u, 10f * u))
    drawPath(body, Gold, style = Stroke(1.2f * u, join = StrokeJoin.Round))
    // Decorative swirl and a band of trim.
    drawLine(Gold.copy(alpha = .9f), o(-30f, 3f), o(16f, 3f), 1f * u, StrokeCap.Round)
    drawCircle(Gold, 3f * u, o(26.5f, -7.5f), style = Stroke(1f * u))
    drawCircle(Gold, 1.2f * u, o(26.5f, -7.5f))
    drawCircle(Color.White.copy(alpha = .35f), 6f * u, o(-33f, -12f), style = Stroke(.8f * u))
}

private fun DrawScope.santa(u: Float, t: Float) {
    fun o(x: Float, y: Float) = Offset(x * u, y * u)
    // Coat.
    drawOval(Coat, o(-15f, -24f), Size(16f * u, 20f * u))
    drawRect(Color(0xFF1C1C1C), o(-14.5f, -13f), Size(15f * u, 3f * u))
    drawRect(Gold, o(-8.5f, -13.4f), Size(3.6f * u, 3.8f * u), style = Stroke(.9f * u))
    drawLine(Trim, o(-7f, -23f), o(-7f, -6f), 1.6f * u)
    // The waving arm (behind the head's line of sight, in front of the coat).
    val wave = -1.9f + sin(t * 3.2f) * .55f
    val shoulder = o(-11f, -19f)
    val elbow = Offset(shoulder.x + cos(wave) * 6.5f * u, shoulder.y + sin(wave) * 6.5f * u)
    val hand = Offset(elbow.x + cos(wave - .5f) * 6f * u, elbow.y + sin(wave - .5f) * 6f * u)
    drawLine(CoatDark, shoulder, elbow, 3.6f * u, StrokeCap.Round)
    drawLine(CoatDark, elbow, hand, 3.2f * u, StrokeCap.Round)
    drawCircle(Trim, 1.7f * u, Offset((elbow.x + hand.x * 3) / 4, (elbow.y + hand.y * 3) / 4))
    drawCircle(Color(0xFF1C1C1C), 2f * u, hand)
    // The arm on the reins.
    drawLine(Coat, o(-4f, -18f), o(5f, -14.5f), 3.6f * u, StrokeCap.Round)
    drawCircle(Color(0xFF1C1C1C), 1.9f * u, o(6.2f, -14.2f))
    // Head: face, cheeks, beard, moustache, nose, eye.
    drawCircle(Skin, 5.6f * u, o(-5.5f, -29f))
    drawCircle(Color(0xFFFF9C9C).copy(alpha = .7f), 1.5f * u, o(-2.4f, -27.6f))
    drawOval(Trim, o(-10.5f, -28f), Size(11f * u, 9.5f * u))
    drawOval(Trim, o(-6f, -27.4f), Size(7f * u, 2.6f * u))
    drawCircle(Color(0xFFF2A28F), 1.3f * u, o(-1.4f, -28.4f))
    drawCircle(Color(0xFF2B1A0E), .6f * u, o(-3.2f, -30.6f))
    drawLine(Trim, o(-5.2f, -32f), o(-2f, -32.4f), .9f * u, StrokeCap.Round)
    // Hat with a white brim, flopping back with a swinging pompom.
    val flop = sin(t * 2.4f) * 2.2f
    val tip = o(-16f + flop * .4f, -38f + flop)
    val hat = Path().apply {
        moveTo(-11f * u, -32.5f * u); quadraticTo(-6f * u, -40f * u, 0f, -33f * u)
        quadraticTo(-6f * u, -36f * u, tip.x, tip.y); close()
    }
    drawPath(hat, Coat)
    drawLine(Trim, o(-11.5f, -32.6f), o(0.5f, -33f), 2.6f * u, StrokeCap.Round)
    drawCircle(Trim, 2.1f * u, tip)
}

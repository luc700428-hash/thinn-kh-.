package io.atmos.weather.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import io.atmos.weather.domain.model.WeatherCondition
import io.atmos.weather.domain.model.WeatherSnapshot
import java.time.Duration
import java.time.Instant
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * What the logo shows. The dot of the i in thinn is the sun, the accent of the ì in khì the edge of
 * a frosted pane: as much of the sun as the glass covers, so much cloud there is today.
 */
@Immutable internal data class LogoLook(val sky: Sky, val cover: Float) {
    enum class Sky { DAY, DUSK, NIGHT, GREY, FOG }

    companion object {
        /** The logo as it is on the launcher: a little more than half covered. */
        val brand = LogoLook(Sky.DAY, .56f)
        private val nearSun = Duration.ofMinutes(40)

        fun of(s: WeatherSnapshot?, now: Instant = Instant.now()): LogoLook = if (s == null) brand else of(s.condition, s.weatherCode, s.isDay, s.sunrise, s.sunset, now)

        fun of(condition: WeatherCondition, code: Int?, day: Boolean, sunrise: Instant?, sunset: Instant?, now: Instant): LogoLook {
            val cover = when (condition) {
                WeatherCondition.CLEAR -> .08f
                WeatherCondition.PARTLY_CLOUDY -> if (code == 1) .22f else .56f
                WeatherCondition.CLOUDY -> .87f
                WeatherCondition.FOG, WeatherCondition.HAZE, WeatherCondition.DUST, WeatherCondition.DUST_STORM -> 1f
                else -> .92f
            }
            val low = listOfNotNull(sunrise, sunset).any { Duration.between(it, now).abs() <= nearSun }
            val sky = when {
                cover >= 1f && day -> Sky.FOG
                low && cover < .6f -> Sky.DUSK
                !day -> Sky.NIGHT
                cover > .6f -> Sky.GREY
                else -> Sky.DAY
            }
            return LogoLook(sky, cover)
        }

        /** How far the edge of the glass lies from the middle of the sun (in radii, towards the clear side) to cover [share] of it. */
        internal fun edgeFor(share: Float): Float {
            if (share >= 1f) return 1.2f
            var lo = -1.0; var hi = 1.0
            repeat(24) { val h = (lo + hi) / 2; if ((acos(-h) + h * sqrt(1 - h * h)) / PI < share) lo = h else hi = h }
            return ((lo + hi) / 2).toFloat()
        }
    }
}

@Immutable private class LogoInk(val sky: List<Color>, val disc: List<Color>, val glass: List<Color>, val glow: List<Color>, val bloom: Color, val shade: Color) {
    fun to(o: LogoInk, t: Float): LogoInk = if (t <= 0f) this else if (t >= 1f) o else {
        fun List<Color>.mix(b: List<Color>) = List(size) { lerp(this[it], b[it], t) }
        LogoInk(sky.mix(o.sky), disc.mix(o.disc), glass.mix(o.glass), glow.mix(o.glow), lerp(bloom, o.bloom, t), lerp(shade, o.shade, t))
    }
    companion object {
        /** The sun through frosted glass: how much of it is left at each eighth of the way out. */
        private val through = floatArrayOf(.999f, .992f, .955f, .839f, .618f, .344f, .134f, .034f, .005f)
        private fun ink(sky: List<Long>, disc: List<Long>, glass: List<Long>, warm: Pair<Long, Long>, bloom: Long, strength: Float, shade: Long) = LogoInk(sky.map { Color(it) }, disc.map { Color(it) }, glass.map { Color(it) },
            through.map { v -> lerp(Color(warm.second), Color(warm.first), v.pow(.8f)).copy(alpha = v) }, Color(bloom).copy(alpha = strength), Color(shade))
        private val day = ink(listOf(0xFFA9EFD0, 0xFF3DB78C, 0xFF0A5B43), listOf(0xFFFFE680, 0xFFFFC93A, 0xFFFFA216), listOf(0xFFF4FDF8, 0xFFCDF0E0, 0xFF84CFAE), 0xFFFFB62B to 0xFFFFE39E, 0xFFF4FFE3, .26f, 0xFFE06A00)
        private val dusk = ink(listOf(0xFFFFC7A0, 0xFFE36E60, 0xFF46264F), listOf(0xFFFFE0A0, 0xFFFFA855, 0xFFFF7440), listOf(0xFFFFF4EE, 0xFFF8CFC1, 0xFFC48796), 0xFFFF8341 to 0xFFFFD2A6, 0xFFFFE2B0, .35f, 0xFFC2331C)
        private val night = ink(listOf(0xFF2A574A, 0xFF10271E, 0xFF040B08), listOf(0xFFFFFDF0, 0xFFF6F0D6, 0xFFDCD9BC), listOf(0xFF7FAE9B, 0xFF3A6353, 0xFF152D26), 0xFFF3F0D8 to 0xFFA9CDB8, 0xFFDDF5E6, .16f, 0xFF2B3A2C)
        private val grey = ink(listOf(0xFFBFD2D3, 0xFF6F9094, 0xFF2B484D), listOf(0xFFFFFBEA, 0xFFF6EFD6, 0xFFE0DBC2), listOf(0xFFF4F9F9, 0xFFCBDCDD, 0xFF86A5A9), 0xFFFFF6D8 to 0xFFE9EDE3, 0xFFFFFFFF, .18f, 0xFF4B5C58)
        private val fog = ink(listOf(0xFFCFEDE0, 0xFF86C6AB, 0xFF3F8A6F), listOf(0xFFFFF1C0, 0xFFFFDF93, 0xFFF6BE5C), listOf(0xFFF8FDFB, 0xFFDDF2E9, 0xFFA6D5C1), 0xFFFFD27A to 0xFFFFEFC6, 0xFFFFFFFF, .20f, 0xFF3B5C50)
        fun of(sky: LogoLook.Sky) = when (sky) { LogoLook.Sky.DAY -> day; LogoLook.Sky.DUSK -> dusk; LogoLook.Sky.NIGHT -> night; LogoLook.Sky.GREY -> grey; LogoLook.Sky.FOG -> fog }
    }
}

/**
 * The logo tile, drawn for the weather in [look]. The glass slides to its place when the page opens
 * and whenever the weather changes, and rests otherwise: nothing is drawn while nothing changes.
 */
@Composable internal fun BrandLogo(look: LogoLook, modifier: Modifier = Modifier) {
    val reduce = rememberAppleReduceMotion(); val waiting = AppIntro.playing.value
    val target = LogoLook.edgeFor(look.cover)
    val edge = remember { Animatable(if (reduce) target else -1.35f) }
    var from by remember { mutableStateOf(LogoInk.of(look.sky)) }; var to by remember { mutableStateOf(from) }; val change = remember { Animatable(1f) }
    LaunchedEffect(target, reduce, waiting) { if (reduce) edge.snapTo(target) else if (!waiting) edge.animateTo(target, spring(.72f, 38f)) }
    LaunchedEffect(look.sky, reduce) {
        val next = LogoInk.of(look.sky); if (next === to) return@LaunchedEffect
        from = from.to(to, change.value); to = next; change.snapTo(if (reduce) 1f else 0f); if (!reduce) change.animateTo(1f, tween(900))
    }
    val name = trd("thinn-khì 標誌")
    Canvas(modifier.aspectRatio(1f).clip(androidx.compose.foundation.shape.RoundedCornerShape(percent = 23)).semantics { contentDescription = name }) { logo(from.to(to, change.value), edge.value) }
}

private const val SUN = 292f
private val along = Offset(cos(Math.toRadians(40.0)).toFloat(), sin(Math.toRadians(40.0)).toFloat())
/** [u] along the edge of the glass and [n] towards the clear side, from the middle of the 1024 artwork. */
private fun at(u: Float, n: Float) = Offset(512f + along.x * u + along.y * n, 512f + along.y * u - along.x * n)
private val sun = Path().apply { addOval(Rect(Offset(512f, 512f), SUN)) }

private fun DrawScope.logo(ink: LogoInk, edge: Float) = scale(size.width / 1024f, Offset.Zero) {
    val o = edge * SUN; val all = Size(1024f, 1024f)
    drawRect(Brush.linearGradient(0f to ink.sky[0], .5f to ink.sky[1], 1f to ink.sky[2], start = Offset(120f, -40f), end = Offset(930f, 1050f)), size = all)
    drawRect(Brush.radialGradient(0f to ink.bloom, .47f to ink.bloom, 1f to ink.bloom.copy(alpha = 0f), center = Offset(512f, 512f), radius = 620f), size = all)
    drawPath(sun, Brush.linearGradient(0f to ink.disc[0], .42f to ink.disc[1], 1f to ink.disc[2], start = at(60f, SUN * .95f), end = at(-30f, -SUN * .75f)))
    fun band(a: Float, b: Float) = Path().apply { at(-1700f, a).let { moveTo(it.x, it.y) }; at(1700f, a).let { lineTo(it.x, it.y) }; at(1700f, b).let { lineTo(it.x, it.y) }; at(-1700f, b).let { lineTo(it.x, it.y) }; close() }
    clipPath(sun) { drawPath(band(o, o + 120f), Brush.linearGradient(0f to ink.shade.copy(alpha = .42f), .35f to ink.shade.copy(alpha = .14f), 1f to ink.shade.copy(alpha = 0f), start = at(0f, o), end = at(0f, o + 120f))) }
    val glass = band(o, o - 2600f)
    drawPath(glass, Brush.linearGradient(0f to ink.glass[0], .45f to ink.glass[1], 1f to ink.glass[2], start = at(0f, o), end = at(0f, o - 760f)))
    drawPath(glass, Brush.radialGradient(*Array(ink.glow.size) { it / (ink.glow.size - 1f) to ink.glow[it] }, center = at(0f, -26f), radius = 503.2f))
    drawPath(band(o, o - 34f), Brush.linearGradient(0f to Color.White.copy(alpha = .85f), .3f to Color.White.copy(alpha = .32f), 1f to Color.White.copy(alpha = 0f), start = at(0f, o), end = at(0f, o - 34f)))
    drawLine(Color.White.copy(alpha = .95f), at(-1700f, o), at(1700f, o), strokeWidth = maxOf(5f, 1024f / size.width * .9f))
}

private val letters by lazy { PathParser().parsePathString("M34.5 -128V-36.5A26 26 0 0 0 60.5 -10.5H65.5M11.5 -89.5H65.5M109.5 -137.5V-10.5M109.5 -10.5V-53.5A36 36 0 0 1 181.5 -53.5V-10.5M231.5 -89.5V-10.5M281.5 -10.5V-53.5A36 36 0 0 1 353.5 -53.5V-10.5M403.5 -10.5V-53.5A36 36 0 0 1 475.5 -53.5V-10.5M517.5 -47H543.5M585.5 -137.5V-10.5M643.5 -89.5L585.5 -39M608.5 -58L647.5 -10.5M693.5 -137.5V-10.5M693.5 -10.5V-53.5A36 36 0 0 1 765.5 -53.5V-10.5M815.5 -89.5V-10.5").toPath() }

/** The name as it is written in the logo, in [ink]; the sun and the glass keep their colours. Give it a width. */
@Composable internal fun BrandName(ink: Color, dark: Boolean, modifier: Modifier = Modifier) {
    Canvas(modifier.aspectRatio(835f / 166f).semantics { contentDescription = "thinn-khì" }) {
        withTransform({ scale(size.width / 835f, size.width / 835f, Offset.Zero); translate(0f, 164f) }) {
            drawPath(letters, ink, style = Stroke(21f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            drawCircle(if (dark) Color(0xFFFFC93A) else Color(0xFFFFB020), 15.5f, Offset(231.5f, -132.5f))
            drawLine(if (dark) Color(0xFF7FD9B3) else Color(0xFF35A97F), Offset(799.01f, -142.14f), Offset(821.99f, -122.86f), 21f, StrokeCap.Round)
        }
    }
}

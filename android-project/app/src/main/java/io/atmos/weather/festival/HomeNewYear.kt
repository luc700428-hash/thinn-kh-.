package io.atmos.weather.festival

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.atmos.weather.domain.model.WeatherCity
import io.atmos.weather.domain.model.WeatherSnapshot
import io.atmos.weather.haptics.HapticEngine
import io.atmos.weather.haptics.LocalHapticEngine
import io.atmos.weather.melt.Roll
import io.atmos.weather.ui.DecorFrames
import io.atmos.weather.ui.GlassQuality
import io.atmos.weather.ui.HighRateMotion
import io.atmos.weather.ui.Temp
import io.atmos.weather.ui.appleFace
import io.atmos.weather.ui.awaitDecorFrame
import io.atmos.weather.ui.iosJellyPress
import io.atmos.weather.ui.rememberAppleReduceMotion
import io.atmos.weather.ui.rememberBooleanSetting
import io.atmos.weather.ui.trd
import io.atmos.weather.visual.drawLandmarks
import io.atmos.weather.visual.landmarksFor
import io.atmos.weather.widgets.game.say
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.time.Instant
import kotlin.math.roundToInt
import kotlin.random.Random
import io.atmos.weather.ui.AppText as Text

/** The turn of the year on the home page: the last 24 hours before midnight, the first minutes after it, and the way to the first sunrise. */
internal object NewYearEve {
    const val BEFORE = 24 * 3600_000L
    /** The greeting has the card to itself while the great fireworks last. */
    const val PARTY = FestivalCalendar.SHOW_SECONDS * 1000L
    private const val HOUR = 3600_000L
    /** Nowhere outside the polar night is the first sunrise further away than this. */
    const val AFTER = 27 * HOUR

    enum class Phase { COUNT, PARTY, SUN, MORNING, GONE }

    /** [target]: the midnight; [year]: the year that begins with it. */
    class Eve(val target: Long, val year: Int) {
        fun left(now: Long): Long = ((target - now + 999) / 1000).coerceAtLeast(0)
        fun over(now: Long) = now >= target
        /** What the card shows at [now]; [rise]: the first sunrise of the year, null where there is none (or no place yet). */
        fun phase(now: Long, rise: Long?): Phase = when {
            now < target -> Phase.COUNT
            rise == null -> if (now < target + HOUR) Phase.PARTY else Phase.GONE
            now < minOf(target + PARTY, rise) -> Phase.PARTY
            now < rise -> Phase.SUN
            now < rise + HOUR -> Phase.MORNING
            else -> Phase.GONE
        }
    }

    /** The first sunrise after midnight at [city], worked out from the sun itself (the same reckoning as 日月與月相), to the second. */
    fun sunrise(city: WeatherCity, eve: Eve): Long? = runCatching {
        org.shredzone.commons.suncalc.SunTimes.compute().on(Instant.ofEpochMilli(eve.target).atZone(FestivalCalendar.zone)).at(city.coordinate.latitude, city.coordinate.longitude)
            .limit(java.time.Duration.ofMillis(AFTER - HOUR)).execute().rise?.toInstant()?.toEpochMilli()
    }.getOrNull()

    /** The sky over the card, [minutes] after sunrise (before it: less than nought): night, the first grey, the red of dawn, day. */
    fun sky(minutes: Float): List<Color> {
        var i = 0; while (i < DAWN.size - 2 && DAWN[i + 1].first < minutes) i++
        val (a, from) = DAWN[i]; val (b, to) = DAWN[i + 1]; val k = ((minutes - a) / (b - a)).coerceIn(0f, 1f)
        return from.indices.map { androidx.compose.ui.graphics.lerp(from[it], to[it], k) }
    }
    val NIGHT = listOf(Color(0xFF030814), Color(0xFF081A38), Color(0xFF0E2C50), Color(0xFF1A2430))
    private val DAWN = listOf(-100f to NIGHT, -60f to listOf(Color(0xFF071632), Color(0xFF123A66), Color(0xFF3B7194), Color(0xFFE2AE74)), -28f to listOf(Color(0xFF123E72), Color(0xFF3C7DAE), Color(0xFFB3BDB2), Color(0xFFFFB35C)),
        0f to listOf(Color(0xFF2468AE), Color(0xFF69A9D8), Color(0xFFF2D6A4), Color(0xFFFFC252)), 45f to listOf(Color(0xFF2F7FD0), Color(0xFF6DB0E8), Color(0xFFBFDDF0), Color(0xFFFFE7B0)))

    fun at(millis: Long): Eve? {
        val year = Instant.ofEpochMilli(millis).atZone(FestivalCalendar.zone).year
        for (y in listOf(year, year + 1)) { val t = FestivalCalendar.midnights(y)[0].first; if (millis >= t - BEFORE && millis < t + AFTER) return Eve(t, y) }
        return null
    }

    class Then(val temp: Int, val rain: Int?, val code: Int?)
    /** What the forecast says of the very hour of [at]; null where it says nothing. */
    fun weather(w: WeatherSnapshot?, at: Long): Then? {
        fun far(h: io.atmos.weather.domain.model.HourlyWeather) = kotlin.math.abs(h.at.toEpochMilli() - at)
        val h = w?.hourly?.minByOrNull(::far)?.takeIf { far(it) <= 30 * 60_000 } ?: return null
        return h.temperatureC?.let { Then(it.roundToInt(), h.precipitationProbabilityPct, h.weatherCode) }
    }

    private const val EVERY = 1500L
    /** Gold, red, white, blue and green over the dark blue; violet and pink become gold. */
    private fun calm(c: Int) = if (c == 0xFFC77DFF.toInt() || c == 0xFFFF7AD9.toInt() || c == 0xFF6E8BFF.toInt()) Fireworks.GOLD else c
    /** The full, round ones: in a small sky a ring or a heart looks like something drawn by mistake. */
    private val FULL = listOf(Fireworks.Type.PEONY, Fireworks.Type.CHRYSANTHEMUM, Fireworks.Type.WILLOW, Fireworks.Type.DOUBLE, Fireworks.Type.GLITTER)
    /** The fireworks over the card at [ms]: one every second and a half, and three times as many once the year has begun. Each with the second it is in. */
    fun shells(ms: Long, party: Boolean): List<Pair<Fireworks.Shell, Float>> {
        val step = if (party) EVERY / 3 else EVERY; val slot = Math.floorDiv(ms, step)
        return (slot - 6500 / step..slot).map { n -> Random(n * 7919 + 31).let { r -> Fireworks.shell(r, 0f).let { it.copy(type = FULL[r.nextInt(FULL.size)], colour = calm(it.colour), second = calm(it.second), count = 110, speed = it.speed * 1.2f, apex = .14f + it.apex * .9f) } } to (ms - n * step) / 1000f }.filter { (sh, s) -> s <= sh.end }
    }

    /** True while the home page shows the card: the small countdown at the bottom of the page would say it twice. */
    var shown by mutableStateOf(false)
}

private val Ink = Color(0xFFFFF8E8)
private val Soft = Color(0xFFD3E1F0)
private val Gold = Color(0xFFFFD98A)
private val Lit = TextStyle(shadow = Shadow(Color(0xCC04101F), Offset(0f, 1.5f), 12f))

/**
 * 跨年倒數 on the home page. The night sky over the skyline of one's own place, fireworks in it, the time left
 * in rolling digits, and what the weather will be at midnight. After midnight the greeting, then the time left to
 * the first sunrise of the year there: the sky grows light with it, the sun comes up behind the skyline, and an
 * hour later the card is gone. A tap anywhere sends up a firework there.
 * [fixed] holds the clocks still for a drawing.
 */
@Composable
fun HomeNewYearCountdown(snapshot: WeatherSnapshot?, active: Boolean = true, fixed: Long? = null) {
    // Like every festive layer it never runs by itself in a test: its endless frames would keep one from ever resting.
    if ((fixed == null && FestivalDirector.disabled) || !rememberBooleanSetting(FestivalDirector.SETTING, true)) return
    // Woken every quarter of a minute on ordinary days, on the second while it counts.
    val now = remember { mutableLongStateOf(fixed ?: System.currentTimeMillis()) }
    var eve by remember { mutableStateOf(NewYearEve.at(now.longValue)) }
    LaunchedEffect(fixed, active) {
        if (fixed == null) while (active) {
            val t = System.currentTimeMillis(); now.longValue = t; val e = NewYearEve.at(t); if (e?.target != eve?.target) eve = e
            delay(if (e == null) 15_000 - t % 15_000 else 1_000 - t % 1_000)
        }
    }
    val e = eve ?: return
    val city = snapshot?.city; val rise = remember(e.target, city?.coordinate) { city?.let { NewYearEve.sunrise(it, e) } }
    val phase by remember(e, rise) { androidx.compose.runtime.derivedStateOf { e.phase(now.longValue, rise) } }
    if (phase == NewYearEve.Phase.GONE) return
    val still = rememberAppleReduceMotion(); val density = LocalDensity.current; val light = GlassQuality.current() == GlassQuality.Level.LIGHT
    val scene = remember(density.density, light) { FestivalScene(density.density * .74f, light) }
    val clock = remember { mutableLongStateOf(fixed ?: DecorFrames.time(System.nanoTime()) / 1_000_000) }
    var seen by remember { mutableStateOf(false) }; val moving = active && seen && !still && fixed == null
    HighRateMotion(moving)
    LaunchedEffect(moving) { var last = 0L; while (moving) { last = awaitDecorFrame(last, DecorFrames.PARTICLES); clock.longValue = last / 1_000_000 } }
    DisposableEffect(active, seen) { NewYearEve.shown = active && seen; onDispose { NewYearEve.shown = false } }
    // Fireworks sent up by hand: each with the moment it was asked for.
    val own = remember { ArrayDeque<Pair<Fireworks.Shell, Long>>() }; val haptics: HapticEngine? = LocalHapticEngine.current
    var size by remember { mutableStateOf(IntSize.Zero) }
    // The waterline: the city stands on it, everything above is mirrored below.
    var shore by remember { mutableStateOf(0f) }
    val skyline by produceState<ImageBitmap?>(null, size.width, city?.name) {
        if (size.width > 0 && city != null) value = withContext(Dispatchers.Default) { runCatching {
            paintCity(landmarksFor(city.name, city.coordinate.latitude, city.coordinate.longitude), city.name.hashCode(), size.width, density)
        }.getOrNull() }
    }
    val world = androidx.compose.ui.graphics.rememberGraphicsLayer()
    val shape = RoundedCornerShape(26.dp)
    Box(Modifier.padding(bottom = 12.dp).fillMaxWidth().testTag("home-new-year").onGloballyPositioned { seen = it.boundsInWindow().height > 1f }.onSizeChanged { size = it }
        .clip(shape).border(1.dp, Gold.copy(alpha = .32f), shape)
        .pointerInput(e.target) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = true); val up = waitForUpOrCancellation() ?: return@awaitEachGesture
                if (still || (up.position - down.position).getDistance() > viewConfiguration.touchSlop) return@awaitEachGesture
                val sh = Fireworks.shell(Random(System.nanoTime()), 0f)
                own.addLast(sh.copy(rise = .42f, x = up.position.x / this.size.width, apex = (up.position.y / this.size.height).coerceIn(.08f, .9f), count = 72, speed = .6f) to clock.longValue)
                while (own.size > 5) own.removeFirst()
                haptics?.play(HapticEngine.Event.TAP)
            }
        }) {
        Canvas(Modifier.matchParentSize().clearAndSetSemantics { }) {
            val px = density.density; val ms = clock.longValue; val time = now.longValue; val wide = this.size.width; val foot = if (shore > 0f) shore else this.size.height * .8f
            // Minutes after the first sunrise; long before it, it is simply night.
            val dawn = if (rise != null) (time - rise) / 60_000f else -1000f; val night = ((-25f - dawn) / 45f).coerceIn(0f, 1f); val sky = NewYearEve.sky(dawn)
            world.compositingStrategy = androidx.compose.ui.graphics.layer.CompositingStrategy.Offscreen
            world.record(density, layoutDirection, IntSize(wide.toInt().coerceAtLeast(1), foot.toInt().coerceAtLeast(1))) {
                drawRect(Brush.verticalGradient(0f to sky[0], .4f to sky[1], .78f to sky[2], 1f to sky[3]))
                // Stars that breathe, each at its own pace.
                if (night > 0f) for (i in 0 until 46) {
                    val a = .35f + .4f * kotlin.math.sin(ms % 628_318 / 1000f * (.6f + FestivalScene.rnd(i, 3)) + i * 2.1f)
                    drawCircle(Color.White.copy(alpha = a.coerceIn(.08f, .85f) * night), (.45f + FestivalScene.rnd(i, 5) * .8f) * px, Offset(FestivalScene.rnd(i, 1) * wide, FestivalScene.rnd(i, 2) * foot * .72f))
                }
                // The lights of the city on the haze above it.
                drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color(0xFFC8742A).copy(alpha = .62f * night)), foot - 104.dp.toPx(), foot), blendMode = androidx.compose.ui.graphics.BlendMode.Plus)
                if (dawn > -45f) {
                    // The glow comes first, then the sun itself: its upper edge touches the water at the very minute of sunrise.
                    val r = 25.dp.toPx(); val at = Offset(wide * .5f, foot + r - (dawn / 34f).coerceIn(-.2f, 1f) * foot * .5f)
                    val warm = ((dawn + 45f) / 45f).coerceIn(0f, 1f); val reach = foot * (.55f + .45f * warm)
                    drawCircle(Brush.radialGradient(listOf(Color(0xFFFFF0C4).copy(alpha = .85f * warm), Color(0xFFFFA45E).copy(alpha = .32f * warm), Color.Transparent), at, reach), reach, at)
                    if (dawn > -1f) drawCircle(Brush.radialGradient(listOf(Color(0xFFFFFFF6), Color(0xFFFFEDB8)), at, r), r, at)
                }
                if (!still && time < e.target + 3600_000L) with(scene) { for ((sh, s) in NewYearEve.shells(ms, phase == NewYearEve.Phase.PARTY)) fireworks(listOf(sh), s) }
                // By day the houses take the colour of the light.
                val lit = ((dawn + 45f) / 60f).coerceIn(0f, 1f)
                skyline?.let { drawImage(it, topLeft = Offset(0f, foot - it.height), colorFilter = if (lit > 0f) androidx.compose.ui.graphics.ColorFilter.tint(Color(0xFFFFC98A).copy(alpha = .14f * lit), androidx.compose.ui.graphics.BlendMode.SrcAtop) else null) }
                if (!still) with(scene) { for ((sh, at) in own) { val s = (ms - at) / 1000f; if (s in 0f..sh.end) fireworks(listOf(sh), s) } }
            }
            drawLayer(world)
            // The water: all of that upside down, a little shorter, in strips that sway more the nearer they are.
            val deep = this.size.height - foot; val strips = if (light || still) 1 else 12; val sway = ms % 62_832 / 1000f
            for (k in 0 until strips) {
                val top = foot + deep * k / strips; val low = foot + deep * (k + 1) / strips + 1f; val dx = if (strips == 1) 0f else kotlin.math.sin(sway * 1.7f + k * 1.3f) * (.5f + k * .42f) * px
                drawContext.canvas.run { save(); clipRect(0f, top, wide, low); translate(dx - wide * .02f, foot + foot * .62f); scale(1.04f, -.62f); drawLayer(world); restore() }
            }
            drawRect(Brush.verticalGradient(listOf(Color(0xFF04101F).copy(alpha = .30f + .10f * night), Color(0xFF04101F).copy(alpha = .62f + .16f * night)), foot, this.size.height), Offset(0f, foot), androidx.compose.ui.geometry.Size(wide, deep))
            // Glints on it.
            if (!still) for (i in 0 until 16) {
                val a = kotlin.math.sin(sway * (.8f + FestivalScene.rnd(i, 11)) + i * 1.9f); if (a <= 0f) continue
                val y = foot + deep * (.04f + .9f * FestivalScene.rnd(i, 12)); val x = wide * FestivalScene.rnd(i, 13); val l = (8f + 16f * FestivalScene.rnd(i, 14)) * px
                drawLine(Color(0xFFFFE3B8).copy(alpha = .26f * a), Offset(x - l / 2, y), Offset(x + l / 2, y), .9f * px, androidx.compose.ui.graphics.StrokeCap.Round)
            }
            drawLine(Brush.horizontalGradient(listOf(Color.Transparent, Color(0xFFFFE3B8).copy(alpha = .5f), Color.Transparent)), Offset(0f, foot), Offset(wide, foot), .8f * px)
        }
        Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            AnimatedContent(phase, transitionSpec = { (fadeIn(tween(420)) + scaleIn(spring(.55f, 260f), .7f)) togetherWith fadeOut(tween(220)) }, contentAlignment = Alignment.Center, label = "new-year") { p ->
                when (p) {
                    NewYearEve.Phase.COUNT -> Left("跨年倒數 · ${e.year}", e.target, now) { h, m -> say("距離 {y} 年還有 {h} 小時 {m} 分鐘", "y" to e.year, "h" to h, "m" to m) }
                    NewYearEve.Phase.SUN -> Left(say("今年第一個日出 {t}", "t" to clockOf(rise ?: e.target)), rise ?: e.target, now) { h, m -> say("距離今年第一個日出還有 {h} 小時 {m} 分鐘", "h" to h, "m" to m) }
                    NewYearEve.Phase.MORNING -> Greeting(say("早安，{y}！", "y" to e.year), "今年的第一個日出", 40)
                    else -> Greeting("${e.year}", "新年快樂！", 84)
                }
            }
            // Here the city stands, with nothing written over it.
            androidx.compose.foundation.layout.Spacer(Modifier.height(108.dp).fillMaxWidth().onGloballyPositioned { shore = it.positionInParent().y + it.size.height })
            val then = remember(snapshot, e, rise, phase) { when (phase) { NewYearEve.Phase.COUNT -> NewYearEve.weather(snapshot, e.target); NewYearEve.Phase.SUN -> rise?.let { NewYearEve.weather(snapshot, it) }; else -> null } }
            androidx.compose.foundation.layout.FlowRow(Modifier.padding(top = 14.dp).fillMaxWidth().heightIn(min = 40.dp), horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(10.dp), itemVerticalAlignment = Alignment.CenterVertically) {
                if (then != null) {
                    val t = "${Temp.of(then.temp)}°"; val p = "${then.rain}%"
                    // For the sunrise the sky itself matters: whether the sun will be seen at all.
                    val line = if (phase == NewYearEve.Phase.SUN) listOfNotNull(io.atmos.weather.domain.model.WeatherDescriptions.fromCode(then.code)?.let { trd(it) }, t, then.rain?.let { trd("降雨") + " " + p }).joinToString(" · ")
                        else if (then.rain != null) say("跨年那一刻 {t} · 降雨 {p}", "t" to t, "p" to p) else say("跨年那一刻 {t}", "t" to t)
                    Text(line, color = Ink, textAlign = TextAlign.Center, fontSize = 15.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold, style = Lit)
                }
                // The last ten minutes belong to the real thing.
                val early by remember(e) { androidx.compose.runtime.derivedStateOf { e.left(now.longValue) > FestivalCalendar.COUNTDOWN_MINUTES * 60 } }
                if (early) Text("先看煙火", Modifier.iosJellyPress().appleFace(Color.White.copy(alpha = .18f), dark = true).clickable(role = Role.Button) { FestivalDirector.startPreview(Festival.NEW_YEARS_EVE) }
                    .padding(horizontal = 16.dp, vertical = 10.dp), color = Ink, fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
            }
        }
    }
}

private fun clockOf(at: Long) = java.time.format.DateTimeFormatter.ofPattern("HH:mm", java.util.Locale.ROOT).format(Instant.ofEpochMilli(at).atZone(java.time.ZoneId.systemDefault()))

/** Light on metal: what is drawn becomes white above, gold below. */
private fun Modifier.gilded() = graphicsLayer(compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen).drawWithContent {
    drawContent(); drawRect(Brush.verticalGradient(0f to Color.White, .42f to Color(0xFFFFF4D6), .74f to Color(0xFFFFCF7A), 1f to Color(0xFFF2A65A)), blendMode = androidx.compose.ui.graphics.BlendMode.SrcAtop)
}

@Composable private fun Greeting(words: String, under: String, large: Int) = Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
    Text(words, Modifier.fillMaxWidth().gilded(), color = Color.White, fontSize = large.sp, lineHeight = (large * 1.16f).sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
    Text(under, color = Ink, fontSize = if (large > 60) 24.sp else 17.sp, lineHeight = if (large > 60) 32.sp else 24.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, style = Lit)
}

/** Hours, minutes and seconds left until [target], as large as the card allows; [spoken] tells hours and minutes to a screen reader. */
@Composable private fun Left(title: String, target: Long, now: androidx.compose.runtime.MutableLongState, spoken: (Long, Long) -> String) = Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
    fun left(): Long = ((target - now.longValue + 999) / 1000).coerceAtLeast(0)
    Text(title, color = Ink, fontSize = 17.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, letterSpacing = .6.sp, style = Lit)
    // One sentence for a screen reader, by the minute: digits that change every second would be read without end.
    val minutes by remember(target) { androidx.compose.runtime.derivedStateOf { (left() + 59) / 60 } }; val words = spoken(minutes / 60, minutes % 60)
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 4.dp).clearAndSetSemantics { contentDescription = words }, contentAlignment = Alignment.Center) {
        // The size comes from the width, not from the text size of the phone: six digits and two colons always share one line.
        val one = (maxWidth.value / 4.55f).coerceIn(48f, 92f); val size = with(LocalDensity.current) { one.dp.toSp() }
        Row(verticalAlignment = Alignment.Top) {
            for ((i, unit) in listOf("小時", "分鐘", "秒").withIndex()) {
                if (i > 0) Canvas(Modifier.padding(horizontal = (one * .07f).dp).size((one * .1f).dp, (one * 1.2f).dp)) {
                    // The two dots breathe with the seconds.
                    val a = if (left() % 2 == 0L) 1f else .55f; val r = this.size.width * .5f
                    drawCircle(Gold.copy(alpha = a), r, Offset(center.x, this.size.height * .41f)); drawCircle(Gold.copy(alpha = a), r, Offset(center.x, this.size.height * .66f))
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Roll(size, FontWeight.Medium, Color.White, Modifier.gilded()) { val s = left(); "%02d".format(java.util.Locale.ROOT, when (i) { 0 -> s / 3600; 1 -> s / 60 % 60; else -> s % 60 }) }
                    Text(unit, Modifier.offset(y = (-one * .1f).dp), color = Soft, fontSize = 14.sp, lineHeight = 18.sp, maxLines = 1, softWrap = false, style = Lit)
                }
            }
        }
    }
}

/** The city by night on the shore: rows of houses with their lights on, and the landmarks of the place in front. Its lower edge is the waterline. */
private fun paintCity(picks: List<io.atmos.weather.visual.LandmarkSpec>, seed: Int, width: Int, density: androidx.compose.ui.unit.Density): ImageBitmap {
    val d = density.density; val whole = (230 * d).toInt(); val foot = (whole * .9f).toInt(); val out = ImageBitmap(width, foot); val r = Random(seed)
    androidx.compose.ui.graphics.drawscope.CanvasDrawScope().draw(density, androidx.compose.ui.unit.LayoutDirection.Ltr, androidx.compose.ui.graphics.Canvas(out), androidx.compose.ui.geometry.Size(width.toFloat(), whole.toFloat())) {
        for ((row, wall) in listOf(Color(0xFF2F5270), Color(0xFF10243C)).withIndex()) {
            var x = -r.nextFloat() * 14f * d
            while (x < width) {
                val w = (9f + r.nextFloat() * 15f) * d; val c = (x + w / 2) / width
                // Low houses at the foot of the tower and where the sun comes up.
                val near = kotlin.math.abs(c - .7f) < .1f || kotlin.math.abs(c - .5f) < .08f
                val h = (if (row == 0) 26f + r.nextFloat() * 42f else 12f + r.nextFloat() * 28f) * d * (if (near) .45f else 1f)
                drawRect(wall, Offset(x, foot - h), androidx.compose.ui.geometry.Size(w, h))
                if (r.nextFloat() < .2f) drawLine(wall, Offset(x + w / 2, foot - h), Offset(x + w / 2, foot - h - 7 * d), 1f * d)
                var wy = foot - h + 3.5f * d
                while (wy < foot - 3 * d) { var wx = x + 2.6f * d; while (wx < x + w - 2.6f * d) { if (r.nextFloat() < (if (row == 0) .26f else .36f)) drawRect(Color(if (r.nextInt(5) == 0) 0xFFBFE3FF else 0xFFFFD48A).copy(alpha = if (row == 0) .5f else .85f), Offset(wx, wy), androidx.compose.ui.geometry.Size(1.5f * d, 1.9f * d)); wx += 3.6f * d }; wy += 4.4f * d }
                x += w + r.nextFloat() * 3f * d
            }
        }
        // Twice: they are painted a little transparent, and houses would shine through them.
        if (picks.isNotEmpty()) repeat(2) { drawLandmarks(picks, Color(0xFF10345E), Color(0xFFA8C6E4), true, 0f, fadeGround = false, ridge = false) }
    }
    return out
}

package io.atmos.weather.widgets.game

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.atmos.weather.haptics.Fx
import io.atmos.weather.haptics.HapticEngine
import io.atmos.weather.ui.AppText as Text
import io.atmos.weather.ui.rememberAppleReduceMotion
import io.atmos.weather.ui.trd
import io.atmos.weather.widgets.BuddyExpression
import io.atmos.weather.widgets.BuddyFace
import io.atmos.weather.widgets.BuddyMood
import io.atmos.weather.widgets.game.three.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/** What the buddy is up to at home, apart from standing there. */
internal class HomeStage(val house: House) {
    val puppet = Puppet(); val sparks = Sparks(); internal var x = .5f; private set; private var goal = .5f; private var facing = 1f; private var idle = 2f; var clock = 0f; private set
    var asleep = false; private var snore = 0f; private var busy = 0f; internal var food: Food? = null; private set; internal var foodAt = 0f; private set; internal var ball = -1f; private set; internal var kicks = 0; private set; internal var heartsSeq = 0; private set; internal var heartsN = 1; private set; var stroked = 0f; internal var prank = -1f; private set; internal var prankKind = 0; private set
    var w = 1f; var h = 1f; val size get() = min(h * .56f, w * .52f); val ground get() = h * .86f; val px get() = w * x
    /** The face for right now, out of those that fit its mood, the weather and the hour. */
    fun mind() { val snap = house.snapshot; val weather = BuddyMood.Weather(snap?.condition, snap?.temperatureC); val hour = java.time.LocalTime.now().hour; val pool = BuddyExpression.pool(BuddyMood.face(house.mood, weather), weather, hour, snap?.isDay != false); puppet.wearFace(BuddyExpression.pick(pool, System.nanoTime())) }
    fun face(f: BuddyFace?, seconds: Float = 3.4f) { puppet.wearFace(f); busy = seconds }
    fun act(a: Act, f: BuddyFace?) { goal = x; puppet.play(a); face(f) }
    fun eat(f: Food) { food = f; foodAt = 0f; goal = x }
    fun kickBall() { ball = 0f; kicks = 0; goal = x; face(BuddyFace.PLAY_BALL, 4f) }
    /** April's jokes: it vanishes and looks out from the side, stands on its head, or grows to the ceiling. */
    fun joke() { prank = 0f; prankKind = (clock * 7f).toInt() % 3 }
    val joking get() = prank >= 0f
    fun hearts(at: Offset, n: Int) { heartsN = n; heartsSeq++; if (!Engine3.broken) return; sparks.burst(Sparks.Kind.HEART, at.x, at.y, n, h * .34f, 0xFFFF5C86.toInt(), h * .018f, 1.1f, -90f, 80f, -h * .25f, 1.4f) }
    /** What goes on, for the world in the round. */
    private var coinsAt = house.shownAt
    fun tell(o: Stage3World) { o.mateAct = puppet.act; o.mateSeq = puppet.plays; o.mateX = x; o.moving = puppet.face?.name; o.mateFeel = puppet.feeling?.name ?: if (house.save.look.classic) null else house.mood.let { m -> if (m.happy > 60f) "HAPPY" else "CALM" }; o.asleep = asleep; o.stroked = stroked; if (o.heartsSeq != heartsSeq) { o.heartsN = heartsN; o.heartsSeq = heartsSeq }; o.ball = ball; o.kicks = kicks; if (coinsAt != house.shownAt) { coinsAt = house.shownAt; house.shown?.coins?.takeIf { it >= 10 }?.let { n -> o.coinsN = 4 + n / 6; o.coinsSeq++; house.play(Fx.COINS, .6f) } }; o.joke = if (joking) prankKind else -1; o.jokeAt = prank.coerceAtLeast(0f); o.lookX = puppet.lookX; o.lookY = puppet.lookY }
    fun update(dt: Float) {
        clock += dt; busy -= dt; stroked = (stroked - dt * 2.2f).coerceAtLeast(0f); val s = house.save
        if (asleep) { puppet.play(Act.SLEEP); puppet.feeling = Feeling.SLEEPY; puppet.wearFace(BuddyFace.DOZE); snore -= dt; if (snore <= 0f) { snore = 1.5f; sparks.add(Sparks.Kind.BUBBLE, px + size * .2f * facing, ground - size * .62f, size * .04f, -size * .12f, -1, size * .035f, 2.2f) } }
        else {
            if (stroked > .3f) { puppet.play(Act.PET); puppet.feeling = Feeling.LOVE } else { if (puppet.act == Act.PET) puppet.play(Act.IDLE); puppet.feeling = if (busy > 0f) null else if (s.full < 20f || house.mood.happy < 30f) Feeling.SAD else null }
            // It wanders a little when left alone.
            idle -= dt; if (idle <= 0f && busy <= 0f && stroked <= 0f && food == null && ball < 0f && prank < 0f) { idle = 3.5f + 4f * chance((clock * 10).toInt(), 401); if (chance((clock * 10).toInt(), 402) < .55f) goal = .26f + .48f * chance((clock * 10).toInt(), 403) else { puppet.play(listOf(Act.WAVE, Act.CHEER, Act.SPIN)[(chance((clock * 10).toInt(), 404) * 3).toInt().coerceIn(0, 2)]); mind() } }
            val d = goal - x; if (abs(d) > .006f) { facing = if (d > 0f) 1f else -1f; x += (if (d > 0f) 1f else -1f) * min(abs(d), dt * .16f); if (puppet.act != Act.WALK) puppet.play(Act.WALK) } else if (puppet.act == Act.WALK) puppet.play(Act.IDLE)
        }
        if (food != null) { val was = foodAt; foodAt += dt; if (was < .55f && foodAt >= .55f) { puppet.play(Act.EAT); puppet.wearFace(BuddyFace.MUNCH); puppet.feeling = Feeling.EAT; busy = 2.2f; house.play(Fx.MUNCH) }; if (foodAt > .55f && foodAt < 1.9f && (foodAt * 60).toInt() % 7 == 0) sparks.burst(Sparks.Kind.DUST, px, ground - size * .30f, 2, size * .7f, 0xFFF2D9A6.toInt(), size * .018f, .4f, -90f, 160f, size * 2.4f, 1f); if (was < 1.2f && foodAt >= 1.2f) house.play(Fx.MUNCH, .8f, 1.1f); if (foodAt > 2.1f) { food = null; hearts(Offset(px, ground - size * .6f), 5); puppet.wearFace(BuddyFace.HAPPY) } }
        if (ball >= 0f) { val was = ball; ball += dt / 1.05f; if (was < 1f && ball >= 1f) { kicks++; puppet.play(Act.KICK); house.play(Fx.DRUM, .7f, 1.3f); house.feel(HapticEngine.Event.TAP); sparks.burst(Sparks.Kind.STAR, px + size * .4f, ground - size * .2f, 6, size * 2f, 0xFFFFD34D.toInt(), size * .035f, .5f); ball = if (kicks >= 3) -1f else 0f; if (kicks >= 3) { puppet.play(Act.CHEER); puppet.wearFace(BuddyFace.CHEER) } } }
        if (prank >= 0f) { prank += dt; if (prank > 3.4f) { prank = -1f; house.play(Fx.POOF) } }
        house.dress(puppet); if (puppet.kind == io.atmos.weather.widgets.WeatherBuddyArt.Kind.SUN && asleep) puppet.kind = io.atmos.weather.widgets.WeatherBuddyArt.Kind.MOON
        puppet.dirt = ((70f - s.clean) / 60f).coerceIn(0f, 1f); puppet.speedX = if (puppet.act == Act.WALK) facing * .5f * facing else 0f; puppet.update(dt); sparks.update(dt)
    }
    fun draw(p: Pen, back: android.graphics.Bitmap?, place: String) = with(p) {
        if (back != null) picture(back, 0f, 0f, w, h) else rect(0f, 0f, w, h, 0xFFA9DAFB.toInt())
        Scenes.live(this, place, w, h, clock, house.night)
        val up = if (joking && prankKind == 1) ease(prank * 3f) * ease((3.4f - prank) * 3f) else 0f; val big = 1f + (if (joking && prankKind == 2) 1.1f * back(prank * 2f) * ease((3.4f - prank) * 3f) else 0f)
        if (joking && prankKind == 0) { val k = ease(prank * 2.4f) * ease((3.4f - prank) * 2.4f); if (prank < .22f || prank > 3.2f) sparks.burst(Sparks.Kind.DUST, px, ground - size * .4f, 3, size, -1, size * .10f, .5f); with(w * (1.13f - .16f * k), ground - size * .30f, -24f * k) { puppet.draw(this, 0f, size * .4f, size, -1f, shadow = false) } }
        else with(px, ground - size * .42f * up, 180f * up) { puppet.draw(this, 0f, size * .42f * up * (1f - 2f * 0f), size * big, facing, shadow = up < .1f) }
        food?.let { f -> val u = (foodAt / .55f).coerceIn(0f, 1f); val y = mix(-size * .2f, ground - size * .27f, easeIn(u)); val k = if (foodAt < .55f) 1f else (1f - (foodAt - .55f) / 1.35f).coerceAtLeast(0f); if (k > .05f) Foods.draw(this, f, px, y, size * .17f * (.35f + .65f * k)) }
        if (ball >= 0f) { val u = ball.coerceAtMost(1f); val dir = if (kicks % 2 == 0) 1f else -1f; val bx = mix(px + size * (1.9f), px + size * .42f, u); val hop = abs(sin(u * PI.toFloat() * 2f)) * (1f - u * .4f); val by = ground - size * .09f - hop * size * .62f; haze(bx, ground, size * .10f, size * .025f, 0xFF0B1B33.toInt(), .3f * (1f - hop * .6f)); with(bx, by, -u * 720f * dir) { dot(0f, 0f, size * .10f, Pen.round(-size * .03f, -size * .03f, size * .15f, 0xFFFFA39B.toInt(), 0xFFF2453F.toInt(), 0xFF9E1B24.toInt())); arc(0f, 0f, size * .10f, size * .05f, 0f, 180f, size * .018f, -1); arc(0f, 0f, size * .05f, size * .10f, 90f, 180f, size * .018f, -1) } }
        sparks.draw(this); Scenes.weather(this, house.sky, w, h, clock, .75f)
        if (asleep) rect(0f, 0f, w, h, 0x730A1030)
    }
}

/** The eight things to eat, drawn round (x, y) with [s] as half their size. */
internal object Foods {
    fun draw(p: Pen, f: Food, x: Float, y: Float, s: Float) = p.with(x, y, 0f, s / 10f, s / 10f) {
        when (f) {
            Food.RICE -> { shape(0xFFE3E8EE.toInt()) { moveTo(0f, -10f); cubicTo(4f, -10f, 11f, 4f, 9.6f, 7.4f); quadTo(8.6f, 9.6f, 0f, 9.6f); quadTo(-8.6f, 9.6f, -9.6f, 7.4f); cubicTo(-11f, 4f, -4f, -10f, 0f, -10f); close() }; shape(-1) { moveTo(-.4f, -9.4f); cubicTo(3f, -9.4f, 9.6f, 4f, 8.4f, 6.8f); quadTo(7f, 8.6f, -.4f, 8.6f); quadTo(-8f, 8.6f, -8.8f, 6.6f); cubicTo(-10f, 4f, -4f, -9.4f, -.4f, -9.4f); close() }; rect(-4f, 2f, 4f, 9.6f, 0xFF1F3B2C.toInt(), .8f); line(-2.6f, 3.4f, -2.6f, 8.6f, .5f, 0x4DFFFFFF) }
            Food.SWEET_POTATO -> with(0f, 0f, -22f) { oval(0f, 0f, 11f, 6f, 0xFF7A3350.toInt()); oval(-.6f, -.8f, 10f, 5f, 0xFFA5486C.toInt()); shape(0xFFFFC04D.toInt()) { moveTo(1f, -5f); cubicTo(5f, -5.6f, 11f, -3f, 11f, 0f); cubicTo(11f, 3f, 6f, 5.4f, 2f, 5f); cubicTo(4f, 2f, 3f, -2f, 1f, -5f); close() }; oval(6f, -1.4f, 2.4f, 1.2f, 0x99FFF0B0.toInt()); for (i in -1..1) line(-3f + i * 2.6f, -8f, -2f + i * 2.6f, -12f, .7f, 0x80FFFFFF.toInt()) }
            Food.DUMPLING -> { oval(0f, 8f, 11.6f, 2.8f, 0xFFC79A5C.toInt()); shape(0xFFE9DDCB.toInt()) { moveTo(-10f, 5f); cubicTo(-11f, -4f, -4f, -6f, 0f, -9f); cubicTo(4f, -6f, 11f, -4f, 10f, 5f); quadTo(0f, 10f, -10f, 5f); close() }; shape(0xFFFFF9F0.toInt()) { moveTo(-9f, 4.6f); cubicTo(-10f, -3.4f, -3.6f, -5.4f, -.4f, -8.4f); cubicTo(3f, -5.4f, 9.4f, -3.6f, 9f, 4.6f); quadTo(0f, 8.6f, -9f, 4.6f); close() }; for (i in -3..3) stroke(0x66A88E68, .6f) { moveTo(i * .5f, -7.6f); quadTo(i * 2.2f, -4f, i * 2.5f, 1.4f) }; for (i in -1..1) line(i * 3f, -11f, i * 3f + 1f, -15f, .7f, 0x80FFFFFF.toInt()) }
            Food.PINEAPPLE -> { rect(-9.6f, -5f, 9.6f, 7f, 0xFFC98A3C.toInt(), 2.4f); rect(-9f, -5.6f, 9f, 5.6f, Pen.down(-5.6f, 5.6f, 0xFFFFDF94.toInt(), 0xFFEDB04F.toInt()), 2.2f); for (i in -1..1) { line(i * 5f - 3f, -4f, i * 5f + 3f, 4f, .5f, 0x66A8691E); line(i * 5f + 3f, -4f, i * 5f - 3f, 4f, .5f, 0x66A8691E) }; oval(0f, 1f, 3f, 2f, 0x80FFC02E.toInt()) }
            Food.TANGYUAN -> { oval(0f, 5f, 11.6f, 5.4f, 0xFFB8443C.toInt()); shape(0xFFE2574C.toInt()) { moveTo(-11.6f, 2f); cubicTo(-10f, 12f, 10f, 12f, 11.6f, 2f); close() }; oval(0f, 2f, 11.6f, 3.4f, 0xFFFFF0D8.toInt()); for ((dx, dy, c) in listOf(Triple(-5f, 0f, -1), Triple(1f, -1f, 0xFFFFB3C7.toInt()), Triple(6f, .8f, -1), Triple(-1f, 2.4f, 0xFFFFD98A.toInt()))) { dot(dx, dy, 3.2f, c); dot(dx - 1f, dy - 1.1f, .9f, 0xCCFFFFFF.toInt()) }; for (i in -1..1) stroke(0x99FFFFFF.toInt(), .8f) { moveTo(i * 4f, -5f); quadTo(i * 4f + 1.6f, -8f, i * 4f, -10.6f); quadTo(i * 4f - 1.6f, -13f, i * 4f, -15f) } }
            Food.BUBBLE_TEA -> { line(2f, -8f, 4.6f, -16f, 1.9f, 0xFFFF7FA8.toInt()); shape(Pen.down(-9f, 10f, 0xFFF6DFC0.toInt(), 0xFFC08850.toInt())) { moveTo(-6.6f, -8f); lineTo(6.6f, -8f); lineTo(5f, 10f); lineTo(-5f, 10f); close() }; for (i in 0..7) dot(-3.4f + (i % 4) * 2.3f, 8f - (i / 4) * 2.5f, 1.2f, 0xFF3A2218.toInt()); rect(-7.6f, -9.8f, 7.6f, -7f, -1, 1.2f); line(-4.4f, -5f, -3.6f, 4f, 1f, 0x80FFFFFF.toInt()) }
            Food.MANGO_ICE -> { shape(-1) { moveTo(-9f, 2f); cubicTo(-9f, -8f, -4f, -12f, 0f, -12f); cubicTo(4f, -12f, 9f, -8f, 9f, 2f); close() }; for ((dx, dy) in listOf(-5f to -3f, 0f to -7f, 5f to -3f, -2f to -1f, 3f to -.6f)) with(dx, dy, dx * 6f) { rect(-2.1f, -2.1f, 2.1f, 2.1f, 0xFFFFB02E.toInt(), .8f); rect(-1.6f, -1.8f, .6f, -.6f, 0x99FFE9A8.toInt(), .5f) }; shape(0xFF7FC8E8.toInt()) { moveTo(-11.6f, 1f); lineTo(11.6f, 1f); cubicTo(10f, 8f, 6f, 10f, 0f, 10f); cubicTo(-6f, 10f, -10f, 8f, -11.6f, 1f); close() }; oval(-4f, 4f, 3f, 1.4f, 0x66FFFFFF) }
            Food.CAKE -> { shape(0xFFF3C98A.toInt()) { moveTo(-10f, 1f); lineTo(10f, -2f); lineTo(10f, 7f); lineTo(-10f, 10f); close() }; shape(0xFFFF9DB6.toInt()) { moveTo(-10f, 4.4f); lineTo(10f, 1.4f); lineTo(10f, 3.6f); lineTo(-10f, 6.6f); close() }; shape(0xFFFFFAF6.toInt()) { moveTo(-10f, 1.6f); lineTo(2f, -8f); lineTo(10f, -2f); lineTo(10f, 0f); quadTo(5f, 3f, 2f, .8f); quadTo(-2f, 4.4f, -5f, 2f); quadTo(-8f, 4.6f, -10f, 1.6f); close() }; dot(1f, -8.6f, 3.6f, 0xFFE8344A.toInt()); shape(0xFF5DB95A.toInt()) { moveTo(-1.4f, -11f); lineTo(1f, -13.4f); lineTo(3.4f, -11f); quadTo(1f, -10f, -1.4f, -11f); close() }; dot(0f, -9.4f, .6f, 0xFFFFE08A.toInt()); dot(2f, -8f, .6f, 0xFFFFE08A.toInt()) }
        }
        Unit
    }
}

private enum class Room { GROWTH, FACE, NAME, SOUND, FOOD, BATH, WALK, GAMES, CAPSULE, CLOSET, DAILY, STORY, BAG, ABILITY, MEDALS, EVENTS, FORTUNE }

/**
 * 我的 Q 版夥伴: its home. Above, the place it lives in with the weather outside; below, everything there
 * is to do. On wide screens they stand side by side.
 */
@Composable fun BuddyWorld(snapshot: io.atmos.weather.domain.model.WeatherSnapshot?, onClose: () -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current; val haptics = io.atmos.weather.haptics.LocalHapticEngine.current
    val house = remember { House(ctx, haptics) }; house.snapshot = snapshot; io.atmos.weather.haptics.FxSounds(); MusicStage()
    LaunchedEffect(Unit) { Engine3.warm(ctx); BuddyExpression.load(ctx); BuddyMood.visit(ctx); house.mood = BuddyMood.now(ctx); house.change { } }
    // Nobody plays before the two of them have been made.
    if (!house.save.born) { house.Song(Tune.HOME, 0f); Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)); BirthPage(house, onClose); return }
    var touched by remember { mutableStateOf(false) }; DisposableEffect(Unit) { onDispose { if (touched) io.atmos.weather.widgets.WidgetSync.refreshCached(ctx) } }
    var room by rememberSaveable { mutableStateOf<Room?>(null) }; val stage = remember { HomeStage(house) }; val world = remember { Stage3World() }; val p = MaterialTheme.colorScheme
    house.Song(if (stage.asleep || house.night) Tune.NIGHT else Tune.HOME, if (room == Room.GROWTH || room == Room.CAPSULE || room == Room.EVENTS || room == Room.FACE || room == Room.CLOSET || room == Room.BATH) .85f else if (stage.ball >= 0f) 1f else 0f)
    var words by remember { mutableStateOf<String?>(null) }; var wordsAt by remember { mutableIntStateOf(0) }; fun speak(t: String) { words = t; wordsAt++ }
    LaunchedEffect(wordsAt) { delay(3600); words = null; stage.mind(); delay(9000); if (!stage.asleep && Random.nextInt(3) == 0) { Growth.nature(house.save)?.let { speak(trd(it.saying)) } } else if (!stage.asleep) { val w = BuddyMood.Weather(house.snapshot?.condition, house.snapshot?.temperatureC); speak(BuddyMood.line(BuddyMood.face(house.mood, w), w, (System.currentTimeMillis() / 12_000L).toInt())) } }
    val s = house.save; val run = Event.on(java.time.LocalDate.ofEpochDay(s.today)); val april = run?.event == Event.APRIL_FOOLS || s.worn[Slot.SCENE] == "upside"
    fun pet(at: Offset, n: Int) { if (stage.asleep) return; stage.hearts(at, n); touched = true }
    var lastPet by remember { mutableLongStateOf(0L) }
    fun stroke(at: Offset) { if (stage.asleep) return; stage.stroked = 1f; pet(at, 1); val now = System.currentTimeMillis(); if (now - lastPet > 900) { lastPet = now; speak(BuddyMood.pet(ctx, now)); house.mood = BuddyMood.now(ctx); house.change { BuddyGame.pet(it) }.let { r -> if (r.levels.isNotEmpty()) house.earn(r) }; house.play(Fx.BUBBLE, .35f, 1.2f + Random.nextFloat() * .3f); house.feel(HapticEngine.Event.TAP) } }

    // How much of the picture lies under the name: the two stand below it.
    var tall by remember { mutableIntStateOf(0) }; var lid by remember { mutableIntStateOf(0) }; SideEffect { world.top = if (tall > 0) lid / tall.toFloat() else 0f }
    val stageBox: @Composable (Modifier) -> Unit = { m ->
        var box by remember { mutableStateOf(IntSize.Zero) }; val place = s.worn[Slot.SCENE] ?: "weather"; val back = rememberPlace(place, house.night, house.sky, box.width, box.height); val frame = remember { mutableIntStateOf(0) }; val pen = remember { Pen() }; val reduce = rememberAppleReduceMotion(); val flat = Engine3.broken; house.fill(world, place)
        GameLoop(room == null && !reduce, frame) { stage.update(it); stage.tell(world) }; LaunchedEffect(reduce, s.worn.toMap(), s.look) { if (reduce) { stage.update(.016f); frame.intValue++ } }
        Box(m.onSizeChanged { box = it; tall = it.height; stage.w = it.width.toFloat(); stage.h = it.height.toFloat() }.testTag("buddy-stage").semantics { contentDescription = trd("Q 版夥伴，點一下打招呼，摸摸會冒愛心，點兩下翻跟斗，長按抱抱") }
            .pointerInput(Unit) { detectTapGestures(onTap = { at -> if (stage.asleep) { stage.asleep = false; stage.act(Act.CHEER, BuddyFace.MORNING); speak(house.care(BuddyMood.Care.WAKE)) } else if (april && Random.nextInt(3) == 0 && !stage.joking) { stage.joke(); house.play(Fx.POOF); speak(trd(listOf("我不見了！", "地板在上面！", "我長大了！").random())) } else { stage.act(Act.WAVE, BuddyFace.HAPPY); stroke(at) } },
                onDoubleTap = { if (!stage.asleep) { stage.act(Act.SPIN, BuddyFace.HYPER); speak(house.care(BuddyMood.Care.TICKLE)); house.play(Fx.JUMP); house.feel(HapticEngine.Event.SNAP); touched = true } }, onLongPress = { at -> if (!stage.asleep) { stage.act(Act.HUG, BuddyFace.HUG); pet(at, 9); speak(house.care(BuddyMood.Care.HUG)); house.earn(house.change { BuddyGame.hug(it) }, quiet = true); house.play(Fx.HEART); house.feel(HapticEngine.Event.SUCCESS) } }) }
            .then(if (!flat) Modifier.pointerInput(Unit) { var onMate = false; detectDragGestures(onDragStart = { at -> onMate = hypot(at.x / size.width - world.mateAtX, (at.y / size.height - world.mateAtY) * size.height / size.width) < world.metre * .42f * size.height / size.width }, onDragEnd = { stage.puppet.lookX = 0f; stage.puppet.lookY = 0f }) { c, d -> if (onMate) { stage.puppet.lookX = ((c.position.x / size.width - world.mateAtX) * 4f).coerceIn(-1f, 1f); stage.puppet.lookY = ((c.position.y / size.height - world.mateAtY) * 4f).coerceIn(-1f, 1f); if ((stage.clock * 60).toInt() % 5 == 0) stroke(c.position) } else { c.consume(); world.orbit -= d.x / size.width * 3.2f } } } else Modifier.pointerInput(Unit) { detectDragGestures(onDragEnd = { stage.puppet.lookX = 0f; stage.puppet.lookY = 0f }) { c, _ -> stage.puppet.lookX = ((c.position.x - stage.px) / size.width * 2f).coerceIn(-1f, 1f); stage.puppet.lookY = ((c.position.y - size.height * .5f) / size.height * 2f).coerceIn(-1f, 1f); if ((stage.clock * 60).toInt() % 5 == 0) stroke(c.position) } })) {
            if (flat) Canvas(Modifier.matchParentSize()) { frame.intValue; stage.draw(pen(pen), back, place) } else { Stage(world, Modifier.matchParentSize(), room == null); Canvas(Modifier.matchParentSize()) { frame.intValue; stage.food?.let { f -> val u = (stage.foodAt / .55f).coerceIn(0f, 1f); val k = if (stage.foodAt < .55f) 1f else (1f - (stage.foodAt - .55f) / 1.35f).coerceAtLeast(0f); val s0 = world.metre * size.height * .13f; if (k > .05f) with(pen(pen)) { Foods.draw(this, f, world.mouthX * size.width, mix(-s0, world.mouthY * size.height + s0 * .9f, easeIn(u)), s0 * (.4f + .6f * k)) } } } }
            words?.let { t -> key(wordsAt) { val k = remember { Animatable(.6f) }; LaunchedEffect(Unit) { k.animateTo(1f, spring(.5f, 420f)) }; Box(Modifier.align(Alignment.TopEnd).padding(top = with(androidx.compose.ui.platform.LocalDensity.current) { lid.toDp() } + 12.dp, end = 16.dp).fillMaxWidth(.56f).wrapContentWidth(Alignment.End).graphicsLayer { scaleX = k.value; scaleY = k.value; alpha = ((k.value - .6f) * 4f).coerceIn(0f, 1f) }.clip(RoundedCornerShape(20.dp)).background(Color.White.copy(alpha = .94f)).padding(horizontal = 16.dp, vertical = 10.dp)) { Text(t, color = GameInk, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, maxLines = 3) } } }
            // Coins it found while nobody was here.
            val found = BuddyGame.found(s, System.currentTimeMillis()); if (found > 0) Pressable({ house.earn(house.change { BuddyGame.collect(it, System.currentTimeMillis()) }); speak(trd("我撿到這些，都給你！")); stage.act(Act.CHEER, BuddyFace.CHEER) }, Modifier.align(Alignment.BottomEnd).padding(14.dp).clip(RoundedCornerShape(18.dp)).background(Color(0xE6FFF4D6)).padding(horizontal = 12.dp, vertical = 8.dp), label = "收下夥伴撿到的金幣") { Row(verticalAlignment = Alignment.CenterVertically) { CoinIcon(24.dp); Text(" +$found", color = Color(0xFF8A5A10), fontSize = 17.sp, fontWeight = FontWeight.Black) } }
        }
    }
    val header: @Composable (Modifier) -> Unit = { m ->
        Row(Modifier.onSizeChanged { lid = it.height }.then(m).fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.Top) {
            Pressable(onClose, Modifier.size(44.dp).clip(CircleShape).background(Glass).border(1.dp, GlassEdge, CircleShape), label = "返回") { Icon(Icons.Rounded.ChevronLeft, null, Modifier.size(28.dp), tint = Color.White) }
            Pressable({ room = Room.NAME }, Modifier.weight(1f).padding(horizontal = 8.dp).clip(RoundedCornerShape(22.dp)).background(Glass).border(1.dp, GlassEdge, RoundedCornerShape(22.dp)).padding(horizontal = 14.dp, vertical = 7.dp), label = "取名字") { Column(Modifier.fillMaxWidth()) { Row(verticalAlignment = Alignment.CenterVertically) { Text(house.name, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Black, maxLines = 1, modifier = Modifier.weight(1f, false)); Icon(Icons.Rounded.Edit, null, Modifier.padding(start = 4.dp).size(14.dp), tint = Color.White.copy(alpha = .6f)); Spacer(Modifier.weight(1f)); Text("Lv.${s.level}", color = Color(0xFFFFE08A), fontSize = 16.sp, fontWeight = FontWeight.Black) }; Bar(BuddyGame.progress(s.xp), listOf(Color(0xFF7FD0FF), Color(0xFF8A6BFF)), Modifier.fillMaxWidth().padding(top = 4.dp), 8.dp) } }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(6.dp)) { Purse({ CoinIcon() }, s.coins, Modifier.clip(CircleShape).background(Glass).border(1.dp, GlassEdge, CircleShape), dark = true); Pressable({ room = Room.SOUND }, Modifier.size(36.dp).clip(CircleShape).background(Glass).border(1.dp, GlassEdge, CircleShape), label = "音樂與音效") { Icon(if (s.sound) Icons.Rounded.VolumeUp else Icons.Rounded.VolumeOff, null, Modifier.size(20.dp), tint = Color.White) } }
        }
    }
    val panel: @Composable ColumnScope.() -> Unit = {
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(30.dp)).background(p.surface.copy(alpha = .78f)).border(1.dp, p.onSurface.copy(alpha = .07f), RoundedCornerShape(30.dp)).padding(horizontal = 8.dp, vertical = 13.dp), horizontalArrangement = Arrangement.SpaceBetween) { NeedRing("飽足", Icons.Rounded.Restaurant, s.full, Color(0xFFFF9F0A), Modifier.weight(1f)); NeedRing("清潔", Icons.Rounded.Bathtub, s.clean, Color(0xFF32ADE6), Modifier.weight(1f)); NeedRing("開心", Icons.Rounded.EmojiEmotions, house.mood.happy, Color(0xFFFFCC00), Modifier.weight(1f)); NeedRing("精神", Icons.Rounded.Bolt, house.mood.energy, Color(0xFF34C759), Modifier.weight(1f)); NeedRing("羈絆", Icons.Rounded.Favorite, house.mood.affection, Color(0xFFFF375F), Modifier.weight(1f)) }
        val cares: @Composable RowScope.() -> Unit = {
            CareTile("餵食", Icons.Rounded.Restaurant, 0xFFFF9F0A, !stage.asleep) { room = Room.FOOD }; CareTile("洗澡", Icons.Rounded.Bathtub, 0xFF32ADE6, !stage.asleep) { room = Room.BATH }; CareTile("散步", Icons.Rounded.DirectionsWalk, 0xFF34C759, !stage.asleep) { room = Room.WALK }
            CareTile("玩球", Icons.Rounded.SportsBaseball, 0xFFFF453A, !stage.asleep) { stage.kickBall(); speak(house.care(BuddyMood.Care.PLAY)); house.earn(house.change { BuddyGame.ball(it) }, quiet = true); touched = true }; CareTile("抱抱", Icons.Rounded.Favorite, 0xFFFF375F, !stage.asleep) { stage.act(Act.HUG, BuddyFace.HUG); pet(Offset(stage.px, stage.ground - stage.size * .6f), 9); speak(house.care(BuddyMood.Care.HUG)); house.earn(house.change { BuddyGame.hug(it) }, quiet = true); house.play(Fx.HEART) }
            CareTile(if (stage.asleep) "叫醒" else "哄睡", if (stage.asleep) Icons.Rounded.WbSunny else Icons.Rounded.Bedtime, 0xFF5E5CE6, true) { if (stage.asleep) { stage.asleep = false; stage.act(Act.CHEER, BuddyFace.MORNING); speak(house.care(BuddyMood.Care.WAKE)) } else { stage.asleep = true; speak(house.care(BuddyMood.Care.SLEEP)); house.earn(house.change { BuddyGame.sleep(it) }, quiet = true); house.play(Fx.HEAL, .5f, .8f) }; touched = true }
        }
        // What one does together, all of it in sight: nothing hides beyond the edge.
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(30.dp)).background(p.surface.copy(alpha = .78f)).border(1.dp, p.onSurface.copy(alpha = .07f), RoundedCornerShape(30.dp)).padding(horizontal = 10.dp, vertical = 14.dp)) { Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) { cares() } }
        val at = rememberNow(); val live = Happenings.now(at, house.sky); if (live != null) LiveCard(house, live, at) { room = Room.EVENTS }
        StoryCard(house) { room = Room.STORY }
        GrowthCard(house) { room = Room.GROWTH }
        val tasks = BuddyGame.waitingTasks(s) + (if (BuddyGame.canCheckIn(s)) 1 else 0); val hour = java.time.LocalTime.now().hour
        Shelf("每天", listOf(Tile("養成", Icons.Rounded.Spa, 0xFF2FA88A, 0xFF9BE8B8, Growth.waiting(s, hour) + Nurture.waiting(s, at)) { room = Room.GROWTH }, Tile("打卡與任務", Icons.Rounded.EventAvailable, 0xFF2FB56B, 0xFFB9E86C, tasks) { room = Room.DAILY }, Tile(run?.event?.label ?: "活動", Icons.Rounded.Celebration, 0xFFFF4F6D, 0xFFFFA64D, BuddyGame.eventNews(s, run) + Happenings.waiting(s)) { house.change { BuddyGame.sawEvent(it, run) }; room = Room.EVENTS }, Tile("星夜占卜", Icons.Rounded.AutoAwesome, 0xFF4A55C8, 0xFFA99CFF, if (Journey.fortune(s) < 0) 1 else 0) { room = Room.FORTUNE }))
        Shelf("打扮", listOf(Tile("捏臉", Icons.Rounded.Face, 0xFFFF7AA2, 0xFFFFC2A0) { room = Room.FACE }, Tile("衣櫃", Icons.Rounded.Checkroom, 0xFF4A8CFF, 0xFF7FE0FF, s.fresh.size) { room = Room.CLOSET }, Tile("扭蛋", Icons.Rounded.Casino, 0xFFB06AF0, 0xFFFF8AC0, if (s.tickets > 0) s.tickets else 0) { room = Room.CAPSULE }))
        Shelf("冒險", listOf(Tile("能力與技能", Icons.Rounded.AutoGraph, 0xFF6A5CF0, 0xFFB9A0FF, Journey.free(s)) { room = Room.ABILITY }, Tile("背包與鍛造", Icons.Rounded.Backpack, 0xFFA8763E, 0xFFF0C684) { room = Room.BAG }, Tile("小遊戲", Icons.Rounded.SportsEsports, 0xFFFF6B4A, 0xFFFFC06A) { room = Room.GAMES }, Tile("成就", Icons.Rounded.EmojiEvents, 0xFFE09A1A, 0xFFFFE58A, BuddyGame.waitingMedals(s)) { room = Room.MEDALS }))
        Body(say("{title} · 一起過了 {n} 天", "title" to trd(BuddyGame.title(s.level)), "n" to s.days.coerceAtLeast(1)), Modifier.fillMaxWidth(), 14, TextAlign.Center)
    }
    // The room behind it all: the light of the hour, with two soft lamps in it.
    val dark = gameDark(); val high0 = if (house.night) Color(0xFF6A5CF0) else Color(0xFFFFB45C); val low0 = if (house.night) Color(0xFF2A7FB8) else Color(0xFF63B8FF)
    Box(Modifier.fillMaxSize().background(p.background).drawBehind { drawRect(Brush.verticalGradient(listOf(low0.copy(alpha = if (dark) .16f else .14f), Color.Transparent, high0.copy(alpha = if (dark) .14f else .12f)))); drawCircle(Brush.radialGradient(listOf(high0.copy(alpha = if (dark) .22f else .20f), Color.Transparent), Offset(size.width, size.height * .62f), size.width * .8f), size.width * .8f, Offset(size.width, size.height * .62f)); drawCircle(Brush.radialGradient(listOf(low0.copy(alpha = if (dark) .20f else .18f), Color.Transparent), Offset(0f, size.height * .92f), size.width * .7f), size.width * .7f, Offset(0f, size.height * .92f)) }.testTag("buddy-page")) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            if (maxWidth > maxHeight && maxWidth > 640.dp) Row(Modifier.fillMaxSize()) { Box(Modifier.weight(1.15f).fillMaxHeight()) { stageBox(Modifier.fillMaxSize()); header(Modifier.statusBarsPadding()) }; Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).statusBarsPadding().navigationBarsPadding().padding(16.dp), Arrangement.spacedBy(14.dp), content = panel) }
            else { val high = (maxHeight * .48f).coerceIn(250.dp, 620.dp); val down = rememberScrollState(); Column(Modifier.fillMaxSize().verticalScroll(down), horizontalAlignment = Alignment.CenterHorizontally) { stageBox(Modifier.fillMaxWidth().height(high).clip(RoundedCornerShape(bottomStart = 34.dp, bottomEnd = 34.dp))); Column(Modifier.widthIn(max = 760.dp).fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp).padding(top = 16.dp, bottom = 28.dp), Arrangement.spacedBy(14.dp), content = panel) }
                // Once the picture has scrolled away, what passes under the name fades out instead of showing through.
                Box(Modifier.fillMaxWidth().graphicsLayer { alpha = ((down.value - high.toPx() + 130.dp.toPx()) / 60.dp.toPx()).coerceIn(0f, 1f) }.background(Brush.verticalGradient(0f to p.background, .78f to p.background, 1f to p.background.copy(alpha = 0f))).statusBarsPadding().height(84.dp)); header(Modifier.statusBarsPadding()) }
        }
        RewardBanner(house, Modifier.align(Alignment.TopCenter))
    }
    // It has grown since anybody last looked: that is a moment of its own.
    var grown by remember { mutableStateOf<Age?>(null) }; LaunchedEffect(s.level, room) { if (room == null) { val to = Growth.grew(s); if (s.growth.diary.size == 1) house.change { }; if (to != null) { delay(700); grown = to } } }; grown?.let { a -> GrewPage(house, a) { house.change { Growth.celebrated(it) }; grown = null } }
    val leave = { room = null; house.mood = BuddyMood.now(ctx); touched = true }
    when (room) {
        Room.NAME -> NamePage(house, leave); Room.GROWTH -> GrowthPage(house, leave); Room.SOUND -> SoundPage(house, leave); Room.FACE -> FaceStudio(house, leave); Room.FOOD -> FoodPage(house, leave) { f -> leave(); val r = house.change { BuddyGame.feed(it, f) }; if (r != null) { stage.eat(f); val t = house.care(BuddyMood.Care.FEED); speak(if (f == Food.craving(house.save.today)) trd("這就是我今天想吃的！") else t); house.earn(r, quiet = true) } }
        Room.BATH -> BathPage(house, leave); Room.WALK -> WalkPage(house, leave); Room.GAMES -> GamesPage(house, leave); Room.CAPSULE -> CapsulePage(house, leave); Room.CLOSET -> ClosetPage(house, leave); Room.DAILY -> DailyPage(house, leave); Room.STORY -> StoryPage(house, leave)
        Room.BAG -> BagPage(house, leave); Room.ABILITY -> AbilityPage(house, leave); Room.MEDALS -> MedalsPage(house, leave); Room.EVENTS -> EventsPage(house, leave); Room.FORTUNE -> FortunePage(house, leave); null -> {}
    }
}

private val Glass = Color(0x8C131A3C); private val GlassEdge = Color(0x40FFFFFF)
private class Tile(val label: String, val icon: ImageVector, val a: Long, val b: Long, val dots: Int = 0, val go: () -> Unit)
/** A few things that belong together, under their name. */
@Composable private fun Shelf(title: String, tiles: List<Tile>) = Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) { Text(title, Modifier.padding(start = 6.dp, top = 6.dp), color = MaterialTheme.colorScheme.onSurface, fontSize = 18.sp, fontWeight = FontWeight.Black)
    BoxWithConstraints { val cols = if (maxWidth > 480.dp || tiles.size == 3) tiles.size.coerceAtMost(if (maxWidth < 330.dp) 2 else 4) else 2; val wide = cols == 2; Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { tiles.chunked(cols).forEach { row -> Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(10.dp)) { row.forEach { GameTile(it, Modifier.weight(1f).fillMaxHeight(), wide) }; repeat(cols - row.size) { Spacer(Modifier.weight(1f)) } } } } } }
@Composable private fun GameTile(t: Tile, modifier: Modifier, wide: Boolean) { val dark = gameDark(); val p = MaterialTheme.colorScheme; val shape = RoundedCornerShape(26.dp)
    Pressable(t.go, modifier.heightIn(min = if (wide) 84.dp else 118.dp).clip(shape).background(p.surface.copy(alpha = .80f)).background(Brush.linearGradient(listOf(Color(t.b).copy(alpha = if (dark) .30f else .42f), Color(t.a).copy(alpha = if (dark) .12f else .14f)))).border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = if (dark) .26f else .85f), Color(t.a).copy(alpha = .22f))), shape)) {
        // Its own sign, large and faint, in the corner behind.
        Icon(t.icon, null, Modifier.align(Alignment.BottomEnd).offset(16.dp, 16.dp).size(78.dp).graphicsLayer { rotationZ = -14f; alpha = if (dark) .13f else .16f }, tint = Color(t.a))
        val badge: @Composable BoxScope.() -> Unit = { if (t.dots > 0) Box(Modifier.align(Alignment.TopEnd).offset(8.dp, (-7).dp).heightIn(min = 22.dp).widthIn(min = 22.dp).clip(CircleShape).background(Brush.verticalGradient(listOf(Color(0xFFFF6A5E), Color(0xFFF0303A)))).border(1.5.dp, Color.White.copy(alpha = .9f), CircleShape).padding(horizontal = 6.dp), contentAlignment = Alignment.Center) { Text(if (t.dots > 99) "99+" else t.dots.toString(), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1) } }
        val sign: @Composable () -> Unit = { Box { Box(Modifier.size(48.dp).clip(RoundedCornerShape(17.dp)).background(Brush.linearGradient(listOf(Color(t.b), Color(t.a)))).drawBehind { drawRoundRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = .50f), Color.Transparent), endY = size.height * .5f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(17.dp.toPx())) }, contentAlignment = Alignment.Center) { Icon(t.icon, null, Modifier.size(28.dp), tint = Color.White) }; badge() } }
        val name: @Composable (Modifier, TextAlign) -> Unit = { m, a -> Text(t.label, m, color = p.onSurface, fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold, textAlign = a, maxLines = 2) }
        if (wide) Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) { sign(); name(Modifier.weight(1f).padding(start = 13.dp), TextAlign.Start) }
        else Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 15.dp), horizontalAlignment = Alignment.CenterHorizontally) { sign(); name(Modifier.padding(top = 9.dp), TextAlign.Center) } } }
@Composable private fun RowScope.CareTile(label: String, icon: ImageVector, color: Long, on: Boolean, go: () -> Unit) = Pressable(go, Modifier.weight(1f), on) { Column(horizontalAlignment = Alignment.CenterHorizontally) { Box(Modifier.size(46.dp).clip(CircleShape).background(Brush.verticalGradient(listOf(androidx.compose.ui.graphics.lerp(Color(color), Color.White, .42f), Color(color)))).drawBehind { drawCircle(Brush.verticalGradient(listOf(Color.White.copy(alpha = .45f), Color.Transparent), endY = size.height * .5f)) }.border(1.dp, Color.White.copy(alpha = .55f), CircleShape), contentAlignment = Alignment.Center) { Icon(icon, null, Modifier.size(25.dp), tint = Color.White) }; Text(label, color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp, lineHeight = 17.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp), maxLines = 2) } }

/** The way into the adventure: the chapter's place, its title, and who waits there. */
@Composable private fun StoryCard(house: House, go: () -> Unit) {
    val s = house.save; val told = remember(s.trip.story.chapter, s.trip.story.answers.size) { Story.chapter(s.trip.story.chapter, s.trip.story) }; val frame = remember { mutableIntStateOf(0) }; var t by remember { mutableFloatStateOf(0f) }; val reduce = rememberAppleReduceMotion(); GameLoop(!reduce, frame) { t += it }
    Pressable(go, Modifier.fillMaxWidth().height(184.dp).clip(RoundedCornerShape(28.dp)).background(Color(0xFF2A3560)), label = "冒險") {
        Picture3("place_" + told.chapter.place, Modifier.matchParentSize().graphicsLayer { frame.intValue; val k = 1.10f + .02f * sin(t * .35f); scaleX = k; scaleY = k; translationX = 9f * sin(t * .27f) }); Picture3("beast_" + told.chapter.boss.name.lowercase(), Modifier.align(Alignment.BottomEnd).fillMaxHeight().aspectRatio(1f).graphicsLayer { frame.intValue; transformOrigin = androidx.compose.ui.graphics.TransformOrigin(.5f, 1f); val k = 1f + .018f * sin(t * 2.4f); scaleY = k; scaleX = 2f - k }, crop = false)
        Box(Modifier.matchParentSize().background(Brush.horizontalGradient(listOf(Color(0xE0121530), Color(0x59121530), Color.Transparent))))
        Column(Modifier.align(Alignment.CenterStart).fillMaxWidth(.62f).padding(start = 18.dp, end = 6.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) { Text("沒有人看見的天氣", color = Color(0xFFFFE08A), fontSize = 14.sp, fontWeight = FontWeight.Bold); Text(say("第 {n} 章", "n" to s.trip.story.chapter + 1), color = Color.White.copy(alpha = .8f), fontSize = 14.sp); Text(told.chapter.title, color = Color.White, fontSize = 22.sp, lineHeight = 27.sp, fontWeight = FontWeight.Black); Text(if (s.trip.on) "繼續冒險" else "開始冒險", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 4.dp).clip(CircleShape).background(Color(0xFFFF6B4A)).padding(horizontal = 16.dp, vertical = 8.dp)) }
    }
}

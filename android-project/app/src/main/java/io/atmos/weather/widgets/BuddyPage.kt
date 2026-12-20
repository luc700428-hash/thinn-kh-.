package io.atmos.weather.widgets

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.SportsBaseball
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.atmos.weather.domain.model.WeatherSnapshot
import io.atmos.weather.ui.AppText as Text
import io.atmos.weather.ui.ThinnOpticalMaterial
import io.atmos.weather.ui.rememberAppleReduceMotion
import io.atmos.weather.ui.rememberDecorPhase
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * 我的 Q 版夥伴: a small pet that lives in the app and on the widgets.
 *
 * Tap and it hops, stroke it and hearts rise, double-tap and it flips, hold and it hugs back. Four
 * things to do together: feed it (a snack drops and it chomps), play ball (it chases and jumps),
 * tuck it in (the stage dims, it snores) or wake it, and a hug. Each changes its face for a while,
 * moves its needs (開心 · 精神 · 親密) and is shared with the widgets through the 心情引擎.
 *
 * Built to stay smooth: every per-frame value is read inside draw or layer blocks only, the
 * particles share one canvas and one frame loop that runs only while something is moving, and the
 * blink lives in its own small composable.
 */
@Composable
fun BuddyPage(snapshot: WeatherSnapshot?) {
    val ctx = LocalContext.current
    val p = MaterialTheme.colorScheme
    val reduce = rememberAppleReduceMotion()
    val scope = rememberCoroutineScope()
    var state by remember { mutableStateOf(BuddyMood.now(ctx)) }
    LaunchedEffect(Unit) { BuddyMood.visit(ctx); state = BuddyMood.now(ctx) }
    val day = snapshot?.isDay ?: true
    val kind = snapshot?.let { WeatherBuddyArt.kind(it.condition, it.isDay) } ?: WeatherBuddyArt.Kind.SUN
    val weather = BuddyMood.Weather(snapshot?.condition, snapshot?.temperatureC)

    var asleep by rememberSaveable { mutableStateOf(false) }
    var reaction by remember { mutableStateOf<String?>(null) }
    var faceOverride by remember { mutableStateOf<BuddyMood.Face?>(null) }
    var reactionKey by remember { mutableIntStateOf(0) }
    // r139: the moving face shown right now. A reaction's face (a blush, a wink, munching…) first; otherwise
    // the buddy changes between the faces that fit its mood, the weather and the hour every few loops.
    var reactFace by remember { mutableStateOf<BuddyFace?>(null) }
    LaunchedEffect(reactionKey) { if (reactionKey > 0) { delay(3600); reaction = null; faceOverride = null; reactFace = null } }
    val face = when { asleep -> BuddyMood.Face.SLEEPY; faceOverride != null -> faceOverride!!; else -> BuddyMood.face(state, weather) }
    var hour by remember { mutableIntStateOf(java.time.LocalTime.now().hour) }
    val pool = remember(face, weather, hour, day) { BuddyExpression.pool(face, weather, hour, day) }
    var idleFace by remember(pool) { mutableStateOf(BuddyExpression.pick(pool, System.nanoTime())) }
    LaunchedEffect(pool, reduce) {
        if (reduce) return@LaunchedEffect
        while (true) {
            delay(BuddyExpression.LOOP_MS * BuddyExpression.HOLD_LOOPS)
            idleFace = BuddyExpression.pick(pool, System.nanoTime(), idleFace)
            hour = java.time.LocalTime.now().hour
        }
    }
    val shownFace = if (asleep) null else reactFace ?: idleFace
    val say = reaction ?: if (asleep) "Zzz…" else BuddyMood.line(face, weather, (System.currentTimeMillis() / 600_000L).toInt())

    // Body motion.
    val squash = remember { Animatable(1f) }
    val hop = remember { Animatable(0f) }
    val spin = remember { Animatable(0f) }
    val lean = remember { Animatable(0f) }
    val look = remember { mutableStateOf(Offset.Zero) }
    val field = remember { ParticleField() }
    val props = remember { Props() }

    // The widgets show the buddy's mood too, but redrawing every widget on each pat (once a second
    // while stroking) kept the phone busy and made this page stutter: they catch up on leaving.
    var touched by remember { mutableStateOf(false) }
    DisposableEffect(Unit) { onDispose { if (touched) WidgetSync.refreshCached(ctx) } }
    fun react(line: String, f: BuddyMood.Face?, doing: BuddyExpression.Doing? = null) {
        reaction = line; faceOverride = f; reactionKey++; state = BuddyMood.now(ctx); touched = true
        reactFace = doing?.let { BuddyExpression.pick(BuddyExpression.reactions(it, state.affection), System.nanoTime(), reactFace) }
    }
    var petStreak by remember { mutableIntStateOf(0) }
    fun hopOnce(height: Float = 1f) = scope.launch {
        if (reduce) return@launch
        squash.animateTo(.86f, spring(.7f, 900f))
        launch { squash.animateTo(1f, spring(.35f, 420f)) }
        hop.animateTo(-height, spring(.75f, 520f)); hop.animateTo(0f, spring(.45f, 360f))
    }
    var lastPet by remember { mutableLongStateOf(0L) }
    fun pet(at: Offset?, burst: Int = 1) {
        if (asleep) return
        at?.let { repeat(burst) { _ -> field.heart(it) } }
        val now = System.currentTimeMillis()
        if (now - lastPet > 1100) {
            petStreak = if (now - lastPet < 4000) petStreak + 1 else 1; lastPet = now
            react(BuddyMood.pet(ctx, now), if (state.affection > 60) BuddyMood.Face.LOVE else BuddyMood.Face.HAPPY,
                if (petStreak >= 5) BuddyExpression.Doing.PET_A_LOT else BuddyExpression.Doing.PET)
        }
    }
    var stage by remember { mutableStateOf(Size.Zero) }
    val center = Offset(stage.width / 2f, stage.height * .56f)

    fun feed() {
        if (asleep) return
        scope.launch {
            props.snackY.snapTo(0f); props.snack = true
            props.snackY.animateTo(1f, tween(if (reduce) 0 else 620, easing = FastOutSlowInEasing))
            props.snack = false
            repeat(if (reduce) 0 else 3) { squash.animateTo(.9f, spring(.6f, 1400f)); squash.animateTo(1.04f, spring(.5f, 900f)) }
            squash.animateTo(1f, spring(.5f, 500f))
            repeat(8) { field.crumb(center + Offset(0f, -10f)) }
            react(BuddyMood.care(ctx, BuddyMood.Care.FEED), BuddyMood.Face.EXCITED, BuddyExpression.Doing.FEED)
        }
    }
    fun play() {
        if (asleep) return
        scope.launch {
            props.ball = true; props.ballT.snapTo(0f)
            launch { props.ballT.animateTo(1f, tween(if (reduce) 0 else 1300, easing = LinearEasing)) }
            delay(if (reduce) 0 else 420); hopOnce(1.5f)
            launch { if (!reduce) { lean.animateTo(1f, spring(.7f, 300f)); lean.animateTo(-1f, spring(.7f, 200f)); lean.animateTo(0f, spring(.6f, 300f)) } }
            delay(if (reduce) 0 else 900); props.ball = false
            repeat(6) { field.star(center + Offset(0f, -60f)) }
            react(BuddyMood.care(ctx, BuddyMood.Care.PLAY), BuddyMood.Face.HAPPY, BuddyExpression.Doing.PLAY)
        }
    }
    fun hug(at: Offset = center) {
        if (asleep) return
        scope.launch {
            if (!reduce) { squash.animateTo(.82f, spring(.8f, 500f)); delay(380); squash.animateTo(1f, spring(.32f, 300f)) }
        }
        repeat(10) { field.heart(at + Offset((-60..60).random().toFloat(), (-40..20).random().toFloat())) }
        react(BuddyMood.care(ctx, BuddyMood.Care.HUG), BuddyMood.Face.LOVE, BuddyExpression.Doing.HUG)
    }
    fun flip() {
        if (asleep) return
        scope.launch { if (!reduce) { hopOnce(1.3f); spin.snapTo(0f); spin.animateTo(1f, tween(620, easing = FastOutSlowInEasing)); spin.snapTo(0f) } }
        repeat(5) { field.star(center + Offset(0f, -40f)) }
        react(BuddyMood.care(ctx, BuddyMood.Care.TICKLE), BuddyMood.Face.EXCITED, BuddyExpression.Doing.TICKLE)
    }
    fun toggleSleep() {
        if (asleep) { asleep = false; react(BuddyMood.care(ctx, BuddyMood.Care.WAKE), BuddyMood.Face.HAPPY, BuddyExpression.Doing.WAKE); hopOnce() }
        else { asleep = true; reaction = null; faceOverride = null; reactFace = null; BuddyMood.care(ctx, BuddyMood.Care.SLEEP); state = BuddyMood.now(ctx) }
    }
    // Snores while asleep.
    LaunchedEffect(asleep, stage) {
        while (asleep && stage != Size.Zero) { field.zzz(center + Offset(stage.width * .12f, -stage.height * .22f)); delay(1300) }
    }

    Column(Modifier.fillMaxWidth().testTag("buddy-page"), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // ---------- The stage ----------
        val dim by animateFloatAsState(if (asleep) 1f else 0f, tween(900), label = "buddy-night")
        Box(Modifier.fillMaxWidth().height(380.dp).clip(RoundedCornerShape(32.dp))
            .drawWithCache {
                val sky = stageColors(kind, day)
                val bg = Brush.verticalGradient(sky)
                val floor = Brush.radialGradient(listOf(Color.White.copy(alpha = if (day) .45f else .12f), Color.Transparent),
                    Offset(size.width / 2f, size.height * .9f), size.width * .55f)
                val stars = List(18) { i -> Offset(((i * 73) % 100) / 100f * size.width, ((i * 37) % 45) / 100f * size.height) }
                onDrawBehind {
                    drawRect(bg); drawRect(floor)
                    if (!day || dim > 0f) stars.forEachIndexed { i, s -> drawCircle(Color.White.copy(alpha = (if (day) dim else 1f) * (.35f + (i % 3) * .2f)), 1.4.dp.toPx(), s) }
                    if (dim > 0f) drawRect(Color(0xFF0B1030).copy(alpha = .55f * dim))
                    // Soft shadow under the buddy.
                    drawOval(Color.Black.copy(alpha = .14f), Offset(size.width / 2f - 70.dp.toPx(), size.height * .83f), Size(140.dp.toPx(), 18.dp.toPx()))
                }
            }
            .semantics { contentDescription = io.atmos.weather.ui.trd("Q 版夥伴，${face.label}。點一下跳跳，摸摸會冒愛心，點兩下翻跟斗，長按抱抱") }
            .pointerInput(asleep) {
                detectTapGestures(
                    onPress = { pos ->
                        look.value = Offset((pos.x - size.width / 2f) / size.width, (pos.y - size.height / 2f) / size.height)
                        if (!asleep && !reduce) scope.launch { squash.animateTo(.93f, spring(1f, Spring.StiffnessMedium)) }
                        tryAwaitRelease()
                        if (!reduce) scope.launch { squash.animateTo(1f, spring(.38f, Spring.StiffnessMediumLow)) }
                        look.value = Offset.Zero
                    },
                    onTap = { pos -> if (asleep) toggleSleep() else { pet(pos, 2); hopOnce() } },
                    onDoubleTap = { flip() },
                    onLongPress = { pos -> hug(pos) },
                )
            }
            .pointerInput(asleep) {
                var lastHeart = 0L
                detectDragGestures(onDragEnd = { look.value = Offset.Zero }) { change, _ ->
                    val pos = change.position
                    look.value = Offset((pos.x - size.width / 2f) / size.width, (pos.y - size.height / 2f) / size.height)
                    val now = System.currentTimeMillis()
                    if (now - lastHeart > 70) { lastHeart = now; pet(pos) }
                }
            }
            .then(Modifier.onSizeChanged { stage = Size(it.width.toFloat(), it.height.toFloat()) })) {
            BuddyFigure(kind, day, face, shownFace, asleep, reduce, squash, hop, spin, lean, look, Modifier.align(Alignment.Center).offset(y = 26.dp))
            PropsAndParticles(field, props, center, reduce, Modifier.matchParentSize())
            // Mood chip.
            Row(Modifier.align(Alignment.TopStart).padding(14.dp).clip(CircleShape).background(Color.White.copy(alpha = if (day && !asleep) .55f else .14f))
                .padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(moodColor(face)))
                Spacer(Modifier.width(6.dp))
                Text(face.label, color = if (day && !asleep) Color(0xFF203040) else Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
            // Speech bubble: pops in with each new line.
            AnimatedContent(say, Modifier.align(Alignment.TopCenter).padding(top = 52.dp), transitionSpec = {
                (scaleIn(spring(.55f, 420f), .6f, TransformOrigin(.5f, 1f)) + fadeIn(tween(120))) togetherWith (scaleOut(tween(120), .9f) + fadeOut(tween(100)))
            }, label = "buddy-say") { line ->
                Box(Modifier.clip(RoundedCornerShape(18.dp)).background(Color.White.copy(alpha = .92f)).padding(horizontal = 16.dp, vertical = 9.dp)) {
                    Text(line, color = Color(0xFF1C2833), fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 2)
                }
            }
        }

        // ---------- Things to do together ----------
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            CareButton("餵點心", Icons.Rounded.Restaurant, listOf(Color(0xFFFF9F0A), Color(0xFFFFCC66)), !asleep, Modifier.weight(1f)) { feed() }
            CareButton("玩球", Icons.Rounded.SportsBaseball, listOf(Color(0xFF34C759), Color(0xFF9BE7A8)), !asleep, Modifier.weight(1f)) { play() }
            CareButton("抱抱", Icons.Rounded.Favorite, listOf(Color(0xFFFF375F), Color(0xFFFF9EB5)), !asleep, Modifier.weight(1f)) { hug() }
            CareButton(if (asleep) "叫醒" else "哄睡", if (asleep) Icons.Rounded.WbSunny else Icons.Rounded.Bedtime,
                listOf(Color(0xFF5E5CE6), Color(0xFFA5A3FF)), true, Modifier.weight(1f)) { toggleSleep() }
        }

        // ---------- Needs ----------
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Need("開心", state.happy, Color(0xFFFF9F0A), Modifier.weight(1f))
            Need("精神", state.energy, Color(0xFF34C759), Modifier.weight(1f))
            Need("親密", state.affection, Color(0xFFFF375F), Modifier.weight(1f))
        }
        val level = 1 + (state.affection / 20f).toInt().coerceAtMost(4)
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(ThinnOpticalMaterial.surface).padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("親密等級 Lv.$level", color = p.onSurface, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Text("今天互動 ${state.petsToday} 次", color = p.onSurfaceVariant, fontSize = 14.sp)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                repeat(5) { i -> Icon(Icons.Rounded.Favorite, null, Modifier.size(18.dp), tint = if (i < level) Color(0xFFFF375F) else p.onSurface.copy(alpha = .15f)) }
            }
        }
    }
}


private fun stageColors(kind: WeatherBuddyArt.Kind, day: Boolean): List<Color> = when {
    !day -> listOf(Color(0xFF141B3D), Color(0xFF2C3766), Color(0xFF3E4A7A))
    kind == WeatherBuddyArt.Kind.RAIN || kind == WeatherBuddyArt.Kind.STORM -> listOf(Color(0xFF6D86A3), Color(0xFFA7BBD0), Color(0xFFD7E2EC))
    kind == WeatherBuddyArt.Kind.SNOW -> listOf(Color(0xFFB9D3EE), Color(0xFFE2EEF9), Color(0xFFF7FBFF))
    kind == WeatherBuddyArt.Kind.CLOUD || kind == WeatherBuddyArt.Kind.MIST -> listOf(Color(0xFF8FB3D9), Color(0xFFC6DDF2), Color(0xFFEFF6FC))
    else -> listOf(Color(0xFF5DB2F0), Color(0xFFA9DAFB), Color(0xFFFFF1D6))
}

private fun moodColor(f: BuddyMood.Face) = when (f) {
    BuddyMood.Face.LOVE -> Color(0xFFFF375F); BuddyMood.Face.HAPPY, BuddyMood.Face.EXCITED -> Color(0xFFFF9F0A)
    BuddyMood.Face.SLEEPY -> Color(0xFF5E5CE6); BuddyMood.Face.LONELY, BuddyMood.Face.SAD -> Color(0xFF64A0DC)
    BuddyMood.Face.HOT -> Color(0xFFFF453A); BuddyMood.Face.COLD -> Color(0xFF5AC8FA); BuddyMood.Face.SCARED -> Color(0xFFAF52DE)
    BuddyMood.Face.CALM -> Color(0xFF34C759)
}

/** The buddy itself. Idle breath and float are read in the layer block only. */
@Composable private fun BuddyFigure(kind: WeatherBuddyArt.Kind, day: Boolean, face: BuddyMood.Face, shown: BuddyFace?, asleep: Boolean, reduce: Boolean,
                                    squash: Animatable<Float, AnimationVector1D>, hop: Animatable<Float, AnimationVector1D>, spin: Animatable<Float, AnimationVector1D>, lean: Animatable<Float, AnimationVector1D>,
                                    look: State<Offset>, modifier: Modifier) {
    val breath = rememberDecorPhase(if (asleep) 4200 else 3200, reverse = true, enabled = !reduce)
    val float = rememberDecorPhase(4600, reverse = true, enabled = !reduce && !asleep)
    val side = 200.dp
    Box(modifier.size(side).graphicsLayer {
        val b = .5f - breath.value
        val deep = if (asleep) 2.2f else 1f
        scaleX = squash.value * (1f + .025f * b * deep) * (if (squash.value < 1f) 1.06f else 1f)
        scaleY = squash.value * (1f - .025f * b * deep)
        translationY = (if (asleep) 0f else (float.value - .5f) * 10.dp.toPx()) + hop.value * 34.dp.toPx()
        rotationZ = spin.value * 360f + lean.value * 10f
        transformOrigin = TransformOrigin(.5f, if (spin.value > 0f) .5f else 1f)
    }) {
        Image(painterResource(BuddyVectorResources.body(kind, day)), null, Modifier.fillMaxSize())
        if (kind != WeatherBuddyArt.Kind.UNKNOWN) BuddyEyes(kind, face, shown, asleep, reduce, look, side)
        if (face.drawable != 0) Image(painterResource(face.drawable), null, Modifier.fillMaxSize())
    }
}

/**
 * r139: the moving face (dozens, see BuddyExpression) drawn at each display frame (the screen's top
 * rate); the classic blinking eyes when there is none (calm moments, asleep). A change of face
 * cross-fades. Only the drawing repeats; nothing recomposes per frame.
 */
private class FaceSlot(val face: BuddyFace?)

@Composable private fun BoxScope.BuddyEyes(kind: WeatherBuddyArt.Kind, face: BuddyMood.Face, shown: BuddyFace?, asleep: Boolean, reduce: Boolean, look: State<Offset>, side: androidx.compose.ui.unit.Dp) {
    val ctx = LocalContext.current
    val ready = remember { BuddyExpression.load(ctx) }
    val target = if (asleep || !ready) null else shown
    var to by remember { mutableStateOf(FaceSlot(target)) }
    var from by remember { mutableStateOf<FaceSlot?>(null) }
    val mix = remember { Animatable(1f) }
    LaunchedEffect(target) {
        if (target != to.face) {
            from = to; to = FaceSlot(target); mix.snapTo(0f)
            mix.animateTo(1f, tween(if (reduce) 0 else BuddyExpression.BLEND_MS.toInt())); from = null
        }
    }
    val blinking = to.face == null || from?.face == null && from != null
    if (blinking) Box(Modifier.matchParentSize().graphicsLayer {
        alpha = (if (to.face == null) mix.value else 0f) + (if (from != null && from?.face == null) 1f - mix.value else 0f)
    }) { BlinkingEyes(kind, face, asleep, reduce, look, side) }
    if (to.face != null || from?.face != null) {
        val phase = io.atmos.weather.ui.rememberDecorPhase(BuddyExpression.LOOP_MS.toInt(), enabled = !reduce, fps = io.atmos.weather.ui.DecorFrames.PARTICLES)
        androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
            val k = size.minDimension / 100f; val t = if (reduce) 0f else phase.value
            drawContext.canvas.nativeCanvas.apply {
                save(); scale(k, k)
                from?.face?.let { BuddyExpression.draw(this, kind, it, t, look.value.x * 6f, look.value.y * 5f, 1f - mix.value) }
                to.face?.let { BuddyExpression.draw(this, kind, it, t, look.value.x * 6f, look.value.y * 5f, mix.value) }
                restore()
            }
        }
    }
}

/** Blinking eyes that follow your finger; only this small piece recomposes on each blink frame. */
@Composable private fun BoxScope.BlinkingEyes(kind: WeatherBuddyArt.Kind, face: BuddyMood.Face, asleep: Boolean, reduce: Boolean, look: State<Offset>, side: androidx.compose.ui.unit.Dp) {
    var variant by remember { mutableIntStateOf(0) }
    val eyes = BuddyVectorResources.eyes(kind, variant)
    var frame by remember { mutableIntStateOf(0) }
    LaunchedEffect(kind, reduce, asleep) {
        if (asleep) { frame = eyes.size / 2; return@LaunchedEffect }
        frame = 0
        if (reduce) return@LaunchedEffect
        while (true) {
            delay((2400L..4600L).random())
            val frames = BuddyVectorResources.eyes(kind, variant).size
            for (i in 0 until frames) { frame = i; delay(if (face == BuddyMood.Face.SLEEPY) 120 else 70) }
            frame = 0
            if ((0..4).random() == 0) variant = (0..5).random()
        }
    }
    val eyeTop = when (kind) { WeatherBuddyArt.Kind.SUN -> .34f; WeatherBuddyArt.Kind.MOON -> .36f; else -> .42f }
    Image(painterResource(eyes[frame.coerceIn(0, eyes.size - 1)]), null,
        Modifier.offset { IntOffset(((.28f + look.value.x * .06f) * side.toPx()).roundToInt(), ((eyeTop + look.value.y * .05f) * side.toPx()).roundToInt()) }
            .size(side * .47f, side * .28f))
}

/** A snack that drops in and a ball that bounces across. */
private class Props {
    var snack by mutableStateOf(false)
    val snackY = Animatable(0f)
    var ball by mutableStateOf(false)
    val ballT = Animatable(0f)
}

/** Hearts, stars, crumbs and Zzz: one list, one canvas, one frame loop that sleeps when empty. */
private class ParticleField {
    class P(val kind: Int, val origin: Offset, val born: Long, val vx: Float, val vy: Float, val life: Long, val spin: Float)
    val items = ArrayList<P>()
    var tick by mutableLongStateOf(0L)
    var count by mutableIntStateOf(0)
    private fun add(p: P) { if (items.size < 60) { items += p; count = items.size } }
    private fun r(a: Int, b: Int) = (a..b).random().toFloat()
    fun heart(at: Offset) = add(P(0, at, System.currentTimeMillis(), r(-30, 30), r(-120, -80), 1400, r(-20, 20)))
    fun star(at: Offset) = add(P(1, at, System.currentTimeMillis(), r(-160, 160), r(-220, -80), 1000, r(-180, 180)))
    fun crumb(at: Offset) = add(P(2, at, System.currentTimeMillis(), r(-120, 120), r(-160, -40), 800, 0f))
    fun zzz(at: Offset) = add(P(3, at, System.currentTimeMillis(), r(10, 30), -40f, 2600, 0f))
    fun prune(now: Long) { if (items.removeAll { now - it.born > it.life }) count = items.size }
}

@Composable private fun PropsAndParticles(field: ParticleField, props: Props, center: Offset, reduce: Boolean, modifier: Modifier) {
    val running = field.count > 0 || props.snack || props.ball
    LaunchedEffect(running) {
        var last = 0L
        while (running) {
            last = io.atmos.weather.ui.awaitDecorFrame(last, io.atmos.weather.ui.DecorFrames.PARTICLES)
            field.prune(System.currentTimeMillis()); field.tick = last
            if (field.count == 0 && !props.snack && !props.ball) break
        }
    }
    val heart = remember { Path().apply {
        moveTo(0f, .9f); cubicTo(-1.3f, .1f, -1.1f, -.9f, 0f, -.35f); cubicTo(1.1f, -.9f, 1.3f, .1f, 0f, .9f); close() } }
    val text = remember { android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE; typeface = android.graphics.Typeface.DEFAULT_BOLD } }
    Canvas(modifier) {
        field.tick
        val now = System.currentTimeMillis()
        if (props.snack) {
            val y = -30.dp.toPx() + (center.y - 20.dp.toPx() + 30.dp.toPx()) * props.snackY.value
            snack(Offset(center.x, y), 16.dp.toPx())
        }
        if (props.ball) {
            val t = props.ballT.value
            val x = -20.dp.toPx() + (size.width + 40.dp.toPx()) * t
            val bounce = kotlin.math.abs(sin(t * PI.toFloat() * 3f))
            val y = size.height * .82f - bounce * 110.dp.toPx()
            drawCircle(Color.Black.copy(alpha = .12f), 10.dp.toPx() * (1f - bounce * .4f), Offset(x, size.height * .86f))
            rotate(t * 720f, Offset(x, y)) {
                drawCircle(Color(0xFFFF453A), 14.dp.toPx(), Offset(x, y))
                drawArc(Color.White, -30f, 60f, false, Offset(x - 14.dp.toPx(), y - 14.dp.toPx()), Size(28.dp.toPx(), 28.dp.toPx()), style = Stroke(3.dp.toPx()))
                drawArc(Color.White, 150f, 60f, false, Offset(x - 14.dp.toPx(), y - 14.dp.toPx()), Size(28.dp.toPx(), 28.dp.toPx()), style = Stroke(3.dp.toPx()))
            }
        }
        field.items.forEach { q ->
            val t = ((now - q.born) / q.life.toFloat()).coerceIn(0f, 1f)
            val sec = (now - q.born) / 1000f
            val at = Offset(q.origin.x + q.vx * sec * density / 2.6f, q.origin.y + (q.vy * sec + (if (q.kind == 1 || q.kind == 2) 260f * sec * sec else 0f)) * density / 2.6f)
            val a = 1f - t
            when (q.kind) {
                0 -> translate(at.x, at.y) { scale(9.dp.toPx() * (.6f + .7f * t), Offset.Zero) { drawPath(heart, Color(0xFFFF5C7A).copy(alpha = a)) } }
                1 -> rotate(q.spin * t, at) { star(at, 7.dp.toPx() * (1f - .3f * t), Color(0xFFFFD34D).copy(alpha = a)) }
                2 -> drawCircle(Color(0xFFE8B36A).copy(alpha = a), 3.dp.toPx(), at)
                else -> { text.alpha = (a * 255).toInt(); text.textSize = (14 + 10 * t) * density
                    drawContext.canvas.nativeCanvas.drawText("Z", at.x, at.y, text) }
            }
        }
    }
}

private fun DrawScope.star(c: Offset, r: Float, color: Color) {
    val path = Path()
    for (i in 0 until 10) {
        val rr = if (i % 2 == 0) r else r * .45f
        val ang = -PI / 2 + i * PI / 5
        val pt = Offset(c.x + (cos(ang) * rr).toFloat(), c.y + (sin(ang) * rr).toFloat())
        if (i == 0) path.moveTo(pt.x, pt.y) else path.lineTo(pt.x, pt.y)
    }
    path.close(); drawPath(path, color)
}

/** A rice ball with a nori band. */
private fun DrawScope.snack(c: Offset, r: Float) {
    val tri = Path().apply { moveTo(c.x, c.y - r * 1.1f); cubicTo(c.x + r * 1.2f, c.y - r * .2f, c.x + r * 1.3f, c.y + r, c.x, c.y + r)
        cubicTo(c.x - r * 1.3f, c.y + r, c.x - r * 1.2f, c.y - r * .2f, c.x, c.y - r * 1.1f); close() }
    drawPath(tri, Color.White)
    drawRect(Color(0xFF1F3B2C), Offset(c.x - r * .55f, c.y + r * .2f), Size(r * 1.1f, r * .8f))
}

@Composable private fun CareButton(label: String, icon: ImageVector, colors: List<Color>, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) .9f else 1f, spring(.55f, 700f), label = "care-press")
    Column(modifier.graphicsLayer { scaleX = scale; scaleY = scale; alpha = if (enabled) 1f else .45f }
        .clickable(source, null, enabled = enabled, onClickLabel = label, onClick = onClick), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(62.dp).clip(RoundedCornerShape(20.dp)).background(Brush.linearGradient(colors))
            .drawWithCache { val gloss = Brush.verticalGradient(listOf(Color.White.copy(alpha = .35f), Color.Transparent), 0f, size.height * .55f); onDrawBehind { drawRect(gloss) } },
            contentAlignment = Alignment.Center) { Icon(icon, null, tint = Color.White, modifier = Modifier.size(30.dp)) }
        Spacer(Modifier.height(6.dp))
        Text(label, color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

@Composable private fun Need(label: String, value: Float, color: Color, modifier: Modifier) {
    val v by animateFloatAsState(value.coerceIn(0f, 100f), spring(.8f, 120f), label = "need-$label")
    val p = MaterialTheme.colorScheme
    Column(modifier.clip(RoundedCornerShape(18.dp)).background(ThinnOpticalMaterial.surface).padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("${v.roundToInt()}", color = p.onSurface, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text(label, color = p.onSurfaceVariant, fontSize = 14.sp)
        Spacer(Modifier.height(6.dp))
        Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(p.onSurface.copy(alpha = .08f))) {
            Box(Modifier.fillMaxWidth(v / 100f).fillMaxHeight().clip(CircleShape).background(color))
        }
    }
}

package io.atmos.weather.widgets

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.atmos.weather.domain.model.WeatherSnapshot
import io.atmos.weather.ui.AppText as Text
import io.atmos.weather.ui.ThinnOpticalMaterial
import io.atmos.weather.ui.rememberAppleReduceMotion
import io.atmos.weather.ui.rememberDecorPhase
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * 我的 Q 版夥伴: the widget buddy, close up and alive. It breathes, blinks, looks towards your
 * finger, squashes when pressed and springs back; stroke it and little hearts rise while it purrs a
 * line; tap and it hops; hold and it hugs back. Its mood (開心 · 精神 · 親密) comes from the
 * 心情引擎 shared with the widgets, so a pat here shows on the home screen too.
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
    var reaction by remember { mutableStateOf<String?>(null) }
    var lastPetAt by remember { mutableLongStateOf(0L) }
    val face = BuddyMood.face(state, weather)
    val say = reaction ?: BuddyMood.line(face, weather, (System.currentTimeMillis() / 600_000L).toInt())
    LaunchedEffect(reaction) { if (reaction != null) { delay(3500); reaction = null } }

    // Motion: breathing, a slow float, blinking, squash on touch, hops and hearts.
    val breath by rememberDecorPhase(3600, reverse = true, enabled = !reduce)
    val float by rememberDecorPhase(4200, reverse = true, enabled = !reduce)
    val squash = remember { Animatable(1f) }
    val hop = remember { Animatable(0f) }
    var look by remember { mutableStateOf(Offset.Zero) }
    var blinkFrame by remember { mutableIntStateOf(0) }
    var variant by remember { mutableIntStateOf(0) }
    LaunchedEffect(kind, reduce) {
        if (reduce) return@LaunchedEffect
        while (true) {
            delay((2400L..4600L).random())
            val frames = BuddyVectorResources.eyes(kind, variant).size
            for (i in 0 until frames) { blinkFrame = i; delay(if (face == BuddyMood.Face.SLEEPY) 120 else 70) }
            blinkFrame = 0
            if ((0..4).random() == 0) variant = (0..5).random()
        }
    }
    class Heart(val x: Float, val y: Float, val born: Long, val drift: Float)
    val hearts = remember { mutableStateListOf<Heart>() }
    var clock by remember { mutableLongStateOf(0L) }
    LaunchedEffect(hearts.size > 0) {
        while (hearts.isNotEmpty()) {
            clock = io.atmos.weather.ui.awaitDecorFrame(clock, io.atmos.weather.ui.DecorFrames.PARTICLES)
            val now = System.currentTimeMillis(); hearts.removeAll { now - it.born > 1400 }
        }
    }
    fun pat(at: Offset?) {
        val now = System.currentTimeMillis()
        at?.let { if (hearts.size < 24) hearts += Heart(it.x, it.y, now, (-20..20).random().toFloat()) }
        if (now - lastPetAt > 1100) {
            lastPetAt = now
            reaction = BuddyMood.pet(ctx, now); state = BuddyMood.now(ctx)
            WidgetSync.refreshCached(ctx)
        }
    }
    var stage by remember { mutableStateOf(IntSize.Zero) }

    Column(Modifier.fillMaxWidth().testTag("buddy-page"), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // Speech bubble.
        Box(Modifier.clip(RoundedCornerShape(20.dp)).background(ThinnOpticalMaterial.surface).padding(horizontal = 18.dp, vertical = 10.dp)) {
            Text(say, color = p.onSurface, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        }
        // The stage.
        Box(Modifier.fillMaxWidth().height(300.dp).clip(RoundedCornerShape(30.dp))
            .background(androidx.compose.ui.graphics.Brush.verticalGradient(
                if (day) listOf(Color(0xFFBFE3FF), Color(0xFFEAF6FF)) else listOf(Color(0xFF1B2547), Color(0xFF2E3A66))))
            .onSizeChanged { stage = it }
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = { pos ->
                        look = Offset((pos.x - size.width / 2f) / size.width, (pos.y - size.height / 2f) / size.height)
                        scope.launch { squash.animateTo(.9f, spring(stiffness = Spring.StiffnessMedium)) }
                        tryAwaitRelease()
                        scope.launch { squash.animateTo(1f, spring(dampingRatio = .35f, stiffness = Spring.StiffnessMediumLow)) }
                        look = Offset.Zero
                    },
                    onTap = { pos ->
                        pat(pos)
                        scope.launch { hop.animateTo(-1f, spring(stiffness = Spring.StiffnessMedium)); hop.animateTo(0f, spring(dampingRatio = .4f)) }
                    },
                    onLongPress = { pos -> repeat(6) { pat(Offset(pos.x + (-40..40).random(), pos.y + (-30..30).random())) }; reaction = "抱抱～好溫暖" },
                )
            }
            .pointerInput(Unit) {
                detectDragGestures(onDragEnd = { look = Offset.Zero }) { change, _ ->
                    val pos = change.position
                    look = Offset((pos.x - size.width / 2f) / size.width, (pos.y - size.height / 2f) / size.height)
                    pat(pos)
                }
            },
            contentAlignment = Alignment.Center) {
            val side = 190.dp
            Box(Modifier.size(side).graphicsLayer {
                val b = .5f - breath
                scaleX = squash.value * (1f + .02f * b) * (if (squash.value < 1f) 1.06f else 1f)
                scaleY = squash.value * (1f - .02f * b)
                translationY = (float - .5f) * 8.dp.toPx() + hop.value * 26.dp.toPx()
                transformOrigin = androidx.compose.ui.graphics.TransformOrigin(.5f, 1f)
            }) {
                Image(painterResource(BuddyVectorResources.body(kind, day)), "Q 版夥伴，${face.label}", Modifier.fillMaxSize())
                val eyes = BuddyVectorResources.eyes(kind, variant)
                val eyeTop = when (kind) { WeatherBuddyArt.Kind.SUN -> .34f; WeatherBuddyArt.Kind.MOON -> .36f; else -> .42f }
                if (kind != WeatherBuddyArt.Kind.UNKNOWN) Image(painterResource(eyes[blinkFrame.coerceIn(0, eyes.size - 1)]), null,
                    Modifier.offset { IntOffset(((.28f + look.x * .06f) * side.toPx()).roundToInt(), ((eyeTop + look.y * .05f) * side.toPx()).roundToInt()) }
                        .size(side * .47f, side * .28f))
                if (face.drawable != 0) Image(painterResource(face.drawable), null, Modifier.fillMaxSize())
            }
            // Hearts rising from where you stroke.
            Canvas(Modifier.fillMaxSize()) {
                clock
                val now = System.currentTimeMillis()
                hearts.forEach { h ->
                    val t = ((now - h.born) / 1400f).coerceIn(0f, 1f)
                    val x = h.x + h.drift * t; val y = h.y - 90.dp.toPx() * t; val s = 9.dp.toPx() * (.6f + .6f * t)
                    val path = Path().apply {
                        moveTo(x, y + s * .9f); cubicTo(x - s * 1.3f, y + s * .1f, x - s * 1.1f, y - s * .9f, x, y - s * .35f)
                        cubicTo(x + s * 1.1f, y - s * .9f, x + s * 1.3f, y + s * .1f, x, y + s * .9f); close()
                    }
                    drawPath(path, Color(0xFFFF5C7A).copy(alpha = 1f - t))
                }
            }
            Text("摸摸牠、點一下或長按抱抱", color = if (day) Color(0xFF2B4A6F) else Color.White.copy(alpha = .8f), fontSize = 14.sp,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp))
        }
        // Needs, like the quake report's number tiles.
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf("開心" to state.happy, "精神" to state.energy, "親密" to state.affection).forEach { (label, v) ->
                Column(Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).background(ThinnOpticalMaterial.surface).padding(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("${v.roundToInt()}", color = p.onSurface, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    Text(label, color = p.onSurfaceVariant, fontSize = 14.sp)
                    Spacer(Modifier.height(6.dp))
                    Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(99.dp)).background(p.onSurface.copy(alpha = .08f))) {
                        Box(Modifier.fillMaxWidth(v / 100f).fillMaxHeight().clip(RoundedCornerShape(99.dp))
                            .background(when (label) { "開心" -> Color(0xFFFF9F0A); "精神" -> Color(0xFF34C759); else -> Color(0xFFFF375F) }))
                    }
                }
            }
        }
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(ThinnOpticalMaterial.surface).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("現在的心情：${face.label}", color = p.onSurface, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Text("牠會跟著時間想睡或有精神，下雨時悶悶的、太熱太冷會說出來，有警報時會害怕。很久沒來看牠會寂寞；每天摸摸牠，親密度會慢慢累積。在桌面小工具上點一下夥伴，也算摸摸牠。",
                color = p.onSurfaceVariant, fontSize = 14.sp, lineHeight = 21.sp)
        }
    }
}

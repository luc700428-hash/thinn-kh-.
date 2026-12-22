package io.atmos.weather.support

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.*
import androidx.compose.animation.fadeIn
import androidx.compose.animation.togetherWith
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.animation.animateColorAsState
import androidx.compose.ui.unit.Dp
import kotlinx.coroutines.flow.first
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.RamenDining
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.Cookie
import androidx.compose.material.icons.rounded.LocalCafe
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.VolunteerActivism
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected as selectedState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.atmos.weather.R
import io.atmos.weather.ui.AppText as Text
import io.atmos.weather.ui.AppleMotion
import io.atmos.weather.ui.IOSSettingsHeader
import io.atmos.weather.ui.IOSV25SettingsGroup
import io.atmos.weather.ui.SettingsChevron
import io.atmos.weather.ui.ThinnDesignTokens
import io.atmos.weather.ui.iosAppear
import io.atmos.weather.ui.iosJellyPress
import io.atmos.weather.ui.rememberAppleReduceMotion
import kotlin.math.PI
import kotlin.math.sin

private val Rose = Color(0xFFFF5E7E)
private val Coral = Color(0xFFFF9A6B)

/** The buddy, breathing in a warm glow, with small hearts drifting up. Still when motion is reduced. */
@Composable
private fun SponsorBuddy(size: androidx.compose.ui.unit.Dp, hearts: Boolean, hop: Int = 0, still: Boolean = false) {
    val reduce = rememberAppleReduceMotion() || still
    // Breathing is read only while drawing (frame-capped), so the page is not recomposed every frame.
    val phase = if (reduce) null else io.atmos.weather.ui.rememberDecorPhase(3600)
    val clock = phase
    // A happy hop after the user comes back from paying.
    val jump = remember { Animatable(0f) }
    LaunchedEffect(hop) {
        if (hop > 0 && !reduce) {
            jump.animateTo(1f, spring(.45f, 420f)); jump.animateTo(0f, spring(.5f, 260f))
        }
    }
    fun bob() = sin((phase?.value ?: .25f) * 2 * PI).toFloat()
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.matchParentSize()) {
            val bob = bob()
            val r = this.size.minDimension * (.48f + .03f * bob)
            drawCircle(Brush.radialGradient(listOf(Rose.copy(alpha = .30f), Coral.copy(alpha = .10f), Color.Transparent),
                center, r), r, center)
        }
        Image(painterResource(R.drawable.buddy_vector_still_sun_day), null,
            Modifier.fillMaxSize(.72f).graphicsLayer {
                val bob = bob()
                translationY = (bob * 4f - jump.value * 26f) * density
                val s = 1f + .02f * bob + .06f * jump.value; scaleX = s; scaleY = s
            })
        if (hearts && clock != null) for (i in 0 until 3) {
            Icon(Icons.Rounded.Favorite, null, tint = Rose,
                modifier = Modifier.align(Alignment.Center).size(14.dp + 4.dp * i).graphicsLayer {
                    val hp = ((clock.value ?: .25f) + i / 3f) % 1f
                    translationX = (size.toPx() * (.22f + .12f * i) * if (i % 2 == 0) 1f else -1f) + sin(hp * 2 * PI).toFloat() * 6f * density
                    translationY = size.toPx() * (.10f - .48f * hp)
                    alpha = (1f - hp) * (hp * 6f).coerceAtMost(1f)
                    val s = .7f + .5f * hp; scaleX = s; scaleY = s
                })
        }
    }
}

/** Top-of-settings card, like the account card on iOS. */
@Composable
fun SponsorSettingsCard(onClick: () -> Unit) {
    val palette = MaterialTheme.colorScheme
    val feedback = io.atmos.weather.haptics.LocalHapticEngine.current
    IOSV25SettingsGroup {
        Row(Modifier.fillMaxWidth().iosJellyPress().testTag("sponsor-card")
            .semantics(mergeDescendants = true) { contentDescription = io.atmos.weather.ui.trd("贊助 thinn-khì，讓天氣與地震提醒持續免費") }
            .clickable(role = Role.Button) { feedback?.play(io.atmos.weather.haptics.HapticEngine.Event.TAP); onClick() }
            .padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            // Still in the settings list: the card sits on a page people scroll through often.
            SponsorBuddy(56.dp, hearts = false, still = true)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("贊助 thinn-khì", color = palette.onSurface, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
                Text("讓天氣與地震提醒持續免費", color = palette.onSurfaceVariant, fontSize = 15.sp)
            }
            Icon(Icons.Rounded.Favorite, null, tint = Rose, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            SettingsChevron()
        }
    }
}

@Composable
private fun InfoRow(icon: ImageVector, tint: Color, title: String, detail: String, last: Boolean) {
    val palette = MaterialTheme.colorScheme
    Column {
        Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}.padding(horizontal = 15.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically) {
            io.atmos.weather.ui.IOSIconTile(icon, tint)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, color = palette.onSurface, fontSize = 17.sp, lineHeight = 22.sp)
                Text(detail, color = palette.onSurfaceVariant, fontSize = 14.sp, lineHeight = 19.sp)
            }
        }
        if (!last) Box(Modifier.padding(start = 56.dp).fillMaxWidth().height(.5.dp)
            .background(if (palette.background.red > .5f) ThinnDesignTokens.separatorLight else ThinnDesignTokens.separatorDark))
    }
}

/** The big rose capsule. A soft light sweeps across it now and then; it squishes when pressed. */
@Composable
private fun SponsorButton(enabled: Boolean, label: String, onClick: () -> Unit) {
    val reduce = rememberAppleReduceMotion()
    val sweep = if (reduce || !enabled) -1f else rememberInfiniteTransition(label = "按鈕光")
        .animateFloat(-.4f, 1.6f, infiniteRepeatable(tween(2800, delayMillis = 1400, easing = AppleMotion.fluid)), label = "掃光").value
    val shape = RoundedCornerShape(9999.dp)
    Box(Modifier.fillMaxWidth().height(56.dp).iosJellyPress().clip(shape)
        // Deep rose to deep orange: white text keeps at least 4.5:1 along the whole capsule.
        .background(if (enabled) Brush.horizontalGradient(listOf(Color(0xFFC2185B), Color(0xFFC93E14))) else Brush.horizontalGradient(listOf(Color(0xFF8E8E93), Color(0xFF8E8E93))))
        .testTag("sponsor-button")
        .clickable(enabled = enabled, role = Role.Button, onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center) {
        if (sweep > -1f) Canvas(Modifier.matchParentSize()) {
            val x = size.width * sweep
            drawRect(Brush.linearGradient(listOf(Color.Transparent, Color.White.copy(alpha = .28f), Color.Transparent),
                Offset(x - size.height * 1.4f, 0f), Offset(x + size.height * 1.4f, size.height)))
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.VolunteerActivism, null, tint = Color.White, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(8.dp))
            // The label rolls to the new amount when another way of supporting is picked.
            androidx.compose.animation.AnimatedContent(label, transitionSpec = {
                (androidx.compose.animation.slideInVertically(spring(.8f, 520f)) { it / 2 } + fadeIn(tween(160))) togetherWith
                    (androidx.compose.animation.slideOutVertically(tween(140)) { -it / 2 } + fadeOut(tween(120)))
            }, label = "贊助金額") { text ->
                Text(text, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            }
        }
    }
}

private fun tierIcon(id: String): ImageVector = when (id) {
    "coffee" -> Icons.Rounded.LocalCafe
    "snack" -> Icons.Rounded.Cookie
    "feed" -> Icons.Rounded.Autorenew
    "meal" -> Icons.Rounded.RamenDining
    "build" -> Icons.Rounded.Code
    else -> Icons.Rounded.Favorite
}
private fun tierTint(id: String): Color = when (id) {
    "coffee" -> Color(0xFFA2845E)
    "snack" -> Color(0xFFFF9500)
    "feed" -> Rose
    "meal" -> Color(0xFFFF6B3D)
    "build" -> Color(0xFF5E5CE6)
    else -> Color(0xFF30B0C7)
}

/**
 * One way of supporting, as a gift card: its colour, an illustration in a lit glass circle, what
 * it is, and the price. The chosen card stands forward, glows in its colour and wears a check.
 */
@Composable
private fun TierCard(t: Sponsor.Tier, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val tint = tierTint(t.id)
    val pick by animateFloatAsState(if (on) 1f else 0f, spring(.6f, 420f), label = "卡片選取")
    val dark = MaterialTheme.colorScheme.background.red < .5f
    val shape = RoundedCornerShape(28.dp)
    // Grows with the system font size instead of cutting words off; the row makes every card as tall as the tallest.
    val grow = LocalDensity.current.fontScale.coerceIn(1f, 1.6f)
    Box(modifier.width(176.dp * grow).heightIn(min = 236.dp).fillMaxHeight()
        .graphicsLayer { val sc = .93f + .07f * pick; scaleX = sc; scaleY = sc; translationY = (1f - pick) * 6f * density }
        .testTag("sponsor-tier-${t.id}")
        .semantics(mergeDescendants = true) {
            selectedState = on
            contentDescription = io.atmos.weather.ui.trd("${t.title}，${Sponsor.prices[t.id] ?: Sponsor.price(t)}，${t.detail}")
        }) {
        // The glow behind the chosen card, in its own colour.
        Canvas(Modifier.matchParentSize().graphicsLayer { alpha = pick }) {
            val c = Offset(size.width / 2, size.height * .55f); val r = size.height * .56f
            drawCircle(Brush.radialGradient(listOf(tint.copy(alpha = .42f), tint.copy(alpha = .12f), Color.Transparent), c, r), r, c)
        }
        Column(Modifier.matchParentSize().iosJellyPress().clip(shape)
            .background(Brush.linearGradient(listOf(lerpColor(tint, Color.White, if (dark) .05f else .30f), tint, lerpColor(tint, Color.Black, .22f)),
                Offset.Zero, Offset(400f, 700f)))
            .border(if (on) 2.dp else 1.dp, Color.White.copy(alpha = if (on) .85f else .25f), shape)
            .clickable(role = Role.RadioButton, onClick = onClick)
            .padding(16.dp)) {
            // Illustration: the tier's symbol in a glass circle with a soft light above it.
            Box(Modifier.size(64.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.matchParentSize().clip(RoundedCornerShape(999.dp)).background(Color.White.copy(alpha = .22f)))
                Box(Modifier.size(50.dp).clip(RoundedCornerShape(999.dp))
                    .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = .55f), Color.White.copy(alpha = .18f)))))
                Icon(tierIcon(t.id), null, tint = Color.White, modifier = Modifier.size(30.dp))
            }
            Spacer(Modifier.weight(1f))
            if (t.monthly) {
                Text("每月", color = tint, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                    modifier = Modifier.clip(RoundedCornerShape(999.dp)).background(Color.White).padding(horizontal = 8.dp, vertical = 1.dp))
                Spacer(Modifier.height(6.dp))
            }
            Text(t.title, color = Color.White, fontSize = 19.sp, lineHeight = 24.sp, fontWeight = FontWeight.Bold)
            Text(t.detail, color = Color.White.copy(alpha = .88f), fontSize = 14.sp, lineHeight = 19.sp)
            Spacer(Modifier.height(10.dp))
            Text((Sponsor.prices[t.id] ?: Sponsor.price(t)).removeSuffix("／月"), color = Color.White, fontSize = 24.sp,
                fontWeight = FontWeight.Bold, lineHeight = 30.sp, style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum"))
        }
        // The check pops in at the corner of the chosen card.
        Box(Modifier.align(Alignment.TopEnd).padding(12.dp).size(28.dp)
            .graphicsLayer { val sc = pick.coerceIn(0f, 1.2f); scaleX = sc; scaleY = sc; alpha = pick.coerceIn(0f, 1f) }
            .clip(RoundedCornerShape(999.dp)).background(Color.White), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Check, null, tint = tint, modifier = Modifier.size(18.dp))
        }
    }
}

private fun lerpColor(a: Color, b: Color, f: Float) = androidx.compose.ui.graphics.lerp(a, b, f)

/** What a gift pays for: three lit symbols side by side, each with two short lines. */
@Composable
private fun UsesRow() {
    val palette = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        listOf(Triple(Icons.Rounded.NotificationsActive, Color(0xFFFF9500), "即時推播" to "地震速報與特報"),
            Triple(Icons.Rounded.AutoAwesome, Color(0xFF5E5CE6), "持續更新" to "新功能與動畫"),
            Triple(Icons.Rounded.Block, Color(0xFF34C759), "沒有廣告" to "畫面只給天氣")).forEach { (icon, tint, words) ->
            Column(Modifier.weight(1f).clip(RoundedCornerShape(22.dp)).background(palette.surface.copy(alpha = .82f))
                .semantics(mergeDescendants = true) {}.padding(horizontal = 10.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(40.dp).clip(RoundedCornerShape(999.dp)).background(tint.copy(alpha = .16f)), contentAlignment = Alignment.Center) {
                    Icon(icon, null, tint = tint, modifier = Modifier.size(22.dp))
                }
                Spacer(Modifier.height(8.dp))
                Text(words.first, color = palette.onSurface, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, lineHeight = 19.sp)
                Text(words.second, color = palette.onSurfaceVariant, fontSize = 14.sp, textAlign = TextAlign.Center, lineHeight = 19.sp)
            }
        }
    }
}

/**
 * The hero: a dawn sky in the chosen gift's colour, slow sun rays turning behind the buddy, two
 * clouds drifting and a few sparkles. Rests when motion is reduced.
 */
@Composable
private fun SponsorSky(tint: Color, hop: Int) {
    val reduce = rememberAppleReduceMotion()
    val turn = if (reduce) null else io.atmos.weather.ui.rememberDecorPhase(40_000)
    val drift = if (reduce) null else io.atmos.weather.ui.rememberDecorPhase(26_000)
    val dark = MaterialTheme.colorScheme.background.red < .5f
    Box(Modifier.fillMaxWidth().height(300.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.matchParentSize()) {
            val c = Offset(size.width / 2, size.height * .48f)
            // The glow of the sky, tinted by the chosen card.
            // Kept inside the hero, so it fades out before the top edge instead of being cut off there.
            val glowR = minOf(size.width * .62f, c.y)
            drawCircle(Brush.radialGradient(listOf(tint.copy(alpha = if (dark) .45f else .38f), Coral.copy(alpha = .14f), Color.Transparent), c, glowR), glowR, c)
            // Sun rays, turning slowly.
            val a = (turn?.value ?: .1f) * 360f
            rotate(a, c) {
                for (k in 0 until 16) {
                    rotate(k * 22.5f, c) {
                        drawLine(Brush.verticalGradient(listOf(Color.White.copy(alpha = if (dark) .14f else .5f), Color.Transparent), c.y - size.height * .48f, c.y - 70f * density),
                            Offset(c.x, c.y - 74f * density), Offset(c.x, c.y - size.height * .46f), (if (k % 2 == 0) 10f else 5f) * density,
                            androidx.compose.ui.graphics.StrokeCap.Round)
                    }
                }
            }
            // Two soft clouds drifting across.
            val d = drift?.value ?: .3f
            // A soft, puffy cloud: a rounded base and three domes merged into one outline,
            // lit from above, with a faint shadow under it.
            fun cloud(x: Float, y: Float, s: Float, alpha: Float) {
                val u = s * density
                fun circle(cx: Float, cy: Float, r: Float) = androidx.compose.ui.graphics.Path().apply {
                    addOval(androidx.compose.ui.geometry.Rect(Offset(x + cx * u, y + cy * u), r * u))
                }
                val shape = androidx.compose.ui.graphics.Path().apply {
                    addRoundRect(androidx.compose.ui.geometry.RoundRect(x, y - 2f * u, x + 92f * u, y + 22f * u, 12f * u, 12f * u))
                }
                listOf(circle(24f, 2f, 17f), circle(48f, -8f, 23f), circle(72f, 4f, 15f)).forEach {
                    shape.op(shape, it, androidx.compose.ui.graphics.PathOperation.Union)
                }
                translate(0f, 4f * u) { drawPath(shape, Color(0xFF6E7FA0).copy(alpha = alpha * .18f)) }
                drawPath(shape, Brush.verticalGradient(listOf(Color.White.copy(alpha = alpha), Color(0xFFEAF1FB).copy(alpha = alpha * .9f)),
                    y - 31f * u, y + 22f * u))
            }
            cloud(((d * 1.3f + .05f) % 1.3f - .2f) * size.width, size.height * .22f, 1f, if (dark) .14f else .92f)
            cloud(((d + .6f) % 1.3f - .25f) * size.width, size.height * .76f, .72f, if (dark) .10f else .8f)
            // Sparkles that twinkle with the clouds' clock.
            for (k in 0 until 9) {
                val x = ((k * 37 + 11) % 100) / 100f * size.width; val y = ((k * 53 + 7) % 100) / 100f * size.height * .9f
                val tw = (sin(((d * 9f + k * .37f) * 2 * PI)).toFloat() + 1f) / 2f
                val r = (2f + 2f * tw) * density
                val col = Color.White.copy(alpha = .35f + .55f * tw)
                drawLine(col, Offset(x - r * 2, y), Offset(x + r * 2, y), 1.2f * density); drawLine(col, Offset(x, y - r * 2), Offset(x, y + r * 2), 1.2f * density)
            }
        }
        SponsorBuddy(176.dp, hearts = true, hop = hop)
    }
}

@Composable
fun SponsorPage(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val palette = MaterialTheme.colorScheme
    val feedback = io.atmos.weather.haptics.LocalHapticEngine.current
    var hop by remember { mutableIntStateOf(0) }
    var tierId by rememberSaveable { mutableStateOf(Sponsor.defaultTier.id) }
    val tier = Sponsor.tiers.firstOrNull { it.id == tierId } ?: Sponsor.defaultTier
    LaunchedEffect(Unit) { Sponsor.start(ctx) }
    val outcome = Sponsor.outcome
    val thanked = outcome == Sponsor.Outcome.Thanked
    LaunchedEffect(outcome) { if (outcome == Sponsor.Outcome.Thanked) hop++ }
    DisposableEffect(Unit) { onDispose { Sponsor.outcome = null } }
    var celebrating by remember { mutableStateOf<Sponsor.Tier?>(null) }
    LaunchedEffect(outcome) { if (outcome == Sponsor.Outcome.Thanked) celebrating = Sponsor.thankedTier ?: tier }
    androidx.activity.compose.BackHandler(onBack = { if (celebrating != null) celebrating = null else onBack() })
    // The whole page takes on the chosen gift's colour.
    val tint by animateColorAsState(tierTint(tier.id), tween(500), label = "贊助色")
    val dark = palette.background.red < .5f
    val cards = rememberScrollState()
    val density = androidx.compose.ui.platform.LocalDensity.current
    // Bring the chosen card into the middle of the row.
    LaunchedEffect(tierId) {
        // The row is measured on the first frame; until then there is nothing to centre in.
        androidx.compose.runtime.snapshotFlow { cards.viewportSize }.first { it > 0 }
        val i = Sponsor.tiers.indexOfFirst { it.id == tierId }.coerceAtLeast(0)
        val step = with(density) { (176.dp + 12.dp).toPx() }
        val target = (step * i - (cards.viewportSize - with(density) { 176.dp.toPx() }) / 2f + with(density) { 20.dp.toPx() }).toInt().coerceIn(0, cards.maxValue.coerceAtLeast(0))
        cards.animateScrollTo(target, spring(.9f, 200f))
    }
    Box(Modifier.fillMaxSize().background(palette.background).testTag("sponsor-page")) {
        Box(Modifier.fillMaxWidth().height(520.dp).background(Brush.verticalGradient(listOf(lerpColor(tint, palette.background, if (dark) .62f else .55f), palette.background))))
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            Box(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 16.dp), contentAlignment = Alignment.CenterStart) {
                io.atmos.weather.ui.IOS27RoundControl("‹", onBack, fill = palette.surface.copy(alpha = .8f))
            }
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.iosAppear(0).padding(top = 0.dp)) { SponsorSky(tint, hop) }
                Text("支持 thinn-khì", color = palette.onSurface, fontSize = 30.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.iosAppear(1))
                Text("沒有廣告，所有功能都免費。\n如果它陪你躲過一場雨、早一步知道地震，\n歡迎請它喝杯咖啡。",
                    color = palette.onSurfaceVariant, fontSize = 16.sp, lineHeight = 24.sp, textAlign = TextAlign.Center,
                    modifier = Modifier.iosAppear(2).padding(horizontal = 28.dp).padding(top = 8.dp, bottom = 18.dp))
                AnimatedVisibility(thanked, enter = scaleIn(spring(.55f, 380f), initialScale = .85f) + fadeIn(),
                    exit = scaleOut(targetScale = .9f) + fadeOut()) {
                    Row(Modifier.padding(horizontal = 16.dp).fillMaxWidth().padding(bottom = 16.dp).clip(RoundedCornerShape(18.dp))
                        .background(Rose.copy(alpha = .14f)).padding(14.dp).testTag("sponsor-thanks"),
                        verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Favorite, null, tint = Rose, modifier = Modifier.size(22.dp))
                        Spacer(Modifier.width(10.dp))
                        Text("謝謝你的贊助！收據會由 Google Play 寄到你的信箱。",
                            color = palette.onSurface, fontSize = 15.sp, lineHeight = 21.sp, modifier = Modifier.weight(1f))
                    }
                }
                Text("選擇支持方式", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = palette.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth().padding(start = 24.dp, bottom = 4.dp).iosAppear(3))
                // The gift cards, side by side; swipe through them, tap one to choose it.
                Row(Modifier.fillMaxWidth().horizontalScroll(cards).padding(horizontal = 20.dp, vertical = 18.dp).height(IntrinsicSize.Max).iosAppear(3),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Sponsor.tiers.forEach { t ->
                        TierCard(t, t.id == tierId, Modifier) {
                            if (t.id != tierId) { tierId = t.id; feedback?.play(io.atmos.weather.haptics.HapticEngine.Event.TAP) }
                        }
                    }
                }
                // Where you are in the row: the long dot slides with your finger as the cards scroll.
                val last = (Sponsor.tiers.size - 1).coerceAtLeast(1)
                val at = if (cards.maxValue > 0) cards.value.toFloat() / cards.maxValue * last else 0f
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(bottom = 22.dp)) {
                    Sponsor.tiers.forEachIndexed { i, t ->
                        val near = (1f - kotlin.math.abs(i - at)).coerceIn(0f, 1f)
                        Box(Modifier.height(6.dp).width(6.dp + 12.dp * near).clip(RoundedCornerShape(999.dp))
                            .background(lerpColor(palette.onSurfaceVariant.copy(alpha = .3f), tierTint(t.id), near)))
                    }
                }
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).iosAppear(4)) {
                    Text("你的贊助會用在", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = palette.onSurfaceVariant,
                        modifier = Modifier.padding(start = 8.dp, bottom = 10.dp))
                    UsesRow()
                    Spacer(Modifier.height(20.dp))
                    IOSV25SettingsGroup {
                        io.atmos.weather.ui.SettingsDisclosure("付款與隱私") {
                            InfoRow(Icons.Rounded.Lock, Color(0xFF007AFF), "由 Google Play 處理", "使用你 Google 帳戶的付款方式", false)
                            InfoRow(Icons.Rounded.Payments, Color(0xFF30B0C7), "確認後才付款", "在 Google Play 視窗確認金額後才會扣款", false)
                            InfoRow(Icons.Rounded.Autorenew, Rose, "每月方案可隨時取消", "在 Google Play「付款和訂閱」中管理", false)
                            InfoRow(Icons.Rounded.Favorite, Rose, "App 不會取得付款資料", "thinn-khì 看不到你的卡號或帳戶", true)
                        }
                    }
                    Text("贊助是自由的心意，不會解鎖額外功能。",
                        color = palette.onSurfaceVariant, fontSize = 14.sp, textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 150.dp))
                }
            }
        }
        // The button stays at the bottom on a soft veil, with any message from Google Play above it.
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Color.Transparent, palette.background.copy(alpha = .92f), palette.background)))
            .navigationBarsPadding().padding(horizontal = 20.dp).padding(top = 28.dp, bottom = 14.dp)) {
            when (outcome) {
                is Sponsor.Outcome.Failed -> Text(outcome.message, color = Color(0xFFFF3B30), fontSize = 14.sp,
                    textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp))
                Sponsor.Outcome.Pending -> Text("付款處理中，完成後 Google Play 會通知你。", color = palette.onSurfaceVariant, fontSize = 14.sp,
                    textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp))
                else -> Unit
            }
            val owned = tier.monthly && Sponsor.subscribed
            val ready = Sponsor.status == Sponsor.Status.READY && Sponsor.available(tier) && !owned
            val label = when {
                owned -> "你已是每月贊助者"
                Sponsor.status == Sponsor.Status.CONNECTING -> "正在連線 Google Play"
                !ready -> "Google Play 付款暫時無法使用"
                else -> "以 ${Sponsor.prices[tier.id] ?: Sponsor.price(tier)} 贊助"
            }
            SponsorButton(ready, label) {
                feedback?.play(io.atmos.weather.haptics.HapticEngine.Event.TAP)
                val activity = ctx.findActivity()
                if (activity == null || !Sponsor.buy(activity, tier)) Sponsor.outcome = Sponsor.Outcome.Failed("Google Play 目前無法完成付款，請稍後再試。")
            }
        }
        androidx.compose.animation.AnimatedVisibility(celebrating != null, enter = fadeIn(tween(220)), exit = fadeOut(tween(260))) {
            val shownTier = remember { celebrating } ?: celebrating
            shownTier?.let { SponsorCelebration(it) { celebrating = null } }
        }
    }
}


private tailrec fun android.content.Context.findActivity(): android.app.Activity? = when (this) {
    is android.app.Activity -> this
    is android.content.ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * The thank-you surprise after a successful payment: a confetti burst in the tier's colours, rings of
 * light and the buddy jumping for joy, with a short thank-you. Bigger gifts and the monthly plan get
 * fireworks and a golden finish. Tap anywhere to close. With reduced motion it is a calm card.
 */
@Composable
internal fun SponsorCelebration(tier: Sponsor.Tier, frozenAt: Float? = null, onClose: () -> Unit) {
    // [frozenAt] holds the animation at one moment (previews and tests).
    val reduce = io.atmos.weather.ui.rememberAppleReduceMotion()
    val grand = tier.monthly || tier.amount >= 1000
    val colors = when {
        tier.monthly -> listOf(Color(0xFFFFD36B), Color(0xFFFF5E7E), Color(0xFF8E7CFF), Color(0xFF5AC8FA), Color.White)
        tier.amount >= 2000 -> listOf(Color(0xFFFFD36B), Color(0xFFFFB13B), Color(0xFFFFF1C1), Color(0xFFFF5E7E), Color.White)
        tier.amount >= 1000 -> listOf(Color(0xFFFFD36B), Color(0xFF34C759), Color(0xFF5AC8FA), Color(0xFFFF9A6B), Color.White)
        tier.amount >= 500 -> listOf(Color(0xFFFF9A6B), Color(0xFFFF5E7E), Color(0xFFFFD36B), Color(0xFF5AC8FA))
        else -> listOf(Color(0xFFFF5E7E), Color(0xFFFF9A6B), Color(0xFFFFD36B), Color(0xFFC7A27C))
    }
    val headline = when {
        tier.monthly -> "歡迎加入定期餵食計畫！"
        tier.amount >= 2000 -> "哇！你是超級英雄"
        tier.amount >= 1000 -> "新功能的燃料已裝滿！"
        tier.amount >= 500 -> "好料收到，吃飽繼續寫！"
        tier.amount >= 200 -> "點心收到，充電完成！"
        else -> "咖啡收到，精神百倍！"
    }
    val feedback = io.atmos.weather.haptics.LocalHapticEngine.current
    // One clock for every particle: started when the celebration opens, stopped when it ends.
    var t by remember { mutableFloatStateOf(frozenAt ?: if (reduce) 9f else 0f) }
    LaunchedEffect(Unit) {
        if (frozenAt != null) return@LaunchedEffect
        feedback?.play(io.atmos.weather.haptics.HapticEngine.Event.CELEBRATE)
        if (reduce) return@LaunchedEffect
        val start = withFrameNanos { it }
        var pulses = 0
        while (t < 6.5f) {
            withFrameNanos { now -> t = (now - start) / 1e9f }
            // A little thump with each firework.
            val due = if (grand) listOf(.05f, 1.1f, 1.9f, 2.6f) else listOf(.05f)
            if (pulses < due.size && t >= due[pulses]) { pulses++; feedback?.play(io.atmos.weather.haptics.HapticEngine.Event.TAP) }
        }
    }
    val confetti = remember { Confetti.burst(if (grand) 170 else 110, colors.size, seed = tier.amount) }
    val fireworks = remember { if (grand) Confetti.fireworks(colors.size, seed = tier.amount + 7) else emptyList() }
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    val appear by animateFloatAsState(if (shown || reduce || frozenAt != null) 1f else 0f, spring(.62f, 260f), label = "thanks-card")
    Box(Modifier.fillMaxSize().clickable(interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
        indication = null, onClick = onClose).testTag("sponsor-celebration")) {
        Canvas(Modifier.fillMaxSize()) {
            // Night-glass backdrop with a warm glow behind the buddy.
            val fade = (appear * 1.2f).coerceAtMost(1f)
            drawRect(Color(0xFF07070D).copy(alpha = .95f * fade))
            val c = Offset(size.width / 2f, size.height * .4f)
            drawCircle(Brush.radialGradient(listOf(colors[0].copy(alpha = .45f * fade), Color.Transparent), c, size.minDimension * .75f),
                size.minDimension * .75f, c)
            // Rings of light from the buddy.
            for (k in 0 until (if (grand) 3 else 2)) {
                val p = ((t - k * .35f) / 1.6f).coerceIn(0f, 1f)
                if (p in .001f..0.999f) drawCircle(colors[k % colors.size].copy(alpha = (1f - p) * .7f), size.minDimension * (.12f + p * .36f), c,
                    style = androidx.compose.ui.graphics.drawscope.Stroke((1f - p) * 10.dp.toPx()))
            }
            // Fireworks for the big gifts: a shell rises, bursts into a sphere of sparks that fall and fade.
            fireworks.forEach { f -> with(Confetti) { drawFirework(f, t, colors) } }
            // Confetti: shot up from the buddy, slowed by air, falling and fluttering.
            confetti.forEach { p -> with(Confetti) { drawPiece(p, t, c, colors) } }
        }
        Column(Modifier.align(Alignment.Center).padding(horizontal = 28.dp).graphicsLayer {
            scaleX = .8f + .2f * appear; scaleY = .8f + .2f * appear; alpha = appear.coerceIn(0f, 1f)
        }, horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(200.dp), contentAlignment = Alignment.Center) {
                SponsorBuddy(180.dp, hearts = true, hop = (t * 1.6f).toInt().coerceAtMost(if (reduce) 0 else 5), still = reduce)
            }
            Spacer(Modifier.height(8.dp))
            // The words sit on a soft dark glass, so falling confetti never makes them hard to read.
            Column(Modifier.clip(RoundedCornerShape(28.dp)).background(Color(0xFF0B0B12).copy(alpha = .62f))
                .padding(horizontal = 20.dp, vertical = 18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(headline, color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                lineHeight = 32.sp)
            if (grand) Box(Modifier.padding(top = 10.dp).clip(RoundedCornerShape(50))
                .background(Brush.horizontalGradient(listOf(Color(0xFFFFD36B), Color(0xFFFFB13B), Color(0xFFFFF1C1), Color(0xFFFFD36B)),
                    startX = (t % 2.4f) / 2.4f * 900f - 450f, endX = (t % 2.4f) / 2.4f * 900f + 150f))
                .padding(horizontal = 14.dp, vertical = 6.dp)) {
                Text(if (tier.monthly) "每月贊助者" else "超級贊助者", color = Color(0xFF3A2600), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
            Text("謝謝你的${tier.title}。", color = Color.White.copy(alpha = .86f), fontSize = 16.sp,
                lineHeight = 23.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 12.dp))
            Text("thinn-khì 會繼續陪你看每一場天氣。", color = Color.White.copy(alpha = .86f), fontSize = 16.sp,
                lineHeight = 23.sp, textAlign = TextAlign.Center)
            Text("收據會由 Google Play 寄到你的信箱", color = Color.White.copy(alpha = .6f), fontSize = 14.sp, modifier = Modifier.padding(top = 18.dp))
            }
            Box(Modifier.padding(top = 22.dp).clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = .16f))
                .clickable(onClick = onClose).padding(horizontal = 34.dp, vertical = 12.dp).testTag("sponsor-celebration-close")) {
                Text("不客氣", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

/** The celebration's particles: plain numbers, drawn from one clock, nothing allocated per frame. */
internal object Confetti {
    class Piece(val angle: Float, val speed: Float, val spin: Float, val flutter: Float, val size: Float, val color: Int, val shape: Int, val delay: Float)
    class Shell(val x: Float, val peak: Float, val at: Float, val color: Int, val sparks: Int)

    fun burst(n: Int, palette: Int, seed: Int): List<Piece> {
        val r = java.util.Random(seed.toLong() * 31 + 5)
        return List(n) {
            // Mostly upward, fanned out.
            val a = (-Math.PI / 2 + (r.nextGaussian() * .62)).toFloat()
            Piece(a, 900f + r.nextFloat() * 1100f, (r.nextFloat() - .5f) * 14f, 1.5f + r.nextFloat() * 3f, 5f + r.nextFloat() * 7f,
                r.nextInt(palette), r.nextInt(4), r.nextFloat() * .25f)
        }
    }

    fun fireworks(palette: Int, seed: Int): List<Shell> {
        val r = java.util.Random(seed.toLong())
        return listOf(.25f to .2f, .78f to .18f, .5f to .1f, .15f to .3f, .85f to .32f).mapIndexed { i, (x, y) ->
            Shell(x, y + r.nextFloat() * .06f, .9f + i * .45f, r.nextInt(palette), 36 + r.nextInt(14))
        }
    }

    fun androidx.compose.ui.graphics.drawscope.DrawScope.drawPiece(p: Piece, time: Float, from: Offset, colors: List<Color>) {
        val s = time - p.delay
        if (s <= 0f) return
        val d = density
        // Speed falls off with air drag; gravity takes over.
        val drag = 2.2f
        val travel = p.speed * d / 2.75f * (1f - kotlin.math.exp(-drag * s)) / drag
        val x = from.x + kotlin.math.cos(p.angle) * travel + kotlin.math.sin(s * p.flutter * 2f) * 14f * d
        val y = from.y + kotlin.math.sin(p.angle) * travel + 160f * d * s * s * .5f
        val alpha = (1f - ((s - 3.6f) / 1.4f)).coerceIn(0f, 1f)
        if (alpha <= 0f || y > size.height + 40f) return
        val color = colors[p.color % colors.size].copy(alpha = alpha)
        val w = p.size * d
        val turn = s * p.spin * 57.3f
        // Paper turning in the air: its width shrinks and grows.
        val face = kotlin.math.abs(kotlin.math.cos(s * p.flutter * 2.4f)).coerceAtLeast(.15f)
        rotate(turn, Offset(x, y)) {
            when (p.shape) {
                0 -> drawRect(color, Offset(x - w * face / 2f, y - w * .3f), androidx.compose.ui.geometry.Size(w * face, w * .6f))
                1 -> drawCircle(color, w * .38f, Offset(x, y))
                2 -> drawHeart(Offset(x, y), w * .9f, color)
                else -> drawStar(Offset(x, y), w * .7f, color)
            }
        }
    }

    fun androidx.compose.ui.graphics.drawscope.DrawScope.drawFirework(f: Shell, time: Float, colors: List<Color>) {
        val d = density
        val base = Offset(size.width * f.x, size.height * 1.02f)
        val top = Offset(size.width * f.x, size.height * f.peak)
        val rise = .55f
        val s = time - f.at
        val color = colors[f.color % colors.size]
        if (s < 0f) return
        if (s < rise) {
            val k = s / rise
            val e = 1f - (1f - k) * (1f - k)
            val y = base.y + (top.y - base.y) * e
            drawCircle(color, 2.6f * d, Offset(top.x, y))
            drawLine(color.copy(alpha = .35f), Offset(top.x, y), Offset(top.x, y + 26f * d), 1.6f * d)
            return
        }
        val b = s - rise
        if (b > 2.2f) return
        val alpha = (1f - b / 2.2f).coerceIn(0f, 1f)
        if (b < .18f) drawCircle(Color.White.copy(alpha = 1f - b / .18f), 26f * d * (b / .18f), top)
        drawCircle(Brush.radialGradient(listOf(color.copy(alpha = .14f * alpha), Color.Transparent), top, 80f * d), 80f * d, top)
        for (i in 0 until f.sparks) {
            val a = (i.toFloat() / f.sparks) * 6.2832f + f.x * 3f
            val radius = 120f * d * (1f - kotlin.math.exp(-2.6f * b))
            val p = Offset(top.x + kotlin.math.cos(a) * radius, top.y + kotlin.math.sin(a) * radius + 38f * d * b * b)
            val tail = Offset(top.x + kotlin.math.cos(a) * radius * .62f, top.y + kotlin.math.sin(a) * radius * .62f + 38f * d * b * b * .7f)
            val twinkle = if ((i + (b * 18f).toInt()) % 5 == 0) 1f else .75f
            drawLine(Brush.linearGradient(listOf(Color.Transparent, color.copy(alpha = alpha * .7f)), tail, p), tail, p, 1.6f * d)
            drawCircle(color.copy(alpha = alpha * twinkle * .35f), 5f * d, p)
            drawCircle(Color.White.copy(alpha = alpha * twinkle), 1.6f * d, p)
        }
    }

    private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawHeart(c: Offset, w: Float, color: Color) {
        val path = androidx.compose.ui.graphics.Path().apply {
            moveTo(c.x, c.y + w * .35f)
            cubicTo(c.x - w * .65f, c.y - w * .1f, c.x - w * .3f, c.y - w * .6f, c.x, c.y - w * .22f)
            cubicTo(c.x + w * .3f, c.y - w * .6f, c.x + w * .65f, c.y - w * .1f, c.x, c.y + w * .35f)
            close()
        }
        drawPath(path, color)
    }

    private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawStar(c: Offset, r: Float, color: Color) {
        val path = androidx.compose.ui.graphics.Path()
        for (i in 0 until 10) {
            val rr = if (i % 2 == 0) r else r * .45f
            val a = -1.5708f + i * .6283f
            val x = c.x + kotlin.math.cos(a) * rr; val y = c.y + kotlin.math.sin(a) * rr
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close(); drawPath(path, color)
    }
}

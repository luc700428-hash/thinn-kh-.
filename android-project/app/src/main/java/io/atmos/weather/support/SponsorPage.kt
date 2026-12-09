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
import androidx.compose.ui.platform.LocalContext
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
            .semantics(mergeDescendants = true) { contentDescription = "贊助 thinn-khì，讓天氣與地震提醒持續免費" }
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

/** iOS plan picker: one row per way of supporting; the chosen row gets a check that springs in. */
@Composable
private fun TierPicker(selected: String, onSelect: (Sponsor.Tier) -> Unit) {
    val palette = MaterialTheme.colorScheme
    val light = palette.background.red > .5f
    IOSV25SettingsGroup {
        Sponsor.tiers.forEachIndexed { i, t ->
            val on = t.id == selected
            val pick by animateFloatAsState(if (on) 1f else 0f, spring(.55f, 520f), label = "選取")
            Column {
                Row(Modifier.fillMaxWidth().iosJellyPress().testTag("sponsor-tier-${t.id}")
                    .background(Rose.copy(alpha = .07f * pick))
                    .semantics(mergeDescendants = true) {
                        selectedState = on
                        contentDescription = "${t.title}，${Sponsor.prices[t.id] ?: Sponsor.price(t)}，${t.detail}"
                    }
                    .clickable(role = Role.RadioButton) { onSelect(t) }
                    .padding(horizontal = 15.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                    io.atmos.weather.ui.IOSIconTile(tierIcon(t.id), tierTint(t.id), 32.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(t.title, color = palette.onSurface, fontSize = 17.sp, lineHeight = 22.sp,
                                fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1,
                                modifier = Modifier.weight(1f, fill = false))
                            if (t.monthly) {
                                Spacer(Modifier.width(6.dp))
                                // Rose ink on a pale rose capsule, readable in both appearances.
                                Text("每月", color = if (light) Color(0xFFC2185B) else Color(0xFFFF8FA8), fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold, maxLines = 1,
                                    modifier = Modifier.clip(RoundedCornerShape(999.dp)).background(Rose.copy(alpha = if (light) .12f else .22f))
                                        .padding(horizontal = 7.dp, vertical = 1.dp))
                            }
                        }
                        Text(t.detail, color = palette.onSurfaceVariant, fontSize = 14.sp, lineHeight = 19.sp, maxLines = 1)
                    }
                    Spacer(Modifier.width(8.dp))
                    Text((Sponsor.prices[t.id] ?: Sponsor.price(t)).removeSuffix("／月"), color = if (on) palette.onSurface else palette.onSurfaceVariant, fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold, maxLines = 1)
                    Spacer(Modifier.width(10.dp))
                    // Empty ring when not chosen; a filled rose check that pops in when chosen.
                    Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
                        Box(Modifier.matchParentSize().clip(RoundedCornerShape(999.dp))
                            .background(palette.onSurfaceVariant.copy(alpha = .35f * (1f - pick))))
                        Box(Modifier.size(20.dp).clip(RoundedCornerShape(999.dp)).background(palette.surface.copy(alpha = 1f - pick)))
                        Box(Modifier.matchParentSize().graphicsLayer { val sc = pick.coerceIn(0f, 1.2f); scaleX = sc; scaleY = sc }
                            .clip(RoundedCornerShape(999.dp)).background(Rose), contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.Check, null, Modifier.size(16.dp), tint = Color.White)
                        }
                    }
                }
                if (i < Sponsor.tiers.lastIndex) Box(Modifier.padding(start = 59.dp).fillMaxWidth().height(.5.dp)
                    .background(if (light) ThinnDesignTokens.separatorLight else ThinnDesignTokens.separatorDark))
            }
        }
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
    androidx.activity.compose.BackHandler(onBack = onBack)
    Column(Modifier.fillMaxSize().background(palette.background).statusBarsPadding().navigationBarsPadding().testTag("sponsor-page")) {
        IOSSettingsHeader("贊助", onBack)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(8.dp))
            Box(Modifier.iosAppear(0)) { SponsorBuddy(168.dp, hearts = true, hop = hop) }
            Text("支持 thinn-khì", color = palette.onSurface, fontSize = 28.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.iosAppear(1).padding(top = 4.dp))
            Text("沒有廣告，所有功能都免費。\n如果它陪你躲過一場雨、早一步知道地震，\n歡迎請它喝杯咖啡。",
                color = palette.onSurfaceVariant, fontSize = 16.sp, lineHeight = 24.sp, textAlign = TextAlign.Center,
                modifier = Modifier.iosAppear(2).padding(top = 8.dp, bottom = 20.dp))
            AnimatedVisibility(thanked, enter = scaleIn(spring(.55f, 380f), initialScale = .85f) + fadeIn(),
                exit = scaleOut(targetScale = .9f) + fadeOut()) {
                Row(Modifier.fillMaxWidth().padding(bottom = 16.dp).clip(RoundedCornerShape(16.dp))
                    .background(Rose.copy(alpha = .14f)).padding(14.dp).testTag("sponsor-thanks"),
                    verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Favorite, null, tint = Rose, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(10.dp))
                    Text("謝謝你的贊助！收據會由 Google Play 寄到你的信箱。",
                        color = palette.onSurface, fontSize = 15.sp, lineHeight = 21.sp, modifier = Modifier.weight(1f))
                }
            }
            Column(Modifier.fillMaxWidth().iosAppear(3)) {
                Text("你的贊助會用在", fontSize = 14.sp, color = palette.onSurfaceVariant, modifier = Modifier.padding(start = 16.dp, bottom = 8.dp))
                IOSV25SettingsGroup {
                    InfoRow(Icons.Rounded.NotificationsActive, Color(0xFFFF9500), "推播與資料服務", "地震速報、特報與天氣資料的費用", false)
                    InfoRow(Icons.Rounded.AutoAwesome, Color(0xFF5E5CE6), "新功能與每次更新", "讓小工具、動畫與提醒越來越好", false)
                    InfoRow(Icons.Rounded.Block, Color(0xFF34C759), "保持沒有廣告", "畫面只留給天氣與你", true)
                }
            }
            Spacer(Modifier.height(20.dp))
            Column(Modifier.fillMaxWidth().iosAppear(4)) {
                Text("選擇支持方式", fontSize = 14.sp, color = palette.onSurfaceVariant, modifier = Modifier.padding(start = 16.dp, bottom = 8.dp))
                TierPicker(tier.id) { t ->
                    if (t.id != tierId) { tierId = t.id; feedback?.play(io.atmos.weather.haptics.HapticEngine.Event.TAP) }
                }
            }
            Spacer(Modifier.height(16.dp))
            Box(Modifier.iosAppear(5)) {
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
            when (outcome) {
                is Sponsor.Outcome.Failed -> Text(outcome.message, color = Color(0xFFFF3B30), fontSize = 14.sp,
                    textAlign = TextAlign.Center, modifier = Modifier.padding(top = 10.dp))
                Sponsor.Outcome.Pending -> Text("付款處理中，完成後 Google Play 會通知你。", color = palette.onSurfaceVariant, fontSize = 14.sp,
                    textAlign = TextAlign.Center, modifier = Modifier.padding(top = 10.dp))
                else -> Unit
            }
            Spacer(Modifier.height(24.dp))
            Column(Modifier.fillMaxWidth().iosAppear(6)) {
                Text("付款說明", fontSize = 14.sp, color = palette.onSurfaceVariant, modifier = Modifier.padding(start = 16.dp, bottom = 8.dp))
                IOSV25SettingsGroup {
                    InfoRow(Icons.Rounded.Lock, Color(0xFF007AFF), "由 Google Play 處理", "使用你 Google 帳戶的付款方式", false)
                    InfoRow(Icons.Rounded.Payments, Color(0xFF30B0C7), "確認後才付款", "在 Google Play 視窗確認金額後才會扣款", false)
                    InfoRow(Icons.Rounded.Autorenew, Rose, "每月方案可隨時取消", "在 Google Play「付款和訂閱」中管理", false)
                    InfoRow(Icons.Rounded.Favorite, Rose, "App 不會取得付款資料", "thinn-khì 看不到你的卡號或帳戶", true)
                }
            }
            Text("贊助是自由的心意，不會解鎖額外功能。",
                color = palette.onSurfaceVariant, fontSize = 14.sp, textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 12.dp, bottom = 120.dp))
        }
    }
}


private tailrec fun android.content.Context.findActivity(): android.app.Activity? = when (this) {
    is android.app.Activity -> this
    is android.content.ContextWrapper -> baseContext.findActivity()
    else -> null
}

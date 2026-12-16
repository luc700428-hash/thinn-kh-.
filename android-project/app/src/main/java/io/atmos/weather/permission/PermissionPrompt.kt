package io.atmos.weather.permission

import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.atmos.weather.permission.OnboardingPermissions.Item
import io.atmos.weather.ui.*
import io.atmos.weather.ui.AppText as Text
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * When something the alerts need is switched off (on first use after the checklist, after an update
 * that reset it, or when someone turned it off in Android's settings), the app says so in a sheet
 * that rises over the home screen: what is missing, why it matters and a button for each. Rows turn
 * green the moment Android grants them; when everything is on, a check blooms and the sheet leaves.
 * 「之後再說」 rests it for three days, unless something else goes missing in the meantime.
 */
internal object PermissionPrompt {
    private const val PREFS = "thinn_settings"
    private const val AT = "perm_prompt_snoozed_at"
    private const val SET = "perm_prompt_snoozed_set"
    const val REST_MS = 3L * 24 * 3600_000L

    /** What brings the sheet up by itself (the optional extras are offered in 設定 › 權限). */
    val watched = listOf(Item.LOCATION, Item.NOTIFICATIONS, Item.FULL_SCREEN, Item.BATTERY, Item.BACKGROUND_LOCATION, Item.EXACT_ALARM)

    fun missing(ctx: Context): List<Item> =
        OnboardingPermissions.items().filter { it in watched && !OnboardingPermissions.granted(ctx, it) }.sortedBy { watched.indexOf(it) }

    /** Shown when something is missing and it was not put off recently (or something new went missing since). */
    fun shouldShow(missing: List<Item>, snoozedAt: Long, snoozedSet: Set<String>, now: Long): Boolean =
        missing.isNotEmpty() && (now - snoozedAt >= REST_MS || missing.any { it.name !in snoozedSet })

    fun shouldShow(ctx: Context, missing: List<Item>, now: Long = System.currentTimeMillis()): Boolean {
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return shouldShow(missing, p.getLong(AT, 0L), p.getStringSet(SET, emptySet()) ?: emptySet(), now)
    }

    fun snooze(ctx: Context, missing: List<Item>, now: Long = System.currentTimeMillis()) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putLong(AT, now).putStringSet(SET, missing.map { it.name }.toSet()).apply()
    }

    /** Set by MainActivity when Android reset a switch after an update: the sheet shows at once. */
    var forced by mutableStateOf(false)
}

/** Sits over the home screen; checks again every time the app comes back to the front. */
@Composable
internal fun PermissionPromptHost() {
    val ctx = LocalContext.current
    var check by remember { mutableIntStateOf(0) }
    var open by remember { mutableStateOf(false) }
    var asked by remember { mutableStateOf<List<Item>>(emptyList()) }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val o = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) check++ }
        owner.lifecycle.addObserver(o); onDispose { owner.lifecycle.removeObserver(o) }
    }
    LaunchedEffect(check) {
        if (open) return@LaunchedEffect
        // Let the home screen settle first, so the sheet arrives rather than interrupts.
        delay(if (PermissionPrompt.forced) 500 else 1400)
        val missing = PermissionPrompt.missing(ctx)
        if (PermissionPrompt.forced || PermissionPrompt.shouldShow(ctx, missing)) {
            PermissionPrompt.forced = false
            if (missing.isNotEmpty()) { asked = missing; open = true }
        }
    }
    if (open) PermissionPromptSheet(asked, onClose = { snooze ->
        if (snooze) PermissionPrompt.snooze(ctx, PermissionPrompt.missing(ctx))
        open = false
    })
}

@Composable
internal fun PermissionPromptSheet(items: List<Item>, onClose: (snooze: Boolean) -> Unit, inDialog: Boolean = true) {
    val ctx = LocalContext.current
    val palette = MaterialTheme.colorScheme
    val feedback = io.atmos.weather.haptics.LocalHapticEngine.current
    var revision by remember { mutableIntStateOf(0) }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val o = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) revision++ }
        owner.lifecycle.addObserver(o); onDispose { owner.lifecycle.removeObserver(o) }
    }
    var leaving by remember { mutableStateOf(false) }
    var leavingSnooze by remember { mutableStateOf(false) }
    val granted = remember(revision) { items.associateWith { OnboardingPermissions.granted(ctx, it) } }
    val done = granted.count { it.value }
    val all = done == items.size
    var lastDone by remember { mutableIntStateOf(done) }
    LaunchedEffect(done) {
        if (done > lastDone) feedback?.play(io.atmos.weather.haptics.HapticEngine.Event.TAP)
        lastDone = done
        if (all) { delay(1500); leaving = true }
    }

    // Enter: the scrim fades in while the card rises on a spring; leave: the reverse, then close.
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    val rise by animateFloatAsState(if (shown && !leaving) 1f else 0f, spring(.78f, 260f), label = "rise")
    LaunchedEffect(leaving) { if (leaving) { delay(320); onClose(leavingSnooze) } }

    // Asking: in-app for runtime permissions, otherwise the system page; 一律允許 after its explanation.
    val prefs = remember { ctx.getSharedPreferences("thinn_settings", Context.MODE_PRIVATE) }
    val runtime = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { revision++ }
    var disclose by remember { mutableStateOf(false) }
    fun ask(item: Item, disclosed: Boolean = false) {
        if (item == Item.BACKGROUND_LOCATION && !OnboardingPermissions.granted(ctx, Item.LOCATION)) { ask(Item.LOCATION); return }
        if (item == Item.BACKGROUND_LOCATION && !disclosed) { disclose = true; return }
        val perms = OnboardingPermissions.runtime[item]
        val askedKey = "onboarding_asked_${item.name.lowercase()}"
        // Android shows its own dialog only until it has been declined; after that the settings page is the way.
        if (perms != null && perms.isNotEmpty() && !prefs.getBoolean(askedKey, false)) {
            prefs.edit().putBoolean(askedKey, true).apply()
            runtime.launch(perms)
        } else OnboardingPermissions.open(ctx, item)
    }
    if (disclose) BackgroundLocationDisclosureDialog(onAgree = { disclose = false; ask(Item.BACKGROUND_LOCATION, disclosed = true) }, onDecline = { disclose = false })

    val sheet: @Composable () -> Unit = {
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = rise.coerceIn(0f, 1f) }.background(Color.Black.copy(alpha = .42f))
            .clickable(remember { MutableInteractionSource() }, null) { leavingSnooze = true; leaving = true },
            contentAlignment = Alignment.BottomCenter) {
            Column(Modifier.navigationBarsPadding().padding(12.dp).widthIn(max = 520.dp).fillMaxWidth()
                .graphicsLayer { translationY = (1f - rise) * 700f; val s = .94f + .06f * rise; scaleX = s; scaleY = s }
                .shadow(28.dp, RoundedCornerShape(34.dp)).clip(RoundedCornerShape(34.dp)).background(palette.surface)
                .clickable(remember { MutableInteractionSource() }, null) {}
                .padding(top = 22.dp, bottom = 16.dp).testTag("permission-prompt"),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Hero(items.firstOrNull { granted[it] != true } ?: items.first(), all)
                Spacer(Modifier.height(14.dp))
                AnimatedContent(all, transitionSpec = { (fadeIn(tween(220)) + scaleIn(spring(.6f, 400f), .9f)) togetherWith fadeOut(tween(120)) }, label = "title") { finished ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(horizontal = 24.dp)) {
                        Text(if (finished) "全部開好了！" else "還差 ${items.size - done} 項，提醒就能準時送到", color = palette.onSurface, fontSize = 22.sp,
                            lineHeight = 28.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                        Text(if (finished) "地震速報、特報與鬧鐘都會準時找到你。" else "這些權限目前沒有開啟。開啟後，地震速報與鬧鐘在鎖定畫面和背景也能可靠地跳出。",
                            color = palette.onSurfaceVariant, fontSize = 15.sp, lineHeight = 21.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp))
                    }
                }
                Spacer(Modifier.height(14.dp))
                Box(Modifier.padding(horizontal = 14.dp)) {
                    IOSV25SettingsGroup {
                        items.forEachIndexed { i, item -> PermissionRow(item, granted[item] == true, last = i == items.lastIndex, index = i) { ask(item) } }
                    }
                }
                Spacer(Modifier.height(16.dp))
                GlassButton(onClick = { items.firstOrNull { granted[it] != true }?.let { ask(it) } ?: run { leaving = true } },
                    modifier = Modifier.padding(horizontal = 18.dp).fillMaxWidth().height(54.dp).testTag("permission-prompt-next")) {
                    AnimatedContent(when { all -> "完成"; items.size - done == 1 -> "開啟"; else -> "逐項開啟" }, label = "next") {
                        Text(it, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
                if (!all) GlassTextButton(onClick = { leavingSnooze = true; leaving = true }, modifier = Modifier.padding(horizontal = 18.dp).fillMaxWidth()) {
                    Text("之後再說")
                }
            }
        }
    }
    // Tests draw the sheet in place; the app shows it in its own window above everything.
    if (inDialog) Dialog(onDismissRequest = { leavingSnooze = true; leaving = true },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) { sheet() }
    else sheet()
}

/**
 * The picture at the top: the first missing item's icon in a soft disc, with rings rippling
 * outward and three sparks circling; when everything is on it turns into a green check that blooms.
 */
@Composable
private fun Hero(item: Item, finished: Boolean) {
    // With 「減少動態效果」 on, the rings and sparks hold still.
    val still = io.atmos.weather.ui.rememberAppleReduceMotion()
    val wave: Float
    val bob: Float
    if (still) { wave = .2f; bob = 0f } else {
        val t = rememberInfiniteTransition(label = "hero")
        val w by t.animateFloat(0f, 1f, infiniteRepeatable(tween(2400, easing = LinearEasing)), label = "wave")
        val b by t.animateFloat(-1f, 1f, infiniteRepeatable(tween(1600, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "bob")
        wave = w; bob = b
    }
    val bloom by animateFloatAsState(if (finished) 1f else 0f, spring(.45f, 300f), label = "bloom")
    val color by animateColorAsState(if (finished) Color(0xFF34C759) else tint(item), tween(400), label = "tint")
    Box(Modifier.size(132.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.matchParentSize()) {
            val c = Offset(size.width / 2, size.height / 2)
            val base = size.minDimension * .26f
            // Three rings leaving the disc one after another.
            for (i in 0 until 3) {
                val p = (wave + i / 3f) % 1f
                drawCircle(color.copy(alpha = (1f - p) * .32f), base + p * size.minDimension * .26f, c, style = Stroke(2.dp.toPx() * (1f - p) + 1f))
            }
            drawCircle(Brush.radialGradient(listOf(color.copy(alpha = .28f), Color.Transparent), c, base * 1.9f), base * 1.9f, c)
            // Sparks on an orbit.
            for (i in 0 until 3) {
                val a = (wave * 2 * PI + i * 2 * PI / 3).toFloat()
                val r = base * 1.55f
                drawCircle(color.copy(alpha = .75f), 3.dp.toPx(), Offset(c.x + cos(a) * r, c.y + sin(a) * r * .55f))
            }
        }
        Box(Modifier.size(70.dp).graphicsLayer { translationY = bob * 3f * (1f - bloom); val s = 1f + .12f * bloom * (1f - bloom) * 4f; scaleX = s; scaleY = s }
            .shadow(14.dp, CircleShape).clip(CircleShape)
            .background(Brush.linearGradient(listOf(color.copy(alpha = .85f), color))), contentAlignment = Alignment.Center) {
            AnimatedContent(finished, transitionSpec = { (scaleIn(spring(.5f, 500f), .3f) + fadeIn()) togetherWith (scaleOut(tween(140)) + fadeOut(tween(140))) },
                label = "hero-icon") { ok ->
                Icon(if (ok) Icons.Rounded.Check else icon(item), null, Modifier.size(36.dp), tint = Color.White)
            }
        }
    }
}

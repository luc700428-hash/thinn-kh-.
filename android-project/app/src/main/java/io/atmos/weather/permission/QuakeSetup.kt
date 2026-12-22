package io.atmos.weather.permission

import android.content.Context
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.atmos.weather.earthquake.*
import io.atmos.weather.haptics.HapticEngine
import io.atmos.weather.haptics.SceneArt
import io.atmos.weather.haptics.LocalHapticEngine
import io.atmos.weather.push.SeismicPushRegistration
import io.atmos.weather.ui.*
import io.atmos.weather.ui.AppText as Text
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

/** What each intensity is called and feels like (中央氣象署地震震度分級, in short). */
internal object QuakeGrades {
    fun name(grade: String): String = when (grade) {
        "1" -> "微震"; "2" -> "輕震"; "3" -> "弱震"; "4" -> "中震"; "5弱", "5強" -> "強震"; "6弱", "6強" -> "烈震"; else -> "劇震"
    }
    fun feel(grade: String): String = when (grade) {
        "1" -> "靜止時會感到輕微搖晃"
        "2" -> "大多數人都感到搖晃"
        "3" -> "幾乎人人有感，門窗會作響"
        "4" -> "睡著的人會驚醒，吊燈大幅搖晃"
        "5弱" -> "多數人感到驚嚇，沒固定的東西會掉落"
        "5強" -> "很難走動，家具可能移動"
        "6弱" -> "很難站穩，家具會翻倒"
        "6強" -> "站不住，牆面與磁磚掉落"
        else -> "搖到無法自由行動"
    }
    /** 0 (barely felt) to 1 (the strongest): how hard the picture shakes. */
    fun power(grade: String): Float = SeismicAlertThreshold.grades.indexOf(grade).coerceAtLeast(0) / (SeismicAlertThreshold.grades.size - 1f)
}

/**
 * First launch, last step (asked for on 2026-12-22): how earthquake alerts should reach you. The
 * same settings as 設定 → 地震設定, saved the same way, with a picture that acts the choice out:
 * the fast wave runs ahead, the alert jumps up, then the strong wave arrives and shakes the house
 * as hard as the intensity you picked.
 */
@Composable
internal fun QuakeSetup(onDone: () -> Unit) {
    val ctx = LocalContext.current
    val palette = MaterialTheme.colorScheme
    val haptics = LocalHapticEngine.current
    val pref = remember { ctx.getSharedPreferences("thinn_seismic_v15", Context.MODE_PRIVATE) }
    var grade by remember { mutableStateOf(SeismicAlertThreshold.chosen(ctx)) }
    var auto by remember { mutableStateOf(pref.getBoolean("auto_start_realtime_on_app_open", true)) }
    var push by remember { mutableStateOf(SeismicPushRegistration.optedIn(ctx)) }
    var pushNote by remember { mutableStateOf("") }
    var fullScreen by remember { mutableStateOf(pref.getBoolean("allow_seismic_full_screen", true)) }
    var critical by remember { mutableStateOf(SeismicCriticalMode.enabled(ctx)) }
    var voice by remember { mutableStateOf(SeismicSpeech.enabled(ctx, "eew_voice_enabled")) }
    var unknown by remember { mutableStateOf(SeismicAlertThreshold.unknownAllowed(ctx)) }
    val pushReady = remember { SeismicPushRegistration.configured() }
    var finishing by remember { mutableStateOf(false) }

    fun finish() {
        if (finishing) return
        // Listening starts now rather than at the next launch, once notifications are allowed.
        if (auto && PermissionGuide.canNotify(ctx)) runCatching { ExpTechSeismicService.start(ctx) }
        haptics?.play(HapticEngine.Event.CELEBRATE)
        finishing = true
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().navigationBarsPadding().padding(horizontal = 20.dp)) {
            Spacer(Modifier.height(18.dp))
            QuakeScene(grade, listening = auto, Modifier.fillMaxWidth().height(236.dp).iosAppear(0))
            Text("地震來時，怎麼提醒你", color = palette.onSurface, fontSize = 26.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.iosAppear(1).padding(top = 20.dp))
            Text("之後都能在「設定 › 地震設定」更改。", color = palette.onSurfaceVariant, fontSize = 15.sp, lineHeight = 22.sp,
                modifier = Modifier.iosAppear(2).padding(top = 4.dp))

            Spacer(Modifier.height(18.dp))
            Column(Modifier.iosAppear(3).fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(palette.surface).padding(16.dp)) {
                Text("提醒門檻", color = palette.onSurfaceVariant, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                AnimatedContent(grade, transitionSpec = {
                    val up = SeismicAlertThreshold.grades.indexOf(targetState) > SeismicAlertThreshold.grades.indexOf(initialState)
                    (slideInVertically(spring(.7f, 500f)) { if (up) it / 2 else -it / 2 } + fadeIn(tween(160))) togetherWith
                        (slideOutVertically(tween(140)) { if (up) -it / 2 else it / 2 } + fadeOut(tween(120)))
                }, label = "門檻說明") { g ->
                    Column(Modifier.fillMaxWidth().padding(top = 6.dp)) {
                        Text("${SeismicDisplayFormat.symbol(g)} 級以上才提醒", color = palette.onSurface, fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold)
                        Text(QuakeGrades.name(g) + "：" + QuakeGrades.feel(g), color = palette.onSurfaceVariant, fontSize = 15.sp, lineHeight = 22.sp)
                    }
                }
                Spacer(Modifier.height(12.dp))
                GradeLadder(grade) { g ->
                    if (g != grade) {
                        grade = g; SeismicAlertThreshold.choose(ctx, g)
                        haptics?.play(HapticEngine.Event.SELECT)
                    }
                }
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("提醒較多", color = palette.onSurfaceVariant, fontSize = 14.sp)
                    Text("只提醒強震", color = palette.onSurfaceVariant, fontSize = 14.sp)
                }
            }

            Spacer(Modifier.height(16.dp))
            Column(Modifier.iosAppear(4)) {
                IOSV25SettingsGroup {
                    QuakeSwitch(Icons.Rounded.Sensors, IOSColors.orange, "自動監測", "開啟 App 就持續接收速報，會用到網路與電量", auto) {
                        auto = it; pref.edit().putBoolean("auto_start_realtime_on_app_open", it).apply()
                        if (!it) runCatching { ExpTechSeismicService.stop(ctx) }
                    }
                    QuakeLine()
                    QuakeSwitch(Icons.Rounded.CloudQueue, IOSColors.cyan, "雲端推播（備援）",
                        if (!pushReady) "這個版本沒有設定雲端推播" else pushNote.ifBlank { "App 沒開著時，由雲端把速報送到手機" }, push, enabled = pushReady) { on ->
                        push = on; pushNote = if (on) "正在訂閱主題…" else "正在取消訂閱…"
                        SeismicPushRegistration.setEnabled(ctx, on) { result -> pushNote = result; push = SeismicPushRegistration.optedIn(ctx) }
                    }
                }
                Spacer(Modifier.height(16.dp))
                IOSV25SettingsGroup {
                    QuakeSwitch(Icons.Rounded.PhonelinkRing, IOSColors.red, "鎖定畫面時全螢幕顯示", "達到門檻時點亮螢幕", fullScreen) {
                        fullScreen = it; pref.edit().putBoolean("allow_seismic_full_screen", it).apply()
                    }
                    QuakeLine()
                    QuakeSwitch(Icons.Rounded.DoNotDisturbOn, IOSColors.indigo, "勿擾時也響", "以鬧鐘音量播放", critical) {
                        critical = it; SeismicCriticalMode.setEnabled(ctx, it)
                    }
                    QuakeLine()
                    QuakeSwitch(Icons.Rounded.RecordVoiceOver, IOSColors.green, "速報語音播報", "念出你這裡的震度與剩餘秒數", voice) {
                        voice = it; SeismicSpeech.setEnabled(ctx, "eew_voice_enabled", it)
                    }
                    QuakeLine()
                    QuakeSwitch(Icons.Rounded.HelpOutline, IOSColors.gray, "震度未知時也提醒", "沒有你這裡的震度時仍顯示速報", unknown) {
                        unknown = it; pref.edit().putBoolean("eew_notify_unknown_local", it).apply()
                    }
                }
            }
            if (auto && !PermissionGuide.canNotify(ctx)) Text("通知還沒允許，速報目前無法跳出。", color = palette.onSurfaceVariant, fontSize = 14.sp,
                lineHeight = 20.sp, modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp))
            Spacer(Modifier.height(24.dp))
            GlassButton(onClick = ::finish, modifier = Modifier.fillMaxWidth().height(54.dp).iosAppear(5).testTag("first-run-quake-done")) {
                Text("完成，開始使用", fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(24.dp))
        }
        if (finishing) Celebration(onDone)
    }
}

@Composable
private fun QuakeLine() {
    val light = MaterialTheme.colorScheme.background.red > .5f
    Box(Modifier.padding(start = 57.dp).fillMaxWidth().height(.5.dp).background(if (light) ThinnDesignTokens.separatorLight else ThinnDesignTokens.separatorDark))
}

/** A row with a physical icon tile: the tile flips like a coin as the switch turns on. */
@Composable
private fun QuakeSwitch(icon: ImageVector, color: Color, title: String, detail: String, on: Boolean, enabled: Boolean = true, change: (Boolean) -> Unit) {
    val palette = MaterialTheme.colorScheme
    val reduce = rememberAppleReduceMotion()
    val turn by animateFloatAsState(if (on || reduce) 1f else 0f, spring(.5f, 260f), label = "開關翻面")
    val tile by animateColorAsState(if (on) color else palette.onSurfaceVariant.copy(alpha = .55f), tween(260), label = "開關顏色")
    Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 11.dp, bottom = 11.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.graphicsLayer { rotationY = (1f - turn) * 180f; cameraDistance = 14f * density; val s = 1f - .12f * sin(turn.coerceIn(0f, 1f) * PI).toFloat(); scaleX = s; scaleY = s }) {
            // Seen from behind the picture would be mirrored; turn it back.
            Box(Modifier.graphicsLayer { rotationY = if (turn < .5f) 180f else 0f }) { IOSIconTile(icon, tile, size = 31.dp) }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f).padding(end = 10.dp)) {
            Text(title, color = palette.onSurface, fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium)
            Text(detail, color = palette.onSurfaceVariant, fontSize = 14.sp, lineHeight = 19.sp)
        }
        GlassSwitch(checked = on, onCheckedChange = { if (enabled) change(it) }, enabled = enabled, modifier = Modifier.semantics { contentDescription = trd(title) })
    }
}

/** Nine steps that grow like stairs, coloured by intensity; the ones that will alert you are lit. */
@Composable
private fun GradeLadder(grade: String, onPick: (String) -> Unit) {
    val palette = MaterialTheme.colorScheme
    val chosen = SeismicAlertThreshold.grades.indexOf(grade)
    Row(Modifier.fillMaxWidth().height(96.dp), horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.Bottom) {
        SeismicAlertThreshold.grades.forEachIndexed { i, g ->
            val fill = SeismicIntensityColors.color(g)
            val lit by animateFloatAsState(if (i >= chosen) 1f else .2f, spring(.9f, 300f - 18f * i), label = "亮起")
            val rise by animateFloatAsState(if (i == chosen) 1f else 0f, spring(.45f, 520f), label = "選取")
            Column(Modifier.weight(1f).fillMaxHeight().clickable(remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, null, role = Role.RadioButton) { onPick(g) }
                .semantics(mergeDescendants = true) { contentDescription = trd("${SeismicDisplayFormat.symbol(g)} 級以上"); selected = i == chosen },
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
                Box(Modifier.fillMaxWidth().height((44f + i * 4.6f).dp).graphicsLayer {
                    translationY = -10.dp.toPx() * rise; val s = 1f + .08f * rise; scaleX = s; scaleY = s
                }.clip(RoundedCornerShape(11.dp)).background(fill.copy(alpha = lit))
                    .border((2f * rise).dp, if (rise > .02f) palette.onSurface else Color.Transparent, RoundedCornerShape(11.dp)), contentAlignment = Alignment.Center) {
                    Text(SeismicDisplayFormat.symbol(g), fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                        color = if (lit > .6f) seismicInkOn(fill) else palette.onSurface)
                }
            }
        }
    }
}

/** The moments of the picture's loop, as shares of it. */
internal object QuakeStory {
    const val LOOP_MS = 5200
    const val ALERT_AT = .30f
    const val STRONG_AT = .56f
    /** Radius (share of the way from the source to you) of the fast and the strong wave. */
    fun fast(t: Float) = t / .24f
    fun strong(t: Float) = t / STRONG_AT
    /** How much the ground under you moves: starts as the strong wave arrives and dies away. */
    fun shake(t: Float): Float { val d = t - STRONG_AT; return if (d < 0f) 0f else exp(-d * 9f) * (1f - exp(-d * 60f)) }
}

/** The picture: the ground as a sheet of points, the quick wave and the strong one crossing it, you, and the alert that comes between them. */
@Composable
private fun QuakeScene(grade: String, listening: Boolean, modifier: Modifier) {
    val reduce = rememberAppleReduceMotion()
    val t = if (reduce) remember { mutableFloatStateOf(.44f) } else rememberInfiniteTransition(label = "地震情境")
        .animateFloat(0f, 1f, infiniteRepeatable(tween(QuakeStory.LOOP_MS, easing = LinearEasing)), label = "地震時間")
    val fill by animateColorAsState(SeismicIntensityColors.color(grade), tween(420), label = "震度顏色")
    val power by animateFloatAsState(QuakeGrades.power(grade), spring(.8f, 160f), label = "震度強度")
    val on by animateFloatAsState(if (listening) 1f else 0f, spring(.7f, 260f), label = "監測")
    val context = LocalContext.current.applicationContext
    val dark = MaterialTheme.colorScheme.background.luminance() < .5f
    val art = remember { SceneArt(context, "quake") }
    val began = remember { android.os.SystemClock.uptimeMillis() }
    BoxWithConstraints(modifier.clip(RoundedCornerShape(30.dp)).semantics { contentDescription = trd("示意動畫：速報先跳出，強烈搖晃後到") }) {
        Canvas(Modifier.matchParentSize()) {
            val now = t.value; val shown = (now / .03f).coerceIn(0f, 1f) * ((1f - now) / .10f).coerceIn(0f, 1f)
            art.draw(this, (android.os.SystemClock.uptimeMillis() - began) / 1000f, if (dark) 1f else 0f) { out ->
                out.set("fast", QuakeStory.fast(now)); out.set("strong", QuakeStory.strong(now)); out.set("power", power); out.set("shown", shown)
                out.set("tint", fill.red, fill.green, fill.blue)
            }
        }
        // You: a point on the same ground, raised and shaken by the wave as it comes through.
        val x = maxWidth * .76f; val y = maxHeight * .60f
        Canvas(Modifier.offset(x - 40.dp, y - 40.dp).size(80.dp).graphicsLayer {
            val s = QuakeStory.shake(t.value) * (.18f + .82f * power)
            translationX = s * 11.dp.toPx() * sin(t.value * 260f); translationY = -s * 12.dp.toPx()
        }) {
            val now = t.value; val ring = ((now * 3f) % 1f); val blue = Color(0xFF0A84FF); val c = center
            drawCircle(blue.copy(alpha = .28f * (1f - ring)), 11.dp.toPx() + 22.dp.toPx() * ring, c)
            drawCircle(Color.Black.copy(alpha = .10f), 13.5.dp.toPx(), c.copy(y = c.y + 2.dp.toPx())); drawCircle(Color.Black.copy(alpha = .08f), 15.dp.toPx(), c.copy(y = c.y + 3.dp.toPx()))
            drawCircle(Color.White, 12.dp.toPx(), c); drawCircle(Brush.verticalGradient(listOf(Color(0xFF3B9DFF), blue), c.y - 9.dp.toPx(), c.y + 9.dp.toPx()), 8.5.dp.toPx(), c)
        }
        // The alert: springs up before the strong wave, only while the app is listening.
        Row(Modifier.align(Alignment.TopCenter).padding(top = 18.dp).graphicsLayer {
            val u = ((t.value - QuakeStory.ALERT_AT) / .09f).coerceIn(0f, 1f)
            val out = ((t.value - .93f) / .06f).coerceIn(0f, 1f)
            // An under-damped arrival written out, so it is the same on every loop.
            val pop = if (u <= 0f) 0f else 1f - exp(-6f * u) * cos(9f * u)
            val k = pop * (1f - out) * on
            alpha = (u * 3f).coerceIn(0f, 1f) * (1f - out) * on; scaleX = .7f + .3f * k; scaleY = .7f + .3f * k; translationY = (1f - k) * -26.dp.toPx()
        }.shadow(if (dark) 0.dp else 14.dp, RoundedCornerShape(20.dp), ambientColor = Color.Black.copy(alpha = .30f), spotColor = Color.Black.copy(alpha = .30f)).clip(RoundedCornerShape(20.dp)).background(if (dark) Color(0xF22C2C2E) else Color(0xF7FFFFFF)).padding(start = 8.dp, end = 16.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(38.dp).clip(RoundedCornerShape(11.dp)).background(fill), contentAlignment = Alignment.Center) {
                Text(SeismicDisplayFormat.symbol(grade), color = seismicInkOn(fill), fontSize = 19.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.width(10.dp))
            Column {
                Text("地震速報", color = if (dark) Color.White else Color(0xFF1C1C1E), fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold)
                val seconds by remember { derivedStateOf { (((QuakeStory.STRONG_AT - t.value) / (QuakeStory.STRONG_AT - QuakeStory.ALERT_AT)) * 9f).toInt().coerceIn(0, 9) } }
                Text(if (seconds > 0) "$seconds 秒後抵達" else "搖晃中", color = if (dark) Color(0xFFAEAEB2) else Color(0xFF6E6E73), fontSize = 14.sp, lineHeight = 18.sp)
            }
        }
    }
}

@Composable
private fun Celebration(onEnd: () -> Unit) {
    val reduce = rememberAppleReduceMotion()
    val t = remember { Animatable(0f) }
    val check = remember { Animatable(0f) }
    val end by rememberUpdatedState(onEnd)
    LaunchedEffect(Unit) {
        if (!reduce) {
            launch { check.animateTo(1f, spring(.45f, 320f)) }
            t.animateTo(1.15f, tween(1150, easing = LinearEasing))
        }
        end()
    }
    val pieces = remember {
        val r = kotlin.random.Random(261)
        List(70) { floatArrayOf(r.nextFloat() * 2f * PI.toFloat(), 260f + 620f * r.nextFloat(), r.nextFloat() * 360f, 300f + 700f * r.nextFloat(), 4f + 5f * r.nextFloat(), it.toFloat()) }
    }
    val colors = remember { listOf(Color(0xFFFF453A), Color(0xFFFFD60A), Color(0xFF30D158), Color(0xFF0A84FF), Color(0xFFBF5AF2), Color(0xFFFF9F0A)) }
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background.copy(alpha = (t.value * 3f).coerceAtMost(.82f)))
        .clickable(remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, null) {}, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val s = t.value; val c = Offset(size.width / 2f, size.height * .47f)
            pieces.forEach { p ->
                // Thrown out, slowed by the air, pulled down.
                val drag = (1f - exp(-2.6f * s)) / 2.6f
                val at = c + Offset(cos(p[0]) * p[1].dp.toPx() * drag, sin(p[0]) * p[1].dp.toPx() * drag + 420.dp.toPx() * s * s)
                val w = p[4].dp.toPx()
                rotate(p[2] + p[3] * s, at) {
                    drawRoundRect(colors[p[5].toInt() % colors.size].copy(alpha = (2.6f - 2.2f * s).coerceIn(0f, 1f)), at - Offset(w, w * .5f * kotlin.math.abs(cos(p[3] * s * .02f))),
                        Size(w * 2f, w * kotlin.math.abs(cos(p[3] * s * .02f)).coerceAtLeast(.15f)), CornerRadius(1.5.dp.toPx()))
                }
            }
        }
        Box(Modifier.size(96.dp).graphicsLayer { scaleX = check.value; scaleY = check.value; rotationZ = (1f - check.value) * -40f }
            .clip(RoundedCornerShape(999.dp)).background(Brush.verticalGradient(listOf(Color(0xFF5BE584), Color(0xFF28B34E)))), contentAlignment = Alignment.Center) {
            androidx.compose.material3.Icon(Icons.Rounded.Check, null, Modifier.size(56.dp), tint = Color.White)
        }
    }
}

/** Three dots that say how far along the set-up is; the present one stretches. */
@Composable
internal fun SetupDots(step: Int, total: Int, modifier: Modifier = Modifier) {
    val palette = MaterialTheme.colorScheme
    Row(modifier.semantics { contentDescription = trd("第 ${step + 1} 步，共 $total 步") }, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        repeat(total) { i ->
            val on by animateFloatAsState(if (i == step) 1f else 0f, spring(.6f, 380f), label = "進度點")
            Box(Modifier.width((8f + 16f * on).dp).height(8.dp).clip(RoundedCornerShape(99.dp)).background(palette.onSurface.copy(alpha = .18f + .62f * on.coerceIn(0f, 1f))))
        }
    }
}

package io.atmos.weather.widgets.game

import io.atmos.weather.ui.appleFace
import android.content.Context
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import io.atmos.weather.domain.model.WeatherCondition
import io.atmos.weather.domain.model.WeatherSnapshot
import io.atmos.weather.haptics.Fx
import io.atmos.weather.haptics.FxSound
import io.atmos.weather.haptics.HapticEngine
import io.atmos.weather.ui.AppText as Text
import io.atmos.weather.ui.awaitDecorFrame
import io.atmos.weather.ui.rememberAppleReduceMotion
import io.atmos.weather.ui.trd
import io.atmos.weather.widgets.BuddyMood
import io.atmos.weather.widgets.WeatherBuddyArt
import kotlinx.coroutines.delay

/** Fills the blanks of a text after it was translated: 「第 {n} 章」. */
internal fun say(text: String, vararg with: Pair<String, Any>): String { var t = trd(text); for ((k, v) in with) { val at = t.indexOf("{$k}"); if (at < 0) continue; val before = t.substring(0, at).trimEnd(); t = t.replace("{$k}", if (before.isEmpty() || before.last() in ".!?:") v.toString() else within(v.toString())) }; return t }
private val dayWords = listOf("今天", "昨天", "明天", "後天", "現在", "小雨", "中雨", "無雨")
/** 「Today」 is 「today」 in the middle of a sentence; a name keeps its large letter. */
private fun within(v: String): String = if (v.isEmpty() || !v[0].isUpperCase()) v else dayWords.firstOrNull { val w = trd(it); v == w || v.startsWith("$w ") }?.let { v.replaceFirstChar { c -> c.lowercase() } } ?: v

/** Everything the game's pages share: the save (written at every change), the weather outside, sound and touch. */
@Stable internal class House(val ctx: Context, val haptics: HapticEngine?) {
    private var tick by mutableIntStateOf(0)
    private val kept = BuddyGame.load(ctx)
    /** Reading it in a composition makes that part follow every change. */
    val save: BuddySave get() { tick; return kept }
    var mood by mutableStateOf(BuddyMood.now(ctx))
    var snapshot by mutableStateOf<WeatherSnapshot?>(null)
    /** What was just earned, for the banner. */
    var shown by mutableStateOf<Reward?>(null); var shownAt by mutableIntStateOf(0)
    val sky: Sky get() = skyOf(snapshot)
    val night: Boolean get() = snapshot?.isDay == false
    val kind: WeatherBuddyArt.Kind get() = snapshot?.let { WeatherBuddyArt.kind(it.condition, it.isDay) }?.takeIf { it != WeatherBuddyArt.Kind.UNKNOWN } ?: WeatherBuddyArt.Kind.SUN
    val name: String get() = save.name.ifBlank { trd("小穹") }
    /** The one who fights: the traveller by name, or as before the companion. */ val fighter: String get() = save.heroName.ifBlank { name }
    fun <T> change(what: (BuddySave) -> T): T { val at = System.currentTimeMillis(); BuddyGame.advance(kept, at); Happenings.notice(kept, at, sky); if (sky == Sky.RAIN || sky == Sky.STORM) Nurture.rain(kept, at); val r = what(kept); BuddyGame.store(ctx, kept); tick++; return r }
    /** Shows what came in, with its sound; a new level has its own. */
    fun earn(r: Reward?, quiet: Boolean = false) { r ?: return; if (r.empty && r.levels.isEmpty()) return; shown = r; shownAt++; if (r.levels.isNotEmpty()) { play(Fx.LEVEL); feel(HapticEngine.Event.CELEBRATE) } else if (!quiet) { play(Fx.COIN); feel(HapticEngine.Event.SUCCESS) } }
    fun care(c: BuddyMood.Care): String { val t = BuddyMood.care(ctx, c); mood = BuddyMood.now(ctx); return t }
    fun play(fx: Fx, gain: Float = 1f, pitch: Float = 1f) { if (kept.sound) FxSound.play(fx, gain * kept.soundLoud * 1.25f, pitch) }
    /** A syllable of whoever is speaking: each has a voice of their own, higher when glad and lower when sad. */
    fun voice(who: Char, mien: Mien?, at: Int, guest: Int = 0) { if (!kept.sound || at % 4 != 0) return; val mood = when (mien?.key) { "sad", "regret", "tired", "lonely", "wistful", "sleepy", "worried", "sorry" -> .90f; "laugh", "beam", "excited", "giggle", "amazed", "happytears", "cheeky" -> 1.12f; "whisper", "shy" -> 1.04f; else -> 1f }; val sway = 1f + .07f * kotlin.math.sin(at * 1.7f) + .03f * kotlin.math.sin(at * 4.1f); val own = 1f + ((guest * 37) % 11 - 5) * .025f
        when (who) { 'm' -> play(Fx.SAY_MATE, .75f, 1.06f * mood * sway); 'h' -> play(Fx.SAY_SELF, .75f, mood * sway); 'g' -> play(if (guest % 2 == 0) Fx.SAY_LOW else Fx.SAY_HIGH, .75f, own * mood * sway); 'b' -> if (at % 12 == 0) play(Fx.SAY_BEAST, .8f, .9f * sway) } }
    /** What falls and rolls about: coins ring, stones thud, a ball bounces. */
    fun knock(kind: Int, force: Float) { val r = .94f + .12f * kotlin.random.Random.nextFloat(); when (kind) { 0, 3 -> play(Fx.CLINK, .25f + .75f * force, r * (if (kind == 3) 1.25f else 1f)); 2 -> play(Fx.STONE, .3f + .7f * force, r); 9 -> play(Fx.PLOP, .3f + .7f * force, r); else -> play(Fx.BALL, .3f + .7f * force, r) } }
    /** A foot comes down in place [id]. */
    fun step(id: String, wet: Boolean, hard: Float) { val r = .92f + .16f * kotlin.random.Random.nextFloat(); play(if (wet) Fx.STEP_WATER else when (id) { "beach", "ocean", "desert" -> Fx.STEP_SAND; "frost", "aurora" -> Fx.STEP_SNOW; "market", "castle", "space", "station", "ruins", "temple", "onsen", "eye" -> Fx.STEP_STONE; "cabin" -> Fx.STEP_WOOD; else -> Fx.STEP_GRASS }, hard, r) }
    fun feel(e: HapticEngine.Event) { haptics?.play(e) }
    /** The buddy dressed as it is now. */
    fun dress(p: Puppet, armed: Boolean = false) { p.kind = kind; p.look = kept.look; p.worn.clear(); p.worn.putAll(kept.worn); p.weapon = if (armed) Journey.worn(kept, GearSlot.WEAPON)?.kind?.id ?: "stick" else null }
    companion object {
        fun skyOf(s: WeatherSnapshot?): Sky { if (s == null) return Sky.CLEAR; val wind = maxOf(s.windKmh ?: 0.0, (s.windGustKmh ?: 0.0) * .7); return when (s.condition) { WeatherCondition.THUNDERSTORM -> Sky.STORM; WeatherCondition.RAIN, WeatherCondition.FREEZING_RAIN -> Sky.RAIN; WeatherCondition.SNOW, WeatherCondition.SLEET, WeatherCondition.HAIL -> Sky.SNOW; WeatherCondition.FOG -> Sky.FOG; else -> if (wind >= 38) Sky.SAND else if (!s.isDay) Sky.NIGHT else Sky.CLEAR } }
    }
}

/** A frame loop at the display's top rate that rests with the page: [each] gets the seconds since the last frame. Nothing recomposes; what draws reads [frame]. */
@Composable internal fun GameLoop(running: Boolean = true, frame: MutableIntState, each: (Float) -> Unit) {
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current; var awake by remember { mutableStateOf(true) }; val now by rememberUpdatedState(each)
    DisposableEffect(owner) { val o = androidx.lifecycle.LifecycleEventObserver { _, _ -> awake = owner.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED) }; owner.lifecycle.addObserver(o); onDispose { owner.lifecycle.removeObserver(o) } }
    io.atmos.weather.ui.HighRateMotion(running && awake, always = true)
    LaunchedEffect(running, awake) { if (!running || !awake) return@LaunchedEffect; var last = withFrameNanos { it }; while (true) { val t = withFrameNanos { it }; if (!io.atmos.weather.ui.FluidMotion.busy) { now(((t - last) / 1e9f).coerceIn(0f, .05f)); frame.intValue++ }; last = t } }
}
/** A place painted off the main thread for this size; null until it is ready. */
@Composable internal fun rememberPlace(id: String, night: Boolean, sky: Sky, width: Int, height: Int): android.graphics.Bitmap? {
    var b by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    LaunchedEffect(id, night, sky, width, height) { if (width > 0 && height > 0) b = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { runCatching { Scenes.still(id, width.coerceAtMost(1600), (height * (width.coerceAtMost(1600) / width.toFloat())).toInt().coerceAtLeast(1), night, sky) }.getOrNull() } }
    return b
}
internal fun DrawScope.pen(p: Pen): Pen = p.on(drawContext.canvas.nativeCanvas)

// -------------------------------------------------------------------- small pieces shared by the pages

internal val GameInk = Color(0xFF1C2140)
@Composable internal fun gameDark() = MaterialTheme.colorScheme.background.red < .5f

@Composable internal fun Pressable(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, label: String? = null, content: @Composable BoxScope.() -> Unit) {
    val source = remember { MutableInteractionSource() }; val down by source.collectIsPressedAsState(); val k by animateFloatAsState(if (down) .93f else 1f, spring(.45f, 700f), label = "press")
    Box(Modifier.graphicsLayer { scaleX = k; scaleY = k; alpha = if (enabled) 1f else .45f }.then(modifier).clickable(source, io.atmos.weather.ui.PressOrigin, enabled, role = Role.Button, onClick = onClick).then(if (label != null) Modifier.semantics { contentDescription = trd(label) } else Modifier), contentAlignment = Alignment.Center, content = content)
}
/** A coin, a ticket, a shard: picture and number. */
@Composable internal fun Purse(icon: @Composable () -> Unit, n: Int, modifier: Modifier = Modifier, dark: Boolean = false) = Row(modifier.clip(CircleShape).background(if (dark) Color.White.copy(alpha = .12f) else Color.White.copy(alpha = .72f)).padding(start = 5.dp, end = 11.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) { icon(); Spacer(Modifier.width(5.dp)); val shownN by animateFloatAsState(n.toFloat(), tween(500), label = "purse"); Text(shownN.toInt().toString(), color = if (dark) Color.White else GameInk, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1) }
@Composable internal fun CoinIcon(size: Dp = 22.dp) { val p = remember { Pen() }; Canvas(Modifier.size(size)) { Sparks.coin(pen(p), this.size.width / 2, this.size.height / 2, this.size.minDimension * .47f, 0f) } }
@Composable internal fun TicketIcon(size: Dp = 22.dp) { val p = remember { Pen() }; Canvas(Modifier.size(size)) { with(pen(p)) { val s = this@Canvas.size.width / 24f; with(12 * s, 12 * s, -14f) { rect(-10 * s, -6.4f * s, 10 * s, 6.4f * s, Pen.slant(-10 * s, -6 * s, 10 * s, 6 * s, 0xFFFF9FC2.toInt(), 0xFFB06AF0.toInt()), 2.4f * s); star(-2 * s, .2f * s, 4.2f * s, -1); for (i in -2..2) dot(6 * s, i * 2.5f * s, .7f * s, 0xB3FFFFFF.toInt()) } } } }
@Composable internal fun ShardIcon(size: Dp = 22.dp) { val p = remember { Pen() }; Canvas(Modifier.size(size)) { with(pen(p)) { val s = this@Canvas.size.width / 24f; shape(Pen.slant(4 * s, 3 * s, 20 * s, 21 * s, 0xFFCFF3FF.toInt(), 0xFF7C8CFF.toInt())) { moveTo(12 * s, 2.4f * s); lineTo(19 * s, 9 * s); lineTo(14 * s, 21.6f * s); lineTo(6 * s, 14 * s); close() }; stroke(0xB3FFFFFF.toInt(), .9f * s) { moveTo(12 * s, 2.4f * s); lineTo(11 * s, 13 * s); lineTo(6 * s, 14 * s); moveTo(11 * s, 13 * s); lineTo(14 * s, 21.6f * s); moveTo(11 * s, 13 * s); lineTo(19 * s, 9 * s) } } } }

@Composable internal fun Card(modifier: Modifier = Modifier, padding: Dp = 16.dp, content: @Composable ColumnScope.() -> Unit) = Column(modifier.clip(RoundedCornerShape(24.dp)).background(MaterialTheme.colorScheme.surface).padding(padding), content = content)
@Composable internal fun Head(t: String, modifier: Modifier = Modifier) = Text(t, modifier, color = MaterialTheme.colorScheme.onSurface, fontSize = 19.sp, fontWeight = FontWeight.Bold)
@Composable internal fun Body(t: String, modifier: Modifier = Modifier, size: Int = 15, align: TextAlign? = null) = Text(t, modifier, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = size.sp, lineHeight = (size * 1.45f).sp, textAlign = align)
@Composable internal fun Act(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, colors: List<Color> = listOf(Color(0xFF6A7BFF), Color(0xFF9A5CF0))) = Pressable(onClick, modifier.heightIn(min = 48.dp).appleFace(if (enabled) androidx.compose.ui.graphics.lerp(colors.first(), colors.last(), .5f) else Color(0xFF8E93A6), true, shadow = enabled).background(Brush.horizontalGradient(if (enabled) colors else listOf(Color(0xFF8E93A6), Color(0xFF8E93A6)))).drawBehind { drawRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = .16f), Color.Transparent), endY = size.height * .6f)); val w = 1.5.dp.toPx(); drawRoundRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = .46f), Color.White.copy(alpha = .2f))), Offset(w / 2, w / 2), Size(size.width - w, size.height - w), androidx.compose.ui.geometry.CornerRadius(size.height / 2), style = androidx.compose.ui.graphics.drawscope.Stroke(w)) }.padding(horizontal = 20.dp, vertical = 11.dp), enabled) { Text(label, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center) }
@Composable internal fun Bar(k: Float, colors: List<Color>, modifier: Modifier = Modifier, high: Dp = 10.dp) { val v by animateFloatAsState(k.coerceIn(0f, 1f), spring(.8f, 180f), label = "bar"); val track = MaterialTheme.colorScheme.onSurface.copy(alpha = .10f); Canvas(modifier.height(high)) { val r = androidx.compose.ui.geometry.CornerRadius(size.height / 2); drawRoundRect(track, cornerRadius = r); if (v > .005f) { drawRoundRect(Brush.horizontalGradient(colors), size = Size((size.width * v).coerceAtLeast(size.height), size.height), cornerRadius = r); drawRoundRect(Color.White.copy(alpha = .35f), Offset(size.height * .3f, size.height * .16f), Size((size.width * v - size.height * .6f).coerceAtLeast(0f), size.height * .26f), r) } } }

/** A picture and what changes it: side by side where there is room beside it (tablets, a phone held sideways), one above the other elsewhere. The picture stays in sight while the rest scrolls. */
@Composable internal fun ColumnScope.Studio(share: Float, picture: @Composable (Modifier) -> Unit, above: @Composable () -> Unit = {}, panel: @Composable ColumnScope.() -> Unit) = BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
    val side = maxWidth > 560.dp && maxWidth > maxHeight * 1.05f; val high = minOf(maxHeight * share, maxHeight - 386.dp).coerceAtLeast(150.dp)
    if (side) Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(18.dp)) { picture(Modifier.weight(1f).fillMaxHeight()); Column(Modifier.weight(1f).fillMaxHeight(), Arrangement.spacedBy(12.dp)) { above(); panel() } }
    else Column(Modifier.fillMaxSize(), Arrangement.spacedBy(12.dp)) { above(); picture(Modifier.fillMaxWidth().height(high)); panel() }
}

/** A page of the game: title, purse, and what it holds in a readable column. It opens out of what was tapped and goes back into it. */
@Composable internal fun GamePage(house: House, title: String, onClose: () -> Unit, purse: Boolean = true, scroll: Boolean = true, widest: androidx.compose.ui.unit.Dp = 760.dp, content: @Composable ColumnScope.() -> Unit) {
    io.atmos.weather.ui.ThinnDialog(onClose, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false), adaptiveContentWidth = null) {
        val p = MaterialTheme.colorScheme; io.atmos.weather.ui.AppSystemBars(p.background.red < .5f)
        Box(Modifier.fillMaxSize().background(p.background)) {
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
                io.atmos.weather.ui.IOSSettingsHeader(title, onClose)
                if (purse) Row(Modifier.padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { val s = house.save; val c = Modifier.border(1.dp, p.onSurface.copy(alpha = .07f), CircleShape); Purse({ CoinIcon() }, s.coins, c, gameDark()); Purse({ TicketIcon() }, s.tickets, c, gameDark()); Purse({ ShardIcon() }, s.shards, c, gameDark()) }
                Column(Modifier.weight(1f).widthIn(max = widest).fillMaxWidth().then(if (scroll) Modifier.verticalScroll(rememberScrollState()) else Modifier).padding(horizontal = 16.dp).padding(top = 4.dp, bottom = 28.dp), Arrangement.spacedBy(12.dp), content = content)
            }
            RewardBanner(house, Modifier.align(Alignment.TopCenter))
        }
    }
}

/** What was just earned, dropping in at the top; new levels and what they brought get a card of their own. */
@Composable internal fun RewardBanner(house: House, modifier: Modifier) {
    val r = house.shown ?: return; val at = house.shownAt; val k = remember { Animatable(0f) }; val reduce = rememberAppleReduceMotion(); val big = r.levels.isNotEmpty() || r.items.isNotEmpty()
    LaunchedEffect(at) { k.snapTo(0f); k.animateTo(1f, if (reduce) tween(0) else spring(.6f, 380f)); delay(if (big) 3200 else 1700); k.animateTo(0f, tween(if (reduce) 0 else 260)); if (house.shownAt == at) house.shown = null }
    Column(modifier.statusBarsPadding().padding(top = 58.dp, start = 16.dp, end = 16.dp).graphicsLayer { alpha = k.value.coerceIn(0f, 1f); translationY = (1f - k.value) * -60.dp.toPx(); scaleX = .9f + .1f * k.value; scaleY = scaleX }.clip(RoundedCornerShape(26.dp)).background(Brush.horizontalGradient(if (big) listOf(Color(0xFFFFB938), Color(0xFFFF6FA6), Color(0xFF9A6CFF)) else listOf(Color(0xF23A3F73), Color(0xF22B2F5A)))).padding(horizontal = 18.dp, vertical = 11.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
        if (r.levels.isNotEmpty()) { Text(say("升到 Lv.{n}！", "n" to r.levels.last()), color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Black); val skill = Skill.entries.firstOrNull { it.level in r.levels }; if (skill != null) Text(say("學會新技能：{name}", "name" to trd(skill.label)), color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }
        r.items.forEach { Text(say("得到造型：{name}", "name" to trd(it.name)), color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) { @Composable fun one(icon: @Composable () -> Unit, n: Int) { if (n > 0) Row(verticalAlignment = Alignment.CenterVertically) { icon(); Text(" +$n", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold) } }
            one({ CoinIcon(20.dp) }, r.coins); one({ TicketIcon(20.dp) }, r.tickets); one({ ShardIcon(20.dp) }, r.shards); one({ Icon(Icons.Rounded.VolunteerActivism, null, Modifier.size(19.dp), tint = Color(0xFFFFA3C0)) }, r.hearts); one({ Icon(Icons.Rounded.CardGiftcard, null, Modifier.size(18.dp), tint = Color(0xFFFFD98A)) }, r.tokens); if (r.xp > 0) Text("EXP +${r.xp}", color = Color(0xFFCFE0FF), fontSize = 15.sp, fontWeight = FontWeight.Bold) }
    }
}

/** A ring that fills: hunger, cleanliness, mood… */
@Composable internal fun NeedRing(label: String, icon: ImageVector, v: Float, color: Color, modifier: Modifier) { val k by animateFloatAsState((v / 100f).coerceIn(0f, 1f), spring(.8f, 120f), label = label); val track = MaterialTheme.colorScheme.onSurface.copy(alpha = .10f); val low = v < 25f
    Column(modifier.semantics(mergeDescendants = true) { contentDescription = trd(label) + " ${v.toInt()}" }, horizontalAlignment = Alignment.CenterHorizontally) { Box(Modifier.size(44.dp).drawBehind { val w = 4.5.dp.toPx(); val o = Offset(w / 2, w / 2); val s = Size(size.width - w, size.height - w); drawArc(track, 0f, 360f, false, o, s, style = Stroke(w)); drawArc(if (low) Color(0xFFFF453A) else color, -90f, 360f * k, false, o, s, style = Stroke(w, cap = StrokeCap.Round)) }, contentAlignment = Alignment.Center) { Icon(icon, null, Modifier.size(20.dp), tint = if (low) Color(0xFFFF453A) else color) }; Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp, maxLines = 1, modifier = Modifier.padding(top = 3.dp)) } }

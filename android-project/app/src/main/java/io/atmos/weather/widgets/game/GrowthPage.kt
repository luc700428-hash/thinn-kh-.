package io.atmos.weather.widgets.game

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.atmos.weather.haptics.Fx
import io.atmos.weather.haptics.HapticEngine
import io.atmos.weather.ui.AppText as Text
import io.atmos.weather.ui.trd
import io.atmos.weather.widgets.BuddyFace
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.delay

private fun iconOf(v: Virtue): ImageVector = when (v) { Virtue.BRAVE -> Icons.Rounded.LocalFireDepartment; Virtue.CLEVER -> Icons.Rounded.Lightbulb; Virtue.NIMBLE -> Icons.Rounded.DirectionsRun; Virtue.GENTLE -> Icons.Rounded.Favorite; Virtue.STEADY -> Icons.Rounded.Landscape }
private fun iconOf(l: Lesson): ImageVector = when (l.id) { "book" -> Icons.Rounded.MenuBook; "run" -> Icons.Rounded.DirectionsRun; "moves" -> Icons.Rounded.SportsMartialArts; "water" -> Icons.Rounded.LocalFlorist; "clouds" -> Icons.Rounded.Cloud; "draw" -> Icons.Rounded.Palette; "climb" -> Icons.Rounded.Terrain; "rain" -> Icons.Rounded.WaterDrop; "map" -> Icons.Rounded.Map; "cook" -> Icons.Rounded.SoupKitchen; "star" -> Icons.Rounded.AutoAwesome; "swim" -> Icons.Rounded.Pool; "camp" -> Icons.Rounded.Cabin; "still" -> Icons.Rounded.SelfImprovement; "teach" -> Icons.Rounded.School; else -> Icons.Rounded.AccessibilityNew }
private fun hour() = java.time.LocalTime.now().hour

/** 養成: how big it is, what it is like, what the two of you do today, and the diary of how it came about. */
@Composable internal fun GrowthPage(house: House, onClose: () -> Unit) = GamePage(house, "養成", onClose, purse = false) {
    val s = house.save; val me = remember { Puppet() }; val age = Growth.stage(s); val nature = Growth.nature(s); val p = MaterialTheme.colorScheme; var tale by remember { mutableStateOf<Learned?>(null) }; var part by rememberSaveable { mutableIntStateOf(Growth.part(hour()).let { now -> (0..now).lastOrNull { Growth.open(s, it, hour()) } ?: now }) }
    LaunchedEffect(tale) { if (tale != null) { delay(6200); tale = null } }
    Box(Modifier.fillMaxWidth().height(268.dp).clip(RoundedCornerShape(30.dp))) { Portrait(house, me, Modifier.matchParentSize())
        Row(Modifier.align(Alignment.TopStart).padding(12.dp).clip(CircleShape).background(Color(0xB3101532)).padding(horizontal = 14.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Rounded.Spa, null, Modifier.size(18.dp), tint = Color(0xFF9BE8B8)); Text(say("{word}期", "word" to trd(age.label)), Modifier.padding(start = 6.dp), color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold) }
        tale?.let { t -> key(t) { val k = remember { Animatable(0f) }; LaunchedEffect(Unit) { k.animateTo(1f, spring(.62f, 260f)) }; Column(Modifier.align(Alignment.BottomCenter).padding(12.dp).graphicsLayer { translationY = (1f - k.value) * 60f; alpha = k.value.coerceIn(0f, 1f) }.clip(RoundedCornerShape(22.dp)).background(Color(0xD9101532)).padding(horizontal = 16.dp, vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) { Text(say(t.lesson.tale, "name" to house.name), color = Color.White, fontSize = 16.sp, lineHeight = 23.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { t.points.forEach { (v, n) -> Row(Modifier.clip(CircleShape).background(Color(v.color)).padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) { Icon(iconOf(v), null, Modifier.size(16.dp), tint = Color.White); Text(trd(v.label) + " +$n", Modifier.padding(start = 4.dp), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold) } } }; if (t.suited) Text("今天的天氣正適合", color = Color(0xFFFFE08A), fontSize = 14.sp) } } } }
    // The six sides of raising it.
    var side by rememberSaveable { mutableIntStateOf(0) }; val at = rememberNow(); val news = listOf(Growth.waiting(s, hour()), if (Nurture.wishReady(s)) 1 else 0, s.nurture.plots.count { it.seed != null && Nurture.grown(s, it, at) >= 1f }, if (s.nurture.dream != null && Nurture.dreamLeft(s, at) == 0L) 1 else 0, Talent.entries.count { Nurture.can(s, it) }, 0)
    Row(Modifier.fillMaxWidth().horizontalScroll(androidx.compose.foundation.rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) { listOf("計畫", "心願", "花園", "夢境", "天賦", "日記").forEachIndexed { i, n -> Box(Modifier.testTag("growth-side-$i")) { Pill(n, side == i) { side = i; house.play(Fx.TAP) }; if (news[i] > 0) Box(Modifier.align(Alignment.TopEnd).size(11.dp).clip(CircleShape).background(Color(0xFFFF3B30))) } } }
    val next = Age.entries.getOrNull(age.ordinal + 1); if (side == 0) Column(verticalArrangement = Arrangement.spacedBy(6.dp)) { Row(Modifier.fillMaxWidth()) { Text(say("{word}期", "word" to trd(age.label)), Modifier.weight(1f), color = p.onSurface, fontSize = 15.sp, fontWeight = FontWeight.Bold); Text(if (next == null) trd("已經長成傳說了") else say("到 Lv.{n} 會長成{word}期", "n" to next.from, "word" to trd(next.label)), color = p.onSurfaceVariant, fontSize = 14.sp) }; Bar(if (next == null) 1f else (s.level - age.from + BuddyGame.progress(s.xp)) / (next.from - age.from), listOf(Color(0xFF7EE0B0), Color(0xFF2FA88A)), Modifier.fillMaxWidth()) }

    if (side == 1) { WishCard(house); Card { Row(verticalAlignment = Alignment.CenterVertically) { Body("每天一個心願。完成了，牠會多給你一點心。", Modifier.weight(1f)); Hearts(s.nurture.hearts) } } }
    if (side == 2) Garden(house); if (side == 3) Dreams(house); if (side == 4) TalentTree(house) { iconOf(it) }
    if (side == 0) Card { Head("今天的計畫"); Body("早上、下午、晚上各做一件事。做得多的，會變成牠的個性。", size = 14); Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) { Growth.parts.forEachIndexed { i, n -> val on = i == part; val did = Growth.done(s, i); Pressable({ part = i; house.play(Fx.TAP) }, Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).background(if (on) Color(0xFF2FA88A) else p.onSurface.copy(alpha = .07f)).padding(vertical = 10.dp).testTag("part-of-day-$i")) { Column(horizontalAlignment = Alignment.CenterHorizontally) { Icon(if (did != null) Icons.Rounded.CheckCircle else when (i) { 0 -> Icons.Rounded.WbTwilight; 1 -> Icons.Rounded.WbSunny; else -> Icons.Rounded.Bedtime }, null, Modifier.size(24.dp), tint = if (on) Color.White else if (did != null) Color(0xFF2FA88A) else p.onSurface); Text(n, Modifier.padding(top = 3.dp), color = if (on) Color.White else p.onSurface, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) } } } }
        Spacer(Modifier.height(12.dp)); val did = Growth.done(s, part); val open = Growth.open(s, part, hour())
        if (did != null) Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color(0xFF2FA88A).copy(alpha = .14f)).padding(14.dp), verticalAlignment = Alignment.CenterVertically) { Icon(iconOf(did), null, Modifier.size(26.dp), tint = Color(0xFF2FA88A)); Column(Modifier.padding(start = 12.dp)) { Text(did.label, color = p.onSurface, fontSize = 16.sp, fontWeight = FontWeight.Bold); Body("完成了，明天再來。", size = 14) } }
        else { if (!open) Body(if (part == 1) "下午才開始，先過好早上吧。" else "天黑了再來。", Modifier.padding(bottom = 8.dp), 14); Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { Growth.offers(s, part).chunked(2).forEach { row -> Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(10.dp)) { row.forEach { l -> val good = house.sky in l.skies; Pressable({ val got = house.change { Growth.learn(it, part, l, house.sky, hour()) }; if (got != null) { tale = got; me.play(l.act); me.wearFace(BuddyFace.HAPPY); house.care(io.atmos.weather.widgets.BuddyMood.Care.PLAY); house.play(Fx.SUCCESS); house.feel(HapticEngine.Event.SUCCESS); if (got.reward.levels.isNotEmpty()) house.earn(got.reward) } }, Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(20.dp)).background(p.onSurface.copy(alpha = .05f)).then(if (good) Modifier.border(1.5.dp, Color(0xFFFFC24A), RoundedCornerShape(20.dp)) else Modifier).padding(12.dp).testTag("lesson-${l.id}"), open) { Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) { Icon(iconOf(l), null, Modifier.size(28.dp), tint = Color(l.gives.maxBy { it.value }.key.color)); Text(l.label, color = p.onSurface, fontSize = 16.sp, lineHeight = 21.sp, fontWeight = FontWeight.Bold); Row { repeat(5) { i -> Box(Modifier.padding(end = 4.dp).size(8.dp).clip(CircleShape).background(if (i < Growth.mastery(s, l)) Color(l.gives.maxBy { it.value }.key.color) else p.onSurface.copy(alpha = .14f))) } }; Text(l.gives.keys.joinToString(" · ") { trd(it.label) }, color = p.onSurfaceVariant, fontSize = 14.sp); if (good) Text("今天的天氣正適合", color = if (gameDark()) Color(0xFFFFD06A) else Color(0xFFB87400), fontSize = 14.sp, lineHeight = 18.sp) } } } } } } } }

    if (side == 0) Card { Head("個性"); Spacer(Modifier.height(8.dp)); if (nature != null) { Row(verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(46.dp).clip(CircleShape).background(Color(nature.color)), contentAlignment = Alignment.Center) { Icon(iconOf(nature), null, Modifier.size(26.dp), tint = Color.White) }; Column(Modifier.padding(start = 12.dp)) { Text(nature.label, color = p.onSurface, fontSize = 20.sp, fontWeight = FontWeight.Black); Body(nature.nature, size = 15) } } } else Body("還在慢慢認識這個世界。多陪牠做幾件事，就會看出牠的個性。", size = 15)
        Radar(s, Modifier.fillMaxWidth().height(230.dp).padding(top = 8.dp)); Virtue.entries.forEach { v -> val n = s.growth.points[v.ordinal]; val stars = Growth.rank(n); Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) { Icon(iconOf(v), null, Modifier.size(22.dp), tint = Color(v.color)); Column(Modifier.weight(1f).padding(horizontal = 10.dp)) { Text(v.label, color = p.onSurface, fontSize = 15.sp, fontWeight = FontWeight.SemiBold); Text(say("{what} +{n}%", "what" to trd(v.helps), "n" to (Growth.help(s, v) * 100).toInt()), color = p.onSurfaceVariant, fontSize = 14.sp, lineHeight = 18.sp) }; Row { repeat(5) { i -> Icon(if (i < stars) Icons.Rounded.Star else Icons.Rounded.StarBorder, null, Modifier.size(18.dp), tint = if (i < stars) Color(0xFFFFB82E) else p.onSurface.copy(alpha = .25f)) } } } }
        Body("養成的特質會直接變成冒險裡的能力。", Modifier.padding(top = 6.dp), 14) }

    if (side == 5) Card { Head("成長日記"); Spacer(Modifier.height(6.dp)); val pages = s.growth.diary.asReversed(); if (pages.isEmpty()) Body("第一頁還是空白的。", size = 15); pages.take(40).forEach { d -> val t = Growth.tell(d, house.name); if (t.isNotEmpty()) Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) { Text(say("第 {n} 天", "n" to d.day), Modifier.widthIn(min = 72.dp).padding(end = 10.dp), color = Color(0xFF2FA88A), fontSize = 14.sp, lineHeight = 21.sp, fontWeight = FontWeight.Bold); Text(t, Modifier.weight(1f), color = p.onSurface, fontSize = 15.sp, lineHeight = 21.sp) } } }
}

/** The five virtues against each other. */
@Composable private fun Radar(s: BuddySave, modifier: Modifier) { val p = MaterialTheme.colorScheme; val grow = remember { Animatable(0f) }; LaunchedEffect(Unit) { grow.animateTo(1f, spring(.7f, 90f)) }; val most = maxOf(60, s.growth.points.max()); val at = s.growth.points.map { v -> val k by animateFloatAsState(.08f + .92f * v / most, spring(.7f, 120f), label = "virtue"); k }
    BoxWithConstraints(modifier) { val r = minOf(maxWidth, maxHeight) / 2 - 34.dp; Canvas(Modifier.matchParentSize()) { val c = Offset(size.width / 2, size.height / 2 + 6.dp.toPx()); val big = r.toPx(); fun point(i: Int, k: Float): Offset { val a = -PI / 2 + i * 2 * PI / 5; return Offset(c.x + (cos(a) * big * k).toFloat(), c.y + (sin(a) * big * k).toFloat()) }; fun web(k: (Int) -> Float) = Path().apply { for (i in 0..4) point(i, k(i)).let { if (i == 0) moveTo(it.x, it.y) else lineTo(it.x, it.y) }; close() }
            for (q in 1..4) drawPath(web { q / 4f }, p.onSurface.copy(alpha = .10f), style = Stroke(1.dp.toPx())); for (i in 0..4) drawLine(p.onSurface.copy(alpha = .10f), c, point(i, 1f), 1.dp.toPx()); val shape = web { at[it] * grow.value }; drawPath(shape, Brush.radialGradient(listOf(Color(0x992FA88A), Color(0x667AA8FF)), c, big)); drawPath(shape, Color(0xFF2FA88A), style = Stroke(2.5.dp.toPx())); for (i in 0..4) drawCircle(Color(Virtue.entries[i].color), 5.dp.toPx(), point(i, at[i] * grow.value)) }
        for (i in 0..4) { val a = -PI / 2 + i * 2 * PI / 5; Text(Virtue.entries[i].label, Modifier.align(Alignment.Center).offset((r + 26.dp) * cos(a).toFloat(), (r + 18.dp) * sin(a).toFloat() + 6.dp), color = p.onSurface, fontSize = 14.sp, fontWeight = FontWeight.SemiBold) } } }

/** On the home page: what part of today is still free, and what it is like. */
@Composable internal fun GrowthCard(house: House, go: () -> Unit) { val s = house.save; val n = Growth.waiting(s, hour()); val nature = Growth.nature(s); val p = MaterialTheme.colorScheme
    Pressable(go, Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(Brush.horizontalGradient(listOf(Color(0xFF1F8F78), Color(0xFF55B98C)))).padding(horizontal = 18.dp, vertical = 15.dp).testTag("growth-card"), label = "養成") { Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(46.dp).clip(CircleShape).background(Color.White.copy(alpha = .22f)), contentAlignment = Alignment.Center) { Icon(nature?.let { iconOf(it) } ?: Icons.Rounded.Spa, null, Modifier.size(27.dp), tint = Color.White) }
        Column(Modifier.weight(1f).padding(horizontal = 14.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) { Text(say("{word}期", "word" to trd(Growth.stage(s).label)) + (nature?.let { " · " + trd(it.label) } ?: ""), color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Black); Text(if (n > 0) trd("今天想帶牠做什麼？") else trd("今天的計畫完成了"), color = Color.White.copy(alpha = .92f), fontSize = 15.sp, lineHeight = 20.sp) }
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) { (0..2).forEach { i -> Box(Modifier.size(11.dp).clip(CircleShape).background(if (Growth.done(s, i) != null) Color(0xFFFFE08A) else Color.White.copy(alpha = .32f))) } }; Icon(Icons.Rounded.ChevronRight, null, Modifier.padding(start = 6.dp).size(24.dp), tint = Color.White) } } }

/** It has grown: light, a turn, and what it is now. */
@Composable internal fun GrewPage(house: House, age: Age, onClose: () -> Unit) = GamePage(house, "長大了", onClose, purse = false) { val me = remember { Puppet() }; val k = remember { Animatable(.72f) }; val rays = rememberInfiniteTransition(label = "rays"); val turn by rays.animateFloat(0f, 360f, infiniteRepeatable(tween(24_000, easing = LinearEasing)), label = "turn")
    LaunchedEffect(Unit) { house.play(Fx.REVEAL_SSR); house.feel(HapticEngine.Event.CELEBRATE); me.play(Act.SPIN); k.animateTo(1f, spring(.45f, 120f)); while (true) { delay(1900); me.play(listOf(Act.CHEER, Act.WAVE, Act.LAUGH).random()) } }
    Box(Modifier.fillMaxWidth().height(360.dp), contentAlignment = Alignment.Center) { Canvas(Modifier.matchParentSize().graphicsLayer { rotationZ = turn }) { val r = size.maxDimension; for (i in 0 until 12) drawArc(Brush.radialGradient(listOf(Color(0x66FFE08A), Color.Transparent), radius = r * .6f), i * 30f, 14f, true, Offset(size.width / 2 - r, size.height / 2 - r), androidx.compose.ui.geometry.Size(r * 2, r * 2)) }
        Portrait(house, me, Modifier.size(300.dp).graphicsLayer { scaleX = k.value; scaleY = k.value }.clip(RoundedCornerShape(44.dp))) }
    Text(say("{name}長大了！", "name" to house.name), Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.onSurface, fontSize = 28.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center); Body(say("從今天起，是{word}期了。", "word" to trd(age.label)), Modifier.fillMaxWidth(), 17, TextAlign.Center); Act("真好", onClose, Modifier.fillMaxWidth().testTag("grew-done")) }

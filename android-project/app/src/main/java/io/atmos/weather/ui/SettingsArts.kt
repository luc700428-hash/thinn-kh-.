package io.atmos.weather.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.atmos.weather.ui.AppText as Text
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * The picture at the top of each settings page. 26.1: all of them are 光點波場 (see [PointField]),
 * one sheet of points acting out what the page is about, with at most one small card over it.
 * They run at the display's top rate while they can be seen, answer a touch with a wave, and hold
 * still under 減少動態效果.
 */
enum class SettingsArtKind { LANGUAGE, THEME, READING, SOUND, ACCESSIBILITY, DOCK, BRIEFINGS, SEISMIC, TONES, LIFESTYLE, REFRESH, HEALTH, FESTIVAL }

/** Fine points for signs and letters, wider ones for landscapes. */
private val fine = 9.dp

@Composable fun SettingsArt(kind: SettingsArtKind, modifier: Modifier = Modifier, fontScale: Float = 1f, fontWeight: Float = 400f,
                            refreshMinutes: Int = io.atmos.weather.data.DataPace.WEATHER, reduceMotion: Boolean = false, reduceTransparency: Boolean = false, dock: String = "right") {
    val m = modifier.semantics { contentDescription = trd("示意動畫") }
    when (kind) {
        SettingsArtKind.LANGUAGE -> LanguageArt(m)
        SettingsArtKind.THEME -> ThemeArt(m)
        SettingsArtKind.READING -> ReadingArt(m, fontScale, fontWeight)
        SettingsArtKind.SOUND -> PointCard("聲音", m, touch = PointInk.rose, still = 2.2f, make = { PointScenes.Music(it, PointInk.rose, PointInk.orange, PointInk.violet) })
        SettingsArtKind.TONES -> TonesArt(m)
        SettingsArtKind.ACCESSIBILITY -> AccessibilityArt(m, reduceMotion, reduceTransparency)
        SettingsArtKind.DOCK -> PointCard(dock, m, tilt = 0f, cell = PointSignCell, still = 2f, make = { PointScenes.Dock(it, dock) })
        SettingsArtKind.BRIEFINGS -> BriefingsArt(m)
        SettingsArtKind.SEISMIC -> SeismicArt(m)
        SettingsArtKind.LIFESTYLE -> LifestyleArt(m)
        SettingsArtKind.REFRESH -> RefreshArt(m, refreshMinutes)
        SettingsArtKind.HEALTH -> { val check = rememberPointMask(Icons.Rounded.Check); PointCard("健康", m, tilt = 0f, cell = PointSignCell, still = 2.4f, touch = PointInk.green, make = { PointScenes.Scan(it, check, PointInk.blue, PointInk.green) }) }
        SettingsArtKind.FESTIVAL -> FestivalArt(m)
    }
}

/** Letters of the world rising one after another, each with its greeting. */
@Composable private fun LanguageArt(modifier: Modifier) {
    val each = 2.4f; val words = remember { listOf("文" to "你好", "A" to "Hello", "あ" to "こんにちは", "한" to "안녕하세요", "ก" to "สวัสดี", "Ñ" to "Hola") }
    val masks = remember { words.map { PointMask.text(it.first) } }
    PointCard("語言", modifier, tilt = 0f, cell = PointSignCell, make = { PointScenes.Signs(it, masks, listOf(PointInk.blue, PointInk.violet, PointInk.rose, PointInk.teal, PointInk.amber, PointInk.orange), each, cu = .34f) }) { clock ->
        val at by remember { derivedStateOf { floor((clock.value - .15f).coerceAtLeast(0f) / each).toInt() % words.size } }
        Greeting(words[at].second, Modifier.align(Alignment.CenterEnd).fillMaxWidth(.46f), ({ (clock.value - .15f).coerceAtLeast(0f) % each }), each)
    }
}
@Composable private fun Greeting(text: String, modifier: Modifier, clock: () -> Float, each: Float) {
    Box(modifier, contentAlignment = Alignment.CenterStart) {
        // The words of another language are never translated.
        androidx.compose.foundation.text.BasicText(text, Modifier.graphicsLayer { val t = clock(); val k = arrive((t - .15f) / .5f); val out = ((t - each + .28f) / .24f).coerceIn(0f, 1f); alpha = ((t - .15f) * 5f).coerceIn(0f, 1f) * (1f - out); translationX = (1f - k) * 22.dp.toPx() },
            style = androidx.compose.ui.text.TextStyle(color = MaterialTheme.colorScheme.onSurface, fontSize = 26.sp, fontWeight = FontWeight.Bold), maxLines = 1)
    }
}

@Composable private fun ThemeArt(modifier: Modifier) {
    val mine = MaterialTheme.colorScheme.primary
    PointCard(mine, modifier, still = 3.4f, touch = mine, make = { PointScenes.Palette(it, listOf(PointInk.green, PointInk.blue, PointInk.amber, PointInk.rose, PointInk.violet, PointInk.sky), mine) })
}

/** 「字」 in points, as large and as heavy as chosen, over a line of real text in the same setting. */
@Composable private fun ReadingArt(modifier: Modifier, scale: Float, weight: Float) {
    val w by animateFloatAsState(weight, spring(.9f, 300f), label = "字重")
    val step = ((w / 100f).roundToInt() * 100).coerceIn(100, 900); val mask = rememberPointMask("字", step); val tall = ((scale.coerceIn(.8f, 1.6f) - .8f) / .8f * 6f).roundToInt()
    PointCard(step * 10 + tall, modifier, tilt = 0f, cell = PointSignCell, touch = PointInk.violet, still = 1.2f, make = { PointScenes.Sign(it, mask, { PointInk.violet }, cu = .28f, tall = .46f + .045f * tall) }) {
        Column(Modifier.align(Alignment.CenterEnd).fillMaxWidth(.50f).padding(end = 18.dp)) {
            val fw = FontWeight(step)
            Text("晴時多雲 26°", color = MaterialTheme.colorScheme.onSurface, fontSize = (20f * scale).sp, lineHeight = (27f * scale).sp, fontWeight = fw)
            Text("午後有陣雨，記得帶傘", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = (14f * scale).sp, lineHeight = (20f * scale).sp, fontWeight = fw)
        }
    }
}

/** A bell struck again and again; the notification drops in on the first stroke. */
@Composable private fun TonesArt(modifier: Modifier) {
    val bell = rememberPointMask(Icons.Rounded.Notifications); val loop = 5.2f
    PointCard("通知音", modifier, tilt = 0f, cell = PointSignCell, touch = PointInk.rose, still = 1.6f, make = { PointScenes.Sign(it, bell, { PointInk.rose }, every = 1.3f, cv = .69f, tall = .48f, beat = .55f, rings = .75f) }) { clock ->
        PointPill("thinn-khì", "大雨特報：請留意午後豪雨", Icons.Rounded.NotificationsActive, PointInk.rose, Modifier.align(Alignment.TopCenter).padding(top = 16.dp).dropIn({ clock.value % loop }, .25f, loop - .5f))
    }
}

/** The waves lie down with 減少動態效果; the card turns solid with 降低透明度. */
@Composable private fun AccessibilityArt(modifier: Modifier, still: Boolean, solid: Boolean) {
    val calm = animateFloatAsState(if (still) 1f else 0f, spring(1f, 90f), label = "平靜"); val body by animateFloatAsState(if (solid) 1f else .82f, spring(.9f, 220f), label = "不透明")
    PointCard("輔助", modifier, make = { PointScenes.Calm(it, PointInk.blue) { calm.value } }) {
        PointPill("26°", "晴時多雲", Icons.Rounded.WbSunny, PointInk.amber, Modifier.align(Alignment.Center), solid = body)
    }
}

/** Three things worth knowing arrive one by one, each with its own sign in the points. */
@Composable private fun BriefingsArt(modifier: Modifier) {
    val each = 2.9f; val inks = listOf(PointInk.blue, PointInk.orange, PointInk.red)
    val masks = listOf(rememberPointMask(Icons.Rounded.Umbrella), rememberPointMask(Icons.Rounded.Thermostat), rememberPointMask(Icons.Rounded.Warning))
    val items = remember { listOf(Triple(Icons.Rounded.Umbrella, "午後雷陣雨", "16:00 起降雨機率 70%"), Triple(Icons.Rounded.Thermostat, "明早 16°", "出門加件外套"), Triple(Icons.Rounded.Warning, "大雨特報", "北部地區請留意")) }
    PointCard("提醒", modifier, tilt = 0f, cell = PointSignCell, make = { PointScenes.Signs(it, masks, inks, each, cv = .69f, tall = .48f) }) { clock -> Turns(clock, items, inks, each) }
}

/** What to wear, what to bring, what to put on. */
@Composable private fun LifestyleArt(modifier: Modifier) {
    val each = 2.5f; val inks = listOf(PointInk.teal, PointInk.blue, PointInk.amber)
    val masks = listOf(rememberPointMask(Icons.Rounded.Checkroom), rememberPointMask(Icons.Rounded.Umbrella), rememberPointMask(Icons.Rounded.WbSunny))
    val items = remember { listOf(Triple<ImageVector, String, String?>(Icons.Rounded.Checkroom, "薄外套", null), Triple(Icons.Rounded.Umbrella, "帶傘", null), Triple(Icons.Rounded.WbSunny, "防曬", null)) }
    PointCard("穿搭", modifier, tilt = 0f, cell = PointSignCell, touch = PointInk.teal, make = { PointScenes.Signs(it, masks, inks, each, cv = .69f, tall = .48f) }) { clock -> Turns(clock, items, inks, each) }
}
/** One card at a time, changing with the signs under it. */
@Composable internal fun BoxScope.Turns(clock: State<Float>, items: List<Triple<ImageVector, String, String?>>, inks: List<Color>, each: Float) {
    val at by remember { derivedStateOf { floor((clock.value - .15f).coerceAtLeast(0f) / each).toInt() % items.size } }
    val (icon, title, body) = items[at]
    PointPill(title, body, icon, inks[at % inks.size], Modifier.align(Alignment.TopCenter).padding(top = 16.dp).dropIn({ (clock.value - .15f).coerceAtLeast(0f) % each }, .12f, each - .32f))
}

/** The earthquake picture itself, with the threshold in force. */
@Composable private fun SeismicArt(modifier: Modifier) {
    val context = androidx.compose.ui.platform.LocalContext.current
    io.atmos.weather.permission.QuakeScene(remember { io.atmos.weather.earthquake.SeismicAlertThreshold.chosen(context) }, true, modifier.fillMaxWidth().height(212.dp))
}

/** The minutes, and a ring that fills until the next update leaves as a wave. */
@Composable private fun RefreshArt(modifier: Modifier, minutes: Int) {
    val mask = rememberPointMask("$minutes")
    PointCard(minutes, modifier, tilt = 0f, cell = PointSignCell, still = 2.6f, touch = PointInk.teal, make = { PointScenes.Round(it, mask, PointInk.teal, PointInk.green, 4.4f, cu = .30f, radius = .37f) }) {
        Column(Modifier.align(Alignment.CenterEnd).fillMaxWidth(.40f)) {
            Text("$minutes 分鐘", color = MaterialTheme.colorScheme.onSurface, fontSize = 26.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold)
            Text("自動更新", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 16.sp)
        }
    }
}

@Composable private fun FestivalArt(modifier: Modifier) {
    PointCard("節慶", modifier, cell = fine, still = 2.4f, touch = PointInk.amber, make = { PointScenes.Fireworks(it, listOf(PointInk.rose, PointInk.amber, PointInk.sky, PointInk.violet, PointInk.green)) }) { clock ->
        PointPill("新年快樂！", "00:00:00", null, PointInk.rose, Modifier.align(Alignment.BottomStart).padding(start = 16.dp, bottom = 16.dp).dropIn({ clock.value }, .9f, 1e6f))
    }
}

/** A gentle rise and fall, for things that float over a field. */
internal fun sway(t: Float) = sin(t * 1.7f)

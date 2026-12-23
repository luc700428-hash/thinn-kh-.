package io.atmos.weather.permission

import android.app.Activity
import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.atmos.weather.comfort.ComfortMessages.Smart
import io.atmos.weather.comfort.ComfortStore
import io.atmos.weather.haptics.HapticEngine
import io.atmos.weather.haptics.HapticSettings
import io.atmos.weather.haptics.LocalHapticEngine
import io.atmos.weather.lifestyle.LifestylePreferenceStore
import io.atmos.weather.lifestyle.TemperatureComfort
import io.atmos.weather.ui.*
import androidx.compose.material3.Text as RawText
import io.atmos.weather.ui.AppText as Text

/** The languages, each in its own name; choosing one turns the whole setup over at once. */
@Composable internal fun LanguageChips(modifier: Modifier = Modifier) {
    val ctx = LocalContext.current; val haptics = LocalHapticEngine.current; val now = I18n.chosen(ctx)
    Row(modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).testTag("first-run-language"), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        I18n.Lang.entries.forEach { lang -> Chip(if (lang == I18n.Lang.SYSTEM) "Auto · ${I18n.fromSystem().label}" else lang.label, lang == now, raw = true) { if (lang != now) { haptics?.play(HapticEngine.Event.SELECT); I18n.set(ctx, lang); runCatching { io.atmos.weather.notifications.ThinnNotificationChannels.ensure(ctx) }; (ctx as? Activity)?.recreate() } } }
    }
}

/**
 * Third step of the first launch: what most people would otherwise look for in the settings, on one
 * page. Every choice counts at once; nothing here has to be touched.
 */
@Composable internal fun SetupChoices(onDone: () -> Unit) {
    val ctx = LocalContext.current; val palette = MaterialTheme.colorScheme; val haptics = LocalHapticEngine.current; val prefs = remember { ctx.getSharedPreferences("thinn_settings", Context.MODE_PRIVATE) }
    var look by remember { mutableStateOf(IOS27AppearanceMode.value) }; var unit by remember { mutableStateOf(Temp.choice(ctx)) }; var life by remember { mutableStateOf(LifestylePreferenceStore.load(ctx)) }; var smart by remember { mutableStateOf(ComfortStore.smart(ctx)) }; var morning by remember { mutableStateOf(ComfortStore.morning(ctx)) }; var evening by remember { mutableStateOf(ComfortStore.evening(ctx)) }; var touch by remember { mutableStateOf(HapticSettings.load(ctx)) }; var sound by remember { mutableStateOf(prefs.getBoolean("sound_enabled", false)) }
    fun tick() { haptics?.play(HapticEngine.Event.SELECT) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().navigationBarsPadding().padding(horizontal = 20.dp)) {
        Spacer(Modifier.height(26.dp))
        Text("先選好你喜歡的", color = palette.onSurface, fontSize = 26.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold, modifier = Modifier.iosAppear(0))
        Text("現在選好，之後就不用再到設定裡找；隨時都能更改。", color = palette.onSurfaceVariant, fontSize = 15.sp, lineHeight = 22.sp, modifier = Modifier.iosAppear(0).padding(top = 6.dp))
        Block("外觀", Icons.Rounded.Contrast, Color(0xFF5E5CE6), 1) { Choices(listOf("light" to "淺色", "dark" to "深色", "auto" to "自動"), look) { look = it; IOS27AppearanceMode.update(ctx, it); tick() } }
        Block("溫度單位", Icons.Rounded.Thermostat, Color(0xFFFF9500), 2) { Choices(listOf("auto" to "依地區", "C" to "攝氏 °C", "F" to "華氏 °F"), unit) { unit = it; Temp.choose(ctx, it); tick() } }
        Block("你對冷熱的感覺", Icons.Rounded.Checkroom, Color(0xFFFF2D55), 3, "穿搭建議會照著調整") { Choices(TemperatureComfort.entries.map { it.name to it.label }, life.comfort.name) { n -> life = life.copy(comfort = TemperatureComfort.valueOf(n)); LifestylePreferenceStore.save(ctx, life); tick() } }
        Block("天氣提醒", Icons.Rounded.NotificationsActive, Color(0xFFFF3B30), 4, "要發生了才通知，每種一天最多一次") { listOf(Smart.RAIN_SOON to "快下雨了", Smart.TEMP_SWING to "溫度變化大", Smart.UV_HIGH to "紫外線很強", Smart.AIR_BAD to "空氣品質不好").forEach { (k, t) -> Line(t, k in smart) { on -> ComfortStore.setSmart(ctx, k, on); smart = ComfortStore.smart(ctx); tick() } } }
        Block("每天的天氣摘要", Icons.Rounded.WbTwilight, Color(0xFF32ADE6), 5) {
            Line("早上告訴我今天的天氣", morning.enabled) { morning = morning.copy(enabled = it); ComfortStore.setMorning(ctx, morning); tick() }; AnimatedVisibility(morning.enabled) { AppleAlarmTimeWheel(morning.hour, morning.minute, { morning = morning.copy(hour = it); ComfortStore.setMorning(ctx, morning) }, { morning = morning.copy(minute = it); ComfortStore.setMorning(ctx, morning) }, Modifier.fillMaxWidth()) }
            Line("晚上告訴我明天的天氣", evening.enabled) { evening = evening.copy(enabled = it); ComfortStore.setEvening(ctx, evening); tick() }; AnimatedVisibility(evening.enabled) { AppleAlarmTimeWheel(evening.hour, evening.minute, { evening = evening.copy(hour = it); ComfortStore.setEvening(ctx, evening) }, { evening = evening.copy(minute = it); ComfortStore.setEvening(ctx, evening) }, Modifier.fillMaxWidth()) } }
        Block("觸感與聲音", Icons.Rounded.Vibration, Color(0xFF34C759), 6) { Line("震動回饋", touch.enabled) { touch = touch.copy(enabled = it); touch.save(ctx); if (it) tick() }; Line("天氣環境音", sound) { sound = it; prefs.edit().putBoolean("sound_enabled", it).apply(); tick() } }
        Spacer(Modifier.height(24.dp))
        GlassButton(onClick = onDone, modifier = Modifier.fillMaxWidth().height(54.dp).testTag("first-run-choices-done")) { Text("下一步", fontSize = 17.sp, fontWeight = FontWeight.SemiBold) }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable private fun Block(title: String, icon: ImageVector, color: Color, index: Int, detail: String? = null, content: @Composable ColumnScope.() -> Unit) = Column(Modifier.iosAppear(index).fillMaxWidth().padding(top = 16.dp).clip(RoundedCornerShape(24.dp)).background(MaterialTheme.colorScheme.surface).padding(16.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically) { IOSIconTile(icon, color, size = 31.dp); Column(Modifier.padding(start = 12.dp)) { Text(title, color = MaterialTheme.colorScheme.onSurface, fontSize = 17.sp, fontWeight = FontWeight.SemiBold); if (detail != null) Text(detail, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp, lineHeight = 19.sp) } }
    Spacer(Modifier.height(12.dp)); content()
}
/** A few choices beside each other; they wrap where the words are long. */
@OptIn(ExperimentalLayoutApi::class)
@Composable private fun Choices(all: List<Pair<String, String>>, now: String, pick: (String) -> Unit) = FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { all.forEach { (id, label) -> Chip(label, id == now) { pick(id) } } }
@Composable private fun Chip(label: String, on: Boolean, raw: Boolean = false, go: () -> Unit) { val p = MaterialTheme.colorScheme; val back by animateColorAsState(if (on) p.primary else p.onSurface.copy(alpha = .07f), spring(.9f, 500f), label = "選擇"); val k by animateFloatAsState(if (on) 1f else .97f, spring(.45f, 500f), label = "大小"); val ink = if (on) (if (p.primary.red + p.primary.green + p.primary.blue > 2.1f) Color.Black else Color.White) else p.onSurface
    Box(Modifier.graphicsLayer { scaleX = k; scaleY = k }.heightIn(min = 44.dp).clip(RoundedCornerShape(999.dp)).background(back).clickable(role = Role.RadioButton, onClick = go).semantics { selected = on }.padding(horizontal = 18.dp, vertical = 11.dp), contentAlignment = Alignment.Center) { if (raw) RawText(label, color = ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold) else Text(label, color = ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center) } }
@Composable private fun Line(title: String, on: Boolean, change: (Boolean) -> Unit) = Row(Modifier.fillMaxWidth().heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) { Text(title, Modifier.weight(1f).padding(end = 10.dp), color = MaterialTheme.colorScheme.onSurface, fontSize = 16.sp, lineHeight = 21.sp, fontWeight = FontWeight.Medium); GlassSwitch(checked = on, onCheckedChange = change, modifier = Modifier.semantics { contentDescription = trd(title) }) }

package io.atmos.weather.lifestyle
import io.atmos.weather.ui.appleBouncingScroll

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import io.atmos.weather.ui.AppText as Text
import io.atmos.weather.ui.GlassSlider as Slider
import io.atmos.weather.ui.GlassButton as Button
import io.atmos.weather.ui.GlassOutlinedButton as OutlinedButton
import io.atmos.weather.ui.GlassTextButton as TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.rounded.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.atmos.weather.domain.model.WeatherSnapshot

private val textColor:Color @Composable get()=MaterialTheme.colorScheme.onSurface
private val detailColor:Color @Composable get()=MaterialTheme.colorScheme.onSurfaceVariant

@Composable
fun LifestyleAdviceCard(weather: WeatherSnapshot, stale: Boolean, onOpenSettings: () -> Unit) {
    val context = LocalContext.current
    val revision by LifestylePreferenceStore.changes.collectAsState()
    val mode = remember(revision){LifestylePreferenceStore.mode(context)}
    val preferences = remember(revision){LifestylePreferenceStore.load(context)}
    val plan = remember(weather, mode, stale, preferences) {
        LifestyleAdvisor.recommend(weather, mode, stale, preferences = preferences)
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("出門穿搭清單", fontSize = 17.sp, fontWeight = FontWeight.Bold,
            color = textColor, modifier = Modifier.weight(1f))
        TextButton(onClick = onOpenSettings) { Text("個人偏好", color = MaterialTheme.colorScheme.primary, fontSize=14.sp) }
    }
    Text(plan.headline, color = MaterialTheme.colorScheme.primary, fontSize=16.sp, fontWeight = FontWeight.SemiBold)
    Spacer(Modifier.height(12.dp))
    io.atmos.weather.ui.GlassChoiceGroup(OutingMode.entries.map{it.title},mode.ordinal,{index->
        LifestylePreferenceStore.mode(context,OutingMode.entries[index])
    })
    Spacer(Modifier.height(12.dp))
    Text(plan.temperatureSummary,color=detailColor,fontSize=15.sp,lineHeight=22.sp)
    Spacer(Modifier.height(10.dp))
    AdviceLine("外套", plan.coatDecision)
    AdviceLine("上衣", plan.top)
    AdviceLine("褲子", plan.bottoms)
    AdviceLine("搭配", plan.layer)
    AdviceLine("鞋子", plan.shoes)
    AdviceLine("雨具", plan.umbrella)
    Spacer(Modifier.height(8.dp))
    Text(plan.reminder,color=textColor,fontSize=14.sp)
    plan.extraReminders.filter{it!=plan.reminder}.take(3).forEach {reminder->
        Spacer(Modifier.height(7.dp));Text("• $reminder",color=textColor,fontSize=14.sp)
    }
    Spacer(Modifier.height(9.dp))
    Text("判斷依據：${plan.evidence}", color = detailColor, fontSize=14.sp)
    Spacer(Modifier.height(12.dp))
    Text("外出時段提醒",color=textColor,fontSize=16.sp,fontWeight=FontWeight.SemiBold)
    Text(plan.timeAdvice,color=textColor,fontSize=15.sp,lineHeight=23.sp)
    if(plan.bring.isNotEmpty()) {
        Spacer(Modifier.height(9.dp))
        Text("隨身帶：${plan.bring.joinToString(" · ")}",color=textColor,fontSize=15.sp,lineHeight=23.sp)
    }
    if(!plan.weatherFresh)Text("這份建議使用較舊的天氣，出發前請重新整理。",color=MaterialTheme.colorScheme.error,fontSize=14.sp)

}

@Composable
private fun AdviceLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical=3.dp), verticalAlignment=Alignment.Top) {
        Text(label, color = MaterialTheme.colorScheme.primary, fontWeight=FontWeight.Bold,
            modifier=Modifier.width((42*androidx.compose.ui.platform.LocalDensity.current.fontScale).dp), fontSize=15.sp)
        Text(value, color = textColor, modifier=Modifier.weight(1f), fontSize=15.sp)
    }
}

@Composable
fun LifestyleSettingsPage(onClose: () -> Unit) {
    val context = LocalContext.current
    LaunchedEffect(context){LifestylePreferenceStore.removeLegacyAi(context)}
    val originalPreferences = remember { LifestylePreferenceStore.load(context) }
    var comfort by remember { mutableStateOf(originalPreferences.comfort) }
    var style by remember { mutableStateOf(originalPreferences.style) }
    var umbrellaThreshold by remember { mutableFloatStateOf(originalPreferences.umbrellaThresholdPct.toFloat()) }
    var sweaty by remember { mutableStateOf(originalPreferences.sweaty) }
    var sun by remember { mutableStateOf(originalPreferences.sunSensitive) }
    var wind by remember { mutableStateOf(originalPreferences.windSensitive) }
    val p = MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize()
        .background(p.background)
        .statusBarsPadding().navigationBarsPadding().appleBouncingScroll().verticalScroll(rememberScrollState())
        .padding(start=16.dp, end=16.dp, bottom=io.atmos.weather.ui.workspaceBottomPadding(120.dp)), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        io.atmos.weather.ui.IOSSettingsHeader("智慧生活",onClose)
        io.atmos.weather.ui.SettingsArt(io.atmos.weather.ui.SettingsArtKind.LIFESTYLE)
        // r62: one tile per kind of person, so 怕冷也怕熱 is a real choice; then the small sensitivities.
        Text("你的體感", color=textColor, fontSize=18.sp, fontWeight=FontWeight.Bold, modifier=Modifier.padding(top=6.dp))
        val tiles = listOf(
            Triple(TemperatureComfort.FEELS_COLD, androidx.compose.material.icons.Icons.Rounded.AcUnit, Color(0xFF0A84FF)),
            Triple(TemperatureComfort.BALANCED, androidx.compose.material.icons.Icons.Rounded.Spa, Color(0xFF34C759)),
            Triple(TemperatureComfort.FEELS_HOT, androidx.compose.material.icons.Icons.Rounded.WbSunny, Color(0xFFFF9F0A)),
            Triple(TemperatureComfort.BOTH, androidx.compose.material.icons.Icons.Rounded.Thermostat, Color(0xFFAF52DE)))
        tiles.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { (value, icon, tint) ->
                    val on = comfort == value
                    Row(Modifier.weight(1f).clip(androidx.compose.foundation.shape.RoundedCornerShape(20.dp))
                        .background(if (on) tint.copy(alpha = .16f) else p.surface)
                        .border(if (on) 2.dp else .75.dp, if (on) tint else p.outlineVariant.copy(alpha = .6f), androidx.compose.foundation.shape.RoundedCornerShape(20.dp))
                        .selectable(on, role = androidx.compose.ui.semantics.Role.RadioButton) { comfort = value }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(36.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp)).background(tint), contentAlignment = Alignment.Center) {
                            Icon(icon, null, tint = Color.White, modifier = Modifier.size(22.dp))
                        }
                        Spacer(Modifier.width(10.dp))
                        Text(value.label, color = textColor, fontSize = 16.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium, maxLines = 2)
                    }
                }
            }
        }
        Text("還有這些情況", color=textColor, fontSize=18.sp, fontWeight=FontWeight.Bold, modifier=Modifier.padding(top=6.dp))
        Column(Modifier.fillMaxWidth().clip(androidx.compose.foundation.shape.RoundedCornerShape(22.dp)).background(p.surface).padding(vertical = 4.dp)) {
            SensitivityRow(androidx.compose.material.icons.Icons.Rounded.WaterDrop, Color(0xFF5AC8FA), "容易流汗", "熱天建議排汗快乾材質，多帶一件替換", sweaty) { sweaty = it }
            SensitivityRow(androidx.compose.material.icons.Icons.Rounded.LightMode, Color(0xFFFF9F0A), "怕曬", "紫外線中等就提醒防曬、帽子或陽傘", sun) { sun = it }
            SensitivityRow(androidx.compose.material.icons.Icons.Rounded.Air, Color(0xFF64D2FF), "怕風", "風一大就建議防風薄外套", wind) { wind = it }
        }
        Text("穿搭風格", color=textColor, fontSize=18.sp, fontWeight=FontWeight.Bold, modifier=Modifier.padding(top=6.dp))
        io.atmos.weather.ui.GlassChoiceGroup(ClothingStyle.entries.map{it.label},
            ClothingStyle.entries.indexOf(style),{style=ClothingStyle.entries[it]})
        Column(Modifier.fillMaxWidth().clip(androidx.compose.foundation.shape.RoundedCornerShape(22.dp)).background(p.surface).padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(androidx.compose.material.icons.Icons.Rounded.Umbrella, null, tint = Color(0xFF0A84FF))
                Spacer(Modifier.width(8.dp))
                Text("降雨機率達 ${umbrellaThreshold.toInt()}% 提醒帶傘", color=textColor, fontSize=16.sp, fontWeight = FontWeight.SemiBold)
            }
            Slider(value=umbrellaThreshold, onValueChange={umbrellaThreshold=it}, valueRange=20f..90f,
                steps=6, modifier=Modifier.fillMaxWidth())
        }
        Button(onClick={
            LifestylePreferenceStore.save(context,LifestylePreferences(comfort,style,umbrellaThreshold.toInt(),originalPreferences.calibrationC,sweaty,sun,wind))
            onClose()
        },modifier=Modifier.fillMaxWidth().padding(top = 6.dp)) { Text("儲存穿搭偏好") }
        OutlinedButton(onClick=onClose,modifier=Modifier.fillMaxWidth()) { Text("返回",color=textColor) }
    }
}

@Composable private fun SensitivityRow(icon: androidx.compose.ui.graphics.vector.ImageVector, tint: Color, title: String, note: String, value: Boolean, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { change(!value) }.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(34.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(10.dp)).background(tint), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = Color.White, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f).padding(end = 10.dp)) {
            Text(title, color = textColor, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Text(note, color = detailColor, fontSize = 14.sp, lineHeight = 19.sp)
        }
        io.atmos.weather.ui.GlassSwitch(checked = value, onCheckedChange = change)
    }
}

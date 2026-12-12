package io.atmos.weather.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.atmos.weather.ui.AppText as Text

/**
 * Temperature unit: follow the phone's region, Celsius or Fahrenheit. A preview shows the same
 * temperatures in the chosen unit, and the page says where the choice applies.
 */
@Composable
fun TemperatureUnitPage(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val p = MaterialTheme.colorScheme
    var choice by remember { mutableStateOf(Temp.choice(ctx)) }
    val f = Temp.fahrenheit
    Column(Modifier.fillMaxSize().background(p.background).statusBarsPadding().navigationBarsPadding()) {
        IOSSettingsHeader("溫度單位", onBack)
        Column(Modifier.fillMaxSize().appleBouncingScroll().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            // The preview: today's kind of temperatures, in the unit now chosen.
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp))
                .background(Brush.linearGradient(listOf(Color(0xFF2E8BE6), Color(0xFF6FC3FA))))
                .padding(horizontal = 22.dp, vertical = 20.dp)) {
                Text("預覽", color = Color.White.copy(alpha = .85f), fontSize = 14.sp)
                Row(verticalAlignment = Alignment.Bottom) {
                    androidx.compose.material3.Text("${Temp.of(25)}", color = Color.White, fontSize = 64.sp, fontWeight = FontWeight.Light)
                    androidx.compose.material3.Text(if (f) "°F" else "°C", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Light,
                        modifier = Modifier.padding(bottom = 12.dp))
                }
                Text("最高 ${Temp.of(29)}° 最低 ${Temp.of(21)}°", color = Color.White, fontSize = 16.sp)
                Spacer(Modifier.height(6.dp))
                Text("比昨天高 ${Temp.gap(3)}°", color = Color.White.copy(alpha = .9f), fontSize = 15.sp)
            }
            IOSV25SettingsGroup {
                val region = if (Temp.regionPrefersFahrenheit()) "華氏 °F" else "攝氏 °C"
                listOf(
                    Triple("auto", "依手機地區自動", "目前：$region"),
                    Triple("C", "攝氏 °C", "台灣、香港、日本、歐洲等多數地區使用"),
                    Triple("F", "華氏 °F", "美國等地使用"),
                ).forEachIndexed { i, (id, title, note) ->
                    if (i > 0) GlassDivider()
                    Row(Modifier.fillMaxWidth().clickable(onClickLabel = trd(title)) { choice = id; Temp.choose(ctx, id) }
                        .padding(horizontal = 16.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(title, color = p.onSurface, fontSize = 17.sp, fontWeight = FontWeight.Medium)
                            Text(note, color = p.onSurfaceVariant, fontSize = 14.sp)
                        }
                        if (choice == id) Icon(Icons.Rounded.Check, trd("已選取"), tint = p.primary)
                    }
                }
            }
            Text("會套用到首頁、地點、小工具、通知、即時動態與語音播報；溫差也會依單位換算。",
                color = p.onSurfaceVariant, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 4.dp))
            IOSV25SettingsGroup {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("對照", color = p.onSurface, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    listOf(0, 10, 20, 25, 30, 35).forEach { c ->
                        Row(Modifier.fillMaxWidth()) {
                            androidx.compose.material3.Text("$c °C", color = p.onSurface, fontSize = 15.sp, modifier = Modifier.weight(1f))
                            androidx.compose.material3.Text("${Math.round(c * 1.8 + 32)} °F", color = p.onSurfaceVariant, fontSize = 15.sp)
                        }
                    }
                }
            }
        }
    }
}

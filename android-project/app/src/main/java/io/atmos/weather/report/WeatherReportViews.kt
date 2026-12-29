package io.atmos.weather.report

import io.atmos.weather.ui.appleFace
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.atmos.weather.domain.model.WeatherSnapshot
import io.atmos.weather.ui.AppText as Text
import io.atmos.weather.ui.BrandPalette
import io.atmos.weather.ui.GlassButton
import io.atmos.weather.ui.iosJellyPress
import io.atmos.weather.ui.thinnGlass
import io.atmos.weather.ui.rememberAppleReduceTransparency
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** The small pill beside the sky's description: 「回報」, or 「已回報」 while a report is in force. */
@Composable
fun WeatherReportPill(reported: Boolean, ink: Color, onClick: () -> Unit) {
    val text = if (reported) "已回報" else "回報"
    Row(Modifier.iosJellyPress().appleFace(if (io.atmos.weather.ui.AppleFace.bright(ink)) Color.White.copy(alpha = .16f) else Color.White.copy(alpha = .82f), dark = io.atmos.weather.ui.AppleFace.bright(ink))
        .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 10.dp, vertical = 4.dp)
        .semantics { contentDescription = if (reported) "已回報目前天氣，點一下修改" else "天氣不對嗎？回報目前天氣" },
        verticalAlignment = Alignment.CenterVertically) {
        io.atmos.weather.ui.MorphIcon(if (reported) Icons.Rounded.CheckCircle else Icons.Rounded.Campaign, null, Modifier.size(14.dp), tint = ink)
        Spacer(Modifier.width(4.dp))
        Text(text, color = ink, fontSize = 14.sp, fontWeight = FontWeight.Medium)
    }
}

/**
 * The report sheet. It starts from what the app shows now (so it is clear what is being corrected),
 * offers twelve skies with their buddy pictures, lets the person choose how long the report holds,
 * and after sending offers to undo it.
 */
@Composable
fun WeatherReportSheet(weather: WeatherSnapshot?, report: WeatherReports.Report?, onReport: (WeatherReports.Kind, Int) -> Unit,
                       onWithdraw: () -> Unit, onDismiss: () -> Unit) {
    io.atmos.weather.ui.WorkspacePageSheet(onDismiss) { WeatherReportContent(weather, report, onReport, onWithdraw, onDismiss) }
}

/** The sheet's content (drawn on its own in tests; [initialSent] shows the thank-you view). */
@Composable
internal fun WeatherReportContent(weather: WeatherSnapshot?, report: WeatherReports.Report?, onReport: (WeatherReports.Kind, Int) -> Unit,
                                  onWithdraw: () -> Unit, onDismiss: () -> Unit, initialSent: WeatherReports.Kind? = null) {
    val palette = MaterialTheme.colorScheme
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
    var sent by remember { mutableStateOf(initialSent) }
    var minutes by remember { mutableIntStateOf(report?.minutes ?: 60) }
    val now = System.currentTimeMillis()
    val hm = remember { DateTimeFormatter.ofPattern("HH:mm") }
    run {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)) {
            AnimatedContent(sent, transitionSpec = {
                (fadeIn(spring(stiffness = 380f)) + scaleIn(spring(dampingRatio = .8f, stiffness = 380f), .94f)) togetherWith fadeOut()
            }, label = "回報完成") { done ->
                if (done == null) Column {
                    Text("你那邊現在是什麼天氣？", fontSize = 22.sp, fontWeight = FontWeight.SemiBold, color = palette.onSurface)
                    Spacer(Modifier.height(10.dp))
                    // What the app shows now, or the report already in force.
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(palette.surfaceVariant.copy(alpha = .6f)).padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        if (weather != null) androidx.compose.foundation.Image(
                            androidx.compose.ui.res.painterResource(io.atmos.weather.presentation.home.WeatherShareCard.buddy(weather.condition, weather.isDay)), null, Modifier.size(36.dp))
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            if (report != null) {
                                Text("你 ${hm.format(Instant.ofEpochMilli(report.at).atZone(ZoneId.systemDefault()))} 回報「${report.kind.label}」",
                                    fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = palette.onSurface)
                                Text("還會顯示 ${report.minutesLeft(now)} 分鐘，選新的天氣可以更改", fontSize = 14.sp, color = palette.onSurfaceVariant)
                            } else if (weather != null) {
                                Text("App 顯示：${io.atmos.weather.domain.model.WeatherDescriptions.label(weather.condition, weather.weatherCode, weather.visibilityM, weather.isDay)} · ${io.atmos.weather.ui.Temp.of(weather.temperatureC)}°",
                                    fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = palette.onSurface)
                                Text("不一樣的話，點你看到的天氣", fontSize = 14.sp, color = palette.onSurfaceVariant)
                            }
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    WeatherReports.Kind.entries.chunked(3).forEach { row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            row.forEach { kind ->
                                val selected = report?.kind == kind
                                val shownNow = report == null && weather != null && weather.condition == kind.condition &&
                                    (kind.condition != io.atmos.weather.domain.model.WeatherCondition.RAIN || kind == WeatherReports.Kind.RAIN)
                                Column(Modifier.weight(1f).clip(RoundedCornerShape(20.dp)).iosJellyPress()
                                    .background(if (selected) BrandPalette.selection.copy(alpha = .18f) else palette.surfaceVariant.copy(alpha = .7f))
                                    .border(if (selected) 1.5.dp else 0.dp, if (selected) BrandPalette.selection else Color.Transparent, RoundedCornerShape(20.dp))
                                    .clickable(role = Role.Button) {
                                        haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                                        sent = kind; onReport(kind, minutes)
                                    }
                                    .padding(vertical = 12.dp).semantics { contentDescription = io.atmos.weather.ui.trd("回報${kind.label}") },
                                    horizontalAlignment = Alignment.CenterHorizontally) {
                                    androidx.compose.foundation.Image(
                                        androidx.compose.ui.res.painterResource(io.atmos.weather.presentation.home.WeatherShareCard.buddy(kind.condition, weather?.isDay != false)),
                                        null, Modifier.size(46.dp))
                                    Spacer(Modifier.height(6.dp))
                                    Text(kind.label, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = palette.onSurface)
                                    Text(if (selected) "你的回報" else if (shownNow) "App 目前" else " ", fontSize = 14.sp,
                                        color = if (selected) BrandPalette.selection else palette.onSurfaceVariant)
                                }
                            }
                            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                        Spacer(Modifier.height(10.dp))
                    }
                    // How long the report replaces the official sky here.
                    Text("顯示多久", fontSize = 14.sp, color = palette.onSurfaceVariant, modifier = Modifier.padding(start = 4.dp, bottom = 6.dp))
                    // Three equal segments on one line.
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(palette.surfaceVariant.copy(alpha = .7f)).padding(3.dp)) {
                        WeatherReports.durations.forEach { m ->
                            val on = m == minutes
                            Box(Modifier.weight(1f).clip(RoundedCornerShape(11.dp)).background(if (on) palette.surface else Color.Transparent)
                                .clickable(role = Role.Button) { minutes = m }.padding(vertical = 9.dp), contentAlignment = Alignment.Center) {
                                Text(if (m < 60) "$m 分鐘" else "${m / 60} 小時", fontSize = 15.sp,
                                    fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal, color = if (on) palette.onSurface else palette.onSurfaceVariant)
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    if (report != null) io.atmos.weather.ui.GlassOutlinedButton(onClick = { onWithdraw(); onDismiss() }, Modifier.fillMaxWidth()) {
                        Text("取消我的回報，改回官方資料")
                    }
                    Text("回報只用在你的手機：附近 8 公里內會先顯示你看到的天氣，時間到自動回到官方資料。",
                        fontSize = 14.sp, color = palette.onSurfaceVariant, modifier = Modifier.padding(vertical = 10.dp))
                } else Column(Modifier.fillMaxWidth().padding(vertical = 18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    var start by remember { mutableStateOf(false) }
                    LaunchedEffect(Unit) { start = true }
                    val pop by androidx.compose.animation.core.animateFloatAsState(if (start) 1f else .6f, spring(dampingRatio = .45f, stiffness = 300f), label = "跳出")
                    androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(io.atmos.weather.presentation.home.WeatherShareCard.buddy(done.condition, weather?.isDay != false)),
                        null, Modifier.size(84.dp).graphicsLayer { scaleX = pop; scaleY = pop })
                    Spacer(Modifier.height(10.dp))
                    Text("已回報「${done.label}」", fontSize = 22.sp, fontWeight = FontWeight.SemiBold, color = palette.onSurface)
                    Spacer(Modifier.height(6.dp))
                    val differs = weather != null && WeatherReports.disagrees(weather, done)
                    val span = if (minutes < 60) "$minutes 分鐘" else "${minutes / 60} 小時"
                    Text(if (differs) "和預報不同，已改成你看到的天氣，並重新取得最新觀測與雷達。${span}後自動回到官方資料。謝謝你！"
                        else "已套用到首頁與小工具，${span}後自動回到官方資料。謝謝你！",
                        fontSize = 15.sp, color = palette.onSurfaceVariant, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(16.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        io.atmos.weather.ui.GlassOutlinedButton(onClick = { onWithdraw(); sent = null }, Modifier.weight(1f)) { Text("復原") }
                        GlassButton(onClick = onDismiss, Modifier.weight(1f)) { Text("完成") }
                    }
                    Spacer(Modifier.height(12.dp))
                }
            }
        }
    }
}

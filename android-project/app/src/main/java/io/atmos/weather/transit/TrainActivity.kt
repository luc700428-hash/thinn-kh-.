package io.atmos.weather.transit

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PictureInPictureParams
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.util.Rational
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import io.atmos.weather.presentation.home.WeatherShareCard
import io.atmos.weather.ui.AppText as Text
import io.atmos.weather.ui.IOSColors
import io.atmos.weather.ui.IOSIconTile
import io.atmos.weather.ui.ThinnAppTheme
import io.atmos.weather.ui.ThinnOpticalMaterial
import io.atmos.weather.widgets.WidgetWeatherArt
import kotlinx.coroutines.delay
import java.time.format.DateTimeFormatter

/**
 * 下車提醒: the station to get off at. Checked whenever the phone knows the next stop (搭車中 screen
 * or the weather page's train card); a few minutes before arriving it rings, vibrates and says so.
 */
object AlightReminder {
    fun target(ctx: Context): Pair<RailMode.Line, String>? = ctx.getSharedPreferences("thinn_settings", 0).let { p ->
        val name = p.getString("alight_station", null) ?: return null
        RailMode.Line.entries.getOrNull(p.getInt("alight_line", 0))?.let { it to name }
    }
    fun set(ctx: Context, line: RailMode.Line, station: String?) {
        ctx.getSharedPreferences("thinn_settings", 0).edit().apply {
            if (station == null) remove("alight_station") else { putString("alight_station", station); putInt("alight_line", line.ordinal) }
            remove("alight_done")
        }.apply()
    }
    /** Rings once when [trip] is within [minutes] of the chosen station. Returns true when it rang. */
    fun check(ctx: Context, trip: RailMode.Trip?, minutes: Int = 3): Boolean {
        val t = trip ?: return false; val (line, name) = target(ctx) ?: return false
        if (t.line != line || TrainService.norm(t.next.name) != TrainService.norm(name)) return false
        if (t.nextMinutes > minutes && t.nextKm > 2.0) return false
        val p = ctx.getSharedPreferences("thinn_settings", 0)
        if (p.getString("alight_done", null) == name) return false
        p.edit().putString("alight_done", name).apply()
        notify(ctx, name, t.nextMinutes)
        return true
    }
    private fun notify(ctx: Context, station: String, minutes: Int) {
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (nm.getNotificationChannel("train_alight") == null)
            nm.createNotificationChannel(NotificationChannel("train_alight", io.atmos.weather.ui.I18n.t("下車提醒"), NotificationManager.IMPORTANCE_HIGH).apply { enableVibration(true) })
        io.atmos.weather.notifications.DoNotDisturb.letThrough(ctx)
        val open = android.app.PendingIntent.getActivity(ctx, 8101, Intent(ctx, TrainActivity::class.java), android.app.PendingIntent.FLAG_IMMUTABLE)
        runCatching {
            nm.notify(8101, io.atmos.weather.notifications.NotificationText.localized(NotificationCompat.Builder(ctx, "train_alight").setSmallIcon(io.atmos.weather.R.drawable.ic_stat_weather)
                .setContentTitle(io.atmos.weather.ui.I18n.t("即將抵達 $station")).setContentText(io.atmos.weather.ui.I18n.t("約 $minutes 分鐘後到站，請準備下車，記得隨身物品。"))
                .setPriority(NotificationCompat.PRIORITY_HIGH).setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setVibrate(longArrayOf(0, 400, 200, 400)).setAutoCancel(true).setContentIntent(open).build()))
        }
    }
}

/** 搭車中: the next stop, when, its weather, your speed and the train you are on; a floating window when you leave. */
class TrainActivity : ComponentActivity() {
    private var pip by mutableStateOf(false)
    companion object { fun open(ctx: Context) = ModeMotion.open(ctx, Intent(ctx, TrainActivity::class.java)) }
    override fun finish() { super.finish(); ModeMotion.closing(this) }
    private fun params(): PictureInPictureParams? = runCatching {
        PictureInPictureParams.Builder().setAspectRatio(Rational(4, 3)).apply { if (Build.VERSION.SDK_INT >= 31) setAutoEnterEnabled(true) }.build()
    }.getOrNull()
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        params()?.let { runCatching { setPictureInPictureParams(it) } }
        setContent { ThinnAppTheme { TrainScreen(pip, onExit = { finish() }, onFloat = { params()?.let { p -> runCatching { enterPictureInPictureMode(p) } } }) } }
    }
    override fun onUserLeaveHint() { super.onUserLeaveHint(); if (Build.VERSION.SDK_INT < 31) params()?.let { runCatching { enterPictureInPictureMode(it) } } }
    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig); pip = isInPictureInPictureMode
    }
}

private val hm = DateTimeFormatter.ofPattern("HH:mm")

@Composable
fun TrainScreen(pip: Boolean, onExit: () -> Unit, onFloat: () -> Unit) {
    BackHandler(onBack = onExit)
    val ctx = LocalContext.current
    val p = MaterialTheme.colorScheme
    var granted by remember { mutableStateOf(ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    LaunchedEffect(Unit) { if (!granted) ask.launch(Manifest.permission.ACCESS_FINE_LOCATION) }
    // 自動判斷, or the person says which train: judged at once and trusted.
    val prefs = remember { ctx.getSharedPreferences("thinn_settings", 0) }
    var choice by remember { mutableIntStateOf(prefs.getInt("rail_mode_choice", 0)) }
    val forced = when (choice) { 1 -> RailMode.Line.HSR; 2 -> RailMode.Line.TRA; else -> null }
    val motion = rememberTransitMotion(granted, saidCar = false, forcedLine = forced)
    val trip = motion.trip
    val train: TrainService.Train? = null
    var weather by remember { mutableStateOf<List<StationWeather?>>(emptyList()) }
    var target by remember { mutableStateOf(AlightReminder.target(ctx)) }
    var picking by remember { mutableStateOf(false) }
    LaunchedEffect(trip?.next?.name, trip?.terminal?.name) {
        val t = trip ?: return@LaunchedEffect
        while (true) { weather = stationWeather(listOf(t.next, t.terminal)); delay(10 * 60_000L) }
    }
    LaunchedEffect(trip) { AlightReminder.check(ctx, trip) }
    val speed = motion.speedKmh ?: trip?.speedKmh
    if (pip) {
        Column(Modifier.fillMaxSize().background(Color(0xFF101826)).padding(10.dp), verticalArrangement = Arrangement.Center) {
            Text(if (trip != null) "下一站 ${trip.next.name}" else "搭車中", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            Text(listOfNotNull(trip?.let { "約 ${it.nextMinutes} 分" }, speed?.let { "$it km/h" }).joinToString(" · "), color = Color.White.copy(alpha = .75f), fontSize = 14.sp)
            target?.let { Text("下車：${it.second}", color = Color(0xFFFFD60A), fontSize = 14.sp, maxLines = 1) }
        }
        return
    }
    Column(Modifier.fillMaxSize().background(p.background).statusBarsPadding().navigationBarsPadding()) {
        Box(Modifier.fillMaxWidth()) {
            io.atmos.weather.ui.IOSSettingsHeader(if (trip?.line == RailMode.Line.HSR) "高鐵模式" else "火車模式", onExit)
            Box(Modifier.align(Alignment.CenterEnd).padding(end = 16.dp).size(42.dp).clip(CircleShape).background(p.surface).clickable(onClickLabel = "浮動視窗", onClick = onFloat),
                contentAlignment = Alignment.Center) { Icon(Icons.Rounded.PictureInPictureAlt, io.atmos.weather.ui.trd("浮動視窗"), tint = p.onSurface) }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            io.atmos.weather.ui.GlassChoiceGroup(listOf("自動判斷", "高鐵", "台鐵"), choice, { choice = it; prefs.edit().putInt("rail_mode_choice", it).apply() })
            // Hero: the next stop, how far along the way there, and when.
            val hsr = trip?.line == RailMode.Line.HSR || (trip == null && forced == RailMode.Line.HSR)
            val tint = if (hsr) Color(0xFFFF8A3D) else Color(0xFF3D8BFF)
            val stopped = trip != null && (speed ?: 0) < 5 && trip.nextKm < .8
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp))
                .background(Brush.linearGradient(listOf(tint.copy(alpha = .30f), tint.copy(alpha = .10f))))
                .padding(18.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IOSIconTile(if (hsr) Icons.Rounded.Train else Icons.Rounded.DirectionsRailway, tint, 40.dp)
                    Spacer(Modifier.width(10.dp))
                    Text(trip?.let { (if (it.line == RailMode.Line.HSR) "高鐵 · " else "台鐵 · ") + it.towardLabel } ?: if (hsr) "高鐵" else "火車",
                        color = p.onSurface, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    if (trip != null && !trip.confident) Text("可能", color = p.onSurfaceVariant, fontSize = 14.sp,
                        modifier = Modifier.clip(RoundedCornerShape(99.dp)).background(p.onSurface.copy(alpha = .08f)).padding(horizontal = 10.dp, vertical = 4.dp))
                }
                Spacer(Modifier.height(14.dp))
                Text(when {
                    !granted -> "需要精確位置"
                    trip == null -> "正在判斷你在哪一班車…"
                    stopped -> "停靠 ${trip.next.name}"
                    else -> "下一站 ${trip.next.name}"
                }, color = p.onSurface, fontSize = 32.sp, lineHeight = 38.sp, fontWeight = FontWeight.Bold)
                Text(trip?.let { t ->
                    val at = java.time.LocalTime.now().plusMinutes(t.nextMinutes.toLong()).format(hm)
                    if (stopped) "列車停靠中" else "約 ${t.nextMinutes} 分鐘 · $at 前後到站"
                } ?: if (forced != null) "開始移動後約 20 秒就會顯示" else "上車後約一分鐘，依定位與速度判斷；也可以在上方直接選高鐵或台鐵",
                    color = p.onSurfaceVariant, fontSize = 15.sp, lineHeight = 21.sp)
                // From the station just passed to the next one.
                if (trip?.previous != null) {
                    val seg = (RailMode.km(trip.previous.lat, trip.previous.lon, trip.next.lat, trip.next.lon) * 1.06).coerceAtLeast(.1)
                    val done by androidx.compose.animation.core.animateFloatAsState((1f - (trip.nextKm / seg).toFloat()).coerceIn(0f, 1f),
                        androidx.compose.animation.core.spring(1f, 60f), label = "rail-progress")
                    Spacer(Modifier.height(14.dp))
                    Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(99.dp)).background(p.onSurface.copy(alpha = .10f))) {
                        Box(Modifier.fillMaxWidth(done).fillMaxHeight().clip(RoundedCornerShape(99.dp)).background(tint))
                    }
                    Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
                        Text(trip.previous.name, color = p.onSurfaceVariant, fontSize = 14.sp, modifier = Modifier.weight(1f))
                        Text(trip.next.name, color = p.onSurface, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            if (!granted) Text("允許位置", color = p.onPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clip(RoundedCornerShape(99.dp))
                .background(p.primary).clickable { ask.launch(Manifest.permission.ACCESS_FINE_LOCATION) }.padding(horizontal = 20.dp, vertical = 10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf((speed?.toString() ?: "—") to "時速 km/h", (trip?.let { "${it.terminalMinutes} 分" } ?: "—") to "到終點",
                    (trip?.let { "%.1f".format(java.util.Locale.US, it.nextKm) } ?: "—") to "距下一站 km").forEach { (v, l) ->
                    Column(Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).background(ThinnOpticalMaterial.surface).padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(v, color = p.onSurface, fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        Text(l, color = p.onSurfaceVariant, fontSize = 14.sp, maxLines = 1)
                    }
                }
            }
            // Weather at the next stop and at the end of the line.
            if (trip != null) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf(Triple("下一站", trip.next.name, weather.getOrNull(0)), Triple("終點", trip.terminal.name, weather.getOrNull(1))).forEach { (label, name, w) ->
                    Row(Modifier.weight(1f).clip(RoundedCornerShape(20.dp)).background(ThinnOpticalMaterial.surface).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (w != null) Image(painterResource(WeatherShareCard.buddy(WidgetWeatherArt.condition(w.code), true)), null, Modifier.size(40.dp))
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text(label, color = p.onSurfaceVariant, fontSize = 14.sp)
                            Text(name, color = p.onSurface, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                            Text(w?.let { "${io.atmos.weather.ui.Temp.of(it.temperature)}°" } ?: "—", color = p.onSurface, fontSize = 15.sp)
                        }
                    }
                }
            }
            // 下車提醒.
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(ThinnOpticalMaterial.surface).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IOSIconTile(Icons.Rounded.NotificationsActive, IOSColors.red, 30.dp); Spacer(Modifier.width(10.dp))
                    Text("下車提醒", color = p.onSurface, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Text(if (target == null) "設定" else "更改", color = p.primary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clip(RoundedCornerShape(99.dp)).clickable { picking = !picking }.padding(horizontal = 10.dp, vertical = 4.dp))
                }
                Text(target?.let { "到 ${it.second} 前約 3 分鐘會響鈴、震動並跳出通知。" } ?: "選擇要下車的車站，快到時會提醒你。", color = p.onSurfaceVariant, fontSize = 14.sp)
                if (target != null) Text("取消提醒", color = p.error, fontSize = 15.sp, modifier = Modifier.clickable { AlightReminder.set(ctx, RailMode.Line.TRA, null); target = null }.padding(vertical = 4.dp))
                if (picking) {
                    val line = trip?.line ?: RailMode.Line.TRA
                    val options = trip?.stops?.map { it.name } ?: (if (line == RailMode.Line.HSR) RailMode.hsr else RailMode.traWest + RailMode.traEast).map { it.name }.distinct()
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        options.forEach { name ->
                            Text(name, color = if (target?.second == name) p.onPrimary else p.onSurface, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.clip(RoundedCornerShape(99.dp)).background(if (target?.second == name) p.primary else p.onSurface.copy(alpha = .07f))
                                    .clickable { AlightReminder.set(ctx, line, name); target = line to name; picking = false }.padding(horizontal = 14.dp, vertical = 8.dp))
                        }
                    }
                }
            }
            // The train's remaining stops (from the timetable when known, else the line's stations).
            val remaining = train?.stops?.let { s ->
                val i = trip?.let { t -> s.indexOfFirst { TrainService.norm(it.station) == TrainService.norm(t.next.name) } } ?: -1
                if (i >= 0) s.drop(i) else s
            }
            if (trip != null) Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(ThinnOpticalMaterial.surface).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(if (remaining != null) "接下來停靠" else "沿線車站", color = p.onSurface, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                (remaining?.map { it.station to (it.arrive ?: it.depart)?.format(hm) } ?: trip.stops.map { it.name to null }).take(14).forEachIndexed { i, (name, at) ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(12.dp).clip(CircleShape).background(if (i == 0) IOSColors.orange else p.onSurface.copy(alpha = .25f)))
                        Spacer(Modifier.width(12.dp))
                        Text(name, color = p.onSurface, fontSize = 16.sp, fontWeight = if (i == 0) FontWeight.Bold else FontWeight.Normal, modifier = Modifier.weight(1f))
                        if (target?.second?.let { TrainService.norm(it) == TrainService.norm(name) } == true) Text("下車", color = IOSColors.red, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        at?.let { Spacer(Modifier.width(8.dp)); Text(it, color = p.onSurfaceVariant, fontSize = 15.sp) }
                    }
                }
            }
            Text("到站時間依定位與車速估算，請以車站與車上廣播為準。", color = p.onSurfaceVariant, fontSize = 14.sp)
        }
    }
}

/** On the 火車、高鐵與駕車模式 page: open 搭車中 and see the 下車提醒. */
@Composable
fun TrainPanel() {
    val ctx = LocalContext.current
    val p = MaterialTheme.colorScheme
    val target = remember { AlightReminder.target(ctx) }
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Brush.verticalGradient(listOf(Color(0xFFFFB25C).copy(alpha = .22f), Color(0xFFFF7A3D).copy(alpha = .12f))))
        .clickable(onClickLabel = "進入搭車模式") { TrainActivity.open(ctx) }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        IOSIconTile(Icons.Rounded.Train, IOSColors.orange, 44.dp); Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text("搭車中（火車・高鐵）", color = p.onSurface, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text(target?.let { "下車提醒：${it.second}" } ?: "辨識班次、下一站與當地天氣、時速，設定下車提醒。", color = p.onSurfaceVariant, fontSize = 14.sp, lineHeight = 19.sp)
        }
        Icon(Icons.Rounded.ChevronRight, null, tint = p.onSurfaceVariant)
    }
}

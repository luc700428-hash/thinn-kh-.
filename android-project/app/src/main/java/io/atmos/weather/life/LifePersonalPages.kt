package io.atmos.weather.life

import android.Manifest
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.atmos.weather.comfort.ComfortStore
import io.atmos.weather.domain.model.WeatherSnapshot
import io.atmos.weather.presentation.home.WeatherShareCard
import io.atmos.weather.ui.*
import io.atmos.weather.ui.AppText as Text
import io.atmos.weather.widgets.WidgetWeatherArt
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID
import kotlin.math.roundToInt

private fun rainColor(p: Int?) = when { p == null -> Color(0xFF8E98A4); p >= 60 -> Color(0xFF3E7FD6); p >= 30 -> Color(0xFF5FA8E8); else -> Color(0xFF5FB39A) }

// ---------------------------------------------------------------- 行事曆天氣

@Composable
internal fun CalendarPageV2() {
    val ctx = LocalContext.current
    val dim = MaterialTheme.colorScheme.onSurfaceVariant
    var allowed by remember { mutableStateOf(CalendarWeather.allowed(ctx)) }
    var rows by remember { mutableStateOf<List<CalendarWeather.Row>?>(null) }
    var done by remember { mutableStateOf(false) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed = it }
    LaunchedEffect(allowed) {
        if (!allowed) return@LaunchedEffect
        val events = CalendarWeather.events(ctx)
        rows = events.map { CalendarWeather.Row(it, null, null) }
        // Fill in place by place, so the list appears at once and the weather arrives as it is found.
        val out = events.map { CalendarWeather.Row(it, null, null) }.toMutableList()
        val here = io.atmos.weather.comfort.ComfortStore.current(ctx)?.let {
            CalendarWeather.Place(io.atmos.weather.location.LocationLabels.clean(it.name), it.coordinate.latitude, it.coordinate.longitude) }
        events.forEachIndexed { i, e ->
            val place = if (e.location.isBlank()) here else CalendarWeather.locate(ctx, e.location) ?: here
            val w = place?.let { LifeSources.weather(ctx, it.name, it.lat, it.lon) }
            out[i] = CalendarWeather.Row(e, place, w?.let { CalendarWeather.forecast(it, e) })
            rows = out.toList()
        }
        done = true
    }
    val list = rows
    val wet = list?.count { (it.forecast?.rain ?: 0) >= 30 } ?: 0
    LifeHero(Color(0xFFFF3B30)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val today = LocalDate.now()
            Column(Modifier.size(84.dp).clip(RoundedCornerShape(20.dp)).background(Color.White), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(io.atmos.weather.ui.localDates("E").format(today), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.fillMaxWidth().background(Color(0xFFFF3B30)).padding(vertical = 3.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                Text("${today.dayOfMonth}", color = Color(0xFF1C1C1E), fontSize = 38.sp, fontWeight = FontWeight.Bold, lineHeight = 44.sp)
            }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(when { !allowed -> "行程旁直接看天氣"; list == null -> "正在讀取行事曆"; list.isEmpty() -> "未來 7 天沒有行程"
                    else -> "未來 7 天 ${list.size} 個行程" }, color = MaterialTheme.colorScheme.onSurface, fontSize = 21.sp, fontWeight = FontWeight.Bold)
                Text(when { !allowed -> "只讀取、不修改你的行事曆"; list.isNullOrEmpty() -> "新增行程後會出現在這裡"
                    wet == 0 -> "都不太會下雨"; else -> "$wet 個行程可能遇到雨，記得帶傘" },
                    color = if (wet > 0) rainColor(60) else dim, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            }
        }
        if (!allowed) {
            Spacer(Modifier.height(14.dp))
            GlassButton(onClick = { ask.launch(Manifest.permission.READ_CALENDAR) }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Rounded.CalendarMonth, null); Spacer(Modifier.width(6.dp)); Text("允許讀取行事曆")
            }
            Text("沒有跳出詢問？到系統設定開啟", color = MaterialTheme.colorScheme.primary, fontSize = 15.sp, modifier = Modifier.clickable {
                runCatching { ctx.startActivity(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }.padding(vertical = 10.dp))
        }
    }
    if (!allowed) {
        // What it will look like: a sample day, so the permission has a clear reason.
        SectionTitle("開啟後會像這樣", Icons.Rounded.Event, IOSColors.red, "範例")
        SamplePreview(listOf(
            Triple("09:30", "客戶簡報" to "信義區 · 降雨 60%，記得帶傘", Triple(Icons.Rounded.Umbrella, Color(0xFF0A84FF), "22°")),
            Triple("14:00", "看牙醫" to "中山區 · 不太會下雨", Triple(Icons.Rounded.WbSunny, Color(0xFFFF9F0A), "26°")),
            Triple("19:00", "家庭聚餐" to "板橋 · 晚上轉涼，帶件外套", Triple(Icons.Rounded.NightsStay, Color(0xFF5E5CE6), "18°"))))
        HowItWorks(listOf(Icons.Rounded.EventAvailable to "只讀取未來 7 天的行程，不會修改", Icons.Rounded.Place to "依行程地點查當時的天氣",
            Icons.Rounded.Alarm to "可為行程設鬧鐘與出門前提醒"))
        Note("資料只留在手機上。")
        return
    }
    // How early the alarm rings before an event.
    var lead by remember { mutableIntStateOf(LifeStore.calendarAlarmLead(ctx)) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("鬧鐘提前", color = MaterialTheme.colorScheme.onSurface, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(end = 10.dp))
        io.atmos.weather.ui.GlassChoiceGroup(listOf("15 分", "30 分", "1 小時", "2 小時"), listOf(15, 30, 60, 120).indexOf(lead),
            { lead = listOf(15, 30, 60, 120)[it]; LifeStore.setCalendarAlarmLead(ctx, lead) })
    }
    val zone = ZoneId.systemDefault()
    list.orEmpty().groupBy { it.event.begin.atZone(zone).toLocalDate() }.forEach { (day, items) ->
        val today = LocalDate.now()
        SectionTitle(when (day) { today -> "今天"; today.plusDays(1) -> "明天"; else -> io.atmos.weather.ui.localDates("M/d（E）","EEE M/d").format(day) },
            Icons.Rounded.Event, IOSColors.red, "${items.size} 個")
        items.forEach { r -> EventCard(r, done, lead) }
    }
    if (list != null && list.isEmpty()) GlassSurface(Modifier.fillMaxWidth()) {
        Body("在行事曆新增行程，就會在這裡看到當時的天氣")
    }
}

@Composable
private fun EventCard(r: CalendarWeather.Row, done: Boolean, lead: Int) {
    val zone = ZoneId.systemDefault()
    val dim = MaterialTheme.colorScheme.onSurfaceVariant
    val f = r.forecast
    val ctx = LocalContext.current
    var open by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().frosted(20.dp).clickable(onClickLabel = "更多動作") { open = !open }.padding(14.dp)) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.width(56.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(if (r.event.allDay) "全天" else DateTimeFormatter.ofPattern("HH:mm").format(r.event.begin.atZone(zone)),
                color = MaterialTheme.colorScheme.onSurface, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            if (!r.event.allDay) Text(DateTimeFormatter.ofPattern("HH:mm").format(r.event.end.atZone(zone)), color = dim, fontSize = 14.sp)
        }
        Box(Modifier.padding(horizontal = 10.dp).width(3.dp).height(46.dp).clip(RoundedCornerShape(2.dp)).background(rainColor(f?.rain)))
        Column(Modifier.weight(1f)) {
            Text(r.event.title, color = MaterialTheme.colorScheme.onSurface, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(if (r.event.location.isBlank()) Icons.Rounded.MyLocation else Icons.Rounded.Place, null, Modifier.size(14.dp), tint = dim)
                Text(r.event.location.ifBlank { r.place?.let { "目前位置 · ${it.name}" } ?: "目前位置" }, color = dim, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text(when { f != null -> CalendarWeather.advice(f); r.place == null && done -> "找不到這個地點"; r.place == null -> "正在查詢地點…"; else -> "預報尚未涵蓋這個時間" },
                color = if (f != null && (f.rain ?: 0) >= 30) rainColor(f.rain) else dim, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        }
        if (f != null) Column(horizontalAlignment = Alignment.CenterHorizontally) {
            f.code?.let { Image(painterResource(WeatherShareCard.buddy(WidgetWeatherArt.condition(it), true)), null, Modifier.size(38.dp)) }
            Text(f.temperature?.let { "${io.atmos.weather.ui.Temp.of(it)}°" } ?: "—", color = MaterialTheme.colorScheme.onSurface, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            f.rain?.let { Text("$it%", color = rainColor(it), fontSize = 14.sp, fontWeight = FontWeight.SemiBold) }
        }
    }
    // Things to do for this event: an alarm before it, directions, a weather reminder.
    androidx.compose.animation.AnimatedVisibility(open, enter = androidx.compose.animation.expandVertically(androidx.compose.animation.core.spring(.8f, 380f)) + androidx.compose.animation.fadeIn(),
        exit = androidx.compose.animation.shrinkVertically(androidx.compose.animation.core.spring(1f, 500f)) + androidx.compose.animation.fadeOut()) {
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val ring = r.event.begin.minusSeconds(lead * 60L).atZone(zone)
            EventAction(Icons.Rounded.Alarm, "設鬧鐘", Modifier.weight(1f)) {
                runCatching { ctx.startActivity(Intent(android.provider.AlarmClock.ACTION_SET_ALARM)
                    .putExtra(android.provider.AlarmClock.EXTRA_HOUR, ring.hour).putExtra(android.provider.AlarmClock.EXTRA_MINUTES, ring.minute)
                    .putExtra(android.provider.AlarmClock.EXTRA_MESSAGE, r.event.title + (f?.let { " · " + CalendarWeather.advice(it) } ?: ""))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }
            if (r.event.location.isNotBlank()) EventAction(Icons.Rounded.Directions, "導航", Modifier.weight(1f)) {
                runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(CalendarWeather.cleanPlace(r.event.location)))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }
            EventAction(Icons.Rounded.NotificationsActive, "出門前提醒", Modifier.weight(1f)) {
                LifeStore.addEventReminder(ctx, r.event.id, r.event.title, r.event.begin.toEpochMilli() - lead * 60_000L, f?.let { CalendarWeather.advice(it) })
                android.widget.Toast.makeText(ctx, "會在 ${DateTimeFormatter.ofPattern("M/d HH:mm").format(ring)} 提醒你", android.widget.Toast.LENGTH_SHORT).show()
            }
        }
    }
    }
}

@Composable private fun EventAction(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, modifier: Modifier, onClick: () -> Unit) {
    Column(modifier.clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.primary.copy(alpha = .12f)).clickable(onClick = onClick)
        .padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
        Text(label, color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp, maxLines = 1)
    }
}

// ---------------------------------------------------------------- 自訂天氣規則

private fun metricIcon(m: WeatherRules.Metric) = when (m.group) {
    "雨" -> (if (m == WeatherRules.Metric.THUNDER) Icons.Rounded.Thunderstorm else if (m == WeatherRules.Metric.SNOW) Icons.Rounded.AcUnit else Icons.Rounded.Umbrella) to IOSColors.blue
    "溫度" -> (if (m == WeatherRules.Metric.LOW || m == WeatherRules.Metric.FEELS_LOW || m == WeatherRules.Metric.COOLING) Icons.Rounded.AcUnit else Icons.Rounded.Thermostat) to
        (if (m == WeatherRules.Metric.LOW || m == WeatherRules.Metric.FEELS_LOW || m == WeatherRules.Metric.COOLING) IOSColors.cyan else IOSColors.orange)
    "風" -> Icons.Rounded.Air to IOSColors.teal
    "陽光" -> Icons.Rounded.WbSunny to IOSColors.yellow
    else -> (if (m == WeatherRules.Metric.HUMIDITY) Icons.Rounded.WaterDrop else Icons.Rounded.Masks) to IOSColors.green
}

@Composable
internal fun RulesPageV2() {
    val ctx = LocalContext.current
    val dim = MaterialTheme.colorScheme.onSurfaceVariant
    var rules by remember { mutableStateOf(LifeStore.rules(ctx)) }
    var editing by remember { mutableStateOf<WeatherRules.Rule?>(null) }
    var results by remember { mutableStateOf<Map<String, WeatherRules.Verdict?>>(emptyMap()) }
    var added by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    fun save(next: List<WeatherRules.Rule>) { rules = next; LifeStore.setRules(ctx, next) }
    val active = rules.filter { it.enabled }
    val next = remember(rules) {
        val now = java.time.ZonedDateTime.now()
        active.mapNotNull { r -> io.atmos.weather.comfort.ComfortScheduler.next(now, r.hour, r.minute, r.weekdays)?.let { it to r } }.minByOrNull { it.first }
    }
    LifeHero(IOSColors.indigo) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            LevelTile("${active.size}", IOSColors.indigo, 84.dp, small = "條啟用")
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(if (rules.isEmpty()) "讓天氣自動提醒你" else "下一次檢查", color = dim, fontSize = 14.sp)
                Text(next?.let { (t, r) -> "${io.atmos.weather.ui.localDates("E HH:mm","EEE HH:mm").format(t)} · ${r.name}" } ?: "選一個範本或自己組合",
                    color = MaterialTheme.colorScheme.onSurface, fontSize = 19.sp, fontWeight = FontWeight.Bold, lineHeight = 25.sp)
            }
        }
    }
    if (active.isNotEmpty()) NotifyBanner()
    if (rules.isNotEmpty()) SectionTitle("我的規則", Icons.Rounded.AutoAwesome, IOSColors.indigo, "${rules.size} 條")
    rules.forEach { r ->
        Column(Modifier.fillMaxWidth().frosted(20.dp).padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).clickable { editing = r }) {
                    Text("${r.icon} ${r.name}".trim(), color = MaterialTheme.colorScheme.onSurface, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                    Text(describeWhen(r) + " · " + r.match.label + " → " + r.actions.joinToString("、") { it.label }, color = dim, fontSize = 14.sp)
                }
                GlassSwitch(r.enabled, { on -> save(rules.map { if (it.id == r.id) it.copy(enabled = on) else it }) })
            }
            Spacer(Modifier.height(8.dp))
            @OptIn(ExperimentalLayoutApi::class)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                r.conditions.forEach { c ->
                    val (icon, tint) = metricIcon(c.metric)
                    Row(Modifier.frosted(99.dp, tint).padding(start = 6.dp, end = 11.dp, top = 5.dp, bottom = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                        IOSIconTile(icon, tint, 20.dp); Spacer(Modifier.width(6.dp))
                        Text(WeatherRules.conditionText(c), color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }
            if (r.message.isNotBlank()) { Spacer(Modifier.height(6.dp)); Text("→ ${r.message}", color = MaterialTheme.colorScheme.onSurface, fontSize = 15.sp) }
            results[r.id]?.let { v ->
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth().frosted(14.dp, if (v.fires) Color(0xFF34C759) else Color(0xFF8E98A4)).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(if (v.fires) Icons.Rounded.CheckCircle else Icons.Rounded.Cancel, null, tint = if (v.fires) Color(0xFF34C759) else dim)
                    Spacer(Modifier.width(8.dp))
                    Column { Text(if (v.fires) "現在條件成立，到時會通知" else "現在條件不成立，不會通知", color = MaterialTheme.colorScheme.onSurface, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        Text(v.explanation, color = dim, fontSize = 14.sp, lineHeight = 19.sp) }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 8.dp)) {
                GlassOutlinedButton(onClick = {
                    scope.launch {
                        val c = ComfortStore.current(ctx)
                        val w = c?.let { LifeSources.weather(ctx, it.name, it.coordinate.latitude, it.coordinate.longitude) }
                        results = results + (r.id to w?.let { WeatherRules.evaluate(r, it, LocalDate.now(), ZoneId.systemDefault()) })
                        // Testing also plays the actions (so you hear the voice and feel the vibration).
                        results[r.id]?.takeIf { it.fires }?.let { v -> RuleActions.run(ctx, r, v) }
                    }
                }) { Icon(Icons.Rounded.PlayArrow, null); Spacer(Modifier.width(4.dp)); Text("立即測試") }
                GlassOutlinedButton(onClick = { editing = r }) { Icon(Icons.Rounded.Edit, null); Spacer(Modifier.width(4.dp)); Text("編輯") }
                GlassOutlinedButton(onClick = { save(rules.filter { it.id != r.id }) }) { Icon(Icons.Rounded.Delete, null, tint = ThinnDesignTokens.critical) }
            }
        }
    }
    GlassButton(onClick = { editing = WeatherRules.Rule(UUID.randomUUID().toString(), "我的規則", 127, 20, 0, WeatherRules.Period.TOMORROW,
        listOf(WeatherRules.Condition(WeatherRules.Metric.RAIN, WeatherRules.Op.BELOW, 30.0)), "明天適合出門") }, modifier = Modifier.fillMaxWidth()) {
        Icon(Icons.Rounded.Add, null); Spacer(Modifier.width(6.dp)); Text("自己組合一條規則")
    }
    SectionTitle("一鍵範本", Icons.Rounded.Bolt, IOSColors.orange)
    WeatherRules.templates().forEach { t ->
        val has = rules.any { it.name == t.name }
        val (icon, tint) = metricIcon(t.conditions.first().metric)
        Row(Modifier.fillMaxWidth().frosted(18.dp).iosJellyPress().clickable(enabled = !has) {
            save(rules + t.copy(id = UUID.randomUUID().toString())); added = "已加入「${t.name}」，到時間會自動檢查。"
        }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            IOSIconTile(icon, tint, 34.dp); Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(t.name, color = MaterialTheme.colorScheme.onSurface, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                Text(describe(t), color = dim, fontSize = 14.sp, lineHeight = 19.sp)
            }
            Icon(if (has) Icons.Rounded.CheckCircle else Icons.Rounded.AddCircle, if (has) "已加入" else "加入", tint = if (has) Color(0xFF34C759) else MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
        }
    }
    if (added.isNotEmpty()) Note(added)
    editing?.let { r -> RuleEditor(r, onDismiss = { editing = null }) { saved ->
        save(if (rules.any { it.id == saved.id }) rules.map { if (it.id == saved.id) saved else it } else rules + saved); editing = null
    } }
}

private fun describeWhen(r: WeatherRules.Rule): String {
    val days = if (r.weekdays == 127) "每天" else "每週" + weekNames.indices.filter { r.weekdays and (1 shl it) != 0 }.joinToString("") { weekNames[it] }
    return if (r.trigger == WeatherRules.Trigger.WATCH) "$days 隨時留意${r.period.label}" else "$days ${"%02d:%02d".format(r.hour, r.minute)} 檢查${r.period.label}"
}

// ---------------------------------------------------------------- 家人天氣關懷

@Composable
internal fun FamilyPageV2() {
    val ctx = LocalContext.current
    val dim = MaterialTheme.colorScheme.onSurfaceVariant
    var people by remember { mutableStateOf(LifeStore.family(ctx)) }
    var adding by remember { mutableStateOf(false) }
    val weather = remember { mutableStateMapOf<String, WeatherSnapshot?>() }
    val worries = remember { mutableStateMapOf<String, List<FamilyCare.Concern>>() }
    LaunchedEffect(people) {
        val now = Instant.now()
        val alerts = LifeSources.alerts(ctx).filter { it.activeAt(now) && it.author.contains("氣象署") }
        people.forEach { p ->
            val w = LifeSources.weather(ctx, p.place, p.lat, p.lon)
            weather[p.id] = w
            val county = LifeSources.county(p.place)
            worries[p.id] = w?.let { FamilyCare.concerns(p, it, alerts.filter { a -> NcdrFeed.mentions(a, county) }.map { a -> a.category + "特報" }) } ?: emptyList()
        }
    }
    val needCare = people.count { worries[it.id].orEmpty().isNotEmpty() }
    LifeHero(IOSColors.pink) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (people.isNotEmpty()) CountyStatusMap({ null }, Modifier.width(110.dp).height(160.dp),
                people.map { Offset(it.lon.toFloat(), it.lat.toFloat()) to (if (worries[it.id].orEmpty().isEmpty()) Color(0xFF34C759) else Color(0xFFFF3B30)) },
                description = "家人所在地圖")
            else LevelTile("❤", IOSColors.pink, 84.dp)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(if (people.isEmpty()) "關心家人那裡的天氣" else if (needCare == 0) "家人那裡天氣都平穩" else "$needCare 位家人那裡要留意",
                    color = MaterialTheme.colorScheme.onSurface, fontSize = 21.sp, fontWeight = FontWeight.Bold, lineHeight = 27.sp)
                Text(if (people.isEmpty()) "豪雨、強風、驟降 8°、寒冷或高溫時提醒你，還能一鍵傳關心小卡到 LINE。"
                    else "${people.size} 位家人 · 綠點平穩、紅點要留意", color = dim, fontSize = 14.sp, lineHeight = 19.sp)
            }
        }
    }
    if (people.isNotEmpty()) NotifyBanner()
    if (people.isEmpty()) {
        SectionTitle("加入後會像這樣", Icons.Rounded.Favorite, IOSColors.pink, "範例")
        SamplePreview(listOf(
            Triple("媽媽", "高雄市" to "下午高溫 34°，提醒多喝水", Triple(Icons.Rounded.WbSunny, Color(0xFFFF9F0A), "34°")),
            Triple("爸爸", "花蓮縣" to "豪雨特報，出門小心", Triple(Icons.Rounded.Thunderstorm, Color(0xFFFF453A), "21°")),
            Triple("阿嬤", "南投縣" to "明早驟降 8°，記得加衣", Triple(Icons.Rounded.AcUnit, Color(0xFF64D2FF), "12°"))), avatars = true)
        HowItWorks(listOf(Icons.Rounded.PersonAdd to "加入家人與他們所在的地方", Icons.Rounded.NotificationsActive to "豪雨、強風、驟降或高溫時通知你",
            Icons.Rounded.Send to "一鍵把關心小卡傳到 LINE"))
    }
    people.forEach { p -> FamilyCardV2(p, weather[p.id], worries[p.id].orEmpty(), loading = !weather.containsKey(p.id)) {
        people = people.filter { it.id != p.id }; LifeStore.setFamily(ctx, people)
    } }
    GlassButton(onClick = { adding = true }, modifier = Modifier.fillMaxWidth()) {
        Icon(Icons.Rounded.PersonAdd, null); Spacer(Modifier.width(6.dp)); Text("新增家人")
    }
    if (adding) AddFamilySheet(onDismiss = { adding = false }) { p -> people = people + p; LifeStore.setFamily(ctx, people); adding = false }
}

@Composable
private fun FamilyCardV2(p: FamilyCare.Person, w: WeatherSnapshot?, concerns: List<FamilyCare.Concern>, loading: Boolean, onRemove: () -> Unit) {
    val ctx = LocalContext.current
    val dim = MaterialTheme.colorScheme.onSurfaceVariant
    var confirm by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().frosted(22.dp, if (concerns.isNotEmpty()) Color(0xFFFF3B30) else null).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(48.dp).clip(RoundedCornerShape(99.dp)).background(IOSColors.pink.copy(alpha = .18f)), contentAlignment = Alignment.Center) {
                Text(p.nickname.ifBlank { p.relation }.take(1), color = IOSColors.pink, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(p.nickname.ifBlank { p.relation }, color = MaterialTheme.colorScheme.onSurface, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.width(6.dp)); Badge(p.relation, IOSColors.pink)
                }
                Text(p.place, color = dim, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (w != null) {
                Image(painterResource(WeatherShareCard.buddy(w.condition, w.isDay)), null, Modifier.size(44.dp))
                Text("${io.atmos.weather.ui.Temp.of(w.temperatureC)}°", color = MaterialTheme.colorScheme.onSurface, fontSize = 30.sp, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.height(10.dp))
        when {
            loading -> Note("正在取得那裡的天氣…")
            w == null -> Note("暫時取不到那裡的天氣。")
            concerns.isEmpty() -> InsightTiles(Triple("高／低", "${w.maxTempC?.let{io.atmos.weather.ui.Temp.of(it)} ?: "—"}°/${w.minTempC?.let{io.atmos.weather.ui.Temp.of(it)} ?: "—"}°", "今天"),
                Triple("降雨", w.nextHourRainProbabilityPct?.let { "$it%" } ?: "—", "下一小時"), Triple("狀態", "平穩", "不用擔心"))
            else -> concerns.forEach { c ->
                Row(Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.Top) {
                    Icon(Icons.Rounded.Warning, null, Modifier.size(18.dp), tint = Color(0xFFFF3B30)); Spacer(Modifier.width(6.dp))
                    Column { Text(c.title, color = MaterialTheme.colorScheme.onSurface, fontSize = 16.sp, fontWeight = FontWeight.SemiBold); Text(c.detail, color = dim, fontSize = 14.sp, lineHeight = 19.sp) }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            GlassButton(onClick = {
                val weather = w ?: return@GlassButton
                val msg = FamilyCare.careMessage(p, weather, concerns.firstOrNull())
                LifeCards.sendCare(ctx, LifeCards.careCard(ctx, p, weather, msg), msg)
            }, enabled = w != null, modifier = Modifier.weight(1f)) {
                Icon(Icons.Rounded.Favorite, null); Spacer(Modifier.width(6.dp)); Text("傳送關心小卡")
            }
            GlassIconButton(onClick = { confirm = true }) { Icon(Icons.Rounded.Delete, io.atmos.weather.ui.trd("移除"), tint = ThinnDesignTokens.critical) }
        }
        if (confirm) Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("確定移除 ${p.nickname.ifBlank { p.relation }}？", color = MaterialTheme.colorScheme.onSurface, fontSize = 15.sp, modifier = Modifier.weight(1f))
            Text("取消", color = MaterialTheme.colorScheme.primary, fontSize = 15.sp, modifier = Modifier.clickable { confirm = false }.padding(8.dp))
            Text("移除", color = ThinnDesignTokens.critical, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.clickable(onClick = io.atmos.weather.haptics.snapped(onRemove)).padding(8.dp))
        }
    }
}

// ---------------------------------------------------------------- 火車、高鐵與駕車模式

@Composable
internal fun TransitPageV2() {
    val ctx = LocalContext.current
    val p = MaterialTheme.colorScheme
    var driving by remember { mutableStateOf(LifeStore.drivingCard(ctx)) }
    val target = remember { io.atmos.weather.transit.AlightReminder.target(ctx) }
    // Two large doors: on a train, or driving. Each says what it shows before you open it.
    @Composable fun Door(title: String, line: String, chips: List<String>, icon: androidx.compose.ui.graphics.vector.ImageVector,
                         colors: List<Color>, dark: Boolean, label: String, onOpen: () -> Unit) {
        val ink = if (dark) Color.White else p.onSurface
        Column(Modifier.fillMaxWidth().iosJellyPress().clip(RoundedCornerShape(26.dp)).background(Brush.linearGradient(colors))
            .clickable(onClickLabel = label, onClick = onOpen).padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(52.dp).clip(RoundedCornerShape(16.dp)).background(Color.White.copy(alpha = if (dark) .14f else .55f)), contentAlignment = Alignment.Center) {
                    Icon(icon, null, tint = if (dark) Color.White else colors.last().copy(alpha = 1f), modifier = Modifier.size(30.dp))
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(title, color = ink, fontSize = 21.sp, fontWeight = FontWeight.Bold)
                    Text(line, color = ink.copy(alpha = .75f), fontSize = 14.sp, lineHeight = 19.sp)
                }
                Icon(Icons.Rounded.ChevronRight, null, tint = ink.copy(alpha = .7f))
            }
            Spacer(Modifier.height(12.dp))
            @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
            androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                chips.forEach { c ->
                    Text(c, color = ink, fontSize = 14.sp, modifier = Modifier.clip(RoundedCornerShape(99.dp))
                        .background(Color.White.copy(alpha = if (dark) .12f else .45f)).padding(horizontal = 10.dp, vertical = 5.dp))
                }
            }
        }
    }
    Door("搭車中", target?.let { "下車提醒：${it.second}" } ?: "高鐵與台鐵：下一站、到站時間、沿線天氣",
        listOf("自動判斷車種", "下一站與進度", "下車提醒", "浮動視窗"), Icons.Rounded.Train,
        listOf(Color(0xFFFFD3A6), Color(0xFFFF9A5A)), false, "進入搭車模式") { io.atmos.weather.transit.TrainActivity.open(ctx) }
    Door("駕車模式", "大字顯示前方路段的雨、時速與測速照相", listOf("前方 15・45 分鐘降雨", "測速提醒", "小地圖", "全程免點按"),
        Icons.Rounded.DirectionsCar, listOf(Color(0xFF2A2F3A), Color(0xFF0E1015)), true, "進入駕車模式") { io.atmos.weather.transit.DrivingActivity.open(ctx) }
    SectionTitle("自動辨識", Icons.Rounded.Info, IOSColors.blue)
    GlassSurface(Modifier.fillMaxWidth()) {
        listOf(Triple(Icons.Rounded.Train, IOSColors.orange, "高鐵" to "時速曾達 150 公里以上，或沿高鐵線行駛"),
            Triple(Icons.Rounded.DirectionsRailway, IOSColors.blue, "台鐵" to "時速 30–145 公里，沿台鐵路線前進"),
            Triple(Icons.Rounded.DirectionsCar, IOSColors.green, "開車" to "離鐵路 1.2 公里以上、時速 20–150 公里")).forEachIndexed { i, (icon, tint, t) ->
            if (i > 0) Box(Modifier.padding(start = 46.dp).fillMaxWidth().height(.5.dp).background(p.onSurface.copy(alpha = .10f)))
            Row(Modifier.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                IOSIconTile(icon, tint, 32.dp); Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(t.first, color = p.onSurface, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    Text(t.second, color = p.onSurfaceVariant, fontSize = 14.sp, lineHeight = 19.sp)
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text("判斷不對時，在「搭車中」上方直接選高鐵或台鐵，馬上準確。", color = p.onSurfaceVariant, fontSize = 14.sp, lineHeight = 19.sp)
    }
    GlassSurface(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("天氣頁顯示駕車卡片", color = p.onSurface, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                Text("開車時，天氣頁上方自動出現前方路段的天氣。", color = p.onSurfaceVariant, fontSize = 14.sp, lineHeight = 19.sp)
            }
            GlassSwitch(driving, { driving = it; LifeStore.setDrivingCard(ctx, it) })
        }
    }
}


/** A sample list for an empty page: three rows, each with a leading label, two lines and a weather chip. */
@Composable
internal fun SamplePreview(rows: List<Triple<String, Pair<String, String>, Triple<androidx.compose.ui.graphics.vector.ImageVector, Color, String>>>, avatars: Boolean = false) {
    val p = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(p.surface).padding(vertical = 4.dp)) {
        rows.forEachIndexed { i, (lead, text, chip) ->
            if (i > 0) Box(Modifier.padding(start = 76.dp).fillMaxWidth().height(.5.dp).background(p.onSurface.copy(alpha = .08f)))
            Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                if (avatars) Box(Modifier.size(46.dp).clip(RoundedCornerShape(99.dp)).background(Brush.linearGradient(listOf(chip.second.copy(alpha = .35f), chip.second.copy(alpha = .15f)))),
                    contentAlignment = Alignment.Center) { Text(lead.take(1), color = p.onSurface, fontSize = 19.sp, fontWeight = FontWeight.Bold) }
                else Text(lead, color = p.onSurface, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(52.dp))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(if (avatars) lead + " · " + text.first else text.first, color = p.onSurface, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    Text(text.second, color = p.onSurfaceVariant, fontSize = 14.sp, lineHeight = 19.sp)
                }
                Row(Modifier.clip(RoundedCornerShape(99.dp)).background(chip.second.copy(alpha = .14f)).padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Icon(chip.first, null, tint = chip.second, modifier = Modifier.size(16.dp)); Spacer(Modifier.width(4.dp))
                    Text(chip.third, color = p.onSurface, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

/** Three numbered steps with icons: how a feature works, before it has anything to show. */
@Composable
internal fun HowItWorks(steps: List<Pair<androidx.compose.ui.graphics.vector.ImageVector, String>>) {
    val p = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(p.surface).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        steps.forEachIndexed { i, (icon, text) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(p.primary.copy(alpha = .12f)), contentAlignment = Alignment.Center) {
                    Icon(icon, null, tint = p.primary, modifier = Modifier.size(19.dp))
                }
                Spacer(Modifier.width(12.dp))
                Text("${i + 1}", color = p.primary, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(16.dp))
                Text(text, color = p.onSurface, fontSize = 15.sp, lineHeight = 21.sp, modifier = Modifier.weight(1f))
            }
        }
    }
}

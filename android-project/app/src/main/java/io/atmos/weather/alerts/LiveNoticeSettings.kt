package io.atmos.weather.alerts

import io.atmos.weather.ui.appleFace
import io.atmos.weather.ui.iosJellyPress
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material.icons.rounded.Umbrella
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.Masks
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.atmos.weather.comfort.ComfortMessages
import io.atmos.weather.comfort.ComfortScheduler
import io.atmos.weather.comfort.ComfortStore
import io.atmos.weather.notifications.DoNotDisturb
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import io.atmos.weather.ui.AppText as Text

/**
 * What 即時通知 has shown lately, so the page can say what already happened today: the notices
 * that have ended stay listed for two days (newest first, at most thirty).
 */
object LiveNoticeHistory {
    data class Entry(val id: String, val kind: LiveNotices.Kind, val title: String, val sentence: String, val startsAt: Instant, val endsAt: Instant?)

    private fun p(ctx: Context) = ctx.getSharedPreferences("thinn_live_notices", Context.MODE_PRIVATE)

    fun read(ctx: Context): List<Entry> = runCatching {
        val a = JSONArray(p(ctx).getString("history", "[]"))
        (0 until a.length()).mapNotNull { i ->
            val o = a.getJSONObject(i)
            runCatching {
                Entry(o.getString("id"), LiveNotices.Kind.valueOf(o.getString("kind")), o.getString("title"), o.optString("sentence"),
                    Instant.ofEpochMilli(o.getLong("start")), o.optLong("end", 0L).takeIf { it > 0 }?.let(Instant::ofEpochMilli))
            }.getOrNull()
        }
    }.getOrDefault(emptyList())

    /** Adds what is showing now; the same notice (same id, same start day) is kept once. */
    fun merge(old: List<Entry>, shown: List<LiveNotices.Notice>, now: Instant): List<Entry> {
        val fresh = shown.map { Entry(it.id, it.kind, it.title, it.sentence, it.startsAt, it.endsAt) }
        fun key(e: Entry) = e.id + "@" + e.startsAt.epochSecond / 86_400
        val byKey = LinkedHashMap<String, Entry>()
        (fresh + old).forEach { e -> if (key(e) !in byKey) byKey[key(e)] = e }
        return byKey.values.filter { it.startsAt.isAfter(now.minusSeconds(2 * 86_400L)) }
            .sortedByDescending { it.startsAt }.take(30)
    }

    fun record(ctx: Context, shown: List<LiveNotices.Notice>, now: Instant) {
        if (shown.isEmpty()) return
        val merged = merge(read(ctx), shown, now)
        val a = JSONArray()
        merged.forEach { e ->
            a.put(JSONObject().put("id", e.id).put("kind", e.kind.name).put("title", e.title).put("sentence", e.sentence)
                .put("start", e.startsAt.toEpochMilli()).put("end", e.endsAt?.toEpochMilli() ?: 0L))
        }
        p(ctx).edit().putString("history", a.toString()).apply()
    }

    /** Past notices: not showing any more. */
    fun past(all: List<Entry>, showing: List<LiveNotices.Notice>, now: Instant): List<Entry> {
        val live = showing.map { it.id }.toSet()
        return all.filter { it.id !in live && (it.endsAt?.isBefore(now) ?: it.startsAt.isBefore(now.minusSeconds(3600))) }
    }
}

private val Ink = Color(0xFFFFFFFF)
private val Soft = Color(0xB3FFFFFF)
private val Faint = Color(0x80FFFFFF)

@Composable
private fun Group(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 10.dp)) {
        Text(title, color = Soft, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 6.dp, bottom = 8.dp))
        val shape = RoundedCornerShape(22.dp)
        Column(Modifier.fillMaxWidth().clip(shape).background(Color.White.copy(alpha = .10f)).padding(vertical = 4.dp), content = content)
    }
}

@Composable
private fun Hair() = Box(Modifier.padding(start = 56.dp).fillMaxWidth().height(.5.dp).background(Color.White.copy(alpha = .14f)))

@Composable
private fun SwitchRow(icon: ImageVector, tint: Color, title: String, note: String?, on: Boolean, tag: String, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClickLabel = title) { onChange(!on) }.padding(horizontal = 14.dp, vertical = 11.dp)
        .testTag(tag), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(30.dp).clip(RoundedCornerShape(9.dp)).background(tint), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = Color.White, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = Ink, fontSize = 16.sp)
            note?.let { Text(it, color = Faint, fontSize = 14.sp, lineHeight = 19.sp) }
        }
        Spacer(Modifier.width(8.dp))
        io.atmos.weather.ui.GlassSwitch(on, onChange)
    }
}

/** A row of choices, as pills: the chosen one is filled. */
@Composable
private fun ChoiceRow(title: String, options: List<String>, chosen: Int, enabled: Boolean = true, tag: String, onPick: (Int) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp).testTag(tag)) {
        Text(title, color = if (enabled) Ink else Faint, fontSize = 16.sp)
        Spacer(Modifier.height(8.dp))
        // Wraps to a second line with a big system font rather than cutting words off.
        @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEachIndexed { i, label ->
                val on = i == chosen
                Box(Modifier.iosJellyPress().appleFace(if (on) Color.White else Color.White.copy(alpha = .12f), dark = !on)
                    .clickable(enabled = enabled, onClickLabel = label) { onPick(i) }
                    .semantics { role = Role.RadioButton; selected = on; contentDescription = "$title：$label" }
                    .padding(horizontal = 14.dp, vertical = 8.dp)) {
                    Text(label, color = if (on) Color(0xFF14243A) else if (enabled) Ink else Faint, fontSize = 15.sp,
                        fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal)
                }
            }
        }
    }
}

/**
 * r123: a time setting showing its value; a tap opens the shared wheel (the same drums as the
 * alarm) to change it.
 */
@Composable
private fun WheelRow(title: String, value: String, enabled: Boolean = true, tag: String, onOpen: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(enabled = enabled, onClickLabel = title) { onOpen() }
        .padding(horizontal = 14.dp, vertical = 13.dp).testTag(tag), verticalAlignment = Alignment.CenterVertically) {
        Text(title, color = if (enabled) Ink else Faint, fontSize = 16.sp, modifier = Modifier.weight(1f))
        Text(value, color = if (enabled) Soft else Faint, fontSize = 16.sp)
        Spacer(Modifier.width(6.dp))
        Text("›", color = Faint, fontSize = 20.sp)
    }
}

/** How a length of time reads: 「25 分鐘」, or 「3 小時」 from an hour up. */
internal fun minutesLabel(m: Int): String = if (m >= 60 && m % 60 == 0) "${m / 60} 小時" else "$m 分鐘"

/** One wheel of lengths of time, in the shared form sheet. */
@Composable
private fun MinutesSheet(title: String, values: List<Int>, value: Int, onDismiss: () -> Unit, onDone: (Int) -> Unit) {
    var index by remember { mutableIntStateOf(values.indexOf(value).takeIf { it >= 0 } ?: values.indices.minBy { kotlin.math.abs(values[it] - value) }) }
    io.atmos.weather.ui.IOSFormSheet(title, onDismiss = onDismiss, onDone = { onDone(values[index]) }) {
        io.atmos.weather.ui.IOSWheelRow {
            io.atmos.weather.ui.IOSDrumColumn(index, values.size, { index = it }, Modifier.weight(1f), title, wrap = false,
                display = { minutesLabel(values[it]) })
        }
    }
}

/** A clock time on the alarm's hour:minute wheel, in the shared form sheet. */
@Composable
private fun ClockSheet(title: String, time: java.time.LocalTime, onDismiss: () -> Unit, off: () -> Unit, onDone: (java.time.LocalTime) -> Unit) {
    var hour by remember { mutableIntStateOf(time.hour) }
    var minute by remember { mutableIntStateOf(time.minute) }
    io.atmos.weather.ui.IOSFormSheet(title, onDismiss = onDismiss, onDone = { onDone(java.time.LocalTime.of(hour, minute)) }) {
        io.atmos.weather.ui.IOSClockDrums(hour, minute, { hour = it }, { minute = it })
        QuietOffButton(off)
    }
}

/** At the foot of the quiet hours' wheels: no quiet hours at all. */
@Composable
internal fun QuietOffButton(off: () -> Unit) {
    val p = androidx.compose.material3.MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().iosJellyPress().appleFace(io.atmos.weather.ui.plainFace()).clickable(onClickLabel = "關閉勿擾模式") { off() }.testTag("quiet-off").padding(16.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        Icon(androidx.compose.material.icons.Icons.Rounded.NotificationsActive, null, tint = Color(0xFFFF9F0A), modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text("關閉勿擾模式", color = p.onSurface, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
    }
}

private fun clock(t: java.time.LocalTime) = "%02d:%02d".format(t.hour, t.minute)

/**
 * 通知設定 at the foot of 即時通知: whether, how early, how heavy and how often rain is announced,
 * the 「雨快停了」 notice, the other weather notices, and the quiet hours.
 */
@Composable
internal fun LiveNoticeSettingsSection() {
    val ctx = LocalContext.current
    var smart by remember { mutableStateOf(ComfortStore.smart(ctx)) }
    var rain by remember { mutableStateOf(ComfortStore.rainPrefs(ctx)) }
    var quiet by remember { mutableStateOf(ComfortStore.quiet(ctx)) }
    var quietOn by remember { mutableStateOf(ComfortStore.quietOn(ctx)) }
    fun turnQuiet(on: Boolean) { quietOn = on; ComfortStore.setQuietOn(ctx, on); if (!on) runCatching { ComfortScheduler.checkNow(ctx) } }
    var editing by remember { mutableStateOf<String?>(null) }
    fun setSmart(s: ComfortMessages.Smart, on: Boolean) { ComfortStore.setSmart(ctx, s, on); smart = ComfortStore.smart(ctx) }
    fun setRain(r: ComfortRain) { rain = r; ComfortStore.setRainPrefs(ctx, r) }
    val rainOn = ComfortMessages.Smart.RAIN_SOON in smart
    // r123: every time here is set on the same wheel: 1–60 minutes (the gap also 2–12 hours).
    val minutes = (1..60).toList()
    val gaps = (1..60).toList() + (2..12).map { it * 60 }
    Group("降雨通知") {
        SwitchRow(androidx.compose.material.icons.Icons.Rounded.Umbrella, Color(0xFF2F7BF5), "快下雨時通知我",
            "依每 15 分鐘的降雨預報，在雨開始前提醒。", rainOn, "live-setting-rain") { setSmart(ComfortMessages.Smart.RAIN_SOON, it) }
        Hair()
        WheelRow("提前多久", minutesLabel(rain.leadMinutes), rainOn, "live-setting-lead") { editing = "lead" }
        ChoiceRow("哪種雨要通知", listOf("任何雨", "明顯的雨以上", "只有大雨"), rain.level, rainOn, "live-setting-level") {
            setRain(rain.copy(level = it))
        }
        WheelRow("兩次通知至少相隔", minutesLabel(rain.gapMinutes), rainOn, "live-setting-gap") { editing = "gap" }
        Hair()
        SwitchRow(androidx.compose.material.icons.Icons.Rounded.WbSunny, Color(0xFFFF9F0A), "雨快停時通知我",
            "正在下雨、${rain.stopMinutes} 分鐘內會停時提醒。", rain.stopAlert, "live-setting-stop") { setRain(rain.copy(stopAlert = it)) }
        WheelRow("雨停前多久提醒", minutesLabel(rain.stopMinutes), rain.stopAlert, "live-setting-stop-minutes") { editing = "stop" }
    }
    BackgroundCare()
    Group("警特報類型") { WarningChoiceRows() }
    Group("其他天氣通知") {
        SwitchRow(androidx.compose.material.icons.Icons.Rounded.Masks, Color(0xFF8E5CF7), "空氣品質不良", null,
            ComfortMessages.Smart.AIR_BAD in smart, "live-setting-air") { setSmart(ComfortMessages.Smart.AIR_BAD, it) }
        Hair()
        SwitchRow(androidx.compose.material.icons.Icons.Rounded.WbSunny, Color(0xFFFFB300), "紫外線過量", null,
            ComfortMessages.Smart.UV_HIGH in smart, "live-setting-uv") { setSmart(ComfortMessages.Smart.UV_HIGH, it) }
        Hair()
        SwitchRow(androidx.compose.material.icons.Icons.Rounded.Thermostat, Color(0xFFFF453A), "溫差變化大", null,
            ComfortMessages.Smart.TEMP_SWING in smart, "live-setting-swing") { setSmart(ComfortMessages.Smart.TEMP_SWING, it) }
    }
    Group("勿擾時段") {
        SwitchRow(androidx.compose.material.icons.Icons.Rounded.Bedtime, Color(0xFF5E5CE6), "勿擾模式",
            if (quietOn && ComfortMessages.quiet(java.time.LocalTime.now(), quiet.first, quiet.second)) "現在是勿擾時段，下雨也不會通知。" else if (quietOn) null else "整天都會通知，半夜也會。", quietOn, "live-setting-quiet") { turnQuiet(it) }
        Hair()
        WheelRow("開始", clock(quiet.first), quietOn, "live-setting-quiet-from") { editing = "quiet-from" }
        Hair()
        WheelRow("結束", clock(quiet.second), quietOn, "live-setting-quiet-to") { editing = "quiet-to" }
        Text("這段時間不會發出降雨與天氣通知。地震速報與中央氣象署特報不受影響。", color = Faint, fontSize = 14.sp, lineHeight = 19.sp,
            modifier = Modifier.padding(horizontal = 14.dp).padding(bottom = 10.dp))
        PhoneQuietPass()
    }
    when (editing) {
        "lead" -> MinutesSheet("提前多久", minutes, rain.leadMinutes, { editing = null }) { setRain(rain.copy(leadMinutes = it)); editing = null }
        "stop" -> MinutesSheet("雨停前多久提醒", minutes, rain.stopMinutes, { editing = null }) { setRain(rain.copy(stopMinutes = it)); editing = null }
        "gap" -> MinutesSheet("兩次通知至少相隔", gaps, rain.gapMinutes, { editing = null }) { setRain(rain.copy(gapMinutes = it)); editing = null }
        "quiet-from" -> ClockSheet("勿擾開始", quiet.first, { editing = null }, { turnQuiet(false); editing = null }) {
            quiet = it to quiet.second; ComfortStore.setQuiet(ctx, quiet.first, quiet.second); editing = null
        }
        "quiet-to" -> ClockSheet("勿擾結束", quiet.second, { editing = null }, { turnQuiet(false); editing = null }) {
            quiet = quiet.first to it; ComfortStore.setQuiet(ctx, quiet.first, quiet.second); editing = null
        }
    }
    // Changes take effect at the next check, which runs every fifteen minutes.
    LaunchedEffect(smart) { runCatching { ComfortScheduler.reschedule(ctx) } }
}

/** The phone's own 勿擾: a row that opens the system page, for as long as the app may not pass it; back from there every channel is let through. */
@Composable private fun PhoneQuietPass() { val ctx = LocalContext.current; var may by remember { mutableStateOf(DoNotDisturb.granted(ctx)) }; val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(owner) { val o = androidx.lifecycle.LifecycleEventObserver { _, e -> if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) { may = DoNotDisturb.granted(ctx); if (may) DoNotDisturb.letThrough(ctx) } }; owner.lifecycle.addObserver(o); onDispose { owner.lifecycle.removeObserver(o) } }
    if (!may) { Hair(); WheelRow("手機開勿擾時也要響", "前往設定", true, "phone-quiet-pass") { io.atmos.weather.permission.OnboardingPermissions.open(ctx, io.atmos.weather.permission.OnboardingPermissions.Item.DND) } } }

/** Whether the phone lets the rain be looked for while the app is closed, and when it last was. */
@Composable private fun BackgroundCare() { val ctx = LocalContext.current; var tick by remember { mutableIntStateOf(0) }; val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(owner) { val o = androidx.lifecycle.LifecycleEventObserver { _, e -> if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) tick++ }; owner.lifecycle.addObserver(o); onDispose { owner.lifecycle.removeObserver(o) } }
    val held = remember(tick) { io.atmos.weather.permission.PermissionGuide.needsBatteryGuidance(ctx) }; val blind = remember(tick) { !io.atmos.weather.permission.PermissionGuide.hasBackgroundLocation(ctx) }; val last = remember(tick) { io.atmos.weather.comfort.RainWatch.lastAt(ctx) }
    val activity = generateSequence(ctx) { (it as? android.content.ContextWrapper)?.baseContext }.filterIsInstance<android.app.Activity>().firstOrNull()
    Group("背景檢查") { Text(if (last > 0) io.atmos.weather.ui.trd("上次檢查下雨：{time}").replace("{time}", dayClock.format(Instant.ofEpochMilli(last).atZone(ZoneId.systemDefault()))) else "還沒有在背景檢查過下雨", color = Ink, fontSize = 16.sp, modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp).testTag("rain-last-check"))
        if (held) { Hair(); WheelRow("允許在背景執行", "前往設定", true, "rain-battery") { activity?.let { io.atmos.weather.permission.PermissionGuide.openBatterySettings(it) } } }
        if (blind) { Hair(); WheelRow("位置改成一律允許", "前往設定", true, "rain-location") { activity?.let { io.atmos.weather.permission.PermissionGuide.openAppDetails(it) } } }
        if (held || blind) Text("少了這些，手機可能會晚很久才檢查，或用你上次開 App 時的位置判斷。", color = Faint, fontSize = 14.sp, lineHeight = 19.sp, modifier = Modifier.padding(horizontal = 14.dp).padding(bottom = 10.dp)) } }

private typealias ComfortRain = ComfortStore.RainPrefs

private val dayClock = DateTimeFormatter.ofPattern("MM/dd HH:mm")

/** 最近 48 小時: notices that have ended, newest first. */
@Composable
internal fun LiveNoticeHistorySection(showing: List<LiveNotices.Notice>, now: Instant, zone: ZoneId) {
    val ctx = LocalContext.current
    val all = remember(showing.map { it.id }) { LiveNoticeHistory.read(ctx) }
    val past = LiveNoticeHistory.past(all, showing, now).take(8)
    if (past.isEmpty()) return
    Group("最近 48 小時") {
        past.forEachIndexed { i, e ->
            if (i > 0) Hair()
            Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(30.dp).clip(CircleShape).background(Color.White.copy(alpha = .12f)), contentAlignment = Alignment.Center) {
                    Icon(liveSymbolOf(e.kind), null, tint = liveAccentOf(e.kind), modifier = Modifier.size(17.dp))
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(e.title, color = Ink, fontSize = 16.sp, maxLines = 1)
                    Text(dayClock.format(e.startsAt.atZone(zone)) + (e.endsAt?.let { " – " + dayClock.format(it.atZone(zone)).takeLast(5) } ?: ""),
                        color = Faint, fontSize = 14.sp)
                }
                Text("已結束", color = Faint, fontSize = 14.sp)
            }
        }
    }
}

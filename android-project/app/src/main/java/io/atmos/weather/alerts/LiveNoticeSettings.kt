package io.atmos.weather.alerts

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material.icons.rounded.Umbrella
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
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEachIndexed { i, label ->
                val on = i == chosen
                Box(Modifier.clip(CircleShape).background(if (on) Color.White else Color.White.copy(alpha = .12f))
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
 * 通知設定 at the foot of 即時通知: whether, how early, how heavy and how often rain is announced,
 * the 「雨快停了」 notice, the other weather notices, and the quiet hours.
 */
@Composable
internal fun LiveNoticeSettingsSection() {
    val ctx = LocalContext.current
    var smart by remember { mutableStateOf(ComfortStore.smart(ctx)) }
    var rain by remember { mutableStateOf(ComfortStore.rainPrefs(ctx)) }
    var quiet by remember { mutableStateOf(ComfortStore.quiet(ctx).let { it.first.hour to it.second.hour }) }
    fun setSmart(s: ComfortMessages.Smart, on: Boolean) { ComfortStore.setSmart(ctx, s, on); smart = ComfortStore.smart(ctx) }
    fun setRain(r: ComfortRain) { rain = r; ComfortStore.setRainPrefs(ctx, r) }
    val rainOn = ComfortMessages.Smart.RAIN_SOON in smart
    val leads = listOf(15, 30, 60)
    val gaps = listOf(1, 3, 6)
    Group("降雨通知") {
        SwitchRow(androidx.compose.material.icons.Icons.Rounded.Umbrella, Color(0xFF2F7BF5), "快下雨時通知我",
            "依每 15 分鐘的降雨預報，在雨開始前提醒。", rainOn, "live-setting-rain") { setSmart(ComfortMessages.Smart.RAIN_SOON, it) }
        Hair()
        ChoiceRow("提前多久", leads.map { "$it 分鐘" }, leads.indexOf(rain.leadMinutes).coerceAtLeast(0), rainOn, "live-setting-lead") {
            setRain(rain.copy(leadMinutes = leads[it]))
        }
        ChoiceRow("哪種雨要通知", listOf("任何雨", "明顯的雨以上", "只有大雨"), rain.level, rainOn, "live-setting-level") {
            setRain(rain.copy(level = it))
        }
        ChoiceRow("兩次通知至少相隔", gaps.map { "$it 小時" }, gaps.indexOf(rain.gapHours).coerceAtLeast(1), rainOn, "live-setting-gap") {
            setRain(rain.copy(gapHours = gaps[it]))
        }
        Hair()
        SwitchRow(androidx.compose.material.icons.Icons.Rounded.WbSunny, Color(0xFFFF9F0A), "雨快停時通知我",
            "正在下雨、20 分鐘內會停時提醒。", rain.stopAlert, "live-setting-stop") { setRain(rain.copy(stopAlert = it)) }
    }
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
        val froms = listOf(21, 22, 23, 0)
        val tos = listOf(6, 7, 8, 9)
        ChoiceRow("開始", froms.map { "%02d:00".format(it) }, froms.indexOf(quiet.first).coerceAtLeast(1), true, "live-setting-quiet-from") {
            quiet = froms[it] to quiet.second; ComfortStore.setQuiet(ctx, quiet.first, quiet.second)
        }
        ChoiceRow("結束", tos.map { "%02d:00".format(it) }, tos.indexOf(quiet.second).coerceAtLeast(1), true, "live-setting-quiet-to") {
            quiet = quiet.first to tos[it]; ComfortStore.setQuiet(ctx, quiet.first, quiet.second)
        }
        Text("這段時間不會發出降雨與天氣通知。地震速報與中央氣象署特報不受影響。", color = Faint, fontSize = 14.sp, lineHeight = 19.sp,
            modifier = Modifier.padding(horizontal = 14.dp).padding(bottom = 10.dp))
    }
    // Changes take effect at the next check, which runs every fifteen minutes.
    LaunchedEffect(smart) { runCatching { ComfortScheduler.reschedule(ctx) } }
}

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

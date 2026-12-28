package io.atmos.weather.melt

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.ModeNight
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Waves
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Umbrella
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.WbTwilight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import io.atmos.weather.comfort.ComfortMessages
import io.atmos.weather.comfort.ComfortStore
import io.atmos.weather.life.LifeStore
import io.atmos.weather.life.NatureWatch
import io.atmos.weather.widgets.game.say

/** One thing the app can tell of by itself. There is one switch for it in the whole app; wherever it is shown, it is this one. */
internal class Tell(val id: String, val subject: Subject, val title: String, val icon: ImageVector, val tint: Color, val detail: (Context) -> String?, val on: (Context) -> Boolean, val set: (Context, Boolean) -> Unit, /** The page with everything about it. */ val more: String? = null)

internal object Tells {
    /** Counts up with every change, so the same switch elsewhere follows. */ var turn by mutableIntStateOf(0)
    private fun smart(id: String, s: Subject, k: ComfortMessages.Smart, title: String, icon: ImageVector, tint: Color, more: String? = null, detail: (Context) -> String? = { null }) = Tell(id, s, title, icon, tint, detail, { k in ComfortStore.smart(it) }, { c, v -> ComfortStore.setSmart(c, k, v) }, more)
    private fun nature(id: String, s: Subject, title: String, icon: ImageVector, tint: Color, more: String, detail: (Context) -> String?) = Tell(id, s, title, icon, tint, detail, { id in LifeStore.nature(it) }, { c, v -> LifeStore.setNature(c, id, v) }, more)
    private fun hm(h: Int, m: Int) = "%02d:%02d".format(java.util.Locale.ROOT, h, m)
    val all = listOf(
        Tell("morning", Subject.DAY, "早報", Icons.Rounded.WbTwilight, Color(0xFFFF9500), { ComfortStore.morning(it).let { d -> hm(d.hour, d.minute) } }, { ComfortStore.morning(it).enabled }, { c, v -> ComfortStore.setMorning(c, ComfortStore.morning(c).copy(enabled = v)) }, "briefing"),
        Tell("evening", Subject.DAY, "晚報", Icons.Rounded.Bedtime, Color(0xFF5856D6), { ComfortStore.evening(it).let { d -> hm(d.hour, d.minute) } }, { ComfortStore.evening(it).enabled }, { c, v -> ComfortStore.setEvening(c, ComfortStore.evening(c).copy(enabled = v)) }, "briefing"),
        smart("cool", Subject.DAY, ComfortMessages.Smart.TEMP_SWING, "晚上變涼", Icons.Rounded.Thermostat, Color(0xFF30B0C7)),
        smart("uv", Subject.DAY, ComfortMessages.Smart.UV_HIGH, "紫外線過強", Icons.Rounded.LightMode, Color(0xFFFFB300)),
        smart("air", Subject.DAY, ComfortMessages.Smart.AIR_BAD, "空氣品質變差", Icons.Rounded.Air, Color(0xFF34C759)),
        Tell("pressure", Subject.DAY, "氣壓急降", Icons.Rounded.Speed, Color(0xFFAF52DE), { null }, { LifeStore.pressureAlerts(it) }, { c, v -> LifeStore.setPressureAlerts(c, v) }, "life:pressure"),
        Tell("commute", Subject.DAY, "通勤前", Icons.Rounded.DirectionsWalk, Color(0xFF0A84FF), { c -> if (ready(c)) say("出門前 {n} 分鐘", "n" to 15) else "先設定家和公司" }, { c -> ComfortStore.commute(c).enabled && ready(c) }, { c, v -> ComfortStore.setCommute(c, ComfortStore.commute(c).copy(enabled = v)) }, "briefing"),
        smart("rain", Subject.RAIN, ComfortMessages.Smart.RAIN_SOON, "快下雨", Icons.Rounded.Umbrella, Color(0xFF0A84FF), "life:live") { say("提前 {n} 分鐘", "n" to ComfortStore.rainPrefs(it).leadMinutes) },
        Tell("rainstop", Subject.RAIN, "雨快停", Icons.Rounded.WbSunny, Color(0xFFFF9F0A), { say("停之前 {n} 分鐘", "n" to ComfortStore.rainPrefs(it).stopMinutes) }, { ComfortStore.rainPrefs(it).stopAlert }, { c, v -> ComfortStore.setRainPrefs(c, ComfortStore.rainPrefs(c).copy(stopAlert = v)) }, "life:live"),
        Tell("hazard", Subject.SAFE, "停班停課、淹水和水庫", Icons.Rounded.School, Color(0xFFFF9500), { null }, { LifeStore.hazardAlerts(it) }, { c, v -> LifeStore.setHazardAlerts(c, v) }),
        nature(NatureWatch.SNOW, Subject.ISLE, "高山快下雪", Icons.Rounded.AcUnit, Color(0xFF32ADE6), "life:isle-snow") { say("降雪機率 {n}% 以上", "n" to NatureWatch.LIKELY) },
        nature(NatureWatch.MOON, Subject.SKY, "月亮升起", Icons.Rounded.ModeNight, Color(0xFFFFB300), "sky") { "傍晚到半夜，亮面過半時" },
        nature(NatureWatch.METEORS, Subject.SKY, "流星雨", Icons.Rounded.Star, Color(0xFF5856D6), "stars") { "高峰那天傍晚" },
        nature(NatureWatch.WAVES, Subject.SKY, "大浪", Icons.Rounded.Waves, Color(0xFF30B0C7), "marine") { say("附近的海 {n} 公尺以上", "n" to NatureWatch.HIGH) })
    /** A commute needs both its ends. */ fun ready(c: Context) = ComfortStore.place(c, "home") != null && ComfortStore.place(c, "work") != null
}

/** The switches of one subject, as they stand at the foot of its page and in the list of all reminders. */
@Composable internal fun TellRows(list: List<Tell>, open: (String) -> Unit, last: Boolean = true) { val c = LocalContext.current; Tells.turn; Column { list.forEachIndexed { i, t -> val on = t.on(c); MeltSwitch(t.title, t.detail(c), on, t.icon, t.tint, last && i == list.lastIndex) { v -> if (t.id == "commute" && v && !Tells.ready(c)) open("briefing") else { t.set(c, v); Tells.turn++ } } } } }
@Composable internal fun TellCard(s: Subject, open: (String) -> Unit, more: (@Composable () -> Unit)? = null) { MeltCard("${s.name.lowercase()}-tell") { CardTitle("提醒我"); TellRows(Tells.all.filter { it.subject == s }, open, last = false); more?.invoke(); if (s == Subject.RAIN) MeltRow(Icons.Rounded.Tune, Color(0xFF8E8E93), "多早、多大的雨才說", onClick = { open("life:live") }); MeltRow(Icons.Rounded.Add, Color(0xFF5856D6), "自己加一條", onClick = { open("life:rules") }, last = true) } }

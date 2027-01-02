package io.atmos.weather.alerts

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Waves
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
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
import io.atmos.weather.notifications.LiveStatus
import io.atmos.weather.notifications.LiveStatusReceiver
import io.atmos.weather.ui.appleFace
import io.atmos.weather.ui.iosJellyPress
import io.atmos.weather.ui.AppText as Text

/**
 * 警特報類型 (2027-01-02, asked for by a user who wanted rain and temperature, but not every 強風特報): each kind of
 * official warning is told, only shown, or not there at all. Everything is told until the person says otherwise.
 *
 * Typhoon, earthquake and tsunami are no kind of this list: nothing here can silence them, not even when their text
 * also speaks of wind or rain. The official list of all warnings (the page that is opened on purpose) always has all.
 */
object WarningChoice {
    enum class Type(val label: String, val kind: LiveNotices.Kind, val words: List<String>) {
        RAIN("大雨與豪雨", LiveNotices.Kind.RAIN, listOf("豪雨", "大雨")),
        STORM("大雷雨", LiveNotices.Kind.STORM, listOf("雷雨")),
        WIND("強風", LiveNotices.Kind.WIND, listOf("強風")),
        COLD("低溫", LiveNotices.Kind.COLD, listOf("低溫", "寒流")),
        HEAT("高溫", LiveNotices.Kind.HEAT, listOf("高溫", "熱傷害")),
        FOG("濃霧", LiveNotices.Kind.FOG, listOf("濃霧")),
        WAVE("長浪", LiveNotices.Kind.WIND, listOf("長浪")),
    }
    /** From the loudest to the quietest. */
    enum class Way(val label: String) { TELL("通知我"), SHOW("只顯示"), OFF("不顯示") }

    private val always = listOf("颱風", "海嘯", "地震")
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("thinn_settings", Context.MODE_PRIVATE)
    private fun key(t: Type) = "warning_way_${t.name.lowercase()}"

    /** Counts the changes, so that what is on the screen follows at once. */
    var changes by mutableIntStateOf(0); private set

    fun types(title: String): List<Type> = if (always.any { it in title }) emptyList() else Type.entries.filter { t -> t.words.any { it in title } }

    fun way(ctx: Context, t: Type): Way = Way.entries.getOrElse(prefs(ctx).getInt(key(t), 0)) { Way.TELL }

    /** What becomes of a warning called [title]. One that speaks of several things goes by the loudest of them. */
    fun way(ctx: Context, title: String): Way = types(title).minOfOrNull { way(ctx, it) } ?: Way.TELL
    fun tells(ctx: Context, title: String) = way(ctx, title) == Way.TELL
    fun shows(ctx: Context, title: String) = way(ctx, title) != Way.OFF

    /** What the app reads from the forecast itself (「強風」、「熱傷害警戒」) goes with its kind; rain on its way has settings of its own. */
    fun shown(ctx: Context, list: List<LiveNotices.Notice>): List<LiveNotices.Notice> =
        list.filter { it.id.startsWith("rain") || shows(ctx, it.hazardTitle ?: it.title) }

    fun set(ctx: Context, types: List<Type>, way: Way) {
        if (types.isEmpty()) return
        prefs(ctx).edit().apply { types.forEach { putInt(key(it), way.ordinal) } }.apply()
        changes++
        // At once: what already stands in the shade goes, the status line turns to the next thing worth saying, the widgets follow.
        runCatching { withdraw(ctx) }
        runCatching { LiveStatus.sync(ctx) }
        runCatching { io.atmos.weather.widgets.WidgetEvent.tick(ctx) }
    }

    private const val POSTED = "warning_posted"
    const val SUMMARY_ID = 601102
    /** Remembers which notice in the shade is which warning, so that it can be taken away again. */
    fun posted(ctx: Context, id: Int, title: String) {
        val old = prefs(ctx).getString(POSTED, "").orEmpty().split('\n').filter { it.isNotBlank() && !it.startsWith("$id ") }
        prefs(ctx).edit().putString(POSTED, (old + "$id ${title.replace('\n', ' ')}").takeLast(12).joinToString("\n")).apply()
    }
    private fun withdraw(ctx: Context) {
        val all = prefs(ctx).getString(POSTED, "").orEmpty().split('\n').filter { it.isNotBlank() }
        val (stay, go) = all.partition { tells(ctx, it.substringAfter(' ')) }
        if (go.isEmpty()) return
        val m = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        go.forEach { line -> line.substringBefore(' ').toIntOrNull()?.let { m.cancel(it) } }
        if (stay.isEmpty()) m.cancel(SUMMARY_ID)
        prefs(ctx).edit().putString(POSTED, stay.joinToString("\n")).apply()
    }

    const val ACTION_QUIET = "io.atmos.weather.WARNING_QUIET"
    const val QUIET_LABEL = "不再通知這類特報"
    /** The button on a notice: this kind is from now on only shown. Null for what always tells. */
    fun quietIntent(ctx: Context, title: String): PendingIntent? = if (types(title).isEmpty()) null else
        PendingIntent.getBroadcast(ctx, 742_000 + types(title).sumOf { 1 shl it.ordinal }, Intent(ctx, LiveStatusReceiver::class.java).setAction(ACTION_QUIET).putExtra("title", title),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    fun quiet(ctx: Context, title: String) = set(ctx, types(title).filter { way(ctx, it) == Way.TELL }, Way.SHOW)
}

private val Ink = Color(0xFFFFFFFF)
private val Soft = Color(0xB3FFFFFF)

/** 通知我 · 只顯示 · 不顯示, as pills. */
@Composable
internal fun WarningWays(of: String, chosen: WarningChoice.Way, modifier: Modifier = Modifier, onPick: (WarningChoice.Way) -> Unit) {
    @OptIn(ExperimentalLayoutApi::class)
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        WarningChoice.Way.entries.forEach { w ->
            val on = w == chosen
            Box(Modifier.iosJellyPress().appleFace(if (on) Color.White else Color.White.copy(alpha = .12f), dark = !on)
                .clickable(onClickLabel = w.label) { onPick(w) }.testTag("warning-way-${w.name.lowercase()}")
                .semantics { role = Role.RadioButton; selected = on; contentDescription = "$of：${w.label}" }
                .padding(horizontal = 16.dp, vertical = 9.dp)) {
                Text(w.label, color = if (on) Color(0xFF14243A) else Ink, fontSize = 15.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal)
            }
        }
    }
}

/** The kinds of warnings in 通知設定: each says what becomes of it, and opens where it stands to change that. */
@Composable
internal fun WarningChoiceRows() {
    val ctx = LocalContext.current
    val changes = WarningChoice.changes
    var open by remember { mutableStateOf<WarningChoice.Type?>(null) }
    WarningChoice.Type.entries.forEachIndexed { i, t ->
        val way = remember(changes) { WarningChoice.way(ctx, t) }
        val turn by androidx.compose.animation.core.animateFloatAsState(if (open == t) 90f else 0f, label = "warning-row")
        if (i > 0) Box(Modifier.padding(start = 56.dp).fillMaxWidth().height(.5.dp).background(Color.White.copy(alpha = .14f)))
        Column(Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth().clickable(onClickLabel = t.label) { open = if (open == t) null else t }.testTag("warning-type-${t.name.lowercase()}")
                .padding(horizontal = 14.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(30.dp).clip(RoundedCornerShape(9.dp)).background(Color.White.copy(alpha = .14f)), contentAlignment = Alignment.Center) {
                    Icon(if (t == WarningChoice.Type.WAVE) Icons.Rounded.Waves else liveSymbolOf(t.kind), null, tint = liveAccentOf(t.kind), modifier = Modifier.size(18.dp))
                }
                Spacer(Modifier.width(12.dp))
                Text(t.label, color = Ink, fontSize = 16.sp, modifier = Modifier.weight(1f))
                Text(way.label, color = if (way == WarningChoice.Way.TELL) Ink else Soft, fontSize = 15.sp)
                Spacer(Modifier.width(8.dp))
                Text("›", color = Soft, fontSize = 20.sp, modifier = Modifier.rotate(turn))
            }
            AnimatedVisibility(open == t, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                WarningWays(t.label, way, Modifier.fillMaxWidth().padding(start = 56.dp, end = 14.dp, bottom = 14.dp, top = 2.dp)) { WarningChoice.set(ctx, listOf(t), it) }
            }
        }
    }
    Text("選「只顯示」就不會跳出通知，在 App 和小工具裡仍看得到。颱風、地震與海嘯警報一定會通知。", color = Soft, fontSize = 14.sp, lineHeight = 20.sp,
        modifier = Modifier.padding(horizontal = 14.dp).padding(top = 6.dp, bottom = 12.dp))
}

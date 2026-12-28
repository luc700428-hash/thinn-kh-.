package io.atmos.weather.presentation.home

import kotlinx.coroutines.launch
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.border
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.Animatable
import android.content.Context
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.zIndex
import io.atmos.weather.ui.iosAppear
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.atmos.weather.AppContainer
import io.atmos.weather.comfort.ComfortMessages
import io.atmos.weather.comfort.ComfortStore
import io.atmos.weather.domain.repository.WeatherLoadResult
import io.atmos.weather.ui.AppText as Text
import io.atmos.weather.ui.GlassSwitch
import org.json.JSONArray
import kotlin.math.roundToInt

/** Which home cards show, and in what order. Edited like the iOS widget stack. */
object HomeCardLayout {
    val titles = linkedMapOf(
        // What each of the others showed now lies in the strip behind 今天 and 臺灣 (r166); whoever wants
        // one of them on the home page as well switches it on in 編輯首頁.
        "outing" to "今天", "daily" to "7 天預報", "isle" to "臺灣", "forecast" to "24 小時預報", "radar" to "降雨雷達",
        "details" to "天氣細節與空氣品質", "commute" to "通勤天氣", "key" to "未來 6 小時重點")
    val defaultOrder = titles.keys.toList()
    /** The cards whose content became part of 今天 or of the island. */
    private val folded = setOf("forecast", "radar", "details", "commute", "key")
    val defaultHidden: Set<String> = folded
    /** The page as it was before r166, for whoever never changed it. */
    private val classic = listOf("outing", "forecast", "daily", "radar", "details", "commute", "key", "isle") to setOf("key", "isle")
    private fun p(ctx: Context) = ctx.getSharedPreferences("thinn_settings", Context.MODE_PRIVATE)
    private fun list(s: String?) = runCatching { JSONArray(s ?: "[]") }.getOrNull()?.let { a -> (0 until a.length()).map { a.getString(it) } }.orEmpty().filter { it in titles }.distinct()
    /** A card added in an update lands where it belongs (after its neighbour), not at the bottom. */
    private fun complete(saved: List<String>): List<String> {
        val out = saved.toMutableList()
        defaultOrder.forEachIndexed { i, id ->
            if (id in out) return@forEachIndexed
            val before = defaultOrder.take(i).lastOrNull { it in out }
            out.add(if (before == null) 0 else out.indexOf(before) + 1, id)
        }
        return out
    }
    /**
     * Once, with the first start after r166: the person's own order stays, the island takes the place the radar had,
     * and the cards that went into others step back. What was there before is kept and can be had again.
     */
    private fun melt(p: android.content.SharedPreferences) {
        if (p.getBoolean("home_melted_r166", false)) return
        val e = p.edit().putBoolean("home_melted_r166", true)
        if (p.contains("home_card_order_v19") || p.contains("home_card_hidden_v19")) {
            val order = list(p.getString("home_card_order_v19", null)); val hidden = if (p.contains("home_card_hidden_v19")) p.getStringSet("home_card_hidden_v19", null).orEmpty().filter { it in titles }.toSet() else setOf("key")
            if (order.isNotEmpty()) { e.putString("home_card_before_r166", JSONArray(order).toString()); if ("isle" !in order && "radar" in order) e.putString("home_card_order_v19", JSONArray(order.toMutableList().apply { add(indexOf("radar"), "isle") }).toString()) }
            e.putStringSet("home_card_hidden_before_r166", hidden).putStringSet("home_card_hidden_v19", hidden + folded)
        }
        e.apply()
    }
    fun order(ctx: Context): List<String> { val p = p(ctx); melt(p); return complete(list(p.getString("home_card_order_v19", null))) }
    fun hidden(ctx: Context): Set<String> { val p = p(ctx); melt(p)
        return if (!p.contains("home_card_hidden_v19")) defaultHidden
        else p.getStringSet("home_card_hidden_v19", emptySet()).orEmpty().filter { it in titles }.toSet() }
    /** Order and hidden cards as they were before r166, the island beside them switched off. */
    fun before(ctx: Context): Pair<List<String>, Set<String>> { val p = p(ctx); melt(p); val order = list(p.getString("home_card_before_r166", null)).ifEmpty { classic.first }
        return complete(order) to (p.getStringSet("home_card_hidden_before_r166", null)?.filter { it in titles }?.toSet() ?: classic.second) + "isle" }
    fun save(ctx: Context, order: List<String>, hidden: Set<String>) {
        p(ctx).edit().putString("home_card_order_v19", JSONArray(order).toString()).putStringSet("home_card_hidden_v19", hidden).apply()
        revision.intValue++
    }
    /** Bumped on every save so the home screen recomposes with the new layout. */
    val revision = mutableIntStateOf(0)
}

/** What each home card looks like in the editor: an icon on its own colour. */
private val cardLooks = mapOf(
    "outing" to (Icons.Rounded.WbSunny to Color(0xFFFF9F0A)), "forecast" to (Icons.Rounded.Schedule to Color(0xFF0A84FF)),
    "daily" to (Icons.Rounded.CalendarMonth to Color(0xFF5E5CE6)), "radar" to (Icons.Rounded.Radar to Color(0xFF30B0C7)),
    "details" to (Icons.Rounded.Air to Color(0xFF34C759)), "commute" to (Icons.Rounded.DirectionsCar to Color(0xFFFF375F)),
    "key" to (Icons.Rounded.Bolt to Color(0xFFFFCC00)), "isle" to (io.atmos.weather.ui.AppleNavSymbols.isle to Color(0xFF23A96F)), "nowcast" to (Icons.Rounded.Umbrella to Color(0xFF4DA3FF)),
    "compare" to (Icons.Rounded.History to Color(0xFFFFB35C)), "heat" to (Icons.Rounded.Thermostat to Color(0xFFFF3B30)))

/**
 * Editing the home cards. Grab the handle (or press and hold a card) and drag: the card lifts,
 * the others slide aside to show where it will land, and it settles into place when let go.
 * The switch shows or hides a card.
 */
class HomeCardEditorState(order: List<String>, hidden: Set<String>) {
    var order by mutableStateOf(order)
    var hidden by mutableStateOf(hidden)

    /** Where a card dragged [dy] pixels from its place lands, with rows [slot] pixels apart. */
    fun landing(id: String, dy: Float, slot: Int): Int {
        val from = order.indexOf(id); if (from < 0) return -1
        return (from + (dy / slot.coerceAtLeast(1)).roundToInt()).coerceIn(0, order.lastIndex)
    }
    /** Drops the card there; returns how far it still has to glide (pixels) to its new place. */
    fun drop(id: String, dy: Float, slot: Int): Float {
        val from = order.indexOf(id); if (from < 0) return 0f
        val to = landing(id, dy, slot)
        if (to != from) order = order.toMutableList().apply { add(to, removeAt(from)) }
        return dy - (to - from) * slot
    }
}

@Composable fun HomeCardEditor(onClose: () -> Unit) {
    val ctx = LocalContext.current
    val st = remember { HomeCardEditorState(HomeCardLayout.order(ctx), HomeCardLayout.hidden(ctx)) }
    io.atmos.weather.ui.IOSFormSheet("編輯首頁", onDismiss = onClose, onDone = { HomeCardLayout.save(ctx, st.order, st.hidden); onClose() }) {
        HomeCardEditorContent(st)
    }
}

/** The editor's list (inside the sheet; drawn on its own in tests, [preview] starting a drag). */
@Composable internal fun HomeCardEditorContent(st: HomeCardEditorState, preview: Pair<String, Float>? = null) {
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val palette = MaterialTheme.colorScheme
    var order by st::order
    var hidden by st::hidden
    var dragging by remember { mutableStateOf(preview?.first) }
    var dragY by remember { mutableFloatStateOf(preview?.second ?: 0f) }
    var slotPx by remember { mutableIntStateOf(1) }
    val gapPx = with(androidx.compose.ui.platform.LocalDensity.current) { 8.dp.roundToPx() }
    // Where the lifted card would land; the cards in between move aside to make room.
    val from = dragging?.let { order.indexOf(it) } ?: -1
    val target = dragging?.let { st.landing(it, dragY, slotPx) } ?: -1
    LaunchedEffect(target) { if (dragging != null && target >= 0) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
    val settle = remember { mutableStateMapOf<String, Animatable<Float, AnimationVector1D>>() }
    fun lift(id: String) { dragging = id; dragY = 0f; haptics.performHapticFeedback(HapticFeedbackType.LongPress) }
    // Reads the drag as it is now (the gesture outlives this composition, so nothing is captured).
    fun drop() {
        val id = dragging ?: return
        val rest = st.drop(id, dragY, slotPx)
        dragging = null; dragY = 0f
        // The card glides from where the finger left it into its new place.
        scope.launch { settle.getOrPut(id) { Animatable(0f) }.apply { snapTo(rest); animateTo(0f, spring(.78f, 520f)) } }
    }
    fun move(index: Int, by: Int): Boolean {
        val to = index + by; if (to !in order.indices) return false
        order = order.toMutableList().apply { add(to, removeAt(index)) }; return true
    }
    val dragModifier: (String) -> Modifier = { id ->
        Modifier.pointerInput(id) {
            detectDragGestures(onDragStart = { lift(id) }, onDrag = { c, d -> c.consume(); dragY += d.y },
                onDragEnd = { drop() }, onDragCancel = { drop() })
        }
    }
    run {
        Text("按住右側把手（或長按卡片）拖曳排序；關閉開關可隱藏卡片。", color = palette.onSurfaceVariant, fontSize = 14.sp)
        Spacer(Modifier.height(6.dp))
        Column(Modifier.fillMaxWidth().testTag("home-card-editor"), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            order.forEachIndexed { index, id ->
                key(id) {
                    val lifted = dragging == id
                    // Cards between the old and new place step one slot towards where the lifted card came from.
                    val shift = when {
                        from < 0 || lifted -> 0f
                        target > from && index in (from + 1)..target -> -slotPx.toFloat()
                        target < from && index in target until from -> slotPx.toFloat()
                        else -> 0f
                    }
                    val aside by animateFloatAsState(shift, if (dragging == null) snap() else spring(.82f, 620f), label = "讓位")
                    val raise by animateFloatAsState(if (lifted) 1f else 0f, spring(.6f, 520f), label = "浮起")
                    val glide = settle[id]?.value ?: 0f
                    val (icon, tint) = cardLooks[id] ?: (Icons.Rounded.Widgets to palette.primary)
                    val shown = id !in hidden
                    Row(Modifier.fillMaxWidth()
                        .onSizeChanged { slotPx = (it.height + gapPx).coerceAtLeast(1) }
                        .zIndex(if (lifted) 2f else if (glide != 0f) 1f else 0f)
                        .graphicsLayer {
                            translationY = if (lifted) dragY else aside + glide
                            val sc = 1f + .045f * raise; scaleX = sc; scaleY = sc
                            shadowElevation = 22.dp.toPx() * raise
                            shape = RoundedCornerShape(18.dp); clip = false
                        }
                        .clip(RoundedCornerShape(18.dp))
                        .background(if (lifted) palette.surface else palette.surface.copy(alpha = .92f))
                        .border(if (lifted) 1.5.dp else 0.dp, if (lifted) palette.primary.copy(alpha = .55f) else Color.Transparent, RoundedCornerShape(18.dp))
                        .pointerInput(id) {
                            detectDragGesturesAfterLongPress(onDragStart = { lift(id) }, onDrag = { c, d -> c.consume(); dragY += d.y },
                                onDragEnd = { drop() }, onDragCancel = { drop() })
                        }
                        .semantics {
                            customActions = listOf(
                                CustomAccessibilityAction(io.atmos.weather.ui.trd("上移")) { move(index, -1) },
                                CustomAccessibilityAction(io.atmos.weather.ui.trd("下移")) { move(index, 1) })
                        }
                        .padding(start = 12.dp, end = 6.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        io.atmos.weather.ui.IOSIconTile(icon, if (shown) tint else palette.onSurfaceVariant.copy(alpha = .5f), 34.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(HomeCardLayout.titles.getValue(id), color = if (shown) palette.onSurface else palette.onSurfaceVariant,
                                fontSize = 17.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                            Text(if (shown) "第 ${order.filterNot { it in hidden }.indexOf(id) + 1} 張" else "已隱藏", color = palette.onSurfaceVariant, fontSize = 14.sp)
                        }
                        GlassSwitch(shown, { on -> hidden = if (on) hidden - id else hidden + id })
                        // The handle drags at once, no long press needed.
                        Box(Modifier.size(48.dp).then(dragModifier(id)), contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.DragHandle, io.atmos.weather.ui.trd("拖曳排序"),
                                tint = if (lifted) palette.primary else palette.onSurfaceVariant, modifier = Modifier.size(26.dp))
                        }
                    }
                }
            }
        }
        val ctx = LocalContext.current; val before = remember { HomeCardLayout.before(ctx) }; val old = order == before.first && hidden == before.second
        Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            Text("恢復預設", color = palette.primary, fontSize = 17.sp,
                modifier = Modifier.clickable { order = HomeCardLayout.defaultOrder; hidden = HomeCardLayout.defaultHidden }.padding(vertical = 8.dp))
            // The page as it was before the cards were melted into three.
            Text(if (old) "用新的排法" else "用原本的排法", color = palette.primary, fontSize = 17.sp,
                modifier = Modifier.clickable { if (old) { order = HomeCardLayout.defaultOrder; hidden = HomeCardLayout.defaultHidden } else { order = before.first; hidden = before.second } }.padding(vertical = 8.dp))
        }
    }
}

/** Home card: both commute ends side by side, refreshed with the home weather. */
@Composable internal fun HomeCommuteCard(revision: Any?, onSetUp: () -> Unit = {}) {
    val ctx = LocalContext.current
    val home = remember(revision) { ComfortStore.place(ctx, "home") }
    val work = remember(revision) { ComfortStore.place(ctx, "work") }
    if (home == null || work == null) { CommuteInvite(onSetUp); return }
    val weather by produceState<Pair<io.atmos.weather.domain.model.WeatherSnapshot?, io.atmos.weather.domain.model.WeatherSnapshot?>>(null to null, home, work, revision) {
        suspend fun get(p: ComfortStore.Place, id: String) = (AppContainer.repository(ctx).load(p.city(id), false) as? WeatherLoadResult.Success)?.value
        value = get(home, "commute_home") to get(work, "commute_work")
    }
    val (a, b) = weather
    io.atmos.weather.ui.ThinnAtmospherePanel(accent = Color(0xFFFF8FA3)) {
        Column(Modifier.fillMaxWidth().padding(20.dp)) {
            Text("通勤天氣", color = HomeInk.primary, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf(home to a, work to b).forEachIndexed { i, (place, w) ->
                    Column(Modifier.weight(1f).iosAppear(i).clip(RoundedCornerShape(16.dp)).background(HomeInk.tile).padding(12.dp)) {
                        Text(if (i == 0) "家 · ${place.name}" else "公司 · ${place.name}", color = HomeInk.secondary, fontSize = 14.sp, maxLines = 1)
                        Text(w?.let { "${io.atmos.weather.ui.Temp.of(it.temperatureC)}°" } ?: "—", color = HomeInk.primary, fontSize = 28.sp, fontWeight = FontWeight.SemiBold)
                        val pop = w?.hourly?.take(4)?.mapNotNull { it.precipitationProbabilityPct }?.maxOrNull()
                        Text(w?.let { ComfortMessages.conditionWord(it.condition) + (pop?.let { p -> " · 降雨 $p%" } ?: "") } ?: "載入中",
                            color = HomeInk.secondary, fontSize = 14.sp, maxLines = 1)
                    }
                }
            }
            val pops = listOfNotNull(a, b).flatMap { it.hourly.take(4).mapNotNull { h -> h.precipitationProbabilityPct } }
            ComfortMessages.umbrella(pops.maxOrNull())?.let {
                Spacer(Modifier.height(10.dp)); Text("雨具：$it", color = HomeInk.primary, fontSize = 15.sp)
            }
        }
    }
}

/**
 * Before home and work are set, the commute card invites rather than vanishes: what it does in one
 * line and a button to set it up (or hide it for good from here).
 */
@Composable private fun CommuteInvite(onSetUp: () -> Unit) {
    val ctx = LocalContext.current
    io.atmos.weather.ui.ThinnAtmospherePanel(accent = Color(0xFFFF8FA3)) {
        Column(Modifier.fillMaxWidth().padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                io.atmos.weather.ui.IOSIconTile(Icons.Rounded.DirectionsCar, Color(0xFFFF375F), 34.dp)
                Spacer(Modifier.width(12.dp))
                Text("通勤天氣", color = HomeInk.primary, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(10.dp))
            Text("設定家和公司（或學校），這裡會並排顯示兩地天氣，出門前 15 分鐘也會提醒你。", color = HomeInk.secondary, fontSize = 15.sp, lineHeight = 21.sp)
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.clip(RoundedCornerShape(50)).background(Color(0xFFFF375F)).clickable(onClickLabel = "設定通勤") { onSetUp() }
                    .padding(horizontal = 18.dp, vertical = 10.dp)) {
                    Text("設定家和公司", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                }
                Text("不用了", color = HomeInk.secondary, fontSize = 15.sp,
                    modifier = Modifier.clip(RoundedCornerShape(50)).clickable {
                        HomeCardLayout.save(ctx, HomeCardLayout.order(ctx), HomeCardLayout.hidden(ctx) + "commute")
                    }.padding(horizontal = 12.dp, vertical = 10.dp))
            }
        }
    }
}

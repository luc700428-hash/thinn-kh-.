package io.atmos.weather.widgets.game

import io.atmos.weather.ui.appleFace
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.util.Base64
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.atmos.weather.haptics.Fx
import io.atmos.weather.haptics.HapticEngine
import io.atmos.weather.ui.AppText as Text
import io.atmos.weather.ui.trd
import io.atmos.weather.widgets.game.three.Engine3
import io.atmos.weather.widgets.game.three.Shot3
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.zip.Deflater
import java.util.zip.Inflater
import kotlin.math.abs
import kotlin.math.min
import kotlin.random.Random

/** A look put aside or handed on: the traveller's or the companion's. */
internal class SavedLook(val mine: Boolean, val data: JSONObject) {
    fun json(): JSONObject = JSONObject().put("mine", mine).put("data", data)
    /** As a line of letters one can send to a friend; the same letters give the same look. */
    fun code(): String { val raw = data.toString().toByteArray(Charsets.UTF_8); val d = Deflater(9, true); d.setInput(raw); d.finish(); val out = ByteArrayOutputStream(); val b = ByteArray(2048); while (!d.finished()) out.write(b, 0, d.deflate(b)); d.end(); return (if (mine) HERO else MATE) + Base64.encodeToString(out.toByteArray(), Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING) }
    companion object { const val MOST = 12; private const val HERO = "TKH1-"; private const val MATE = "TKM1-"
        fun from(o: JSONObject?): SavedLook? = o?.optJSONObject("data")?.let { SavedLook(o.optBoolean("mine"), it) }
        fun of(h: HeroStyle) = SavedLook(true, h.json()); fun of(l: Look) = SavedLook(false, l.json())
        /** Null for anything that is not such a line. */
        fun read(text: String): SavedLook? = runCatching { val t = text.trim(); val mine = t.startsWith(HERO); if (!mine && !t.startsWith(MATE) || t.length > 6000) return null; val i = Inflater(true); i.setInput(Base64.decode(t.substring(5), Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)); val out = ByteArrayOutputStream(); val b = ByteArray(2048); while (!i.finished()) { val n = i.inflate(b); if (n == 0 && (i.needsInput() || i.needsDictionary()) || out.size() > 40_000) return null; out.write(b, 0, n) }; i.end(); SavedLook(mine, JSONObject(out.toString("UTF-8"))) }.getOrNull() } }

/**
 * 捏臉: every trait on a slider without steps, every shape to choose, left and right alike or each by itself,
 * hair from pieces, clothes dyed piece by piece; every expression to try it with, looks to put aside and to
 * hand on. The face is seen close up while it changes; the traveller's and the companion's.
 */
/** [only]: just the traveller (true) or just the companion (false), as when the two are made; [below] stands under it all. */
@Composable internal fun FaceStudio(house: House, onClose: () -> Unit, only: Boolean? = null, title: String = "捏臉", below: @Composable () -> Unit = {}) = GamePage(house, title, onClose, purse = false, scroll = false, widest = 1180.dp) {
    var mine by rememberSaveable { mutableStateOf(only ?: !Engine3.broken) }; var look by remember { mutableStateOf(house.save.look.copy()) }; var hero by remember { mutableStateOf(house.save.hero.copy()) }; var tick by remember { mutableIntStateOf(0) }; var part by rememberSaveable { mutableStateOf(if (mine) "PARTS" else "FORM") }; var near by rememberSaveable { mutableStateOf(mine) }; val me = remember { Puppet() }; val undo = remember { ArrayDeque<Pair<Look, HeroStyle>>() }; val redo = remember { ArrayDeque<Pair<Look, HeroStyle>>() }; val p = MaterialTheme.colorScheme
    /** 0: both sides, 1: the right, 2: the left. (Until 26.1.008 it was called side, like the hair at the side, and took its taps.) */ var half by rememberSaveable { mutableIntStateOf(0) }; var second by rememberSaveable { mutableStateOf(false) }; var note by remember { mutableStateOf<String?>(null) }
    val face = if (mine) hero.look else look; val now = { look.copy() to hero.copy() }; fun keep() { undo.addLast(now()); if (undo.size > 60) undo.removeFirst(); redo.clear() }; fun ding() { tick++; house.play(Fx.BUBBLE, .8f); house.feel(HapticEngine.Event.BUBBLE) }; fun put(n: Look) { keep(); if (mine) hero = hero.copy().apply { this.look = n; n.classic = false } else look = n; ding() }; fun wear(f: HeroStyle.() -> Unit) { keep(); hero = hero.copy().apply(f); ding() }; fun shape(f: Look.() -> Unit) = put(face.copy().apply { classic = false; f() })
    val sheen = remember { Skin(sweat = .12f, rim = 0xFFFFE0A8.toInt()) }; DisposableEffect(Unit) { onDispose { house.change { it.look = look.copy(); it.hero = hero.copy() } } }
    fun go(x: String) { part = x; near = x != "DRESS" && x != "BODY" && x != "FORM"; house.play(Fx.TAP) }
    Studio(.52f, above = {
        if (!Engine3.broken && only == null) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally)) { Pill("旅人", mine) { if (!mine) { mine = true; go("PARTS") } }; Pill("夥伴", !mine) { if (mine) { mine = false; go("FORM") } } }
    }, picture = { at ->
        Box(at) { Portrait(house, me, Modifier.fillMaxSize().clip(RoundedCornerShape(30.dp)), if (near) 1f else 0f, look, if (near && !mine) emptyMap() else null, tick = tick, skin = sheen, hero = hero, shot = if (mine) (if (near) Shot3.HERO_FACE else Shot3.HERO) else if (near) Shot3.MATE_FACE else Shot3.MATE)
        Row(Modifier.align(Alignment.TopEnd).padding(10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) { Round(if (near) Icons.Rounded.ZoomOut else Icons.Rounded.ZoomIn, "遠近") { near = !near }; Round(Icons.Rounded.EmojiEmotions, "換表情") { me.mien = Mien.all.random(); house.play(Fx.TAP) } }
        Row(Modifier.align(Alignment.TopStart).padding(10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) { Round(Icons.Rounded.Undo, "復原", undo.isNotEmpty() && tick >= 0) { undo.removeLastOrNull()?.let { redo.addLast(now()); look = it.first; hero = it.second; tick++ } }; Round(Icons.Rounded.Redo, "重做", redo.isNotEmpty() && tick >= 0) { redo.removeLastOrNull()?.let { undo.addLast(now()); look = it.first; hero = it.second; tick++ } }; Round(Icons.Rounded.Casino, "隨機") { if (mine) { keep(); hero = HeroStyle.random(Random.Default, hero.boy); ding() } else put(Look.random(Random.Default).also { it.form = look.form }); me.play(Act.SPIN) } }
        me.mien?.let { m -> Text(m.label, Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp).clip(CircleShape).background(Color(0xB3101532)).padding(horizontal = 16.dp, vertical = 7.dp), color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) } }
    }) {
    Row(Modifier.horizontalScroll(rememberScrollState()).testTag("studio-tabs"), horizontalArrangement = Arrangement.spacedBy(10.dp)) { if (mine) { Pill("髮型", part == "PARTS") { go("PARTS") }; Pill("耳朵與尾巴", part == "EARS") { go("EARS"); near = false }; Pill("服裝", part == "DRESS") { go("DRESS") }; Pill("帽子與眼鏡", part == "HATS") { go("HATS") } } else Pill("造型", part == "FORM") { go("FORM") }; Trait.Group.entries.filter { g -> Trait.entries.any { it.group == g && (it.who == 0 || (it.who == 1) == mine) } }.forEach { g -> Pill(g.label, part == g.name) { go(g.name) } }; Pill("表情", part == "MIEN") { go("MIEN") }; Pill("收藏", part == "SHELF") { go("SHELF") } }
    Column(Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(26.dp)).background(p.surface).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        when {
            mine && part == "PARTS" -> { Row(Modifier.padding(bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) { for ((b, n) in listOf(false to "女生", true to "男生")) Pill(n, hero.boy == b) { if (hero.boy != b) { keep(); hero = HeroStyle.fresh(b, hero); ding(); me.play(Act.SPIN) } } }; Head("瀏海"); Parts("bang", HeroStyle.BANGS, hero.bang, if (hero.boy) 10 else 0) { wear { bang = it } }; Head("側邊"); Parts("side", HeroStyle.SIDES, hero.side, if (hero.boy) 6 else 0) { x -> wear { this.side = x } }; Head("後髮"); Parts("rear", HeroStyle.REARS, hero.rear, if (hero.boy) 16 else 0) { wear { rear = it } }; Head("髮色"); Swatches(HeroStyle.DYES, if (hero.look.ownHair) -1 else hero.hairColor) { i -> wear { hairColor = i; this.look.ownHair = false } }; Body("想要更細的顏色、髮尾漸層或挑染，到「頭髮」調整。", size = 14) }
            mine && part == "EARS" -> { Head("耳朵與頭飾"); Parts("ear", HeroStyle.EARS, hero.ears) { wear { ears = it } }; Head("尾巴"); Parts("tail", HeroStyle.TAILS, hero.tail) { wear { tail = it } }; Head("膚色"); Swatches(HeroStyle.SKINS, hero.skin) { i -> wear { skin = i } } }
            mine && part == "DRESS" -> { Choice(HeroStyle.OUTFITS, HeroStyle.OUTFITS[hero.outfit], { it.name }) { x -> wear { outfit = HeroStyle.OUTFITS.indexOf(x) } }; SwitchLine("披風", "跑起來會跟著風飄", hero.cape) { on -> wear { cape = on } }; Slide("身高", (hero.tall - .88f) / .24f, { keep() }) { k -> hero = hero.copy().apply { tall = .88f + .24f * k }; tick++ }
                HeroStyle.PIECES.forEachIndexed { i, n -> Text(n, color = p.onSurface, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 6.dp)); Dyes(hero.dye[i], n) { c -> wear { dye[i] = c } } }; Body("在冒險裡穿上護甲，身上就會看到。", size = 14) }
            mine && part == "HATS" -> { val own = house.save.owned; for ((slot, name) in listOf(Slot.HAT to "帽子", Slot.GLASSES to "眼鏡")) { val here = BuddyItems.all.filter { it.slot == slot && it.id in own }; Head(name); if (here.isEmpty()) Body("衣櫃裡還沒有，打卡和扭蛋都會拿到。", size = 14) else { val on = if (slot == Slot.HAT) hero.hat else hero.glasses; Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) { (listOf<Item?>(null) + here).forEach { x -> val yes = (x?.id ?: "") == on
                    Pressable({ wear { if (slot == Slot.HAT) hat = x?.id ?: "" else glasses = x?.id ?: "" } }, Modifier.width(92.dp).clip(RoundedCornerShape(20.dp)).background(if (yes) Color(0xFF6A5CF0) else p.onSurface.copy(alpha = .07f)).padding(6.dp).testTag("wear-${x?.id ?: "none"}")) { Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) { val at = Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(15.dp)).background(Color(0xFFDCE6F6)); if (x == null) Box(at) { Icon(Icons.Rounded.Close, null, Modifier.align(Alignment.Center).size(30.dp), tint = Color(0xFF8A90B0)) } else Picture3((if (slot == Slot.HAT) "hat_" else "glasses_") + x.id, at); Text(x?.name ?: "不戴", color = if (yes) Color.White else p.onSurface, fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, maxLines = 2, modifier = Modifier.padding(top = 5.dp, bottom = 2.dp)) } } } } } }; Body("夥伴的衣櫃裡有的，旅人也能一起戴。", size = 14) }
            !mine && part == "FORM" -> { Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { Shape.entries.forEach { x -> ShapeTile(x, look, house.kind, Modifier.weight(1f)) { shape { form = x }; me.play(Act.JUMP) } } }
                Act("變回以前的雲", { put(Look.oldCloud()); me.play(Act.JUMP) }, Modifier.padding(top = 10.dp, bottom = 8.dp).fillMaxWidth().testTag("old-cloud"))
                Head("顏色"); Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) { (listOf<Look.Tint?>(null) + Look.tints).forEach { x -> val yes = if (x == null) !face.ownBody else face.ownBody && x.on(face); val ink = x?.ink
                    Pressable({ shape { if (x == null) ownBody = false else x.put(this) } }, Modifier.size(46.dp).clip(CircleShape).background(ink?.let { Color(it) } ?: p.onSurface.copy(alpha = .08f)).border(if (yes) 3.5.dp else 1.dp, if (yes) Color(0xFF7A5CFF) else p.onSurface.copy(alpha = .14f), CircleShape).testTag("tint-${x?.label ?: "none"}"), label = x?.label ?: "原本的顏色") { if (x == null) Icon(Icons.Rounded.FormatColorReset, null, Modifier.align(Alignment.Center).size(22.dp), tint = p.onSurface) } } }
                for (t in listOf(Trait.BODY_HUE, Trait.BODY_RICH, Trait.BODY_LIGHT, Trait.BODY_WIDE, Trait.BODY_TALL, Trait.HANDS, Trait.FEET)) TraitSlider(t, face[t], tick, start = { keep() }) { v -> face[t] = v; if (t == Trait.BODY_HUE || t == Trait.BODY_RICH || t == Trait.BODY_LIGHT) face.ownBody = true; tick++ } }
            part == "MIEN" -> { Body("點一個表情試試看。故事裡的每一句話，都會用到它們。", size = 14); Flow(Mien.all, { it.key == me.mien?.key }, { it.label }) { m -> me.mien = if (me.mien?.key == m.key) null else m; near = true; house.play(Fx.BUBBLE, .7f, .9f + .3f * Random.nextFloat()); house.feel(HapticEngine.Event.SELECT) } }
            part == "SHELF" -> Shelf(house, mine, { if (mine) SavedLook.of(hero) else SavedLook.of(look) }, note, { note = it }) { x -> keep(); if (x.mine) { hero = HeroStyle.from(x.data); mine = only ?: (!Engine3.broken || mine) } else { look = Look.from(x.data); mine = only ?: false }; ding(); me.play(Act.SPIN) }
            else -> { val group = Trait.Group.entries.firstOrNull { it.name == part } ?: Trait.Group.EYES
                when (group) {
                    Trait.Group.EYES -> { Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) { Look.presets.forEach { (n, l) -> Pill(n, false) { put(l.copy().also { it.form = face.form; if (mine) for (t in Trait.entries) if (t.group == Trait.Group.HEAD || t.group == Trait.Group.BODY) it[t] = face[t] }) } } }; if (!mine) SwitchLine("經典臉", "改用小工具上的七十種表情", face.classic) { on -> put(face.copy().apply { classic = on }) }; Head("眼型"); Choice(EyeShape.entries, face.eye, { it.label }) { x -> shape { eye = x } } }
                    Trait.Group.IRIS -> { Head("瞳仁"); Choice(PupilShape.entries, face.pupil, { it.label }) { x -> shape { pupil = x } }; Head("瞳孔花紋"); Choice(IrisPattern.entries, face.iris, { it.label }) { x -> shape { iris = x } }; Head("眼神光"); Choice(ShineShape.entries, face.shine, { it.label }) { x -> shape { shine = x } } }
                    Trait.Group.LASH -> { Head("睫毛"); Choice(LashShape.entries, face.lash, { it.label }) { x -> shape { choose(x) } } }
                    Trait.Group.BROWS -> { Head("眉型"); Choice(BrowShape.entries, face.brow, { it.label }) { x -> shape { brow = x } } }
                    Trait.Group.NOSE -> { Head("鼻型"); Choice(NoseShape.entries, face.nose, { it.label }) { x -> shape { nose = x } } }
                    Trait.Group.MOUTH -> { Head("嘴型"); Choice(MouthShape.entries, face.mouth, { it.label }) { x -> shape { mouth = x } } }
                    Trait.Group.SKIN -> { Head("腮紅樣式"); Choice(BlushShape.entries, face.blush, { it.label }) { x -> shape { choose(x) } } }
                    Trait.Group.MARK -> { Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { Pill("第一個花紋", !second) { second = false }; Pill("第二個花紋", second) { second = true } }; Flow(Mark.entries, { it == if (second) face.mark2 else face.mark }, { it.label }) { x -> shape { if (second) mark2 = x else mark = x } }; SwitchLine("兩邊都有", "臉的另一側也畫上一樣的", if (second) face.mirror2 else face.mirror) { on -> shape { if (second) mirror2 = on else mirror = on } } }
                    Trait.Group.HAIR -> SwitchLine("自訂髮色", "用下面的滑桿調出任何顏色", face.ownHair) { on -> shape { ownHair = on } }
                    Trait.Group.BODY -> if (!mine) SwitchLine("自己的身體顏色", "關掉就跟著天氣變色", face.ownBody) { on -> put(face.copy().apply { ownBody = on }) }
                    else -> {} }
                val all = Trait.entries.filter { it.group == group && (it.who == 0 || (it.who == 1) == mine) && (group != Trait.Group.MARK || it == Trait.MARKS || it.name.startsWith("MARK2_") == second) }; val sided = all.any { it.sided }
                if (sided) Row(Modifier.padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) { listOf("左右一起", "只調右邊", "只調左邊").forEachIndexed { i, n -> Pill(n, half == i) { half = i; house.play(Fx.TAP) } }; if (face.uneven) Pill("恢復對稱", false) { shape { even() } } }
                all.forEach { t -> val left = half == 2 && t.sided; TraitSlider(t, if (left) face.left(t) ?: face[t] else face[t], tick, start = { keep(); face.ready(t) }) { v -> when { left -> face.left(t, v); half == 1 && t.sided -> { val was = face.at(t, 1); face[t] = v; face.left(t, was) }; else -> { face[t] = v; face.left(t, null) } }; if (t == Trait.BODY_HUE || t == Trait.BODY_RICH || t == Trait.BODY_LIGHT) face.ownBody = true; if (t == Trait.HAIR_HUE || t == Trait.HAIR_RICH || t == Trait.HAIR_LIGHT) face.ownHair = true; if (face.classic && t.group != Trait.Group.BODY) face.classic = false; tick++ } } } } }
    }
    below()
}

/** One of the shapes the companion can have, drawn in its colours of now. */
@Composable private fun ShapeTile(x: Shape, look: Look, now: io.atmos.weather.widgets.WeatherBuddyArt.Kind, modifier: Modifier, pick: () -> Unit) { val on = look.form == x; val p = MaterialTheme.colorScheme; val pen = remember { Pen() }; val me = remember(x) { Puppet() }; val shown = remember(look, x) { look.copy().apply { form = x } }
    Pressable(pick, modifier.clip(RoundedCornerShape(20.dp)).background(if (on) Color(0xFF6A5CF0) else p.onSurface.copy(alpha = .07f)).padding(6.dp).testTag("shape-${x.name}"), label = x.label) { Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(15.dp)).background(Color(0xFFDCE6F6))) { me.look = shown; me.kind = now; with(pen(pen)) { me.draw(this, size.width / 2f, size.height * .90f, size.width * .92f) } }
        Text(x.label, color = if (on) Color.White else p.onSurface, fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, maxLines = 2, modifier = Modifier.padding(top = 5.dp, bottom = 2.dp)) } } }

/** Pieces to choose from, each with a small picture of it; those from [first] on come before the others. */
@Composable private fun Parts(kind: String, all: List<String>, now: Int, first: Int = 0, pick: (Int) -> Unit) = Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) { val p = MaterialTheme.colorScheme; val order = remember(first) { (first until all.size) + (0 until first) }; order.forEach { i -> val n = all[i]; val on = i == now
    Pressable({ pick(i) }, Modifier.width(92.dp).clip(RoundedCornerShape(20.dp)).background(if (on) Color(0xFF6A5CF0) else p.onSurface.copy(alpha = .07f)).padding(6.dp).testTag("part-$kind-$i")) { Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) { Picture3("part_${kind}_$i", Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(15.dp)).background(Color(0xFFDCE6F6))); Text(n, color = if (on) Color.White else p.onSurface, fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, maxLines = 2, modifier = Modifier.padding(top = 5.dp, bottom = 2.dp)) } } } }

/** Dyes for one piece of clothing; the first gives back the outfit's own colour. */
@Composable private fun Dyes(now: Int, piece: String, pick: (Int) -> Unit) = Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
    Pressable({ pick(-1) }, Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.onSurface.copy(alpha = .08f)).border(if (now < 0) 3.dp else 1.dp, if (now < 0) Color(0xFF7A5CFF) else Color.Transparent, CircleShape), label = "原本的顏色") { Icon(Icons.Rounded.FormatColorReset, null, Modifier.align(Alignment.Center).size(20.dp), tint = MaterialTheme.colorScheme.onSurface) }
    HeroStyle.CLOTHS.forEachIndexed { i, c -> Pressable({ pick(i) }, Modifier.size(40.dp).clip(CircleShape).background(Color(0xFF000000 or c.toLong())).border(if (i == now) 3.dp else 1.dp, if (i == now) Color(0xFF7A5CFF) else MaterialTheme.colorScheme.onSurface.copy(alpha = .14f), CircleShape), label = piece) {} } }

/** Many small choices, line after line. */
@OptIn(ExperimentalLayoutApi::class)
@Composable private fun <T> Flow(all: List<T>, on: (T) -> Boolean, name: (T) -> String, pick: (T) -> Unit) = FlowRow(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { val p = MaterialTheme.colorScheme; all.forEach { x -> val y = on(x); Pressable({ pick(x) }, Modifier.heightIn(min = 38.dp).appleFace(if (y) Color(0xFF6A5CF0) else io.atmos.weather.ui.plainFace(), y).padding(horizontal = 14.dp, vertical = 8.dp)) { Text(name(x), color = io.atmos.weather.ui.inkWithFace(if (y) Color.White else p.onSurface), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1) } } }

/** Looks put aside, and the line of letters that carries one to somebody else. */
@Composable private fun Shelf(house: House, mine: Boolean, now: () -> SavedLook, note: String?, say: (String?) -> Unit, use: (SavedLook) -> Unit) { val c = LocalContext.current; val s = house.save; var turn by remember { mutableIntStateOf(0) }; val p = MaterialTheme.colorScheme
    val clip = remember { c.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Act("把現在的樣子收起來", { if (s.shelf.size < SavedLook.MOST) { house.change { it.shelf += now() }; turn++; say("收好了"); house.play(Fx.COIN); house.feel(HapticEngine.Event.SUCCESS) } }, Modifier.fillMaxWidth().testTag("shelf-keep"), enabled = turn >= 0 && s.shelf.size < SavedLook.MOST)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { Act("複製分享碼", { clip?.setPrimaryClip(ClipData.newPlainText("thinn-khì", now().code())); say("已複製，貼給朋友就能變成一樣的樣子"); house.play(Fx.TAP) }, Modifier.weight(1f)); Act("貼上分享碼", { val x = clip?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(c)?.toString()?.let { SavedLook.read(it) }; if (x == null) { say("剪貼簿裡沒有分享碼"); house.feel(HapticEngine.Event.ERROR) } else { use(x); say("換上了") } }, Modifier.weight(1f)) }
        note?.let { Body(it, Modifier.fillMaxWidth(), 15, TextAlign.Center) }
        if (turn >= 0) s.shelf.forEachIndexed { i, x -> Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(p.onSurface.copy(alpha = .05f)).padding(10.dp), verticalAlignment = Alignment.CenterVertically) { val look = remember(x) { if (x.mine) HeroStyle.from(x.data).look else Look.from(x.data) }; val ink = remember(x) { if (x.mine) HeroStyle.from(x.data).let { 0xFF000000.toInt() or it.skinInk } else if (look.ownBody) Look.hsl(look[Trait.BODY_HUE], look[Trait.BODY_RICH], look[Trait.BODY_LIGHT]) else 0xFFFFCF66.toInt() }; val pen = remember { Pen() }
            Canvas(Modifier.size(58.dp).clip(CircleShape).background(Color(ink))) { with(pen(pen)) { with(size.width * .5f, size.height * .54f, 0f, size.width / 74f, size.width / 74f) { val flow = MienFlow(); FacePaint.draw(this, look, Mien.named("smile"), flow, x.mine, 1f, 0f, 0f, .2f, if (x.mine) 0xFF6A4A3A.toInt() else 0, 1f) } } }
            Text(if (x.mine) "旅人" else "夥伴", Modifier.weight(1f).padding(start = 12.dp), color = p.onSurface, fontSize = 16.sp, fontWeight = FontWeight.Bold); Pill("換上", false) { use(x); say("換上了") }; Spacer(Modifier.width(10.dp)); Round(Icons.Rounded.DeleteOutline, "移除") { house.change { it.shelf.removeAt(i) }; turn++; house.play(Fx.TAP) } } }
        if (s.shelf.isEmpty()) Body("最多收 ${SavedLook.MOST} 個樣子，隨時換回來。", Modifier.fillMaxWidth(), 15, TextAlign.Center) } }

/** One trait. The track shows the colour where there is one; the dot in the middle is the usual. */
@Composable private fun TraitSlider(t: Trait, value: Float, tick: Int, start: () -> Unit, change: (Float) -> Unit) { val p = MaterialTheme.colorScheme; val v = remember(tick, value) { value }; val k = (v - t.low) / (t.high - t.low); val now by rememberUpdatedState(change); val begin by rememberUpdatedState(start); val here by rememberUpdatedState(k); val hue = t == Trait.IRIS_HUE || t == Trait.BODY_HUE || t == Trait.HAIR_HUE || t == Trait.TIP_HUE || t == Trait.SHADOW_HUE
    Column(Modifier.fillMaxWidth()) { Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) { Text(t.label, color = p.onSurface, fontSize = 15.sp, fontWeight = FontWeight.SemiBold); Text((k * 100).toInt().toString(), color = p.onSurfaceVariant, fontSize = 15.sp) }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) { StepBy(false, "step-down-${t.name}") { begin(); now(t.low + (t.high - t.low) * (here - .04f).coerceIn(0f, 1f)) }; Canvas(Modifier.weight(1f).height(44.dp).semantics { contentDescription = trd(t.label) }.testTag("trait-${t.name}").meant(t, 14.dp, { here }, { begin() }, { now(t.usual) }) { now(t.low + (t.high - t.low) * it) }) {
            val pad = 14.dp.toPx(); val y = size.height / 2; val hh = 5.dp.toPx(); val w = size.width - 2 * pad; val r = CornerRadius(hh); val brush = if (hue) Brush.horizontalGradient(List(13) { Color(Look.hsl(it * 30f, .75f, .6f)) }, pad, pad + w) else Brush.horizontalGradient(listOf(Color(0xFFB9C0F8), Color(0xFF7A5CFF)), pad, pad + w)
            if (hue) drawRoundRect(brush, Offset(pad, y - hh), Size(w, hh * 2), r) else { drawRoundRect(p.onSurface.copy(alpha = .10f), Offset(pad, y - hh), Size(w, hh * 2), r); val c = pad + w * k; val mid = pad + w * ((t.usual - t.low) / (t.high - t.low)).coerceIn(0f, 1f); drawRoundRect(brush, Offset(min(c, mid), y - hh), Size(abs(c - mid).coerceAtLeast(1f), hh * 2), r); drawCircle(p.onSurface.copy(alpha = .3f), 2.5.dp.toPx(), Offset(mid, y)) }
            val c = Offset(pad + w * k, y); drawCircle(Color.Black.copy(alpha = .16f), 13.5.dp.toPx(), c + Offset(0f, 1.5.dp.toPx())); drawCircle(Color.White, 12.5.dp.toPx(), c); if (hue) drawCircle(Color(Look.hsl(v, .75f, .58f)), 8.5.dp.toPx(), c) else drawCircle(Brush.verticalGradient(listOf(Color(0xFFE9E6FF), Color(0xFFB9A8FF)), y - 9.dp.toPx(), y + 9.dp.toPx()), 8.5.dp.toPx(), c) }
            StepBy(true, "step-up-${t.name}") { begin(); now(t.low + (t.high - t.low) * (here + .04f).coerceIn(0f, 1f)) } } } }

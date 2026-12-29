package io.atmos.weather.ui

import android.app.Application
import android.graphics.Bitmap
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.semantics.*
import io.atmos.weather.widgets.game.three.Engine3
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.LooperMode
import org.robolectric.shadows.ShadowChoreographer
import org.robolectric.shadows.ShadowDialog
import java.io.File
import java.time.Duration
import java.time.Instant
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.atmos.weather.ui.AppText as Text

/** Every kind of button of the app on one page, by day and by night: they share one look, and all of them do what they say. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "zh-rTW-mdpi", application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
class AppleButtonsTest {
    private val app: Application get() = RuntimeEnvironment.getApplication()
    private var w = 400; private var h = 860
    private lateinit var root: View
    private val filming = System.getenv("THINN_FILM") != null; private val dir = File("build/game-sheets/pages").apply { mkdirs() }
    /** Nothing is asked of the network; the handler can be set once in a process. */ @org.junit.Before fun offline() { try { io.atmos.weather.ui.installOfflineWorkspaceNetwork() } catch (_: Error) { } }
    @After fun back() { I18n.set(app, I18n.Lang.ZH_TW); Engine3.flat(false) }

    private fun layout(v: View) { v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)); v.layout(0, 0, w, h) }
    private fun views(): List<View> = listOf(root) + ShadowDialog.getShownDialogs().filter { it.isShowing }.mapNotNull { it.window?.decorView }
    private fun walk(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap { walk(it) }
    private fun nodes(v: View = views().last()): List<SemanticsNode> = if (v is RootForTest) walk(v.semanticsOwner.unmergedRootSemanticsNode) else if (v is ViewGroup) (0 until v.childCount).flatMap { nodes(v.getChildAt(it)) } else emptyList()
    private fun run(ms: Long) { repeat((ms / 16).toInt().coerceAtLeast(1)) { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16)); for (v in views()) { layout(v); android.graphics.RenderNode("f").apply { setPosition(0, 0, w, h); v.draw(beginRecording()); endRecording() } } } }
    private fun has(t: String) = nodes().any { n -> (n.config.getOrNull(SemanticsProperties.Text)?.any { it.text == t } == true || n.config.getOrNull(SemanticsProperties.ContentDescription)?.any { it == t } == true) }
    private fun press(t: String) { val n = nodes().firstOrNull { n -> (n.config.getOrNull(SemanticsProperties.Text)?.any { it.text == t } == true || n.config.getOrNull(SemanticsProperties.ContentDescription)?.any { it == t } == true) } ?: error("no \"$t\" on screen: " + nodes().mapNotNull { it.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { x -> x.text }?.take(14) }); val hit = generateSequence(n) { it.parent }.firstOrNull { it.config.contains(SemanticsActions.OnClick) } ?: error("\"$t\" cannot be pressed"); hit.config[SemanticsActions.OnClick].action!!.invoke(); run(60) }
    private fun rests(t: String): Boolean { val n = nodes().first { n -> n.config.getOrNull(SemanticsProperties.Text)?.any { it.text == t } == true }; return generateSequence(n) { it.parent }.first { it.config.contains(SemanticsActions.OnClick) }.config.contains(SemanticsProperties.Disabled) }
    private fun shot(name: String) { io.atmos.weather.ui.ButtonGaps.check(name, nodes(), app.resources.displayMetrics.density); if (!filming) return; val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); val v = views().last(); layout(v)
        val reader = android.media.ImageReader.newInstance(w, h, android.graphics.PixelFormat.RGBA_8888, 1); val node = android.graphics.RenderNode("film").apply { setPosition(0, 0, w, h) }; val c = node.beginRecording(); v.draw(c); node.endRecording()
        val r = android.graphics.HardwareRenderer().apply { setSurface(reader.surface); setContentRoot(node); isOpaque = true }; r.createRenderRequest().setWaitForPresent(true).syncAndDraw(); val image = reader.acquireNextImage(); val plane = image.planes[0]; val p = Bitmap.createBitmap(plane.rowStride / plane.pixelStride, h, Bitmap.Config.ARGB_8888).apply { copyPixelsFromBuffer(plane.buffer) }; image.close(); r.destroy(); reader.close(); b.recycle()
        File(dir, "$name.jpg").outputStream().use { p.compress(Bitmap.CompressFormat.JPEG, 92, it) }; p.recycle() }

    private fun page(dark: Boolean = false, content: @Composable () -> Unit, act: () -> Unit) { Engine3.flat(true)
        app.getSharedPreferences("thinn_settings", 0).edit().clear().putBoolean("reduce_motion", false).putBoolean("sound_enabled", false).commit(); IOS27AppearanceMode.update(app, if (dark) "dark" else "light")
        val ui = androidx.compose.ui.platform.AndroidUiDispatcher.Main[kotlin.coroutines.ContinuationInterceptor]!!; for (f in listOf("scheduledTrampolineDispatch", "scheduledFrameDispatch")) ui.javaClass.getDeclaredField(f).apply { isAccessible = true }.setBoolean(ui, false)
        val wasPaused = ShadowChoreographer.isPaused(); val delay = ShadowChoreographer.getFrameDelay(); ShadowChoreographer.setPaused(true); ShadowChoreographer.setFrameDelay(Duration.ofMillis(16)); ShadowDialog.reset()
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup(); val a = controller.get(); val view = ComposeView(a)
        try { view.setContent { ThinnAppTheme { Box(Modifier.fillMaxSize().background(androidx.compose.material3.MaterialTheme.colorScheme.background)) { content() } } }; val parent = FrameLayout(a).apply { addView(view, ViewGroup.LayoutParams(-1, -1)) }; a.setContentView(parent); root = parent; run(160); act() }
        finally { view.disposeComposition(); controller.pause().stop().destroy(); ShadowChoreographer.setFrameDelay(delay); ShadowChoreographer.setPaused(wasPaused) }
    }

    @Composable private fun Gallery(told: (String) -> Unit) {
        var n by remember { mutableIntStateOf(3) }; var on by remember { mutableStateOf(true) }; var seg by remember { mutableIntStateOf(1) }; var pick by remember { mutableIntStateOf(0) }; val p = MaterialTheme.colorScheme
        Column(Modifier.fillMaxSize().padding(18.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) { GlassOutlinedButton({ told("開始") }) { Text("開始使用", fontSize = 17.sp); Spacer(Modifier.width(8.dp)); Icon(Icons.Rounded.ArrowForward, null, Modifier.size(18.dp)) }; GlassButton({ told("發布") }) { Text("發布", fontSize = 17.sp) }; GlassButton({ told("不能按") }, enabled = false) { Text("不能按") } }
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) { AppleStepper("$n", n.toLong(), { n-- }, { n++ }, Modifier.width(160.dp)); GlassIconButton({ told("鈴") }) { Icon(Icons.Rounded.Notifications, "通知") }; GlassSwitch(on, { on = it }); GlassSwitch(!on, { on = !it }) }
            LiquidSegmented(listOf("單色", "雙色", "三色"), seg, { seg = it })
            LiquidSegments(listOf("外觀", "內容", "夥伴"), seg, { seg = it }, Modifier.fillMaxWidth().height(44.dp), fill = AppleFace.chosen(p.background.red < .5f), track = p.onSurface.copy(alpha = .08f), ink = p.onSurface, inkOn = if (p.background.red < .5f) Color.White else p.primary, darkGlass = p.background.red < .5f, raised = true)
            GlassChoiceGroup(listOf("推薦", "全部", "僅緊急"), pick, { pick = it }); GlassWeekdayChoices(listOf("一", "二", "三", "四", "五", "六", "日"), setOf(1, 3), {})
            Column(Modifier.fillMaxWidth().appleFace(p.surface, corner = 22.dp, shadow = false).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { Text("放在卡片上", color = p.onSurface, fontSize = 17.sp); Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { GlassTextButton({ told("更新") }) { Text("更新") }; GlassOutlinedButton({}) { Text("官方報告") }; GlassButton({}) { Text("確定") } } }
            Row(Modifier.fillMaxWidth().background(Color(0xFF16324A)).padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) { MapRoundButton(Icons.Rounded.Layers, "圖層", {}); MapRoundButton(Icons.Rounded.MyLocation, "這裡", {}, active = true); AppleZoom({ told("放大") }, { told("縮小") }, fill = MapChrome.Glass, ink = Color.White); MapPills(listOf("雷達", "衛星"), 0, {}, Modifier.weight(1f)) }
        }
    }
    @Test fun everyButtonOnePage() { for (dark in listOf(false, true)) { val told = ArrayList<String>(); page(dark, { Gallery { told += it } }) { run(700); shot(if (dark) "buttons-night" else "buttons-day")
        press("發布"); press("開始使用"); press("通知"); press("更新"); press("放大"); press("縮小"); assertEquals(listOf("發布", "開始", "鈴", "更新", "放大", "縮小"), told); assertTrue(has("3")); press("增加"); run(600); assertTrue(has("4")); press("減少"); press("減少"); run(600); assertTrue(has("2")) } } }
    @Test fun lettersReadOnEveryFace() { // White on a coloured button only where the colour is dark enough; an ordinary face is the opposite of its letters.
        for (c in listOf(0xFF2E9BFF, 0xFFFFD60A, 0xFF34C759, 0xFF6A5CF0, 0xFFFFFFFF).map { Color(it) }) { val i = AppleFace.inkOn(c); assertTrue("$c", kotlin.math.abs(AppleFace.light(i) - AppleFace.light(c)) > .25f) }
        assertEquals(Color.White, AppleFace.plain(Color(0xFFF4F4F4), Color.Black)); assertTrue(AppleFace.light(AppleFace.plain(Color(0xFF1C1C1E), Color.White)) < .4f) }

    /** What the fourteen projects gave the buttons, on one page: the state [step] is what a finger did last. */
    @Composable private fun Moves(step: Int, told: (String) -> Unit) { val p = MaterialTheme.colorScheme; var n by remember { mutableIntStateOf(9) }; LaunchedEffect(step) { if (step > 0) n = 9 + step }
        Column(Modifier.fillMaxSize().padding(18.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) { GlassButton({ told("主要") }) { Text(if (step % 2 == 0) "加入提醒" else "已經加入提醒了") }; GlassOutlinedButton({}, danger = true) { Text("刪除") } }
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) { GlassButton({ told("忙") }, busy = step % 2 == 1) { Text("更新資料") }; GlassTextButton({ told("忙") }, busy = step % 2 == 1) { Text("重新取得") } }
            Row(horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically) { AppleStepper("$n 級", n.toLong(), { n-- }, { n++ }, Modifier.width(170.dp)); Box { GlassIconButton({}) { MorphIcon(if (step % 2 == 0) Icons.Rounded.PlayArrow else Icons.Rounded.Stop, "播放") }; AppleBadge(if (step == 0) 0 else 2 + step, Modifier.align(Alignment.TopEnd).offset(4.dp, (-4).dp)) }; GlassIconButton({}, busy = step % 2 == 1) { Icon(Icons.Rounded.Refresh, "更新") } }
            GlassChoiceGroup(listOf("推薦", "全部", "僅緊急"), step % 3, {}); GlassWeekdayChoices(listOf("一", "二", "三", "四", "五", "六", "日"), setOf(step % 7, 3), {})
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { WordButton("完成", ink = p.primary) { told("完成") }; WordButton("清除", danger = true) { told("清除") }; WordButton("不能按", enabled = false) { told("不該") } }
        } }
    @Test fun theyMoveAsAsked() { for (dark in listOf(false, true)) { val told = ArrayList<String>(); val step = mutableIntStateOf(0); page(dark, { Moves(step.intValue) { told += it } }) { run(700); val name = if (dark) "moves-night" else "moves-day"; shot(name)
        press("加入提醒"); press("完成"); press("清除"); press("更新資料"); assertEquals(listOf("主要", "完成", "清除", "忙"), told); assertTrue(has("9 級")); press("增加"); run(700); assertTrue(has("10 級")); press("減少"); run(700)
        step.intValue = 1; androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()
        if (filming && !dark) { for (f in 0 until 40) { run(16); shot("moves-film-%02d".format(f)) } }
        run(900); shot("$name-1"); assertTrue(has("已經加入提醒了")); assertTrue(has("10 級")); assertTrue(has("3")); assertTrue("busy buttons rest", rests("更新資料") && rests("重新取得") && !rests("完成"))
        step.intValue = 0; androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications(); run(1200); assertTrue(has("加入提醒")) } } }
    @Test fun springsAndHolds() {
        assertEquals(1f, ButtonMotion.damping(0f), 0f); assertEquals(.7f, ButtonMotion.damping(.3f), 1e-6f); assertEquals(2f, ButtonMotion.damping(-.5f), 1e-6f)
        val s = ButtonMotion.apple<Float>(.5f, .2f); assertEquals(157.9f, s.stiffness, .1f); assertEquals(.8f, s.dampingRatio, 1e-6f)
        assertEquals(0f, ButtonMotion.backOut(0f), 1e-5f); assertEquals(1f, ButtonMotion.backOut(1f), 1e-5f); assertTrue(ButtonMotion.backOut(.6f) > 1.05f)
        var w = ButtonMotion.HOLD_FIRST; val all = ArrayList<Long>(); repeat(20) { w = ButtonMotion.holdNext(w); all += w }; assertEquals(120L, all[0]); assertEquals(108L, all[1]); assertEquals(40L, all.last()); assertTrue(all.zipWithNext().all { (a, b) -> b <= a })
        assertTrue(ButtonMotion.otherWords("加入", "已加入")); assertTrue(!ButtonMotion.otherWords("還有 5 秒", "還有 12 秒")) }
}

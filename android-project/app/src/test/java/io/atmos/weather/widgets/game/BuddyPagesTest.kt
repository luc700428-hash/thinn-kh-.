package io.atmos.weather.widgets.game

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
import io.atmos.weather.ui.I18n
import io.atmos.weather.ui.set
import io.atmos.weather.ui.IOS27AppearanceMode
import io.atmos.weather.ui.ThinnAppTheme
import io.atmos.weather.widgets.game.three.Engine3
import io.atmos.weather.widgets.BuddyMood
import androidx.compose.material.icons.filled.Star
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

/**
 * Every page of the buddy's game on a phone, a small phone, a foldable and a tablet: opened, run for a
 * while and pressed. Checks that nothing breaks, that no text is smaller than 14 sp and that no button
 * is off the screen; THINN_FILM=1 keeps the pictures in build/game-sheets/pages.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "zh-rTW-mdpi", application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
class BuddyPagesTest {
    private val app: Application get() = RuntimeEnvironment.getApplication()
    private var w = 400; private var h = 860
    private lateinit var root: View
    private val filming = System.getenv("THINN_FILM") != null; private val dir = File("build/game-sheets/pages").apply { mkdirs() }
    @After fun back() { I18n.set(app, I18n.Lang.ZH_TW); Engine3.flat(false) }

    private fun layout(v: View) { v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)); v.layout(0, 0, w, h) }
    private fun views(): List<View> = listOf(root) + ShadowDialog.getShownDialogs().filter { it.isShowing }.mapNotNull { it.window?.decorView }
    private fun walk(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap { walk(it) }
    private fun nodes(v: View = views().last()): List<SemanticsNode> = if (v is RootForTest) walk(v.semanticsOwner.unmergedRootSemanticsNode) else if (v is ViewGroup) (0 until v.childCount).flatMap { nodes(v.getChildAt(it)) } else emptyList()
    private fun run(ms: Long) { repeat((ms / 16).toInt().coerceAtLeast(1)) { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16)); for (v in views()) { layout(v); android.graphics.RenderNode("f").apply { setPosition(0, 0, w, h); v.draw(beginRecording()); endRecording() } } } }
    private fun has(t: String) = nodes().any { n -> (n.config.getOrNull(SemanticsProperties.Text)?.any { it.text == t } == true || n.config.getOrNull(SemanticsProperties.ContentDescription)?.any { it == t } == true) }
    private fun press(t: String) { val n = nodes().firstOrNull { n -> (n.config.getOrNull(SemanticsProperties.Text)?.any { it.text == t } == true || n.config.getOrNull(SemanticsProperties.ContentDescription)?.any { it == t } == true) } ?: error("no \"$t\" on screen: " + nodes().mapNotNull { it.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { x -> x.text }?.take(14) }); val hit = generateSequence(n) { it.parent }.firstOrNull { it.config.contains(SemanticsActions.OnClick) } ?: error("\"$t\" cannot be pressed"); hit.config[SemanticsActions.OnClick].action!!.invoke(); run(60) }
    private fun shot(name: String) { io.atmos.weather.ui.ButtonGaps.check(name, nodes(), app.resources.displayMetrics.density); if (!filming) return; val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); val v = views().last(); layout(v)
        val reader = android.media.ImageReader.newInstance(w, h, android.graphics.PixelFormat.RGBA_8888, 1); val node = android.graphics.RenderNode("film").apply { setPosition(0, 0, w, h) }; val c = node.beginRecording(); v.draw(c); node.endRecording()
        val r = android.graphics.HardwareRenderer().apply { setSurface(reader.surface); setContentRoot(node); isOpaque = true }; r.createRenderRequest().setWaitForPresent(true).syncAndDraw(); val image = reader.acquireNextImage(); val plane = image.planes[0]; val p = Bitmap.createBitmap(plane.rowStride / plane.pixelStride, h, Bitmap.Config.ARGB_8888).apply { copyPixelsFromBuffer(plane.buffer) }; image.close(); r.destroy(); reader.close(); b.recycle()
        File(dir, "$name.jpg").outputStream().use { p.compress(Bitmap.CompressFormat.JPEG, 92, it) }; p.recycle() }

    private fun page(dark: Boolean = false, content: @Composable () -> Unit, act: () -> Unit) {
        app.getSharedPreferences("thinn_settings", 0).edit().clear().putBoolean("reduce_motion", false).putBoolean("sound_enabled", false).commit(); IOS27AppearanceMode.update(app, if (dark) "dark" else "light")
        val ui = androidx.compose.ui.platform.AndroidUiDispatcher.Main[kotlin.coroutines.ContinuationInterceptor]!!; for (f in listOf("scheduledTrampolineDispatch", "scheduledFrameDispatch")) ui.javaClass.getDeclaredField(f).apply { isAccessible = true }.setBoolean(ui, false)
        val wasPaused = ShadowChoreographer.isPaused(); val delay = ShadowChoreographer.getFrameDelay(); ShadowChoreographer.setPaused(true); ShadowChoreographer.setFrameDelay(Duration.ofMillis(16)); ShadowDialog.reset()
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup(); val a = controller.get(); val view = ComposeView(a)
        try { view.setContent { ThinnAppTheme { Box(Modifier.fillMaxSize().background(androidx.compose.material3.MaterialTheme.colorScheme.background)) { content() } } }; val parent = FrameLayout(a).apply { addView(view, ViewGroup.LayoutParams(-1, -1)) }; a.setContentView(parent); root = parent; run(160); act() }
        finally { view.disposeComposition(); controller.pause().stop().destroy(); ShadowChoreographer.setFrameDelay(delay); ShadowChoreographer.setPaused(wasPaused) }
    }
    /** Places are painted on another thread: gives them real time, then goes on. */
    private fun settle(ms: Long = 700) { repeat(6) { run(ms / 6); Thread.sleep(60) } }
    private fun rich(level: Int = 24): BuddySave = BuddySave().apply { born = true; growth.seen = 4; xp = BuddyGame.startOf(level) + 40; coins = 4321; tickets = 12; shards = 260; today = BuddyGame.day(System.currentTimeMillis()); updated = System.currentTimeMillis(); away = updated - 7 * 3_600_000L; full = 64f; clean = 58f; days = 12; streak = 8; name = "小雲朵"; BuddyItems.all.filterIndexed { i, _ -> i % 3 != 1 }.forEach { owned += it.id }; worn[Slot.HAT] = BuddyItems.all.first { it.slot == Slot.HAT && it.id in owned }.id; look = Look.presets[1].second.copy(); Journey.spread(this)
        trip.skills.clear(); trip.skills.addAll(listOf(Skill.RAIN, Skill.GUST, Skill.BOLT)); trip.stuff.fill(14); listOf("umbrella", "hammer", "blade", "raincoat", "cloudmail", "clover", "moonstone").forEach { id -> Journey.give(this, Journey.gears.first { it.id == id })!!.plus = id.length % 6 }; trip.story.seed = 99L; Journey.refill(this); growth.points[0] = 260; growth.points[3] = 95; growth.points[4] = 40; nurture.hearts = 9; nurture.talents += Talent.FIRST; nurture.picked += listOf(Seed.COTTON, Seed.SUN, Seed.MOON); nurture.album += listOf(Dream.WHALE, Dream.ISLAND); nurture.plots[0].apply { seed = Seed.BERRY; at = updated - 40 * 3_600_000L }; nurture.plots[1].apply { seed = Seed.BELL; at = updated - 2 * 3_600_000L } }
    private fun keep(s: BuddySave) = BuddyGame.store(app, s)
    private val weather get() = java.time.Instant.now().let { now -> io.atmos.weather.domain.model.WeatherSnapshot(io.atmos.weather.domain.model.SampleCities.all.first(), now, now, "test", 24.0, 22.0, 60, 12.0, 1012.0, io.atmos.weather.domain.model.WeatherCondition.PARTLY_CLOUDY, true, null, null, (1..24).map { io.atmos.weather.domain.model.HourlyWeather(now.plusSeconds(it * 3600L), 22.0, 20, 0.0, humidityPct = 60, windKmh = 12.0, weatherCode = 1) }, timeZoneId = "Asia/Taipei") }
    private fun check(what: String) { val bad = nodes().filter { n -> val b = n.boundsInRoot; n.config.contains(SemanticsActions.OnClick) && b.width > 0 && b.height > 0 && (b.left < -1f || b.right > w + 1f) && generateSequence(n) { it.parent }.none { it.config.contains(SemanticsProperties.HorizontalScrollAxisRange) } }; assertTrue("$what: buttons off the side: " + bad.joinToString { it.config.toString().take(90) + it.boundsInRoot }, bad.isEmpty()) }

    private val sizes = listOf(Triple("phone", 400, 860), Triple("small", 340, 640), Triple("fold", 720, 800), Triple("tablet", 1200, 780), Triple("land", 860, 400))
    private fun pages(): List<Pair<String, @Composable (House) -> Unit>> = listOf("name" to { h -> NamePage(h, {}) }, "food" to { h -> FoodPage(h, {}) {} }, "bath" to { h -> BathPage(h) {} }, "walk" to { h -> WalkPage(h) {} }, "games" to { h -> GamesPage(h) {} }, "capsule" to { h -> CapsulePage(h) {} }, "closet" to { h -> ClosetPage(h) {} }, "face" to { h -> FaceStudio(h, {}) }, "daily" to { h -> DailyPage(h) {} }, "medals" to { h -> MedalsPage(h) {} }, "events" to { h -> EventsPage(h) {} }, "fortune" to { h -> FortunePage(h) {} }, "ability" to { h -> AbilityPage(h) {} }, "bag" to { h -> BagPage(h) {} }, "story" to { h -> StoryPage(h) {} }, "sound" to { h -> SoundPage(h) {} }, "growth" to { h -> GrowthPage(h) {} }, "wish" to { h -> GamePage(h, "養成", {}) { WishCard(h); WeekCard(h); LiveCard(h, Live(Surprise.RAINMAN, "t", 0L, System.currentTimeMillis() + 2_800_000L), System.currentTimeMillis()); LiveCard(h, Live(Surprise.STALL, "u", 0L, System.currentTimeMillis() + 800_000L), System.currentTimeMillis()) } }, "garden" to { h -> GamePage(h, "養成", {}) { Garden(h) } }, "dreams" to { h -> GamePage(h, "養成", {}) { Dreams(h) } }, "talents" to { h -> GamePage(h, "養成", {}) { TalentTree(h) { androidx.compose.material.icons.Icons.Default.Star } } }, "map" to { h -> StoryPage(h) {} }, "grew" to { h -> GrewPage(h, Age.entries[2]) {} }, "birth" to { h -> BirthPage(h) {} }, "names" to { h -> NamePage(h, {}, first = true) }, "spoils" to { _ -> Box(Modifier.fillMaxSize()) { SpoilsCard(house(), "勝利！", Journey.Spoils(Reward(coins = 64, xp = 80), listOf(Stuff.SPARK to 2), null, 2, listOf(true, false, true))) {} } })
    private fun house(): House = House(app, null).apply { snapshot = weather }

    @Test fun homeOnEveryScreen() { for ((n, a, b) in sizes) { w = a; h = b; keep(rich()); page(dark = n == "fold", { BuddyWorld(weather) {} }) { settle(1400); check("home $n"); shot("home-$n"); if (n == "phone") { nodes().first { it.config.contains(SemanticsActions.ScrollBy) && it.config.contains(SemanticsProperties.VerticalScrollAxisRange) }.config[SemanticsActions.ScrollBy].action!!.invoke(0f, 600f); settle(400); shot("home-phone-2") } } } }
    @Test fun everyPageOnEveryScreen() { val only = System.getenv("THINN_PAGE"); for ((id, content) in pages()) { if (only != null && id !in only.split(",")) continue; for ((n, a, b) in sizes) { w = a; h = b; keep(rich().apply { if (id == "map") Journey.begin(this) }); page(dark = n == "small" || n == "fold", { content(remember0 { house() }) }) { settle(900); check("$id $n"); shot("$id-$n") } } } }
    @Composable private fun <T> remember0(x: () -> T): T = androidx.compose.runtime.remember { x() }

    @Test fun aWholeChapterIsPlayable() { Engine3.flat(true); w = 400; h = 860; keep(rich(30)); page(false, { StoryPage(remember0 { house() }) {} }) { settle(1200); shot("story-title"); fun tapOn() { nodes().first { it.config.contains(SemanticsActions.OnClick) && it.boundsInRoot.height > h * .8f }.config[SemanticsActions.OnClick].action!!.invoke(); run(50) }
        tapOn(); run(1200); shot("story-line"); repeat(12) { if (!has("背包")) tapOn() }; settle(600); shot("story-map"); assertTrue(has("背包"))
        // The first place on the way is always a fight.
        press(nodes().first { it.config.getOrNull(SemanticsProperties.ContentDescription)?.any { t -> t == "戰鬥" } == true && it.config.getOrNull(SemanticsProperties.Disabled) == null }.config[SemanticsProperties.ContentDescription].first()); settle(900); assertTrue(has("攻擊")); shot("battle-phone"); check("battle") } }
    @Test fun battleOnWideScreens() { Engine3.flat(true); for ((n, a, b) in sizes) { w = a; h = b; keep(rich(30).apply { Journey.begin(this) }); page(false, { val hs = remember0 { house() }; val told = Story.chapter(2, hs.save.trip.story); BattleView(hs, told, Node(1, 0, Spot.FIGHT, emptyList()), rememberPlace(told.chapter.place, false, hs.sky, w, h), 1f, {}) {} }) { settle(2200); check("battle $n"); shot("battle-$n") } } }
    /** The very first start: one's own traveller, then the companion, then the names, and only then the world. */
    @Test fun aNewPlayerMakesBothAndNamesThem() { w = 400; h = 860; app.deleteSharedPreferences("thinn_buddy_game"); page(false, { BuddyWorld(weather) {} }) { settle(1400); assertTrue(has("你想當誰？")); shot("first-0"); nodes().first { it.config.getOrNull(SemanticsProperties.TestTag) == "who-boy" }.let { n -> generateSequence(n) { it.parent }.first { it.config.contains(SemanticsActions.OnClick) } }.config[SemanticsActions.OnClick].action!!.invoke(); settle(900); shot("first-1")
        fun next() { nodes().first { it.config.getOrNull(SemanticsProperties.TestTag) == "birth-next" }.let { n -> generateSequence(n) { it.parent }.first { it.config.contains(SemanticsActions.OnClick) } }.config[SemanticsActions.OnClick].action!!.invoke(); settle(900) }
        assertTrue(has("創造你的旅人")); next(); assertTrue(has("創造你的夥伴")); shot("first-2"); next(); assertTrue(has("替你們取名字")); shot("first-3"); assertFalse(BuddyGame.load(app).born)
        for ((tag, name) in listOf("hero-name" to "阿晴", "buddy-name" to "小雲")) nodes().first { it.config.getOrNull(SemanticsProperties.TestTag) == tag }.config[SemanticsActions.SetText].action!!.invoke(androidx.compose.ui.text.AnnotatedString(name)); settle(300)
        nodes().first { it.config.getOrNull(SemanticsProperties.TestTag) == "names-done" }.let { n -> generateSequence(n) { it.parent }.first { it.config.contains(SemanticsActions.OnClick) } }.config[SemanticsActions.OnClick].action!!.invoke(); settle(1400); shot("first-4")
        val s = BuddyGame.load(app); assertTrue(s.born); assertTrue("a boy was chosen", s.hero.boy); assertEquals("阿晴", s.heroName); assertEquals("小雲", s.name); assertTrue(has("養成")) } }

    /** 2026-12-24: 「男生在捏臉的時候很多東西不能點擊」: with a real finger, on a boy as on a girl. */
    @Test fun everythingInTheStudioTakesAFinger() { w = 400; h = 860; for (boy in listOf(false, true)) { keep(rich().apply { hero = HeroStyle.fresh(boy).apply { look.ownHair = true } }); lateinit var hs: House; page(false, { hs = remember0 { house() }; FaceStudio(hs, {}, only = true) }) { settle(700)
        fun finger(x: Float, y: Float, x2: Float = x, y2: Float = y) { val t = android.os.SystemClock.uptimeMillis(); val far = x != x2 || y != y2; val steps = if (far) 12 else 1
            fun send(act: Int, k: Float) { val e = android.view.MotionEvent.obtain(t, android.os.SystemClock.uptimeMillis(), act, x + (x2 - x) * k, y + (y2 - y) * k, 0); views().last().dispatchTouchEvent(e); e.recycle(); run(16) }
            send(android.view.MotionEvent.ACTION_DOWN, 0f); if (far) { for (i in 1..steps) send(android.view.MotionEvent.ACTION_MOVE, i / steps.toFloat()); repeat(6) { send(android.view.MotionEvent.ACTION_MOVE, 1f) } } else run(32); send(android.view.MotionEvent.ACTION_UP, 1f); run(if (far) 700 else 140) }
        /** Brings it into sight as a finger does: up the page, or along its row. */
        fun seen(find: () -> SemanticsNode): SemanticsNode { repeat(16) { val n = find(); val b = n.boundsInRoot; if (b.height >= n.size.height * .9f && b.width >= n.size.width * .9f) return n; val at = n.positionInRoot; val up = generateSequence(n.parent) { it.parent }.toList(); val tall = up.lastOrNull { it.config.contains(SemanticsProperties.VerticalScrollAxisRange) }?.boundsInRoot; val wide = up.firstOrNull { it.config.contains(SemanticsProperties.HorizontalScrollAxisRange) }?.boundsInRoot
            if (tall != null && at.y + n.size.height > tall.bottom) finger(200f, tall.bottom - 30f, 200f, tall.bottom - 150f) else if (tall != null && at.y < tall.top) finger(200f, tall.top + 30f, 200f, tall.top + 150f) else if (wide != null) { val y = wide.center.y; if (at.x < wide.left) finger(80f, y, 260f, y) else finger(300f, y, 130f, y) } }; return find() }
        fun touch(find: () -> SemanticsNode) { val b = seen(find).boundsInRoot; finger(b.center.x, b.center.y) }
        fun tag(t: String): SemanticsNode { return nodes().first { it.config.getOrNull(SemanticsProperties.TestTag) == t } }
        fun text(t: String): SemanticsNode { return nodes().first { n -> n.config.getOrNull(SemanticsProperties.Text)?.any { it.text == t } == true } }
        val who = if (boy) "boy" else "girl"; for ((tab, inside) in listOf("耳朵與尾巴" to "耳朵與頭飾", "服裝" to "披風", "帽子與眼鏡" to "眼鏡", "髮型" to "瀏海")) { touch { text(tab) }; assertTrue("$who: $tab does not open", has(inside)) }
        val piece = if (boy) 11 else 1; touch { tag("part-bang-$piece") }; touch { tag(if (boy) "part-side-7" else "part-side-1") }; touch { tag(if (boy) "part-rear-17" else "part-rear-1") }; touch { nodes().first { it.config.getOrNull(SemanticsProperties.ContentDescription)?.any { x -> x == HeroStyle.DYES[2].first } == true } }; touch { text("耳朵與尾巴") }; touch { tag("part-ear-2") }; touch { tag("part-tail-1") }; touch { text("服裝") }; touch { text("紅葉斗篷") }; touch { text("眼妝") }; touch { text("扇形") }; touch { tag("step-up-LASHES") }; settle(300) }
        val s = hs.save.hero; assertEquals("$boy bang", if (boy) 11 else 1, s.bang); assertEquals("$boy side", if (boy) 7 else 1, s.side); assertEquals("$boy rear", if (boy) 17 else 1, s.rear); assertEquals("$boy hair", 2, s.hairColor); assertFalse("$boy own hair", s.look.ownHair); assertEquals("$boy ears", 2, s.ears); assertEquals("$boy tail", 1, s.tail); assertEquals("$boy outfit", 1, s.outfit); assertEquals("$boy lash", LashShape.entries.first { it.label == "扇形" }, s.look.lash); assertTrue("$boy lashes", s.look[Trait.LASHES] > (if (boy) .6f else .35f)) } }

    /** 2026-12-24: 「把我們的雲加回來，並且可以自定義」: a cloud whatever the sky does, in a colour of its own, in the game and on the widgets; a throw of the dice keeps it. */
    @Test fun theCloudIsBackAndOnesOwn() { w = 400; h = 860; keep(rich()); lateinit var hs: House; page(false, { hs = remember0 { house() }; FaceStudio(hs, {}, only = false) }) { settle(700); shot("cloud-0"); fun tag(t: String): SemanticsNode { return nodes().first { it.config.getOrNull(SemanticsProperties.TestTag) == t } }
        fun tap(t: String) { val b = tag(t).boundsInRoot; val at = android.os.SystemClock.uptimeMillis(); for (act in listOf(android.view.MotionEvent.ACTION_DOWN, android.view.MotionEvent.ACTION_UP)) { val e = android.view.MotionEvent.obtain(at, android.os.SystemClock.uptimeMillis(), act, b.center.x, b.center.y, 0); views().last().dispatchTouchEvent(e); e.recycle(); run(48) }; run(200) }
        tap("shape-CLOUD"); tap("old-cloud"); shot("cloud-old"); tap("tint-晴空藍"); settle(400); shot("cloud-1") }
        System.getenv("THINN_FACES")?.let { d -> for ((n, m) in listOf("CALM" to "gentle", "HAPPY" to "smile", "LAUGH" to "laugh", "SAD" to "sad", "LOVE" to "love")) { val b = android.graphics.Bitmap.createBitmap(1024, 1024, android.graphics.Bitmap.Config.ARGB_8888); io.atmos.weather.widgets.game.three.FaceArt.spirit(b, Look.oldCloud(), Mien.named(m), null, null, .2f, 0f, 0f, .8f, .5f); java.io.File(d, "spirit_$n.png").outputStream().use { o -> b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, o) } } }
        val s = hs.save; assertEquals(Shape.CLOUD, s.look.form); assertTrue(s.look.ownBody); assertEquals(205f, s.look[Trait.BODY_HUE], 1f); assertEquals("kept", Shape.CLOUD, Look.from(s.look.json()).form); assertEquals("nobody's companion changes by itself", Shape.WEATHER, Look.from(org.json.JSONObject()).form)
        for (k in io.atmos.weather.widgets.Q3Resources.Kind.entries) { assertEquals(k.name, 1, widgetDress(s, k.name).body); assertFalse(k.name, Shape.CLOUD.drawn(k).name.let { it.startsWith("SUN") || it == "MOON" || it.startsWith("PARTLY") }); Shape.entries.forEach { it.drawn(k) } } }

    /** A capsule turned, watched to the end, and what came out is in the closet. */
    @Test fun aCapsuleOpens() { w = 400; h = 860; keep(rich()); val before = BuddyGame.load(app).pulls; page(false, { CapsulePage(remember0 { house() }) {} }) { settle(700); press("用扭蛋券轉 1 次"); run(700); shot("capsule-turn"); run(1500); shot("capsule-open"); run(900); shot("capsule-item"); assertEquals(before + 1, BuddyGame.load(app).pulls) } }
}

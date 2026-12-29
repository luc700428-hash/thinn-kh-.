package io.atmos.weather.ui

import android.app.Application
import android.graphics.Bitmap
import android.view.View
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.text.TextLayoutResult
import androidx.lifecycle.ViewModelStore
import io.atmos.weather.domain.model.*
import io.atmos.weather.domain.repository.*
import io.atmos.weather.presentation.home.*
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.*
import java.io.File

/**
 * Every page, scrolled from top to bottom, on a small phone with normal text and on a regular phone
 * with large text in dark mode: no text may be clipped, run off the screen or sit on top of other
 * text. Each position is also saved as a picture for review.
 */
abstract class UiLayoutAuditFixture : WeatherInformationRenderingFixture() {
    override val stillAnimations = false
    private val ctx: Application get() = RuntimeEnvironment.getApplication()
    abstract val dark: Boolean
    abstract val scale: Float
    abstract val tag: String
    private val out by lazy { File("build/ui-audit/$tag").apply { deleteRecursively(); mkdirs() } }
    @After fun back() = I18n.set(ctx, I18n.Lang.ZH_TW)

    private fun label(n: SemanticsNode) = if (n.config.contains(SemanticsProperties.Text)) n.config[SemanticsProperties.Text].joinToString { it.text } else ""
    private fun layoutOf(n: SemanticsNode): TextLayoutResult? {
        if (!n.config.contains(SemanticsActions.GetTextLayoutResult)) return null
        val r = mutableListOf<TextLayoutResult>()
        return if (n.config[SemanticsActions.GetTextLayoutResult].action?.invoke(r) == true) r.firstOrNull() else null
    }
    private fun ancestors(n: SemanticsNode): List<SemanticsNode> = generateSequence(n.parent) { it.parent }.toList()
    private fun inHorizontalScroll(n: SemanticsNode) = ancestors(n).any { it.config.contains(SemanticsProperties.HorizontalScrollAxisRange) }
    /** The visible part of the node: clipped by every scrolling ancestor. */
    private fun visible(n: SemanticsNode): Rect {
        var r = n.boundsInRoot
        ancestors(n).filter { it.config.contains(SemanticsProperties.VerticalScrollAxisRange) || it.config.contains(SemanticsProperties.HorizontalScrollAxisRange) }
            .forEach { r = r.intersect(it.boundsInRoot) }
        return r
    }

    private fun check(view: View, screen: String, into: MutableSet<String>) {
        // With the strip open the weather page waits underneath, covered: only what is on the strip can be read.
        val strip = nodes(view).firstOrNull { it.config.contains(SemanticsProperties.TestTag) && it.config[SemanticsProperties.TestTag] == "melt-strip" }
        val all = if (strip == null) nodes(view) else nodes(view).filter { n -> ancestors(n).any { it.id == strip.id } }
        // A row a list keeps for the next one stays where it last was, but is not on the page.
        val texts = all.filter { it.config.contains(SemanticsProperties.Text) && it.layoutInfo.isPlaced && label(it).isNotBlank() }
        for (n in texts) {
            val l = layoutOf(n) ?: continue
            // A box squeezed to almost nothing is an expand/collapse animation in progress, not a layout.
            if (l.size.width < 12) continue
            val t = label(n).replace("\n", " ").take(40)
            val ellipsized = (0 until l.lineCount).any { l.isLineEllipsized(it) }
            // Cut off: wider than its room, or more lines than allowed, without a 「…」 to say so.
            // Measured by what is drawn: a line wider than the text's box, or lines below its bottom.
            val widest = (0 until l.lineCount).maxOfOrNull { l.getLineRight(it) - l.getLineLeft(it) } ?: 0f
            val tall = if (l.lineCount > 0) l.getLineBottom(l.lineCount - 1) else 0f
            val cutLines = l.multiParagraph.didExceedMaxLines && !ellipsized && l.layoutInput.text.text.length > l.getLineEnd(l.lineCount - 1, true) + 1
            if (!ellipsized && (widest > l.size.width + 2f || tall > l.size.height + 3f || cutLines)) into += "$screen · 文字被裁切：「$t」 (${widest.toInt()}/${l.size.width}, ${tall.toInt()}/${l.size.height})"
            val b = visible(n)
            if (b.width <= 0f || b.height <= 0f) continue
            if (!inHorizontalScroll(n) && (n.boundsInRoot.left < -1f || n.boundsInRoot.right > windowWidth + 1f)) into += "$screen · 超出螢幕：「$t」"
        }
        ButtonGaps.tooClose(all, 1f, ::visible).forEach { into += "$screen · $it" }
        // Two texts on top of each other (not one inside the other's container).
        // The floating tab bar sits over the page on purpose (content scrolls beneath it).
        fun inTabBar(n: SemanticsNode) = (listOf(n) + ancestors(n)).any { it.config.contains(SemanticsProperties.Role) && it.config[SemanticsProperties.Role] == androidx.compose.ui.semantics.Role.Tab }
        val shown = texts.filterNot(::inTabBar).map { it to visible(it) }.filter { it.second.width > 2f && it.second.height > 2f && it.second.top >= 0f && it.second.bottom <= windowHeight }
        for (i in shown.indices) for (j in i + 1 until shown.size) {
            val (a, ra) = shown[i]; val (b, rb) = shown[j]
            if (a.id == b.id || ancestors(a).any { it.id == b.id } || ancestors(b).any { it.id == a.id }) continue
            val x = ra.intersect(rb)
            if (x.width <= 3f || x.height <= 3f) continue
            val smaller = minOf(ra.width * ra.height, rb.width * rb.height)
            if (x.width * x.height > smaller * .25f) into += "$screen · 文字重疊：「${label(a).take(20)}」與「${label(b).take(20)}」"
        }
    }

    private var shots = 0
    private fun shot(view: View, name: String) {
        val b = pump(view)
        val small = Bitmap.createScaledBitmap(b, b.width / 2, b.height / 2, true)
        File(out, "%03d-%s.png".format(shots++, name.replace(Regex("[^A-Za-z0-9_-]"), "_"))).outputStream().use { small.compress(Bitmap.CompressFormat.PNG, 90, it) }
        b.recycle(); small.recycle()
    }

    /** The screen, then each vertical list scrolled step by step to its end. */
    private fun sweep(view: View, screen: String, into: MutableSet<String>) {
        check(view, screen, into); shot(view, screen)
        val scrollers = nodes(view).filter { it.config.contains(SemanticsActions.ScrollBy) && it.config.contains(SemanticsProperties.VerticalScrollAxisRange) }
            .sortedByDescending { it.boundsInRoot.height }.take(1).map { it.id }
        for (id in scrollers) for (step in 1..14) {
            val node = nodes(view).firstOrNull { it.id == id } ?: break
            val range = node.config[SemanticsProperties.VerticalScrollAxisRange]
            if (range.value() >= range.maxValue() - 1f) break
            node.config[SemanticsActions.ScrollBy].action!!.invoke(0f, windowHeight * .75f)
            // The list glides there: measured once it lies still, not on its way.
            var was = Float.NaN; for (wait in 0 until 12) { pump(view).recycle(); val at = nodes(view).firstOrNull { it.id == id }?.config?.get(SemanticsProperties.VerticalScrollAxisRange)?.value?.invoke() ?: break; if (at == was) break; was = at }
            pump(view).recycle(); check(view, "$screen↓$step", into); shot(view, "$screen-$step")
        }
    }

    private fun screens(s: WeatherSnapshot): List<Pair<String, @Composable () -> Unit>> = listOf<Pair<String, @Composable () -> Unit>>(
        "settings" to { AppGlassSettingsPage(WeatherAppearance(), {}, false, {}, {}, {}, {}, {}) },
        "tools" to { AppGlassToolsPage({}, {}, {}, {}) },
        "widgets" to { WidgetSettingsPage {} },
        "island" to { IslandSettingsPage {} },
        "reminders" to { Column(Modifier.verticalScroll(rememberScrollState())) { io.atmos.weather.comfort.ComfortSections {} } },
        "notifications" to { io.atmos.weather.comfort.NotificationCenterPage {} },
        "briefings" to { io.atmos.weather.briefing.WeatherBriefingSettingsPage {} },
        "lifestyle" to { io.atmos.weather.lifestyle.LifestyleSettingsPage {} },
        "outfit" to { io.atmos.weather.lifestyle.OutfitPage(s, false, {}, {}) },
        "appearance" to { IOS27AppearancePage({}) },
        "theme" to { ThemeColorPage {} },
        "seismic-settings" to { io.atmos.weather.earthquake.EarthquakeSettingsPage {} },
        "earthquakes" to { io.atmos.weather.earthquake.EarthquakeCenterPage {} },
        "diagnostics" to { SettingsDiagnosticsPage {} },
        "alarms" to { io.atmos.weather.alarm.WeatherAlarmPage {} },
        "insights" to { io.atmos.weather.insights.WeatherInsightsPage(s, false) {} },
        "marine" to { io.atmos.weather.ocean.MarinePage(s.city) {} },
        "sky" to { io.atmos.weather.sky.SkyPlannerPage(s.city, "Asia/Taipei") {} },
        "typhoon" to { io.atmos.weather.typhoon.TyphoonCenterPage(emptyList(), {}) },
        "cwa-alerts" to { io.atmos.weather.alerts.CwaAlertsPage(onClose = {}) },
    ) + listOf("closure", "kit", "shelter", "disaster", "transit").map<String, Pair<String, @Composable () -> Unit>> { id ->
        Pair("life-$id", @Composable { io.atmos.weather.life.LifeFeaturePage(id, s) {} })
    }

    @Test fun everyPageLaysOutCleanly() {
        installOfflineWorkspaceNetwork(); initializeWorkspaceWorkers(ctx)
        I18n.set(ctx, I18n.Lang.ZH_TW)
        val problems = sortedSetOf<String>()
        val repo = object : WeatherDataRepository { override suspend fun load(city: WeatherCity, forceRefresh: Boolean) = WeatherLoadResult.Success(weather().copy(city = city), false, false) }
        val store = ViewModelStore(); val vm = WeatherViewModel(repo, ctx); store.put("weather", vm)
        try {
            runCatching {
                render(dark, scale, "audit-home-$tag", { AdaptiveWindowProvider { WeatherHomeScreen(vm, {}) } }) { view, _ ->
                    repeat(6) { pump(view).recycle() }
                    sweep(view, "首頁", problems)
                    // The five pages of the strip; the island on the home page leads in, their own names on.
                    val isle = nodes(view).single { it.config.contains(SemanticsProperties.TestTag) && it.config[SemanticsProperties.TestTag] == "home-isle" }
                    nodes(view).first { n -> n.config.contains(SemanticsActions.OnClick) && ancestors(n).any { it.id == isle.id } }.config[SemanticsActions.OnClick].action!!.invoke()
                    for (page in io.atmos.weather.melt.Subject.entries) {
                        settle(view) { nodes(view).any { it.config.contains(SemanticsProperties.TestTag) && it.config[SemanticsProperties.TestTag] == "melt-tab-${page.name}" } }
                        nodes(view).first { it.config.contains(SemanticsProperties.TestTag) && it.config[SemanticsProperties.TestTag] == "melt-tab-${page.name}" }.config[SemanticsActions.OnClick].action!!.invoke()
                        settle(view) { nodes(view).any { it.config.contains(SemanticsProperties.TestTag) && it.config[SemanticsProperties.TestTag] == "melt-page-${page.name}" && it.boundsInRoot.left in -1f..1f } }
                        repeat(4) { pump(view).recycle() }
                        sweep(view, page.label, problems)
                    }
                }
            }.onFailure { problems += "‼ home: ${it.javaClass.simpleName} ${it.message?.take(100)}" }
        } finally { store.clear() }
        for ((name, screen) in screens(weather())) runCatching {
            render(dark, scale, "audit-$name-$tag", { AdaptiveWindowProvider { androidx.compose.foundation.layout.Box(Modifier.background(androidx.compose.material3.MaterialTheme.colorScheme.background)) { screen() } } }) { view, _ ->
                repeat(3) { pump(view).recycle() }
                // Pages shown as a sheet live in their own window: audit that window.
                val sheet = org.robolectric.shadows.ShadowDialog.getShownDialogs().lastOrNull { it.isShowing }?.window?.decorView
                sweep(sheet ?: view, name, problems)
                org.robolectric.shadows.ShadowDialog.getShownDialogs().forEach { runCatching { it.dismiss() } }
            }
        }.onFailure { problems += "‼ $name: ${it.javaClass.simpleName} ${it.message?.take(100)}" }
        File(out, "report.txt").writeText(problems.joinToString("\n"))
        assertTrue("Layout problems (${problems.size}):\n" + problems.take(60).joinToString("\n"), problems.isEmpty())
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "zh-rTW-mdpi", application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
class UiLayoutAuditSmallPhoneTest : UiLayoutAuditFixture() {
    override val windowWidth = 360; override val windowHeight = 760
    override val dark = false; override val scale = 1f; override val tag = "small-light"
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "zh-rTW-mdpi", application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
class UiLayoutAuditLargeTextTest : UiLayoutAuditFixture() {
    override val windowWidth = 412; override val windowHeight = 900
    override val dark = true; override val scale = 1.3f; override val tag = "large-dark"
}

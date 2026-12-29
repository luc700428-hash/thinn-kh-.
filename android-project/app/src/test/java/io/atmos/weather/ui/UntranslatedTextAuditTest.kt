package io.atmos.weather.ui

import android.app.Application
import android.view.View
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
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
 * Every screen, drawn in English (and Hong Kong Chinese for the Taiwan-only words): any text,
 * label or spoken description still written in Taiwan Chinese characters is a missed translation.
 * The whole list is written to build/untranslated/<lang>.txt so a miss can be fixed at once.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35],qualifiers="en-mdpi",application=Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
class UntranslatedTextAuditTest:IPadFixture() {
    override var windowWidth=412
    override var windowHeight=915
    private val ctx:Application get()=RuntimeEnvironment.getApplication()
    @After fun back()=I18n.set(ctx,I18n.Lang.ZH_TW)

    private val han=Regex("[\\u4e00-\\u9fff]")
    /** Names a language is listed by, in its own script, the greeting each says for itself on the language page, and the app's own name. */
    private val allowed=setOf("你好","繁體中文（臺灣）","繁體中文（香港）","简体中文","日本語","한국어","thinn-khì",
        // The nearest shelter to the fixture's place, by the name on its own sign.
        "信義國小")

    private fun texts(n:SemanticsNode):List<String> = buildList {
        if(n.config.contains(SemanticsProperties.Text))n.config[SemanticsProperties.Text].forEach{add(it.text)}
        if(n.config.contains(SemanticsProperties.ContentDescription))n.config[SemanticsProperties.ContentDescription].forEach{add("🔈"+it)}
        if(n.config.contains(SemanticsProperties.EditableText))add(n.config[SemanticsProperties.EditableText].text)
        if(n.config.contains(SemanticsProperties.StateDescription))add("🔈"+n.config[SemanticsProperties.StateDescription])
    }
    private fun collect(view:View,into:MutableMap<String,MutableSet<String>>,screen:String) {
        nodes(view).flatMap{texts(it)}.filter{han.containsMatchIn(it)&&it.removePrefix("🔈").trim() !in allowed}
            .forEach{into.getOrPut(it.trim()){mutableSetOf()}+=screen}
    }
    /** Collects the screen, then every scrolling list on it from top to bottom. */
    private fun sweep(view:View,into:MutableMap<String,MutableSet<String>>,screen:String) {
        collect(view,into,screen)
        val scrollers=nodes(view).filter{it.config.contains(SemanticsActions.ScrollBy)&&it.config.contains(SemanticsProperties.VerticalScrollAxisRange)}.map{it.id}
        for(id in scrollers) repeat(30) {
            val node=nodes(view).firstOrNull{it.id==id}?:return@repeat
            val range=node.config[SemanticsProperties.VerticalScrollAxisRange]
            if(range.value()>=range.maxValue()-1f)return@repeat
            node.config[SemanticsActions.ScrollBy].action!!.invoke(0f,windowHeight*.7f)
            pump(view).recycle();collect(view,into,screen)
        }
    }
    private fun audit(name:String,into:MutableMap<String,MutableSet<String>>,content:@Composable ()->Unit) {
        runCatching{render(false,1f,"untranslated-$name",{AdaptiveWindowProvider{content()}}){view,_->repeat(3){pump(view).recycle()};sweep(view,into,name)}}
            .onFailure{into.getOrPut("‼ $name failed: ${it.javaClass.simpleName} ${it.message?.take(100)}"){mutableSetOf()}+=name}
    }

    private fun screens(snapshot:WeatherSnapshot):List<Pair<String,@Composable ()->Unit>> = listOf<Pair<String,@Composable ()->Unit>>(
        "settings" to {AppGlassSettingsPage(WeatherAppearance(),{},false,{},{},{},{},{})},
        "tools" to {AppGlassToolsPage({},{},{},{})},
        "widgets" to {WidgetSettingsPage{}},
        "island" to {IslandSettingsPage{}},
        "reminders" to {Column(Modifier.verticalScroll(rememberScrollState())){io.atmos.weather.comfort.ComfortSections{}}},
        "notifications" to {io.atmos.weather.comfort.NotificationCenterPage{}},
        "briefings" to {io.atmos.weather.briefing.WeatherBriefingSettingsPage{}},
        "lifestyle" to {io.atmos.weather.lifestyle.LifestyleSettingsPage{}},
        "outfit" to {io.atmos.weather.lifestyle.OutfitPage(snapshot,false,{},{})},
        "language" to {LanguagePage{}},
        "appearance" to {IOS27AppearancePage({})},
        "theme" to {ThemeColorPage{}},
        "seismic-settings" to {io.atmos.weather.earthquake.EarthquakeSettingsPage{}},
        "seismic-push" to {io.atmos.weather.push.SeismicPushSettingsPage{}},
        "earthquakes" to {io.atmos.weather.earthquake.EarthquakeCenterPage{}},
        "world-quakes" to {io.atmos.weather.earthquake.WorldQuakePage(25.03,121.56)},
        "diagnostics" to {SettingsDiagnosticsPage{}},
        "alarms" to {io.atmos.weather.alarm.WeatherAlarmPage{}},
        "sponsor" to {io.atmos.weather.support.SponsorPage{}},
        "updates" to {io.atmos.weather.update.AppUpdatePage{}},
        "buddy" to {io.atmos.weather.widgets.game.BuddyWorld(snapshot){}},
        "tasks" to {io.atmos.weather.task.TaskCenterPage{}},
        "insights" to {io.atmos.weather.insights.WeatherInsightsPage(snapshot,false){}},
        "marine" to {io.atmos.weather.ocean.MarinePage(snapshot.city){}},
        "sky" to {io.atmos.weather.sky.SkyPlannerPage(snapshot.city,"Asia/Taipei"){}},
        "typhoon" to {io.atmos.weather.typhoon.TyphoonCenterPage(emptyList(),{})},
        "cwa-alerts" to {io.atmos.weather.alerts.CwaAlertsPage(onClose={})},
    )+listOf("pressure","calendar","rules","family","snap","closure","water","kit","shelter","disaster","transit").map<String,Pair<String,@Composable ()->Unit>>{id->
        Pair("life-$id",@Composable {io.atmos.weather.life.LifeFeaturePage(id,snapshot){}})
    }

    private fun report(lang:I18n.Lang,found:Map<String,Set<String>>) {
        val dir=File("build/untranslated").apply{mkdirs()}
        File(dir,"${lang.code}.txt").writeText(found.entries.sortedBy{it.key}.joinToString("\n"){"${it.key.replace("\n","\\n")}\t${it.value.sorted().joinToString(",")}"})
    }

    @Test fun everyScreenIsFullyTranslated() {
        installOfflineWorkspaceNetwork();initializeWorkspaceWorkers(ctx)
        val found=mutableMapOf<String,MutableSet<String>>()
        I18n.set(ctx,I18n.Lang.EN)
        val repo=object:WeatherDataRepository{override suspend fun load(city:WeatherCity,forceRefresh:Boolean)=WeatherLoadResult.Success(weather().copy(city=city),false,false)}
        val store=ViewModelStore();val vm=WeatherViewModel(repo,ctx);store.put("weather",vm)
        try {
            runCatching{render(false,1f,"untranslated-home",{AdaptiveWindowProvider{WeatherHomeScreen(vm,{})}}){view,_->
                repeat(6){pump(view).recycle()}
                sweep(view,found,"home")
                // Each tab of the dock, and its pages.
                val tabs=nodes(view).filter{it.config.contains(SemanticsProperties.Role)&&it.config[SemanticsProperties.Role]==androidx.compose.ui.semantics.Role.Tab&&it.config.contains(SemanticsActions.OnClick)}.map{it.id}
                val seen=mutableSetOf<String>()
                for(id in tabs) {
                    val tab=nodes(view).firstOrNull{it.id==id}?:continue
                    val label=texts(tab).firstOrNull()?.removePrefix("🔈")?:"tab$id"
                    tab.config[SemanticsActions.OnClick].action!!.invoke();repeat(4){pump(view).recycle()}
                    sweep(view,found,"tab:$label")
                }
                // The island on the home page opens the strip: each of its five pages.
                nodes(view).first{it.id==tabs.first()}.config[SemanticsActions.OnClick].action!!.invoke();repeat(6){pump(view).recycle()}
                val isle=nodes(view).first{it.config.contains(SemanticsProperties.TestTag)&&it.config[SemanticsProperties.TestTag]=="home-isle"}
                nodes(view).first{n->n.config.contains(SemanticsActions.OnClick)&&generateSequence(n){it.parent}.any{it.id==isle.id}}.config[SemanticsActions.OnClick].action!!.invoke();repeat(6){pump(view).recycle()}
                for(page in io.atmos.weather.melt.Subject.entries) {
                    val name=nodes(view).firstOrNull{it.config.contains(SemanticsProperties.TestTag)&&it.config[SemanticsProperties.TestTag]=="melt-tab-${page.name}"}?:break
                    name.config[SemanticsActions.OnClick].action!!.invoke();repeat(8){pump(view).recycle()}
                    sweep(view,found,"page:${page.name}");seen+="page:${page.name}"
                }
                assertTrue("The pages of the strip were not reached: $seen",seen.size==io.atmos.weather.melt.Subject.entries.size)
            }}.onFailure{found.getOrPut("‼ home failed: ${it.javaClass.simpleName} ${it.message?.take(100)}"){mutableSetOf()}+="home"}
        } finally {store.clear()}
        for((name,screen) in screens(weather()))audit(name,found,screen)
        report(I18n.Lang.EN,found)
        assertTrue("Untranslated (${found.size}):\n"+found.entries.take(80).joinToString("\n"){"${it.key} ← ${it.value.sorted().joinToString()}"},found.isEmpty())
    }
}

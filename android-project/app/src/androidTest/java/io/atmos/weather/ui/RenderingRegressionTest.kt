package io.atmos.weather.ui

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.platform.LocalDensity
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.espresso.IdlingPolicies
import androidx.test.platform.app.InstrumentationRegistry
import io.atmos.weather.CrashDiagnostics
import io.atmos.weather.domain.model.*
import io.atmos.weather.domain.repository.WeatherDataRepository
import io.atmos.weather.domain.repository.WeatherLoadResult
import io.atmos.weather.presentation.home.WeatherHomeScreen
import io.atmos.weather.presentation.home.WeatherViewModel
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.Instant
import java.util.concurrent.TimeUnit
import kotlin.math.abs

@RunWith(AndroidJUnit4::class)
class RenderingRegressionTest {
    @get:Rule val compose=createComposeRule()
    companion object {
        /** Set once PixelCopy has kept timing out on this emulator; see captureSettled(). */
        @Volatile private var pixelCopyBroken=false
        /** verify_rendering_results.py runs a test that stopped with this again on a fresh emulator. */
        private const val GPU_LOST="EMULATOR_GPU_LOST"
    }
    private val context get()=InstrumentationRegistry.getInstrumentation().targetContext

    @Before fun prepare() {
        compose.mainClock.autoAdvance=false
        IdlingPolicies.setMasterPolicyTimeout(30,TimeUnit.SECONDS)
        IdlingPolicies.setIdlingResourceTimeout(30,TimeUnit.SECONDS)
        context.getSharedPreferences("thinn_settings",Context.MODE_PRIVATE).edit()
            .putBoolean("reduce_motion",false).putBoolean("reduce_transparency",false)
            .putString(AppThemeColors.KEY,AppThemeColor.FOREST.id)
            .putBoolean("sound_enabled",false).putFloat("v4_fontscale",1f).putFloat("v4_fontweight",400f).commit()
        context.getSharedPreferences("thinn_crash_diagnostics",Context.MODE_PRIVATE).edit().clear().commit()
        // The checks read the Traditional Chinese source text; the CI emulator's system language is English.
        I18n.set(context,I18n.Lang.ZH_TW)
        // The checks read Celsius numbers; the emulator's US region would otherwise default to °F.
        Temp.set(context,false)
    }
    private fun expandDockIfCondensed() {
        val condensed=compose.onAllNodesWithContentDescription("展開分頁列",substring=true)
        if(condensed.fetchSemanticsNodes().isNotEmpty()){condensed[0].performClick();frame()}
    }
    private fun frame() {compose.mainClock.advanceTimeBy(650);compose.waitForIdle()}
    private fun checkpoint(stage:String) {
        Log.i("ThinnUiRegression",stage)
        val dir=File(context.getExternalFilesDir(null),"ui-regression").apply {mkdirs()}
        File(dir,"progress.txt").appendText("${Instant.now()} $stage\n")
    }

    @Test(timeout=120_000) fun themeColorChoicesUpdateVisibleMaterialsAndPersist() {
        val originalMode=IOS27AppearanceMode.value
        IOS27AppearanceMode.update(context,"light")
        try {
            compose.setContent {
                ThinnAppTheme {
                    Column(Modifier.width(340.dp).fillMaxHeight()) {
                        Box(Modifier.size(64.dp).background(MaterialTheme.colorScheme.primary).testTag("theme-swatch"))
                        ThemeColorPicker(Modifier.weight(1f))
                    }
                }
            }
            frame()
            for(theme in AppThemeColor.entries) {
                compose.onNodeWithTag("theme-color-gallery").performScrollToIndex(theme.ordinal);frame()
                compose.onNodeWithContentDescription("主題顏色：${theme.title}").performClick();frame()
                compose.onNodeWithContentDescription("主題顏色：${theme.title}").assertIsSelected()
                val pixels=compose.onNodeWithTag("theme-swatch").captureSettled().toPixelMap()
                val actual=pixels[pixels.width/2,pixels.height/2];val expected=Color(theme.primaryArgb)
                assertEquals(expected.red,actual.red,.02f);assertEquals(expected.green,actual.green,.02f);assertEquals(expected.blue,actual.blue,.02f)
                assertEquals(theme.id,context.getSharedPreferences("thinn_settings",Context.MODE_PRIVATE).getString(AppThemeColors.KEY,null)?:AppThemeColor.FOREST.id)
            }
            assertNull(CrashDiagnostics.graphics(context))
            checkpoint("theme: all twelve square colors visibly applied and persisted")
        } finally {
            AppThemeColors.update(context,AppThemeColor.FOREST)
            IOS27AppearanceMode.update(context,originalMode)
        }
    }

    @Test(timeout=120_000) fun themeMotionHasIntermediateFramesAndHonorsReducedMotion() {
        IOS27AppearanceMode.update(context,"light")
        compose.setContent {ThinnAppTheme {Box(Modifier.size(64.dp).background(MaterialTheme.colorScheme.primaryContainer).testTag("animated-material"))}}
        frame()
        fun color()=compose.onNodeWithTag("animated-material").captureSettled(glass=true).toPixelMap().let{it[it.width/2,it.height/2]}
        val start=color()
        compose.runOnIdle{AppThemeColors.update(context,AppThemeColor.ROSE)}
        compose.mainClock.advanceTimeBy(180);compose.waitForIdle()
        val mid=color();assertNotEquals(start,mid)
        frame();assertNotEquals(mid,color())
        compose.runOnIdle {
            context.getSharedPreferences("thinn_settings",0).edit().putBoolean("reduce_motion",true).commit()
            AppThemeColors.update(context,AppThemeColor.LEMON)
        }
        compose.mainClock.advanceTimeBy(32);compose.waitForIdle()
        val expected=BrandPalette.scheme(AppThemeColor.LEMON,false).primaryContainer;val actual=color()
        assertEquals(expected.red,actual.red,.02f);assertEquals(expected.green,actual.green,.02f);assertEquals(expected.blue,actual.blue,.02f)
    }

    @Test(timeout=120_000) fun nativeTemperatureOutlinesReceiveRainAndKeepTheForegroundVisible() {
        var layout:RainLayout?=null
        compose.setContent {ThinnAppTheme {
            RainCollisionScene(0f,0f,Modifier.size(340.dp,400.dp).background(Color(0xFFE9F5EF)),lightBackdrop=true){
                val observed=LocalRainLayout.current
                SideEffect{layout=observed}
                WeatherTemperature(28,Color(0xFF23312F))
            }
        }}
        frame()
        compose.runOnIdle {
            val host=layout!!;assertEquals(2,host.world.surfaces.values.count{it.contour!=null})
            repeat(600){host.refreshAll();host.world.step(1f/120,.8f,0f)}
            assertTrue(host.world.impacts>0)
            assertTrue(host.world.surfaces.values.any{it.beads.isNotEmpty()}||host.world.emittedDrips>0)
            host.frame.longValue++
        }
        frame();compose.onNodeWithContentDescription("28 攝氏度").assertIsDisplayed()
        assertNull(CrashDiagnostics.graphics(context))
    }

    @Test(timeout=120_000) fun preferenceChoicesExposeOneSelectionInBothAppearances() {
        val selected=mutableIntStateOf(1)
        val dark=mutableStateOf(false)
        val weekday=mutableStateOf(true)
        compose.setContent {
            ThinnAppTheme {
                MaterialTheme(colorScheme=if(dark.value)darkColorScheme() else lightColorScheme()) {
                    CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density,1.5f)) {
                        Column(Modifier.width(320.dp)) {
                            GlassChoiceGroup(listOf("怕冷","一般","怕熱"),selected.intValue,{selected.intValue=it})
                            GlassToggleChoice("星期一",weekday.value,{weekday.value=!weekday.value})
                        }
                    }
                }
            }
        }
        for(appearance in listOf(false,true)) {
            compose.runOnIdle {dark.value=appearance;selected.intValue=1;weekday.value=true};frame()
            compose.onNodeWithText("星期一").assertIsOn().performClick();frame()
            compose.onNodeWithText("星期一").assertIsOff()
            compose.onNodeWithText("一般").assertIsSelected()
            compose.onNodeWithText("怕冷").assertIsNotSelected()
            compose.onNodeWithText("怕熱").performClick();frame()
            compose.onNodeWithText("怕熱").assertIsSelected()
            compose.onAllNodes(isSelected()).assertCountEquals(1)
            val active=compose.onNodeWithText("怕熱").captureSettled(glass=true).toPixelMap()
            val inactive=compose.onNodeWithText("一般").captureSettled(glass=true).toPixelMap()
            fun greenFraction(p:androidx.compose.ui.graphics.PixelMap):Float {
                var green=0
                for(y in 0 until p.height)for(x in 0 until p.width) {
                    val c=p[x,y];if(c.green>c.red+.10f&&c.green>c.blue+.03f)green++
                }
                return green.toFloat()/(p.width*p.height)
            }
            assertTrue("Selected choice lost its clear green fill",greenFraction(active)>.35f)
            assertTrue("Unselected choice still looked selected",greenFraction(inactive)<.08f)
        }
        checkpoint("preference choices: passed light and dark, 150% text")
    }

    @Test(timeout=120_000) fun bubbleSliderIsTransparentAndKeepsDragAndAccessibilityValues() {
        checkpoint("bubble: compose transparent lens")
        val value=mutableFloatStateOf(50f)
        compose.setContent {
            ThinnAppTheme {
                Box(Modifier.width(320.dp).height(60.dp).testTag("bubble-background")) {
                    Canvas(Modifier.matchParentSize()) {
                        drawRect(Color.Magenta,size=Size(size.width/2,size.height))
                        drawRect(Color.Green,topLeft=Offset(size.width/2,0f),size=Size(size.width/2,size.height))
                    }
                    GlassSlider(value.floatValue,{value.floatValue=it},Modifier.align(Alignment.Center).testTag("bubble-slider"),
                        valueRange=0f..100f,steps=99)
                }
            }
        }
        frame()
        val slider=compose.onNodeWithTag("bubble-slider")
        slider.performSemanticsAction(SemanticsActions.SetProgress){assertTrue(it(37.4f))}
        frame();assertEquals(37f,value.floatValue,0f)
        slider.performTouchInput {
            down(center)
            moveTo(Offset(width*.96f,centerY),delayMillis=300)
            up()
        }
        frame();assertTrue("Slider drag did not reach the end of its range",value.floatValue>=90f)
        slider.performSemanticsAction(SemanticsActions.SetProgress){it(50f)}
        frame()
        // iOS 27: at rest the knob is the solid white capsule.
        val resting=compose.onNodeWithTag("bubble-background").captureSettled(glass=true).toPixelMap()
        val knob=resting[resting.width/2,resting.height*22/60]
        assertTrue("Resting knob must be the white iOS capsule: $knob",knob.red>.85f&&knob.green>.85f&&knob.blue>.85f)
        // Held, it lifts into a clear lens: both halves of the scene show through it.
        slider.performTouchInput {down(center)}
        frame()
        val image=compose.onNodeWithTag("bubble-background").captureSettled(glass=true)
        val pixels=image.toPixelMap()
        val left=pixels[(pixels.width*152/320),(pixels.height*22/60)]
        val right=pixels[(pixels.width*168/320),(pixels.height*22/60)]
        slider.performTouchInput {up()}
        frame()
        assertTrue("Held lens hid the magenta scene behind an opaque fill: $left",left.red>left.green+.25f)
        assertTrue("Held lens hid the green scene behind an opaque fill: $right",right.green>right.red+.25f)
        val directory=File(context.getExternalFilesDir(null),"ui-regression").apply {mkdirs()}
        File(directory,"bubble-transparency.png").outputStream().use {image.asAndroidBitmap().compress(Bitmap.CompressFormat.PNG,100,it)}
        assertNull(CrashDiagnostics.graphics(context))
        checkpoint("bubble: passed")
    }

    @Test(timeout=120_000) fun glassSamplingCannotPaintOverItsForegroundSiblings() {
        checkpoint("glass: set content")
        compose.setContent {
            ThinnAppTheme {
                val source=rememberThinnBackdrop()
                CompositionLocalProvider(LocalThinnBackdrop provides source) {
                    Box(Modifier.size(300.dp,480.dp).testTag("viewport")) {
                        ThinnBackdropCapture(source,Modifier.matchParentSize()) {
                            Box(Modifier.matchParentSize().background(Color(0xFF14365F)))
                        }
                        Box(Modifier.offset(20.dp,20.dp).size(80.dp,40.dp).background(Color.Red))
                        Box(Modifier.offset(20.dp,360.dp).size(260.dp,90.dp)
                            .clip(RoundedCornerShape(16.dp)).thinnBackdrop(false,16.dp)
                            .background(Color.White.copy(alpha=.2f))) {Text("24 小時預報",color=Color.White)}
                    }
                }
            }
        }
        frame()
        val pixels=compose.onNodeWithTag("viewport").captureSettled().toPixelMap()
        val marker=pixels[(pixels.width*.15f).toInt(),(pixels.height*.07f).toInt()]
        assertTrue("Backdrop covered an earlier foreground sibling",marker.red>.9f && marker.green<.1f)
        val sky=pixels[pixels.width/2,pixels.height/2]
        assertEquals(0x14/255f,sky.red,.04f)
        assertNull(CrashDiagnostics.graphics(context))
    }

    @Test(timeout=120_000) fun dockKeepsLiveTransparencyCapsuleSelectionAndScrubbing() {
        checkpoint("dock: frosted scene and full-height capsule selection")
        val scene=mutableStateOf(Color(0xFF123C78));val selected=mutableIntStateOf(1)
        compose.setContent {
            ThinnAppTheme {
                val source=rememberThinnBackdrop()
                CompositionLocalProvider(LocalThinnBackdrop provides source) {
                    Box(Modifier.width(360.dp).height(110.dp).testTag("dock-scene")) {
                        ThinnBackdropCapture(source,Modifier.matchParentSize()) {
                            Box(Modifier.matchParentSize().background(scene.value))
                        }
                        AppGlassNavigation(selected.intValue,{selected.intValue=it},
                            Modifier.align(Alignment.Center).size(296.dp,78.dp).testTag("transparent-dock"),
                            edgeSized=true,darkBackdrop=true)
                    }
                }
            }
        }
        frame()
        val dock=compose.onNodeWithTag("transparent-dock")
        val bounds=dock.fetchSemanticsNode().boundsInRoot
        val cell=compose.onNodeWithContentDescription("平安").assertIsSelected().fetchSemanticsNode().boundsInRoot
        val inactive=compose.onNodeWithContentDescription("臺灣").fetchSemanticsNode().boundsInRoot
        val first=dock.captureSettled(glass=true).toPixelMap()
        val scale=first.height/78f
        val selectedBackground=first[(cell.left-bounds.left+12f*scale).toInt(),(cell.center.y-bounds.top).toInt()]
        assertTrue("Selected Dock label lost contrast on the GPU material",colorContrast(BrandPalette.dark.primary,selectedBackground)>=4.5f)
        val cornerX=(cell.left-bounds.left+8f*scale).toInt()
        val nextX=(inactive.left-bounds.left+8f*scale).toInt()
        val cornerY=(cell.top-bounds.top+7f*scale).toInt()
        assertTrue("Selected lens retained square corners",abs(first[cornerX,cornerY].green-first[nextX,cornerY].green)<.025f)
        val geometry=io.atmos.weather.next.DockLiquidGeometry.shape(296f,78f,1f,4,1f,1f)!!
        assertEquals(68f,geometry.height,.001f)
        assertEquals(minOf(geometry.width,geometry.height)/2,geometry.cornerRadius,.001f)
        val probeX=(inactive.center.x-bounds.left).toInt();val probeY=(8f*scale).toInt()
        val before=first[probeX,probeY].green
        compose.runOnIdle {scene.value=Color(0xFF237242)};frame()
        val image=dock.captureSettled(glass=true)
        val after=image.toPixelMap()[probeX,probeY].green
        // Emulators skip backdrop sampling (SwiftShader runs out of GPU buffers); phones must transmit it.
        if(!LiquidGlassKit.softwareRenderedDevice)assertTrue("Dock stopped transmitting the live scene",after-before>=12f/255f)
        assertTrue("Dock text lost contrast on its sampled scene",colorContrast(BrandPalette.dark.onSurface,image.toPixelMap()[probeX,probeY])>=4.5f)
        dock.performTouchInput {
            down(Offset(width*.37f,centerY))
            moveTo(Offset(width*.88f,centerY),delayMillis=300)
            up()
        }
        frame();assertEquals(3,selected.intValue)
        val directory=File(context.getExternalFilesDir(null),"ui-regression").apply {mkdirs()}
        File(directory,"dock-transparent-live-scene.png").outputStream().use {image.asAndroidBitmap().compress(Bitmap.CompressFormat.PNG,100,it)}
        assertNull(CrashDiagnostics.graphics(context))
        checkpoint("dock: live scene, capsule lens and scrubbing passed")
    }

    @Test(timeout=120_000) fun deferredChildRecordingCannotSampleItsOwnAncestor() {
        checkpoint("ancestor: set content")
        val page=mutableIntStateOf(0)
        compose.setContent {
            ThinnAppTheme {
                val source=rememberThinnBackdrop()
                CompositionLocalProvider(LocalThinnBackdrop provides source) {
                    ThinnBackdropCapture(source,Modifier.size(300.dp,400.dp).testTag("own-source")) {
                        Box(Modifier.matchParentSize().graphicsLayer {alpha=.94f}
                            .thinnBackdrop(false).background(if(page.intValue%2==0)Color.Red else Color.Green))
                    }
                }
            }
        }
        repeat(12) {index ->
            compose.runOnIdle {page.intValue=index}
            frame()
            val pixels=compose.onNodeWithTag("own-source").captureSettled(glass=true).toPixelMap()
            val color=pixels[pixels.width/2,pixels.height/2]
            assertTrue("Captured child became blank after a page transition",
                if(index%2==0)color.red>.8f else color.green>.8f)
        }
        assertNull(CrashDiagnostics.graphics(context))
    }

    @Test(timeout=120_000) fun allToolsGroupsAndFilteredLastGroupRenderInBothAppearances() {
        val dark=mutableStateOf(false)
        compose.setContent {
            ThinnAppTheme {
                MaterialTheme(colorScheme=if(dark.value)darkColorScheme() else lightColorScheme()) {
                    AppGlassToolsPage(onBriefings={},onUpdates={},onDiagnostics={},onSeismic={})
                }
            }
        }
        for(appearance in listOf(false,true)) {
            compose.runOnIdle{dark.value=appearance};frame()
            // All groups compose, including the fourth group beyond the initial viewport.
            for(title in listOf("日常生活","天氣與防災","海洋與天文","時間與換算")) {
                checkpoint("tools: ${if(appearance)"dark" else "light"} scroll to $title")
                centerScrollTarget(hasText(title),"tools group $title")
            }
            centerScrollTarget(hasSetTextAction(),"tools search field")
            compose.onNode(hasSetTextAction()).performTextInput("世界時鐘")
            frame()
            compose.onNode(hasSetTextAction()).assertTextEquals("世界時鐘")
            compose.onNodeWithText("時間與換算").assertIsDisplayed()
            // The same text is present in the editor; select the actionable result, not its input.
            val clockResult=hasText("世界時鐘") and hasClickAction() and !hasSetTextAction()
            compose.onAllNodes(clockResult).assertCountEquals(1)
            compose.onNode(clockResult).assertIsDisplayed()
            compose.onNodeWithText("海洋與天文").assertDoesNotExist()
            // The sheet's window comes up in the first stretch and grows out of the result in the second.
            compose.onNode(clockResult).performClick();frame();frame()
            compose.onNodeWithText("臺北").assertIsDisplayed()
            compose.onNodeWithText("東京").assertIsDisplayed()
            compose.onNodeWithText("×").performClick();frame()
            compose.onNodeWithText("臺北").assertDoesNotExist()
            compose.onNode(hasSetTextAction()).performTextClearance();frame()
            compose.onNodeWithText("海洋與天文").assertExists()
        }
        checkpoint("tools: all four groups and last-group search passed light and dark")
    }

    @Test(timeout=120_000) fun weatherScrollAndRepeatedSettingsNavigationKeepVisibleText() {
        checkpoint("weather: prepare fixture")
        val now=Instant.now()
        val city=SampleCities.all.first()
        val fixture=WeatherSnapshot(city,now,now,"instrumentation-fixture",22.0,23.0,70,12.0,1012.0,
            WeatherCondition.PARTLY_CLOUDY,true,null,null,
            (0..23).map {HourlyWeather(now.plusSeconds(it*3600L),22.0+it%4,20,2.0,windKmh=12.0,weatherCode=2)},
            maxTempC=26.0,minTempC=20.0,weatherCode=2,timeZoneId="Asia/Taipei")
        val repository=object:WeatherDataRepository {
            override suspend fun load(city:WeatherCity,forceRefresh:Boolean)=WeatherLoadResult.Success(fixture,false,false)
        }
        // This test checks scrolling, navigation and visible text. With the live sky animating, the
        // full page re-entered four times repeatedly crashed the CI emulator's software renderer
        // (r17, r22.2, r24); the animated sky has its own coverage in the Dock and motion tests.
        context.getSharedPreferences("thinn_settings",Context.MODE_PRIVATE).edit().putBoolean("reduce_motion",true).commit()
        checkpoint("weather: set content")
        compose.setContent {
            val ctx=LocalContext.current
            val vm:WeatherViewModel=viewModel(factory=WeatherViewModel.Factory(repository,ctx,liveWarnings=false))
            ThinnAppTheme {WeatherHomeScreen(vm,onLocate={})}
        }
        checkpoint("weather: await fixture")
        compose.waitUntil(20_000) {
            compose.mainClock.advanceTimeBy(32)
            compose.onAllNodesWithText("今天").fetchSemanticsNodes().isNotEmpty()
        }
        repeat(4) {iteration ->
            checkpoint("weather: round $iteration today")
            centerWeatherText("今天")
            assertPaintedText("今天")
            checkpoint("weather: round $iteration settings")
            // Scrolling down condenses the iOS 27 tab bar; a tap on it restores every tab.
            expandDockIfCondensed()
            compose.onNodeWithContentDescription("設定").performClick()
            frame()
            checkpoint("weather: round $iteration appearance")
            // 26.1: 外觀 is in the third group, which may lie under the tab bar: bring it up as a person would.
            centerScrollTarget(hasText("外觀") and hasClickAction(),"appearance row")
            compose.onNode(hasText("外觀") and hasClickAction()).performClick()
            frame();compose.onNodeWithText("深色").assertIsDisplayed()
            checkpoint("weather: round $iteration return")
            // r99: a settings sub-page hides the tab bar, so leave it with back first; the bar returns.
            compose.waitUntil(5_000) {
                compose.mainClock.advanceTimeBy(32)
                compose.onAllNodesWithContentDescription("天氣").fetchSemanticsNodes().isEmpty()
            }
            compose.onNodeWithContentDescription("返回").performClick();frame()
            // The bar is back, whole or (after the scroll to the row) condensed; a tap opens it.
            compose.waitUntil(5_000) {
                compose.mainClock.advanceTimeBy(32)
                compose.onAllNodesWithContentDescription("天氣").fetchSemanticsNodes().isNotEmpty()||
                    compose.onAllNodesWithContentDescription("展開分頁列",substring=true).fetchSemanticsNodes().isNotEmpty()
            }
            expandDockIfCondensed()
            compose.onNodeWithContentDescription("天氣").performClick()
            frame()
            compose.waitUntil(5_000) {
                compose.mainClock.advanceTimeBy(32)
                compose.onAllNodesWithText("深色").fetchSemanticsNodes().isEmpty()
            }
            // Rapid requests must settle on the last destination.
            compose.onNodeWithContentDescription("臺灣").performClick()
            compose.onNodeWithContentDescription("天氣").performClick()
            frame()
            compose.waitUntil(5_000) {
                compose.mainClock.advanceTimeBy(32)
                compose.onAllNodesWithTag("melt-strip").fetchSemanticsNodes().isEmpty()
            }
            centerWeatherText("編輯首頁")
            compose.onNodeWithText("編輯首頁").assertIsDisplayed()
            centerWeatherText("今天")
            assertPaintedText("今天")
        }
        checkpoint("weather: capture final screen")
        val image=compose.onRoot().captureSettled().asAndroidBitmap()
        val dir=File(context.getExternalFilesDir(null),"ui-regression").apply {mkdirs()}
        File(dir,"weather-after-scroll-and-settings.png").outputStream().use {image.compress(Bitmap.CompressFormat.PNG,100,it)}
        assertNull(CrashDiagnostics.graphics(context))
        checkpoint("weather: passed")
    }

    @Test(timeout=120_000) fun rapidAlternatingSliderDragsSurviveRecomposition() {
        val values=List(3){mutableFloatStateOf(.5f)}
        compose.setContent {ThinnAppTheme {Column(Modifier.width(320.dp)) {
            values.forEachIndexed {i,v->GlassSlider(v.floatValue,{v.floatValue=it},Modifier.testTag("stress-$i"))}
            AppText("值 ${values[0].floatValue}")
        }}}
        frame()
        repeat(60){i->
            val slider=compose.onNodeWithTag("stress-${i%3}")
            slider.performTouchInput {
                down(Offset(width*(if(i%2==0).02f else .98f),centerY))
                moveTo(center,delayMillis=80)
            }
            // Let the pressed lens actually lift before release; a frozen clock misses rebound bugs.
            compose.mainClock.advanceTimeBy(80);compose.waitForIdle()
            slider.performTouchInput {
                moveTo(Offset(width*(if(i%2==0).98f else .02f),centerY),delayMillis=80)
                up()
            }
            compose.mainClock.advanceTimeBy(32)
            if(i%6==0) {compose.mainClock.advanceTimeBy(240);compose.waitForIdle()}
            assertTrue(values.all{it.floatValue.isFinite()&&it.floatValue in 0f..1f})
        }
        frame();assertNull(CrashDiagnostics.graphics(context))
        checkpoint("sliders: 60 endpoint drags and release rebound passed")
    }

    @Test(timeout=120_000) fun textSizeAndWeightApplyOnceAcrossNestedThemes() {
        var result:androidx.compose.ui.text.TextLayoutResult?=null
        compose.setContent {ThinnAppTheme {GlassAppTheme {
            AppText("字體設定真的會生效",fontSize=20.sp,fontWeight=androidx.compose.ui.text.font.FontWeight.Normal,
                modifier=Modifier.testTag("reading-sample"),onTextLayout={result=it})
        }}}
        frame();val baseline=result!!.size.height
        compose.runOnIdle {context.getSharedPreferences("thinn_settings",0).edit().putFloat("v4_fontscale",1.5f).putFloat("v4_fontweight",800f).commit()}
        frame()
        val enlarged=result!!
        assertEquals(800,enlarged.layoutInput.style.fontWeight!!.weight)
        assertTrue("Font scale was ignored",enlarged.size.height>baseline*1.3f)
        assertTrue("Nested themes applied font scale twice",enlarged.size.height<baseline*1.7f)
        compose.onNodeWithTag("reading-sample").assertIsDisplayed()
        compose.runOnIdle {context.getSharedPreferences("thinn_settings",0).edit().putFloat("v4_fontscale",1f).putFloat("v4_fontweight",400f).commit()}
        frame();assertEquals(baseline,result!!.size.height)
        checkpoint("reading: global size and weight passed nested theme regression")
    }

    private fun centerWeatherText(text:String)=centerScrollTarget(hasText(text),text)

    private fun centerScrollTarget(matcher:SemanticsMatcher,description:String) {
        frame()
        val node=compose.onNode(matcher)
        val scroll=compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange) and
            hasAnyDescendant(matcher))
        // performScrollTo loops until the target is visible, without advancing a
        // paused animation clock. Drive each asynchronous ScrollBy explicitly.
        repeat(8) {attempt ->
            val target=node.fetchSemanticsNode()
            val container=scroll.fetchSemanticsNode()
            val range=container.config[SemanticsProperties.VerticalScrollAxisRange]
            val before=range.value()
            val viewport=container.boundsInRoot
            val delta=(target.positionInRoot.y-viewport.top-viewport.height*.25f)
                .coerceIn(-before,(range.maxValue()-before).coerceAtLeast(0f))
            if(abs(delta)<1f) {node.assertIsDisplayed();return}
            checkpoint("scroll: $description attempt $attempt from $before by $delta")
            scroll.performSemanticsAction(SemanticsActions.ScrollBy) {
                assertTrue("ScrollBy rejected $description",it(0f,delta))
            }
            frame()
            val after=scroll.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].value()
            assertTrue("Scrolling $description stalled with the manual clock: $before -> $after",abs(after-before)>.5f)
        }
        fail("Could not center $description after 8 clock-driven scrolls")
    }
    /**
     * PixelCopy on a busy CI emulator sometimes times out (result 2) while the window is still
     * producing its frame. Wait for the next frame and try again before calling it a failure.
     *
     * r119: on the SwiftShader/ANGLE emulator the host renderer can lose a colour buffer
     * ("Failed to find ColorBuffer"). After that the window never hands PixelCopy another frame,
     * so every later capture times out however long we wait. The same Compose drawing code is
     * then drawn into a software bitmap instead, so the checks still read real painted pixels,
     * only without the broken emulator GPU in between. Any other capture error still fails.
     *
     * r151: the same emulator can also be too busy to commit a single frame in the two seconds
     * Compose's own capture allows (ComposeTimeoutException in forceRedraw, before PixelCopy is even
     * asked). That says nothing about the page either, so it is handled the same way. [glass] checks
     * look at blur and refraction, which only the GPU draws: a software picture would fail them
     * wrongly, so they report a lost emulator and run again on a fresh one (verify_rendering_results.py).
     */
    private fun androidx.compose.ui.test.SemanticsNodeInteraction.captureSettled(glass:Boolean=false):androidx.compose.ui.graphics.ImageBitmap {
        // Off a device (the same checks can run on the JVM before a release) there is no window to copy.
        if(android.os.Build.FINGERPRINT=="robolectric")return softwareCapture()
        if(pixelCopyBroken&&!glass)return softwareCapture()
        if(!pixelCopyBroken)repeat(3) {attempt ->
            try {return captureToImage()}
            catch(error:Throwable) {
                if(!emulatorIsStuck(error))throw error
                checkpoint("Capture failed (attempt ${attempt+1}): ${error.message}")
                compose.mainClock.advanceTimeByFrame();compose.waitForIdle()
                Thread.sleep(500L*(attempt+1))
            }
        }
        pixelCopyBroken=true
        check(!glass) {"$GPU_LOST: the window no longer hands over its frames"}
        checkpoint("The window no longer hands over its frames; drawing it in software from now on")
        return softwareCapture()
    }
    /** The window produced no frame in time; nothing was learned about what is on it. */
    private fun emulatorIsStuck(error:Throwable)=error.javaClass.simpleName=="PixelCopyException"||
        error.javaClass.simpleName=="ComposeTimeoutException"&&error.stackTrace.any{it.methodName.contains("forceRedraw")||it.className.contains("WindowCapture")}
    private fun androidx.compose.ui.test.SemanticsNodeInteraction.softwareCapture():androidx.compose.ui.graphics.ImageBitmap {
        compose.waitForIdle()
        val bounds=fetchSemanticsNode().boundsInWindow
        var image:Bitmap?=null
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            val activity=androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry.getInstance()
                .getActivitiesInStage(androidx.test.runner.lifecycle.Stage.RESUMED).first()
            val root=activity.window.decorView
            val whole=Bitmap.createBitmap(root.width.coerceAtLeast(1),root.height.coerceAtLeast(1),Bitmap.Config.ARGB_8888)
            root.draw(android.graphics.Canvas(whole))
            val left=bounds.left.toInt().coerceIn(0,whole.width-1)
            val top=bounds.top.toInt().coerceIn(0,whole.height-1)
            val width=bounds.width.toInt().coerceIn(1,whole.width-left)
            val height=bounds.height.toInt().coerceIn(1,whole.height-top)
            image=Bitmap.createBitmap(whole,left,top,width,height)
            if(image!==whole)whole.recycle()
        }
        return image!!.asImageBitmap()
    }
    private fun assertPaintedText(text:String) {
        val node=compose.onNodeWithText(text).assertIsDisplayed()
        val pixels=node.captureSettled().toPixelMap()
        var white=0
        for(y in 0 until pixels.height)for(x in 0 until pixels.width) {
            val c=pixels[x,y]
            if(c.red>.8f && c.green>.8f && c.blue>.8f)white++
        }
        assertTrue("$text exists in semantics but was covered by a drawn backdrop",white>pixels.width*pixels.height*.01f)
    }
}

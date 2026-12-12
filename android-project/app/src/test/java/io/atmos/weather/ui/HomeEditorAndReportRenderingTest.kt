package io.atmos.weather.ui

import android.app.Application
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.background
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.unit.dp
import io.atmos.weather.presentation.home.HomeCardEditorContent
import io.atmos.weather.presentation.home.HomeCardEditorState
import io.atmos.weather.presentation.home.HomeCardLayout
import io.atmos.weather.report.WeatherReportContent
import io.atmos.weather.report.WeatherReports
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.*

/** The home editor while a card is being dragged, and the weather report sheet. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35],qualifiers="zh-rTW-mdpi",application=Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
class HomeEditorAndReportRenderingTest:IPadFixture() {
    override var windowWidth=412
    override var windowHeight=915

    private fun texts(view:android.view.View)=nodes(view).flatMap{n->if(n.config.contains(SemanticsProperties.Text))n.config[SemanticsProperties.Text].map{it.text} else emptyList()}

    @Test fun editorLiftsTheDraggedCardAndMakesRoom() {
        I18n.set(RuntimeEnvironment.getApplication(),I18n.Lang.ZH_TW)
        val st=HomeCardEditorState(HomeCardLayout.defaultOrder,setOf("key"))
        // 「24 小時預報」 picked up and pulled down about two cards.
        render(false,1f,"home-editor-drag",{AdaptiveWindowProvider{Column(Modifier.background(MaterialTheme.colorScheme.background).padding(16.dp)){
            HomeCardEditorContent(st,"forecast" to 150f)
        }}}){view,_->
            repeat(12){pump(view).recycle()}
            val t=texts(view)
            assertTrue(t.toString(),t.contains("已隱藏"))
            assertTrue(t.toString(),t.contains("第 1 張"))
            save(view,"home-editor-drag")
        }
    }

    @Test fun reportSheetShowsContextDurationAndUndo() {
        I18n.set(RuntimeEnvironment.getApplication(),I18n.Lang.ZH_TW)
        val w=weather()
        render(false,1f,"report-sheet",{AdaptiveWindowProvider{Column(Modifier.background(MaterialTheme.colorScheme.background)){
            WeatherReportContent(w,null,{_,_->},{},{})
        }}}){view,_->
            repeat(4){pump(view).recycle()}
            val t=texts(view)
            assertTrue(t.toString(),t.any{it.startsWith("App 顯示：")})
            assertTrue(t.toString(),t.contains("顯示多久"))
            assertTrue(t.toString(),WeatherReports.Kind.entries.all{k->t.contains(k.label)})
            save(view,"report-sheet")
        }
        val r=WeatherReports.Report(WeatherReports.Kind.RAIN,System.currentTimeMillis()-20*60_000L,25.0,121.5,60)
        render(false,1f,"report-sheet-active",{AdaptiveWindowProvider{Column(Modifier.background(MaterialTheme.colorScheme.background)){
            WeatherReportContent(w,r,{_,_->},{},{})
        }}}){view,_->
            repeat(4){pump(view).recycle()}
            val t=texts(view)
            assertTrue(t.toString(),t.any{it.contains("回報「下雨」")})
            assertTrue(t.toString(),t.any{it.contains("40 分鐘")||it.contains("39 分鐘")})
            save(view,"report-sheet-active")
        }
        render(false,1f,"report-sheet-thanks",{AdaptiveWindowProvider{Column(Modifier.background(MaterialTheme.colorScheme.background)){
            WeatherReportContent(w,null,{_,_->},{},{},initialSent=WeatherReports.Kind.HEAVY_RAIN)
        }}}){view,_->
            repeat(8){pump(view).recycle()}
            val t=texts(view)
            assertTrue(t.toString(),t.contains("復原"))
            save(view,"report-sheet-thanks")
        }
    }
}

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

    @Test fun draggingTheHandleWithTouchReallyReorders() {
        I18n.set(RuntimeEnvironment.getApplication(),I18n.Lang.ZH_TW)
        val st=HomeCardEditorState(HomeCardLayout.defaultOrder,setOf("key"))
        render(false,1f,"home-editor-touch",{AdaptiveWindowProvider{Column(Modifier.background(MaterialTheme.colorScheme.background).padding(16.dp)){
            HomeCardEditorContent(st)
        }}}){view,_->
            repeat(4){pump(view).recycle()}
            // The second card's handle (「接下來 2 小時降雨」).
            val handles=nodes(view).filter{it.config.contains(SemanticsProperties.ContentDescription)&&it.config[SemanticsProperties.ContentDescription].contains("拖曳排序")}
                .sortedBy{it.boundsInRoot.top}
            val h=handles[1].boundsInRoot;val rowGap=handles[2].boundsInRoot.top-h.top
            val x=h.center.x;var y=h.center.y;val t0=android.os.SystemClock.uptimeMillis()
            fun send(action:Int,at:Float,time:Long){val e=android.view.MotionEvent.obtain(t0,time,action,x,at,0);view.dispatchTouchEvent(e);e.recycle();pump(view).recycle()}
            send(android.view.MotionEvent.ACTION_DOWN,y,t0)
            // Drag down a little over two rows, in small steps like a finger.
            repeat(24){i->y+=rowGap*2.1f/24;send(android.view.MotionEvent.ACTION_MOVE,y,t0+16L*(i+1))}
            send(android.view.MotionEvent.ACTION_UP,y,t0+16L*26)
            repeat(20){pump(view).recycle()}
            assertEquals(listOf("outing","forecast","compare","nowcast","daily","radar","heat","details","commute","key"),st.order)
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

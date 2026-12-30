package io.atmos.weather.ui
import android.app.Application
import android.content.Context
import android.media.AudioManager
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.*
import io.atmos.weather.earthquake.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.LooperMode
import org.robolectric.shadows.ShadowDialog

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35],qualifiers="zh-rTW-mdpi",application=Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
class SeismicForegroundRenderingTest:WeatherInformationRenderingFixture(){
    @Test fun qualifyingLiveIncidentInterruptsAnotherPageUsingRealCountyDataAndDismissesCleanly(){
        val ctx=RuntimeEnvironment.getApplication()
        (ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager).ringerMode=AudioManager.RINGER_MODE_SILENT
        SeismicUserLocation.choose(ctx,"臺北市")
        for(dark in listOf(false,true))for(scale in listOf(1f,1.5f)){
            ctx.getSharedPreferences("thinn_seismic_delivery_v27",0).edit().clear().commit();SeismicAlertDelivery.active.value=null
            val incident=EewIncident("live-ui-$dark-$scale",4,"ExpTech EEW",System.currentTimeMillis(),"花蓮縣近海",6.2,18.0,23.9,121.6,false,false,
                originAtMs=System.currentTimeMillis()-3000,localIntensityByCounty=mapOf("臺北市" to "3","花蓮縣" to "5弱"),maximumIntensity="5弱")
            render(dark,scale,"eew-normal-host",{Column{AppText("天氣主頁");SeismicForegroundAlertHost()}}){view,p->
                assertTrue(nodes(view).any{text(it,"天氣主頁")})
                assertNotNull(SeismicAlertDelivery.publish(ctx,incident))
                settle(view){ShadowDialog.getLatestDialog()?.isShowing==true}
                val sheet=ShadowDialog.getLatestDialog().window!!.decorView;pump(sheet).recycle()
                for(label in listOf("緊急地震速報","3","6.2","18 km")){
                    val node=nodes(sheet).filter{text(it,label)}.minBy{it.boundsInRoot.top};assertFalse("Clipped $label at $scale",layout(node).hasVisualOverflow)
                    if(label!="3")contrast(node,if(dark)androidx.compose.ui.graphics.Color(0xFF26282C) else androidx.compose.ui.graphics.Color(0xFFFBF1DC)) else contrast(node,io.atmos.weather.earthquake.ShakingInk.grade("3",true))
                }
                assertTrue(nodes(sheet).any{text(it,"大搖晃還有")})
                assertTrue(nodes(sheet).any{text(it,"花蓮縣近海")})
                assertTrue(nodes(sheet).none{it.config.contains(androidx.compose.ui.semantics.SemanticsProperties.VerticalScrollAxisRange)})
                settle(sheet){nodes(sheet).any{it.config.contains(androidx.compose.ui.semantics.SemanticsProperties.ContentDescription)&&it.config[androidx.compose.ui.semantics.SemanticsProperties.ContentDescription].any{d->d.startsWith("來源縣市預估震度；")&&"花蓮縣 5弱" in d&&"臺中市 —" in d}}}
                val map=nodes(sheet).single{it.config.contains(androidx.compose.ui.semantics.SemanticsProperties.TestTag)&&it.config[androidx.compose.ui.semantics.SemanticsProperties.TestTag]=="seismic-warning-map"}
                assertTrue("Map must be visible before any tap",map.boundsInRoot.height>=140f)
                save(sheet,"live-eew-$dark-${(scale*100).toInt()}")
                // Source-supplied past arrival changes the tile without inferring an ETA from wave rings.
                assertNotNull(SeismicAlertDelivery.publish(ctx,incident.copy(serial=5,arrivalAtMsByCounty=mapOf("臺北市" to System.currentTimeMillis()-1000))))
                settle(view){
                    val latest=sheet
                    pump(latest).recycle();nodes(latest).any{text(it,"已抵達")}
                }
                val updatedSheet=sheet
                val arrived=nodes(updatedSheet).single{text(it,"已抵達")}
                assertFalse(layout(arrived).hasVisualOverflow)
                assertTrue(nodes(updatedSheet).any{it.config.contains(androidx.compose.ui.semantics.SemanticsProperties.Text)&&it.config[androidx.compose.ui.semantics.SemanticsProperties.Text].any{t->t.text.contains("第 5 報")}})
                save(updatedSheet,"live-arrived-$dark-${(scale*100).toInt()}")
                click(updatedSheet,"我安全了");pump(view).recycle()
                assertNull(SeismicAlertDelivery.active.value)
                assertTrue(nodes(view).any{text(it,"天氣主頁")})
            }
        }
    }
}

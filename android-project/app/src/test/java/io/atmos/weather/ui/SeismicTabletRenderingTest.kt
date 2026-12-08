package io.atmos.weather.ui

import android.app.Application
import android.content.Context
import android.media.AudioManager
import androidx.compose.runtime.*
import androidx.compose.ui.semantics.*
import io.atmos.weather.earthquake.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.*
import org.robolectric.shadows.ShadowDialog

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35],qualifiers="zh-rTW-mdpi",application=Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
class SeismicTabletDashboardRenderingTest:TabletDockFixture() {
    @Test fun mapKeepsItsLayerAndZoomAcrossTabletAndSplitWindows() {
        val ctx=RuntimeEnvironment.getApplication()
        ctx.getSharedPreferences("thinn_seismic_v15",0).edit().clear().commit();ExpTechSeismicService.live.value=RealtimeDisplay()
        for(dark in listOf(false,true))for(scale in listOf(1f,1.5f)) {
            windowWidth=1280;windowHeight=900
            render(dark,scale,"seismic-tablet-dashboard",{DockHost(1,{}){SeismicLiveMapPage({}, {},emptyList(),onRefreshReports={})}}){view,_->
                tapVisible(view,"測站")
                val plus=nodes(view).single{it.config.contains(SemanticsProperties.ContentDescription)&&"放大" in it.config[SemanticsProperties.ContentDescription]&&it.config.contains(SemanticsActions.OnClick)}
                assertTrue(plus.config[SemanticsActions.OnClick].action!!.invoke());pump(view).recycle()
                for((w,h) in listOf(1280 to 900,900 to 1280,600 to 960,450 to 960,1280 to 900)) {
                    resize(view,w,h)
                    if(w>=600)assertDockLayout(view)
                    else {
                        val body=tagged(view,"tablet-main-content")
                        visible(body.boundsInRoot)
                        assertEquals("Narrow windows keep the full content width",w,body.size.width)
                        assertTrue("Narrow windows must not reserve a tablet Dock",nodes(view).none {
                            it.config.contains(SemanticsProperties.TestTag)&&it.config[SemanticsProperties.TestTag]=="tablet-navigation-dock"
                        })
                    }
                    val map=tagged(view,"seismic-monitor-map")
                    assertEquals("縮放 1.5×",map.config[SemanticsProperties.StateDescription])
                    assertTrue(nodes(view).single{text(it,"測站")&&it.config.contains(SemanticsProperties.Selected)}.config[SemanticsProperties.Selected])
                    assertTrue(map.size.width>250);assertTrue(map.size.height>=180)
                    val summary=tagged(view,"seismic-observation-summary")
                    // The strong-motion readout floats over the full-screen map, inside its bounds.
                    assertTrue(summary.positionInRoot.x>=map.positionInRoot.x&&summary.positionInRoot.y>=map.positionInRoot.y)
                    assertTrue(summary.positionInRoot.x+summary.size.width<=map.positionInRoot.x+map.size.width)
                    save(view,"seismic-dashboard-${w}x$h-$dark-$scale")
                    for(label in listOf("有效測站","最大震度","最大 PGA")) {
                        val result=layout(nodes(view).single{text(it,label)})
                        assertFalse("Summary label clipped at ${w}x$h, dark=$dark, scale=$scale: $label, size=${result.size}, constraints=${result.layoutInput.constraints}, width=${result.didOverflowWidth}, height=${result.didOverflowHeight}",result.hasVisualOverflow)
                    }
                }
            }
        }
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35],qualifiers="zh-rTW-mdpi",application=Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
class SeismicTabletSettingsRenderingTest:TabletDockFixture() {
    @Test fun panelsReflowWithoutLosingTheSelectedTab() {
        val ctx=RuntimeEnvironment.getApplication()
        (ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager).ringerMode=AudioManager.RINGER_MODE_SILENT
        for(dark in listOf(false,true))for(scale in listOf(1f,1.5f)) {
            ctx.getSharedPreferences("thinn_seismic_v15",0).edit().clear().commit();windowWidth=1280;windowHeight=900
            render(dark,scale,"seismic-tablet-settings",{EarthquakeSettingsPage{}}){_,_->
                val dialog=ShadowDialog.getLatestDialog();val sheet=dialog.window!!.decorView;pump(sheet).recycle();click(sheet,"速報")
                for((w,h) in listOf(1280 to 900,600 to 960,1280 to 900)) {
                    resize(sheet,w,h)
                    val panels=nodes(sheet).filter{it.config.contains(SemanticsProperties.TestTag)&&it.config[SemanticsProperties.TestTag].startsWith("seismic-settings-panel-")}
                    assertTrue(panels.size>=4)
                    if(w==1280)assertTrue(panels[1].positionInRoot.x>panels[0].positionInRoot.x+panels[0].size.width)
                    else assertEquals(panels[0].positionInRoot.x,panels[1].positionInRoot.x,1f)
                    assertTrue(nodes(sheet).single{text(it,"速報")&&it.config.contains(SemanticsProperties.Selected)}.config[SemanticsProperties.Selected])
                    for(label in listOf("速報","報告","監測","關於"))assertFalse(layout(nodes(sheet).single{text(it,label)&&it.config.contains(SemanticsProperties.Selected)}).hasVisualOverflow)
                    save(sheet,"seismic-settings-${w}x$h-$dark-$scale")
                }
                dialog.dismiss()
            }
        }
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35],qualifiers="zh-rTW-mdpi",application=Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
class SeismicTabletWarningRenderingTest:TabletDockFixture() {
    @Test fun criticalValuesAndLargerMapReflowTogether() {
        val ctx=RuntimeEnvironment.getApplication()
        (ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager).ringerMode=AudioManager.RINGER_MODE_SILENT
        SeismicAlertDelivery.active.value=null;SeismicUserLocation.choose(ctx,"臺北市")
        val now=System.currentTimeMillis()
        val event=EewIncident("tablet-display",1,"cwa",now,"花蓮縣近海",6.2,18.0,23.9,121.6,false,false,
            localIntensityByCounty=mapOf("臺北市" to "3"),arrivalAtMsByCounty=mapOf("臺北市" to now+60_000))
        for(dark in listOf(false,true))for(scale in listOf(1f,1.5f)) {
            windowWidth=1280;windowHeight=900
            render(dark,scale,"seismic-tablet-warning",{SeismicWarningOverlay(event,true,"臺北市",{})}){_,_->
                val dialog=ShadowDialog.getLatestDialog();val sheet=dialog.window!!.decorView
                for((w,h) in listOf(1280 to 900,600 to 960,1280 to 900)) {
                    resize(sheet,w,h)
                    assertTrue(nodes(sheet).none{it.config.contains(SemanticsProperties.VerticalScrollAxisRange)})
                    val map=tagged(sheet,"seismic-warning-map")
                    save(sheet,"seismic-warning-${w}x$h-$dark-$scale")

                    if(w==1280) {
                        assertNotNull(map);val map=map!!
                        assertTrue(map.size.width>=300)
                        val critical=tagged(sheet,"seismic-leading-pane")
                        val detail=tagged(sheet,"seismic-inspector-pane")
                        assertTrue("Tablet map must be taller than the compact map: ${map.size}",map.size.height>310)
                        assertTrue("Map must be beside the critical values",map.positionInRoot.x>=critical.positionInRoot.x+critical.size.width+11f)
                        assertEquals("Map must start in the detail pane",detail.positionInRoot.x,map.positionInRoot.x,1f)
                        assertTrue("Map must have more width than the critical values",map.size.width>critical.size.width)
                    }
                    for(label in listOf("3 級","M 6.2","18 km","趴下 · 掩護 · 穩住","結束演練")){
                        val node=nodes(sheet).first{text(it,label)}
                        assertFalse("Clipped $label at ${w}x$h / $scale: ${layout(node).size} ${layout(node).layoutInput.constraints}",layout(node).hasVisualOverflow);visible(node.boundsInRoot)
                    }
                    assertTrue("All windows show Taiwan immediately",map.boundsInRoot.height>=140)
                }
                dialog.dismiss()
            }
        }
    }
}

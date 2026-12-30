package io.atmos.weather.ui

import android.app.Application
import android.content.Context
import android.media.AudioManager
import io.atmos.weather.earthquake.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.*
import org.robolectric.shadows.ShadowDialog

/** The warning page as it is seen: on a phone, by day and by night, with a source's grades and with calculated ones. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35],qualifiers="zh-rTW-w393dp-h852dp-xhdpi",application=Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
class WarningPagePicturesTest:WeatherInformationRenderingFixture() {
    override val windowWidth get()=786
    override val windowHeight get()=1704
    @Test fun thePage() {
        val ctx=RuntimeEnvironment.getApplication();(ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager).ringerMode=AudioManager.RINGER_MODE_SILENT
        SeismicAlertDelivery.active.value=null;SeismicUserLocation.choose(ctx,"臺北市");ShakingLive.clear()
        for(lang in listOf(I18n.Lang.ZH_TW,I18n.Lang.EN))for(dark in listOf(true,false)) {
            I18n.set(ctx,lang)
            try {
                val now=System.currentTimeMillis();val e=EewIncident("page-$dark-$lang",3,"CWA",now,"花蓮縣政府東方 15.2 公里 (位於花蓮近海)",6.2,18.0,23.9,121.75,false,false,originAtMs=now-17_000)
                render(dark,1f,"warning-page-host",{SeismicWarningOverlay(e,true,"臺北市",{})}){_,_->
                    val sheet=ShadowDialog.getLatestDialog().window!!.decorView
                    repeat(40){Thread.sleep(60);pump(sheet).recycle()}
                    save(sheet,"warning-page-$dark-$lang")
                }
            } finally { I18n.set(ctx,I18n.Lang.ZH_TW) }
        }
    }
}

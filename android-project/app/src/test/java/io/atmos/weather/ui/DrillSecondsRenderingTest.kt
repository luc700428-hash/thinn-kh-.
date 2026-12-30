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

/** A class of its own: only the first test of a process gets frames. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35],qualifiers="zh-rTW-w393dp-h852dp-xhdpi",application=Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
class DrillSecondsRenderingTest:WeatherInformationRenderingFixture() {
    override val windowWidth get()=786
    override val windowHeight get()=1704
    /** 2026-12-30: 「為什麼連演練都沒有秒數」. A drill far away, one under one's feet, and a real one with last night's position. */
    @Test fun thereAreAlwaysSecondsOrTheReasonWhyNot() {
        val ctx=RuntimeEnvironment.getApplication();(ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager).ringerMode=AudioManager.RINGER_MODE_SILENT
        SeismicAlertDelivery.active.value=null;SeismicUserLocation.choose(ctx,"嘉義市");ShakingLive.clear();I18n.set(ctx,I18n.Lang.ZH_TW)
        fun words(view:android.view.View):List<String> {val out=ArrayList<String>();fun walk(n:androidx.compose.ui.semantics.SemanticsNode){n.config.getOrElseNullable(androidx.compose.ui.semantics.SemanticsProperties.Text){null}?.forEach{out+=it.text};n.children.forEach{walk(it)}}
            fun go(v:android.view.View){if(v is androidx.compose.ui.node.RootForTest)walk(v.semanticsOwner.rootSemanticsNode) else if(v is android.view.ViewGroup)for(i in 0 until v.childCount)go(v.getChildAt(i))};go(view);return out}
        for((name,spot) in listOf("far" to SeismicSimulation.Place.HUALIEN,"near" to SeismicSimulation.Place.CHIAYI)) {
            val e=SeismicSimulation.custom(SeismicClock.now(),spot,7.8)
            render(true,1f,"drill-host",{SeismicWarningOverlay(e,true,"嘉義市",{},simulation=true)}){_,_->
                val sheet=ShadowDialog.getLatestDialog().window!!.decorView
                repeat(if(name=="far")40 else 130){Thread.sleep(60);pump(sheet).recycle()}
                save(sheet,"drill-$name");val all=words(sheet)
                assertFalse("$name: $all",all.contains("—"))
                if(name=="far")assertTrue("$all",all.contains("大搖晃還有")&&all.any{(it.toIntOrNull()?:0) in 5..60}) else assertTrue("$all",all.contains("已抵達")&&all.any{"已經過" in it&&"震央很近" in it})
            }
        }
    }
}

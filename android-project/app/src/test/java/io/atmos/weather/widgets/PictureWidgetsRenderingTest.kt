package io.atmos.weather.widgets

import io.atmos.weather.ui.set

import android.app.Application
import android.graphics.Bitmap
import io.atmos.weather.alerts.WarningCountyAtlas
import io.atmos.weather.domain.model.WeatherCondition
import io.atmos.weather.ui.I18n
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** The landmark and alert widgets: drawn at every widget shape, in Chinese and in English, within the bitmap budget. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35],qualifiers="zh-rTW-xxhdpi",application=Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PictureWidgetsRenderingTest {
    private val context get()=RuntimeEnvironment.getApplication()
    private val output=File("build/widget-renders").apply{mkdirs()}
    private fun data(condition:WeatherCondition,day:Boolean,events:List<WidgetEvent.Event>)=OpticalWidgetData("臺北市","24°",condition,day,System.currentTimeMillis(),
        WidgetPresentationRules.Freshness.FRESH,"40%","最高 26°  最低 21°","68%","2.8 m/s","32","3.2",
        listOf(0,2,61,95,71).mapIndexed{i,code->WidgetHour("${14+i}:00","${24-i}°","${i*10}%",code,i<4)},
        "",null,"","","",false,null,emptyList(),events=events,event=events.firstOrNull())
    private fun save(b:Bitmap,name:String){File(output,"$name.png").outputStream().use{b.compress(Bitmap.CompressFormat.PNG,100,it)}}
    @After fun back()=I18n.set(context,I18n.Lang.ZH_TW)

    @Test fun cityAndAlertWidgetsDrawAtEveryShapeInTheAppLanguage() {
        val atlas=runBlocking{WarningCountyAtlas.load(context)}
        val warnings=listOf(WidgetEvent.Event(WidgetEvent.Kind.WARNING,"豪雨特報","有效至 23:00",System.currentTimeMillis()+3600_000),
            WidgetEvent.Event(WidgetEvent.Kind.WARNING,"陸上強風特報","有效至 23:00",System.currentTimeMillis()+3600_000))
        for(lang in listOf(I18n.Lang.ZH_TW,I18n.Lang.EN)) {
            I18n.set(context,lang)
            for((w,h) in listOf(150f to 150f,320f to 150f,320f to 320f,160f to 340f,700f to 700f)) {
                val c=PictureWidgets.canvasing(w,h,3f)
                assertTrue("bounded ${c.width}x${c.height}",maxOf(c.width,c.height)<=1100)
                for((name,d) in listOf("day" to data(WeatherCondition.CLEAR,true,emptyList()),"night" to data(WeatherCondition.CLEAR,false,emptyList()),
                    "rain" to data(WeatherCondition.RAIN,true,warnings))) {
                    val city=PictureWidgets.city(context,c,d,25.04,121.56,60f)
                    assertEquals(c.width,city.width)
                    save(city,"city-$name-${w.toInt()}x${h.toInt()}-${lang.code}")
                    val alert=PictureWidgets.alert(context,c,d,atlas,"臺北市",25.13,121.5,"北投區")
                    save(alert,"alert-$name-${w.toInt()}x${h.toInt()}-${lang.code}")
                }
            }
        }
    }

    @Test fun hourlyWidgetDrawsItsCurveAtEveryShape() {
        for(lang in listOf(I18n.Lang.ZH_TW,I18n.Lang.EN,I18n.Lang.TH)) {
            I18n.set(context,lang)
            for((w,h) in listOf(150f to 150f,320f to 150f,360f to 170f,320f to 320f,700f to 330f,160f to 340f)) {
                val c=PictureWidgets.canvasing(w,h,3f)
                for((name,d) in listOf("day" to data(WeatherCondition.PARTLY_CLOUDY,true,emptyList()),"night" to data(WeatherCondition.CLEAR,false,emptyList()),
                    "empty" to data(WeatherCondition.CLOUDY,true,emptyList()).copy(hours=emptyList()))) {
                    val b=HourlyPicture.render(c,d,25,"上午 11:00")
                    assertEquals(c.width,b.width);assertEquals(c.height,b.height)
                    save(b,"hourly-$name-${w.toInt()}x${h.toInt()}-${lang.code}")
                }
            }
        }
    }

    @Test fun everyPictureWidgetCarriesTheLiveBuddy() {
        context.getSharedPreferences("thinn_settings",0).edit().putBoolean("reduce_motion",false).commit()
        val atlas=runBlocking{WarningCountyAtlas.load(context)}
        val d=data(WeatherCondition.RAIN,true,listOf(WidgetEvent.Event(WidgetEvent.Kind.WARNING,"豪雨特報","有效至 23:00",System.currentTimeMillis()+3600_000)))
        for((w,h) in listOf(150f to 150f,360f to 170f,320f to 320f)) {
            val c=PictureWidgets.canvasing(w,h,3f)
            for((name,draw) in listOf<Pair<String,()->Bitmap>>(
                "hourly" to {HourlyPicture.render(c,d,25,"上午 11:00",liveBuddy=true)},
                "city" to {PictureWidgets.city(context,c,d,25.04,121.56,60f,liveBuddy=true)},
                "alert" to {PictureWidgets.alert(context,c,d,atlas,"臺北市",25.13,121.5,"北投區",liveBuddy=true)})) {
                val bmp=draw();val at=PictureWidgets.buddyAt
                if(name!="alert"||w>=300f)assertNotNull("$name ${w}x$h has a spot for the buddy",at)
                at?:continue
                assertTrue("$name buddy inside",at.left>=-1f&&at.top>=-1f&&at.right<=bmp.width+1f&&at.bottom<=bmp.height+1f)
                val rv=android.widget.RemoteViews(context.packageName,io.atmos.weather.R.layout.widget_picture).apply{
                    setImageViewBitmap(io.atmos.weather.R.id.picture_bg,bmp);placeBuddy(context,d,at,c.scale)}
                val host=android.widget.FrameLayout(context);val v=rv.apply(context,host)
                assertNotNull(v.findViewById<android.view.View>(io.atmos.weather.R.id.buddy_float))
                host.addView(v,android.view.ViewGroup.LayoutParams(bmp.width,bmp.height))
                host.measure(android.view.View.MeasureSpec.makeMeasureSpec(bmp.width,android.view.View.MeasureSpec.EXACTLY),android.view.View.MeasureSpec.makeMeasureSpec(bmp.height,android.view.View.MeasureSpec.EXACTLY))
                host.layout(0,0,bmp.width,bmp.height)
                val out=Bitmap.createBitmap(bmp.width,bmp.height,Bitmap.Config.ARGB_8888);host.draw(android.graphics.Canvas(out))
                save(out,"live-buddy-$name-${w.toInt()}x${h.toInt()}")
            }
        }
    }
}

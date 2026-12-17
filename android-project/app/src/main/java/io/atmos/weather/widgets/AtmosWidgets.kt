package io.atmos.weather.widgets

import android.content.Context
import android.content.Intent
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import android.view.View
import android.widget.RemoteViews
import android.text.format.DateFormat
import androidx.compose.runtime.*
import androidx.datastore.preferences.core.Preferences
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.*
import androidx.glance.action.clickable
import androidx.glance.appwidget.*
import androidx.glance.appwidget.action.*
import androidx.glance.action.ActionParameters
import androidx.glance.layout.*
import androidx.glance.text.*
import androidx.glance.unit.ColorProvider
import io.atmos.weather.MainActivity
import io.atmos.weather.R
import io.atmos.weather.domain.model.WeatherCondition
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Rebuilt content tree; stable receiver identities upgrade placed widgets in situ. */
open class AtmosWidget(private val variant:Int):GlanceAppWidget() {
    override val sizeMode:SizeMode=SizeMode.Exact
    override val stateDefinition=PreferencesGlanceStateDefinition
    override suspend fun provideGlance(context:Context,id:GlanceId) {
        provideContent {
            val revision=currentState<Preferences>()[WidgetSync.VIEW_REVISION]?:0L
            val size=LocalSize.current
            val data=remember(revision,size){OpticalWidgetData.read(context)}
            OpticalWidgetContent(context,variant,data)
        }
    }
}
class WidgetRefreshAction:ActionCallback {
    override suspend fun onAction(context:Context,glanceId:GlanceId,parameters:ActionParameters) {WidgetSync.request(context)}
}
/** Every installed receiver now uses the same responsive native regions. */
@Composable internal fun OpticalWidgetContent(context:Context,variant:Int,raw:OpticalWidgetData){
    // 小工具進階自訂: on the lock screen (or always, as chosen) alarm and to-do titles stay private.
    val custom=WidgetCustom.read(context)
    val locked=androidx.glance.appwidget.LocalAppWidgetOptions.current.getInt(android.appwidget.AppWidgetManager.OPTION_APPWIDGET_HOST_CATEGORY,1)==
        android.appwidget.AppWidgetProviderInfo.WIDGET_CATEGORY_KEYGUARD
    val data=WidgetCustom.private(raw,custom,locked)
    val size=LocalSize.current;val prefs=context.getSharedPreferences("thinn_settings",Context.MODE_PRIVATE)
    val plan=WidgetLayoutPlan.create(size.width.value,size.height.value,prefs.getFloat("v4_fontscale",1f),context.resources.configuration.fontScale,WidgetTypography.read(context))
    val family=when(variant){25->5;26->6;27->7;28->8;29->9;30->10;else->variant/5}
    val index=when(variant){25->0;26->3;27,28,29,30->if(data.day)0 else 1;else->variant%5}
    // Warnings no longer turn the whole widget red: a red badge in the corner carries them
    // (see adaptiveWidgetRemote), so the weather stays readable on the usual glass.
    val alert=false
    // Light or dark glass follows what the system reports about the wallpaper.
    val tone=WidgetGlassTone.current(context)
    // iOS 27 appearances: live sky, dark, clear, tinted and smoked clear (see IOSWidgetSky).
    // 小工具外觀 (設定): 自動 keeps each widget's own look; the others apply to every widget.
    val look=WidgetStyle.read(context)
    val style=when(look.mode){WidgetStyle.Mode.GLASS->IOSWidgetSky.Style.CLEAR;else->IOSWidgetSky.Style.of(index)}
    val plain=look.mode==WidgetStyle.Mode.SOLID||look.mode==WidgetStyle.Mode.CLEAR
    val clear=!plain&&(alert||style==IOSWidgetSky.Style.CLEAR||style==IOSWidgetSky.Style.CLEAR_DARK)
    val glassDark=if(style==IOSWidgetSky.Style.CLEAR_DARK)true else tone.dark
    val colors=if(plain)WidgetStyle.palette(look,tone.dark,WidgetGlassRenderer.palette(0).accent)
        else if(clear)WidgetGlassRenderer.palette(index,alert,glassDark)
        else IOSWidgetSky.palette(style,data.condition,data.day,WidgetGlassRenderer.palette(0).accent)
    // The background is soft glass and sky: drawn at up to 2× (scaled up by the launcher), a third of
    // the pixels of a 3.5× screen, so building and handing it over is much lighter.
    val density=minOf(context.resources.displayMetrics.density,2f)
    val corner=custom.corner.dp?:minOf(26f,plan.width*.15f,plan.height*.15f)
    val bitmap=remember(size,index,colors,density,tone,data.condition,data.day,prefs.getFloat("v4_opacity",.66f),prefs.getFloat("v4_edge",.65f),look){
        if(plain)WidgetStyle.background((plan.width*density).toInt(),(plan.height*density).toInt(),corner*density,look)
        else if(clear)WidgetGlassRenderer.background((plan.width*density).toInt(),(plan.height*density).toInt(),index,
            prefs.getFloat("v4_edge",.65f),look.glassOpacity,alert,corner*density,tone.copy(dark=glassDark),look.frost)
        else IOSWidgetSky.render((plan.width*density).toInt(),(plan.height*density).toInt(),corner*density,style,colors,data.condition,data.day)
    }
    val power=context.getSystemService(Context.POWER_SERVICE) as PowerManager
    val animated=prefs.getBoolean("widget_motion_enabled",true)&&!prefs.getBoolean("reduce_motion",false)&&!power.isPowerSaveMode&&
        runCatching{Settings.Global.getFloat(context.contentResolver,Settings.Global.ANIMATOR_DURATION_SCALE,1f)>0f}.getOrDefault(true)
    val open=(if(custom.tap!=WidgetCustom.Tap.APP)WidgetCustom.tapIntent(context,custom) else Intent(context,MainActivity::class.java)).apply{
        if(family==4||family==5||data.event?.kind==WidgetEvent.Kind.EEW||data.event?.kind==WidgetEvent.Kind.QUAKE)putExtra("open_earthquake_center",true)
        if(family in listOf(2,6,8))putExtra("open_weather_alarms",true)
    }
    // The buddy's mood changes with pats and the hour, not only with the weather.
    val moodKey=context.getSharedPreferences("thinn_buddy_mood",Context.MODE_PRIVATE).getLong("last_pet",0L) xor (System.currentTimeMillis()/3_600_000L)
    // While a pat's reaction runs the buddy hops; once it is over the same data must draw the calm buddy again.
    val reacting=BuddyMood.reaction(context)!=null
    val remote=remember(data,plan,colors,animated,family,moodKey,reacting,look,DateFormat.is24HourFormat(context),prefs.getFloat("v4_fontweight",400f),prefs.getBoolean("widget_show_updated",true),prefs.getBoolean("widget_show_agenda",true)){
        adaptiveWidgetRemote(context,family,data,plan,colors,animated,prefs.getBoolean("widget_show_updated",true),prefs.getBoolean("widget_show_agenda",true),
            shadow=look.mode==WidgetStyle.Mode.CLEAR,buddy=look.buddy)
    }
    Box(GlanceModifier.fillMaxSize().cornerRadius(corner.dp).clickable(actionStartActivity(open))){
        Image(ImageProvider(bitmap),null,GlanceModifier.fillMaxSize(),ContentScale.FillBounds)
        AndroidRemoteViews(remote,GlanceModifier.fillMaxSize().padding(plan.padding.dp))
    }
}
internal fun WeatherCondition.label()=when(this){
    WeatherCondition.CLEAR->"晴朗";WeatherCondition.PARTLY_CLOUDY->"晴時多雲";WeatherCondition.CLOUDY->"多雲";WeatherCondition.FOG->"有霧"
    WeatherCondition.HAZE->"霾";WeatherCondition.DUST,WeatherCondition.DUST_STORM->"揚塵";WeatherCondition.RAIN->"降雨";WeatherCondition.SNOW->"下雪"
    WeatherCondition.THUNDERSTORM->"雷雨";WeatherCondition.SLEET->"雨夾雪";WeatherCondition.FREEZING_RAIN->"凍雨";WeatherCondition.HAIL->"冰雹";else->"等待同步"
}
internal fun OpticalWidgetData.description()=io.atmos.weather.domain.model.WeatherDescriptions.label(condition,weatherCode,null,day)

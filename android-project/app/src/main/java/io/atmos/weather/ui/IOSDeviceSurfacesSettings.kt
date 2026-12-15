package io.atmos.weather.ui
import kotlin.math.roundToInt
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import io.atmos.weather.widgets.WidgetStyle.Mode as LookMode
import io.atmos.weather.widgets.WidgetStyle.Ink as LookInk
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import io.atmos.weather.ui.AppText as Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.launch
import io.atmos.weather.notifications.XiaomiFocusBridge
import io.atmos.weather.notifications.SurfacePreferences
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import io.atmos.weather.widgets.WidgetSync
import io.atmos.weather.notifications.LiveUpdates.Status as LiveSt
import io.atmos.weather.notifications.LiveStatus.Prefs.Mode as LockMode
import io.atmos.weather.notifications.LiveStatus.Prefs.Chip as LockChip
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
/** A grouped-list section title, as in iOS Settings. */
@Composable internal fun SettingsSectionTitle(text:String){
 Text(text,color=MaterialTheme.colorScheme.onSurfaceVariant,fontSize=14.sp,modifier=Modifier.padding(start=16.dp,end=16.dp,top=6.dp))
}
/** The small explanation under a group. */
@Composable internal fun SettingsFootnote(text:String){
 Text(text,color=MaterialTheme.colorScheme.onSurfaceVariant,fontSize=14.sp,lineHeight=19.sp,modifier=Modifier.padding(horizontal=16.dp))
}

/** The four Q buddy widgets the launcher can place, in the order of the widget picker. */
internal data class BuddyWidgetKind(val title:String,val note:String,val receiver:Class<*>)
internal val buddyWidgetKinds=listOf(
 BuddyWidgetKind("天氣夥伴","現在天氣、逐時與一週預報",io.atmos.weather.widgets.WeatherBuddyWidgetReceiver::class.java),
 BuddyWidgetKind("夥伴時鐘","即時時鐘、日期、鬧鐘與天氣",io.atmos.weather.widgets.BuddyClockWidgetReceiver::class.java),
 BuddyWidgetKind("一週預報","未來幾天的高低溫與降雨",io.atmos.weather.widgets.BuddyForecastWidgetReceiver::class.java),
 BuddyWidgetKind("出門小幫手","何時下雨、要帶什麼、紫外線與空氣",io.atmos.weather.widgets.BuddyOutingWidgetReceiver::class.java),
 BuddyWidgetKind("城市地標與時間","地標天際線、夥伴、時鐘與逐時天氣",io.atmos.weather.widgets.ThinnCityWidgetReceiver::class.java),
 BuddyWidgetKind("逐時天氣","時鐘、日期與接下來幾小時的天氣",io.atmos.weather.widgets.ThinnHourlyWidgetReceiver::class.java),
 BuddyWidgetKind("天氣警報","警特報、地震與你所在縣市的地圖",io.atmos.weather.widgets.ThinnAlertWidgetReceiver::class.java),
 BuddyWidgetKind("空氣品質","AQI、PM2.5 與臭氧，空氣差時夥伴戴口罩",io.atmos.weather.widgets.ThinnAirWidgetReceiver::class.java))

/** The buddy's mood right now, three gentle needs and a way to pat it from the app. */
@Composable internal fun BuddyMoodCard(){
 val ctx=LocalContext.current;val palette=MaterialTheme.colorScheme
 var state by remember{mutableStateOf(io.atmos.weather.widgets.BuddyMood.now(ctx))}
 var reply by remember{mutableStateOf<String?>(null)}
 val face=io.atmos.weather.widgets.BuddyMood.face(state,io.atmos.weather.widgets.BuddyMood.Weather(null,null))
 val hop=remember{androidx.compose.animation.core.Animatable(0f)}
 val scope=rememberCoroutineScope()
 val haptics=io.atmos.weather.haptics.LocalHapticEngine.current
 IOSV25SettingsGroup{
  Row(Modifier.fillMaxWidth().padding(14.dp),verticalAlignment=Alignment.CenterVertically){
   androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(io.atmos.weather.R.drawable.buddy_vector_still_sun_day),io.atmos.weather.ui.trd("天氣夥伴"),
    Modifier.size(72.dp).graphicsLayer{translationY=-hop.value*22.dp.toPx();scaleY=1f+hop.value*.08f;scaleX=1f-hop.value*.05f}
     .clickable(onClickLabel="摸摸夥伴"){
      val line=io.atmos.weather.widgets.BuddyMood.pet(ctx)
      io.atmos.weather.widgets.BuddyMood.startReaction(ctx,line)
      state=io.atmos.weather.widgets.BuddyMood.now(ctx);reply=line
      haptics?.play(io.atmos.weather.haptics.HapticEngine.Event.TAP)
      scope.launch{hop.animateTo(1f,androidx.compose.animation.core.tween(160));hop.animateTo(0f,androidx.compose.animation.core.spring(.32f,500f))}
      WidgetSync.refreshCached(ctx)
     })
   Spacer(Modifier.width(14.dp))
   Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(6.dp)){
    Text(reply?:face.label,color=palette.onSurface,fontSize=17.sp,fontWeight=FontWeight.SemiBold)
    MoodBar("開心",state.happy,androidx.compose.ui.graphics.Color(0xFFFF9F0A))
    MoodBar("精神",state.energy,androidx.compose.ui.graphics.Color(0xFF30D158))
    MoodBar("親密",state.affection,androidx.compose.ui.graphics.Color(0xFFFF375F))
   }
  }
 }
}

@Composable private fun MoodBar(label:String,value:Float,color:androidx.compose.ui.graphics.Color){
 val palette=MaterialTheme.colorScheme
 val shown by androidx.compose.animation.core.animateFloatAsState((value/100f).coerceIn(0f,1f),androidx.compose.animation.core.spring(.8f,200f),label="mood")
 Row(verticalAlignment=Alignment.CenterVertically){
  Text(label,color=palette.onSurfaceVariant,fontSize=14.sp,modifier=Modifier.widthIn(min=44.dp))
  Box(Modifier.weight(1f).height(6.dp).clip(RoundedCornerShape(99.dp)).background(palette.onSurface.copy(alpha=.08f))){
   Box(Modifier.fillMaxHeight().fillMaxWidth(shown).clip(RoundedCornerShape(99.dp)).background(color))
  }
 }
}

/** 設定 › 動態島與即時動態: one picture of where events appear on this phone, which events may, and the lock-screen weather. */
@Composable fun IslandSettingsPage(onBack:()->Unit){
 val ctx=LocalContext.current;val p=remember{ctx.getSharedPreferences("thinn_settings",Context.MODE_PRIVATE)}
 val LU=io.atmos.weather.notifications.LiveUpdates
 var weather by remember{mutableStateOf(p.getBoolean("island_weather_details",true))}
 var capability by remember{mutableStateOf<XiaomiFocusBridge.Availability?>(null)}
 LaunchedEffect(Unit){capability=withContext(Dispatchers.IO){XiaomiFocusBridge.availability(ctx)}}
 var live by remember{mutableStateOf(LU.status(ctx))}
 var note by remember{mutableStateOf<String?>(null)}
 val surface=remember{io.atmos.weather.notifications.IslandSupport.current()}
 val xiaomi=capability==XiaomiFocusBridge.Availability.ENABLED
 // One switch per kind of event: it decides both the status-bar Live Update and the Xiaomi island.
 var choices by remember{mutableStateOf(SurfacePreferences.Group.entries.associateWith{SurfacePreferences.live(ctx,it)&&SurfacePreferences.island(ctx,it)})}
 val owner=androidx.lifecycle.compose.LocalLifecycleOwner.current
 DisposableEffect(owner){val o=androidx.lifecycle.LifecycleEventObserver{_,e->if(e==androidx.lifecycle.Lifecycle.Event.ON_RESUME)live=LU.status(ctx)}
  owner.lifecycle.addObserver(o);onDispose{owner.lifecycle.removeObserver(o)}}
 SettingsPageScaffold("動態島與即時動態",onBack){
  val S=io.atmos.weather.notifications.IslandSupport
  val art=when{xiaomi->SurfaceArt.ISLAND;live!=LiveSt.ON->SurfaceArt.NOTIFICATION;S.isSamsung()&&S.samsungNowBarOpen()->SurfaceArt.NOW_BAR;else->SurfaceArt.CHIP}
  val openSettings={note=if(LU.openSettings(ctx))null else "請到「設定 › 應用程式 › thinn-khì › 通知」開啟。"}
  val test={note=if(LU.sendTest(ctx))"已送出一分鐘的示範，請看鎖定畫面或狀態列。" else "無法送出，請確認通知已開啟。"}
  SettingsHeroCard(
   title=if(xiaomi)"超級島" else surface.name,
   caption=when{
    live==LiveSt.NOTIFICATIONS_OFF->"通知已關閉，地震速報與下雨倒數都無法出現。"
    live==LiveSt.OFF->"開啟後，地震速報、下雨倒數與下載進度會即時出現在這裡。"
    xiaomi->"地震、下雨與鬧鐘會出現在螢幕上方的超級島。"
    live==LiveSt.ONGOING_ONLY->"這台手機會用置頂通知即時更新，內容一樣完整。"
    S.isSamsung()&&!S.samsungNowBarOpen()->"這版 One UI 的 Now Bar 只開放 Samsung 認可的 App，事件會先以置頂通知與狀態列顯示；One UI 8.5 起會進入 Now Bar。"
    S.isSamsung()->"地震速報、下雨倒數會出現在鎖定畫面下方的 Now Bar 與狀態列。"
    else->"進行中的事件會出現在狀態列膠囊與鎖定畫面。"},
   status=when(live){LiveSt.ON->"已開啟";LiveSt.OFF->"未開啟";LiveSt.NOTIFICATIONS_OFF->"通知關閉";LiveSt.ONGOING_ONLY->"通知模式"},
   tone=when(live){LiveSt.ON->HeroTone.GOOD;LiveSt.ONGOING_ONLY->HeroTone.NEUTRAL;else->HeroTone.NEEDS_ACTION},
   primary=when(live){LiveSt.OFF->"開啟即時動態" to openSettings;LiveSt.NOTIFICATIONS_OFF->"開啟通知" to openSettings;else->null},
   secondary=if(live==LiveSt.NOTIFICATIONS_OFF)null else "試試看" to test
  ){LiveSurfaceArt(art)}
  note?.let{SettingsFootnote(it)}
  Spacer(Modifier.height(6.dp))
  SettingsSectionTitle("要顯示的事件")
  IOSV25SettingsGroup{
   val shown=SurfacePreferences.Group.entries.filter{it.live||(xiaomi&&it.island)}
   shown.forEachIndexed{i,g->
    if(i>0)GlassDivider()
    val (icon,color)=surfaceIcon(g)
    IconToggleRow(icon,color,g.title,choices[g]!=false){on->SurfacePreferences.setLive(ctx,g,on);SurfacePreferences.setIsland(ctx,g,on);choices=choices+(g to on)}
   }
   if(xiaomi){GlassDivider();GlassToggle("附上天氣","鬧鐘與計時器的島上顯示目前天氣",weather){weather=it;p.edit().putBoolean("island_weather_details",it).apply()}}
  }
  SettingsFootnote("關閉的事件仍會照常通知。")
  Spacer(Modifier.height(6.dp))
  SettingsSectionTitle("鎖定畫面的天氣")
  LockScreenStatusSettings()
 }
}

private fun surfaceIcon(g:SurfacePreferences.Group):Pair<androidx.compose.ui.graphics.vector.ImageVector,androidx.compose.ui.graphics.Color> = when(g){
 SurfacePreferences.Group.EEW->Icons.Rounded.Vibration to IOSColors.red
 SurfacePreferences.Group.MONITOR->Icons.Rounded.Sensors to IOSColors.orange
 SurfacePreferences.Group.WARNINGS->Icons.Rounded.Warning to IOSColors.yellow
 SurfacePreferences.Group.RAIN->Icons.Rounded.WaterDrop to IOSColors.blue
 SurfacePreferences.Group.DRIVING->Icons.Rounded.DirectionsCar to IOSColors.indigo
 SurfacePreferences.Group.CLOCK->Icons.Rounded.Alarm to IOSColors.orange
 SurfacePreferences.Group.UPDATE->Icons.Rounded.CloudDownload to IOSColors.teal
 SurfacePreferences.Group.QUAKE_REPORT->Icons.Rounded.Public to IOSColors.brown
 SurfacePreferences.Group.DAILY->Icons.Rounded.WbSunny to IOSColors.yellow
 SurfacePreferences.Group.TASKS->Icons.Rounded.Event to IOSColors.purple
}

/** 鎖定畫面的天氣狀態: a picture of the choice, when it shows and what the chip says; the rest folded away. */
@Composable private fun LockScreenStatusSettings(){
 val ctx=LocalContext.current;val palette=MaterialTheme.colorScheme
 val P=io.atmos.weather.notifications.LiveStatus.Prefs
 var st by remember{mutableStateOf(P.read(ctx))}
 fun set(v:io.atmos.weather.notifications.LiveStatus.Prefs.Settings){st=v;P.save(ctx,v)}
 IOSV25SettingsGroup{
  Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
   LockWeatherArt(always=st.mode==LockMode.ALWAYS,off=st.mode==LockMode.OFF)
   IOSSegmentedControl(LockMode.entries.map{it.label},st.mode.ordinal,{set(st.copy(mode=LockMode.entries[it]))})
   Text(when(st.mode){LockMode.OFF->"不顯示天氣（地震速報與駕車照常）";LockMode.EVENTS->"只在快下雨或有警特報時出現";else->"一直顯示目前天氣，有事時改顯示那件事"},
    color=palette.onSurfaceVariant,fontSize=14.sp)
  }
  if(st.mode!=LockMode.OFF){
   GlassDivider()
   Column(Modifier.padding(horizontal=14.dp,vertical=12.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
    Text("膠囊顯示",color=palette.onSurface,fontSize=16.sp)
    GlassChoiceGroup(LockChip.entries.map{it.label},st.chip.ordinal,{set(st.copy(chip=LockChip.entries[it]))})
   }
   GlassDivider()
   SettingsDisclosure("更多選項"){
    Column(Modifier.padding(horizontal=14.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
     Text("降雨機率達 ${st.rainAt}% 才提醒",color=palette.onSurface,fontSize=16.sp)
     GlassSlider(st.rainAt.toFloat(),{st=st.copy(rainAt=(it/10).roundToInt()*10)},Modifier.fillMaxWidth(),valueRange=30f..90f,steps=5,onValueChangeFinished={set(st)})
     Text("提前：${if(st.lookahead==0)"快下雨時" else "${st.lookahead+1} 小時內"}",color=palette.onSurface,fontSize=16.sp)
     GlassSlider(st.lookahead.toFloat(),{st=st.copy(lookahead=it.roundToInt())},Modifier.fillMaxWidth(),valueRange=0f..5f,steps=4,onValueChangeFinished={set(st)})
    }
    GlassDivider()
    GlassToggle("顯示地點","",st.showPlace){set(st.copy(showPlace=it))};GlassDivider()
    GlassToggle("「今天不再顯示」按鈕","",st.snoozeButton){set(st.copy(snoozeButton=it))}
   }
  }
 }
}

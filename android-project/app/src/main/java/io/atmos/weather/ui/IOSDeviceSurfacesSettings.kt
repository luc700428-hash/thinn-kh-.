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
import androidx.compose.material.icons.rounded.NotificationsActive
import io.atmos.weather.widgets.WidgetSync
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
private data class BuddyWidgetKind(val title:String,val note:String,val receiver:Class<*>)
private val buddyWidgets=listOf(
 BuddyWidgetKind("天氣夥伴","現在天氣、逐時與一週預報",io.atmos.weather.widgets.WeatherBuddyWidgetReceiver::class.java),
 BuddyWidgetKind("夥伴時鐘","即時時鐘、日期、鬧鐘與天氣",io.atmos.weather.widgets.BuddyClockWidgetReceiver::class.java),
 BuddyWidgetKind("一週預報","未來幾天的高低溫與降雨",io.atmos.weather.widgets.BuddyForecastWidgetReceiver::class.java),
 BuddyWidgetKind("出門小幫手","何時下雨、要帶什麼、紫外線與空氣",io.atmos.weather.widgets.BuddyOutingWidgetReceiver::class.java),
 BuddyWidgetKind("城市地標與時間","地標天際線、夥伴、時鐘與逐時天氣",io.atmos.weather.widgets.ThinnCityWidgetReceiver::class.java),
 BuddyWidgetKind("天氣警報","警特報、地震與你所在縣市的地圖",io.atmos.weather.widgets.ThinnAlertWidgetReceiver::class.java))

/** 設定 › 小工具: look, the buddy and its mood, content, adding widgets and syncing. */
@Composable fun WidgetSettingsPage(onBack:()->Unit){
 val ctx=LocalContext.current;val p=remember{ctx.getSharedPreferences("thinn_settings",Context.MODE_PRIVATE)};val palette=MaterialTheme.colorScheme
 var motion by remember{mutableStateOf(p.getBoolean("widget_motion_enabled",true))}
 var stamp by remember{mutableStateOf(p.getBoolean("widget_show_updated",true))}
 var agenda by remember{mutableStateOf(p.getBoolean("widget_show_agenda",true))}
 var petHaptic by remember{mutableStateOf(p.getBoolean("widget_pet_haptic",true))}
 var widgetText by remember{mutableFloatStateOf(io.atmos.weather.widgets.WidgetTypography.read(ctx))}
 fun changed(key:String,value:Boolean){p.edit().putBoolean(key,value).apply();WidgetSync.refreshCached(ctx)}
 val manager=remember{android.appwidget.AppWidgetManager.getInstance(ctx)}
 var placed by remember{mutableStateOf(buddyWidgets.associate{it.title to manager.getAppWidgetIds(android.content.ComponentName(ctx,it.receiver)).size})}
 val owner=androidx.lifecycle.compose.LocalLifecycleOwner.current
 DisposableEffect(owner){val o=androidx.lifecycle.LifecycleEventObserver{_,e->if(e==androidx.lifecycle.Lifecycle.Event.ON_RESUME)
   placed=buddyWidgets.associate{it.title to manager.getAppWidgetIds(android.content.ComponentName(ctx,it.receiver)).size}}
  owner.lifecycle.addObserver(o);onDispose{owner.lifecycle.removeObserver(o)}}
 Column(Modifier.fillMaxSize().background(palette.background).statusBarsPadding().navigationBarsPadding()){
  IOSSettingsHeader("小工具",onBack)
  Column(Modifier.fillMaxSize().appleBouncingScroll().verticalScroll(rememberScrollState()).padding(16.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
   SettingsSectionTitle("外觀")
   WidgetLookSettings()
   Spacer(Modifier.height(10.dp))
   SettingsSectionTitle("Q 版夥伴")
   BuddyMoodCard()
   IOSV25SettingsGroup{
    GlassToggle("夥伴動畫","漂浮、眨眼、雨滴與被摸時的跳躍；省電模式時自動停止",motion){motion=it;changed("widget_motion_enabled",it)};GlassDivider()
    GlassToggle("摸摸時震動","點小工具上的夥伴時，手機輕輕回應",petHaptic){petHaptic=it;p.edit().putBoolean("widget_pet_haptic",it).apply()}
   }
   SettingsFootnote("點一下桌面上的夥伴就是摸摸牠：牠會跳起來、冒出愛心並回你一句話。心情會隨天氣、時間和你的陪伴改變。")
   Spacer(Modifier.height(10.dp))
   SettingsSectionTitle("顯示內容")
   IOSV25SettingsGroup{
    Column(Modifier.padding(horizontal=14.dp,vertical=12.dp)) {
     Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
      Text("文字大小",color=palette.onSurface,fontSize=16.sp)
      Text("${(widgetText*100).roundToInt()}%",color=palette.onSurfaceVariant,fontSize=15.sp)
     }
     Text("天氣夥伴  21°",fontSize=(24f*widgetText).sp,lineHeight=(32f*widgetText).sp,color=palette.onSurface,modifier=Modifier.fillMaxWidth().padding(vertical=10.dp))
     GlassSlider(widgetText,{widgetText=it},Modifier.fillMaxWidth(),valueRange=.8f..1.6f,steps=7,
      onValueChangeFinished={io.atmos.weather.widgets.WidgetTypography.save(ctx,widgetText)})
    };GlassDivider()
    GlassToggle("顯示資料時間","更新時間、快取與過期狀態",stamp){stamp=it;changed("widget_show_updated",it)};GlassDivider()
    GlassToggle("顯示即將到來的事項","夥伴時鐘中的下一個私人事項",agenda){agenda=it;changed("widget_show_agenda",it)}
   }
   SettingsFootnote("每款小工具都能從 2×2 拉到 10×10，放得越大顯示越多：逐時、一週、出門建議與警特報。")
   Spacer(Modifier.height(10.dp))
   SettingsSectionTitle("進階自訂")
   WidgetCustomSettings()
   Spacer(Modifier.height(10.dp))
   SettingsSectionTitle("加入桌面")
   val canPin=remember{manager.isRequestPinAppWidgetSupported}
   IOSV25SettingsGroup{
    buddyWidgets.forEachIndexed{i,w->
     if(i>0)GlassDivider()
     Row(Modifier.fillMaxWidth().padding(horizontal=14.dp,vertical=10.dp),verticalAlignment=Alignment.CenterVertically){
      Column(Modifier.weight(1f)){
       Text(w.title,color=palette.onSurface,fontSize=16.sp)
       Text((placed[w.title]?:0).let{n->if(n>0)"已放 $n 個 · ${w.note}" else w.note},color=palette.onSurfaceVariant,fontSize=14.sp)
      }
      if(canPin)GlassOutlinedButton(onClick={runCatching{manager.requestPinAppWidget(android.content.ComponentName(ctx,w.receiver),null,null)}}){Text("加入")}
     }
    }
   }
   SettingsFootnote(if(canPin)"點「加入」後依桌面提示放置；也可以長按桌面 › 小工具 › thinn-khì。" else "這個桌面不支援從 App 直接加入，請長按桌面 › 小工具 › thinn-khì。")
   Spacer(Modifier.height(10.dp))
   SettingsSectionTitle("同步")
   GlassButton(onClick={WidgetSync.request(ctx)},modifier=Modifier.fillMaxWidth()){Text("立即更新桌面天氣")}
   SettingsFootnote("小工具在背景約每 15–30 分鐘更新一次，實際時間由手機的省電排程決定。")
   Spacer(Modifier.height(100.dp))
  }
 }
}

/** The buddy's mood right now, three gentle needs and a way to pat it from the app. */
@Composable private fun BuddyMoodCard(){
 val ctx=LocalContext.current;val palette=MaterialTheme.colorScheme
 var state by remember{mutableStateOf(io.atmos.weather.widgets.BuddyMood.now(ctx))}
 var reply by remember{mutableStateOf<String?>(null)}
 val face=io.atmos.weather.widgets.BuddyMood.face(state,io.atmos.weather.widgets.BuddyMood.Weather(null,null))
 val hop=remember{androidx.compose.animation.core.Animatable(0f)}
 val scope=rememberCoroutineScope()
 val haptics=io.atmos.weather.haptics.LocalHapticEngine.current
 IOSV25SettingsGroup{
  Row(Modifier.fillMaxWidth().padding(14.dp),verticalAlignment=Alignment.CenterVertically){
   androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(io.atmos.weather.R.drawable.buddy_vector_still_sun_day),"天氣夥伴",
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

/** 設定 › 動態島與即時動態: the status-bar Live Updates and the Xiaomi Super Island, per kind of event. */
@Composable fun IslandSettingsPage(onBack:()->Unit){
 val ctx=LocalContext.current;val p=remember{ctx.getSharedPreferences("thinn_settings",Context.MODE_PRIVATE)};val palette=MaterialTheme.colorScheme
 var weather by remember{mutableStateOf(p.getBoolean("island_weather_details",true))}
 var capability by remember{mutableStateOf<XiaomiFocusBridge.Availability?>(null)};var protocol by remember{mutableIntStateOf(0)}
 LaunchedEffect(Unit){withContext(Dispatchers.IO){XiaomiFocusBridge.availability(ctx) to XiaomiFocusBridge.protocol(ctx)}.let{capability=it.first;protocol=it.second}}
 var live by remember{mutableStateOf(io.atmos.weather.notifications.LiveUpdates.status(ctx))}
 var liveNote by remember{mutableStateOf<String?>(null)}
 var liveChoices by remember{mutableStateOf(SurfacePreferences.Group.entries.associateWith{SurfacePreferences.live(ctx,it)})}
 var islandChoices by remember{mutableStateOf(SurfacePreferences.Group.entries.associateWith{SurfacePreferences.island(ctx,it)})}
 val owner=androidx.lifecycle.compose.LocalLifecycleOwner.current
 DisposableEffect(owner){val o=androidx.lifecycle.LifecycleEventObserver{_,e->if(e==androidx.lifecycle.Lifecycle.Event.ON_RESUME)live=io.atmos.weather.notifications.LiveUpdates.status(ctx)}
  owner.lifecycle.addObserver(o);onDispose{owner.lifecycle.removeObserver(o)}}
 Column(Modifier.fillMaxSize().background(palette.background).statusBarsPadding().navigationBarsPadding()){
  IOSSettingsHeader("動態島與即時動態",onBack)
  Column(Modifier.fillMaxSize().appleBouncingScroll().verticalScroll(rememberScrollState()).padding(16.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
   SettingsSectionTitle("即時動態（Live Updates）")
   IOSV25SettingsGroup{
    Column(Modifier.padding(horizontal=14.dp,vertical=12.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
     TextBesideTrailing(Modifier.fillMaxWidth(),text={Text("狀態列即時動態",color=palette.onSurface,fontSize=16.sp)}){
      Text(when(live){
       io.atmos.weather.notifications.LiveUpdates.Status.ON->"已開啟"
       io.atmos.weather.notifications.LiveUpdates.Status.OFF->"已關閉"
       io.atmos.weather.notifications.LiveUpdates.Status.NOTIFICATIONS_OFF->"通知已關閉"
       io.atmos.weather.notifications.LiveUpdates.Status.ONGOING_ONLY->"以常駐通知顯示"
      },color=palette.onSurfaceVariant,fontSize=15.sp)
     }
     Text(when(live){
      io.atmos.weather.notifications.LiveUpdates.Status.NOTIFICATIONS_OFF->"這支裝置目前關閉了 thinn-khì 的通知，即時動態與其他提醒都無法顯示。請先開啟通知。"
      io.atmos.weather.notifications.LiveUpdates.Status.ONGOING_ONLY->"這台裝置的系統沒有狀態列即時動態，相同內容會以置頂常駐通知即時更新，功能不受影響。"
      else->"進行中的事會以狀態列膠囊與鎖定畫面卡片即時更新，例如地震速報倒數、即將下雨與軟體更新下載。"
     },color=palette.onSurfaceVariant,fontSize=14.sp)
    }
    if(live==io.atmos.weather.notifications.LiveUpdates.Status.OFF||live==io.atmos.weather.notifications.LiveUpdates.Status.NOTIFICATIONS_OFF){
     GlassDivider()
     IOSV25SettingsCell(if(live==io.atmos.weather.notifications.LiveUpdates.Status.OFF)"開啟即時動態" else "開啟通知","",Icons.Rounded.NotificationsActive,IOSColors.red,last=true){
      liveNote=if(io.atmos.weather.notifications.LiveUpdates.openSettings(ctx))null else "這台裝置無法直接開啟設定頁，請到「設定 › 應用程式 › thinn-khì › 通知」開啟。"
     }
    }
   }
   SettingsSectionTitle("這支手機")
   val surface=remember{io.atmos.weather.notifications.IslandSupport.current()}
   IOSV25SettingsGroup{
    Column(Modifier.padding(horizontal=14.dp,vertical=12.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
     TextBesideTrailing(Modifier.fillMaxWidth(),text={Text(surface.brand,color=palette.onSurface,fontSize=16.sp)}){Text(surface.name,color=palette.onSurfaceVariant,fontSize=15.sp)}
     Text("顯示方式："+surface.how,color=palette.onSurfaceVariant,fontSize=14.sp)
    }
   }
   SettingsFootnote("支援所有 Android 品牌：小米超級島、Samsung Now Bar、Pixel 膠囊、OPPO／OnePlus 流體雲、vivo 原子島、榮耀任意門都使用 Android 16 標準的即時動態；只開放合作夥伴的系統（例如華為實況窗）會改用置頂常駐通知，內容一樣即時更新。")
   SettingsSectionTitle("鎖定畫面的天氣狀態")
   LockScreenStatusSettings()
   SettingsSectionTitle("要以即時動態顯示的事件")
   IOSV25SettingsGroup{
    SurfacePreferences.Group.entries.filter{it.live}.forEachIndexed{i,g->
     if(i>0)GlassDivider()
     GlassToggle(g.title,g.note,liveChoices[g]!=false){SurfacePreferences.setLive(ctx,g,it);liveChoices=liveChoices+(g to it)}
    }
   }
   SettingsFootnote("關閉的項目仍會照常通知，只是不佔用狀態列膠囊。")
   GlassOutlinedButton(onClick={
    liveNote=if(io.atmos.weather.notifications.LiveUpdates.sendTest(ctx))"已送出一分鐘的示範倒數，請下拉通知或查看狀態列。" else "無法送出測試通知，請確認通知已開啟。"
   },modifier=Modifier.fillMaxWidth(),enabled=live!=io.atmos.weather.notifications.LiveUpdates.Status.NOTIFICATIONS_OFF){Text("傳送測試即時動態")}
   liveNote?.let{SettingsFootnote(it)}
   Spacer(Modifier.height(10.dp))
   SettingsSectionTitle("小米超級島")
   IOSV25SettingsGroup{
    Column(Modifier.padding(horizontal=14.dp,vertical=12.dp)){
     TextBesideTrailing(Modifier.fillMaxWidth(),text={Text("裝置支援",color=palette.onSurface,fontSize=16.sp)}){
      Text(when(capability){null->"檢查中";XiaomiFocusBridge.Availability.ENABLED->"已啟用";XiaomiFocusBridge.Availability.NOT_XIAOMI->"非小米裝置";XiaomiFocusBridge.Availability.UNSUPPORTED->"系統不支援";else->"尚未授權"},
       color=palette.onSurfaceVariant,fontSize=15.sp)
     }
     Text(when(capability){null->"正在檢查裝置相容性";XiaomiFocusBridge.Availability.ENABLED->"系統協定 $protocol";XiaomiFocusBridge.Availability.NOT_XIAOMI->"此裝置使用通知與 App 響鈴介面";XiaomiFocusBridge.Availability.UNSUPPORTED->"此系統版本未提供相容的超級島協定";else->"系統尚未授權此 App 的焦點通知"},
      color=palette.onSurfaceVariant,fontSize=14.sp)
    };GlassDivider()
    GlassToggle("鬧鐘與天氣詳細資訊","在島上附加最新的天氣快取",weather){weather=it;p.edit().putBoolean("island_weather_details",it).apply()}
   }
   SettingsSectionTitle("要顯示在超級島的事件")
   IOSV25SettingsGroup{
    SurfacePreferences.Group.entries.filter{it.island}.forEachIndexed{i,g->
     if(i>0)GlassDivider()
     GlassToggle(g.title,g.note,islandChoices[g]!=false){SurfacePreferences.setIsland(ctx,g,it);islandChoices=islandChoices+(g to it)}
    }
   }
   GlassOutlinedButton(onClick={ctx.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,ctx.packageName))},modifier=Modifier.fillMaxWidth()){Text("開啟系統通知設定")}
   SettingsFootnote("超級島的展開、動畫與顯示由小米系統管理；未授權或不支援的裝置會改用一般通知，內容不會遺漏。")
   Spacer(Modifier.height(100.dp))
  }
 }
}


/** 小工具外觀: card style, colour, opacity, text colour and the buddy, with a live preview on a sample wallpaper. */
@Composable private fun WidgetLookSettings() {
 val ctx=LocalContext.current;val palette=MaterialTheme.colorScheme
 var look by remember{mutableStateOf(io.atmos.weather.widgets.WidgetStyle.read(ctx))}
 fun set(v:io.atmos.weather.widgets.WidgetStyle.Settings){look=v;io.atmos.weather.widgets.WidgetStyle.save(ctx,v)}
 val W=io.atmos.weather.widgets.WidgetStyle
 // Preview: a sample wallpaper with a small card drawn the chosen way.
 Box(Modifier.fillMaxWidth().height(150.dp).clip(RoundedCornerShape(24.dp))
  .background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(androidx.compose.ui.graphics.Color(0xFF3B5BA9),androidx.compose.ui.graphics.Color(0xFFE38A7A),androidx.compose.ui.graphics.Color(0xFFF3C77A)))),
  contentAlignment=Alignment.Center){
  val card=when(look.mode){
   LookMode.SOLID->androidx.compose.ui.graphics.Color(look.color).copy(alpha=look.alpha)
   LookMode.CLEAR->androidx.compose.ui.graphics.Color.Transparent
   LookMode.GLASS->androidx.compose.ui.graphics.Color.White.copy(alpha=.28f)
   LookMode.AUTO->androidx.compose.ui.graphics.Color(0xFF4F86D9)}
  val pal=W.palette(look,true,0)
  val ink=if(look.mode==LookMode.SOLID||look.mode==LookMode.CLEAR)androidx.compose.ui.graphics.Color(pal.ink) else androidx.compose.ui.graphics.Color.White
  Row(Modifier.width(230.dp).height(100.dp).clip(RoundedCornerShape(22.dp)).background(card).padding(14.dp),
   verticalAlignment=Alignment.CenterVertically){
   Column(Modifier.weight(1f)){
    Text("24°",color=ink,fontSize=34.sp,fontWeight=FontWeight.Light)
    Text("晴時多雲 · 臺北",color=ink.copy(alpha=.85f),fontSize=14.sp)
   }
   if(look.buddy)androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(io.atmos.weather.R.drawable.buddy_vector_still_sun_day),null,Modifier.size(64.dp))
  }
 }
 IOSV25SettingsGroup{
  Column(Modifier.padding(horizontal=14.dp,vertical=12.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
   Text("背景",color=palette.onSurface,fontSize=16.sp)
   IOSSegmentedControl(LookMode.entries.map{it.label},look.mode.ordinal,{set(look.copy(mode=LookMode.entries[it]))})
   if(look.mode==LookMode.SOLID){
    Text("顏色",color=palette.onSurface,fontSize=16.sp)
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(10.dp)){
     (W.COLORS+AppThemeColors.saved.primaryArgb.toInt()).forEach{c->
      val on=look.color==c
      Box(Modifier.size(38.dp).clip(CircleShape).background(androidx.compose.ui.graphics.Color(c))
       .border(if(on)3.dp else 1.dp,if(on)palette.primary else palette.outlineVariant,CircleShape)
       .clickable(onClickLabel="選擇這個顏色"){set(look.copy(color=c))})
     }
    }
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
     Text("不透明度",color=palette.onSurface,fontSize=16.sp);Text("${(look.alpha*100).roundToInt()}%",color=palette.onSurfaceVariant,fontSize=15.sp)
    }
    GlassSlider(look.alpha,{look=look.copy(alpha=it)},Modifier.fillMaxWidth(),valueRange=.15f..1f,onValueChangeFinished={set(look)})
   }
   if(look.mode==LookMode.SOLID||look.mode==LookMode.CLEAR){
    Text("文字顏色",color=palette.onSurface,fontSize=16.sp)
    IOSSegmentedControl(LookInk.entries.map{it.label},look.ink.ordinal,{set(look.copy(ink=LookInk.entries[it]))})
   }
  };GlassDivider()
  GlassToggle("顯示 Q 版夥伴","關閉後改顯示天氣圖示",look.buddy){set(look.copy(buddy=it))}
 }
 Text(if(look.mode==LookMode.CLEAR)"透明模式只顯示內容，文字會加上柔和陰影，在任何桌布上都看得清楚。" else "自動會依每款小工具與當下天空變換顏色；磨砂玻璃與純色則套用到所有小工具。",
  color=palette.onSurfaceVariant,fontSize=14.sp)
}

/** 鎖定畫面的天氣狀態: when it shows, what the chip says, the rain threshold and privacy. */
@Composable private fun LockScreenStatusSettings(){
 val ctx=LocalContext.current;val palette=MaterialTheme.colorScheme
 var st by remember{mutableStateOf(io.atmos.weather.notifications.LiveStatus.Prefs.read(ctx))}
 fun set(v:io.atmos.weather.notifications.LiveStatus.Prefs.Settings){st=v;io.atmos.weather.notifications.LiveStatus.Prefs.save(ctx,v)}
 IOSV25SettingsGroup{
  Column(Modifier.padding(horizontal=14.dp,vertical=12.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
   Text("何時顯示",color=palette.onSurface,fontSize=16.sp)
   GlassChoiceGroup(io.atmos.weather.notifications.LiveStatus.Prefs.Mode.entries.map{it.label},st.mode.ordinal,{set(st.copy(mode=io.atmos.weather.notifications.LiveStatus.Prefs.Mode.entries[it]))})
   Text(when(st.mode){io.atmos.weather.notifications.LiveStatus.Prefs.Mode.OFF->"不顯示天氣狀態（地震速報、駕車等仍照常）"
    io.atmos.weather.notifications.LiveStatus.Prefs.Mode.EVENTS->"只有警特報生效或快下雨時才出現"
    else->"沒事時也在鎖定畫面與狀態列顯示目前天氣，有事時改顯示那件事"},color=palette.onSurfaceVariant,fontSize=14.sp)
  };GlassDivider()
  Column(Modifier.padding(horizontal=14.dp,vertical=12.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
   Text("膠囊顯示",color=palette.onSurface,fontSize=16.sp)
   GlassChoiceGroup(io.atmos.weather.notifications.LiveStatus.Prefs.Chip.entries.map{it.label},st.chip.ordinal,{set(st.copy(chip=io.atmos.weather.notifications.LiveStatus.Prefs.Chip.entries[it]))})
  };GlassDivider()
  Column(Modifier.padding(horizontal=14.dp,vertical=12.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
   Text("降雨提醒門檻：${st.rainAt}%",color=palette.onSurface,fontSize=16.sp)
   GlassSlider(st.rainAt.toFloat(),{st=st.copy(rainAt=(it/10).roundToInt()*10)},Modifier.fillMaxWidth(),valueRange=30f..90f,steps=5,onValueChangeFinished={set(st)})
   Text("提前多久：${if(st.lookahead==0)"即將下雨" else "${st.lookahead+1} 小時內"}",color=palette.onSurface,fontSize=16.sp)
   GlassSlider(st.lookahead.toFloat(),{st=st.copy(lookahead=it.roundToInt())},Modifier.fillMaxWidth(),valueRange=0f..5f,steps=4,onValueChangeFinished={set(st)})
  };GlassDivider()
  GlassToggle("顯示地點","關閉後鎖定畫面不會出現你所在的區域",st.showPlace){set(st.copy(showPlace=it))};GlassDivider()
  GlassToggle("「今天不再顯示」按鈕","在通知上提供今天先隱藏的按鈕",st.snoozeButton){set(st.copy(snoozeButton=it))}
 }
}

/** 小工具進階自訂: every option of [io.atmos.weather.widgets.WidgetCustom], grouped like iOS. */
@Composable private fun WidgetCustomSettings(){
 val ctx=LocalContext.current;val palette=MaterialTheme.colorScheme
 var c by remember{mutableStateOf(io.atmos.weather.widgets.WidgetCustom.read(ctx))}
 fun set(v:io.atmos.weather.widgets.WidgetCustom.Settings){c=v;io.atmos.weather.widgets.WidgetCustom.save(ctx,v)}
 @Composable fun <E:Enum<E>> pick(title:String,all:List<E>,cur:E,label:(E)->String,onPick:(E)->Unit){
  Column(Modifier.padding(horizontal=14.dp,vertical=10.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
   Text(title,color=palette.onSurface,fontSize=16.sp)
   @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
   androidx.compose.foundation.layout.FlowRow(horizontalArrangement=Arrangement.spacedBy(8.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
    all.forEach{e->io.atmos.weather.life.GlassChip(label(e),e==cur){onPick(e)}}
   }
  }
 }
 IOSV25SettingsGroup{
  pick("背景",io.atmos.weather.widgets.WidgetCustom.Backdrop.entries,c.backdrop,{it.label}){set(c.copy(backdrop=it))};GlassDivider()
  pick("強調色（溫度曲線）",io.atmos.weather.widgets.WidgetCustom.Accent.entries,c.accent,{it.label}){set(c.copy(accent=it))};GlassDivider()
  pick("數字字型",io.atmos.weather.widgets.WidgetCustom.NumberFont.entries,c.numbers,{it.label}){set(c.copy(numbers=it))};GlassDivider()
  pick("圓角",io.atmos.weather.widgets.WidgetCustom.Corner.entries,c.corner,{it.label}){set(c.copy(corner=it))};GlassDivider()
  Column(Modifier.padding(horizontal=14.dp,vertical=10.dp)){
   Text("背景加暗：${(c.dim*100).roundToInt()}%",color=palette.onSurface,fontSize=16.sp)
   GlassSlider(c.dim,{c=c.copy(dim=it)},Modifier.fillMaxWidth(),valueRange=0f..0.6f,steps=5,onValueChangeFinished={set(c)})
  };GlassDivider()
  GlassToggle("文字陰影","在亮色桌布上更好讀",c.shadow){set(c.copy(shadow=it))}
 }
 SettingsSectionTitle("逐時天氣的內容")
 IOSV25SettingsGroup{
  Column(Modifier.padding(horizontal=14.dp,vertical=10.dp)){
   Text("顯示幾個小時：${c.hours}",color=palette.onSurface,fontSize=16.sp)
   GlassSlider(c.hours.toFloat(),{c=c.copy(hours=it.roundToInt())},Modifier.fillMaxWidth(),valueRange=3f..8f,steps=4,onValueChangeFinished={set(c)})
  };GlassDivider()
  GlassToggle("地點名稱","",c.showCity){set(c.copy(showCity=it))};GlassDivider()
  GlassToggle("天氣描述","",c.showCondition){set(c.copy(showCondition=it))};GlassDivider()
  GlassToggle("體感溫度","",c.showFeels){set(c.copy(showFeels=it))};GlassDivider()
  GlassToggle("溫度曲線","",c.showCurve){set(c.copy(showCurve=it))};GlassDivider()
  GlassToggle("每小時圖示","",c.showGlyphs){set(c.copy(showGlyphs=it))};GlassDivider()
  GlassToggle("降雨機率","",c.showRain){set(c.copy(showRain=it))};GlassDivider()
  GlassToggle("更新時間","",c.showUpdated){set(c.copy(showUpdated=it))}
 }
 SettingsSectionTitle("時鐘與夥伴")
 IOSV25SettingsGroup{
  pick("時間格式",io.atmos.weather.widgets.WidgetCustom.Clock.entries,c.clock,{it.label}){set(c.copy(clock=it))};GlassDivider()
  Column(Modifier.padding(horizontal=14.dp,vertical=10.dp)){
   Text("時鐘大小：${(c.clockScale*100).roundToInt()}%",color=palette.onSurface,fontSize=16.sp)
   GlassSlider(c.clockScale,{c=c.copy(clockScale=it)},Modifier.fillMaxWidth(),valueRange=.8f..1.5f,steps=6,onValueChangeFinished={set(c)})
  };GlassDivider()
  GlassToggle("顯示日期","",c.showDate){set(c.copy(showDate=it))};GlassDivider()
  pick("夥伴大小",io.atmos.weather.widgets.WidgetCustom.BuddySize.entries,c.buddySize,{it.label}){set(c.copy(buddySize=it))};GlassDivider()
  pick("夥伴位置",io.atmos.weather.widgets.WidgetCustom.Side.entries,c.buddySide,{it.label}){set(c.copy(buddySide=it))};GlassDivider()
  pick("點小工具時",io.atmos.weather.widgets.WidgetCustom.Tap.entries,c.tap,{it.label}){set(c.copy(tap=it))}
 }
 SettingsSectionTitle("鎖定畫面與隱私")
 IOSV25SettingsGroup{
  pick("鬧鐘與事項名稱",io.atmos.weather.widgets.WidgetCustom.Privacy.entries,c.hidePersonal,{it.label}){set(c.copy(hidePersonal=it))};GlassDivider()
  pick("地點",io.atmos.weather.widgets.WidgetCustom.Privacy.entries,c.hidePlace,{it.label}){set(c.copy(hidePlace=it))};GlassDivider()
  Column(Modifier.padding(horizontal=14.dp,vertical=10.dp)){
   Text("自訂一句話",color=palette.onSurface,fontSize=16.sp)
   androidx.compose.material3.OutlinedTextField(c.note,{c=c.copy(note=it.take(40))},Modifier.fillMaxWidth(),singleLine=true,
    placeholder={Text("例如：出門記得帶鑰匙",color=palette.onSurfaceVariant,fontSize=15.sp)})
   GlassOutlinedButton(onClick={set(c)},modifier=Modifier.padding(top=6.dp)){Text("套用")}
  }
 }
 SettingsFootnote("Android 16 起，Pixel 等原生 Android 手機可以把小工具放到鎖定畫面：thinn-khì 的每款小工具都能放，放在鎖定畫面時會依上面的設定隱藏私人內容。小米、OPPO 等自訂系統的鎖定畫面由各品牌管理，可用「動態島與即時動態」裡的鎖定畫面天氣狀態代替。")
}

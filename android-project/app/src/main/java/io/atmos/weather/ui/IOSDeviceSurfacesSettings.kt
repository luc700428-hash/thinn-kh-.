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
import io.atmos.weather.notifications.XiaomiFocusBridge
import io.atmos.weather.widgets.WidgetSync
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
@Composable fun IOSDeviceSurfacesSettings(onBack:()->Unit){
 val ctx=LocalContext.current;val p=remember{ctx.getSharedPreferences("thinn_settings",Context.MODE_PRIVATE)};val palette=MaterialTheme.colorScheme
 var motion by remember{mutableStateOf(p.getBoolean("widget_motion_enabled",true))};var stamp by remember{mutableStateOf(p.getBoolean("widget_show_updated",true))};var agenda by remember{mutableStateOf(p.getBoolean("widget_show_agenda",true))};var weather by remember{mutableStateOf(p.getBoolean("island_weather_details",true))}
 var capability by remember{mutableStateOf<XiaomiFocusBridge.Availability?>(null)};var protocol by remember{mutableIntStateOf(0)}
 var widgetText by remember{mutableFloatStateOf(io.atmos.weather.widgets.WidgetTypography.read(ctx))}
 LaunchedEffect(Unit){withContext(Dispatchers.IO){XiaomiFocusBridge.availability(ctx) to XiaomiFocusBridge.protocol(ctx)}.let{capability=it.first;protocol=it.second}}
 fun changed(key:String,value:Boolean){p.edit().putBoolean(key,value).apply();WidgetSync.refreshCached(ctx)}
 Column(Modifier.fillMaxSize().background(palette.background).statusBarsPadding().navigationBarsPadding()){
  IOSSettingsHeader("小工具與動態島",onBack)
  Column(Modifier.fillMaxSize().appleBouncingScroll().verticalScroll(rememberScrollState()).padding(16.dp),verticalArrangement=Arrangement.spacedBy(20.dp)){
   Text("小工具外觀",color=palette.onSurfaceVariant,fontSize=14.sp)
   WidgetLookSettings()
   Text("桌面小工具",color=palette.onSurfaceVariant,fontSize=14.sp)
   IOSV25SettingsGroup{
    Column(Modifier.padding(horizontal=14.dp,vertical=12.dp)) {
     Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
      Text("小工具字體大小",color=palette.onSurface,fontSize=16.sp)
      Text("${(widgetText*100).roundToInt()}%",color=palette.onSurfaceVariant,fontSize=15.sp)
     }
     Text("天氣夥伴  21°",fontSize=(24f*widgetText).sp,lineHeight=(32f*widgetText).sp,color=palette.onSurface,modifier=Modifier.fillMaxWidth().padding(vertical=12.dp))
     GlassSlider(widgetText,{widgetText=it},Modifier.fillMaxWidth(),valueRange=.8f..1.6f,steps=7,
      onValueChangeFinished={io.atmos.weather.widgets.WidgetTypography.save(ctx,widgetText)})
     Text("僅套用桌面小工具",color=palette.onSurfaceVariant,fontSize=14.sp)
    };GlassDivider()
    GlassToggle("動態天氣圖示","配合桌面、省電與減少動態效果設定",motion){motion=it;changed("widget_motion_enabled",it)};GlassDivider()
    GlassToggle("顯示資料時間","保留快取及過期狀態",stamp){stamp=it;changed("widget_show_updated",it)};GlassDivider()
    GlassToggle("顯示即將到來的事項","天氣時鐘版面中的下一個私人事項",agenda){agenda=it;changed("widget_show_agenda",it)}
   }
   Text("長按桌面加入小工具，共有五款 Q 版夥伴：天氣、時鐘、一週預報、出門小幫手、地震安心。可從 2×2 拉到 10×10，放得越大顯示越多資訊。",color=palette.onSurfaceVariant,fontSize=14.sp)
   Text("天氣夥伴會隨日夜變換角色，搭配自然漂浮、眨眼、視線與雨滴水花。動畫會配合桌面與省電設定。",color=palette.onSurfaceVariant,fontSize=14.sp)
   GlassButton(onClick={WidgetSync.refreshCached(ctx)},modifier=Modifier.fillMaxWidth()){Text("讓天氣夥伴換個表情")}
   GlassButton(onClick={WidgetSync.request(ctx)},modifier=Modifier.fillMaxWidth()){Text("同步桌面天氣")}
   Text("即時動態（Live Updates）",color=palette.onSurfaceVariant,fontSize=14.sp)
   var live by remember{mutableStateOf(io.atmos.weather.notifications.LiveUpdates.status(ctx))}
   var liveNote by remember{mutableStateOf<String?>(null)}
   val owner=androidx.lifecycle.compose.LocalLifecycleOwner.current
   DisposableEffect(owner){val o=androidx.lifecycle.LifecycleEventObserver{_,e->if(e==androidx.lifecycle.Lifecycle.Event.ON_RESUME)live=io.atmos.weather.notifications.LiveUpdates.status(ctx)}
    owner.lifecycle.addObserver(o);onDispose{owner.lifecycle.removeObserver(o)}}
   IOSV25SettingsGroup{
    Column(Modifier.padding(horizontal=14.dp,vertical=12.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
     Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
      Text("狀態列即時動態",color=palette.onSurface,fontSize=16.sp)
      Text(when(live){
       io.atmos.weather.notifications.LiveUpdates.Status.ON->"已開啟"
       io.atmos.weather.notifications.LiveUpdates.Status.OFF->"已關閉"
       io.atmos.weather.notifications.LiveUpdates.Status.NOTIFICATIONS_OFF->"通知已關閉"
       io.atmos.weather.notifications.LiveUpdates.Status.ONGOING_ONLY->"以常駐通知顯示"
      },color=palette.onSurfaceVariant,fontSize=15.sp)
     }
     Text(when(live){
      io.atmos.weather.notifications.LiveUpdates.Status.NOTIFICATIONS_OFF->"這支裝置目前關閉了 thinn-khì 的通知，即時動態與其他提醒都無法顯示。請先開啟通知。"
      io.atmos.weather.notifications.LiveUpdates.Status.ONGOING_ONLY->"這台裝置的系統（Android ${android.os.Build.VERSION.RELEASE}${if(android.os.Build.VERSION.SDK_INT>=36)"，廠商版本未提供即時動態" else ""}）沒有狀態列即時動態，相同內容會以置頂常駐通知即時更新，功能不受影響。"
      else->"軟體更新下載、地震速報倒數、即將下雨、計時器與鬧鐘稍後提醒，會以狀態列膠囊與鎖定畫面卡片即時更新。"
     },color=palette.onSurfaceVariant,fontSize=14.sp)
    }
   }
   if(live==io.atmos.weather.notifications.LiveUpdates.Status.OFF||live==io.atmos.weather.notifications.LiveUpdates.Status.NOTIFICATIONS_OFF)
    GlassOutlinedButton(onClick={
     liveNote=if(io.atmos.weather.notifications.LiveUpdates.openSettings(ctx))null else "這台裝置無法直接開啟設定頁，請到「設定 › 應用程式 › thinn-khì › 通知」開啟。"
    },modifier=Modifier.fillMaxWidth()){Text(if(live==io.atmos.weather.notifications.LiveUpdates.Status.OFF)"開啟即時動態" else "開啟通知")}
   GlassOutlinedButton(onClick={
    liveNote=if(io.atmos.weather.notifications.LiveUpdates.sendTest(ctx))"已送出一分鐘的示範倒數，請下拉通知或查看狀態列。" else "無法送出測試通知，請確認通知已開啟。"
   },modifier=Modifier.fillMaxWidth(),enabled=live!=io.atmos.weather.notifications.LiveUpdates.Status.NOTIFICATIONS_OFF){Text("傳送測試即時動態")}
   liveNote?.let{Text(it,color=palette.onSurfaceVariant,fontSize=14.sp)}
   Text("小米超級島",color=palette.onSurfaceVariant,fontSize=14.sp)
   IOSV25SettingsGroup{GlassToggle("鬧鐘與天氣詳細資訊","僅附加有效天氣快取，保留真實標籤及操作",weather){weather=it;p.edit().putBoolean("island_weather_details",it).apply()}}
   Text(when(capability){null->"正在檢查裝置相容性";XiaomiFocusBridge.Availability.ENABLED->"已啟用 · 系統協定 $protocol";XiaomiFocusBridge.Availability.NOT_XIAOMI->"此裝置使用通知與 App 響鈴介面";XiaomiFocusBridge.Availability.UNSUPPORTED->"此系統版本未提供相容的超級島協定";else->"系統尚未授權此 App 的焦點通知"},color=palette.onSurfaceVariant,fontSize=14.sp)
   GlassOutlinedButton(onClick={ctx.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,ctx.packageName))},modifier=Modifier.fillMaxWidth()){Text("開啟通知設定")}
   Text("桌面時鐘及倒數由桌面程式更新；超級島的展開、動畫與顯示由小米系統管理。資料更新排程仍受手機背景限制影響。",color=palette.onSurfaceVariant,fontSize=14.sp)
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
 Text(if(look.mode==LookMode.CLEAR)"透明模式只顯示內容，文字會加上柔和陰影，在任何桌布上都看得清楚。" else "點一下小工具上的 Q 版夥伴可以摸摸牠，牠的心情會跟著天氣、時間和你的陪伴改變。",
  color=palette.onSurfaceVariant,fontSize=14.sp)
}

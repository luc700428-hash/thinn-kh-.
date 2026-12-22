package io.atmos.weather.alarm

import io.atmos.weather.ui.iosAppear
import io.atmos.weather.ui.iosJellyPress
import io.atmos.weather.ui.appleBouncingScroll

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.app.NotificationManager
import androidx.core.content.ContextCompat
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import io.atmos.weather.ui.AppText as Text
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import io.atmos.weather.ui.GlassIconButton as IconButton
import io.atmos.weather.ui.GlassTextButton as TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

private val ink:Color @Composable get()=MaterialTheme.colorScheme.onSurface
private val accent:Color @Composable get()=MaterialTheme.colorScheme.primary
private val days=listOf("一","二","三","四","五","六","日")

@Composable
fun WeatherAlarmPage(onClose:()->Unit) {
    val ctx=LocalContext.current
    var alarms by remember { mutableStateOf(WeatherAlarmStore.load(ctx)) }
    var editing by remember { mutableStateOf<WeatherAlarm?>(null) }
    var showEditor by remember { mutableStateOf(false) }
    var notificationAllowed by remember {
        mutableStateOf(Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(ctx,Manifest.permission.POST_NOTIFICATIONS)==PackageManager.PERMISSION_GRANTED)
    }
    val requestNotifications=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        notificationAllowed=it
    }
    val notifications=remember(ctx) {ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager}
    fun update(value:List<WeatherAlarm>) {
        val before=alarms.map { it.id }.toSet()
        val after=value.map { it.id }.toSet()
        (before-after).forEach { WeatherAlarmScheduler.cancel(ctx,it) }
        alarms=value.sortedWith(compareBy({it.hour},{it.minute}))
        WeatherAlarmStore.save(ctx,alarms)
        alarms.forEach { if(it.enabled) WeatherAlarmScheduler.schedule(ctx,it)
            else WeatherAlarmScheduler.cancel(ctx,it.id) }
    }
    BackHandler(enabled=showEditor) { showEditor=false }
    // The same page frame as 地震報告: a fixed centred title with the round back control, then the content.
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding().navigationBarsPadding()) {
        Box(Modifier.fillMaxWidth()) {
            io.atmos.weather.ui.IOSSettingsHeader("天氣鬧鐘",onClose)
            IconButton(onClick={editing=null;showEditor=true},modifier=Modifier.align(Alignment.CenterEnd).padding(end=8.dp)) {Icon(Icons.Rounded.Add,io.atmos.weather.ui.trd("新增鬧鐘"),tint=accent)}
        }
    Column(Modifier.weight(1f).appleBouncingScroll().verticalScroll(rememberScrollState())
        .padding(horizontal=16.dp).padding(top=6.dp,bottom=24.dp).widthIn(max=640.dp).align(Alignment.CenterHorizontally),
        verticalArrangement=Arrangement.spacedBy(12.dp)) {
        // The ringing screen pops over other apps only with this permission (as on iOS).
        var overlayRevision by remember{mutableIntStateOf(0)}
        val lifecycle=androidx.lifecycle.compose.LocalLifecycleOwner.current
        DisposableEffect(lifecycle){val o=androidx.lifecycle.LifecycleEventObserver{_,e->if(e==androidx.lifecycle.Lifecycle.Event.ON_RESUME)overlayRevision++}
            lifecycle.lifecycle.addObserver(o);onDispose{lifecycle.lifecycle.removeObserver(o)}}
        val overlay=remember(overlayRevision){runCatching{Settings.canDrawOverlays(ctx)}.getOrDefault(false)}
        val exact=remember(overlayRevision){WeatherAlarmScheduler.canBeExact(ctx)}
        val fullScreen=remember(overlayRevision){Build.VERSION.SDK_INT<34||notifications.canUseFullScreenIntent()}
        // Hero: the next alarm and how long until it, in a sunrise sky.
        val now=java.time.ZonedDateTime.now()
        val next=alarms.filter{it.enabled}.mapNotNull{a->WeatherAlarmTime.next(a,now)?.let{a to it}}.minByOrNull{it.second}
        AlarmHero(next,now.toInstant()) {editing=null;showEditor=true}
        // Everything the alarm still needs, in one card, each with its own button.
        val fixes=buildList<Triple<androidx.compose.ui.graphics.vector.ImageVector,Pair<String,String>,()->Unit>> {
            if(!exact)add(Triple(Icons.Rounded.Timer,"準時響鈴" to "開啟「精確鬧鐘」，才不會延遲",{
                runCatching{ctx.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,android.net.Uri.parse("package:${ctx.packageName}")))}
                    .onFailure{android.widget.Toast.makeText(ctx,"無法開啟精確鬧鐘權限設定",android.widget.Toast.LENGTH_SHORT).show()};Unit}))
            if(Build.VERSION.SDK_INT>=33&&!notificationAllowed)add(Triple(Icons.Rounded.NotificationsActive,"鬧鐘通知" to "允許通知，才看得到響鈴畫面",{
                requestNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)}))
            if(!fullScreen)add(Triple(Icons.Rounded.Fullscreen,"全螢幕響鈴" to "鎖定畫面也能顯示完整響鈴畫面",{
                runCatching{ctx.startActivity(Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,android.net.Uri.parse("package:${ctx.packageName}")))}
                    .onFailure{android.widget.Toast.makeText(ctx,"無法開啟全螢幕通知設定",android.widget.Toast.LENGTH_SHORT).show()};Unit}))
            if(!overlay&&alarms.isNotEmpty())add(Triple(Icons.Rounded.Layers,"直接跳出" to "使用其他 App 時也直接跳出響鈴畫面",{
                runCatching{ctx.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,android.net.Uri.parse("package:${ctx.packageName}")))};Unit}))
        }
        if(fixes.isNotEmpty()) Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(MaterialTheme.colorScheme.surface).padding(vertical=6.dp)) {
            Text("讓鬧鐘一定響",color=ink,fontSize=16.sp,fontWeight=FontWeight.SemiBold,modifier=Modifier.padding(horizontal=16.dp,vertical=8.dp))
            fixes.forEachIndexed{i,(icon,t,go)->
                if(i>0)Box(Modifier.padding(start=60.dp).fillMaxWidth().height(.5.dp).background(ink.copy(alpha=.1f)))
                Row(Modifier.fillMaxWidth().padding(horizontal=16.dp,vertical=10.dp),verticalAlignment=Alignment.CenterVertically) {
                    Box(Modifier.size(32.dp).clip(RoundedCornerShape(9.dp)).background(Color(0xFFFF9500)),contentAlignment=Alignment.Center){Icon(icon,null,tint=Color.White,modifier=Modifier.size(19.dp))}
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(t.first,color=ink,fontSize=16.sp,fontWeight=FontWeight.Medium)
                        Text(t.second,color=MaterialTheme.colorScheme.onSurfaceVariant,fontSize=14.sp,lineHeight=19.sp)
                    }
                    Spacer(Modifier.width(8.dp))
                    Text("開啟",color=MaterialTheme.colorScheme.onPrimary,fontSize=14.sp,fontWeight=FontWeight.SemiBold,modifier=Modifier.iosJellyPress().clip(RoundedCornerShape(99.dp))
                        .background(accent).clickable(onClick=go).padding(horizontal=14.dp,vertical=7.dp))
                }
            }
        }
        if(alarms.isNotEmpty())Text("鬧鐘",color=ink,fontSize=20.sp,fontWeight=FontWeight.Bold,modifier=Modifier.padding(top=4.dp,start=4.dp))
        alarms.forEachIndexed { alarmIndex,a -> AlarmRow(a,Modifier.iosAppear(alarmIndex),{editing=a;showEditor=true}) {value->
            update(alarms.map{if(it.id==a.id)it.copy(enabled=value) else it}) } }
        Text("鬧鐘時間與重複週期只保存在這支手機。",color=MaterialTheme.colorScheme.onSurfaceVariant,fontSize=14.sp,modifier=Modifier.padding(start=4.dp))
    }
    }
    if(showEditor) R10AlarmEditor(initial=editing,onClose={showEditor=false},onDelete={a->
        update(alarms.filterNot { it.id==a.id });showEditor=false
    },onSave={a->update(alarms.filterNot { it.id==a.id }+a);showEditor=false})
}



/** The next alarm in a dawn sky: when it rings and how long until then; or the way to add the first one. */
@Composable
internal fun AlarmHero(next:Pair<WeatherAlarm,java.time.Instant>?,now:java.time.Instant,onAdd:()->Unit) {
    val p=MaterialTheme.colorScheme
    // Dawn over the field: the sun comes up on the right, the words stand on the left.
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(30.dp))) {
    io.atmos.weather.ui.PointField(Modifier.matchParentSize(),"黎明",touch=io.atmos.weather.ui.PointInk.orange,quiet=.98f,make={io.atmos.weather.ui.PointScenes.Dawn(it,io.atmos.weather.ui.PointInk.orange,io.atmos.weather.ui.PointInk.violet)})
    Column(Modifier.fillMaxWidth().padding(20.dp)) {
        Row(verticalAlignment=Alignment.CenterVertically) {
            Box(Modifier.size(36.dp).clip(RoundedCornerShape(11.dp)).background(io.atmos.weather.ui.PointInk.orange),contentAlignment=Alignment.Center) {
                Icon(Icons.Rounded.Alarm,null,tint=Color.White,modifier=Modifier.size(21.dp))
            }
            Spacer(Modifier.width(10.dp))
            Text(if(next!=null)"下一個鬧鐘" else "還沒有鬧鐘",color=p.onSurfaceVariant,fontSize=15.sp,fontWeight=FontWeight.SemiBold)
        }
        Spacer(Modifier.height(12.dp))
        if(next!=null) {
            val (a,at)=next
            val mins=java.time.Duration.between(now,at).toMinutes().coerceAtLeast(0)
            Text(String.format(Locale.TAIWAN,"%02d:%02d",a.hour,a.minute),color=p.onSurface,fontSize=56.sp,lineHeight=60.sp,fontWeight=FontWeight.Light)
            Text((if(mins>=60)"${mins/60} 小時 ${mins%60} 分鐘後響" else "$mins 分鐘後響")+(a.title.takeIf{it.isNotBlank()}?.let{" · $it"}?:""),
                color=p.onSurface,fontSize=16.sp)
            if(a.weatherVoice) Text("起床時會說今天的天氣",color=p.onSurfaceVariant,fontSize=14.sp,modifier=Modifier.padding(top=4.dp))
        } else {
            Text("醒來就知道今天的天氣",color=p.onSurface,fontSize=24.sp,fontWeight=FontWeight.Bold)
            Text("響鈴時用語音告訴你溫度、會不會下雨，還能設定重複的日子。",color=p.onSurfaceVariant,fontSize=15.sp,lineHeight=21.sp,modifier=Modifier.padding(top=4.dp))
            Spacer(Modifier.height(14.dp))
            Row(Modifier.iosJellyPress().clip(RoundedCornerShape(99.dp)).background(p.primary).clickable(onClickLabel="新增鬧鐘",onClick=onAdd)
                .padding(horizontal=18.dp,vertical=10.dp),verticalAlignment=Alignment.CenterVertically) {
                Icon(Icons.Rounded.Add,null,tint=p.onPrimary,modifier=Modifier.size(20.dp));Spacer(Modifier.width(6.dp))
                Text("新增鬧鐘",color=p.onPrimary,fontSize=16.sp,fontWeight=FontWeight.SemiBold)
            }
        }
    }
}
}

/** One alarm: the time large, its name, the week as seven small dots, and the switch. Off alarms fade. */
@Composable
private fun AlarmRow(a:WeatherAlarm,modifier:Modifier,onOpen:()->Unit,onToggle:(Boolean)->Unit) {
    val dim by androidx.compose.animation.core.animateFloatAsState(if(a.enabled)1f else .45f,label="alarm-dim")
    Row(modifier.fillMaxWidth().iosJellyPress().clip(RoundedCornerShape(22.dp)).background(MaterialTheme.colorScheme.surface)
        .clickable(onClickLabel="編輯鬧鐘",onClick=onOpen).padding(horizontal=18.dp,vertical=14.dp),verticalAlignment=Alignment.CenterVertically) {
        Column(Modifier.weight(1f).graphicsLayerAlpha(dim)) {
            Text(String.format(Locale.TAIWAN,"%02d:%02d",a.hour,a.minute),fontSize=42.sp,lineHeight=46.sp,color=ink,fontWeight=FontWeight.Light)
            Text(a.title.ifBlank{"鬧鐘"},fontSize=16.sp,color=ink,fontWeight=FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement=Arrangement.spacedBy(4.dp),verticalAlignment=Alignment.CenterVertically) {
                if(a.days.isEmpty()) Text("只響一次",fontSize=14.sp,color=MaterialTheme.colorScheme.onSurfaceVariant)
                else days.forEachIndexed{i,d->
                    val on=(i+1) in a.days
                    Box(Modifier.size(22.dp).clip(RoundedCornerShape(99.dp)).background(if(on)accent else ink.copy(alpha=.07f)),contentAlignment=Alignment.Center) {
                        Text(d,fontSize=14.sp,color=if(on)Color.White else MaterialTheme.colorScheme.onSurfaceVariant,fontWeight=if(on)FontWeight.SemiBold else FontWeight.Normal)
                    }
                }
                if(a.weatherVoice) {
                    Spacer(Modifier.width(6.dp))
                    Icon(Icons.Rounded.RecordVoiceOver,io.atmos.weather.ui.trd("起床天氣語音"),tint=accent,modifier=Modifier.size(18.dp))
                }
            }
        }
        R10Switch(checked=a.enabled,onCheckedChange=onToggle)
    }
}

private fun Modifier.graphicsLayerAlpha(a:Float)=this.then(Modifier.graphicsLayer{alpha=a})

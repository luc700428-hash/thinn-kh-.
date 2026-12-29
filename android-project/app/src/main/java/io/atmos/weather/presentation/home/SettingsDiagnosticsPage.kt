package io.atmos.weather.presentation.home
import io.atmos.weather.ui.appleBouncingScroll

import io.atmos.weather.ui.GlassOutlinedButton as OutlinedButton
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import io.atmos.weather.ui.AppText as Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.work.WorkManager
import io.atmos.weather.briefing.WeatherBriefingStore
import io.atmos.weather.briefing.WeatherBriefingScheduler
import io.atmos.weather.earthquake.ExpTechSeismicService
import io.atmos.weather.permission.PermissionGuide
import io.atmos.weather.update.UpdateCheckWorker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Directly interrogates Android/WorkManager rather than claiming a preference implies success. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsDiagnosticsPage(onClose:()->Unit) {
    val ctx=LocalContext.current
    val displayHz=io.atmos.weather.ui.rememberDisplayRefreshRate()

    val prefs=remember(ctx){ctx.getSharedPreferences("thinn_settings",Context.MODE_PRIVATE)}
    var refreshKey by remember { mutableIntStateOf(0) }
    val notifications=remember(refreshKey){PermissionGuide.canNotify(ctx)}
    val location=remember(refreshKey){PermissionGuide.hasLocation(ctx)}
    val backgroundLocation=remember(refreshKey){PermissionGuide.hasBackgroundLocation(ctx)}
    // Android 11+ answers this by opening the location page that offers 「一律允許」.
    var askedAt by remember { mutableStateOf(0L) }
    var disclose by remember { mutableStateOf(false) }
    val askBackground=androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()){ok->
        refreshKey++
        // Declined before: Android answers at once without showing anything. Open this app's
        // settings instead, where 位置 → 一律允許 can still be chosen.
        if(!ok&&android.os.SystemClock.elapsedRealtime()-askedAt<600)
            io.atmos.weather.permission.OnboardingPermissions.open(ctx,io.atmos.weather.permission.OnboardingPermissions.Item.BACKGROUND_LOCATION)
    }
    val askLocation=androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions()){refreshKey++}
    val slots=remember(refreshKey){WeatherBriefingStore.load(ctx)}
    val enabledSlots=slots.filter {it.enabled}
    val updateEnabled=remember(refreshKey){prefs.getBoolean("check_updates_automatically",true)}
    val realtime by ExpTechSeismicService.live.collectAsState()
    var workStates by remember { mutableStateOf<Map<String,String>>(emptyMap()) }
    LaunchedEffect(refreshKey) {
        workStates=withContext(Dispatchers.IO) {
            val manager=WorkManager.getInstance(ctx)
            val names=listOf("thinn_update_auto_check_4h") + (1..5).map{"thinn_weather_briefing_v154_$it"}
            names.associateWith { name ->
                try {
                    val jobs=manager.getWorkInfosForUniqueWork(name).get()
                    if(jobs.isEmpty()) "未排程" else jobs.joinToString {it.state.name}
                } catch(_:Exception) {"目前無法讀取工作狀態"}
            }
        }
    }
    io.atmos.weather.ui.WorkspacePageSheet(onDismissRequest=onClose,containerColor=MaterialTheme.colorScheme.background,contentColor=MaterialTheme.colorScheme.onSurface) {
        // The whole screen scrolls: a 720 dp cap cut the page off on tall phones, hiding the rest
        // of the list (and the 卡頓紀錄 at its foot).
        Column(Modifier.fillMaxSize().appleBouncingScroll().verticalScroll(rememberScrollState())
            .padding(horizontal=20.dp).navigationBarsPadding().padding(bottom=40.dp), verticalArrangement=Arrangement.spacedBy(12.dp)) {
            Text((if(io.atmos.weather.ui.HighRefreshWindow.highRefresh(LocalContext.current))"動畫目標 最高 %.0f Hz".format(io.atmos.weather.ui.HighRefreshWindow.topHz(androidx.compose.ui.platform.LocalView.current)) else "更新率由系統自動調整")+" · 螢幕目前 ${displayHz?.let {"%.0f".format(it)} ?: "未取得"} Hz",color=MaterialTheme.colorScheme.onSurface,fontSize=14.sp)
            io.atmos.weather.ui.IOSSettingsHeader("權限與系統健康",onClose)
            io.atmos.weather.ui.SettingsArt(io.atmos.weather.ui.SettingsArtKind.HEALTH)
            var again by remember { androidx.compose.runtime.mutableStateOf(false) }
            io.atmos.weather.ui.GlassButton(onClick={again=true},modifier=Modifier.fillMaxWidth().height(54.dp)) { Text("重新設定權限與偏好",fontSize=17.sp,fontWeight=FontWeight.SemiBold) }
            if(again) io.atmos.weather.ui.ThinnDialog({again=false;refreshKey++},androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth=false,decorFitsSystemWindows=false),adaptiveContentWidth=null) { io.atmos.weather.permission.FirstRunGuide { again=false;refreshKey++ } }
            HealthStatus("通知權限",if(notifications)"已允許" else "未允許／遭系統關閉",notifications)
            HealthStatus("定位權限",if(location)"已允許" else "未授權，定位相關資訊可能無法取得",location)
            HealthStatus("位置：一律允許",if(backgroundLocation)"已允許，App 關閉時地震速報也能用你的位置" else "目前僅在使用 App 時允許；App 關閉時，地震速報無法用你現在的位置估算",backgroundLocation)
            if(!backgroundLocation) OutlinedButton(onClick={
                if(!location) askLocation.launch(arrayOf(android.Manifest.permission.ACCESS_COARSE_LOCATION,android.Manifest.permission.ACCESS_FINE_LOCATION))
                else disclose=true
            }) { Text(if(location)"改為一律允許" else "先允許位置",fontSize=14.sp) }
            // Google Play: say what background location is for before asking.
            if(disclose) io.atmos.weather.permission.BackgroundLocationDisclosureDialog(
                onAgree={ disclose=false; askedAt=android.os.SystemClock.elapsedRealtime(); askBackground.launch(android.Manifest.permission.ACCESS_BACKGROUND_LOCATION) },
                onDecline={ disclose=false })
            HealthStatus("版本更新自動檢查",if(updateEnabled)"開啟 · " + when{workStates["thinn_update_auto_check_4h"]==null->"讀取中";workStates["thinn_update_auto_check_4h"]!!.contains("ENQUEUED")->"每 4 小時檢查";workStates["thinn_update_auto_check_4h"]!!.contains("RUNNING")->"正在檢查";else->"等待排程"} else "已停用",
                updateEnabled && workStates["thinn_update_auto_check_4h"]?.let{it.contains("ENQUEUED")||it.contains("RUNNING")}==true)
            HealthStatus("地震即時 SSE 連線",if(realtime.enabled)"EEW：${realtime.eewStatus} · RTS：${realtime.rtsStatus}" else "未啟動；需在地震中心開啟前景監測",realtime.enabled && realtime.eewStatus.contains("已連線"))
            HealthStatus("記憶體配置",io.atmos.weather.ui.tr(io.atmos.weather.MemoryRelief.tier.label)+" · %.0f GB".format(io.atmos.weather.MemoryRelief.totalRamGb),true)
            Text("智慧天氣定時通知 · ${enabledSlots.size}/5 已啟用",fontSize=16.sp,fontWeight=FontWeight.SemiBold)
            (1..5).forEach { id ->
                val slot=slots.firstOrNull{it.id==id}
                val text=if(slot==null)"未建立" else if(!slot.enabled) "已停用" else "%02d:%02d · %s".format(slot.hour,slot.minute,workStates["thinn_weather_briefing_v154_$id"]?:"讀取中")
                HealthStatus("通知 $id",text,slot?.enabled==true && workStates["thinn_weather_briefing_v154_$id"]?.contains("ENQUEUED")==true)
            }
            val crash=io.atmos.weather.CrashDiagnostics.last(ctx)
            if(!crash.isNullOrBlank()) {
                Text("上次異常結束紀錄（僅儲存本機，不自動上傳）",fontSize=16.sp,fontWeight=FontWeight.SemiBold)
                Text(crash.lineSequence().firstOrNull().orEmpty().take(180),color=MaterialTheme.colorScheme.error,fontSize=14.sp)
                OutlinedButton(onClick={
                    val clipboard=ctx.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                    clipboard.setPrimaryClip(android.content.ClipData.newPlainText("thinn-khì 崩潰紀錄",crash))
                }) { Text("複製崩潰紀錄（方便修復工具／設定頁）",fontSize=14.sp) }
            }
            // With what Android itself remembers of earlier freezes and crashes, also those the app could not write down.
            val stalls by produceState<String?>(null,refreshKey){value=withContext(Dispatchers.IO){
                val past=io.atmos.weather.CrashDiagnostics.history(ctx)
                val own=io.atmos.weather.MainThreadWatch.report(ctx)
                if(own==null&&past.isBlank())null else (own?:io.atmos.weather.MainThreadWatch.label())+(if(past.isBlank())"" else "\n\n=== Android\n\n"+past)}}
            if(!stalls.isNullOrBlank()) {
                Text("卡頓紀錄（僅儲存本機，不自動上傳）",fontSize=16.sp,fontWeight=FontWeight.SemiBold)
                Text("記錄了 ${io.atmos.weather.MainThreadWatch.count(ctx)} 次畫面停住超過 0.7 秒的情況。複製後貼給開發者，就能找出是哪裡造成卡頓。",
                    color=MaterialTheme.colorScheme.onSurfaceVariant,fontSize=14.sp)
                Row(horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick={
                        val clipboard=ctx.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                        clipboard.setPrimaryClip(android.content.ClipData.newPlainText("thinn-khì 卡頓紀錄",stalls.orEmpty()))
                    }) { Text("複製卡頓紀錄",fontSize=14.sp) }
                    OutlinedButton(onClick={io.atmos.weather.MainThreadWatch.clear(ctx);refreshKey++},danger=true) { Text("清除",fontSize=14.sp) }
                }
            }
            val graphics=io.atmos.weather.CrashDiagnostics.graphics(ctx)
            if(!graphics.isNullOrBlank()) {
                Text("玻璃效果已使用相容繪製",fontSize=16.sp,fontWeight=FontWeight.SemiBold)
                Text("上次繪製異常已保留在本機，可複製提供修復。",color=MaterialTheme.colorScheme.onSurfaceVariant,fontSize=14.sp)
                OutlinedButton(onClick={
                    val clipboard=ctx.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                    clipboard.setPrimaryClip(android.content.ClipData.newPlainText("thinn-khì 繪製紀錄",graphics))
                }) { Text("複製繪製紀錄",fontSize=14.sp) }
            }
            Row(horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick={
                    runCatching {ctx.startActivity(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        android.net.Uri.parse("package:${ctx.packageName}")))}
                }) {Text("系統權限",fontSize=14.sp)}
                OutlinedButton(onClick={
                    WeatherBriefingScheduler.reschedule(ctx)
                    UpdateCheckWorker.schedule(ctx)
                    refreshKey++
                }) {Text("重新檢查／修復排程",fontSize=14.sp)}
            }
        }
    }
}

@Composable private fun HealthStatus(title:String,detail:String,good:Boolean) {
    Row(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface,RoundedCornerShape(16.dp))
        .padding(12.dp),verticalAlignment=Alignment.CenterVertically) {
        Box(Modifier.size(9.dp).background(if(good) Color(0xFF65DAB1) else Color(0xFFFFC17E),RoundedCornerShape(8.dp)))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(title,fontSize=16.sp,color=MaterialTheme.colorScheme.onSurface,fontWeight=FontWeight.SemiBold)
            Text(detail,fontSize=14.sp,color=MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

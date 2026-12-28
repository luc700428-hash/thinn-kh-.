package io.atmos.weather

import androidx.activity.enableEdgeToEdge
import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.CancellationSignal
import kotlinx.coroutines.Job
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume
import io.atmos.weather.location.LocationLabels
import android.os.Bundle
import io.atmos.weather.domain.visual.WeatherScene
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import io.atmos.weather.domain.model.GeoPoint
import io.atmos.weather.domain.model.WeatherCity
import io.atmos.weather.presentation.home.*
import io.atmos.weather.widgets.WidgetSync
import io.atmos.weather.location.ReverseGeocoder
import io.atmos.weather.alerts.CwaAlertWorker
import io.atmos.weather.briefing.WeatherBriefingScheduler
import io.atmos.weather.update.UpdateCheckWorker
import io.atmos.weather.earthquake.EarthquakeReportWorker
import io.atmos.weather.notifications.ThinnNotificationChannels
import io.atmos.weather.permission.PermissionGuide
import io.atmos.weather.permission.FirstRunGuide
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    /** 26.1: where the finger last touched, so a page can open out of what was tapped (see TouchOrigin). */
    override fun dispatchTouchEvent(ev: android.view.MotionEvent): Boolean {
        if (ev.actionMasked == android.view.MotionEvent.ACTION_DOWN) io.atmos.weather.ui.TouchOrigin.down(ev.rawX, ev.rawY)
        return super.dispatchTouchEvent(ev)
    }

    private var locationJob: Job? = null
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        CrashDiagnostics.install(this)
        CrashDiagnostics.phase(this,"activity")
        lifecycleScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            CrashDiagnostics.collectPreviousExit(applicationContext)
            io.atmos.weather.voice.NaturalVoiceHub.retire(this@MainActivity)
        }
        // Lock-screen activation is governed by OS notification policy. Do not
        // enable wake from an exported Activity intent extra that another app can forge.
        // Transparent system bars the current way (the retired Window bar-colour setters are not used).
        enableEdgeToEdge()
        androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window,false)
        io.atmos.weather.ui.HighRefreshWindow.apply(window,window.decorView)
        ThinnNotificationChannels.ensure(this)
        // Start a foreground seismic stream only after the user has explicitly opted in.
        // Android may still deny or terminate the foreground service; never promise delivery.
        if (getSharedPreferences("thinn_seismic_v15",MODE_PRIVATE)
                .getBoolean("auto_start_realtime_on_app_open",true) &&
            PermissionGuide.canNotify(this)) {
            runCatching { io.atmos.weather.earthquake.ExpTechSeismicService.start(this) }
        }
        // Housekeeping off the main thread: scheduling, alarms, reminders and the install-source
        // check read files and talk to system services. Done here on launch, they held up the
        // first frames, which is when the app felt stuck. None of it is needed to draw the page.
        val app = applicationContext
        lifecycleScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            fun step(block: () -> Unit) { runCatching(block) }
            step { io.atmos.weather.notifications.DoNotDisturb.letThrough(app) }
            step { WidgetSync.schedule(app) }
            step { CwaAlertWorker.schedule(app) }
            step { UpdateCheckWorker.schedule(app) }
            // Installed from GitHub: say once that updates now come from Google Play.
            step { io.atmos.weather.update.PlayMove.notifyOnce(app) }
            step { EarthquakeReportWorker.schedule(app) }
            step { WeatherBriefingScheduler.reschedule(app) }
            step { io.atmos.weather.alarm.WeatherAlarmScheduler.reconcile(app) }
            // Recalculate future personal reminders after app restart / time-zone changes.
            step { io.atmos.weather.task.TaskReminderScheduler.sync(app, io.atmos.weather.task.TaskStore.load(app)) }
            step { CwaAlertWorker.checkNow(app) }
            // Speed-camera and enforcement lists: refreshed quietly on launch (≤ every 12 h).
            runCatching { io.atmos.weather.transit.SpeedCameras.refresh(app) }
        }
        setContent { io.atmos.weather.haptics.ProvideAppHaptics {
            io.atmos.weather.ui.GlassQuality.Watch()
            val vm: WeatherViewModel = viewModel(factory=WeatherViewModel.Factory(AppContainer.repository(applicationContext), applicationContext))
            // Queue runtime requests sequentially. Two simultaneous launchers may cause
            // the second system dialog to be dropped on some OEM Android variants.
            val consent = remember { getSharedPreferences("thinn_settings", MODE_PRIVATE) }
            var introComplete by remember { mutableStateOf(consent.getBoolean("v8_intro_completed",false)) }
            val notificationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
                if (granted) {
                    consent.edit().putBoolean("notification_ever_granted",true)
                        .putBoolean("notification_revoke_notice_shown",false).apply()
                    CwaAlertWorker.checkNow(this@MainActivity)
                }
            }
            val locationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { results ->
                if (results.values.any { it }) currentLocation(vm)
                else vm.setLocationFeedback(LocationPhase.DENIED,
                    "未取得定位權限；請在設定開啟權限，或改用城市搜尋。")
                if (android.os.Build.VERSION.SDK_INT >= 33 &&
                    !io.atmos.weather.permission.PermissionGuide.hasNotifications(this@MainActivity) &&
                    !consent.getBoolean("alert_permission_asked",false)) {
                    consent.edit().putBoolean("alert_permission_asked",true).apply()
                    notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
            LaunchedEffect(introComplete) {
                if (!introComplete) return@LaunchedEffect
                val hasLocation=io.atmos.weather.permission.PermissionGuide.hasLocation(this@MainActivity)
                val lastId=getSharedPreferences("atmos_settings", MODE_PRIVATE).getString("city_id",null)
                // GPS is always the homepage source on launch when permission is granted.
                if (hasLocation) currentLocation(vm)
                if (!hasLocation && !consent.getBoolean("location_permission_asked",false)) {
                    consent.edit().putBoolean("location_permission_asked",true).apply()
                    locationLauncher.launch(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION,Manifest.permission.ACCESS_FINE_LOCATION))
                } else if (android.os.Build.VERSION.SDK_INT >= 33 &&
                    !io.atmos.weather.permission.PermissionGuide.hasNotifications(this@MainActivity) &&
                    !consent.getBoolean("alert_permission_asked",false)) {
                    consent.edit().putBoolean("alert_permission_asked",true).apply()
                    notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
            // Presentation tree only. Does not change WeatherViewModel or app state.
            io.atmos.weather.ui.ThinnAppTheme {
            io.atmos.weather.ui.AdaptiveWindowProvider {
            if (!introComplete) FirstRunGuide(onContinue={
                consent.edit().putBoolean("v8_intro_completed",true).apply()
                // What was skipped in the checklist is not asked again straight away.
                io.atmos.weather.permission.PermissionPrompt.snooze(this, io.atmos.weather.permission.PermissionPrompt.missing(this))
                introComplete = true
            }) else WeatherHomeScreen(viewModel=vm, onLocate={
                if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                    ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) currentLocation(vm)
                else {
                    vm.setLocationFeedback(LocationPhase.PERMISSION,"正在等待定位權限…")
                    locationLauncher.launch(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION,Manifest.permission.ACCESS_FINE_LOCATION))
                }
            })
            // Something the alerts need is off: a sheet asks for it (see PermissionPrompt).
            if (introComplete) io.atmos.weather.permission.PermissionPromptHost()
            io.atmos.weather.festival.FestivalOverlay(host=true)
            io.atmos.weather.earthquake.SeismicForegroundAlertHost()
            // 一鏡到底: pages that had a window of their own are drawn here on their way home.
            io.atmos.weather.ui.PagesComingHome()
            } // Current resizable app window; no physical-tablet or pixel-ratio flag.
            } // ThinnAppTheme
        }
}
        // Brand entry film over the already-running app. Alerts, alarms and deep links skip it.
        io.atmos.weather.ui.AppIntro.attachIfAppropriate(this,intent,savedInstanceState)
        CrashDiagnostics.phase(this,"content")
        // After the first frame has been drawn, and once more when the page has answered for a while.
        window.decorView.let { view -> view.post { view.postOnAnimation { view.postOnAnimation {
            CrashDiagnostics.phase(this,"first frame"); view.postDelayed({ CrashDiagnostics.phase(this,"running") }, 5_000L) } } } }
    }
    override fun onResume() {
        super.onResume()
        io.atmos.weather.ui.DecorFrames.updateFor(this)
        // A widget set to 「立即更新」 opens the app with this extra: refresh, then forget it.
        // A rain notification opens 即時通知.
        if (intent?.getBooleanExtra("open_live", false) == true) {
            intent?.removeExtra("open_live")
            io.atmos.weather.alerts.LiveNotices.openRequested = true
        }
        if (intent?.getBooleanExtra("widget_refresh", false) == true) {
            intent?.removeExtra("widget_refresh")
            runCatching { io.atmos.weather.widgets.WidgetSync.request(this) }
        }
        // Opening the app is a visit for the Q buddy's 心情引擎.
        runCatching { io.atmos.weather.widgets.BuddyMood.visit(this) }
        // Samsung resets 全螢幕通知 on every update: the permission sheet comes up at once to switch it back on.
        if (io.atmos.weather.permission.FullScreenGuard.onResume(this)) {
            io.atmos.weather.permission.FullScreenGuard.acknowledge(this)
            io.atmos.weather.permission.PermissionPrompt.forced = true
        }
        val prefs = getSharedPreferences("thinn_settings", MODE_PRIVATE)
        val nowAllowed = io.atmos.weather.permission.PermissionGuide.canNotify(this)
        val locationAllowed = io.atmos.weather.permission.PermissionGuide.hasLocation(this)
        if (locationAllowed && !prefs.getBoolean("location_ever_granted",false)) {
            prefs.edit().putBoolean("location_ever_granted",true).apply()
        }
        if (locationAllowed) prefs.edit().putBoolean("location_revoke_notice_shown",false).apply()
        if (!locationAllowed && prefs.getBoolean("location_ever_granted",false) &&
            !prefs.getBoolean("location_revoke_notice_shown",false)) {
            android.widget.Toast.makeText(this,
                "thinn-khì 定位權限已關閉；可從設定重新開啟定位天氣。",
                android.widget.Toast.LENGTH_LONG).show()
            prefs.edit().putBoolean("location_revoke_notice_shown",true).apply()
        }
        if (nowAllowed && !prefs.getBoolean("notification_ever_granted", false)) {
            prefs.edit().putBoolean("notification_ever_granted", true).apply()
        }
        if (nowAllowed) prefs.edit().putBoolean("notification_revoke_notice_shown",false).apply()
        if (!nowAllowed && prefs.getBoolean("notification_ever_granted", false) &&
            !prefs.getBoolean("notification_revoke_notice_shown", false)) {
            android.widget.Toast.makeText(this,
                "thinn-khì 通知權限已關閉，天氣特報提醒可能無法送達；可到設定重新開啟。",
                android.widget.Toast.LENGTH_LONG).show()
            prefs.edit().putBoolean("notification_revoke_notice_shown",true).apply()
        }
    }

    /** Android 12+ location lookup with cancellation, a timeout, and visible error states. */
    @SuppressLint("MissingPermission")
    private fun currentLocation(vm: WeatherViewModel) {
        locationJob?.cancel()
        if (!PermissionGuide.hasLocation(this)) {
            vm.setLocationFeedback(LocationPhase.DENIED,"缺少定位權限，請允許位置存取後再試。")
            return
        }
        val manager = getSystemService(LOCATION_SERVICE) as LocationManager
        val available = manager.getProviders(true)
        val preferred = listOf(
            LocationManager.FUSED_PROVIDER,
            LocationManager.NETWORK_PROVIDER,
            LocationManager.GPS_PROVIDER
        ).filter { it in available }
        if (preferred.isEmpty()) {
            vm.setLocationFeedback(LocationPhase.DISABLED,"手機定位服務已關閉，請先開啟定位功能。")
            return
        }
        vm.setLocationFeedback(LocationPhase.LOCATING,"正在取得 GPS 位置…")
        locationJob = lifecycleScope.launch {
            try {
                // Every provider request has a deadline; slow GPS must not leave an infinite spinner.
                var fix: Location? = null
                for ((index, provider) in preferred.withIndex()) {
                    vm.setLocationFeedback(LocationPhase.LOCATING,
                        if (index == 0) "正在取得 GPS 位置…" else "正在使用其他定位方式嘗試…")
                    fix = withTimeoutOrNull(if (index==0) 12_000L else 5_000L) {
                        readOneLocation(manager, provider)
                    }
                    if (fix != null) break
                }
                var recent = false
                if (fix == null) {
                    fix = available.mapNotNull { provider ->
                        try { manager.getLastKnownLocation(provider) } catch (_: SecurityException) { null }
                    }.filter {
                        val age = System.currentTimeMillis() - it.time
                        age in 0L..600_000L
                    }.maxByOrNull { it.time }
                    recent = fix != null
                }
                val coordinate = fix ?: run {
                    vm.setLocationFeedback(LocationPhase.ERROR,
                        "無法取得目前位置。請到空曠處、檢查 GPS 與網路後重試。")
                    return@launch
                }
                vm.setLocationFeedback(LocationPhase.GEOCODING,"定位完成，正在辨識縣市與鄉鎮地名…")
                val point = GeoPoint(coordinate.latitude, coordinate.longitude)
                val label = withTimeoutOrNull(8_000L) {
                    ReverseGeocoder.resolve(applicationContext, point)
                } ?: LocationLabels.fallback(point)
                vm.useGpsCity(WeatherCity("gps", label, point), recent)
            } catch (_: SecurityException) {
                vm.setLocationFeedback(LocationPhase.DENIED,"定位權限已被關閉，請至系統設定重新授權。")
            } catch (cancel: kotlinx.coroutines.CancellationException) {
                throw cancel
            } catch (_: Exception) {
                vm.setLocationFeedback(LocationPhase.ERROR,"定位發生錯誤，請確認網路與手機定位服務後重試。")
            }
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun readOneLocation(manager: LocationManager, provider: String): Location? =
        suspendCancellableCoroutine { continuation ->
            val cancellation = CancellationSignal()
            continuation.invokeOnCancellation { cancellation.cancel() }
            try {
                manager.getCurrentLocation(provider, cancellation, mainExecutor) { result ->
                    if (continuation.isActive) continuation.resume(result)
                }
            } catch (_: SecurityException) {
                if (continuation.isActive) continuation.resume(null)
            } catch (_: IllegalArgumentException) {
                if (continuation.isActive) continuation.resume(null)
            }
        }

    override fun onDestroy() {
        locationJob?.cancel()
        super.onDestroy()
    }
}

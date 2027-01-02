package io.atmos.weather.alerts

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import io.atmos.weather.MainActivity
import io.atmos.weather.notifications.XiaomiFocusBridge
import io.atmos.weather.notifications.WeatherNotificationDispatcher
import io.atmos.weather.notifications.ThinnNotificationChannels
import io.atmos.weather.domain.model.GeoPoint
import io.atmos.weather.typhoon.TyphoonOfficialWarning
import io.atmos.weather.typhoon.TyphoonWarningStore
import io.atmos.weather.typhoon.TyphoonWarningLevel
import io.atmos.weather.domain.visual.TaiwanLandmarks
import java.util.concurrent.TimeUnit

class CwaAlertWorker(appContext: Context, params: WorkerParameters) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        // Asked for by the app itself, or the job that comes every fifteen minutes when the shared look has not been here.
        if (inputData.getBoolean("asked", false) || io.atmos.weather.comfort.RainWatch.claim(applicationContext, "warnings", 8)) check(applicationContext)
        return Result.success()
    }
    companion object {
        /** Reads the official notices and tells the new ones. */
        suspend fun check(context: Context) {
            val canPost=Build.VERSION.SDK_INT < 33 ||
                ContextCompat.checkSelfPermission(context,Manifest.permission.POST_NOTIFICATIONS)==PackageManager.PERMISSION_GRANTED
            val prefs = context.getSharedPreferences("atmos_settings", Context.MODE_PRIVATE)
            val cityName = prefs.getString("city_name", null) ?: return
            if (!TaiwanLandmarks.counties.any { cityName.replace('臺','台').contains(it) } && !cityName.contains("臺灣") && !cityName.contains("台灣")) return
            val point = if (prefs.contains("lat") && prefs.contains("lon"))
                GeoPoint(Double.fromBits(prefs.getLong("lat",0)),Double.fromBits(prefs.getLong("lon",0))) else null
            // Official all-area sea / land warning notices must not depend on a county RSS
            // filter. Only a source-verified issued warning is allowed to notify.
            val national=CwaWarningFeed.fetchNational()
            if(national.checkSucceeded) {
                val warning=TyphoonOfficialWarning.newest(national.warnings)
                val release=national.warnings.filter { TyphoonOfficialWarning.isOfficialCancellation(it) }
                    .maxByOrNull { it.issuedAt }
                if(release!=null && (warning==null || !release.issuedAt.isBefore(warning.issuedAt))) {
                    TyphoonWarningStore.clear(context)
                } else if(warning!=null) {
                    TyphoonWarningStore.save(context,warning)
                    ThinnNotificationChannels.ensure(context)
                    if(canPost && TyphoonWarningStore.shouldNotify(context,warning)) {
                        val ownCounty=TyphoonWarningStore.county(cityName)
                        val local=warning.localLandWarning(ownCounty)
                        val isLand=warning.level==TyphoonWarningLevel.LAND
                        val title=if(isLand) "中央氣象署 · 陸上颱風警報" else "中央氣象署 · 海上颱風警報"
                        val places=if(isLand) warning.landCounties else warning.seaAreas
                        val placeText=if(places.isNotEmpty()) places.joinToString("、") else "請以氣象署最新公告為準"
                        val body=when {
                            local -> "${ownCounty}已列入陸上警戒；避免非必要外出並做好防颱準備。"
                            isLand -> "陸上警戒地區：$placeText；請確認您的所在地是否列入警戒。"
                            else -> "海上警戒海域：$placeText；避免前往海邊及從事海上活動。"
                        }
                        val open=PendingIntent.getActivity(context,19031,
                            Intent(context,MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP),
                            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
                        val notification=NotificationCompat.Builder(context,
                            ThinnNotificationChannels.channelId(context,ThinnNotificationChannels.Type.WARNINGS))
                            .setSmallIcon(android.R.drawable.ic_dialog_alert)
                            .setContentTitle(io.atmos.weather.ui.I18n.t(title)).setContentText(io.atmos.weather.ui.I18n.t(body.take(170)))
                            .setStyle(NotificationCompat.BigTextStyle().bigText(io.atmos.weather.ui.I18n.t(body.take(450))))
                            .setPriority(NotificationCompat.PRIORITY_HIGH)
                            .setCategory(NotificationCompat.CATEGORY_STATUS)
                            .setAutoCancel(true).setContentIntent(open).build()
                        if(WeatherNotificationDispatcher.post(context,
                                ("typhoon_"+warning.level.name).hashCode(),notification,
                                title,cityName,XiaomiFocusBridge.Kind.WEATHER_WARNING)) {
                            TyphoonWarningStore.markNotified(context,warning)
                        }
                    }
                }
            }
            val fetched = CwaWarningFeed.fetch(cityName,point)
            val alerts = fetched.warnings.filterNot { TyphoonOfficialWarning.classify(it)!=null }
            context.getSharedPreferences("thinn_settings",Context.MODE_PRIVATE).edit()
                .putLong("cwa_last_check",System.currentTimeMillis())
                .putInt("cwa_last_count",alerts.size)
                .putBoolean("cwa_fetch_ok",fetched.checkSucceeded)
                .putString("cwa_fetch_status",fetched.detail).apply()
            val settings = context.getSharedPreferences("thinn_settings", Context.MODE_PRIVATE)
            ThinnNotificationChannels.ensure(context)
            val action = PendingIntent.getActivity(context, 0,
                Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            val now = java.time.Instant.now()
            // 警特報類型: a kind the person wants only shown, or not at all, is never told.
            val newAlerts = alerts.filter { WarningChoice.tells(context, it.title) }.take(5).filter { alert ->
                val age = now.epochSecond - alert.issuedAt.epochSecond
                val keyId = "${alert.title}|${alert.issuedAt.epochSecond}".hashCode().toString()
                age in 0..(24 * 3600) && !alert.title.contains("解除") &&
                    !settings.getBoolean("cwa_seen_$keyId", false)
            }
            if (newAlerts.isEmpty()) return
            val groupKey = "thinn_khi_cwa_local_alerts"
            var sentCount = 0
            for (alert in newAlerts) {
                // Do not turn cancellation posts into new dangerous-weather alarm notifications.
                if (alert.title.contains("解除")) continue
                val key = "${alert.title}|${alert.issuedAt.epochSecond}"
                val keyId = key.hashCode().toString()
                if (settings.getBoolean("cwa_seen_$keyId",false)) continue
                val notification = NotificationCompat.Builder(context, ThinnNotificationChannels.channelId(context, ThinnNotificationChannels.Type.WARNINGS))
                    .setSmallIcon(android.R.drawable.ic_dialog_alert)
                    .setContentTitle(io.atmos.weather.ui.I18n.t("中央氣象署：${alert.title}"))
                    .setContentText(io.atmos.weather.ui.I18n.t(alert.summary.take(120).ifBlank { "請查看官方最新警特報資訊。" }))
                    .setStyle(NotificationCompat.BigTextStyle().bigText(io.atmos.weather.ui.I18n.t(alert.summary.take(500))))
                    .setPriority(NotificationCompat.PRIORITY_HIGH)
                    .setCategory(NotificationCompat.CATEGORY_STATUS)
                    .setGroup(groupKey)
                    .apply { WarningChoice.quietIntent(context, alert.title)?.let { addAction(0, io.atmos.weather.ui.I18n.t(WarningChoice.QUIET_LABEL), it) } }
                    .setAutoCancel(true).setContentIntent(action).build()
                if (WeatherNotificationDispatcher.post(
                        context, keyId.hashCode(), notification, alert.title, cityName,
                        XiaomiFocusBridge.Kind.WEATHER_WARNING
                    )) {
                    sentCount++
                    WarningChoice.posted(context, keyId.hashCode(), alert.title)
                    io.atmos.weather.voice.NaturalVoiceHub.offer(context,
                        io.atmos.weather.voice.NaturalVoiceHub.Request(
                            ("中央氣象署警報。"+alert.title+"。"+alert.summary).take(220),
                            io.atmos.weather.voice.NaturalVoiceHub.Priority.WEATHER_ALERT,
                            "cwa-alert:$keyId",cacheable=false))
                    settings.edit().putBoolean("cwa_seen_$keyId", true).apply()
                }
            }
            if (sentCount > 1) {
                val summaryStyle=NotificationCompat.InboxStyle().setBigContentTitle(io.atmos.weather.ui.I18n.t("中央氣象署 · ${sentCount} 則相關特報"))
                newAlerts.forEach { summaryStyle.addLine(it.title) }
                val summary = NotificationCompat.Builder(context,ThinnNotificationChannels.channelId(context, ThinnNotificationChannels.Type.WARNINGS))
                        .setSmallIcon(android.R.drawable.ic_dialog_alert)
                        .setContentTitle(io.atmos.weather.ui.I18n.t("中央氣象署 · ${sentCount} 則特報"))
                        .setContentText(io.atmos.weather.ui.I18n.t("點選查看不同警特報與發布區域"))
                        .setStyle(summaryStyle).setGroup(groupKey).setGroupSummary(true)
                        .setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_CHILDREN)
                        .setPriority(NotificationCompat.PRIORITY_HIGH)
                        .setAutoCancel(true).setContentIntent(action).build()
                WeatherNotificationDispatcher.post(
                    context, WarningChoice.SUMMARY_ID, summary, "${sentCount} 則中央氣象署特報", cityName,
                    XiaomiFocusBridge.Kind.WARNING_SUMMARY
                )
            }
        }
        fun checkNow(context: Context) {
            val request = androidx.work.OneTimeWorkRequestBuilder<CwaAlertWorker>()
                .setInputData(androidx.work.Data.Builder().putBoolean("asked", true).build())
                .setConstraints(androidx.work.Constraints.Builder()
                    .setRequiredNetworkType(androidx.work.NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork("cwa_alert_manual_check",
                androidx.work.ExistingWorkPolicy.REPLACE, request)
        }
        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<CwaAlertWorker>(15, TimeUnit.MINUTES)
                .setConstraints(androidx.work.Constraints.Builder()
                    .setRequiredNetworkType(androidx.work.NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork("cwa_alert_rss", ExistingPeriodicWorkPolicy.UPDATE, request)
        }
    }
}

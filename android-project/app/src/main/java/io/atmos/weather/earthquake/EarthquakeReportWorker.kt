package io.atmos.weather.earthquake

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import io.atmos.weather.MainActivity
import io.atmos.weather.notifications.ThinnNotificationChannels
import io.atmos.weather.notifications.WeatherNotificationDispatcher
import io.atmos.weather.notifications.XiaomiFocusBridge
import io.atmos.weather.permission.PermissionGuide
import java.time.Instant
import java.util.concurrent.TimeUnit

/** Best-effort *report* notifications, every ten minutes with the shared look of [io.atmos.weather.comfort.RainWatch], at the latest every fifteen. These are NOT second-level earthquake alerts. */
class EarthquakeReportWorker(ctx: Context, params: WorkerParameters): CoroutineWorker(ctx,params) {
    override suspend fun doWork(): Result =
        if (!io.atmos.weather.comfort.RainWatch.claim(applicationContext, "reports", 8) || check(applicationContext)) Result.success() else Result.retry()
    companion object {
        /** Reads the newest reports and tells a new one; false when none could be read. */
        suspend fun check(ctx: Context): Boolean {
            val prefs=ctx.getSharedPreferences("thinn_seismic_v15",Context.MODE_PRIVATE)
            // r142: the widgets' quake bull no longer depends on report notifications. Before, a new report
            // reached the widgets only when 地震報告通知 was on (it is off by default), the report was at
            // least the notification's magnitude (4.5) and notifications were allowed, so most phones never
            // saw the bull after a report.
            val notify=prefs.getBoolean("earthquake_report_notify",false) && SeismicAlertPolicy.alertEnabled(ctx,SeismicAlertPolicy.Scenario.REPORT)
            val official = runCatching { CwaEarthquakeRepository.latest(ctx) }.getOrNull()
            val isOfficial = !official.isNullOrEmpty()
            val reports = if (isOfficial) official!! else try { ExpTechPublicEarthquakeReports.latest() } catch (_:Exception) { return false }
            val latest = reports.firstOrNull() ?: return true
            val saved = prefs.getString("last_report_id",null)
            if (saved == null) {
                // First run must never fire old reports as breaking seismic alarms.
                prefs.edit().putString("last_report_id",latest.id).apply()
                return true
            }
            if (latest.id == saved) return true
            // Always update cursor so old events do not repeatedly notify.
            prefs.edit().putString("last_report_id",latest.id).apply()
            val age = Instant.now().epochSecond - latest.origin.epochSecond
            if (age !in 0L..3600L) return true
            // Every widget shows the new report (with the quake bull) for half an hour, then returns to the weather.
            if (widgetShows(isOfficial,latest.magnitude))
                io.atmos.weather.widgets.WidgetEvent.quake(ctx,"M ${"%.1f".format(java.util.Locale.US,latest.magnitude)} · ${SeismicDisplayFormat.location(latest.location)}",
                    "${if(isOfficial) "中央氣象署地震報告" else "第三方地震報告"} · 最大震度 ${latest.maxIntensity?:"—"}")
            if (!notify || !PermissionGuide.canNotify(ctx)) return true
            val minMagnitude = prefs.getFloat("report_min_magnitude",4.5f)
            if (latest.magnitude < minMagnitude) return true
            // The weather home can surface a recent official report even after the
            // notification is dismissed; newer verified reports replace previous ones.
            RecentEarthquakeNoticeStore.save(ctx,latest,isOfficial)
            SeismicAlertPolicy.ensureChannels(ctx)
            val intent=PendingIntent.getActivity(ctx,18015,
                Intent(ctx,MainActivity::class.java).putExtra("open_earthquake_center",true),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            val title="${if(isOfficial) "中央氣象署地震報告" else "第三方地震報告"} · M ${"%.1f".format(java.util.Locale.US,latest.magnitude)}"
            val detail="${SeismicDisplayFormat.location(latest.location)} · ${if(isOfficial) "官方震後報告" else "ExpTech 第三方彙整"}（非即時預警）"
            val notif=NotificationCompat.Builder(ctx,SeismicAlertPolicy.channelId(ctx,SeismicAlertPolicy.Scenario.REPORT))
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle(io.atmos.weather.ui.I18n.t(title)).setContentText(io.atmos.weather.ui.I18n.t(detail))
                .setStyle(NotificationCompat.BigTextStyle().bigText(io.atmos.weather.ui.I18n.t(latest.reportText)))
                .addExtras(io.atmos.weather.notifications.RichNotification.card(io.atmos.weather.notifications.RichNotification.Card(
                    "M ${"%.1f".format(java.util.Locale.US,latest.magnitude)} · 最大震度 ${latest.maxIntensity?:"—"}",
                    SeismicDisplayFormat.location(latest.location),
                    listOf("規模" to "M ${"%.1f".format(java.util.Locale.US,latest.magnitude)}","最大震度" to (latest.maxIntensity?.toString()?:"—"),
                        "來源" to if(isOfficial) "中央氣象署" else "ExpTech"),
                    latest.reportText)))
                .setAutoCancel(true).setContentIntent(intent)
                .setCategory(NotificationCompat.CATEGORY_STATUS)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .build()
            WeatherNotificationDispatcher.post(ctx,18015,notif,title,detail,XiaomiFocusBridge.Kind.EARTHQUAKE_REPORT)
            // The origin label follows the dataset actually returned, never a guess.
            if(SeismicSpeech.enabled(ctx,"report_voice_enabled"))
                SeismicSpeech.speak(ctx, if(isOfficial) {
                    "中央氣象署震後地震報告。${latest.location}，規模${"%.1f".format(java.util.Locale.TAIWAN,latest.magnitude)}。此為震後報告，非提前預警。"
                } else SeismicSpeech.report(latest))
            return true
        }

        /** Every official report reaches the widgets (each is a felt quake); a third-party one from M 4.0. */
        internal fun widgetShows(official:Boolean,magnitude:Double):Boolean = official || magnitude >= 4.0

        fun schedule(context:Context) {
            val req=PeriodicWorkRequestBuilder<EarthquakeReportWorker>(15,TimeUnit.MINUTES).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork("thinn_cwa_eq_reports_v15",ExistingPeriodicWorkPolicy.KEEP,req)
        }
    }
}

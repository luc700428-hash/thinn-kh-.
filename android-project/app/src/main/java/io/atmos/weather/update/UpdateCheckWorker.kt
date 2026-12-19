package io.atmos.weather.update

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
import io.atmos.weather.notifications.WeatherNotificationDispatcher
import io.atmos.weather.notifications.ThinnNotificationChannels
import io.atmos.weather.notifications.XiaomiFocusBridge
import io.atmos.weather.permission.PermissionGuide
import java.util.concurrent.TimeUnit

/** Respects WorkManager/battery limits and avoids repeat alerts for the same release. */
class UpdateCheckWorker(context:Context, params:WorkerParameters): CoroutineWorker(context,params) {
    override suspend fun doWork(): Result {
        val ctx=applicationContext
        if (!ctx.getSharedPreferences("thinn_settings",Context.MODE_PRIVATE).getBoolean("check_updates_automatically",true))
            return Result.success()
        // The Play build asks Google Play; the GitHub build reads the release feed.
        val version=if (io.atmos.weather.BuildConfig.THINN_PLAY_STORE) (PlayUpdates.availableVersion(ctx) ?: return Result.success())
            else (try { AppUpdater.findUpdate(ctx) } catch (_:Exception) { return Result.retry() } ?: return Result.success()).version
        val store=ctx.getSharedPreferences("thinn_settings",Context.MODE_PRIVATE)
        if (store.getString("last_update_notified",null) == version) return Result.success()
        if (!PermissionGuide.canNotify(ctx)) return Result.success()
        ThinnNotificationChannels.ensure(ctx)
        val go=PendingIntent.getActivity(
            ctx,752,
            Intent(ctx,MainActivity::class.java).putExtra("open_update_center",true),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val title="thinn-khì $version 已發布"
        val detail=if (io.atmos.weather.BuildConfig.THINN_PLAY_STORE) "Google Play 有新版本，開啟軟體更新即可下載安裝" else "發現新版本，開啟更新中心查看特色並安全安裝"
        val message=NotificationCompat.Builder(ctx,ThinnNotificationChannels.channelId(ctx, ThinnNotificationChannels.Type.UPDATES))
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle(io.atmos.weather.ui.I18n.t(title)).setContentText(io.atmos.weather.ui.I18n.t(detail)).setStyle(NotificationCompat.BigTextStyle().bigText(io.atmos.weather.ui.I18n.t(detail)))
            .setAutoCancel(true).setContentIntent(go).setCategory(NotificationCompat.CATEGORY_RECOMMENDATION)
            // r124: pops up on screen like other important notices (Android 7 and older read this).
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()
        if (WeatherNotificationDispatcher.post(ctx,752,message,title,detail,XiaomiFocusBridge.Kind.APP_UPDATE)) {
            store.edit().putString("last_update_notified",version).apply()
        }
        return Result.success()
    }
    companion object {
        fun schedule(context:Context) {
            val manager=WorkManager.getInstance(context)
            if (!context.getSharedPreferences("thinn_settings",Context.MODE_PRIVATE)
                    .getBoolean("check_updates_automatically",true)) {
                manager.cancelUniqueWork("thinn_update_auto_check")
                manager.cancelUniqueWork("thinn_update_auto_check_4h")
                manager.cancelUniqueWork("thinn_update_auto_check_1h")
                return
            }
            // r124: every hour (it was four, and a version published in the morning could stay
            // unannounced until the afternoon), only with a network.
            val req=PeriodicWorkRequestBuilder<UpdateCheckWorker>(1,TimeUnit.HOURS)
                .setInitialDelay(15,TimeUnit.MINUTES)
                .setConstraints(androidx.work.Constraints.Builder().setRequiredNetworkType(androidx.work.NetworkType.CONNECTED).build())
                .build()
            manager.enqueueUniquePeriodicWork(
                "thinn_update_auto_check_1h",ExistingPeriodicWorkPolicy.KEEP,req)
            manager.cancelUniqueWork("thinn_update_auto_check")
            manager.cancelUniqueWork("thinn_update_auto_check_4h")
            checkSoon(context)
        }

        /** One check shortly after the app opens, so a version released today is announced today. */
        fun checkSoon(context:Context) {
            if (!context.getSharedPreferences("thinn_settings",Context.MODE_PRIVATE).getBoolean("check_updates_automatically",true)) return
            val req=androidx.work.OneTimeWorkRequestBuilder<UpdateCheckWorker>()
                .setInitialDelay(20,TimeUnit.SECONDS)
                .setConstraints(androidx.work.Constraints.Builder().setRequiredNetworkType(androidx.work.NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork("thinn_update_check_soon",androidx.work.ExistingWorkPolicy.KEEP,req)
        }
    }
}

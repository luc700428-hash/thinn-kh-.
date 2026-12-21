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
        val store=ctx.getSharedPreferences("thinn_settings",Context.MODE_PRIVATE)
        // The Play build asks Google Play; the GitHub build reads the release feed.
        // r142: the Play build is told only what Google Play itself offers this phone, so a notice
        // never sends anyone to a Play page without an Update button. A new version found in the
        // release feed, or announced by the release push (ThinnFirebaseMessagingService), makes it
        // look at Play again every CHASE_STEP_MIN minutes until Play offers it, so the notice comes
        // as soon as the update can be installed. (Before, the hourly look at Play alone almost never
        // saw it: Play learns of a version late and usually installs it by itself first.)
        val version=if (io.atmos.weather.BuildConfig.THINN_PLAY_STORE) {
            val offered=PlayUpdates.availableVersion(ctx)
            if (offered == null) {
                val target=inputData.getString(TARGET)?.let { pushVersion(it) } ?: feedNewer(ctx)
                if (target != null) chase(ctx,target,inputData.getLong(UNTIL,0L),fromChase=inputData.getBoolean(CHASE,false))
                return Result.success()
            }
            offered
        } else (try { AppUpdater.findUpdate(ctx) } catch (_:Exception) { return Result.retry() } ?: return Result.success()).version
        if (store.getString("last_update_notified",null) == version) return Result.success()
        if (!PermissionGuide.canNotify(ctx)) return Result.success()
        ThinnNotificationChannels.ensure(ctx)
        val go=PendingIntent.getActivity(
            ctx,752,
            Intent(ctx,MainActivity::class.java).putExtra("open_update_center",true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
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
        internal const val TARGET="target_version"
        internal const val UNTIL="chase_until"
        internal const val CHASE="chase"
        /** How often, and for how long, the Play build looks at Play once it knows a version is out. */
        internal const val CHASE_STEP_MIN=15L
        internal const val CHASE_MS=24*60*60*1000L

        /** A version number from a push, or null when it is not one ("26.0.450"). */
        internal fun pushVersion(raw:String?):String? =
            raw?.trim()?.takeIf { it.length<=24 && Regex("""\d{1,4}(\.\d{1,6}){1,3}""").matches(it) }

        /** Whether to look at Play again: until the chase time is over, and while [target] is newer than this copy. */
        internal fun keepChasing(now:Long,until:Long,target:String,installed:String):Boolean =
            now<until && OtaVersionPolicy.isNewer(target,installed)

        /** The release feed's newer version, or null (also when the feed cannot be read). */
        private suspend fun feedNewer(ctx:Context):String? = (try { AppUpdater.findUpdate(ctx) }
            catch (e:kotlinx.coroutines.CancellationException) { throw e }
            catch (_:Exception) { null })?.version

        private fun installedVersion(ctx:Context):String =
            runCatching { ctx.packageManager.getPackageInfo(ctx.packageName,0).versionName }.getOrNull() ?: io.atmos.weather.BuildConfig.VERSION_NAME

        /** Looks at Play again in [CHASE_STEP_MIN] minutes (one chain at a time; it continues itself). */
        private fun chase(ctx:Context,target:String,until:Long,fromChase:Boolean) {
            val now=System.currentTimeMillis()
            val end=if (until>0L) until else now+CHASE_MS
            if (!keepChasing(now,end,target,installedVersion(ctx))) return
            val req=androidx.work.OneTimeWorkRequestBuilder<UpdateCheckWorker>()
                .setInitialDelay(CHASE_STEP_MIN,TimeUnit.MINUTES)
                .setInputData(androidx.work.workDataOf(TARGET to target,UNTIL to end,CHASE to true))
                .setConstraints(androidx.work.Constraints.Builder().setRequiredNetworkType(androidx.work.NetworkType.CONNECTED).build())
                .build()
            // The running step appends the next one after itself; anyone else keeps a chase already under way.
            WorkManager.getInstance(ctx).enqueueUniqueWork("thinn_update_chase",
                if (fromChase) androidx.work.ExistingWorkPolicy.APPEND_OR_REPLACE else androidx.work.ExistingWorkPolicy.KEEP,req)
        }

        /** The release push arrived: look at Play now, then keep looking until it offers [version]. */
        fun checkNow(context:Context,version:String?) {
            if (!context.getSharedPreferences("thinn_settings",Context.MODE_PRIVATE).getBoolean("check_updates_automatically",true)) return
            val target=pushVersion(version)
            val req=androidx.work.OneTimeWorkRequestBuilder<UpdateCheckWorker>()
                .setExpedited(androidx.work.OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                .apply { if (target!=null) setInputData(androidx.work.workDataOf(TARGET to target,UNTIL to System.currentTimeMillis()+CHASE_MS)) }
                .setConstraints(androidx.work.Constraints.Builder().setRequiredNetworkType(androidx.work.NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork("thinn_update_check_now",androidx.work.ExistingWorkPolicy.REPLACE,req)
        }

        fun schedule(context:Context) {
            val manager=WorkManager.getInstance(context)
            if (!context.getSharedPreferences("thinn_settings",Context.MODE_PRIVATE)
                    .getBoolean("check_updates_automatically",true)) {
                manager.cancelUniqueWork("thinn_update_auto_check")
                manager.cancelUniqueWork("thinn_update_auto_check_4h")
                manager.cancelUniqueWork("thinn_update_auto_check_1h")
                manager.cancelUniqueWork("thinn_update_chase")
                io.atmos.weather.push.UpdatePushTopic.follow(context,false)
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
            // r142: the release push reaches this phone (when Firebase is set up for the build).
            io.atmos.weather.push.UpdatePushTopic.follow(context,true)
            checkSoon(context)
        }

        /** One check right after the app opens (r142: 3 s, was 20), so a version out today is announced today. */
        fun checkSoon(context:Context) {
            if (!context.getSharedPreferences("thinn_settings",Context.MODE_PRIVATE).getBoolean("check_updates_automatically",true)) return
            val req=androidx.work.OneTimeWorkRequestBuilder<UpdateCheckWorker>()
                .setInitialDelay(3,TimeUnit.SECONDS)
                .setConstraints(androidx.work.Constraints.Builder().setRequiredNetworkType(androidx.work.NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork("thinn_update_check_soon",androidx.work.ExistingWorkPolicy.KEEP,req)
        }
    }
}

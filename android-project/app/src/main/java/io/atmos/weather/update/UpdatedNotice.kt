package io.atmos.weather.update

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import io.atmos.weather.MainActivity
import io.atmos.weather.notifications.ThinnNotificationChannels
import io.atmos.weather.notifications.WeatherNotificationDispatcher
import io.atmos.weather.notifications.XiaomiFocusBridge
import io.atmos.weather.permission.PermissionGuide

/**
 * r142: Google Play usually installs a new version by itself, before anyone is told it exists, so
 * the "new version" notice never came. Right after the app is replaced, this says once which
 * version is now installed and opens what's new; the old "new version" notice is cleared.
 */
object UpdatedNotice {
    internal const val ID = 753
    private const val DONE = "last_updated_notified"

    fun post(ctx: Context) {
        val store = ctx.getSharedPreferences("thinn_settings", Context.MODE_PRIVATE)
        val version = runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull()
            ?: io.atmos.weather.BuildConfig.VERSION_NAME
        // The "new version" notice is out of date once that version (or a later one) is here.
        runCatching { ctx.getSystemService(NotificationManager::class.java)?.cancel(752) }
        if (!store.getBoolean("check_updates_automatically", true)) return
        if (store.getString(DONE, null) == version) return
        if (!PermissionGuide.canNotify(ctx)) return
        ThinnNotificationChannels.ensure(ctx)
        val go = PendingIntent.getActivity(
            ctx, ID,
            Intent(ctx, MainActivity::class.java).putExtra("open_update_center", true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val title = "thinn-khì 已更新到 $version"
        val detail = "點這裡看這次更新了哪些內容"
        val message = NotificationCompat.Builder(ctx, ThinnNotificationChannels.channelId(ctx, ThinnNotificationChannels.Type.UPDATES))
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle(io.atmos.weather.ui.I18n.t(title)).setContentText(io.atmos.weather.ui.I18n.t(detail))
            .setAutoCancel(true).setContentIntent(go).setCategory(NotificationCompat.CATEGORY_RECOMMENDATION)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        if (WeatherNotificationDispatcher.post(ctx, ID, message, title, detail, XiaomiFocusBridge.Kind.APP_UPDATE)) {
            store.edit().putString(DONE, version).putString("last_update_notified", version).apply()
        }
    }
}

/** MY_PACKAGE_REPLACED: the app has just been updated (by Google Play or by hand). */
class UpdatedNoticeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) runCatching { UpdatedNotice.post(context.applicationContext) }
    }
}

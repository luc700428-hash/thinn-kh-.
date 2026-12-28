package io.atmos.weather.update

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.app.NotificationCompat
import io.atmos.weather.R

/**
 * thinn-khì now ships on Google Play only. Phones that installed it from GitHub receive this same
 * build once more through the old in-app updater; Play signs with the same key, so from then on the
 * Play Store updates the app in place (no reinstall, nothing lost). This tells those people, once.
 */
object PlayMove {
    const val PLAY_PACKAGE = "com.android.vending"
    private const val CHANNEL = "thinn_app_news"
    private const val SHOWN = "play_move_notified"

    /** True when this copy did not come from the Play Store (GitHub, a file, another store). */
    fun installedOutsidePlay(ctx: Context): Boolean = runCatching {
        ctx.packageManager.getInstallSourceInfo(ctx.packageName).installingPackageName != PLAY_PACKAGE
    }.getOrDefault(false)

    fun playListing(ctx: Context): Intent {
        val market = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=${ctx.packageName}")).setPackage(PLAY_PACKAGE)
        return (if (market.resolveActivity(ctx.packageManager) != null) market
            else Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=${ctx.packageName}")))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    fun open(ctx: Context) { runCatching { ctx.startActivity(playListing(ctx)) } }

    /** Once per install from outside Play (release builds only): a notification that opens the Play listing. */
    fun notifyOnce(ctx: Context) {
        if (!io.atmos.weather.BuildConfig.THINN_PLAY_STORE || !installedOutsidePlay(ctx)) return
        val prefs = ctx.getSharedPreferences("thinn_settings", Context.MODE_PRIVATE)
        if (prefs.getBoolean(SHOWN, false)) return
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        if (!nm.areNotificationsEnabled()) return
        nm.createNotificationChannel(NotificationChannel(CHANNEL, io.atmos.weather.ui.I18n.t("App 消息"), NotificationManager.IMPORTANCE_DEFAULT))
        io.atmos.weather.notifications.DoNotDisturb.letThrough(ctx)
        val tap = PendingIntent.getActivity(ctx, 3301, playListing(ctx), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val note = NotificationCompat.Builder(ctx, CHANNEL).setSmallIcon(R.drawable.ic_stat_download)
            .setContentTitle(io.atmos.weather.ui.I18n.t("thinn-khì 已上架 Google Play"))
            .setContentText(io.atmos.weather.ui.I18n.t("之後的更新由 Google Play 提供，點這裡打開 Play 商店頁面"))
            .setStyle(NotificationCompat.BigTextStyle().bigText(io.atmos.weather.ui.I18n.t("之後的更新由 Google Play 提供，點這裡打開 Play 商店頁面")))
            .setContentIntent(tap).setAutoCancel(true).build()
        runCatching { nm.notify(3301, note) }.onSuccess { prefs.edit().putBoolean(SHOWN, true).apply() }
    }
}

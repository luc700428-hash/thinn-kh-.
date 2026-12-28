package io.atmos.weather.notifications

import android.app.NotificationManager
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.provider.Settings

/**
 * 26.1.015 (asked for by the owner on 2026-12-27): 勿擾 keeps nothing of this app quiet. Notifications
 * go through on the exception Android keeps for each channel, and sounds inside the app follow the
 * ringer the person set, not the silence Android reports in its place while 勿擾 is on.
 *
 * On a phone its owner switched to silent nothing sounds, but every notice is still shown: nothing here
 * decides whether a notification is posted. Android's own 完全靜音 (and 僅限鬧鐘, for notifications) cannot be
 * passed by any app; the weather alarm and the earthquake warnings keep ways of their own.
 */
object DoNotDisturb {
    private fun manager(ctx: Context) = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    private fun filter(ctx: Context): Int = runCatching { manager(ctx).currentInterruptionFilter }.getOrDefault(NotificationManager.INTERRUPTION_FILTER_UNKNOWN)
    private fun quiets(filter: Int) = filter == NotificationManager.INTERRUPTION_FILTER_PRIORITY || filter == NotificationManager.INTERRUPTION_FILTER_ALARMS || filter == NotificationManager.INTERRUPTION_FILTER_NONE

    /** 勿擾 is on, in any of its three kinds. */
    fun on(ctx: Context): Boolean = quiets(filter(ctx))
    /** The person let this app change 勿擾, which is what an exception for a channel takes. */
    fun granted(ctx: Context): Boolean = runCatching { manager(ctx).isNotificationPolicyAccessGranted }.getOrDefault(false)

    /** Silent, vibrate or ring, as the person set it. */
    fun ringer(ctx: Context): Int {
        val reported = (ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager).ringerMode
        if (reported == AudioManager.RINGER_MODE_NORMAL) return reported
        fun kept(name: String, otherwise: Int) = runCatching { Settings.Global.getInt(ctx.contentResolver, name, otherwise) }.getOrDefault(otherwise)
        return ringer(reported, filter(ctx), kept(Settings.Global.MODE_RINGER, reported), kept("zen_mode_ringer_level", AudioManager.RINGER_MODE_SILENT))
    }

    /**
     * While 勿擾 is on Android tells every app the ringer is silent. The real one stays in its settings
     * ([kept]); 僅限鬧鐘 and 完全靜音 also switch that off and note what it was ([before]).
     */
    internal fun ringer(reported: Int, filter: Int, kept: Int, before: Int): Int = when {
        reported == AudioManager.RINGER_MODE_NORMAL || !quiets(filter) -> reported
        kept == AudioManager.RINGER_MODE_SILENT && filter != NotificationManager.INTERRUPTION_FILTER_PRIORITY -> before
        else -> kept
    }

    /** The person's phone is on silent or vibrate: the only thing that keeps the app's own sounds quiet. */
    fun silenced(ctx: Context): Boolean = ringer(ctx) != AudioManager.RINGER_MODE_NORMAL

    /** 勿擾 also turns the notification volume down; what the app plays itself then goes by the media volume. Never on a silent phone. */
    fun usage(ctx: Context, usual: Int): Int = if (on(ctx) && !silenced(ctx)) AudioAttributes.USAGE_MEDIA else usual

    /**
     * Lets every channel that makes a sound through. Android takes this for a channel that is there
     * already, its tone and all, as long as the person has not changed that channel by hand; one they
     * turned off or made quiet is left alone, and so are the weather alarm and the earthquake warnings (勿擾時也響).
     */
    fun letThrough(ctx: Context) {
        if (!granted(ctx)) return
        runCatching {
            val nm = manager(ctx)
            nm.notificationChannels.filter { passes(it.id, it.importance) && !it.canBypassDnd() }.forEach { c -> c.setBypassDnd(true); runCatching { nm.createNotificationChannel(c) } }
        }
    }
    internal fun passes(id: String, importance: Int) = importance >= NotificationManager.IMPORTANCE_DEFAULT && !id.startsWith("thinn_eq_eew_") && !id.startsWith("thinn_weather_alarm_")
}

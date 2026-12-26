package io.atmos.weather.notifications

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import io.atmos.weather.MainActivity

/** Typed input adapters only. Nothing is scheduled or guessed here; real producers must call them. */
object IslandEventPublisher {
    /** A provider-issued precipitation estimate, not a made-up countdown from an hourly forecast. */
    data class VerifiedRainEvidence(
        val source: Source,
        val issuedAtMillis: Long,
        val minutesUntilRain: Int,
        val locality: String,
        val expiresAtMillis: Long
    ) {
        enum class Source { CWA_MINUTE_NOWCAST, VERIFIED_RADAR_NOWCAST }
    }

    internal fun verifiedRainText(value: VerifiedRainEvidence, now: Long): String? {
        if (now - value.issuedAtMillis !in 0L..(10 * 60_000L)) return null
        if (value.expiresAtMillis < now || value.minutesUntilRain !in 1..30) return null
        if (value.locality.isBlank()) return null
        return when (value.minutesUntilRain) {
            in 1..5 -> "預計 5 分鐘內下雨"
            in 6..15 -> "預計 15 分鐘內下雨"
            else -> "30 分鐘內可能降雨"
        }
    }

    private fun openApp(ctx: Context, id: Int): PendingIntent = PendingIntent.getActivity(
        ctx, id, Intent(ctx, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    /** Never called from an ordinary hourly probability forecast. */
    fun publishVerifiedRain(ctx: Context, evidence: VerifiedRainEvidence): Boolean {
        val now = System.currentTimeMillis()
        val text = verifiedRainText(evidence, now) ?: return false
        ThinnNotificationChannels.ensure(ctx)
        val id = 650301
        val message = NotificationCompat.Builder(ctx,
            ThinnNotificationChannels.channelId(ctx, ThinnNotificationChannels.Type.WARNINGS))
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(io.atmos.weather.ui.I18n.t(text))
            .setContentText(io.atmos.weather.ui.I18n.t("${evidence.locality} · 經驗證的短時降雨預測"))
            .setContentIntent(openApp(ctx, id))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setTimeoutAfter((evidence.expiresAtMillis - now).coerceAtMost(30 * 60_000L))
            .setOnlyAlertOnce(true).setAutoCancel(true)
            // Live Update: the chip counts down to the expected start of the rain.
            .let{LiveUpdates.promote(it,null,evidence.issuedAtMillis+evidence.minutesUntilRain*60_000L,SurfacePreferences.Group.RAIN,ctx)}
            .build()
        return WeatherNotificationDispatcher.post(ctx,id,message,text,evidence.locality,
            XiaomiFocusBridge.Kind.VERIFIED_MINUTE_RAIN)
    }

    /**
     * 快下雨: the minute rain forecast as a Live Update. The status-bar chip counts down to the
     * start; it goes away by itself when the rain is due to stop (or after two hours). Tapping it
     * opens 即時通知.
     */
    fun publishRainSoon(ctx: Context, title: String, body: String, locality: String, startsAtMillis: Long, endsAtMillis: Long?): Boolean {
        val now = System.currentTimeMillis()
        if (startsAtMillis <= now) return false
        ThinnNotificationChannels.ensure(ctx)
        // A number of its own, and each rain sounds: the one before may still lie in the shade.
        val id = 650303
        val open = PendingIntent.getActivity(ctx, id, Intent(ctx, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK).putExtra("open_live", true),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val until = (endsAtMillis ?: (startsAtMillis + 2 * 3600_000L)) - now
        val message = NotificationCompat.Builder(ctx,
            ThinnNotificationChannels.channelId(ctx, ThinnNotificationChannels.Type.SMART))
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(io.atmos.weather.ui.I18n.t(title))
            .setContentText(io.atmos.weather.ui.I18n.t(body))
            .setStyle(NotificationCompat.BigTextStyle().bigText(io.atmos.weather.ui.I18n.t(body)))
            .setContentIntent(open)
            .setTimeoutAfter(until.coerceIn(60_000L, 3 * 3600_000L))
            .setAutoCancel(true).setSubText(io.atmos.weather.ui.trd(locality))
            .let { LiveUpdates.promote(it, null, startsAtMillis, SurfacePreferences.Group.RAIN, ctx) }
            .build()
        return WeatherNotificationDispatcher.post(ctx, id, message, title, locality, XiaomiFocusBridge.Kind.VERIFIED_MINUTE_RAIN)
    }

    /** Connect only to a real timer state owner. Timer scheduling is outside this module. */
    fun publishRunningTimer(ctx: Context, remainingSeconds: Long): Boolean {
        if (remainingSeconds !in 1L..86_400L) return false
        val id = 650302
        ThinnNotificationChannels.ensure(ctx)
        val text = "計時器剩餘 ${remainingSeconds / 60} 分 ${remainingSeconds % 60} 秒"
        val message = NotificationCompat.Builder(ctx,
            ThinnNotificationChannels.channelId(ctx, ThinnNotificationChannels.Type.BRIEFINGS))
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(io.atmos.weather.ui.I18n.t("計時器進行中")).setContentText(io.atmos.weather.ui.I18n.t(text))
            .setContentIntent(openApp(ctx,id))
            .let{LiveUpdates.promote(it,null,System.currentTimeMillis()+remainingSeconds*1000L,SurfacePreferences.Group.CLOCK,ctx)}
            .addExtras(android.os.Bundle().apply{putLong("thinn.island.deadline",System.currentTimeMillis()+remainingSeconds*1000L)})
            .setTimeoutAfter(remainingSeconds * 1000L)
            .build()
        return WeatherNotificationDispatcher.post(ctx,id,message,"計時器",text,
            XiaomiFocusBridge.Kind.TIMER_RUNNING)
    }

    /** P4 is short-lived, event-driven and data-derived. Never a permanent clock island. */
    fun publishObservedWeather(ctx: Context, locality: String, temperatureC: Int,
        condition: String, observedAtMillis: Long): Boolean {
        val now = System.currentTimeMillis()
        if (now - observedAtMillis !in 0L..(30 * 60_000L)) return false
        if (locality.isBlank() || condition.isBlank() || temperatureC !in -45..60) return false
        val id = 650304
        ThinnNotificationChannels.ensure(ctx)
        val heading = "${locality.take(12)} ${temperatureC}°C｜${condition.take(12)}"
        val note = NotificationCompat.Builder(ctx,
            ThinnNotificationChannels.channelId(ctx, ThinnNotificationChannels.Type.BRIEFINGS))
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(io.atmos.weather.ui.I18n.t("即時天氣")).setContentText(io.atmos.weather.ui.I18n.t(heading))
            .addExtras(android.os.Bundle().apply{putString("thinn.island.primary","${io.atmos.weather.ui.Temp.of(temperatureC)}°")})
            .setContentIntent(openApp(ctx,id)).setOnlyAlertOnce(true)
            .setAutoCancel(true).setTimeoutAfter(20_000L).build()
        return WeatherNotificationDispatcher.post(ctx,id,note,"即時天氣",heading,
            XiaomiFocusBridge.Kind.AMBIENT_WEATHER)
    }
}

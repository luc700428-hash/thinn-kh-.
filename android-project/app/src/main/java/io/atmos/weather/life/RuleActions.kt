package io.atmos.weather.life

import io.atmos.weather.ui.locale

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.speech.tts.TextToSpeech
import androidx.core.app.NotificationCompat
import io.atmos.weather.MainActivity
import io.atmos.weather.R
import io.atmos.weather.notifications.LiveUpdates
import io.atmos.weather.notifications.NotificationText
import io.atmos.weather.notifications.SurfacePreferences
import io.atmos.weather.notifications.ThinnNotificationChannels
import io.atmos.weather.ui.I18n
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/** What a custom weather rule does when it fires: every action the person picked, in order. */
object RuleActions {
    private const val NOTE = "thinn_rule_note"

    suspend fun run(ctx: Context, r: WeatherRules.Rule, v: WeatherRules.Verdict) {
        val title = listOf(r.icon, r.name).filter { it.isNotBlank() }.joinToString(" ")
        val body = r.message.ifBlank { r.name }
        val acts = r.actions.ifEmpty { setOf(WeatherRules.Action.NOTIFY) }
        if (WeatherRules.Action.NOTIFY in acts || WeatherRules.Action.ALARM in acts || WeatherRules.Action.LIVE in acts)
            runCatching { notify(ctx, r, title, body, v.explanation, acts) }
        if (WeatherRules.Action.VIBRATE in acts) runCatching { vibrate(ctx) }
        if (WeatherRules.Action.WIDGET in acts) runCatching { widgetNote(ctx, "${r.icon} $body".trim()) }
        if (WeatherRules.Action.SPEAK in acts) runCatching { speak(ctx, I18n.t(body)) }
    }

    private fun intent(ctx: Context, r: WeatherRules.Rule): PendingIntent {
        val i = Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP).apply {
            when (r.open) {
                WeatherRules.Open.RADAR -> putExtra("open_radar", true)
                WeatherRules.Open.ALERTS -> putExtra("open_alerts", true)
                WeatherRules.Open.HOURLY, WeatherRules.Open.APP -> {}
            }
        }
        return PendingIntent.getActivity(ctx, 39500 + (r.id.hashCode() and 0xff), i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun notify(ctx: Context, r: WeatherRules.Rule, title: String, body: String, why: String, acts: Set<WeatherRules.Action>) {
        ThinnNotificationChannels.ensure(ctx)
        // 響鈴 uses the warnings channel (it sounds through Do Not Disturb settings the person allowed).
        val type = if (WeatherRules.Action.ALARM in acts) ThinnNotificationChannels.Type.WARNINGS else ThinnNotificationChannels.Type.SMART
        val b = NotificationCompat.Builder(ctx, ThinnNotificationChannels.channelId(ctx, type))
            .setSmallIcon(R.drawable.ic_stat_weather)
            .setContentTitle(I18n.t(title)).setContentText(I18n.t(body))
            .setStyle(NotificationCompat.BigTextStyle().bigText(I18n.t(body) + "\n" + I18n.t(why)))
            .setGroup("thinn_rules").setAutoCancel(true).setContentIntent(intent(ctx, r))
            .setCategory(if (WeatherRules.Action.ALARM in acts) NotificationCompat.CATEGORY_ALARM else NotificationCompat.CATEGORY_REMINDER)
            .setPriority(if (WeatherRules.Action.ALARM in acts) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT)
        // 狀態通知: kept on the lock screen / status bar chip for an hour.
        if (WeatherRules.Action.LIVE in acts) {
            b.setAutoCancel(false).setTimeoutAfter(60 * 60_000L)
            LiveUpdates.promote(b, r.icon.ifBlank { "!" }, null, SurfacePreferences.Group.RAIN, ctx)
        }
        val nm = ctx.getSystemService(android.app.NotificationManager::class.java)
        if (io.atmos.weather.permission.PermissionGuide.canNotify(ctx)) {
            io.atmos.weather.notifications.DoNotDisturb.letThrough(ctx)
            nm?.notify(39500 + (r.id.hashCode() and 0xff), NotificationText.localized(b.build()))
        }
    }

    private fun vibrate(ctx: Context) {
        val v = ctx.getSystemService(android.os.VibratorManager::class.java)?.defaultVibrator ?: return
        if (!v.hasVibrator()) return
        v.vibrate(android.os.VibrationEffect.createWaveform(longArrayOf(0, 380, 160, 380, 160, 620), intArrayOf(0, 255, 0, 255, 0, 255), -1))
    }

    /** 小工具顯示: the message replaces the widgets' "帶什麼" line for three hours. */
    fun widgetNote(ctx: Context, text: String) {
        ctx.getSharedPreferences(NOTE, Context.MODE_PRIVATE).edit().putString("text", text).putLong("until", System.currentTimeMillis() + 3 * 3_600_000L).apply()
        runCatching { io.atmos.weather.widgets.WidgetSync.request(ctx) }
    }

    fun activeNote(ctx: Context, now: Long = System.currentTimeMillis()): String? {
        val p = ctx.getSharedPreferences(NOTE, Context.MODE_PRIVATE)
        return if (now < p.getLong("until", 0L)) p.getString("text", null) else null
    }

    private suspend fun speak(ctx: Context, text: String) {
        var tts: TextToSpeech? = null
        val ready = withTimeoutOrNull(5000L) {
            suspendCancellableCoroutine { c -> tts = TextToSpeech(ctx.applicationContext) { status -> if (c.isActive) c.resume(status == TextToSpeech.SUCCESS) } }
        } == true
        val engine = tts ?: return
        try {
            if (!ready) return
            engine.language = I18n.locale
            engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "thinn-rule")
            delay((1500L + text.length * 220L).coerceAtMost(15_000L))
        } finally { engine.shutdown() }
    }
}

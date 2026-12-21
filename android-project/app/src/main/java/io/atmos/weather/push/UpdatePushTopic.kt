package io.atmos.weather.push

import android.content.Context
import com.google.firebase.messaging.FirebaseMessaging

/**
 * r142: the release workflow sends one push to this topic when a version is published
 * (tools/send_update_push.py). It carries no text to show: the app only starts looking at Google
 * Play right away and keeps looking until Play offers the update (UpdateCheckWorker.checkNow), so
 * the notice comes as soon as the update can be installed. Every copy with automatic update checks
 * on follows it; it is separate from the opt-in earthquake topic.
 */
object UpdatePushTopic {
    internal const val TOPIC = "thinn_updates_v1"
    internal const val KIND = "APP_UPDATE"

    /** Follows the topic when [on], stops when not; does nothing when the build has no Firebase project. */
    fun follow(ctx: Context, on: Boolean) {
        if (!SeismicPushRegistration.init(ctx)) return
        runCatching {
            val messaging = FirebaseMessaging.getInstance()
            if (on) messaging.subscribeToTopic(TOPIC) else messaging.unsubscribeFromTopic(TOPIC)
        }
    }

    fun wanted(ctx: Context): Boolean =
        ctx.getSharedPreferences("thinn_settings", Context.MODE_PRIVATE).getBoolean("check_updates_automatically", true)
}

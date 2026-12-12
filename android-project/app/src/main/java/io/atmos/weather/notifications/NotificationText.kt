package io.atmos.weather.notifications

import android.app.Notification
import io.atmos.weather.ui.I18n

/**
 * Every notification speaks the app's language. Producers write their text in Traditional Chinese
 * (the source language); right before posting, the title, text, expanded text, summary, inbox
 * lines, ticker and button labels are translated through the same tables as the screens. In
 * Traditional Chinese nothing changes.
 */
object NotificationText {
    private val keys = listOf(Notification.EXTRA_TITLE, Notification.EXTRA_TITLE_BIG, Notification.EXTRA_TEXT, Notification.EXTRA_BIG_TEXT,
        Notification.EXTRA_SUB_TEXT, Notification.EXTRA_SUMMARY_TEXT, Notification.EXTRA_INFO_TEXT)

    fun localized(n: Notification): Notification {
        if (I18n.current == I18n.Lang.ZH_TW && !io.atmos.weather.ui.Temp.fahrenheit) return n
        runCatching {
            val extras = n.extras
            for (key in keys) extras.getCharSequence(key)?.let { extras.putCharSequence(key, io.atmos.weather.ui.Temp.text(I18n.t(it.toString()))) }
            extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)?.let { lines ->
                extras.putCharSequenceArray(Notification.EXTRA_TEXT_LINES, lines.map { io.atmos.weather.ui.Temp.text(I18n.t(it.toString())) }.toTypedArray())
            }
            n.tickerText?.let { n.tickerText = io.atmos.weather.ui.Temp.text(I18n.t(it.toString())) }
            n.actions?.forEach { action -> action.title?.let { action.title = io.atmos.weather.ui.Temp.text(I18n.t(it.toString())) } }
        }
        return n
    }

    /** Translated plain text for card builders. */
    fun t(s: String): String = io.atmos.weather.ui.Temp.text(I18n.t(s))
}

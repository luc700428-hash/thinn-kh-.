package io.atmos.weather.festival

import android.content.Context

/**
 * On a few holidays the weather ambience gives way to holiday music, made for the app (see
 * tools/synth_festival_music.c): only public-domain tunes or melodies written for thinn-khì.
 * It plays wherever the ambience would, at the same volume, and only when 節日音樂 is on.
 */
object FestivalMusic {
    const val SETTING = "festival_music"

    fun song(f: Festival?): String? = when (f) {
        Festival.CHRISTMAS -> "christmas"
        Festival.NEW_YEAR, Festival.NEW_YEARS_EVE -> "new_year"
        Festival.LUNAR_NEW_YEAR, Festival.LANTERN -> "lunar_new_year"
        Festival.MID_AUTUMN -> "mid_autumn"
        Festival.HALLOWEEN -> "halloween"
        else -> null
    }

    fun enabled(ctx: Context) = ctx.getSharedPreferences("thinn_settings", Context.MODE_PRIVATE).getBoolean(SETTING, true)

    /** The asset to play now instead of the weather, or null for the weather as usual. */
    fun path(ctx: Context, millis: Long): String? =
        if (!enabled(ctx)) null else song(runCatching { FestivalCalendar.at(millis) }.getOrNull())?.let { "next_weather/festival/$it.wav" }
}

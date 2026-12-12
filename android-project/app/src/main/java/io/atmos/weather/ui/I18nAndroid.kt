package io.atmos.weather.ui

import android.content.Context
import io.atmos.weather.core.AndroidApp
import java.util.Locale

// The translation engine (I18n, HanVariants) is shared with the iPhone app (:core). These keep the
// Android calls that pass a Context, and add the java.util.Locale used for dates and the voice.

fun I18n.init(ctx: Context) { AndroidApp.init(ctx); init() }
fun I18n.set(ctx: Context, lang: I18n.Lang) { AndroidApp.init(ctx); set(lang) }
fun I18n.chosen(ctx: Context): I18n.Lang { AndroidApp.init(ctx); return chosen() }
fun I18n.fromSystem(locale: Locale): I18n.Lang = fromSystem(locale.toLanguageTag().let { if (locale.language == "in") it.replaceFirst("in", "id") else it })
fun HanVariants.init(ctx: Context) { AndroidApp.init(ctx); init() }

/** The java.util.Locale of a language (its own for "follow the system"). */
val I18n.Lang.locale: Locale get() = when (this) {
    I18n.Lang.SYSTEM -> Locale.getDefault()
    I18n.Lang.ZH_TW -> Locale.TAIWAN
    I18n.Lang.ZH_HK -> Locale("zh", "HK")
    I18n.Lang.ZH_CN -> Locale.SIMPLIFIED_CHINESE
    I18n.Lang.ID -> Locale("in")
    else -> Locale(tag)
}

/** The locale for dates, numbers and the voice. */
val I18n.locale: Locale get() = if (current == I18n.Lang.ZH_TW) Locale.TAIWAN else current.locale

/**
 * A date pattern in the chosen language: [chinese] (with 月/日/週) for Chinese, otherwise [other],
 * always with that language's own weekday and month names.
 */
fun localDates(chinese: String, other: String = chinese): java.time.format.DateTimeFormatter =
    java.time.format.DateTimeFormatter.ofPattern(if (I18n.current.hanScriptChinese()) chinese else other, I18n.locale)

package io.atmos.weather.ui

import kotlin.jvm.JvmName

/** Shorthand for code outside Compose text (notifications, speech, widget views). */
fun tr(s: String): String = Temp.text(I18n.t(s))

/** A spoken label (content or state description) in the chosen language. */
fun trd(s: String): String = Temp.text(I18n.t(s))
@JvmName("trdNullable") fun trd(s: String?): String? = s?.let { Temp.text(I18n.t(it)) }
@JvmName("trdChars") fun trd(s: CharSequence): String = Temp.text(I18n.t(s.toString()))

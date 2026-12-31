@file:Suppress("ALL")
@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class, kotlinx.cinterop.BetaInteropApi::class)
package java.util
import platform.Foundation.*
/** Names of days, months, places and languages, as this device writes them. */
object Names_ { private class S(val w: kotlin.collections.List<String>, val ws: kotlin.collections.List<String>, val m: kotlin.collections.List<String>, val ms: kotlin.collections.List<String>, val am: String, val pm: String); private val kept = HashMap<String, S>()
    private fun of(l: Locale): S = synchronized(kept) { kept.getOrPut(l.toLanguageTag()) { val f = NSDateFormatter(); f.locale = NSLocale(if (l.language.isEmpty()) "en_US_POSIX" else l.toLanguageTag())
fun s(x: kotlin.collections.List<*>?) = x!!.map { it.toString() }
 S(s(f.weekdaySymbols), s(f.shortWeekdaySymbols), s(f.monthSymbols), s(f.shortMonthSymbols), f.AMSymbol ?: "AM", f.PMSymbol ?: "PM") } }
    fun weekday(l: Locale, d: Int, short: Boolean): String = of(l).let { (if (short) it.ws else it.w)[d % 7] }; fun month(l: Locale, m: Int, short: Boolean): String = of(l).let { (if (short) it.ms else it.m)[m - 1] }; fun half(l: Locale, pm: Boolean) = of(l).let { if (pm) it.pm else it.am }
    fun zone(id: String, l: Locale): String = NSTimeZone.timeZoneWithName(id)?.localizedName(NSTimeZoneNameStyle.NSTimeZoneNameStyleShortStandard, NSLocale(l.toLanguageTag())) ?: id; fun locale(x: Locale, l: Locale): String = NSLocale(l.toLanguageTag()).localizedStringForLocaleIdentifier(x.toLanguageTag()); fun country(c: String, l: Locale): String = NSLocale(l.toLanguageTag()).localizedStringForCountryCode(c) ?: c
    fun device(): String = NSLocale.preferredLanguages.firstOrNull()?.toString() ?: "zh-Hant-TW"; fun normal(s: String, f: String): String { val n = NSString.create(string = s); return when (f) { "NFC" -> n.precomposedStringWithCanonicalMapping; "NFD" -> n.decomposedStringWithCanonicalMapping; "NFKD" -> n.decomposedStringWithCompatibilityMapping; else -> n.precomposedStringWithCompatibilityMapping } } }

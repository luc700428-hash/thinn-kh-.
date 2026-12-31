@file:Suppress("ALL")
@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)
package java.util
import kotlinx.cinterop.*
import platform.posix.*
object Names_ { private val W = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun"); fun weekday(l: Locale, d: Int, short: Boolean) = if (l.language == "zh") "週一二三四五六日"[0].toString() + "一二三四五六日"[d - 1] else W[d - 1]; fun month(l: Locale, m: Int, short: Boolean) = if (l.language == "zh") "${m}月" else listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")[m - 1]; fun half(l: Locale, pm: Boolean) = if (l.language == "zh") (if (pm) "下午" else "上午") else if (pm) "PM" else "AM"; fun zone(id: String, l: Locale) = id; fun locale(x: Locale, l: Locale) = x.toString(); fun country(c: String, l: Locale) = c; fun device() = "zh-TW"; fun normal(s: String, f: String) = s }

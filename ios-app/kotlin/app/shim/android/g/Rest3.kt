@file:Suppress("ALL")
package android.icu.util
class TimeZone(val id: String) { companion object { fun getTimeZone(s: String) = TimeZone(s) } }
open class Calendar(internal val z: TimeZone) { open var timeInMillis = java.lang.System.currentTimeMillis(); protected val f = HashMap<Int, Int>(); open fun get(k: Int): Int = f[k] ?: 0; open fun set(k: Int, v: Int) { f[k] = v }; companion object { const val YEAR = 1; const val MONTH = 2; const val DAY_OF_MONTH = 5; const val HOUR_OF_DAY = 11; const val EXTENDED_YEAR = 19; const val IS_LEAP_MONTH = 22 } }
open class GregorianCalendar(z: TimeZone) : Calendar(z) { override fun get(k: Int): Int { val d = java.time.Instant.ofEpochMilli(timeInMillis).atZone(java.time.ZoneId.of(z.id)); return when (k) { YEAR -> d.year; MONTH -> d.monthValue - 1; DAY_OF_MONTH -> d.dayOfMonth; HOUR_OF_DAY -> d.hour; else -> 0 } } }
/** The lunar calendar comes from the device's own tables. */
class ChineseCalendar(z: TimeZone) : Calendar(z) { companion object { const val YEAR = 1; const val MONTH = 2; const val DAY_OF_MONTH = 5; const val HOUR_OF_DAY = 11; const val EXTENDED_YEAR = 19; const val IS_LEAP_MONTH = 22 }
    override var timeInMillis = java.lang.System.currentTimeMillis(); get() { if (f.isEmpty()) return field
        val y = (f[EXTENDED_YEAR] ?: 0) - 2637; val m = (f[MONTH] ?: 0) + 1; val d = f[DAY_OF_MONTH] ?: 1; val leap = f[IS_LEAP_MONTH] ?: 0; val first = java.time.LocalDate.of(y, 1, 20).plusDays((29.53 * (m - 1)).toLong() + d - 1 - 3)
        for (i in 0L..75L) { val t = first.plusDays(i).atTime(f[HOUR_OF_DAY] ?: 12, 0).atZone(java.time.ZoneId.of(z.id)).toInstant().toEpochMilli(); val l = android.compat.Host.lunar(t, z.id); if (l[1] == m && l[2] == d && l[3] == leap) return t }; return field }
    override fun get(k: Int): Int { val l = android.compat.Host.lunar(timeInMillis, z.id); return when (k) { MONTH -> l[1] - 1; DAY_OF_MONTH -> l[2]; IS_LEAP_MONTH -> l[3]; EXTENDED_YEAR -> l[0]; else -> 0 } } }

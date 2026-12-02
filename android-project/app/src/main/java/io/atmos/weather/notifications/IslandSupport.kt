package io.atmos.weather.notifications

import android.os.Build

/**
 * Which "island" this phone shows ongoing events in, and how thinn-khì reaches it. Everything is
 * built on Android 16's standard Live Updates (promoted ongoing notifications with a status chip),
 * which each maker maps onto its own surface; Xiaomi additionally gets its focus-notification
 * template. Where a maker only opens its island to approved partners, the same event still shows
 * as a pinned ongoing notification and on the lock screen.
 */
object IslandSupport {
    data class Surface(val brand: String, val name: String, val how: String, val full: Boolean)

    fun current(manufacturer: String = Build.MANUFACTURER.orEmpty(), sdk: Int = Build.VERSION.SDK_INT): Surface {
        val m = manufacturer.lowercase()
        val a16 = sdk >= 36
        return when {
            m.contains("xiaomi") || m.contains("redmi") || m.contains("poco") ->
                Surface("小米 / Redmi / POCO", "超級島", "小米焦點通知協定" + if (a16) " ＋ Android 16 即時動態" else "", true)
            m.contains("samsung") -> Surface("Samsung", "Now Bar 與狀態列膠囊", if (a16) "Android 16 即時動態（One UI 8 以上）" else "常駐通知（One UI 8 起支援即時動態）", a16)
            m.contains("google") -> Surface("Google Pixel", "狀態列膠囊", if (a16) "Android 16 即時動態" else "常駐通知（Android 16 起支援即時動態）", a16)
            m.contains("oneplus") || m.contains("oppo") || m.contains("realme") ->
                Surface("OPPO / OnePlus / realme", "流體雲", if (a16) "Android 16 即時動態（ColorOS 16 以上由系統顯示於流體雲）" else "常駐通知", a16)
            m.contains("vivo") || m.contains("iqoo") -> Surface("vivo / iQOO", "原子島", if (a16) "Android 16 即時動態（OriginOS 6 以上）" else "常駐通知", a16)
            m.contains("honor") -> Surface("榮耀 HONOR", "任意門膠囊", if (a16) "Android 16 即時動態（MagicOS 10 以上）" else "常駐通知", a16)
            m.contains("huawei") -> Surface("華為", "實況窗", "常駐通知（實況窗只開放合作 App）", false)
            m.contains("motorola") || m.contains("nothing") || m.contains("sony") || m.contains("asus") ->
                Surface(manufacturer, "狀態列膠囊", if (a16) "Android 16 即時動態" else "常駐通知", a16)
            else -> Surface(manufacturer.ifBlank { "Android" }, "狀態列膠囊", if (a16) "Android 16 即時動態" else "常駐通知", a16)
        }
    }

    fun isSamsung() = Build.MANUFACTURER.equals("samsung", true) || Build.BRAND.equals("samsung", true)

    /** One UI as Samsung writes it in ro.build.version.oneui (80500 = One UI 8.5); null elsewhere. */
    fun oneUi(): Int? = runCatching {
        Class.forName("android.os.SystemProperties").getMethod("get", String::class.java).invoke(null, "ro.build.version.oneui") as String
    }.getOrNull()?.trim()?.toIntOrNull()?.takeIf { it > 0 }

    /** One UI 8.5 opened the Now Bar to third-party Live Updates marked as automation notifications. */
    fun samsungNowBarOpen(version: Int? = oneUi()) = version == null || version >= 80500

    /** Every brand and how it is reached, for the settings list. */
    val all = listOf("Xiaomi", "samsung", "Google", "OnePlus", "vivo", "HONOR", "HUAWEI", "motorola")
}

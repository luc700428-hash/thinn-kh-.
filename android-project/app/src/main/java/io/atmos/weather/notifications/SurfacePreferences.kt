package io.atmos.weather.notifications

import android.content.Context

/**
 * Which kinds of events may take the status-bar Live Update chip and which may use the Xiaomi
 * Super Island. Each is the person's own choice, set in 設定 › 動態島與即時動態; everything is on
 * by default. Turning one off never hides the notification itself: it simply stays a normal
 * notification in the shade.
 */
object SurfacePreferences {
    enum class Group(val title: String, val note: String, val kinds: Set<XiaomiFocusBridge.Kind>, val live: Boolean, val island: Boolean) {
        EEW("地震速報", "倒數到搖晃抵達與預估震度", setOf(XiaomiFocusBridge.Kind.SEISMIC_EEW), live = true, island = true),
        MONITOR("地震即時監測", "測站偵測到搖晃與監測連線狀態", setOf(XiaomiFocusBridge.Kind.STATION_DETECTION), live = true, island = true),
        WARNINGS("天氣警特報", "豪雨、颱風、強風等官方警特報，顯示到失效為止", setOf(XiaomiFocusBridge.Kind.WEATHER_WARNING, XiaomiFocusBridge.Kind.WARNING_SUMMARY), live = true, island = true),
        RAIN("即將下雨", "接下來幾小時的降雨機率，雨快到時倒數", setOf(XiaomiFocusBridge.Kind.VERIFIED_MINUTE_RAIN), live = true, island = true),
        DRIVING("駕車模式", "時速、速限與前方測速", emptySet(), live = true, island = false),
        CLOCK("鬧鐘與計時器", "響鈴、稍後提醒與計時倒數", setOf(XiaomiFocusBridge.Kind.ALARM_RINGING, XiaomiFocusBridge.Kind.TIMER_RUNNING), live = true, island = true),
        UPDATE("軟體更新", "下載進度與安裝提醒", setOf(XiaomiFocusBridge.Kind.APP_UPDATE), live = true, island = true),
        QUAKE_REPORT("地震報告", "中央氣象署發布的地震報告", setOf(XiaomiFocusBridge.Kind.EARTHQUAKE_REPORT), live = false, island = true),
        DAILY("天氣摘要與生活提醒", "早晚報、穿搭與天氣小提醒", setOf(XiaomiFocusBridge.Kind.WEATHER_BRIEFING, XiaomiFocusBridge.Kind.AMBIENT_WEATHER), live = false, island = true),
        TASKS("個人事項", "你設定的事項提醒", setOf(XiaomiFocusBridge.Kind.TASK_REMINDER), live = false, island = true),
    }

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("thinn_settings", Context.MODE_PRIVATE)
    fun liveKey(g: Group) = "live_update_${g.name.lowercase()}"
    fun islandKey(g: Group) = "island_${g.name.lowercase()}"

    fun group(kind: XiaomiFocusBridge.Kind): Group? = Group.entries.firstOrNull { kind in it.kinds }

    fun live(ctx: Context, g: Group): Boolean = prefs(ctx).getBoolean(liveKey(g), true)
    fun island(ctx: Context, g: Group): Boolean = prefs(ctx).getBoolean(islandKey(g), true)
    /** Tests and unknown kinds always may. */
    fun island(ctx: Context, kind: XiaomiFocusBridge.Kind): Boolean = group(kind)?.let { island(ctx, it) } ?: true

    fun setLive(ctx: Context, g: Group, on: Boolean) = prefs(ctx).edit().putBoolean(liveKey(g), on).apply()
    fun setIsland(ctx: Context, g: Group, on: Boolean) = prefs(ctx).edit().putBoolean(islandKey(g), on).apply()
}

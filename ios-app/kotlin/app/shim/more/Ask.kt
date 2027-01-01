package android.compat
import io.atmos.weather.ui.I18n
import io.atmos.weather.ui.Temp
import kotlinx.coroutines.withTimeoutOrNull

/** What Siri says when it is asked: one or two sentences, in the app's language, written to be heard and not read. */
object Ask {
    private val c get() = android.app.Application.current
    private val p get() = c.getSharedPreferences("weather_cache", 0)
    /** The weather as it is now: fetched anew when what is there is older than twenty minutes, for as long as Siri has patience. */
    private suspend fun fresh(): Boolean {
        val now = java.lang.System.currentTimeMillis()
        if (now - p.getLong("widget_time", 0L) < 20 * 60_000L) return true
        withTimeoutOrNull(9_000) { runCatching {
            val t = io.atmos.weather.widgets.WidgetSnapshotStore.target(c); val r = io.atmos.weather.AppContainer.repository(c).load(t.city, true)
            if (r is io.atmos.weather.domain.repository.WeatherLoadResult.Success) io.atmos.weather.widgets.WidgetSnapshotStore.publish(c, r.value, t.revision)
        } }
        return now - p.getLong("widget_time", 0L) < 3 * 3600_000L
    }
    private fun said(vararg parts: String?): String {
        val l = parts.filterNotNull().filter { it.isNotBlank() }.map { I18n.t(it).trim().trimEnd('。', '.', '，', ',') }
        val s = if (han) l.joinToString("。") + "。" else l.joinToString(". ") + "."
        return if (I18n.current.tag.startsWith("zh")) io.atmos.weather.voice.V25TaiwanVoice.humanize(s) else s
    }
    private val han get() = I18n.current.tag.startsWith("zh") || I18n.current.tag == "ja"
    private fun span(): String? { val h = p.getInt("widget_high", Int.MIN_VALUE); val l = p.getInt("widget_low", Int.MIN_VALUE); return if (h == Int.MIN_VALUE || l == Int.MIN_VALUE) null else Temp.text(I18n.t("預報氣溫約 $l～$h°C")) }
    private fun degrees(key: String) = p.getInt(key, Int.MIN_VALUE).takeIf { it != Int.MIN_VALUE }?.let(Temp::of)
    private val none get() = said("目前拿不到天氣資料，請打開 App 再試一次")

    suspend fun answer(kind: String): String = runCatching {
        val now = java.lang.System.currentTimeMillis()
        when (kind) {
            "weather" -> if (!fresh()) none else {
                val place = p.getString("widget_locality", null)?.takeIf { it.isNotBlank() } ?: p.getString("widget_city", "")
                val sky = runCatching { io.atmos.weather.domain.model.WeatherCondition.valueOf(p.getString("widget_condition", "UNKNOWN") ?: "UNKNOWN") }.getOrDefault(io.atmos.weather.domain.model.WeatherCondition.UNKNOWN)
                val words = io.atmos.weather.domain.model.WeatherDescriptions.label(sky, p.getInt("widget_weather_code", -1).takeIf { it >= 0 }, null, p.getBoolean("widget_day", true))
                val head = listOfNotNull(place, degrees("widget_temp")?.let { "$it°" }, words).joinToString("，") { I18n.t(it).replace(" · ", "，") }.let { if (han) it else it.replace("，", ", ") }
                said(head, span(), p.getString("widget_outlook", ""), warning(now))
            }
            "rain" -> if (!fresh()) none else said(p.getString("widget_outlook", ""), p.getString("widget_tomorrow", ""))
            "bring" -> if (!fresh()) none else said(p.getString("widget_bring", "")!!.replace(" · ", "，"), span())
            "air" -> if (!fresh()) none else p.getInt("widget_air", -1).takeIf { it >= 0 }?.let { a -> said("空氣品質 AQI $a", when { a <= 50 -> "空氣良好，適合外出活動"; a <= 100 -> "空氣普通，敏感的人留意就好"; a <= 150 -> "敏感族群要減少戶外活動，出門戴口罩"; else -> "空氣不好，盡量留在室內" }) } ?: none
            "warning" -> { fresh(); warning(now) ?.let { said(it) } ?: said("目前沒有生效中的警特報") }
            "quake" -> { val l = io.atmos.weather.widgets.WidgetEvent.all(c, now); l.firstOrNull { it.kind == io.atmos.weather.widgets.WidgetEvent.Kind.EEW }?.let { said(it.title, it.detail) } ?: l.firstOrNull { it.kind == io.atmos.weather.widgets.WidgetEvent.Kind.QUAKE }?.let { said(it.title, it.detail) } ?: said("最近沒有新的地震報告") }
            else -> none
        }
    }.getOrElse { none }
    private fun warning(now: Long): String? = io.atmos.weather.widgets.WidgetEvent.warningSpans(c, now).filter { it.second <= now }.takeIf { it.isNotEmpty() }?.joinToString("、") { it.first }
}

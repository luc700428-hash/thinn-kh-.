package io.atmos.weather.earthquake

import android.app.Application
import io.atmos.weather.notifications.IslandContent
import io.atmos.weather.ui.I18n
import io.atmos.weather.ui.set
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** 「應該要顯示 哪一個測站檢測到多少震度的晃動 字要注意」 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "zh-rTW-mdpi", application = Application::class)
class StationNoticeTest {
    private val c get() = RuntimeEnvironment.getApplication()
    private val all = StationDetectionGate.Threshold.entries.toSet()
    private fun reading(id: String, i: Double?, gal: Double? = null) = StationDetectionGate.Reading(id, i, gal)
    @After fun chinese() { I18n.set(c, I18n.Lang.ZH_TW) }

    /** Lines of the provider's own list as it was on 2026-12-29. */
    private val csv = "loc_code,id,lat,lon,floor,code,net,time,work\n1,17E561C,23.0222,120.2238,4,710,4,2026-02-26,1\n1,12601E8,23.5766,121.3626,1,979,3,2025-12-12,1\n1,AAAAAAA,23.5,121.3,1,,3,2025-12-12,1\n"

    @Test fun aStationIsNamedByTheTownshipTheProviderGivesNotByTheNearestName() {
        val s = SeismicStationData.parseStationCsv(csv)
        assertEquals("臺南永康", StationAreas.name(c, s.getValue("17E561C").areaCode))
        assertEquals("花蓮萬榮", StationAreas.name(c, s.getValue("12601E8").areaCode))
        assertNull(StationAreas.name(c, s.getValue("AAAAAAA").areaCode)); assertNull(StationAreas.name(c, "999"))
        assertEquals(listOf("臺南北區", "花蓮市", "高雄那瑪夏", "臺中中區"), listOf("臺南市" to "北區", "花蓮縣" to "花蓮市", "高雄市" to "那瑪夏區", "臺中市" to "中區").map { StationAreas.spoken(it.first, it.second) })
        // The live frames know it too, or the reminder could not say it.
        val live = SeismicStationData.parse("""{"station":{"17E561C":{"pga":3.2,"i":2.1}},"time":1798200000000}""", s, 1_798_200_000_000L).single()
        assertEquals("710", live.areaCode); assertEquals(2.1, live.intensity!!, 0.0)
    }

    @Test fun itSaysHowStronglyAndWhere() {
        val t = StationDetectionGate.Trigger(StationDetectionGate.Threshold.DETECT_MEDIUM, "17E561C", 2.1, 3.24)
        val w = StationNotice.of(t, "臺南永康")
        assertEquals("震度 2 級 · 臺南永康測站", w.title); assertEquals("測站 17E561C · 加速度 3.2 gal\nExpTech 第三方測站，不是官方警報", w.detail)
        assertEquals("2 級", IslandContent.compose("STATION_DETECTION", w.title, w.detail).value)
        assertEquals("震度 5弱 · 臺南永康測站", StationNotice.of(t.copy(intensity = 4.7), "臺南永康").title)
        assertEquals("5弱", IslandContent.compose("STATION_DETECTION", "震度 5弱 · 臺南永康測站", "").value)
        // Without an intensity the acceleration is said, without a place the station's own number.
        val g = StationNotice.of(t.copy(intensity = null, pgaGal = 12.4), "臺南永康"); assertEquals("加速度 12 gal · 臺南永康測站", g.title); assertEquals("測站 17E561C\nExpTech 第三方測站，不是官方警報", g.detail)
        assertEquals("震度 2 級 · 測站 17E561C", StationNotice.of(t, null).title); assertEquals("加速度 3.2 gal\nExpTech 第三方測站，不是官方警報", StationNotice.of(t, null).detail)
    }

    @Test fun itReadsInEveryLanguage() {
        val t = StationDetectionGate.Trigger(StationDetectionGate.Threshold.DETECT_MEDIUM, "17E561C", 2.1, 3.24)
        for (lang in I18n.Lang.entries - I18n.Lang.SYSTEM) { I18n.set(c, lang); val place = StationAreas.name(c, "710")!!
            for (q in listOf(t, t.copy(intensity = 4.7), t.copy(intensity = null, pgaGal = 12.0))) for (p in listOf(place, null)) { val w = StationNotice.of(q, p); val title = I18n.t(w.title); val detail = I18n.t(w.detail)
                if (lang == I18n.Lang.EN && p != null && q === t) { assertEquals("Intensity 2 · Yongkang, Tainan City station", title); assertEquals("Station 17E561C · Acceleration 3.2 gal\nExpTech third-party station, not an official warning", detail) }
                if (lang == I18n.Lang.ZH_CN && p != null && q === t) assertEquals("震度 2 级 · 台南永康测站", title)
                if (lang !in listOf(I18n.Lang.ZH_TW, I18n.Lang.ZH_HK, I18n.Lang.ZH_CN, I18n.Lang.JA)) for (s in listOf(title, detail)) assertFalse("${lang.code}: $s", s.any { it in '一'..'鿿' }) } }
    }

    /** On a phone as wide as the owner's nothing of it is cut off, closed or open. */
    @Test @Config(qualifiers = "zh-rTW-w393dp-h873dp-night-xxhdpi") @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE) fun nothingIsCutOff() {
        for (place in listOf("臺南永康", "高雄那瑪夏")) { val w = StationNotice.of(StationDetectionGate.Trigger(StationDetectionGate.Threshold.DETECT_MEDIUM, "17E561C", if (place.length == 4) 2.1 else 4.7, if (place.length == 4) 3.2 else 112.0), place)
            val card = io.atmos.weather.notifications.RichNotification.Card(w.title, w.detail, footer = "thinn-khì · 12月29日 18:33", icon = io.atmos.weather.R.drawable.island_quake_0, accent = 0xFFE5484D.toInt())
            for ((name, views) in listOf("open" to io.atmos.weather.notifications.RichNotification.expanded(c.packageName, card), "closed" to io.atmos.weather.notifications.RichNotification.collapsed(c.packageName, card))) {
                val v = views.apply(android.view.ContextThemeWrapper(c, android.R.style.Theme_DeviceDefault), android.widget.FrameLayout(c)); val px = c.resources.displayMetrics.density; val wide = (302 * px).toInt()
                v.measure(android.view.View.MeasureSpec.makeMeasureSpec(wide, android.view.View.MeasureSpec.EXACTLY), android.view.View.MeasureSpec.makeMeasureSpec(0, android.view.View.MeasureSpec.UNSPECIFIED)); v.layout(0, 0, wide, v.measuredHeight)
                val b = android.graphics.Bitmap.createBitmap(wide, v.measuredHeight, android.graphics.Bitmap.Config.ARGB_8888); b.eraseColor(0xFF1A1A1E.toInt()); v.draw(android.graphics.Canvas(b)); java.io.File("build/weather-info-renders").apply { mkdirs() }.resolve("station-$name-${place.length}.png").outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
                val head = v.findViewById<android.widget.TextView>(io.atmos.weather.R.id.notif_headline); assertEquals("$name $place", 0, head.layout.getEllipsisCount(head.lineCount - 1)); assertEquals("$name $place", 1, head.lineCount); if (name == "closed") assertFalse(v.findViewById<android.widget.TextView>(io.atmos.weather.R.id.notif_subtitle).text.contains('\n'))
                if (name == "open") { val sub = v.findViewById<android.widget.TextView>(io.atmos.weather.R.id.notif_subtitle); assertEquals(0, sub.layout.getEllipsisCount(sub.lineCount - 1)); assertEquals(2, sub.lineCount) } } } }

    @Test fun ofSeveralStationsTheStrongestThatIsSureIsNamed() {
        val gate = StationDetectionGate()
        assertNull(gate.observe(listOf(reading("A", 1.2), reading("B", 3.1), reading("C", 0.2)), 0, all))
        assertNull(gate.observe(listOf(reading("A", 1.3), reading("B", 3.4), reading("C", 0.2)), 1000, all))
        // C jumps for one picture only: that is a fault or a slammed door, and is not what is told.
        val t = gate.observe(listOf(reading("A", 1.2), reading("B", 3.3, 7.0), reading("C", 6.8)), 2000, all)!!
        assertEquals("B", t.stationId); assertEquals(3.3, t.intensity!!, 0.0); assertEquals(StationDetectionGate.Threshold.DETECT_MEDIUM, t.threshold)
        // And then two minutes of quiet, as before.
        for (k in 3..100) assertNull(gate.observe(listOf(reading("A", 1.2), reading("B", 3.3)), k * 1000L, all))
    }

    @Test fun oneStationForThreePicturesIsStillWhatItTakes() {
        val gate = StationDetectionGate(); val weak = setOf(StationDetectionGate.Threshold.DETECT_WEAK)
        assertNull(gate.observe(listOf(reading("A", 1.2)), 0, weak)); assertNull(gate.observe(listOf(reading("B", 1.2)), 1000, weak)); assertNull(gate.observe(listOf(reading("A", 1.2)), 2000, weak)); assertNull(gate.observe(emptyList(), 3000, weak))
        assertNull(gate.observe(listOf(reading("A", 1.2)), 4000, weak)); assertNull(gate.observe(listOf(reading("A", 1.2)), 20_000, weak)); assertNull(gate.observe(listOf(reading("A", 1.2)), 21_000, weak))
        assertEquals("A", gate.observe(listOf(reading("A", 1.2)), 22_000, weak)!!.stationId); assertNull(gate.observe(listOf(reading("A", 1.2)), 23_000, emptySet()))
    }
}

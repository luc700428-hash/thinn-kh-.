package io.atmos.weather.melt

import android.app.Application
import io.atmos.weather.domain.model.GeoPoint
import io.atmos.weather.domain.model.WeatherCity
import io.atmos.weather.life.LifeStore
import io.atmos.weather.life.NatureWatch
import io.atmos.weather.ocean.MarineHour
import io.atmos.weather.ocean.MarineRepository
import io.atmos.weather.ocean.MarineSnapshot
import io.atmos.weather.presentation.home.HomeCardLayout
import io.atmos.weather.snow.Peak
import io.atmos.weather.snow.PeakSnow
import io.atmos.weather.ui.I18n
import io.atmos.weather.ui.SegmentRoom
import io.atmos.weather.ui.set
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.ZoneId

/** r166: what each person had arranged on the home page stays theirs, everything can be found, and the switches have room for their words. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "zh-rTW-mdpi", application = Application::class)
class MeltedTogetherTest {
    private val c get() = RuntimeEnvironment.getApplication()
    private val saved get() = c.getSharedPreferences("thinn_settings", 0)
    private val all = listOf("outing", "forecast", "daily", "radar", "isle", "details", "commute", "key")
    @Before fun clean() { saved.edit().clear().commit(); I18n.set(c, I18n.Lang.ZH_TW) }

    @Test fun aNewHomePageShowsEveryCardButTheLast() {
        assertEquals(all, HomeCardLayout.order(c))
        assertEquals(all - "key", HomeCardLayout.order(c) - HomeCardLayout.hidden(c))
        assertEquals(HomeCardLayout.titles.keys, all.toSet())
    }

    /** What r166 to r171 left behind: 24 小時預報, 降雨雷達 and 天氣細節與空氣品質 switched off without being asked to. */
    private fun melted(order: String?, before: Set<String>?, hidden: Set<String>?) { saved.edit().clear().putBoolean("home_melted_r166", true).apply { if (order != null) putString("home_card_order_v19", order); if (before != null) putStringSet("home_card_hidden_before_r166", before); if (hidden != null) putStringSet("home_card_hidden_v19", hidden) }.commit() }

    @Test fun theCardsThatWereSwitchedOffAreBack() {
        val order = """["daily","details","isle","radar","outing","forecast","commute","key"]"""
        // Somebody who had put away 通勤 and 重點: only those two stay away, and the order stays.
        melted(order, setOf("commute", "key"), setOf("forecast", "radar", "details", "commute", "key"))
        assertEquals(setOf("commute", "key"), HomeCardLayout.hidden(c))
        assertEquals(listOf("daily", "details", "isle", "radar", "outing", "forecast", "commute", "key"), HomeCardLayout.order(c))
        // Somebody who had never arranged anything, and one who saved the short page as it stood.
        melted(null, null, null); assertEquals(setOf("key"), HomeCardLayout.hidden(c))
        melted("""["outing","daily","isle","forecast","radar","details","commute","key"]""", null, setOf("forecast", "radar", "details", "commute", "key", "daily"))
        assertEquals(setOf("key", "daily"), HomeCardLayout.hidden(c))
    }

    @Test fun whatThePersonHidesAfterwardsStaysHidden() {
        melted(null, null, null)
        HomeCardLayout.save(c, HomeCardLayout.order(c), HomeCardLayout.hidden(c) + "radar")
        repeat(3) { assertTrue("radar" in HomeCardLayout.hidden(c)); assertFalse("forecast" in HomeCardLayout.hidden(c)) }
    }

    @Test fun anArrangementFromBeforeIsLeftAsItWas() {
        saved.edit().putString("home_card_order_v19", """["daily","details","radar","outing","forecast","commute","key"]""").putStringSet("home_card_hidden_v19", setOf("commute", "key")).commit()
        assertEquals(listOf("daily", "details", "radar", "isle", "outing", "forecast"), HomeCardLayout.order(c) - HomeCardLayout.hidden(c))
        assertEquals(all.toSet(), HomeCardLayout.order(c).toSet())
    }

    @Test fun everyFeatureIsFoundByItsNameInEveryLanguage() {
        for (lang in I18n.Lang.entries) { I18n.set(c, lang)
            for (f in MeltIndex.features + MeltIndex.settings) {
                assertTrue("${lang.code}: ${f.title}", MeltIndex.find(f.title, true).any { it.title == f.title })
                val word = io.atmos.weather.ui.trd(f.title); assertTrue("${lang.code}: $word", MeltIndex.find(word, true).any { it.title == f.title }) } }
        I18n.set(c, I18n.Lang.ZH_TW)
        assertEquals("降雨雷達", MeltIndex.find("降雨雷達", true).first().title)
        assertTrue(MeltIndex.find("台灣", true).isNotEmpty()); assertTrue(MeltIndex.find("", true).isEmpty()); assertTrue(MeltIndex.find("沒有這種東西", true).isEmpty())
        // Abroad, what only Taiwan's own services give is not offered.
        assertTrue(MeltIndex.shown(false).flatMap { it.second }.none { it.home })
    }

    @Test fun aWayInNamesThePageWhatItShowsAndTheCard() {
        val m = MeltControl(); m.follow("melt:RAIN:near:r-layer")
        assertTrue(m.open); assertEquals(Subject.RAIN, m.subject); assertEquals("near", m.show(Subject.RAIN)); assertEquals("r-layer", m.wanted?.card); assertTrue(m.wanted!!.far)
        // Open already: the strip travels there by itself.
        m.go(Subject.SAFE); assertEquals(Subject.RAIN, m.subject); assertEquals(Subject.SAFE, m.goal)
        m.close(); assertFalse(m.open); assertNull(m.goal); assertNull(m.wanted); assertEquals("near", m.show(Subject.RAIN))
    }

    @Test fun snowMoonMeteorsAndWavesAreToldOnceAndOnlyWhenTheyAreWorthIt() {
        val zone = ZoneId.of("Asia/Taipei"); val city = WeatherCity("t", "臺南", GeoPoint(23.0, 120.2)); val day = LocalDate.of(2026, 12, 14)
        fun at(d: LocalDate, h: Int, m: Int = 0) = d.atTime(h, m).atZone(zone).toInstant()
        // Off until it is wanted; the switch at the foot of the page is the one kept.
        assertTrue(LifeStore.nature(c).isEmpty()); Tells.all.first { it.id == NatureWatch.SNOW }.set(c, true); assertEquals(setOf("snow"), LifeStore.nature(c)); Tells.all.first { it.id == "snow" }.set(c, false); assertTrue(LifeStore.nature(c).isEmpty())
        assertNull(NatureWatch.snow(listOf(PeakSnow(Peak.HEHUAN, 35, 0, null, -1.0)), day))
        assertEquals("合歡山可能下雪", NatureWatch.snow(listOf(PeakSnow(Peak.HEHUAN, 60, 0, null, -3.0), PeakSnow(Peak.DATUN, 41, 0, null, 1.0)), day)!!.title)
        assertEquals("今晚是雙子座流星雨的高峰", NatureWatch.meteors(at(day, 18), zone)!!.title)
        assertNull("not at noon", NatureWatch.meteors(at(day, 12), zone)); assertNull("not the day after", NatureWatch.meteors(at(day.plusDays(1), 18), zone))
        // Over a month the moon is told on some evenings, never when little of it is lit, and always before it is up.
        val told = (0 until 30).flatMap { d -> (16..22).mapNotNull { h -> NatureWatch.moon(city, at(day.plusDays(d.toLong()), h), zone) } }.distinctBy { it.key }
        assertTrue("${told.size}", told.size in 4..12); assertTrue(told.all { it.text.contains("東") })
        fun sea(h: Double) = at(day, 9).let { t -> val hour = MarineHour(t, h, null, null, null, null, null, null, null, null); MarineSnapshot(MarineRepository.places.first { it.id == "tainan" }, 23.0, 120.0, hour, listOf(hour), t) }
        assertNull(NatureWatch.waves(sea(1.8), at(day, 9), day)); assertEquals("臺南外海有大浪", NatureWatch.waves(sea(3.1), at(day, 9), day)!!.title)
        assertTrue(LifeStore.claim(c, "nature:x")); assertFalse(LifeStore.claim(c, "nature:x")); assertTrue(LifeStore.claimed(c, "nature:x")); assertFalse(LifeStore.claimed(c, "nature:y"))
    }

    @Test fun aWordInTheMiddleOfASentenceIsWrittenSmallAndANameIsNot() {
        fun line() = io.atmos.weather.widgets.game.say("看雷達，約 {n} 分鐘後下{x}", "n" to 15, "x" to io.atmos.weather.ui.trd("小雨"))
        I18n.set(c, I18n.Lang.EN); assertEquals("Radar shows light rain in about 15 min", line())
        assertTrue(io.atmos.weather.ui.trd("現在") == "Now" && io.atmos.weather.ui.trd("今天") == "Today")
        assertEquals("Today 17° ~ 26°, now 20°.", io.atmos.weather.ui.trd("今天 17° ~ 26°，現在 20°。"))
        assertEquals("UV up to 5.", io.atmos.weather.ui.trd("紫外線最高 5。"))
        I18n.set(c, I18n.Lang.JA); assertEquals("風", io.atmos.weather.ui.trd("風")); assertEquals("開始", io.atmos.weather.ui.trd("開始"))
        I18n.set(c, I18n.Lang.ZH_TW); assertEquals("看雷達，約 15 分鐘後下小雨", line())
    }

    @Test fun aLongWordGetsMoreRoomAndTheDropLandsOnIt() {
        val even = SegmentRoom(floatArrayOf(1f, 1f, 1f))
        for (i in 0..2) { assertEquals(1f / 3, even.wide(i.toFloat()), 1e-5f); assertEquals((i + .5f) / 3, even.middle(i.toFloat()), 1e-5f) }
        val r = SegmentRoom(floatArrayOf(30f, 90f, 60f))
        assertEquals(1f, r.wide(0f) + r.wide(1f) + r.wide(2f), 1e-5f); assertEquals(.5f, r.wide(1f), 1e-5f)
        for (i in 0..2) { assertEquals(i, r.under(r.middle(i.toFloat()))); assertEquals(i.toFloat(), r.at(r.middle(i.toFloat())), 1e-4f) }
        assertEquals(0, r.under(0f)); assertEquals(2, r.under(.999f)); assertEquals(0f, r.at(-1f), 0f); assertEquals(2f, r.at(2f), 0f)
        // Between two parts the drop never jumps.
        var last = r.middle(0f); for (k in 1..200) { val at = r.middle(k / 100f); assertTrue(at >= last && at - last < .01f); last = at }
    }
}

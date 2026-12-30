package io.atmos.weather.widgets

import io.atmos.weather.ui.set

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ProgressBar
import io.atmos.weather.alerts.WarningCountyAtlas
import io.atmos.weather.domain.model.WeatherCondition
import io.atmos.weather.ui.I18n
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * r89 card widgets: all eight drawn at every shape (one row, small, wide, tall and large) in every
 * look (white, dark, weather sky and clear), with the launcher's live views (clock, countdown,
 * warning badge, the animated Q character) placed on top and inside the card.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "zh-rTW-xxhdpi", application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CardWidgetsRenderingTest {
    private val context get() = RuntimeEnvironment.getApplication()
    private val output = File("build/card-renders").apply { mkdirs() }
    private val now = System.currentTimeMillis()

    private fun data(condition: WeatherCondition, day: Boolean, events: List<WidgetEvent.Event> = emptyList(), alarmAt: Long? = null) =
        OpticalWidgetData("臺南市", "22°", condition, day, now, WidgetPresentationRules.Freshness.FRESH, "10%", "最高 26°  最低 18°", "68%", "2.8 m/s", "40", "3.2",
            listOf(0, 1, 2, 61, 3, 95).mapIndexed { i, code -> WidgetHour("${12 + i * 3}:00", "${22 + listOf(0, 3, 4, 0, -2, -3)[i]}°", "${listOf(0, 10, 30, 80, 40, 20)[i]}%", code, i < 3) },
            if (alarmAt != null) "12/16 07:00 · 晨跑" else "尚未設定鬧鐘", alarmAt, "12/16 09:30 · 牙醫回診", "", "", false, 2,
            listOf(Triple("今天", "18–26°", 2), Triple("明天", "17–22°", 61), Triple("週四", "16–21°", 3), Triple("週五", "15–23°", 0), Triple("週六", "16–24°", 0),
                Triple("週日", "17–25°", 1)).mapIndexed { i, (l, r, c) -> WidgetDay(l, r, if (i == 1) "80%" else "", c, r.substringBefore("–").toInt(), r.substringAfter("–").removeSuffix("°").toInt()) },
            "15:00 前後可能下雨", "明天 17~22°，比今天涼 4°", "帶把折疊傘比較安心 · 短袖，早晚帶件薄外套", events.firstOrNull(), events)

    @Before fun seed() {
        context.getSharedPreferences("weather_cache", 0).edit().putInt("widget_temp", 22).putInt("widget_feels", 23).putInt("widget_high", 26).putInt("widget_low", 18)
            .putInt("widget_air", 42).putFloat("widget_pm25", 10f).putFloat("widget_o3", 15f).putInt("widget_rain", 10).putFloat("widget_uv", 3.2f)
            .putLong("widget_target_lat", 23.03.toBits()).putLong("widget_target_lon", 120.17.toBits()).putString("widget_county", "臺南市")
            .putString("widget_locality", "安南區").putString("widget_city", "臺南市").commit()
        context.getSharedPreferences("thinn_settings", 0).edit().putBoolean("reduce_motion", false).putBoolean("widget_motion_enabled", true).commit()
    }

    @After fun back() = I18n.set(context, I18n.Lang.ZH_TW)

    private fun theme(mode: CardTheme.Mode, opacity: Float = 1f) = context.getSharedPreferences("thinn_settings", 0).edit()
        .putInt("widget_card_mode", mode.ordinal).putFloat("widget_card_opacity", opacity).putBoolean("widget_buddy_visible", true).commit()

    /** The widget as a launcher shows it: the RemoteViews applied and drawn over a wallpaper. */
    private fun render(kind: CardKind, d: OpticalWidgetData, w: Float, h: Float, atlas: WarningCountyAtlas?, reaction: String? = null): Pair<Bitmap, View> {
        val pic = cardPicture(context, kind, d, w, h, atlas)
        val density = context.resources.displayMetrics.density
        val parent = FrameLayout(context)
        val view = cardRemote(context, d, pic, reaction, motion = true).apply(context, parent)
        val pw = (w * density).toInt(); val ph = (h * density).toInt()
        val pad = (12 * density).toInt()
        view.measure(View.MeasureSpec.makeMeasureSpec(pw, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(ph, View.MeasureSpec.EXACTLY))
        view.layout(0, 0, pw, ph)
        val out = Bitmap.createBitmap(pw + pad * 2, ph + pad * 2, Bitmap.Config.ARGB_8888)
        val cv = Canvas(out)
        cv.drawPaint(Paint().apply { shader = LinearGradient(0f, 0f, out.width.toFloat(), out.height.toFloat(), 0xFF6F9CC8.toInt(), 0xFFB98FB0.toInt(), Shader.TileMode.CLAMP) })
        cv.translate(pad.toFloat(), pad.toFloat())
        view.draw(cv)
        return out to view
    }

    private fun save(b: Bitmap, name: String) = File(output, "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }

    private fun descendants(v: View): List<View> = listOf(v) + if (v is ViewGroup) (0 until v.childCount).flatMap { descendants(v.getChildAt(it)) } else emptyList()

    private val shapes = listOf("strip" to (360f to 80f), "small" to (170f to 170f), "wide" to (360f to 170f), "tall" to (170f to 360f), "large" to (360f to 360f))

    @Test(timeout = 600_000) fun everyCardDrawsAtEveryShapeInEveryLook() {
        val atlas = runBlocking { WarningCountyAtlas.load(context) }
        val warn = listOf(WidgetEvent.Event(WidgetEvent.Kind.WARNING, "豪雨特報", "有效至 23:00", now + 3600_000),
            WidgetEvent.Event(WidgetEvent.Kind.WARNING, "陸上強風特報", "有效至 23:00", now + 3600_000))
        for (mode in listOf(CardTheme.Mode.LIGHT, CardTheme.Mode.DARK, CardTheme.Mode.SKY, CardTheme.Mode.CLEAR)) {
            theme(mode)
            for (kind in CardKind.entries) {
                val d = when (kind) {
                    CardKind.ALERT -> data(WeatherCondition.RAIN, true, warn)
                    CardKind.CLOCK -> data(WeatherCondition.PARTLY_CLOUDY, true, alarmAt = now + 5 * 3600_000)
                    CardKind.OUTING -> data(WeatherCondition.RAIN, true)
                    else -> data(WeatherCondition.PARTLY_CLOUDY, true)
                }
                for ((shape, size) in shapes) {
                    val (w, h) = size
                    val (bmp, view) = render(kind, d, w, h, atlas)
                    val all = descendants(view)
                    // Every live view sits inside the card.
                    all.filter { it.visibility == View.VISIBLE && it.id != View.NO_ID && it.parent === view.findViewById<View>(io.atmos.weather.R.id.card_stage) }.forEach { v ->
                        assertTrue("${kind}/$shape ${context.resources.getResourceEntryName(v.id)} inside", v.left >= -1 && v.top >= -1 &&
                            v.right <= view.width + 1 && v.bottom <= view.height + 1)
                    }
                    if (shape != "strip" || kind != CardKind.ALERT) assertTrue("$kind/$shape has the animated character", all.any { it is ProgressBar && it.visibility == View.VISIBLE })
                    save(bmp, "${kind.name.lowercase()}-$shape-${mode.name.lowercase()}")
                }
            }
        }
    }

    @Test fun aTapPlaysAReactionWithAReplyAndMotionOffStandsStill() {
        theme(CardTheme.Mode.LIGHT)
        val d = data(WeatherCondition.CLEAR, true)
        val (bmp, view) = render(CardKind.WEATHER, d, 360f, 170f, null, reaction = "好舒服～")
        val say = descendants(view).firstOrNull { it.id == io.atmos.weather.R.id.q3_say }
        assertNotNull("reply bubble", say)
        assertEquals(View.VISIBLE, say!!.visibility)
        save(bmp, "reaction-weather-wide")
        context.getSharedPreferences("thinn_settings", 0).edit().putBoolean("widget_motion_enabled", false).commit()
        val pic = cardPicture(context, CardKind.WEATHER, d, 170f, 170f)
        val still = cardRemote(context, d, pic, null, motion = false).apply(context, FrameLayout(context))
        assertTrue(descendants(still).any { it.id == io.atmos.weather.R.id.q3_still })
        assertTrue(descendants(still).none { it is ProgressBar })
    }

    /** 2026-12-22: a two-line reply lay over the buddy's eyes. */
    @Test fun aReplyNeverCoversTheFace() {
        theme(CardTheme.Mode.DARK)
        for (words in listOf("好癢～哈哈哈！", "67～67～", "也太扯了吧！", "好 Chill～", "Lately everything feels so easy")) for (side in listOf(60f, 72f, 96f, 140f)) for (room in listOf(0f, 40f, 200f)) {
            val s = Speech.of(words, side, room)
            // Every character's head starts below an eighth of its place.
            val head = s.down + (side - s.down) * .12f
            if (s.down < side * .55f) assertTrue("$words $side $room: ${s.height} over $head", s.height <= head + .1f)
            assertTrue("too small to read: $s", s.font >= 9f); assertTrue(s.reach <= maxOf(0f, room) + .1f)
        }
        var n = 0
        for ((w, h) in listOf(360f to 170f, 360f to 360f, 170f to 170f)) for (words in listOf("好癢～哈哈哈！", "看我浪子踢球！")) {
            val (bmp, view) = render(CardKind.WEATHER, data(WeatherCondition.CLOUDY, true), w, h, null, reaction = words)
            val all = descendants(view); val say = all.firstOrNull { it.id == io.atmos.weather.R.id.q3_say && it.visibility == View.VISIBLE } as? android.widget.TextView ?: continue
            val actor = all.first { it.id == io.atmos.weather.R.id.q3_actor }; save(bmp, "speech-${w.toInt()}x${h.toInt()}-${n++}")
            assertEquals("cut off", 0, say.layout.getEllipsisCount(say.layout.lineCount - 1))
            val head = actor.paddingTop + (actor.height - actor.paddingTop) * .12f
            assertTrue("$words covers the face: ${say.bottom} over $head", say.bottom <= head + 3f)
        }
        assertTrue(n > 0)
    }

    @Test fun aQuakeReportOrWarningTurnsTheCharacterIntoTheQuakeBull() {
        theme(CardTheme.Mode.LIGHT)
        val report = WidgetEvent.Event(WidgetEvent.Kind.QUAKE, "M 4.8 · 花蓮縣近海", "中央氣象署地震報告 · 最大震度 4", now + WidgetEvent.QUAKE_MS)
        val warning = WidgetEvent.Event(WidgetEvent.Kind.EEW, "地震速報 · 規模 6.1", "花蓮縣近海 · 最大震度 5 強", now + 60_000)
        var bulls = 0
        for (event in listOf(report, warning)) for (kind in listOf(CardKind.WEATHER, CardKind.CITY, CardKind.HOURLY)) for ((w, h) in listOf(360f to 170f, 360f to 360f)) {
            val d = data(WeatherCondition.CLEAR, true, listOf(event))
            // Wherever the card has room for its character, the bull takes that place.
            if (cardPicture(context, kind, d, w, h).buddy == null) continue
            val (bmp, view) = render(kind, d, w, h, null)
            val all = descendants(view)
            assertTrue("$kind ${event.kind} ${w}x$h shows the bull", all.any { it.id == io.atmos.weather.R.id.buddy_bull })
            assertTrue("$kind ${event.kind} ${w}x$h hides the Q character", all.none { it is ProgressBar && it.visibility == View.VISIBLE })
            save(bmp, "quake-bull-${kind.name.lowercase()}-${event.kind.name.lowercase()}-${w.toInt()}x${h.toInt()}")
            bulls++
        }
        assertTrue("the bull showed on some card", bulls > 0)
        // Back to the Q character once the event is over.
        val (_, calm) = render(CardKind.WEATHER, data(WeatherCondition.CLEAR, true), 360f, 170f, null)
        assertTrue(descendants(calm).none { it.id == io.atmos.weather.R.id.buddy_bull })
    }

    @Test fun everyWeatherHasItsCharacterAndTheAirWidgetMasksUp() {
        theme(CardTheme.Mode.DARK)
        val cases = listOf(WeatherCondition.CLEAR to true, WeatherCondition.CLEAR to false, WeatherCondition.PARTLY_CLOUDY to false, WeatherCondition.CLOUDY to true,
            WeatherCondition.RAIN to true, WeatherCondition.THUNDERSTORM to true, WeatherCondition.SNOW to true, WeatherCondition.FOG to true, WeatherCondition.HAZE to true)
        assertEquals(cases.size, cases.map { (c, day) -> q3Kind(c, day) }.toSet().size)
        assertEquals(Q3Resources.Kind.SUN_HOT, q3Kind(WeatherCondition.CLEAR, true, tempC = 33))
        assertEquals(Q3Resources.Kind.CLOUD_COLD, q3Kind(WeatherCondition.CLOUDY, true, tempC = 9))
        assertEquals(Q3Resources.Kind.SUN_MASK, q3Kind(WeatherCondition.CLEAR, true, aqi = 160))
        context.getSharedPreferences("weather_cache", 0).edit().putInt("widget_air", 168).putFloat("widget_pm25", 62f).commit()
        val pic = cardPicture(context, CardKind.AIR, data(WeatherCondition.PARTLY_CLOUDY, true), 360f, 170f)
        assertEquals(Q3Resources.Kind.SUN_MASK, pic.buddyKind)
        val (bmp, _) = render(CardKind.AIR, data(WeatherCondition.PARTLY_CLOUDY, true), 360f, 170f, null)
        save(bmp, "air-unhealthy-wide-dark")
    }

    @Test fun customColoursPaintOneTwoOrThreeColourCardsWithReadableWords() {
        val p = context.getSharedPreferences("thinn_settings", 0)
        val cases = listOf(CardTheme.Palettes.solo[2], CardTheme.Palettes.duo[2], CardTheme.Palettes.trio[0], CardTheme.Palettes.trio[1])
        cases.forEachIndexed { i, palette ->
            val blend = CardTheme.Blend.entries[i % 3]
            CardTheme.save(context, CardTheme.Settings(CardTheme.Mode.CUSTOM, 1f, true, palette.colors, blend))
            val s = CardTheme.read(context)
            assertEquals(palette.colors, s.colors); assertEquals(blend, s.blend)
            val colors = CardTheme.colors(s, false, WeatherCondition.CLEAR, true)
            // Words keep contrast with the card whatever the colours.
            val bg = palette.colors.map { CardTheme.luminance(it) }.average()
            val fg = CardTheme.luminance(colors.fg)
            assertTrue("${palette.name} contrast", (maxOf(bg, fg) + .05) / (minOf(bg, fg) + .05) >= 2.2)
            val (bmp, _) = render(if (i % 2 == 0) CardKind.WEATHER else CardKind.HOURLY, data(WeatherCondition.CLEAR, true), 360f, 170f, null)
            save(bmp, "custom-${i}-${blend.name.lowercase()}")
        }
        p.edit().remove("widget_card_colors").commit()
    }

    @Test fun theWidgetPlaceFollowsThePhoneOnlyWhenItReallyMoves() {
        val home = io.atmos.weather.domain.model.GeoPoint(23.4801, 120.4491)
        assertTrue(!WidgetLocation.moved(home, io.atmos.weather.domain.model.GeoPoint(23.4810, 120.4495)))
        assertTrue(WidgetLocation.moved(home, io.atmos.weather.domain.model.GeoPoint(23.5000, 120.4491)))
        // Without 一律允許 the background keeps the last place the app saw.
        assertTrue(!WidgetLocation.canFollow(context))
        val src = File("src/main/java/io/atmos/weather/widgets/WidgetSync.kt").readText()
        assertTrue(src.indexOf("WidgetLocation.refresh(context)") in 0 until src.indexOf("AppContainer.repository(context).load(city,asked)"))
    }

    @Test fun aLongPlaceNameShortensToTheDistrict() {
        val raw = "台灣 · 嘉義市東區"
        assertEquals(raw, fitPlaceName(raw, "嘉義市") { true })
        assertEquals("嘉義市東區", fitPlaceName(raw, "嘉義市") { it.length <= 5 })
        assertEquals("東區", fitPlaceName(raw, "嘉義市") { it.length <= 3 })
        assertEquals("東區", fitPlaceName(raw, null) { it.length <= 3 })
        assertEquals("東區", fitPlaceName(raw, "嘉義市") { false })
    }

    @Test fun theOldAppearanceCarriesOverAndThePlaceStaysPrivate() {
        val p = context.getSharedPreferences("thinn_settings", 0)
        p.edit().remove("widget_card_mode").remove("widget_card_opacity").putInt("widget_bg_mode", WidgetStyle.Mode.SOLID.ordinal)
            .putInt("widget_bg_color", 0xFF1C1C1E.toInt()).putFloat("widget_bg_alpha", .7f).commit()
        // A colour chosen before r89 is kept: it becomes 自訂配色 with that colour.
        assertEquals(CardTheme.Mode.CUSTOM, CardTheme.read(context).mode)
        assertEquals(listOf(0xFF1C1C1E.toInt()), CardTheme.read(context).colors)
        assertEquals(.7f, CardTheme.read(context).opacity, .001f)
        p.edit().remove("widget_card_mode").putInt("widget_bg_mode", WidgetStyle.Mode.GLASS.ordinal).commit()
        assertEquals(CardTheme.Mode.SYSTEM, CardTheme.read(context).mode)
        val hidden = WidgetCustom.private(data(WeatherCondition.CLEAR, true), WidgetCustom.Settings(hidePlace = WidgetCustom.Privacy.ALWAYS), false)
        val cd = CardData.read(context, hidden)
        assertEquals("目前位置", cd.place.name)
        assertEquals(null, cd.place.county)
    }
}

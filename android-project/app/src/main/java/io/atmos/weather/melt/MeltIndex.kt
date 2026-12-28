package io.atmos.weather.melt

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.atmos.weather.AppContainer
import io.atmos.weather.comfort.ComfortStore
import io.atmos.weather.domain.model.GeoPoint
import io.atmos.weather.life.FamilyCare
import io.atmos.weather.life.LifeStore
import io.atmos.weather.location.PlaceNow
import io.atmos.weather.location.PlacePreview
import io.atmos.weather.ui.I18n
import io.atmos.weather.ui.IOSColors
import io.atmos.weather.ui.appleBouncingScroll
import io.atmos.weather.ui.Temp
import io.atmos.weather.ui.trd
import io.atmos.weather.widgets.game.say
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import io.atmos.weather.ui.AppText as Text

/**
 * Everything the app can do, by the name people know it by, and where it is now. The search finds it here, and a test
 * goes through the list so that nothing that was once in the app is left without a way to it.
 * [open]: the names the home page opens things by; several are joined by 「+」 and lie on each other in that order.
 */
internal class Feature(val title: String, val now: String, val icon: ImageVector, val tint: Color, val open: String, /** Other words people look for it with. */ val words: String = "", /** Only where Taiwan's own services hold. */ val home: Boolean = false)

internal object MeltIndex {
    private val C = IOSColors
    val groups: List<Pair<String, List<Feature>>> = listOf(
        "今天" to listOf(
            Feature("今日概況", "今天", Icons.Rounded.WbSunny, C.green, "melt:DAY:temp:d-wear", "穿搭 穿什麼 外套 雨具"),
            Feature("24 小時預報", "今天的時間條", Icons.Rounded.Schedule, C.orange, "melt:DAY:temp", "逐時 溫度"),
            Feature("未來 6 小時重點", "今天：今日重點", Icons.Rounded.Star, C.yellow, "melt:DAY:temp:d-note", "重點"),
            Feature("7 天預報", "首頁和今天", Icons.Rounded.CalendarMonth, C.blue, "melt:DAY:temp:d-week", "一週 週末"),
            Feature("天氣細節與空氣品質", "今天：細節", Icons.Rounded.Air, C.teal, "melt:DAY:temp:d-more", "濕度 風速 紫外線 能見度 氣壓 PM2.5 AQI"),
            Feature("出門時段與生活指數", "今天的時間條", Icons.Rounded.DirectionsWalk, C.green, "melt:DAY:temp:d-best", "散步 晾衣 洗車 曬衣"),
            Feature("天氣鬧鐘", "今天：接下來", Icons.Rounded.Alarm, C.orange, "melt:DAY::d-list+alarm", "起床"),
            Feature("我的事項", "今天：接下來", Icons.Rounded.Checklist, C.indigo, "melt:DAY::d-list+tasks", "待辦 提醒"),
            Feature("行事曆天氣", "今天：接下來", Icons.Rounded.CalendarMonth, C.red, "melt:DAY::d-list+life:calendar", "行程"),
            Feature("碼錶", "今天：接下來", Icons.Rounded.Timer, C.gray, "melt:DAY::d-list+util:碼錶", "計時"),
            Feature("氣壓不適預警", "今天：細節和提醒", Icons.Rounded.Speed, C.purple, "melt:DAY:temp:d-more+life:pressure", "頭痛 關節"),
            Feature("氣象單位換算", "長按任何一個數字", Icons.Rounded.SwapHoriz, C.gray, "melt:DAY:temp:d-more+util:氣象單位換算", "華氏 公里"),
            Feature("通勤天氣", "今天：路上", Icons.Rounded.DirectionsWalk, C.blue, "melt:DAY::d-go", "家 公司 學校"),
            Feature("火車、高鐵與駕車模式", "今天：路上", Icons.Rounded.Train, C.blue, "melt:DAY::d-go+life:transit", "台鐵 測速 開車", home = true)),
        "雨和天空" to listOf(
            Feature("降雨雷達", "雨：3D 島上播放", Icons.Rounded.Radar, C.blue, "melt:RAIN:isle", "回波 下雨"),
            Feature("這裡的雨", "首頁和雨", Icons.Rounded.Umbrella, C.blue, "melt:RAIN:near", "降雨雷達卡", home = true),
            Feature("全球雷達", "雨：拉到最遠", Icons.Rounded.Public, C.indigo, "melt:RAIN:globe", "東亞 國外"),
            Feature("放大到自己的鎮", "雨：兩指拉近", Icons.Rounded.OpenInFull, C.blue, "melt:RAIN:near", "臺灣高解析 縮小", home = true),
            Feature("雷達的時間", "雨的時間條", Icons.Rounded.PlayArrow, C.blue, "melt:RAIN:isle", "播放 前一張 後一張"),
            Feature("回波透明度", "雨：疊在島上", Icons.Rounded.Tune, C.gray, "melt:RAIN:isle:r-layer", "濃淡", home = true),
            Feature("衛星雲圖與天氣圖", "雨：疊在島上", Icons.Rounded.Cloud, C.cyan, "melt:RAIN:isle:r-layer+satellite", "等壓線 等溫線 雲"),
            Feature("即時通知", "雨和平安的提醒", Icons.Rounded.NotificationsActive, C.red, "melt:RAIN:isle:rain-tell+life:live", "快下雨"),
            Feature("回報天氣", "首頁和雨", Icons.Rounded.Campaign, C.green, "melt:RAIN:isle:r-report", "你那裡呢"),
            Feature("光點臺灣", "臺灣", Icons.Rounded.Public, C.green, "melt:ISLE:temp", "3D 島 風"),
            Feature("哪裡會下雪", "臺灣", Icons.Rounded.AcUnit, C.cyan, "melt:ISLE:temp:t-snow", "合歡山 玉山 陽明山")),
        "平安" to listOf(
            Feature("地震", "平安，底下第二格", Icons.Rounded.Sensors, C.red, "melt:SAFE:quake:s-quake", "震度 即時監測 速報"),
            Feature("腳底下的板塊和斷層", "平安：地震", Icons.Rounded.Layers, C.brown, "melt:SAFE:quake:s-quake+life:isle-deep", "放震波 地底"),
            Feature("中央氣象署警特報", "平安", Icons.Rounded.Warning, C.orange, "melt:SAFE:calm:s-list+alerts", "豪雨 強風 特報", home = true),
            Feature("颱風動向", "平安", Icons.Rounded.Cyclone, C.pink, "melt:SAFE:storm:s-storm", "路徑"),
            Feature("停班停課速查", "平安", Icons.Rounded.School, C.orange, "melt:SAFE:calm:s-list+life:closure", "颱風假", home = true),
            Feature("水庫與水情警戒", "平安", Icons.Rounded.WaterDrop, C.blue, "melt:SAFE:calm:s-list+life:water", "淹水 蓄水率 土石流", home = true),
            Feature("避難收容處所", "平安", Icons.Rounded.MapsHomeWork, C.green, "melt:SAFE:calm:s-self+life:shelter", "避難所", home = true),
            Feature("防災包清單", "平安", Icons.Rounded.Backpack, C.brown, "melt:SAFE:calm:s-self+life:kit", "物資"),
            Feature("災難省電模式", "平安", Icons.Rounded.BatterySaver, C.graphite, "melt:SAFE:calm:s-self+life:disaster", "停電")),
        "天與海" to listOf(
            Feature("日月與月相", "天與海", Icons.Rounded.Bedtime, C.yellow, "melt:SKY:moon:k-moon", "日出 日落 月出"),
            Feature("星空與銀河", "天與海", Icons.Rounded.Star, C.indigo, "melt:SKY:star:k-star", "星座 行星 流星雨"),
            Feature("海象與浪況", "天與海", Icons.Rounded.Waves, C.teal, "melt:SKY:sea:k-sea", "浪高 海溫")),
        "人和地點" to listOf(
            Feature("城市清單", "地點", Icons.Rounded.LocationOn, C.green, "places", "地點"),
            Feature("家人天氣關懷", "地點", Icons.Rounded.Favorite, C.pink, "places+life:family", "關心小卡"),
            Feature("世界時鐘", "地點", Icons.Rounded.Public, C.blue, "places+util:世界時鐘", "時差"),
            Feature("自訂天氣規則", "提醒：自己加一條", Icons.Rounded.AutoAwesome, C.indigo, "tells+life:rules", "通知"),
            Feature("我的 Q 版夥伴", "首頁", Icons.Rounded.Pets, C.orange, "life:buddy", "寵物 遊戲"),
            Feature("聖誕老人追蹤器", "節日到了，自己出現在首頁", Icons.Rounded.CardGiftcard, C.red, "life:santa", "聖誕")))
    val features = groups.flatMap { it.second }
    val settings = listOf(
        Feature("天氣提醒與通知", "設定", Icons.Rounded.NotificationsActive, C.red, "tells", "勿擾"), Feature("早報、晚報和通勤的時間", "設定：提醒", Icons.Rounded.Schedule, C.orange, "tells+briefing", "勿擾時段"), Feature("地震設定", "設定", Icons.Rounded.Sensors, C.orange, "push", "震度"),
        Feature("主題顏色", "設定", Icons.Rounded.Palette, C.cyan, "settings:theme", "顏色"), Feature("外觀", "設定", Icons.Rounded.LightMode, C.blue, "settings:appearance", "深色 玻璃 更新率 動態"), Feature("字體與閱讀", "設定", Icons.Rounded.TextFields, C.indigo, "advanced:外觀", "字體大小"), Feature("語言 · Language", "設定", Icons.Rounded.Translate, C.blue, "settings:language", "Language"), Feature("溫度單位", "設定", Icons.Rounded.Thermostat, C.orange, "settings:unit", "攝氏 華氏"),
        Feature("小工具", "設定", Icons.Rounded.Widgets, C.indigo, "settings:surfaces", "桌面"), Feature("動態島與即時動態", "設定", Icons.Rounded.SmartButton, C.graphite, "settings:island", "超級島"), Feature("輔助使用", "設定", Icons.Rounded.AccessibilityNew, C.blue, "settings:accessibility", "減少動態 透明度"), Feature("資料更新頻率", "設定", Icons.Rounded.Sync, C.teal, "advanced:資料", "分鐘"),
        Feature("環境音與音樂", "設定", Icons.Rounded.VolumeUp, C.pink, "advanced:聲音", "聲音"), Feature("震動回饋", "設定", Icons.Rounded.Vibration, C.purple, "advanced:觸覺", "觸覺"), Feature("通知音效", "設定", Icons.Rounded.MusicNote, C.pink, "advanced:通知", "鈴聲"), Feature("穿搭與生活偏好", "設定", Icons.Rounded.Checkroom, C.green, "lifestyle", "怕冷 怕熱"),
        Feature("軟體更新", "設定", Icons.Rounded.SystemUpdate, C.gray, "update", "版本"), Feature("權限與系統健康", "設定", Icons.Rounded.PanTool, C.green, "diagnostics", "通知權限"))
    /** 台 and 臺 are one, and so are large and small letters. */ fun plain(s: String) = s.replace('台', '臺').lowercase()
    /** What fits [query], in the language on the screen or in Chinese; the best match first. */
    fun find(query: String, here: Boolean): List<Feature> { val q = plain(query.trim()); if (q.isEmpty()) return emptyList(); fun t(s: String) = plain(s)
        return (features + settings).filter { here || !it.home }.mapNotNull { f -> val a = t(f.title); val b = t(trd(f.title)); val n = when { a.startsWith(q) || b.startsWith(q) -> 0; q in a || q in b -> 1; q in t(f.words) || q in t(I18n.t(f.now)) || q in t(f.now) -> 2; else -> return@mapNotNull null }; n to f }.sortedBy { it.first }.map { it.second } }
    fun shown(here: Boolean) = groups.map { (t, l) -> t to l.filter { here || !it.home } }.filter { it.second.isNotEmpty() }
}

/** What the page of places holds besides the cities, and what its search finds besides them. */
internal object MeltPlaces {
    @Composable private fun Head(text: String) = Text(text, Modifier.padding(start = 4.dp, top = 10.dp, bottom = 8.dp), color = meltInk, fontSize = 20.sp, fontWeight = FontWeight.Bold)
    @Composable private fun Rows(list: List<Feature>, open: (String) -> Unit) = MeltCard("features", pad = 14.dp) { list.forEachIndexed { i, f -> MeltRow(f.icon, f.tint, f.title, f.now, onClick = { open(f.open) }, last = i == list.lastIndex) } }

    /** Home and work, the family, the hours elsewhere. */
    fun below(scope: LazyListScope, open: (String) -> Unit) { scope.item(key = "melt-home") { HomeAndWork(open) }; scope.item(key = "melt-family") { Family(open) }; scope.item(key = "melt-world") { World(open) } }
    /** Every feature, for who looks around without a word. */
    fun ideas(scope: LazyListScope, here: Boolean, open: (String) -> Unit) { MeltIndex.shown(here).forEach { (t, l) -> scope.item(key = "melt-all-$t") { Column { Head(t); Rows(l, open) } } } }
    /** Features, settings and reminders that fit what was typed. */
    fun found(scope: LazyListScope, query: String, here: Boolean, open: (String) -> Unit) { val list = MeltIndex.find(query, here).take(8); val q = query.trim(); val tells = Tells.all.filter { t -> listOf(t.title, trd(t.title)).any { MeltIndex.plain(q) in MeltIndex.plain(it) } }; if (tells.isNotEmpty()) scope.item(key = "melt-tells") { Column { Head("提醒"); MeltCard("found-tells", pad = 14.dp) { TellRows(tells, open) } } }; if (list.isNotEmpty()) scope.item(key = "melt-found") { Column { Head("功能和設定"); Rows(list, open) } } }

    @Composable private fun rememberNow(points: List<GeoPoint>): Map<String, PlaceNow> { val map = remember { mutableStateMapOf<String, PlaceNow>() }; LaunchedEffect(points) { points.forEach { p -> PlacePreview.cached(p)?.let { map[PlacePreview.key(p)] = it } }; if (points.isNotEmpty()) map.putAll(PlacePreview.load(AppContainer.httpClient, points)) }; return map }
    @Composable private fun HomeAndWork(open: (String) -> Unit) { val c = LocalContext.current; val both = remember { listOf("home", "work").map { it to ComfortStore.place(c, it) } }; val now = rememberNow(both.mapNotNull { it.second }.map { GeoPoint(it.lat, it.lon) })
        Column { Head("家和公司"); MeltCard("p-both", pad = 14.dp) { both.forEachIndexed { i, (k, p) -> val w = p?.let { now[PlacePreview.key(GeoPoint(it.lat, it.lon))] }; MeltRow(if (k == "home") Icons.Rounded.Home else Icons.Rounded.Work, if (k == "home") IOSColors.blue else IOSColors.indigo, if (k == "home") "家" else "公司", p?.name ?: "還沒設定", w?.let { "${Temp.of(it.temperature)}°" }, onClick = { open("briefing") }, last = i == 1) } } } }
    @Composable private fun Family(open: (String) -> Unit) { val c = LocalContext.current; val turn by LifeStore.changes.collectAsState(); val people = remember(turn) { LifeStore.family(c) }; val now = rememberNow(people.map { GeoPoint(it.lat, it.lon) })
        Column { Head("家人"); MeltCard("p-family", pad = 14.dp) { people.forEach { p -> val w = now[PlacePreview.key(GeoPoint(p.lat, p.lon))]; MeltRow(Icons.Rounded.Favorite, IOSColors.pink, p.nickname.ifBlank { p.relation }, listOfNotNull(io.atmos.weather.location.LocationLabels.display(p.place), w?.let { io.atmos.weather.domain.model.WeatherDescriptions.label(it.condition, it.code, null, it.day) }).joinToString(" · ") { trd(it) }, w?.let { "${Temp.of(it.temperature)}°" }, onClick = { open("life:family") }) }; MeltRow(Icons.Rounded.Add, IOSColors.gray, if (people.isEmpty()) "加一位家人" else "關心小卡和更多", if (people.isEmpty()) "那裡變天時提醒你" else null, onClick = { open("life:family") }, last = true) } } }
    private val cities = listOf(Triple("東京", "Asia/Tokyo", GeoPoint(35.68, 139.77)), Triple("倫敦", "Europe/London", GeoPoint(51.51, -.13)), Triple("紐約", "America/New_York", GeoPoint(40.71, -74.01)), Triple("雪梨", "Australia/Sydney", GeoPoint(-33.87, 151.21)))
    @Composable private fun World(open: (String) -> Unit) { val now = rememberNow(cities.map { it.third }); var at by remember { mutableStateOf(ZonedDateTime.now()) }; LaunchedEffect(Unit) { while (true) { at = ZonedDateTime.now(); kotlinx.coroutines.delay(20_000) } }; val hm = remember { DateTimeFormatter.ofPattern("HH:mm") }
        Column { Head("世界"); MeltCard("p-world", pad = 14.dp) { cities.forEachIndexed { i, (n, z, p) -> val t = at.withZoneSameInstant(ZoneId.of(z)); val d = java.time.temporal.ChronoUnit.DAYS.between(at.toLocalDate(), t.toLocalDate()); val w = now[PlacePreview.key(p)]; MeltRow(Icons.Rounded.Schedule, IOSColors.graphite, n, trd(if (d < 0) "昨天" else if (d > 0) "明天" else "今天") + (w?.let { " · ${Temp.of(it.temperature)}°" } ?: ""), t.format(hm), onClick = { open("util:世界時鐘") }, last = i == cities.lastIndex) } } } }
}

/** Every reminder there is, sorted by the page it belongs to. A switch here and the one at the foot of that page are the same. */
@Composable internal fun TellsPage(open: (String) -> Unit, close: () -> Unit) { val c = LocalContext.current; val ink = MaterialTheme.colorScheme.background; var quiet by remember { mutableStateOf(ComfortStore.quietOn(c)) }; val span = remember { ComfortStore.quiet(c) }
    io.atmos.weather.ui.AppSystemBars(ink.red < .5f)
    Column(Modifier.fillMaxSize().background(ink).statusBarsPadding().navigationBarsPadding()) { io.atmos.weather.ui.IOSSettingsHeader("天氣提醒與通知", close)
        Column(Modifier.weight(1f).appleBouncingScroll().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 48.dp)) { @Composable fun head(t: String) = Text(t, Modifier.padding(start = 14.dp, top = 12.dp, bottom = 7.dp), color = meltSoft, fontSize = 14.sp)
            Subject.entries.forEach { s -> val list = Tells.all.filter { it.subject == s }; if (list.isNotEmpty() || s == Subject.SAFE) { head(s.label); MeltCard("all-${s.name}", pad = 14.dp) { TellRows(list, open, last = s != Subject.SAFE && s != Subject.RAIN); if (s == Subject.RAIN) MeltRow(Icons.Rounded.Tune, IOSColors.gray, "多早、多大的雨才說", onClick = { open("life:live") }, last = true); if (s == Subject.SAFE) { MeltRow(Icons.Rounded.Sensors, IOSColors.red, "地震速報", onClick = { open("push") }); MeltRow(Icons.Rounded.Warning, IOSColors.orange, "豪大雨、強風和颱風", onClick = { open("briefing") }, last = true) } } } }
            head("全部"); MeltCard("all-more", pad = 14.dp) { MeltSwitch("勿擾時段", say("{a} 到 {b}，全部提醒都聽它的", "a" to "%02d:%02d".format(span.first.hour, span.first.minute), "b" to "%02d:%02d".format(span.second.hour, span.second.minute)), quiet, Icons.Rounded.DoNotDisturbOn, IOSColors.indigo) { quiet = it; ComfortStore.setQuietOn(c, it) }; MeltRow(Icons.Rounded.Schedule, IOSColors.orange, "時間、聲音和通勤", onClick = { open("briefing") }); MeltRow(Icons.Rounded.Add, IOSColors.green, "自己加一條", "例如：週五晚上低於 15° 就告訴我", onClick = { open("life:rules") }, last = true) } } } }

package io.atmos.weather.update

import android.graphics.BitmapFactory
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.atmos.weather.ui.IOSV25SettingsGroup
import io.atmos.weather.ui.rememberAppleReduceMotion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import io.atmos.weather.ui.AppText as Text

/**
 * What a big version brought, told in cards: a title, one quiet line below it, a picture taken from
 * the app itself, then short groups of points (asked for by the owner on 2026-12-24, in his words).
 * assets/current_release_notes.md stays the short text for the store.
 */
internal object ReleaseStory {
    /** One group of points; its picture stands above its [title]. */
    class Part(val title: String?, val points: List<String>, val picture: String? = null)
    class Card(val title: String, val caption: String, val parts: List<Part>)
    class Story(val headline: String, val lead: String, val cards: List<Card>, val remarks: List<String>)

    /** The story covers every 26.1 version; other versions show their short notes. */
    fun of(version: String): Story? = if (version.removePrefix("v").startsWith("26.1.")) flow else null

    private val flow = Story("重新定義每一次觸碰", "我們從底層重新打造核心架構，讓日常操作更流暢、更安靜，也更可靠。", listOf(
        // The order is the owner's (2026-12-24): what 26.1 is about comes first; what later versions add stands with its subject, never above.
        Card("動效與外觀", "自成一格", listOf(
            Part("全新標誌與開場動畫", listOf("主頁標誌會隨天氣悄然轉變", "開場動畫即時繪製，每種螢幕都剛好滿版"), "brand"),
            Part("流體物理引擎", listOf("頁面從你點下的那一刻展開，再收回原處", "圓角精準貼合每一台手機、平板與折疊機"), "devices"),
            Part("一鏡到底，全程都是那一頁", listOf("頁面沿拋物線展開，再原路返回")),
            Part("引力場與全時空流體物理引擎", listOf("按壓、回彈與中途返回，都跟上螢幕的最高更新率")),
            Part("光點波場與自然觸感", listOf("設定與功能頁由數千顆光點即時繪製", "旋鈕、氣泡與水波，皆可指尖互動", "每一個選項的震動回饋，都有專屬的聲音與節奏")))),
        Card("天氣", "只說真的", listOf(
            Part("即時降雨全面重做", listOf("結合氣象署雷達與全台雨量站推算", "有真實量測，才顯示正在下雨", "即將降雨附上機率，你也能回報所在地雨勢", "手機休眠時也會自己檢查，雨來了更快通知你"), "weather"),
            Part("會不會下雪，現在看得到", listOf("用氣溫、濕度與降水機率推估降雪機率", "陽明山、合歡山、玉山等八座山，用真實海拔計算"), "weather"),
            Part("降雨雷達，就是整座島", listOf("雷達回波落在立體臺灣上，看得出雨往哪裡走", "衛星雲圖飄在島的上空，和雨走同一條時間軸", "往外縮是衛星雲圖，往內拉是街道地圖", "溫度、雪與風，在底下點一下就換", "點一下島上任何地方，看那裡現在的實測"), "isle"),
            Part("地震頁的「地底」，看板塊與斷層", listOf("離你最近的斷層有多遠，一打開就知道", "地震一來，震央與深度即時標出來", "南北或東西切開，箭頭畫出板塊往哪裡走", "點哪裡，震波就從哪裡散開，算出幾秒後到你這裡"), "deep"),
            Part("通知，剛好到位", listOf("已經下起雨，也會通知你", "半夜下雨一樣通知，手機開勿擾也照樣響", "地震發生時，地牛會回到桌面小工具", "首次安裝一次問完權限，並可同步設定地震提醒")))),
        Card("追蹤聖誕老人", "俯瞰整顆星球", listOf(
            Part(null, listOf("立體雪橇與九隻馴鹿劃過夜色", "雲海與大地在腳下向後飛掠", "向外縮放，便是發亮的地球", "聖誕老人追蹤器的雙指縮放，穩穩停在指尖", "時速、高度與經緯度即時更新"), "santa"))),
        Card("立體冒險", "從第 1 級重新開始", listOf(
            Part("先創造旅人與夥伴，再命名", listOf("髮絲級捏臉，可透過分享碼送給朋友", "84 位路人，與你一起上路"), "heroes"),
            Part("旅人，也可以是男生", listOf("同一套髮絲級捏臉，另有六款短髮", "披風與頭髮隨步伐自然擺動", "桌面小工具，就是你捏出來的那位夥伴"), "travellers"),
            Part("一路到 99 級的戰鬥", listOf("連擊、蓄力、閃避，與看準時機的防禦", "三顆星的條件，清楚寫在結算頁", "10 首原創音樂，隨劇情起伏", "手機橫放時，冒險地圖重新排版"), "fight"),
            Part("養成與日常", listOf("7 萬多種連貫故事，記得你的每一個選擇", "夥伴會長大，走路與跑步也更自然", "散步、洗澡、接星星、跳雲朵、每日打卡、扭蛋與節日活動"), "buddy"),
            Part("養成，往下扎根", listOf("夥伴可以一直是雲，顏色和大小都由你決定", "每日心願、花園與夢境，陪牠慢慢長大", "15 種天賦，由你決定牠的模樣", "外面下雨時，花園也會喝到水"), "growth"),
            Part("隨時可能發生的事", listOf("15 種不定時活動，說來就來", "每週一個主題，五階獎勵", "難度與獎勵，隨你一起成長")))),
        Card("更貼近在地語言", "說你平常說的話", listOf(
            Part(null, listOf("補齊各國翻譯", "繁體中文（香港）改用地道廣東話"), "words"))),
        Card("更細膩的修正", "看不見的地方，也收拾好了", listOf(
            Part(null, listOf("小工具不再突然消失，夥伴也變大了", "捏臉的每一個選項，都點得動了", "修正長時間使用後的閃退", "修正關閉視窗時的黑色色塊", "看過的紅點不再停留", "捏臉滑桿不再誤觸", "時間滾輪一打開就看得到", "並修復多項錯誤"))))),
        listOf("首次啟動時，系統會在背景為全新架構進行最佳化，約需 30 分鐘；期間回應可能略有起伏，完成後即恢復最流暢表現。",
            "為了公平，遊戲進度全部重新開始，每個人都從第 1 級出發。",
            "這是最後一次重新開始，往後的更新都會保留你的進度。"))
}

@Composable
internal fun ReleaseStoryCards(story: ReleaseStory.Story, version: String) {
    val palette = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 18.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("thinn-khì ${version.removePrefix("v")}", color = palette.primary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        Text(story.headline, color = palette.onSurface, fontSize = 30.sp, lineHeight = 38.sp, fontWeight = FontWeight.Bold)
        Text(story.lead, color = palette.onSurfaceVariant, fontSize = 16.sp, lineHeight = 24.sp)
    }
    for (card in story.cards) IOSV25SettingsGroup {
        Column(Modifier.padding(16.dp)) {
            Text(card.title, color = palette.onSurface, fontSize = 20.sp, lineHeight = 27.sp, fontWeight = FontWeight.Bold)
            Text(card.caption, color = palette.onSurfaceVariant, fontSize = 15.sp, lineHeight = 21.sp, modifier = Modifier.padding(top = 2.dp))
            for (part in card.parts) {
                Spacer(Modifier.height(if (part === card.parts.first()) 14.dp else 22.dp))
                if (part.picture != null) { StoryPicture(part.picture); Spacer(Modifier.height(if (part.title != null) 16.dp else 5.dp)) }
                if (part.title != null) Text(part.title, color = palette.onSurface, fontSize = 16.sp, lineHeight = 23.sp, fontWeight = FontWeight.SemiBold)
                for (point in part.points) Row(Modifier.padding(start = 2.dp, top = 9.dp)) {
                    Box(Modifier.padding(top = 9.dp, end = 11.dp).size(5.dp).clip(CircleShape).background(palette.onSurface.copy(alpha = .75f)))
                    Text(point, color = palette.onSurface, fontSize = 15.sp, lineHeight = 22.sp)
                }
            }
        }
    }
    IOSV25SettingsGroup {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("注意事項", color = palette.onSurface, fontSize = 16.sp, lineHeight = 23.sp, fontWeight = FontWeight.SemiBold)
            for (line in story.remarks) Text(line, color = palette.onSurfaceVariant, fontSize = 14.sp, lineHeight = 21.sp)
        }
    }
}

/**
 * A picture of a card. It is drawn a little larger than its frame and drifts against the scroll, so
 * the frame reads as a window; it settles into place the first time it appears. The drift is read
 * while drawing only: scrolling composes and measures nothing.
 */
@Composable
private fun StoryPicture(name: String) {
    val context = LocalContext.current.applicationContext
    val still = rememberAppleReduceMotion()
    val picture by produceState<ImageBitmap?>(null, name) {
        value = withContext(Dispatchers.IO) { runCatching { context.assets.open("story/$name.webp").use { BitmapFactory.decodeStream(it) }?.asImageBitmap() }.getOrNull() }
    }
    val height = context.resources.displayMetrics.heightPixels.coerceAtLeast(1)
    val place = remember { mutableFloatStateOf(.5f) }
    val page = io.atmos.weather.ui.LocalPageAnchor.current
    val come = remember { Animatable(if (still) 1f else 0f) }
    val seen by remember(height) { derivedStateOf { place.floatValue in -.3f..1.02f } }
    LaunchedEffect(picture != null, seen) { if (picture != null && seen) come.animateTo(1f, spring(.9f, 90f)) }
    val empty = MaterialTheme.colorScheme.onSurface.copy(alpha = .08f)
    Box(Modifier.fillMaxWidth().aspectRatio(1200f / 660f).clip(RoundedCornerShape(12.dp))
        .onGloballyPositioned { place.floatValue = (page?.inWindow(it) ?: it.positionInWindow()).y / height }
        .drawBehind {
            drawRect(empty)
            val image = picture ?: return@drawBehind
            val u = come.value
            val drift = if (still) 0f else (place.floatValue - .35f).coerceIn(-.7f, .7f) * -.06f * size.height
            val s = if (still) 1f else 1.09f + .10f * (1f - u)
            translate(0f, drift) { scale(s) {
                drawImage(image, dstSize = androidx.compose.ui.unit.IntSize(size.width.toInt() + 1, size.height.toInt() + 1), alpha = u.coerceIn(0f, 1f),
                    filterQuality = androidx.compose.ui.graphics.FilterQuality.Medium) } }
        })
}

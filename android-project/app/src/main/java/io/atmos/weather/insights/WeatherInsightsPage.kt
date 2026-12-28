package io.atmos.weather.insights

import androidx.compose.material.icons.rounded.LocalLaundryService
import androidx.compose.material.icons.rounded.DirectionsBus
import androidx.compose.material.icons.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.Storm
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.Icons
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.atmos.weather.domain.model.WeatherSnapshot
import io.atmos.weather.ui.*
import io.atmos.weather.ui.AppText as Text
import java.time.Instant
import androidx.compose.animation.core.animateDpAsState
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

/**
 * 外出時段與天氣細節, rebuilt to answer two questions in plain words:
 *  1. "When should I go out (or hang the laundry) today?" – pick an activity, see the next 24 hours
 *     as a green / amber / red strip, and one clear best window with the reasons in short chips;
 *  2. "What do the other numbers mean?" – wind, humidity, pressure, visibility and air quality as
 *     tiles, each with a one-line meaning instead of a bare table.
 */
@Composable fun WeatherInsightsPage(weather:WeatherSnapshot?,stale:Boolean,onClose:()->Unit) {
    val p=MaterialTheme.colorScheme
    var mode by rememberSaveable{mutableIntStateOf(0)}
    var now by remember{mutableStateOf(Instant.now())}
    LaunchedEffect(Unit){while(true){kotlinx.coroutines.delay(60_000);now=Instant.now()}}
    val zone=runCatching{ZoneId.of(weather?.timeZoneId?:"Asia/Taipei")}.getOrDefault(ZoneId.of("Asia/Taipei"))
    val hm=DateTimeFormatter.ofPattern("HH:mm").withZone(zone)
    Column(Modifier.fillMaxSize().background(p.background).statusBarsPadding().navigationBarsPadding()) {
        IOSSettingsHeader("出門時段與生活指數",onClose)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal=16.dp)
            .padding(top=8.dp,bottom=132.dp),verticalArrangement=Arrangement.spacedBy(14.dp)) {
            if(weather==null){Text("尚無天氣資料，請先回首頁更新。",color=p.onSurface);return@Column}
            Text("${weather.city.name} · 更新於 ${hm.format(weather.observedAt)}",color=p.onSurfaceVariant,fontSize=14.sp)
            if(stale)Text("目前是離線快取；以下建議可能已過時。",color=p.error,fontSize=15.sp)

            // 1. When to go out.
            val activity=OutdoorMode.entries[mode]
            val windows=remember(weather,mode,now){WeatherInsightMath.windows(weather,activity,now)}
            val hours=remember(weather,mode,now){WeatherInsightMath.hourRatings(weather,activity,now)}
            GlassSurface(Modifier.testTag("insights-outing")) {
                Text("什麼時候出門最好？",color=p.onSurface,fontSize=21.sp,fontWeight=FontWeight.Bold)
                Spacer(Modifier.height(10.dp))
                GlassChoiceGroup(OutdoorMode.entries.map{it.title},mode,{mode=it})
                Spacer(Modifier.height(14.dp))
                val best=windows.firstOrNull{!it.caution}
                if(best==null) {
                    Text(if(windows.isEmpty())"未來的逐時預報不足，暫時無法比較時段。" else "未來 24 小時都有需要留意的天氣，建議確認最新警特報再安排。",
                        color=p.onSurfaceVariant,fontSize=15.sp,lineHeight=22.sp)
                } else key(mode) { Column(Modifier.iosAppear().fillMaxWidth().clip(RoundedCornerShape(20.dp))
                    .background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(goodColor.copy(alpha=.20f),goodColor.copy(alpha=.06f))))
                    .padding(14.dp)) {
                    // Switching activity replays the entrance so the new answer is clearly new.
                    Row(verticalAlignment=Alignment.CenterVertically) {
                        Box(Modifier.size(26.dp).clip(RoundedCornerShape(8.dp)).background(goodColor),contentAlignment=Alignment.Center) {
                            androidx.compose.material3.Icon(activityIcon(activity),null,tint=Color.White,modifier=Modifier.size(16.dp))
                        }
                        Spacer(Modifier.width(8.dp))
                        Text("最推薦時段",color=goodColor,fontSize=14.sp,fontWeight=FontWeight.SemiBold)
                    }
                    Spacer(Modifier.height(4.dp))
                    Text("${dayLabel(best.hours.first().at,now,zone)} ${hm.format(best.hours.first().at)} – ${hm.format(best.hours.last().at.plusSeconds(3600))}",
                        color=p.onSurface,fontSize=28.sp,fontWeight=FontWeight.Bold)
                    Spacer(Modifier.height(8.dp))
                    ReasonChips(best,activity)
                } }
                if(hours.size>=6) {
                    Spacer(Modifier.height(16.dp))
                    Text("未來 24 小時",color=p.onSurface,fontSize=16.sp,fontWeight=FontWeight.SemiBold)
                    Spacer(Modifier.height(8.dp))
                    key(mode){HourStrip(hours,best,zone)}
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                        Legend(goodColor,"適合");Legend(fairColor,"留意");Legend(poorColor,"避開")
                    }
                }
                val others=windows.filter{!it.caution&&it!==best&&best!=null&&(it.hours.first().at.isAfter(best.hours.last().at)||it.hours.last().at.isBefore(best.hours.first().at))}
                    .fold(listOf<OutdoorWindow>()){acc,w->if(acc.any{a->!(w.hours.last().at.isBefore(a.hours.first().at)||w.hours.first().at.isAfter(a.hours.last().at))})acc else acc+w}.take(2)
                if(others.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    Text("也可以",color=p.onSurfaceVariant,fontSize=14.sp,fontWeight=FontWeight.SemiBold)
                    others.forEach{w->
                        Text("${dayLabel(w.hours.first().at,now,zone)} ${hm.format(w.hours.first().at)} – ${hm.format(w.hours.last().at.plusSeconds(3600))} · 降雨 ${w.rain}% · ${io.atmos.weather.ui.Temp.of(w.temperature)}°",
                            color=p.onSurface,fontSize=16.sp,modifier=Modifier.padding(top=4.dp))
                    }
                }
                val avoid=hours.firstOrNull{it.level==HourLevel.POOR}
                if(avoid!=null) {
                    Spacer(Modifier.height(10.dp))
                    Text("避開 ${dayLabel(avoid.at,now,zone)} ${hm.format(avoid.at)} 前後：${avoid.reason}",color=p.error,fontSize=14.sp,lineHeight=20.sp)
                }
                Spacer(Modifier.height(10.dp))
                Text("依預報的降雨機率、體感、風速與紫外線比較${if(activity==OutdoorMode.LAUNDRY)"，晾衣另看濕度" else ""}；是相對建議，不是安全保證。",
                    color=p.onSurfaceVariant,fontSize=14.sp,lineHeight=19.sp)
            }

            // 2. What the other numbers mean.
            Text("現在的天氣細節",color=p.onSurface,fontSize=21.sp,fontWeight=FontWeight.Bold,modifier=Modifier.padding(top=6.dp))
            val dew=WeatherInsightMath.dewPoint(weather.temperatureC,weather.humidityPct)
            val beaufort=WeatherInsightMath.beaufort(weather.windKmh)
            val direction=weather.windDirectionDeg?.takeIf{it in 0..360}?.let{listOf("北","東北","東","東南","南","西南","西","西北")[((it+22)%360)/45]}
            TileGrid(listOf(
                Tile("風",number(weather.windKmh,"km/h"),listOfNotNull(direction?.let{"${it}風"},beaufort?.let{"$it 級"},beaufort?.let{windWord(it)}).joinToString(" · ").ifBlank{"未提供"}),
                Tile("陣風",number(weather.windGustKmh,"km/h"),weather.windGustKmh?.let{if(it>=50)"騎車、撐傘要小心" else if(it>=30)"偶有較強陣風" else "陣風不大"}?:"未提供"),
                Tile("濕度",weather.humidityPct?.let{"$it%"}?:"未提供",dew?.let{"露點 ${io.atmos.weather.ui.Temp.of(it)}° · ${mugginess(it)}"}?:"未提供"),
                Tile("體感",number(weather.feelsLikeC,"°C"),weather.feelsLikeC?.let{f->val d=f-weather.temperatureC;if(d>=2)"比氣溫熱 ${io.atmos.weather.ui.Temp.gap(d)}°" else if(d<=-2)"比氣溫冷 ${io.atmos.weather.ui.Temp.gap((-d))}°" else "和氣溫差不多"}?:"未提供"),
                Tile("氣壓",number(weather.pressureHpa,"hPa"),weather.pressureHpa?.let{if(it<1000)"偏低，天氣可能不穩" else if(it>1020)"偏高，天氣較穩定" else "正常範圍"}?:"未提供"),
                Tile("能見度",number(weather.visibilityM?.div(1000),"km"),weather.visibilityM?.let{if(it<1000)"很差，開車留意" else if(it<5000)"稍差" else "良好"}?:"未提供"),
            ))
            // 3. Everyday indices.
            val life=remember(weather,now){LifeIndex.build(weather,now)}
            if(life.isNotEmpty()) {
                Text("生活指數",color=p.onSurface,fontSize=21.sp,fontWeight=FontWeight.Bold,modifier=Modifier.padding(top=6.dp))
                Column(Modifier.testTag("insights-life"),verticalArrangement=Arrangement.spacedBy(10.dp)) {
                    life.chunked(2).forEachIndexed{rowIndex,row->
                        // r130: every card is the same size. The row used to stretch its cards to the
                        // taller one (IntrinsicSize.Min + fillMaxHeight), but a glass card's border
                        // and content only wrap their text while its tinted backing fills the stretched
                        // size, so a bare plate showed under the shorter card, and rows with a two-line
                        // reason stood taller than the rest. Now each line has a fixed number of lines:
                        // one for the title and the word, exactly two for the reason.
                        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                            row.forEachIndexed{i,item->
                                val tint=when(item.level){LifeIndex.Level.GOOD->goodColor;LifeIndex.Level.FAIR->fairColor;LifeIndex.Level.POOR->poorColor}
                                GlassSurface(Modifier.weight(1f).iosAppear(rowIndex*2+i)) {
                                    Row(verticalAlignment=Alignment.CenterVertically) {
                                        Text(item.title,color=p.onSurfaceVariant,fontSize=14.sp,maxLines=1,
                                            overflow=androidx.compose.ui.text.style.TextOverflow.Ellipsis,modifier=Modifier.weight(1f))
                                        Box(Modifier.size(10.dp).clip(RoundedCornerShape(5.dp)).background(tint))
                                    }
                                    Text(item.word,color=tint,fontSize=21.sp,fontWeight=FontWeight.Bold,maxLines=1,
                                        overflow=androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                                    // Three steps, the reached ones lit: 不建議 → 普通 → 適合.
                                    val steps=when(item.level){LifeIndex.Level.POOR->1;LifeIndex.Level.FAIR->2;LifeIndex.Level.GOOD->3}
                                    Row(Modifier.padding(vertical=6.dp),horizontalArrangement=Arrangement.spacedBy(4.dp)) {
                                        repeat(3){k->Box(Modifier.weight(1f).height(4.dp).clip(RoundedCornerShape(2.dp)).background(if(k<steps)tint else p.onSurface.copy(alpha=.10f)))}
                                    }
                                    Text(item.reason,color=p.onSurfaceVariant,fontSize=14.sp,lineHeight=19.sp,minLines=2,maxLines=2,
                                        overflow=androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                                }
                            }
                            if(row.size==1)Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
            GlassSurface(Modifier.testTag("insights-air")) {
                val aqi=weather.usAqi
                Text("空氣品質",color=p.onSurface,fontSize=18.sp,fontWeight=FontWeight.Bold)
                Text("模式估算 · 非環境部官方測站 AQI",color=p.onSurfaceVariant,fontSize=14.sp)
                Spacer(Modifier.height(8.dp))
                AqiGauge(aqi)
                Spacer(Modifier.height(10.dp))
                // Each pollutant as a small tile with a bar against its own guideline levels.
                listOf(Triple("PM₂.₅",weather.pm25,floatArrayOf(15f,35f,55f)),Triple("PM₁₀",weather.pm10,floatArrayOf(45f,100f,150f)),
                    Triple("臭氧 O₃",weather.ozone,floatArrayOf(100f,160f,240f)),Triple("二氧化氮 NO₂",weather.nitrogenDioxide,floatArrayOf(25f,100f,200f)),
                    Triple("二氧化硫 SO₂",weather.sulfurDioxide,floatArrayOf(40f,75f,185f)),Triple("一氧化碳 CO",weather.carbonMonoxide,floatArrayOf(4000f,9000f,12000f)),
                    Triple("揚塵",weather.airborneDust,floatArrayOf(50f,100f,200f))).chunked(2).forEach{row->
                    Row(Modifier.fillMaxWidth().padding(top=8.dp),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                        row.forEach{(label,value,limits)->PollutantTile(label,value,limits,Modifier.weight(1f))}
                        if(row.size==1)Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

private val goodColor=Color(0xFF34C77B)
private val fairColor=Color(0xFFF2B33D)
private val poorColor=Color(0xFFE5534B)

/**
 * The next 24 hours as bars: they rise in a wave when the page opens or the activity changes,
 * the best window glows and breathes, a small "now" dot marks the first hour, and tapping a bar
 * tells you that hour's verdict and why. Animations run in the draw phase only.
 */
@Composable private fun HourStrip(hours:List<HourRating>,best:OutdoorWindow?,zone:ZoneId) {
    val p=MaterialTheme.colorScheme
    val h=DateTimeFormatter.ofPattern("H").withZone(zone)
    val bestHours=best?.hours?.map{it.at}?.toSet().orEmpty()
    val shown=hours.take(24)
    val reduce=rememberAppleReduceMotion()
    val rise=remember{androidx.compose.animation.core.Animatable(if(reduce)1f else 0f)}
    LaunchedEffect(Unit){rise.animateTo(1f,androidx.compose.animation.core.tween(900,easing=androidx.compose.animation.core.FastOutSlowInEasing))}
    val glow:State<Float> = if(reduce) remember{mutableFloatStateOf(.5f)} else
        androidx.compose.animation.core.rememberInfiniteTransition(label="best-glow").animateFloat(0f,1f,
            androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(2200,easing=androidx.compose.animation.core.FastOutSlowInEasing),
                androidx.compose.animation.core.RepeatMode.Reverse),label="best-glow-phase")
    var picked by remember{mutableStateOf<Int?>(null)}
    Column(Modifier.fillMaxWidth().testTag("insights-hour-strip")) {
        Row(Modifier.fillMaxWidth().height(40.dp),horizontalArrangement=Arrangement.spacedBy(2.dp),verticalAlignment=Alignment.Bottom) {
            shown.forEachIndexed{i,r->
                val color=when(r.level){HourLevel.GOOD->goodColor;HourLevel.FAIR->fairColor;HourLevel.POOR->poorColor}
                val isBest=r.at in bestHours
                val chosen=picked==i
                val lift by androidx.compose.animation.core.animateFloatAsState(if(chosen)1f else 0f,androidx.compose.animation.core.spring(.55f,500f),label="bar-pick")
                androidx.compose.foundation.Canvas(Modifier.weight(1f).fillMaxHeight()
                    .clickable(onClickLabel="${h.format(r.at)} 時"){picked=if(picked==i)null else i}
                    .semantics{contentDescription=io.atmos.weather.ui.trd("${h.format(r.at)} 時 ${r.level.word}")}) {
                    // Each bar rises a little after the one before it: a wave from left to right.
                    val local=((rise.value*1.6f)-i/shown.size.toFloat()*.6f).coerceIn(0f,1f)
                    val ease=1f-(1f-local)*(1f-local)
                    val full=size.height*(if(isBest).95f else .68f)+size.height*.05f*lift
                    val barH=(full*ease).coerceAtLeast(2.dp.toPx())
                    val r0=androidx.compose.ui.geometry.CornerRadius(5.dp.toPx())
                    if(isBest) {
                        val g=glow.value
                        drawRoundRect(color.copy(alpha=.18f+.16f*g),androidx.compose.ui.geometry.Offset(-1.5.dp.toPx(),size.height-barH-3.dp.toPx()),
                            androidx.compose.ui.geometry.Size(size.width+3.dp.toPx(),barH+3.dp.toPx()),androidx.compose.ui.geometry.CornerRadius(7.dp.toPx()))
                    }
                    drawRoundRect(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(color.copy(alpha=if(isBest)1f else .78f),color.copy(alpha=if(isBest).82f else .48f)),
                        size.height-barH,size.height),androidx.compose.ui.geometry.Offset(0f,size.height-barH),androidx.compose.ui.geometry.Size(size.width,barH),r0)
                    if(isBest) { // a highlight that slides up and down the bar
                        val y=size.height-barH*(.25f+.6f*glow.value)
                        drawRoundRect(Color.White.copy(alpha=.22f),androidx.compose.ui.geometry.Offset(size.width*.2f,y),
                            androidx.compose.ui.geometry.Size(size.width*.6f,3.dp.toPx()),androidx.compose.ui.geometry.CornerRadius(2.dp.toPx()))
                    }
                    if(chosen)drawRoundRect(p.onSurface.copy(alpha=.9f),androidx.compose.ui.geometry.Offset(0f,size.height-barH),
                        androidx.compose.ui.geometry.Size(size.width,barH),r0,style=androidx.compose.ui.graphics.drawscope.Stroke(1.5.dp.toPx()))
                    if(i==0)drawCircle(p.onSurface,2.5.dp.toPx(),androidx.compose.ui.geometry.Offset(size.width/2,size.height-barH-6.dp.toPx()))
                }
            }
        }
        // One time label per six hours, each over its six-hour block.
        Row(Modifier.fillMaxWidth().padding(top=4.dp)) {
            shown.chunked(6).forEach{block->
                Text(h.format(block.first().at)+"時",color=p.onSurfaceVariant,fontSize=14.sp,maxLines=1,softWrap=false,
                    modifier=Modifier.weight(block.size.toFloat()))
            }
        }
        androidx.compose.animation.AnimatedContent(picked?.let{shown.getOrNull(it)},label="bar-detail") { r ->
            if(r!=null) {
                val color=when(r.level){HourLevel.GOOD->goodColor;HourLevel.FAIR->fairColor;HourLevel.POOR->poorColor}
                Row(Modifier.padding(top=8.dp).fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(color.copy(alpha=.12f))
                    .padding(horizontal=12.dp,vertical=8.dp),verticalAlignment=Alignment.CenterVertically) {
                    Text("${h.format(r.at)} 時",color=p.onSurface,fontSize=15.sp,fontWeight=FontWeight.SemiBold)
                    Spacer(Modifier.width(8.dp))
                    Text(r.level.word,color=color,fontSize=15.sp,fontWeight=FontWeight.SemiBold)
                    Spacer(Modifier.width(8.dp))
                    Text(r.reason,color=p.onSurfaceVariant,fontSize=14.sp,lineHeight=19.sp,modifier=Modifier.weight(1f))
                }
            } else Text("點一根柱子看那個小時",color=p.onSurfaceVariant,fontSize=14.sp,modifier=Modifier.padding(top=8.dp))
        }
    }
}

private fun activityIcon(m:OutdoorMode)=when(m){
    OutdoorMode.LAUNDRY->androidx.compose.material.icons.Icons.Rounded.LocalLaundryService
    OutdoorMode.COMMUTE->androidx.compose.material.icons.Icons.Rounded.DirectionsBus
    OutdoorMode.WALK->androidx.compose.material.icons.Icons.Rounded.DirectionsWalk
}

@Composable private fun Legend(color:Color,label:String) {
    Row(verticalAlignment=Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).clip(RoundedCornerShape(3.dp)).background(color))
        Spacer(Modifier.width(4.dp))
        Text(label,color=MaterialTheme.colorScheme.onSurfaceVariant,fontSize=14.sp)
    }
}

@Composable private fun ReasonChips(w:OutdoorWindow,mode:OutdoorMode) {
    val chips=buildList {
        add("降雨 ${w.rain}%")
        add("${if(w.usesFeelsLike)"體感" else "氣溫"} ${io.atmos.weather.ui.Temp.of(w.temperature)}°")
        add(when{w.wind<12->"幾乎無風";w.wind<29->"微風";else->"風稍大"})
        w.uv?.let{add("紫外線 ${it.roundToInt()}")}
        if(mode==OutdoorMode.LAUNDRY)add("最高相對濕度 ${w.humidity?.let{"$it%"}?:"未提供"}")
    }
    val p=MaterialTheme.colorScheme
    @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
    FlowRow(horizontalArrangement=Arrangement.spacedBy(8.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
        chips.forEachIndexed{i,c->
            Text(c,color=p.onSurface,fontSize=14.sp,fontWeight=FontWeight.Medium,
                modifier=Modifier.iosAppear(i+1).clip(RoundedCornerShape(999.dp)).background(p.primary.copy(alpha=.12f)).padding(horizontal=12.dp,vertical=6.dp))
        }
    }
}

private data class Tile(val label:String,val value:String,val meaning:String)

private fun tileIcon(label:String)=when(label){
    "風"->androidx.compose.material.icons.Icons.Rounded.Air to Color(0xFF5BA8F5)
    "陣風"->androidx.compose.material.icons.Icons.Rounded.Storm to Color(0xFF7B8CF0)
    "濕度"->androidx.compose.material.icons.Icons.Rounded.WaterDrop to Color(0xFF3FB6D9)
    "體感"->androidx.compose.material.icons.Icons.Rounded.Thermostat to Color(0xFFF08A4B)
    "氣壓"->androidx.compose.material.icons.Icons.Rounded.Speed to Color(0xFF9B7BEA)
    else->androidx.compose.material.icons.Icons.Rounded.Visibility to Color(0xFF4CC38A)
}

@Composable private fun TileGrid(tiles:List<Tile>) {
    Column(verticalArrangement=Arrangement.spacedBy(10.dp)) {
        tiles.chunked(2).forEach{row->
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min),horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                row.forEach{t->
                    GlassSurface(Modifier.weight(1f).fillMaxHeight().iosAppear(tiles.indexOf(t))) {
                        val p=MaterialTheme.colorScheme
                        val (icon,tint)=tileIcon(t.label)
                        Row(verticalAlignment=Alignment.CenterVertically) {
                            Box(Modifier.size(24.dp).clip(RoundedCornerShape(7.dp)).background(tint.copy(alpha=.16f)),contentAlignment=Alignment.Center) {
                                androidx.compose.material3.Icon(icon,null,tint=tint,modifier=Modifier.size(15.dp))
                            }
                            Spacer(Modifier.width(7.dp))
                            Text(t.label,color=p.onSurfaceVariant,fontSize=14.sp)
                        }
                        Text(t.value,color=p.onSurface,fontSize=21.sp,fontWeight=FontWeight.Bold)
                        Text(t.meaning,color=p.onSurfaceVariant,fontSize=14.sp,lineHeight=18.sp)
                    }
                }
                if(row.size==1)Spacer(Modifier.weight(1f))
            }
        }
    }
}

/** AQI on a half dial: coloured bands 0–300, a needle that swings to the value, the number in the middle. */
@Composable private fun AqiGauge(aqi:Int?) {
    val p=MaterialTheme.colorScheme
    val reduce=rememberAppleReduceMotion()
    val target=((aqi?:0).coerceIn(0,300))/300f
    val swing=remember{androidx.compose.animation.core.Animatable(if(reduce)target else 0f)}
    LaunchedEffect(target){swing.animateTo(target,if(reduce)androidx.compose.animation.core.snap() else androidx.compose.animation.core.spring(.55f,60f))}
    val bands=listOf(50 to Color(0xFF34C77B),100 to Color(0xFFF2C94C),150 to Color(0xFFF2994A),200 to Color(0xFFE5534B),300 to Color(0xFF9B51E0))
    Box(Modifier.fillMaxWidth().height(150.dp),contentAlignment=Alignment.BottomCenter) {
        androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().height(150.dp)) {
            val stroke=16.dp.toPx();val r=minOf(size.width/2,size.height)-stroke
            val c=androidx.compose.ui.geometry.Offset(size.width/2,size.height-6.dp.toPx())
            val tl=androidx.compose.ui.geometry.Offset(c.x-r,c.y-r);val sz=androidx.compose.ui.geometry.Size(r*2,r*2)
            var start=0
            bands.forEach{(end,color)->
                drawArc(color.copy(alpha=if(aqi!=null&&aqi in (start+1)..end)1f else .35f),180f+start/300f*180f+1f,(end-start)/300f*180f-2f,false,tl,sz,
                    style=androidx.compose.ui.graphics.drawscope.Stroke(stroke,cap=androidx.compose.ui.graphics.StrokeCap.Round))
                start=end
            }
            if(aqi!=null) {
                val a=Math.toRadians((180.0+swing.value*180.0))
                val tip=androidx.compose.ui.geometry.Offset(c.x+(r*kotlin.math.cos(a)).toFloat(),c.y+(r*kotlin.math.sin(a)).toFloat())
                drawCircle(Color.White,stroke*.62f,tip);drawCircle(aqiColor(aqi),stroke*.42f,tip)
            }
        }
        Column(horizontalAlignment=Alignment.CenterHorizontally,modifier=Modifier.padding(bottom=6.dp)) {
            Text(aqi?.toString()?:"—",color=p.onSurface,fontSize=44.sp,fontWeight=FontWeight.Bold)
            Text(aqi?.let{aqiWord(it)}?:"未提供",color=aqi?.let{aqiColor(it)}?:p.onSurfaceVariant,fontSize=16.sp,fontWeight=FontWeight.SemiBold)
        }
    }
}

@Composable private fun PollutantTile(label:String,value:Double?,limits:FloatArray,modifier:Modifier) {
    val p=MaterialTheme.colorScheme
    val v=value?.takeIf{it.isFinite()}?.toFloat()
    val color=when{v==null->p.onSurfaceVariant;v<=limits[0]->Color(0xFF34C77B);v<=limits[1]->Color(0xFFE0A526);v<=limits[2]->Color(0xFFF2994A);else->Color(0xFFE5534B)}
    val fill by androidx.compose.animation.core.animateFloatAsState(((v?:0f)/limits[2]).coerceIn(0f,1f),androidx.compose.animation.core.tween(700),label="pollutant")
    Column(modifier.clip(RoundedCornerShape(16.dp)).background(p.onSurface.copy(alpha=.04f)).padding(12.dp)) {
        Text(label,color=p.onSurfaceVariant,fontSize=14.sp,maxLines=1)
        Row(verticalAlignment=Alignment.Bottom) {
            Text(v?.let{String.format(Locale.TAIWAN,if(it>=100)"%.0f" else "%.1f",it)}?:"—",color=p.onSurface,fontSize=20.sp,fontWeight=FontWeight.Bold)
            Spacer(Modifier.width(4.dp))
            Text("μg/m³",color=p.onSurfaceVariant,fontSize=14.sp,modifier=Modifier.padding(bottom=2.dp))
        }
        Spacer(Modifier.height(6.dp))
        Box(Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)).background(p.onSurface.copy(alpha=.08f))) {
            Box(Modifier.fillMaxWidth(fill).fillMaxHeight().clip(RoundedCornerShape(3.dp)).background(color))
        }
    }
}


private fun dayLabel(at:Instant,now:Instant,zone:ZoneId):String {
    val d=at.atZone(zone).toLocalDate();val today=now.atZone(zone).toLocalDate()
    return when(d){today->"今天";today.plusDays(1)->"明天";else->DateTimeFormatter.ofPattern("M/d").format(d)}
}
private fun windWord(b:Int)=when{b<=1->"無風";b<=3->"微風";b<=5->"和風";b<=7->"強風";else->"非常強風"}
private fun mugginess(dew:Double)=when{dew>=24->"非常悶熱";dew>=20->"悶熱";dew>=16->"略潮濕";dew>=10->"舒適";else->"乾燥"}
private fun aqiWord(a:Int)=when{a<=50->"良好";a<=100->"普通";a<=150->"敏感族群不健康";a<=200->"不健康";a<=300->"非常不健康";else->"危害"}
private fun aqiColor(a:Int)=when{a<=50->Color(0xFF2E9D5B);a<=100->Color(0xFFB98500);a<=150->Color(0xFFE07A1F);a<=200->Color(0xFFD64541);else->Color(0xFF8E44AD)}
private fun number(value:Double?,unit:String)=value?.takeIf{it.isFinite()}?.let{String.format(Locale.TAIWAN,"%.1f",it)+if(unit.isBlank())"" else " $unit"}?:"未提供"

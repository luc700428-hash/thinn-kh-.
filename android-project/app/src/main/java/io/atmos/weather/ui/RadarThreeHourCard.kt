package io.atmos.weather.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.ContentScale
import io.atmos.weather.ui.AppText as Text
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.atmos.weather.domain.model.WeatherSnapshot
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.delay

/** Radar observation + 3-hour weather MODEL comparison. Neither is mislabelled as nowcasting. */
@Composable
internal fun RadarThreeHourCard(weather:WeatherSnapshot,open:((String)->Unit)?=null) {
    var radar by remember { mutableStateOf<RadarImage?>(null) }
    var loading by remember { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }
    var showHistory by remember { mutableStateOf(false) }
    val lat=weather.city.coordinate.latitude
    val lon=weather.city.coordinate.longitude
    // At home the picture is the island of the radar page itself, with its rain and its clouds.
    val isle=open!=null&&io.atmos.weather.location.Region.of(lat,lon)==io.atmos.weather.location.Region.Area.TAIWAN
    val supported=!isle&&CwaRadarObservation.coverage(lat,lon)
    LaunchedEffect(supported,weather.fetchedAt,attempt) {
        if(!supported){radar=null;return@LaunchedEffect}
        loading=true
        try {
            var next=CwaRadarObservation.latest(force=attempt>0)
            if(next==null){delay(700);next=CwaRadarObservation.latest(force=true)}
            radar=next
        } finally{loading=false}
    }
    RadarThreeHourContent(weather,radar,loading,{attempt++},{if(open!=null)open("radar") else showHistory=true},picture=if(isle&&open!=null)({io.atmos.weather.isle.IsleRadarPicture(weather,open=open)}) else null,
        past={ink,soft->io.atmos.weather.ui.PastRain(lat,lon,ink,soft)})
    if (showHistory) CompositionLocalProvider(LocalWeatherCardPalette provides null) {
        RadarHistoryDialog(onClose={showHistory=false},latitude=lat,longitude=lon)
    }
}

@Composable internal fun RadarThreeHourContent(weather:WeatherSnapshot,radar:RadarImage?,loading:Boolean,
    onRetry:()->Unit,onHistory:()->Unit,now:Instant=Instant.now(),picture:(@Composable ()->Unit)?=null,past:(@Composable (Color,Color)->Unit)?=null) {
    val cards=LocalWeatherCardPalette.current
    val ink=cards?.ink?:MaterialTheme.colorScheme.onSurface
    val muted=cards?.secondary?:if(MaterialTheme.colorScheme.background.red>.5f)brandColor(0xFF435953) else brandColor(0xFFBAD9D0)
    val blue=cards?.accent?:MaterialTheme.colorScheme.primary
    val warning=if(MaterialTheme.colorScheme.background.red>.5f)Color(0xFF8A4300) else Color(0xFFFFD6A8)
    val lat=weather.city.coordinate.latitude
    val lon=weather.city.coordinate.longitude
    val supported=CwaRadarObservation.coverage(lat,lon)
    var globalAttempt by remember{mutableIntStateOf(0)}
    val zone=runCatching{ZoneId.of(weather.timeZoneId?:"Asia/Taipei")}.getOrDefault(ZoneId.of("Asia/Taipei"))
    val clock=DateTimeFormatter.ofPattern("MM/dd HH:mm").withZone(zone)
    val start=now
    val range=weather.hourly.filter { !it.at.isBefore(start.minusSeconds(900)) && it.at.isBefore(start.plus(3,ChronoUnit.HOURS)) }
    val rain=range.mapNotNull { it.precipitationProbabilityPct }.maxOrNull()
    val snow=range.mapNotNull { it.snowfallProbabilityPct }.maxOrNull()
    GlassSurface {
        Text(if(picture!=null)"降雨雷達" else "降雨實況與三小時預報",fontSize=20.sp,color=ink,fontWeight=FontWeight.Bold)
        Spacer(Modifier.height(7.dp))
        if(picture!=null)picture() else {
        Text(if(supported)"即時雷達觀測 · 三小時模型預報" else "全球雷達觀測 · 三小時模型預報",fontSize=14.sp,color=muted)
        Spacer(Modifier.height(11.dp))
        if(supported && radar!=null) {
            val observation=radar!!
            Box(Modifier.fillMaxWidth().aspectRatio(1f).border(1.dp,Color.White.copy(alpha=.32f),RoundedCornerShape(18.dp))) {
                Image(observation.bitmap.asImageBitmap(),contentDescription=io.atmos.weather.ui.trd("中央氣象署雷達回波圖；顯示觀測，不是三小時預測"),
                    modifier=Modifier.fillMaxSize(),contentScale=ContentScale.FillBounds)
                Box(Modifier.align(androidx.compose.ui.Alignment.TopStart).padding(9.dp)
                    .background(brandColor(0xD4102C24),RoundedCornerShape(12.dp))
                    .padding(horizontal=11.dp,vertical=6.dp)) {
                    Text("☁  雷達回波 · 觀測",fontSize=14.sp,color=Color.White)
                }
                Canvas(Modifier.fillMaxSize()) {
                    val (x,y)=CwaRadarObservation.mapPoint(lat,lon)
                    val point=Offset(x*size.width,y*size.height)
                    drawCircle(brandColor(0xFF14392F),radius=11.dp.toPx(),center=point)
                    drawCircle(Color(0xFFFFFFFF),radius=7.dp.toPx(),center=point,style=Stroke(3.dp.toPx()))
                    drawCircle(brandColor(0xFF9CDCCA),radius=3.dp.toPx(),center=point)
                }
            }
            Spacer(Modifier.height(8.dp))
            val time=observation.observedAt?:observation.modifiedAt
            val age=time?.let{(now.toEpochMilli()-it)/60000}
            Text("中央氣象署 · "+(time?.let{clock.format(Instant.ofEpochMilli(it))}?:"圖資時間未提供")+
                (if(observation.observedAt!=null)" 觀測" else " 圖檔更新")+
                (if(observation.cached || (age?:0)>=20)" · 較早圖資" else ""),fontSize=14.sp,color=ink)
        } else if(!supported) {
            // Abroad: the worldwide radar (RainViewer) instead of the CWA image.
            var frameAt by remember(lat,lon){mutableStateOf<Long?>(-1L)}
            Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(18.dp)).border(1.dp,Color.White.copy(alpha=.32f),RoundedCornerShape(18.dp))) {
                io.atmos.weather.radar.GlobalRadarPreview(lat,lon,Modifier.fillMaxSize(),globalAttempt){frameAt=it}
                Box(Modifier.align(androidx.compose.ui.Alignment.TopStart).padding(9.dp)
                    .background(brandColor(0xD4102C24),RoundedCornerShape(12.dp)).padding(horizontal=11.dp,vertical=6.dp)) {
                    Text("☁  全球雷達 · 觀測",fontSize=14.sp,color=Color.White)
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(when(val t=frameAt){-1L->"正在取得全球雷達…";null->"全球雷達暫時無法連線，可重試或開啟下方互動雷達。"
                else->"RainViewer 全球雷達 · "+clock.format(Instant.ofEpochSecond(t))+" 觀測"},fontSize=14.sp,color=ink)
            Text("© OpenStreetMap contributors",fontSize=14.sp,color=muted)
            Spacer(Modifier.height(10.dp))
            GlassTextButton({globalAttempt++}) { Text("重新取得全球雷達",color=blue,fontSize=14.sp) }
        } else {
            Text(when {
                !supported -> "超出雷達範圍"
                loading -> "正在讀取中央氣象署雷達觀測圖…"
                else -> "雷達連線未完成，請重試，或開啟下方互動雷達。"
            },fontSize=14.sp,color=warning)
        }
        if(supported) Spacer(Modifier.height(10.dp))
        if(supported) GlassTextButton(onRetry,busy=loading) {
            Text(if(loading)"更新雷達中…" else "重新取得觀測圖",color=blue,fontSize=14.sp)
        }
        }
        Spacer(Modifier.height(13.dp))
        Text("氣象預報 · 接下來三小時",fontSize=15.sp,color=ink,fontWeight=FontWeight.SemiBold)
        Text(if(rain!=null) "最高降水機率：$rain%" else "降水機率 —",
            color=ink,fontSize=16.sp)
        Text(if(snow!=null) "最高降雪機率：$snow%" else "降雪機率 —",
            fontSize=14.sp,color=muted)
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(7.dp)) {
            range.take(3).forEach { hour ->
                val time=DateTimeFormatter.ofPattern("HH:mm").withZone(zone).format(hour.at)
                val probability=hour.precipitationProbabilityPct
                Column(Modifier.weight(1f)
                    .background(blue.copy(alpha=.07f),RoundedCornerShape(18.dp))
                    .padding(vertical=13.dp,horizontal=6.dp),
                    horizontalAlignment=androidx.compose.ui.Alignment.CenterHorizontally) {
                    Text(time,color=ink,fontSize=14.sp)
                    Text(if((probability ?: 0)>=45) "☁☂" else "☁",fontSize=27.sp,color=blue)
                    Text(probability?.let { "$it%" } ?: "—",color=ink,fontSize=17.sp,
                        fontWeight=FontWeight.Bold)
                    Text(hour.temperatureC?.let { "${io.atmos.weather.ui.Temp.of(it)}°" } ?: "—",
                        fontSize=14.sp,color=muted)
                }
            }
        }
        past?.invoke(ink,muted)
        if(picture==null) {
        Spacer(Modifier.height(10.dp))
        GlassAction("在 App 內操作降雨雷達", "近 2 小時回波 · 縮放、拖曳與播放",onClick=onHistory)
        }
        Spacer(Modifier.height(5.dp))
    }
}

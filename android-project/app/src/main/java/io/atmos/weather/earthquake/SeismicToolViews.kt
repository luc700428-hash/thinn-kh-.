package io.atmos.weather.earthquake

import io.atmos.weather.ui.appleFace
import androidx.compose.animation.animateContentSize
import io.atmos.weather.ui.ThinnOpticalMaterial
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.geometry.Offset
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.atmos.weather.ui.AppText as Text
import io.atmos.weather.ui.GlassButton
import io.atmos.weather.ui.GlassOutlinedButton
import io.atmos.weather.ui.GlassSlider
import io.atmos.weather.ui.iosAppear
import io.atmos.weather.ui.iosHeartbeat
import io.atmos.weather.ui.iosJellyPress

/**
 * 回放與演練: one decision per card.
 *  - no replay running: pick an earthquake (or shuffle);
 *  - replay running: a player with play, a timeline marked at every bulletin, skip to the
 *    previous / next bulletin, speed and voice; the map above shows the waves;
 *  - drills: general, 921, or a custom one (place and magnitude).
 */
@Composable internal fun SeismicReplayPicker(reports:List<EarthquakeReport>,status:String,busy:Boolean,
    onPick:(EarthquakeReport)->Unit,onRandom:()->Unit) {
    val palette=MaterialTheme.colorScheme
    val candidates=reports.filter{SeismicGeo.visible(it.latitude,it.longitude)||it.category=="日本氣象廳"||it.category=="MetMalaysia"}.sortedByDescending{it.origin}.take(8)
    Column(Modifier.fillMaxWidth().testTag("seismic-replay-picker"),verticalArrangement=Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment=Alignment.CenterVertically) {
            Icon(Icons.Rounded.History,null,tint=palette.primary)
            Spacer(Modifier.width(8.dp))
            Text("地震回放",color=palette.onSurface,fontSize=20.sp,fontWeight=FontWeight.Bold,modifier=Modifier.weight(1f).padding(end = 10.dp))
            GlassOutlinedButton(onClick=onRandom,enabled=candidates.isNotEmpty()&&!busy,
                contentPadding=PaddingValues(horizontal=12.dp,vertical=8.dp)) {
                Icon(Icons.Rounded.Shuffle,null,Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("隨機",fontSize=14.sp)
            }
        }
        if(busy)Text("尋找速報紀錄…",color=palette.primary,fontSize=14.sp,fontWeight=FontWeight.SemiBold)
        else if(status.isNotBlank())Text(status,color=palette.primary,fontSize=14.sp,fontWeight=FontWeight.SemiBold)
        if(candidates.isEmpty())Text("尚無地震報告",color=palette.onSurfaceVariant,fontSize=14.sp)
        candidates.forEachIndexed{index,report->
            Row(Modifier.fillMaxWidth().iosAppear(index).iosJellyPress().clip(RoundedCornerShape(18.dp))
                .clickable(enabled=!busy,role=Role.Button){onPick(report)}
                .semantics{contentDescription=io.atmos.weather.ui.trd("回放 ${report.shortLocation} ${SeismicDisplayFormat.magnitude(report.magnitude)}")}
                .padding(horizontal=6.dp,vertical=8.dp),verticalAlignment=Alignment.CenterVertically) {
                SeismicIntensityTile(report.maxIntensity,40.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(report.shortLocation,color=palette.onSurface,fontSize=16.sp,fontWeight=FontWeight.SemiBold,
                        maxLines=1,overflow=TextOverflow.Ellipsis)
                    Text("${reportTime(report)} · ${SeismicDisplayFormat.magnitude(report.magnitude)}",color=palette.onSurfaceVariant,fontSize=14.sp)
                }
                Box(Modifier.size(36.dp).clip(CircleShape).background(palette.primary.copy(alpha=.14f)),contentAlignment=Alignment.Center) {
                    Icon(Icons.Rounded.PlayArrow,null,tint=palette.primary)
                }
            }
        }
    }
}

/**
 * The replay player, laid out like an earthquake report: the big intensity tile and place, the
 * key numbers, the player, then every county's estimate as it was at this moment of the replay.
 */
@Composable internal fun SeismicReplayPlayer(report:EarthquakeReport?,serial:Int?,position:Float,duration:Float,playing:Boolean,
    finished:Boolean,speed:Float,onSeek:(Float)->Unit,onToggle:()->Unit,onSpeed:(Float)->Unit,onVoice:(()->Unit)?,onStop:()->Unit,
    marks:List<Float> = emptyList(),incident:EewIncident?=null,drill:EewIncident?=null) {
    val palette=MaterialTheme.colorScheme
    val accent=seismicCautionInk
    val counties=incident?.localIntensityByCounty.orEmpty().filterValues{CwaEarthquakeParser.intensityRank(it)>0}
        .entries.sortedByDescending{CwaEarthquakeParser.intensityRank(it.value)}
    val maxNow=counties.firstOrNull()?.value
    Column(Modifier.fillMaxWidth().testTag("seismic-replay-player").animateContentSize(),verticalArrangement=Arrangement.spacedBy(14.dp)) {
        // Headline, as on the report page.
        Row(verticalAlignment=Alignment.CenterVertically) {
            SeismicIntensityTile(report?.maxIntensity?:maxNow,72.dp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(if(drill!=null)"演練" else "歷史回放",color=accent,fontSize=14.sp,fontWeight=FontWeight.SemiBold)
                Text(report?.shortLocation?:drill?.epicenter?.let{SeismicDisplayFormat.location(it)}?:"歷史地震",color=palette.onSurface,fontSize=24.sp,fontWeight=FontWeight.Bold,lineHeight=30.sp,
                    maxLines=2,overflow=TextOverflow.Ellipsis)
                Text(report?.let{reportTime(it,"yyyy/MM/dd HH:mm:ss")}?:"",color=palette.onSurfaceVariant,fontSize=15.sp)
            }
            Box(Modifier.size(40.dp).iosJellyPress().appleFace(io.atmos.weather.ui.plainFace()).clickable(role=Role.Button,onClick=onStop)
                .semantics{contentDescription=io.atmos.weather.ui.trd(if(drill!=null)"結束演練" else "結束回放")},contentAlignment=Alignment.Center) {
                Icon(Icons.Rounded.Close,null,tint=palette.onSurfaceVariant)
            }
        }
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(10.dp)) {
            listOf("規模" to SeismicDisplayFormat.magnitude(report?.magnitude?:drill?.magnitude),"深度" to SeismicDisplayFormat.depth(report?.depthKm?:drill?.depthKm),
                "最大震度" to ((report?.maxIntensity?.removeSuffix("級")?.trim()?.takeIf{it.isNotBlank()}?:maxNow)?.let{SeismicDisplayFormat.symbol(it)+" 級"}?:"—"),
                "速報" to (serial?.let{"第 $it 報"}?:"—")).forEach{(k,v)->
                Column(Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).background(ThinnOpticalMaterial.surface).padding(vertical=12.dp),
                    horizontalAlignment=Alignment.CenterHorizontally) {
                    androidx.compose.animation.AnimatedContent(v,label="replay-stat") { t ->
                        Text(t,color=if(k=="速報"&&serial!=null)accent else palette.onSurface,fontSize=17.sp,fontWeight=FontWeight.Bold,maxLines=1)
                    }
                    Text(k,color=palette.onSurfaceVariant,fontSize=14.sp)
                }
            }
        }
        // The player.
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(ThinnOpticalMaterial.surface).padding(14.dp),
            verticalArrangement=Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment=Alignment.CenterVertically) {
                Box(Modifier.size(56.dp).iosJellyPress().appleFace(palette.primary,true).clickable(role=Role.Button,onClick=onToggle)
                    .semantics{contentDescription=io.atmos.weather.ui.trd(if(playing)"暫停回放" else "播放回放")},contentAlignment=Alignment.Center) {
                    androidx.compose.animation.Crossfade(playing,animationSpec=androidx.compose.animation.core.tween(180),label="播放鍵形變") {p->
                        io.atmos.weather.ui.MorphIcon(if(p)Icons.Rounded.Pause else Icons.Rounded.PlayArrow,null,tint=palette.onPrimary,modifier=Modifier.size(30.dp))
                    }
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment=Alignment.CenterVertically) {
                        Text(if(finished)"回放完成" else "震後 ${position.toInt()} 秒",color=palette.onSurface,fontSize=16.sp,fontWeight=FontWeight.SemiBold,modifier=Modifier.weight(1f))
                        Text("${duration.toInt()} 秒",color=palette.onSurfaceVariant,fontSize=14.sp)
                    }
                    Spacer(Modifier.height(8.dp))
                    ReplayTimeline(position,duration,marks,accent,onSeek)
                }
            }
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                val prev=marks.lastOrNull{it<position-.5f}
                val next=marks.firstOrNull{it>position+.5f}
                RoundTool(Icons.Rounded.SkipPrevious,"上一報",prev!=null){prev?.let{onSeek(it)}}
                RoundTool(Icons.Rounded.SkipNext,"下一報",next!=null){next?.let{onSeek(it)}}
                Spacer(Modifier.weight(1f))
                listOf(1f,2f,4f).forEach{s->
                    val on=s==speed
                    Box(Modifier.height(38.dp).iosJellyPress().appleFace(if(on)palette.primary else io.atmos.weather.ui.plainFace(),on)
                        .clickable(role=Role.RadioButton){onSpeed(s)}.semantics{contentDescription=io.atmos.weather.ui.trd("${s.toInt()} 倍速")}
                        .padding(horizontal=13.dp),contentAlignment=Alignment.Center) {
                        Text("${s.toInt()}×",color=io.atmos.weather.ui.inkWithFace(if(on)palette.onPrimary else palette.onSurface),fontSize=15.sp,fontWeight=FontWeight.SemiBold)
                    }
                }
                if(onVoice!=null)RoundTool(Icons.Rounded.RecordVoiceOver,"重播語音",true,onVoice)
            }
        }
        // Every county's estimate at this moment, highest first — it grows as the bulletins arrive.
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(ThinnOpticalMaterial.surface).padding(14.dp).animateContentSize(),
            verticalArrangement=Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment=Alignment.CenterVertically) {
                Text("各地預估震度",color=palette.onSurface,fontSize=18.sp,fontWeight=FontWeight.Bold,modifier=Modifier.weight(1f))
                if(maxNow!=null)Text("最大 ${SeismicDisplayFormat.symbol(maxNow)} 級",color=accent,fontSize=15.sp,fontWeight=FontWeight.SemiBold)
            }
            if(counties.isEmpty())Text(if(serial==null)"等待第一報" else "各地無明顯搖晃",color=palette.onSurfaceVariant,fontSize=14.sp)
            counties.take(12).forEach{(county,grade)->
                Row(verticalAlignment=Alignment.CenterVertically) {
                    androidx.compose.animation.AnimatedContent(grade,label="county-grade") { g -> SeismicIntensityTile(g,36.dp) }
                    Spacer(Modifier.width(12.dp))
                    Text(county,color=palette.onSurface,fontSize=16.sp,fontWeight=FontWeight.SemiBold,modifier=Modifier.weight(1f))
                    Text("${SeismicDisplayFormat.symbol(grade)} 級",color=palette.onSurfaceVariant,fontSize=15.sp)
                }
            }
        }
    }
}

/** The replay timeline: elapsed time, a tick at every bulletin, drag or tap to move. */
@Composable private fun ReplayTimeline(position:Float,duration:Float,marks:List<Float>,accent:Color,onSeek:(Float)->Unit) {
    val palette=MaterialTheme.colorScheme
    val total=duration.coerceAtLeast(1f)
    val shown by animateFloatAsState(position/total,spring(1f,2000f),label="replay-thumb")
    Canvas(Modifier.fillMaxWidth().height(28.dp).semantics{contentDescription=io.atmos.weather.ui.trd("回放進度")}
        .pointerInput(total){detectTapGestures{o->onSeek((o.x/size.width).coerceIn(0f,1f)*total)}}
        .pointerInput(total){detectHorizontalDragGestures{change,_->change.consume();onSeek((change.position.x/size.width).coerceIn(0f,1f)*total)}}) {
        val y=size.height/2;val h=5.dp.toPx()
        drawLine(palette.onSurface.copy(alpha=.12f),Offset(0f,y),Offset(size.width,y),h,androidx.compose.ui.graphics.StrokeCap.Round)
        drawLine(palette.primary,Offset(0f,y),Offset(size.width*shown,y),h,androidx.compose.ui.graphics.StrokeCap.Round)
        marks.forEach{m->val x=size.width*(m/total);drawCircle(accent,3.5.dp.toPx(),Offset(x,y))}
        drawCircle(Color.White,9.dp.toPx(),Offset(size.width*shown,y))
        drawCircle(palette.primary,5.dp.toPx(),Offset(size.width*shown,y))
    }
}

@Composable private fun RoundTool(icon:androidx.compose.ui.graphics.vector.ImageVector,label:String,enabled:Boolean,onClick:()->Unit) {
    val palette=MaterialTheme.colorScheme
    Box(Modifier.size(40.dp).iosJellyPress().appleFace(io.atmos.weather.ui.plainFace())
        .clickable(enabled=enabled,role=Role.Button,onClick=onClick).semantics{contentDescription=io.atmos.weather.ui.trd(label)},contentAlignment=Alignment.Center) {
        Icon(icon,null,tint=if(enabled)palette.onSurface else palette.onSurface.copy(alpha=.3f),modifier=Modifier.size(22.dp))
    }
}

/** Drills as large tiles; the custom one opens a place row and a magnitude slider. */
@Composable internal fun SeismicDrillPanel(onGeneral:()->Unit,onChiChi:()->Unit,
    onCustom:(SeismicSimulation.Place,Double)->Unit={_,_->},japan:Boolean=false,malaysia:Boolean=false) {
    val palette=MaterialTheme.colorScheme
    var customOpen by rememberSaveable{mutableStateOf(false)}
    var place by rememberSaveable{mutableStateOf(SeismicSimulation.Place.HUALIEN)}
    var magnitude by rememberSaveable{mutableFloatStateOf(6.5f)}
    Column(Modifier.fillMaxWidth().testTag("seismic-drill-panel"),verticalArrangement=Arrangement.spacedBy(10.dp)) {
        Text("防災演練",fontSize=20.sp,color=palette.onSurface,fontWeight=FontWeight.Bold)
        if(malaysia) {
            DrillTile("沙巴 Ranau 地震演練","M 6.0 · 2015 年情境",Color(0xFF3FA7F5),onGeneral,0)
            DrillTile("蘇門答臘大地震演練","M 8.6 · 西岸外海（模擬）",Color(0xFFE5484D),onChiChi,1)
        } else if(japan) {
            DrillTile("首都直下地震演練","M 7.3 · 東京灣北部（模擬）",Color(0xFF3FA7F5),onGeneral,0)
            DrillTile("南海海槽巨大地震演練","M 8.6 · 紀伊半島沖（模擬）",Color(0xFFE5484D),onChiChi,1)
        } else {
        DrillTile("一般演練","約 1 分鐘",Color(0xFF3FA7F5),onGeneral,0)
        DrillTile("臺灣 921 大地震演練","M 7.3 · 1999",Color(0xFFE5484D),onChiChi,1)
        // The same island as on the weather page, opened at its waves.
        var isle by rememberSaveable{mutableStateOf(false)}
        io.atmos.weather.isle.IsleCard("光點臺灣","點哪裡，震波就從哪裡散開",palette.onSurface,palette.onSurfaceVariant,palette.onSurface.copy(alpha=.05f)){isle=true}
        var deep by rememberSaveable{mutableStateOf(false)}
        io.atmos.weather.isle.IsleCard("3D 板塊與斷層剖面","把地底切開，看震央與深度",palette.onSurface,palette.onSurfaceVariant,palette.onSurface.copy(alpha=.05f),picture="card_deep"){deep=true}
        if(deep)io.atmos.weather.isle.IslePage(null,{deep=false},io.atmos.weather.isle.Layer.DEEP)
        if(isle)io.atmos.weather.isle.IslePage(null,{isle=false},io.atmos.weather.isle.Layer.WAVE)
        }
        DrillTile("自訂演練","${place.label} · M ${"%.1f".format(java.util.Locale.US,magnitude)}",Color(0xFFF5A524),{customOpen=!customOpen},2,
            icon=Icons.Rounded.Tune)
        AnimatedVisibility(customOpen) {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(palette.onSurface.copy(alpha=.05f)).padding(12.dp),
                verticalArrangement=Arrangement.spacedBy(10.dp)) {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                    SeismicSimulation.Place.entries.forEach{p->
                        val on=p==place
                        Box(Modifier.height(38.dp).iosJellyPress().appleFace(if(on)palette.primary else io.atmos.weather.ui.plainFace(),on)
                            .clickable(role=Role.RadioButton){place=p}.padding(horizontal=14.dp),contentAlignment=Alignment.Center) {
                            Text(p.label,color=io.atmos.weather.ui.inkWithFace(if(on)palette.onPrimary else palette.onSurface),fontSize=15.sp,maxLines=1)
                        }
                    }
                }
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Text("規模",color=palette.onSurface,fontSize=15.sp)
                    Spacer(Modifier.weight(1f))
                    Text("M ${"%.1f".format(java.util.Locale.US,magnitude)}",color=palette.onSurface,fontSize=15.sp,fontWeight=FontWeight.SemiBold)
                }
                GlassSlider(magnitude,{magnitude=(it*10).toInt()/10f},valueRange=4.5f..7.8f,modifier=Modifier.fillMaxWidth())
                GlassButton(onClick={onCustom(place,magnitude.toDouble())},modifier=Modifier.fillMaxWidth()) { Text("開始演練") }
            }
        }
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(palette.onSurface.copy(alpha=.05f)).padding(12.dp),
            horizontalArrangement=Arrangement.SpaceEvenly) {
            listOf("趴下","掩護","穩住").forEachIndexed{i,step->
                Column(horizontalAlignment=Alignment.CenterHorizontally) {
                    Text("${i+1}",color=palette.primary,fontSize=18.sp,fontWeight=FontWeight.Bold)
                    Text(step,color=palette.onSurface,fontSize=15.sp,fontWeight=FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable private fun DrillTile(title:String,detail:String,accent:Color,onStart:()->Unit,index:Int,
    icon:androidx.compose.ui.graphics.vector.ImageVector=Icons.Rounded.PlayArrow) {
    val palette=MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().iosAppear(index).iosJellyPress().clip(RoundedCornerShape(20.dp)).background(accent.copy(alpha=.12f))
        .clickable(role=Role.Button,onClick=onStart).semantics{contentDescription=io.atmos.weather.ui.trd("開始$title")}.padding(14.dp),
        verticalAlignment=Alignment.CenterVertically) {
        Box(Modifier.size(44.dp).clip(CircleShape).background(accent),contentAlignment=Alignment.Center) {
            Icon(icon,null,tint=Color.White)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title,color=palette.onSurface,fontSize=17.sp,fontWeight=FontWeight.Bold)
            Text(detail,color=palette.onSurfaceVariant,fontSize=14.sp,lineHeight=19.sp)
        }
    }
}

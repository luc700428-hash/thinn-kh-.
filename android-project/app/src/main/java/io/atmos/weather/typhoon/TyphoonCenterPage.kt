package io.atmos.weather.typhoon

import io.atmos.weather.ui.iosAppearNext

import io.atmos.weather.ui.brandColor
import io.atmos.weather.ui.animatedBrandArgb

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.atmos.weather.alerts.CwaWarning
import io.atmos.weather.earthquake.CwaOfficialGateway
import io.atmos.weather.maps.*
import io.atmos.weather.ui.*
import io.atmos.weather.ui.AppText as Text
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.flow.conflate
import androidx.compose.ui.graphics.graphicsLayer

/** Official tracks, probability values and regional geography are all usable inside the app. */
@Composable fun TyphoonCenterPage(warnings:List<CwaWarning>,onClose:()->Unit,
    initialBackup:List<GdacsCyclone> = emptyList(),primaryUnavailable:Boolean=false,
    currentLat:Double=Double.NaN,currentLon:Double=Double.NaN,currentName:String="目前位置") {
    val context=LocalContext.current;val palette=MaterialTheme.colorScheme;val scope=rememberCoroutineScope()
    var fixes by remember {mutableStateOf<List<TyphoonFix>>(emptyList())}
    var timelines by remember {mutableStateOf<List<StormTimeline>>(emptyList())}
    var selectedTimeline by remember {mutableStateOf<StormTimeline?>(null)}
    var selectedWarning by remember {mutableStateOf<CwaWarning?>(null)}
    var focusStorm by remember {mutableStateOf("")}
    var loading by remember {mutableStateOf(false)}
    var status by remember {mutableStateOf(if(primaryUnavailable)"正在重新連接官方路徑…" else "正在取得官方路徑…")}
    var probabilityLoading by remember {mutableStateOf(false)}
    var officialProbability by remember {mutableStateOf<CwaWindProbability.Snapshot?>(null)}
    fun refresh() {
        if(loading||probabilityLoading)return
        loading=true
        scope.launch {
            try {
                val data=CwaOfficialGateway.read(context,"W-C0034-005")
                val parsed=withContext(Dispatchers.Default) {
                    OfficialTyphoonTrack.extract(data) to OfficialStormTimeline.parse(data)
                }
                fixes=parsed.first;timelines=parsed.second
                status=if(fixes.isEmpty())"目前沒有可顯示的官方熱帶氣旋路徑" else "中央氣象署最新預報 · 點選颱風可檢視時間軸"
            } catch(cancel:CancellationException){throw cancel}
              catch(_:Exception){status="官方路徑暫時無法更新，可重試；已載入的地圖仍可操作"}
            finally{loading=false}
        }
        scope.launch {
            probabilityLoading=true
            try {officialProbability=CwaWindProbability.read(forceRefresh=true)}
            catch(cancel:CancellationException){throw cancel}
            finally{probabilityLoading=false}
        }
    }
    LaunchedEffect(Unit){refresh()}
    BackHandler(selectedTimeline!=null||selectedWarning!=null) {
        if(selectedWarning!=null)selectedWarning=null else selectedTimeline=null
    }
    val root:@Composable ()->Unit={
        Column(Modifier.fillMaxSize().background(palette.background).statusBarsPadding().navigationBarsPadding()) {
            TyphoonPageHeader(loading||probabilityLoading,onClose,{refresh()})
            Column(Modifier.weight(1f).appleBouncingScroll().verticalScroll(rememberScrollState())
                .padding(horizontal=16.dp).padding(top=12.dp,bottom=128.dp),verticalArrangement=Arrangement.spacedBy(16.dp)) {
                val ids=fixes.map{it.stormId}.filter{it.isNotBlank()}.distinct()
                val focused=focusStorm.takeIf{it in ids}?:ids.firstOrNull()
                // r62: one hero card says at a glance whether a storm is out there and how strong it is.
                StormHero(timelines.firstOrNull{focused==null||it.stormId==focused},fixes.isNotEmpty(),loading,status,
                    warnings.any{it.title.contains("颱風")||it.summary.contains("颱風警報")}) {timelines.firstOrNull{focused==null||it.stormId==focused}?.let{selectedTimeline=it}}
                if(ids.size>1) io.atmos.weather.next.NextReorderableToolDock(
                    actions=ids.map {id->io.atmos.weather.next.NextToolAction(id,timelines.firstOrNull{it.stormId==id}?.name?:id,Icons.Rounded.Cyclone)},
                    selectedId=focused,onSelected={focusStorm=it},onOrderChanged={},maxVisible=4,
                    reduceMotion=rememberAppleReduceMotion(),reduceTransparency=rememberAppleReduceTransparency(),modifier=Modifier.fillMaxWidth())
                val points=fixes.filter{focused==null||it.stormId==focused}
                OfficialTrackPlot(points)
                timelines.filter{focused==null||it.stormId==focused}.forEach {storm->
                    StormTimelineCard(storm){selectedTimeline=storm}
                }
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(palette.surface)
                    .border(.75.dp,palette.outlineVariant.copy(alpha=.6f),RoundedCornerShape(26.dp)).padding(18.dp)) {
                    Row(verticalAlignment=Alignment.CenterVertically) {
                        Box(Modifier.size(34.dp).clip(RoundedCornerShape(11.dp)).background(Color(0xFF0A84FF)),contentAlignment=Alignment.Center) {
                            Icon(Icons.Rounded.Air,null,tint=Color.White,modifier=Modifier.size(20.dp))
                        }
                        Spacer(Modifier.width(10.dp))
                        Text("七級風暴風圈侵襲機率",color=palette.onSurface,fontSize=20.sp,fontWeight=androidx.compose.ui.text.font.FontWeight.SemiBold)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text("未來 120 小時",color=palette.onSurfaceVariant,fontSize=14.sp)
                    // No storm and no official figures: one calm line instead of a grid of 「未提供」.
                    val calm=fixes.isEmpty()&&timelines.isEmpty()&&officialProbability==null&&!probabilityLoading
                    if(calm) {
                        Spacer(Modifier.height(10.dp))
                        Text("目前沒有颱風，所以沒有侵襲機率。有颱風時，這裡會顯示你所在地與各縣市被七級風吹到的機率。",
                            color=palette.onSurface,fontSize=15.sp,lineHeight=21.sp)
                    } else {
                    val currentReference=officialProbability?.cityTable?.reference(currentLon,currentLat,currentName)
                    val risks=listOf(Triple(currentReference?.name?:currentName,currentLon,currentLat),
                        Triple("南投縣",120.69,23.91),Triple("澎湖縣",119.57,23.57),
                        Triple("金門縣",118.32,24.43),Triple("連江縣",119.95,26.16)).distinctBy{it.first}
                    risks.chunked(2).forEach {group->
                        Spacer(Modifier.height(10.dp))
                        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                            group.forEach {(name,lon,lat)->
                                val value=officialProbability?.at(lon,lat,if(lon==currentLon&&lat==currentLat)currentName else name)
                                ProbabilityTile(io.atmos.weather.location.LocationLabels.clean(name),value,Modifier.weight(1f))
                            }
                            if(group.size==1)Spacer(Modifier.weight(1f))
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    val probabilityMessage=when {
                        probabilityLoading->"正在取得官方機率…"
                        CwaWindProbability.fetchState==CwaWindProbability.FetchState.CACHED->"更新失敗，顯示先前資料"
                        officialProbability?.cityTable!=null->""
                        officialProbability!=null->"目前顯示官方等值區間；缺值不推定為 0%。"
                        CwaWindProbability.fetchState==CwaWindProbability.FetchState.STALE->"官方檔案時間較舊，暫不當作目前機率；未提供不代表 0%。"
                        CwaWindProbability.fetchState==CwaWindProbability.FetchState.NO_USABLE_REGIONS->"官方暫無可核對的機率範圍；未提供不代表 0%。"
                        else->"目前沒有可核對的官方機率，請稍後重試；缺值不代表 0%。"
                    }
                    Text(probabilityMessage,color=palette.onSurfaceVariant,fontSize=14.sp)
                    officialProbability?.sourceUpdatedAt?.let {at->
                        Text("官方發布："+Instant.ofEpochMilli(at).atZone(ZoneId.of("Asia/Taipei")).format(DateTimeFormatter.ofPattern("MM/dd HH:mm")),color=palette.onSurfaceVariant,fontSize=14.sp)
                    }
                    }
                }
                warnings.filter{it.title.contains("颱風")||it.summary.contains("颱風警報")}.forEach {warning->
                    StormWarningCard(warning.title,warning.summary.take(120)){selectedWarning=warning}
                }
            }
        }
    }
    // Retain the selected timeline while the outgoing layer animates away.
    var retainedTimeline by remember{mutableStateOf<StormTimeline?>(null)}
    if(selectedTimeline!=null)retainedTimeline=selectedTimeline
    AppleParallaxStack(selectedTimeline!=null,{selectedTimeline=null},Modifier.fillMaxSize(),root) {
        retainedTimeline?.let{StormTimelineOverlay(it){selectedTimeline=null}}
    }
    var retainedWarning by remember{mutableStateOf<CwaWarning?>(null)}
    selectedWarning?.let{retainedWarning=it}
    MainDetailLayer(selectedWarning!=null,{selectedWarning=null}) {
        retainedWarning?.let{warning->io.atmos.weather.alerts.CwaAlertsPage(
            initialTitle=warning.title,initialUrl=warning.link,initialNotices=warnings,onClose={selectedWarning=null})}
    }
}

@Composable internal fun TyphoonPageHeader(loading:Boolean,onClose:()->Unit,onRefresh:()->Unit) {
    Box(Modifier.fillMaxWidth()) {
        IOSSettingsHeader("颱風動向與警報",onClose)
        GlassIconButton(onRefresh,enabled=!loading,modifier=Modifier.align(Alignment.CenterEnd).padding(end=16.dp)) {
            Icon(Icons.Rounded.Refresh,io.atmos.weather.ui.trd("更新官方颱風資料"),tint=MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable private fun OfficialTrackPlot(points:List<TyphoonFix>) {
    val palette=MaterialTheme.colorScheme
    val dark=palette.background.red<.5f
    val regional=rememberRegionalVectorAtlas();val taiwan=rememberTaiwanVectorAtlas()
    val displayPoints=remember(points){points.filter{it.kind==TyphoonFix.Kind.OBSERVED}.takeLast(10)+points.filter{it.kind==TyphoonFix.Kind.FORECAST}.takeLast(24)}
    val tracks=remember(points){VerifiedTrackPlanner.verifiedForecastSegments(points.map{DatedTyphoonPosition(it.stormId,it.latitude,it.longitude,it.kind==TyphoonFix.Kind.FORECAST,it.timestamp)})}
    var canvasSize by remember{mutableStateOf(IntSize.Zero)}
    var fitTrack by remember(points){mutableStateOf(true)}
    var mapZoom by remember{mutableFloatStateOf(1f)};var mapPan by remember{mutableStateOf(Offset.Zero)}
    val padding=with(LocalDensity.current){22.dp.toPx()}
    val reference=remember(displayPoints){displayPoints.map{it.latitude to it.longitude}+TyphoonGeoBackdrop.keyAnchors.map{it.second to it.first}}
    val timeLabels=remember(displayPoints){val format=DateTimeFormatter.ofPattern("dd日 HH:mm");val zone=ZoneId.of("Asia/Taipei")
        displayPoints.associateWith{VerifiedTrackPlanner.parseTime(it.timestamp)?.atZone(zone)?.format(format)}}
    val base=remember(reference,canvasSize,fitTrack,padding){
        if(fitTrack)TyphoonViewport.forPoints(reference,canvasSize.width.toFloat().coerceAtLeast(1f),canvasSize.height.toFloat().coerceAtLeast(1f),padding)
        else TyphoonViewport.forTaiwan(canvasSize.width.toFloat().coerceAtLeast(1f),canvasSize.height.toFloat().coerceAtLeast(1f),padding)
    }
    val view=remember(base,mapZoom,mapPan){val scale=base.pxPerKm*mapZoom
        TyphoonViewport(base.originXKm-mapPan.x/scale,base.originYKm+mapPan.y/scale,scale,base.widthPx,base.heightPx,base.cosCenter)}
    val latestView by rememberUpdatedState(view)
    var atlasRevision by remember(regional){mutableIntStateOf(0)}
    LaunchedEffect(regional){val atlas=regional?:return@LaunchedEffect
        // One worker and conflated camera updates: never concatenate source vectors on the gesture thread.
        snapshotFlow{latestView}.conflate().collect{camera->atlas.prepare(camera);atlasRevision++}}
    val predicted=if(dark)brandColor(0xFF81D3BC) else brandColor(0xFF246754)
    val observed=if(dark)Color(0xFFFFD389) else Color(0xFF8F4B00)
    val labelDensity=LocalDensity.current.density
    val timePaint=remember(dark,labelDensity,io.atmos.weather.ui.ThemeMotion.current){android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply{
        color=if(dark)animatedBrandArgb(0xFFECF8F5) else animatedBrandArgb(0xFF174236);textSize=12*labelDensity
        typeface=android.graphics.Typeface.create("sans-serif-medium",android.graphics.Typeface.NORMAL)
        setShadowLayer(2*labelDensity,0f,labelDensity,if(dark)animatedBrandArgb(0xFF081612) else 0xfff7fcff.toInt())
    }}
    val touching=rememberTouching()
    Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
        Box(Modifier.fillMaxWidth().height(io.atmos.weather.ui.adaptiveMapHeight(440.dp)).trackTouch(touching).clip(RoundedCornerShape(25.dp))
            .background(if(dark)brandColor(0xFF0B201A) else brandColor(0xFFDDF3ED)).border(1.dp,palette.outlineVariant,RoundedCornerShape(25.dp))
            .pointerInput(Unit){detectTransformGestures {centroid,move,factor,_->
                if(factor.isFinite()&&factor>0&&move.x.isFinite()&&move.y.isFinite()) {
                    val next=(mapZoom*factor).coerceIn(1f,32f);val anchor=centroid-Offset(size.width/2f,size.height/2f)
                    val pan=anchor+(mapPan-anchor)*(next/mapZoom)+move
                    mapZoom=next;mapPan=Offset(pan.x.coerceIn(-size.width*next,size.width*next),pan.y.coerceIn(-size.height*next,size.height*next))
                }
            }}) {
            // Drawn once into a bitmap while the page scrolls (graphicsLayer() alone still replayed every path).
            Spacer(Modifier.matchParentSize().graphicsLayer().onSizeChanged{canvasSize=it}.rasterCached(touching.value) {
                atlasRevision
                regional?.draw(this,view,dark,preparedOnly=true)
                taiwan?.draw(this){lon,lat->val p=view.project(lon,lat);Offset(p.first,p.second)}
                drawRegionalPlaceLabels(view,dark)
                tracks.forEach {track->for(i in 0 until track.size-1){
                    val a=view.project(track[i].longitude,track[i].latitude);val b=view.project(track[i+1].longitude,track[i+1].latitude)
                    drawDirectedTrack(Offset(a.first,a.second),Offset(b.first,b.second),predicted)
                }}
                val labelled=mutableListOf<Offset>()
                displayPoints.forEach {point->
                    val p=view.project(point.longitude,point.latitude);val at=Offset(p.first,p.second)
                    if(at.x !in 0f..size.width||at.y !in 0f..size.height)return@forEach
                    val color=if(point.kind==TyphoonFix.Kind.OBSERVED)observed else predicted
                    drawCircle(color.copy(alpha=.28f),9.dp.toPx(),at,style=Stroke(1.dp.toPx()))
                    drawCircle(if(dark)brandColor(0xFF0D241D) else Color.White,5.5.dp.toPx(),at)
                    drawCircle(color,4.dp.toPx(),at)
                    if(point.kind==TyphoonFix.Kind.FORECAST&&labelled.none{(it-at).getDistance()<72.dp.toPx()}) {
                        timeLabels[point]?.let {
                            drawTrackTime(it,at,timePaint);labelled+=at
                        }
                    }
                }
            })
            Column(Modifier.align(Alignment.TopEnd).padding(10.dp),verticalArrangement=Arrangement.spacedBy(7.dp)) {
                GlassTextButton({fitTrack=!fitTrack;mapZoom=1f;mapPan=Offset.Zero}){Text(if(fitTrack)"回到臺灣" else "完整路徑")}
                GlassIconButton({mapZoom=(mapZoom*1.5f).coerceAtMost(32f)}){Icon(Icons.Rounded.Add,io.atmos.weather.ui.trd("放大颱風地圖"))}
                GlassIconButton({mapZoom=(mapZoom/1.5f).coerceAtLeast(1f)}){Icon(Icons.Rounded.Remove,io.atmos.weather.ui.trd("縮小颱風地圖"))}
            }
            Text("Natural Earth 10m · © 國土測繪中心",color=if(dark)brandColor(0xFFD1EFE6) else brandColor(0xFF1E463B),fontSize=14.sp,
                modifier=Modifier.align(Alignment.BottomStart).background(if(dark)brandColor(0xD90B201A) else brandColor(0xDEDDF3ED)).padding(7.dp))
        }
        Row(horizontalArrangement=Arrangement.spacedBy(16.dp)) {
            Text("● 實測位置",color=observed,fontSize=14.sp);Text("┄ 官方預報 →",color=predicted,fontSize=14.sp)
        }
    }
}


/** The page's lead: the storm now (name, wind, pressure, gale radius) or a calm "no storm" card. */
@Composable internal fun StormHero(storm:StormTimeline?,hasTrack:Boolean,loading:Boolean,status:String,warned:Boolean,onOpen:()->Unit) {
    val reduce=rememberAppleReduceMotion()
    val turn=rememberDecorPhase(6000,enabled=!reduce&&storm!=null)
    val active=storm!=null||hasTrack
    val colors=when { warned->listOf(Color(0xFF7A1020),Color(0xFFD1323F)); active->listOf(Color(0xFF0B3A5B),Color(0xFF1E7FB8)); else->listOf(Color(0xFF1F6F5C),Color(0xFF4FB59A)) }
    val now=Instant.now()
    val fix=storm?.fixes?.lastOrNull{!it.time.isAfter(now)}?:storm?.fixes?.firstOrNull()
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(30.dp)).background(androidx.compose.ui.graphics.Brush.linearGradient(colors))) {
    // Arms of cloud turning on the right; without a storm, only quiet rings.
    PointField(Modifier.matchParentSize(),active,touch=Color.White,room=false,light=true,quiet=.74f,make={if(active)PointScenes.Storm(it,Color.White,.80f,.42f,if(warned)1.5f else 1f) else PointScenes.Drift(it,{Color.White})})
    Column(Modifier.fillMaxWidth()
        .then(if(storm!=null)Modifier.clickable(onClickLabel="查看預報時間軸",onClick=onOpen) else Modifier).padding(20.dp)) {
        Row(verticalAlignment=Alignment.CenterVertically) {
            Box(Modifier.size(58.dp).clip(RoundedCornerShape(18.dp)).background(Color.White.copy(alpha=.16f)),contentAlignment=Alignment.Center) {
                Icon(if(active)Icons.Rounded.Cyclone else Icons.Rounded.WbSunny,null,tint=Color.White,
                    modifier=Modifier.size(36.dp).graphicsLayer{rotationZ=-360f*turn.value})
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(when{warned->"颱風警報";active->"熱帶氣旋動態";else->"目前沒有颱風"},color=Color.White.copy(alpha=.8f),fontSize=14.sp)
                Text(storm?.let{(if(it.typhoonNumber.isNotBlank())"第 ${it.typhoonNumber} 號 " else "")+it.name}?:if(loading)"正在取得官方路徑…" else if(active)"官方路徑" else "海上很平靜",
                    color=Color.White,fontSize=24.sp,fontWeight=androidx.compose.ui.text.font.FontWeight.Bold,maxLines=2)
            }
        }
        if(fix!=null) {
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                HeroFact("最大風速",fix.windMs?.let{"${it.toInt()} m/s"}?:"—",Modifier.weight(1f))
                HeroFact("中心氣壓",fix.pressureHpa?.let{"${it.toInt()} hPa"}?:"—",Modifier.weight(1f))
                HeroFact("暴風半徑",fix.radius7Km?.let{"${it.toInt()} km"}?:"—",Modifier.weight(1f))
            }
            fix.officialDirection?.takeIf{it.isNotBlank()}?.let{Spacer(Modifier.height(10.dp));Text("移動方向：$it",color=Color.White.copy(alpha=.9f),fontSize=15.sp)}
        } else if(!loading&&status.isNotBlank()) {
            Spacer(Modifier.height(10.dp));Text(status,color=Color.White.copy(alpha=.85f),fontSize=14.sp)
        }
        if(loading){Spacer(Modifier.height(12.dp));IOSLinearProgressIndicator(modifier=Modifier.fillMaxWidth())}
    }
}
}

@Composable private fun HeroFact(label:String,value:String,modifier:Modifier) {
    Column(modifier.clip(RoundedCornerShape(16.dp)).background(Color.White.copy(alpha=.14f)).padding(horizontal=10.dp,vertical=9.dp)) {
        Text(value,color=Color.White,fontSize=17.sp,fontWeight=androidx.compose.ui.text.font.FontWeight.Bold,maxLines=1)
        Text(label,color=Color.White.copy(alpha=.78f),fontSize=14.sp,maxLines=1)
    }
}

@Composable private fun StormTimelineCard(storm:StormTimeline,onOpen:()->Unit) {
    val p=MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().iosJellyPress().clip(RoundedCornerShape(22.dp)).background(p.surface)
        .border(.75.dp,p.outlineVariant.copy(alpha=.6f),RoundedCornerShape(22.dp)).clickable(onClick=onOpen).padding(16.dp),verticalAlignment=Alignment.CenterVertically) {
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(13.dp)).background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(Color(0xFF0A84FF),Color(0xFF64D2FF)))),
            contentAlignment=Alignment.Center){Icon(Icons.Rounded.Timeline,null,tint=Color.White,modifier=Modifier.size(22.dp))}
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text("${storm.name} · 預報時間軸",color=p.onSurface,fontSize=17.sp,fontWeight=androidx.compose.ui.text.font.FontWeight.SemiBold)
            Text("拖曳時間看中心位置、風速與暴風圈",color=p.onSurfaceVariant,fontSize=14.sp)
        }
        Icon(Icons.Rounded.ChevronRight,null,tint=p.onSurfaceVariant)
    }
}

@Composable private fun StormWarningCard(title:String,summary:String,onOpen:()->Unit) {
    val p=MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().iosJellyPress().clip(RoundedCornerShape(22.dp)).background(p.surface)
        .border(1.dp,Color(0xFFFF453A).copy(alpha=.55f),RoundedCornerShape(22.dp)).clickable(onClick=onOpen).padding(16.dp),verticalAlignment=Alignment.CenterVertically) {
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(13.dp)).background(Color(0xFFFF453A)),contentAlignment=Alignment.Center) {
            Icon(Icons.Rounded.Warning,null,tint=Color.White,modifier=Modifier.size(22.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title,color=p.onSurface,fontSize=17.sp,fontWeight=androidx.compose.ui.text.font.FontWeight.SemiBold)
            if(summary.isNotBlank())Text(summary,color=p.onSurfaceVariant,fontSize=14.sp,maxLines=2)
        }
        Icon(Icons.Rounded.ChevronRight,null,tint=p.onSurfaceVariant)
    }
}

/** A probability place: its value on a colour from calm green to red. */
@Composable private fun ProbabilityTile(name:String,value:String?,modifier:Modifier) {
    val p=MaterialTheme.colorScheme
    val number=value?.filter{it.isDigit()}?.toIntOrNull()
    val tint=when{number==null->p.onSurfaceVariant;number>=70->Color(0xFFFF453A);number>=40->Color(0xFFFF9F0A);number>=10->Color(0xFFFFCC00);else->Color(0xFF34C759)}
    Column(modifier.clip(RoundedCornerShape(18.dp)).background(tint.copy(alpha=.12f)).padding(12.dp)) {
        Text(name,color=p.onSurfaceVariant,fontSize=14.sp,maxLines=2)
        Text(value?:"未提供",color=if(number==null)p.onSurface else tint,fontSize=26.sp,fontWeight=androidx.compose.ui.text.font.FontWeight.SemiBold)
        Spacer(Modifier.height(6.dp))
        Box(Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(99.dp)).background(p.onSurface.copy(alpha=.08f))) {
            Box(Modifier.fillMaxWidth(((number?:0)/100f).coerceIn(0f,1f)).fillMaxHeight().clip(RoundedCornerShape(99.dp)).background(tint))
        }
    }
}

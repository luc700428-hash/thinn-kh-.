package io.atmos.weather.radar

import io.atmos.weather.ui.brandColor

import android.app.ActivityManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.*
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import io.atmos.weather.ui.*
import io.atmos.weather.ui.AppText as Text
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.*

private class RadarSceneMemory(var scene:RadarScene?=null)

@Composable fun NativeRadarViewer(latitude:Double,longitude:Double,onClose:()->Unit,modeSwitch:@Composable ()->Unit={}) {
    // r132: the radar page always runs at the display's highest refresh rate (120/144/165 Hz…).
    io.atmos.weather.ui.HighRateMotion(always=true)
    val uri=LocalUriHandler.current
    val context=LocalContext.current.applicationContext;val density=LocalDensity.current.density
    val palette=MaterialTheme.colorScheme
    // The map pages share one dark design (as 衛星雲圖), whatever the app theme.
    val dark=true
    AppSystemBars(dark)
    val lifecycle=LocalLifecycleOwner.current
    val cameraState=remember(latitude,longitude){mutableStateOf(RadarCamera(latitude,longitude,6.5).normalized())}
    var camera by cameraState
    var size by remember{mutableStateOf(IntSize.Zero)}
    var cwa by remember(latitude,longitude){mutableStateOf(CwaHighDefinitionRadar.covers(latitude,longitude))}
    val radarMaxZoom=if(cwa)CwaHighDefinitionRadar.MAX_ZOOM else RadarTilePolicy.RADAR_MAX_ZOOM
    var frames by remember{mutableStateOf<List<RadarFrame>>(emptyList())}
    var position by remember{mutableFloatStateOf(0f)}
    var playing by remember{mutableStateOf(false)}
    var attempt by remember{mutableIntStateOf(0)};var status by remember{mutableStateOf("正在取得雷達時間軸…")}
    var opacity by remember(cwa){mutableFloatStateOf(if(cwa)1f else .75f)}
    val reduce=rememberAppleReduceMotion()
    LaunchedEffect(reduce){if(reduce)playing=false}
    val maxSources=remember(context){
        val manager=context.getSystemService(ActivityManager::class.java)
        val memory=ActivityManager.MemoryInfo().also{manager?.getMemoryInfo(it)}
        RadarPlayback.sourceBudget(memory.totalMem,manager?.isLowRamDevice==true)
    }
    // r133: times whose pictures the provider no longer has (404), kept out of the time line.
    val gone=remember{java.util.Collections.synchronizedSet(mutableSetOf<String>())}
    LaunchedEffect(attempt,cwa) {
        try {
            val old=frames.getOrNull(RadarPlayback.sample(position,frames.size).lower)
            val wasLatest=frames.isEmpty()||position>=frames.lastIndex-.01f
            val timeline=if(cwa)CwaHighDefinitionRadar.timeline(attempt>0) else RadarRepository.timeline(attempt>0)
            frames=timeline.frames.filterNot{it.path in gone}.ifEmpty{timeline.frames}
            position=if(wasLatest)frames.lastIndex.toFloat() else frames.indices.minByOrNull{abs(frames[it].time-(old?.time?:frames.last().time))}?.toFloat()?:0f
            status=if(timeline.cached)"目前顯示快取圖層" else if(cwa)"中央氣象署 · 臺灣高解析回波 · 近 2 小時" else "歷史回波實況 · 近 2 小時"
        } catch(cancel:CancellationException){throw cancel}
          catch(_:Exception){status="雷達服務暫時無法連線，可保留地圖操作並重試"}
    }
    LaunchedEffect(lifecycle) {lifecycle.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
        while(isActive){delay(300000);attempt++}
    }}
    val baseTiles by remember(cameraState,size,density){derivedStateOf{RadarProjection.tiles(camera,size.width.toFloat(),size.height.toFloat(),density,RadarTilePolicy.BASE_MAX_ZOOM)}}
    val radarTiles by remember(cameraState,size,density,maxSources,radarMaxZoom){derivedStateOf{RadarPlayback.tiles(camera,size.width.toFloat(),size.height.toFloat(),density,maxSources,radarMaxZoom)}}
    val pastNativeLimit by remember(cameraState,radarMaxZoom){derivedStateOf{camera.zoom>radarMaxZoom}}
    var base by remember{mutableStateOf<Map<RadarTile,ImageBitmap>>(emptyMap())}
    val buffered=remember(cwa){mutableStateMapOf<String,Map<RadarTile,ImageBitmap>>()}
    val motions=remember(cwa){mutableStateMapOf<Pair<String,String>,RadarFlowPair>()}
    var bufferedViewport by remember{mutableStateOf<List<RadarTile>>(emptyList())}
    var baseFetching by remember{mutableStateOf(false)};var radarFetching by remember{mutableStateOf(false)}
    var baseFailure by remember{mutableStateOf(false)};var radarFailure by remember{mutableStateOf(false)}
    var motionPending by remember{mutableIntStateOf(0)}
    // r127: every picture for this view has been tried once (playback waits for this, not for a
    // retry of one picture that failed).
    var fullPass by remember(cwa){mutableStateOf(false)}
    // r130: how many full passes ended with pictures still missing. Playback waits for every
    // picture; only after three passes (about ten seconds of retries) does it play without the
    // ones that will not load.
    var failedRounds by remember(cwa){mutableIntStateOf(0)}
    var tileRetry by remember{mutableIntStateOf(0)}
    // Asks the loader to try again for a time the user moved to that is not loaded yet (or failed).
    var seekRetry by remember{mutableIntStateOf(0)}
    // A coarse map of the whole view, kept while zooming: there is always a map underneath, and a
    // zoom never shows an empty dark screen while the sharp tiles arrive.
    var overview by remember{mutableStateOf<Map<RadarTile,ImageBitmap>>(emptyMap())}
    val overviewTiles by remember(cameraState,size,density){derivedStateOf{
        RadarProjection.tiles(camera,size.width.toFloat(),size.height.toFloat(),density,(camera.zoom.toInt()-1).coerceIn(2,RadarTilePolicy.BASE_MAX_ZOOM))}}
    LaunchedEffect(overviewTiles) {
        supervisorScope {overviewTiles.filter{it !in overview}.map{tile->launch {
            RadarRepository.image(context,null,tile)?.asImageBitmap()?.let{image->overview=(overview+(tile to image)).entries.toList().takeLast(64).associate{it.key to it.value}}
        }}.joinAll()}
    }
    LaunchedEffect(baseTiles,tileRetry) {
        baseFetching=true
        try {
            // Wait for the pinch to settle instead of fetching every in-between zoom level.
            delay(220)
            supervisorScope {baseTiles.map {tile->launch {
                RadarRepository.image(context,null,tile)?.asImageBitmap()?.let {image->base=RadarTileWindow.merge(base,tile,image)}
            }}.joinAll()}
            baseFailure=baseTiles.any{it !in base}
            if(!baseFailure)base=base.filterKeys{it in baseTiles}
        } finally{baseFetching=false}
    }
    // The viewport the echoes are loaded for settles 250 ms after a pinch or pan ends, so a
    // gesture does not restart the downloads on every frame.
    var settledTiles by remember{mutableStateOf<List<RadarTile>>(emptyList())}
    LaunchedEffect(Unit) {
        snapshotFlow{radarTiles}.collectLatest{tiles->if(settledTiles.isNotEmpty())delay(250);settledTiles=tiles}
    }
    fun complete(path:String)=buffered[path]?.keys?.containsAll(settledTiles)==true
    // Cursor changes NEVER launch tile requests. Each observation keeps the tiles it already has:
    // after a zoom or pan only the missing ones are fetched (it used to drop all of them and start
    // over, so playback never became ready again), and the old ones stay on screen meanwhile.
    LaunchedEffect(settledTiles,frames,tileRetry,seekRetry,lifecycle,reduce) {
        val want=settledTiles
        if(want.isEmpty()||frames.isEmpty())return@LaunchedEffect
        if(bufferedViewport!=want){motions.clear();bufferedViewport=want;fullPass=false;failedRounds=0}
        val paths=frames.map{it.path}.toSet()
        buffered.keys.toList().filter{it !in paths}.forEach{buffered.remove(it)}
        motions.keys.toList().filter{it.first !in paths||it.second !in paths}.forEach{motions.remove(it)}
        lifecycle.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            radarFetching=true;radarFailure=false
            val attempted=mutableSetOf<String>();val flowAttempted=motions.keys.toMutableSet()
            // r131: two pairs of pictures are worked out side by side (each on its own core).
            val flowGate=Semaphore(2)
            try {supervisorScope {
                fun prepareMotion() {
                    if(reduce)return
                    // r132: the step from the last picture back to the first (the loop restart) is
                    // computed too, so the rain glides back instead of the two being faded together.
                    val wrapPair=if(frames.size>2)listOf(frames.last() to frames.first()) else emptyList()
                    (frames.zipWithNext()+wrapPair).forEach{(a,b)->
                        val key=a.path to b.path
                        val wraps=b===frames.first()&&a===frames.last()
                        if(complete(a.path)&&complete(b.path)&&(wraps||RadarPlayback.canInterpolate(a,b))&&flowAttempted.add(key)) {
                            val first=buffered[a.path]!!.filterKeys{it in want};val second=buffered[b.path]!!.filterKeys{it in want}
                            motionPending++
                            launch {
                                try {
                                    val motion=flowGate.withPermit {withContext(Dispatchers.Default) {
                                        val job=currentCoroutineContext()[Job]
                                        RadarMotionField.estimate(first,second){job?.ensureActive()}
                                    }}
                                    if(motion!=null)motions[key]=motion
                                } finally{motionPending--}
                            }
                        }
                    }
                }
                prepareMotion()
                // r146: every time still missing is asked for at once (the one on screen first). Until
                // r145 they went three at a time and each group waited for its slowest picture, cut
                // into tiles, before the next group could start. Now the downloads run side by side
                // (three at once, in the order asked) and each picture is cut as soon as it arrives,
                // two at a time so a phone's memory is not filled. Global radar keeps three times at once.
                val cutGate=Semaphore(2);val globalGate=Semaphore(3)
                while(isActive) {
                    val pending=RadarPlayback.loadOrder(frames.size,position).map{frames[it]}
                        .filter{!complete(it.path)}.filter{attempted.add(it.path)}
                    if(pending.isEmpty()){
                        fullPass=true
                        failedRounds=if(frames.all{complete(it.path)})0 else failedRounds+1
                        break
                    }
                    pending.map{next->launch {
                        val missing=want.filter{it !in buffered[next.path].orEmpty()}
                        val images=if(next.path.startsWith("cwa:")) {
                            try{CwaHighDefinitionRadar.fetch(context,next);cutGate.withPermit{CwaHighDefinitionRadar.tiles(context,next,missing)}}
                            catch(cancel:CancellationException){throw cancel}
                            catch(_:java.io.FileNotFoundException){gone+=next.path;emptyMap()}
                            catch(_:Exception){emptyMap()}
                        } else globalGate.withPermit{missing.map{tile->async {tile to RadarRepository.image(context,next,tile)?.asImageBitmap()}}
                            .awaitAll().mapNotNull{(tile,image)->image?.let{tile to it}}.toMap()
                            .also{if(it.size<missing.size&&RadarRepository.isGone(next.path))gone+=next.path}}
                        // r133: tiles that did arrive are kept even when another one of the same time
                        // failed; only the missing ones are fetched again (they used to be thrown
                        // away, so one slow tile made the whole time fail again and again).
                        if(images.isNotEmpty())buffered[next.path]=buffered[next.path].orEmpty().filterKeys{it in want}+images
                        if(images.size<missing.size)radarFailure=true
                        prepareMotion()
                    }}.joinAll()
                    // r133: a time listed by CWA whose picture does not exist (404) is taken off
                    // the time line instead of being waited for.
                    if(gone.isNotEmpty()&&frames.any{it.path in gone}) {
                        val shown=frames.getOrNull(position.roundToInt())
                        val kept=frames.filterNot{it.path in gone}
                        if(kept.size>=2){frames=kept;position=(shown?.let{f->kept.indexOfFirst{it.path==f.path}}?.takeIf{it>=0}?:kept.lastIndex).toFloat()}
                        // The provider's list has moved on: fetch the current one (with the newest time).
                        attempt++
                    }
                    prepareMotion()
                }
            }}finally{radarFetching=false}
        }
    }
    // r124: a picture that failed to load is tried again by itself (it used to stay missing until
    // 重新讀取, and the play button waited for it forever).
    LaunchedEffect(radarFailure,radarFetching) {
        if(radarFailure&&!radarFetching){delay(3_000);seekRetry++}
    }
    val readyCount=frames.count{complete(it.path)}
    // r146: how much of the two hours has arrived (pictures part-way count by their bytes), and why
    // a download failed, so the note moves and says what is wrong instead of staying at 1/13.
    var loadPercent by remember(cwa){mutableIntStateOf(0)}
    var downloadProblem by remember(cwa){mutableStateOf<String?>(null)}
    LaunchedEffect(frames,cwa,readyCount==frames.size) {
        if(!cwa||frames.isEmpty()||readyCount==frames.size){downloadProblem=null;return@LaunchedEffect}
        while(isActive) {
            val parts=frames.sumOf{f->if(complete(f.path))1.0 else .9*CwaHighDefinitionRadar.downloaded(context,f)}
            loadPercent=(parts*100/frames.size).roundToInt().coerceIn(0,99)
            downloadProblem=CwaHighDefinitionRadar.recentProblem()
            delay(400)
        }
    }
    // Ready as soon as every observation covers the view: motion fields smooth the playback when
    // they are done, and until then the frames cross-fade.
    val animationReady=frames.isNotEmpty()&&readyCount==frames.size
    val ready by rememberUpdatedState(animationReady)
    // r114: the time bar and the step buttons go to ANY time, loaded or not. They used to jump back to
    // the nearest loaded picture, so while the older pictures were still loading (or one had failed)
    // the knob would not go back past the newest ones. The picture under the knob is fetched first;
    // until it arrives the map keeps the last picture and the title says it is loading.
    fun seekTo(target:Float) {
        playing=false
        if(frames.isEmpty())return
        val whole=!ready||reduce
        val p=(if(whole)target.roundToInt().toFloat() else target).coerceIn(0f,frames.lastIndex.toFloat())
        position=p
        val wanted=RadarPlayback.sample(p,frames.size).let{listOf(it.lower,it.upper)}.distinct()
        if(wanted.any{!complete(frames[it].path)}&&!radarFetching)seekRetry++
    }
    // r127: playback waits until every picture is loaded, then runs smoothly: each picture flows
    // into the next (motion or cross-fade, see RadarTemporalPainter) and the last fades into the
    // first when the loop starts again. r124 stepped through the pictures that had arrived, one at a
    // time, which looked like a slide show. A picture that still fails after loading is crossed
    // with a fade over the gap, so the play button never waits forever.
    var wrap by remember(cwa){mutableFloatStateOf(0f)}
    val wrapEnds=remember(cwa){IntArray(2)}
    LaunchedEffect(playing,frames,lifecycle,reduce) {
        wrap=0f
        if(playing&&!reduce&&frames.size>1)lifecycle.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            var previous=0L;var endHold=0L
            while(isActive)withFrameNanos {now->
                // While a page travels over it the picture stands still, and goes on from the same moment.
                if(io.atmos.weather.ui.DecorFrames.atRest){previous=0L;return@withFrameNanos}
                val elapsed=if(previous==0L)0 else (now-previous).coerceIn(0,100_000_000L);previous=now
                if(wrap>0f) {
                    wrap+=(elapsed/1_000_000.0/RadarPlayback.WRAP_MILLIS).toFloat()
                    if(wrap>=1f){wrap=0f;position=wrapEnds[1].toFloat()}
                    return@withFrameNanos
                }
                // Everything is fetched at once first; until then the picture holds and the note
                // says 預載回放 n/N.
                // r130: r127 started as soon as every picture had been TRIED once, so with several
                // still missing it played the few that had arrived, jumping across the time bar and
                // cross-fading pictures an hour apart (the grey see-through frames). Now it waits for
                // all of them, and gives up on the missing ones only after three failed passes.
                if(!ready&&failedRounds<3)return@withFrameNanos
                // r131: and until the motion between every pair is worked out, so the first loop
                // already moves the rain instead of fading pictures into each other.
                if(motionPending>0&&failedRounds<3)return@withFrameNanos
                val loaded=if(ready)frames.indices.toList() else frames.indices.filter{complete(frames[it].path)}
                if(loaded.size<2)return@withFrameNanos
                if(position<loaded.first())position=loaded.first().toFloat()
                if(position>=loaded.last()) {
                    endHold+=elapsed
                    if(endHold>=700_000_000L){endHold=0;wrapEnds[0]=loaded.last();wrapEnds[1]=loaded.first();wrap=.0001f}
                } else {position=RadarPlayback.advanceBridged(position,elapsed,frames.size,loaded);endHold=0}
            }
        }
    }
    // The playback position changes every display frame, so it is read only while drawing (and in
    // a few derived values that change rarely): playing never recomposes the page.
    val memory=remember(cwa){RadarSceneMemory()}
    fun sceneAt(p:Float,label:Boolean=false):RadarScene? {
        if(!label&&playing&&wrap>0f) {
            val a=frames.getOrNull(wrapEnds[0]);val b=frames.getOrNull(wrapEnds[1])
            val la=a?.let{buffered[it.path]};val lb=b?.let{buffered[it.path]}
            if(a!=null&&b!=null&&la!=null&&lb!=null)return RadarScene(a,b,wrap.coerceIn(0f,1f),la,lb,motions[a.path to b.path])
        }
        val sample=(if(playing&&!reduce&&!ready)RadarPlayback.bridge(p,frames.indices.filter{complete(frames[it].path)}) else null)
            ?:RadarPlayback.sample(if(reduce)p.roundToInt().toFloat() else p,frames.size)
        val first=frames.getOrNull(sample.lower);val second=frames.getOrNull(sample.upper)
        val lower=first?.let{buffered[it.path]};val upper=second?.let{buffered[it.path]}
        val prepared=if(first!=null&&second!=null&&lower!=null&&upper!=null)
            RadarScene(first,second,sample.fraction,lower,upper,motions[first.path to second.path]) else null
        if(prepared!=null)memory.scene=prepared
        return prepared?:memory.scene
    }
    // r124: the picture you stop on is redrawn from the source at the screen's own sharpness. The
    // pictures kept for playback are few and coarse (memory), so zoomed in they were stretched and
    // looked blurry; when the time bar rests on one picture, its own tiles at full detail replace it.
    val detailWanted by remember(cameraState,size,density,cwa){derivedStateOf{
        if(!cwa)emptyList() else CwaHighDefinitionRadar.detailTiles(camera,size.width.toFloat(),size.height.toFloat(),density)}}
    val stillFrame by remember{derivedStateOf{
        if(playing)null else frames.getOrNull(position.roundToInt())?.takeIf{abs(position-position.roundToInt())<.01f}}}
    var detail by remember(cwa){mutableStateOf<Pair<String,Map<RadarTile,ImageBitmap>>?>(null)}
    LaunchedEffect(stillFrame,detailWanted,tileRetry) {
        val frame=stillFrame?:return@LaunchedEffect
        val want=detailWanted
        if(want.isEmpty())return@LaunchedEffect
        delay(250)
        val have=detail?.takeIf{it.first==frame.path}?.second.orEmpty().filterKeys{it in want}
        val missing=want.filter{it !in have}
        if(missing.isEmpty()){detail=frame.path to have;return@LaunchedEffect}
        val images=try{CwaHighDefinitionRadar.detail(context,frame,missing)}
            catch(cancel:CancellationException){throw cancel}catch(_:Exception){emptyMap()}
        detail=frame.path to (have+images)
    }
    val sharp by remember{derivedStateOf{
        val frame=stillFrame;val d=detail;val want=detailWanted
        if(frame==null||d==null||d.first!=frame.path||want.isEmpty()||!d.second.keys.containsAll(want))null else d.second.filterKeys{it in want}}}
    val painter=remember{RadarTemporalPainter()}
    val fetching=baseFetching||radarFetching
    val tileFailure=baseFailure||radarFailure
    // Same design as 衛星雲圖 (io.atmos.weather.ui.MapChrome): full-bleed map, floating bar, equal pills,
    // equal round buttons, the timeline card and a layers sheet.
    var sheet by remember{mutableStateOf(false)}
    val timeFormat=remember{DateTimeFormatter.ofPattern("MM/dd HH:mm").withZone(ZoneId.of("Asia/Taipei"))}
    val timeText by remember(reduce){derivedStateOf{
        val chosen=frames.getOrNull(position.roundToInt())
        if(!playing&&chosen!=null&&chosen.path !in buffered)"觀測 "+timeFormat.format(Instant.ofEpochSecond(chosen.time))+" · 載入中"
        else sceneAt(position,label=true)?.let{"觀測 "+timeFormat.format(Instant.ofEpochSecond(it.first.time+((it.second.time-it.first.time)*it.fraction).roundToLong()))}?:status
    }}
    val atLatest by remember{derivedStateOf{frames.isNotEmpty()&&position>=frames.lastIndex}}
    val outsideCwa by remember{derivedStateOf{cwa&&!CwaHighDefinitionRadar.covers(camera.latitude,camera.longitude)}}
    Box(Modifier.fillMaxSize().background(if(dark)RadarMapStyle.darkBackground else RadarMapStyle.lightBackground)) {
        Box(Modifier.fillMaxSize().onSizeChanged{size=it}) {
            Canvas(Modifier.fillMaxSize().pointerInput(density,cwa) {
                detectTransformGestures {centroid,pan,zoom,_->
                    val bounded=if(cwa)minOf(zoom,2.0.pow(CwaHighDefinitionRadar.MAX_ZOOM-camera.zoom).toFloat()) else zoom
                    camera=camera.zoomAt(bounded,centroid.x,centroid.y,size.width.toFloat(),size.height.toFloat(),density).pan(pan.x,pan.y,density)
                }
            }) {
                drawRadarLayers(camera,density,overview.filterKeys{o->base.keys.none{it.z==o.z&&it.x==o.x&&it.y==o.y}}+base,emptyMap(),opacity,dark)
                val crisp=sharp
                if(crisp!=null)drawRadarLayers(camera,density,emptyMap(),crisp,opacity,dark,smooth=true)
                else sceneAt(position)?.let{painter.draw(this,camera,density,it,opacity)}
                val world=camera.world(density)
                val dx=((RadarProjection.x(longitude)-RadarProjection.x(camera.longitude)+1.5)%1-.5)*world
                val point=Offset((size.width/2+dx).toFloat(),(size.height/2+(RadarProjection.y(latitude)-RadarProjection.y(camera.latitude))*world).toFloat())
                drawCircle(Color.White,7.dp.toPx(),point)
                drawCircle(io.atmos.weather.ui.MapChrome.Blue,5.dp.toPx(),point)
            }
            MapHaze()
        }
        io.atmos.weather.ui.MapTopArea {
            io.atmos.weather.ui.MapTopBar("降雨雷達",timeText,false,onClose) {
                io.atmos.weather.ui.MapRoundButton(Icons.Rounded.Layers,"圖層",{sheet=!sheet},active=sheet)
            }
            modeSwitch()
            io.atmos.weather.ui.MapPills(listOf("臺灣高解析","全球雷達"),if(cwa)0 else 1,{index->
                val next=index==0
                if(next!=cwa) {
                    playing=false;frames=emptyList();position=0f;cwa=next;status="正在取得雷達時間軸…"
                    if(next && !CwaHighDefinitionRadar.covers(camera.latitude,camera.longitude))camera=RadarCamera()
                    else if(next)camera=camera.copy(zoom=camera.zoom.coerceAtMost(CwaHighDefinitionRadar.MAX_ZOOM.toDouble()))
                }
            })
            val note=when {
                // r146: nothing beyond the first picture could be downloaded: say why, and that
                // 全球雷達 works meanwhile, instead of waiting without a word.
                // Built from pieces the translation tables split on (「：」「，」「 · 」), so every
                // language shows the reason too.
                cwa&&!animationReady&&failedRounds>=1&&readyCount<2->"氣象署雷達圖下載失敗：${downloadProblem?:"網路不穩"}，持續重試中，可先切到全球雷達"
                !animationReady&&failedRounds<3&&(radarFetching||playing)->(if(playing)"載入全部後開始播放 " else "預載回放 ")+"$readyCount/${frames.size}"+
                    (if(cwa)" · $loadPercent%"+(downloadProblem?.let{" · $it，重試中"}?:"") else "")
                playing&&motionPending>0->"正在計算雨區移動…"
                !animationReady&&playing->"部分時段無法載入，播放時略過"
                baseFetching->"載入底圖…"
                tileFailure&&!fetching->"部分時段未載入，拖到該時段會再試一次"
                outsideCwa->"超出臺灣範圍，可切換全球雷達"
                pastNativeLimit->"已達最高解析度"
                else->null
            }
            androidx.compose.animation.AnimatedVisibility(note!=null){io.atmos.weather.ui.MapNote(note.orEmpty())}
        }
        Column(Modifier.align(Alignment.CenterEnd).padding(end=12.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
            io.atmos.weather.ui.AppleZoom({camera=camera.copy(zoom=(camera.zoom+.5).coerceAtMost(if(cwa)CwaHighDefinitionRadar.MAX_ZOOM.toDouble() else RadarTilePolicy.CAMERA_MAX_ZOOM))},{camera=camera.copy(zoom=(camera.zoom-.5).coerceAtLeast(2.0))},
                wide=io.atmos.weather.ui.MapChrome.ButtonSize,fill=io.atmos.weather.ui.MapChrome.Glass,ink=Color.White)
            io.atmos.weather.ui.MapRoundButton(Icons.Rounded.MyLocation,"回到選擇地點",{camera=if(cwa&&!CwaHighDefinitionRadar.covers(latitude,longitude))RadarCamera() else RadarCamera(latitude,longitude,6.5).normalized()})
        }
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(bottom=io.atmos.weather.ui.workspaceBottomPadding(0.dp)).padding(horizontal=12.dp,vertical=10.dp),horizontalAlignment=Alignment.CenterHorizontally) {
            io.atmos.weather.ui.MapTimelineCard(playing,frames.size>1&&!reduce,{if(!playing&&position>=frames.lastIndex)position=0f;playing=!playing},
                timeline={m->io.atmos.weather.ui.MapTimeline(position,frames.size,frames.size,{seekTo(it)},m,snap=false,enabled=frames.size>1)}) {
                io.atmos.weather.ui.MapChip("前一張",false,Modifier.weight(1f),enabled=frames.size>1){seekTo(RadarPlayback.step(position,-1,frames.indices.toList()))}
                io.atmos.weather.ui.MapChip("最新",atLatest,Modifier.weight(1f),enabled=frames.isNotEmpty()){seekTo(frames.lastIndex.toFloat())}
                io.atmos.weather.ui.MapChip("後一張",false,Modifier.weight(1f),enabled=frames.size>1){seekTo(RadarPlayback.step(position,1,frames.indices.toList()))}
                io.atmos.weather.ui.MapChip("重新讀取",false,Modifier.weight(1f)){attempt++;tileRetry++}
            }
        }
        MapSheet(sheet,"圖層",{sheet=false}) {
            Text(status,color=Color.White.copy(alpha=.65f),fontSize=14.sp)
            Spacer(Modifier.height(10.dp))
            Text("回波透明度 ${(opacity*100).roundToInt()}%",color=Color.White,fontSize=15.sp)
            GlassSlider(opacity,{opacity=it},Modifier.fillMaxWidth(),valueRange=.2f..1f)
            Spacer(Modifier.height(6.dp))
            Text((if(cwa)"" else "RainViewer · ")+"© OpenStreetMap contributors",color=Color.White.copy(alpha=.5f),fontSize=14.sp,modifier=Modifier.clickable{uri.openUri("https://www.openstreetmap.org/copyright")}.padding(vertical=4.dp))
        }
    }
}

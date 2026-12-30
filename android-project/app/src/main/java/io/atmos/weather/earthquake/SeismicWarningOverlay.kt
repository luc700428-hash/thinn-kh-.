package io.atmos.weather.earthquake

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import io.atmos.weather.ui.iosJellyPress
import io.atmos.weather.ui.appleFace
import androidx.compose.ui.graphics.graphicsLayer
import io.atmos.weather.ui.GlassIconButton
import io.atmos.weather.ui.iosHeartbeat
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import io.atmos.weather.ui.AppText as Text
import io.atmos.weather.ui.GlassButton as Button
import io.atmos.weather.ui.GlassTextButton as TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.atmos.weather.ui.ThinnDialog as Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.draw.drawBehind

/** The warning page. What the source says comes first; what is worked out on the phone is called so.
 * Countdown, rings and the wave on its way all ask [TaiwanWaves] and start from the same moment, on the
 * corrected clock ([SeismicClock]). Nothing is shown that is not known: a dash stands for it.
 */
@Composable
fun SeismicWarningOverlay(incident:EewIncident,replay:Boolean,userCounty:String?,onClose:()->Unit,
    simulation:Boolean=false) {
    val context=LocalContext.current
    val palette=MaterialTheme.colorScheme
    val historical=simulation && ChiChi921.isScenario(incident)
    // A location that arrives after the first report must update this same warning.
    val place by produceState(SeismicUserLocation.current(context),context,incident.id) {
        while(true){value=SeismicUserLocation.current(context);delay(1000)}
    }
    val estimate=remember(historical,place){if(historical)ChiChi921.estimate(place) else null}
    val reduce=context.getSharedPreferences("thinn_settings",0).getBoolean("reduce_motion",false)
    val accent=if(replay || simulation)palette.tertiary else palette.error
    var entered by remember {mutableStateOf(false)}
    LaunchedEffect(Unit) {entered=true}
    val reveal by androidx.compose.animation.core.animateFloatAsState(if(entered)1f else .96f,
        androidx.compose.animation.core.tween(if(reduce)0 else 180,easing=io.atmos.weather.ui.AppleMotion.snap),label="速報光學入場")
    val abroad=incident.localGrade!=null
    val county=if(abroad)"目前位置" else (place?.name?:userCounty).orEmpty().replace('台','臺')
    // Source county values, or (when the source sent none) the labelled local estimate.
    val measuredNow by ShakingLive.found.collectAsState()
    val countyView=remember(incident,measuredNow) { SeismicCountyEstimate.view(incident) }
    LaunchedEffect(Unit){SeismicClock.keep()}
    LaunchedEffect(incident.id){SeismicUserLocation.ask(context)}
    val allCounties=remember(countyView) { SeismicWarningCounties.allFromProvider(countyView.values) }
    val eventKey="${incident.id}:${incident.serial}:$replay:$simulation"
    val frameNow=io.atmos.weather.ui.rememberDisplayWallClock(!reduce)
    // A true incident plays a bounded looping alert tone and one descriptive spoken warning.
    // Historical replay never uses the live alarm tone.
    DisposableEffect(context,eventKey) {
        if(!replay && !simulation) SeismicContinuousWarning.start(context,incident)
        onDispose {
            // Keep the bounded tone across a handoff from MainActivity to the lock-screen page.
            // Explicit dismissal/cancellation stops it in SeismicAlertDelivery.
            if(!replay && !simulation && SeismicAlertDelivery.active.value==null) SeismicContinuousWarning.stop()
        }
    }
    DisposableEffect(context,eventKey,simulation) {
        if(simulation) SeismicSound.practiceLoop(context)
        onDispose { if(simulation) SeismicSound.stop() }
    }
    DisposableEffect(context,eventKey,simulation) {
        val trainingVoice=if(simulation) SeismicTrainingVoice(context,incident,SeismicUserLocation.current(context)) else null
        onDispose { trainingVoice?.stop() }
    }
    LaunchedEffect(eventKey) {
        if(!replay && !simulation && SeismicSpeech.enabled(context,"eew_voice_enabled") && SeismicAlertNotifier.mayAnnounce(context,incident)) {
            io.atmos.weather.voice.NaturalVoiceHub.interruptForEarthquake()
            SeismicSpeech.speakWarning(context,incident,SeismicUserLocation.current(context))
        }
    }
    val lifecycle=androidx.lifecycle.compose.LocalLifecycleOwner.current
    val close by rememberUpdatedState(onClose)
    val incoming by SeismicAlertDelivery.active.collectAsState()
    LaunchedEffect(incoming?.key,incoming?.incident?.serial,replay,simulation){
        // A real accepted incident takes precedence over a private drill/replay voice and tone.
        if((replay||simulation)&&incoming!=null)close()
    }
    DisposableEffect(lifecycle,simulation) {
        val observer=androidx.lifecycle.LifecycleEventObserver { _,event ->
            if(simulation && event==androidx.lifecycle.Lifecycle.Event.ON_STOP)close()
        }
        lifecycle.lifecycle.addObserver(observer)
        onDispose {lifecycle.lifecycle.removeObserver(observer)}
    }
    LaunchedEffect(eventKey) {if(simulation){delay(120_000);close()}}
    var now by remember(eventKey){mutableLongStateOf(SeismicClock.now())}
    LaunchedEffect(eventKey){while(true){delay(1000);now=SeismicClock.now()}}
    // What was once worked out for this earthquake stays on the page, also when it has been open for minutes.
    val told0=remember(incident.id){arrayOfNulls<LocalEewPrediction>(1)}
    val prediction=remember(incident,place,measuredNow,now/1000){SeismicLocalPrediction.resolve(incident,place,now).let{p->
        val before=told0[0];if(p.arrivalAtMs!=null||before==null||incident.cancelled||place==null){told0[0]=p;p} else p.copy(intensity=p.intensity?:before.intensity,intensityOrigin=p.intensityOrigin?:before.intensityOrigin,arrivalAtMs=before.arrivalAtMs,arrivalOrigin=before.arrivalOrigin,arrivalReason=before.arrivalReason)}}
    val local=if(historical)estimate?.intensity else prediction.intensity
    val started=remember(incident.id){SeismicClock.now()}
    // Explicit arrivalAtMsByCounty takes precedence inside the resolver. New reports do
    // not reset a locally calculated arrival: it is anchored to the earthquake origin.
    val arrival=if(historical)estimate?.let{started+(it.arrivalSeconds*1000).toLong()} else prediction.arrivalAtMs
    val intensityReason=if(historical)if(estimate==null)"請選擇所在地" else "本機模型估算 · 僅供演練" else prediction.intensityReason
    val arrivalReason=if(historical)"本機模型估算 · 僅供演練" else prediction.arrivalReason
    val title=if(historical)"臺灣 921 大地震演練" else if(simulation)"地震演練" else if(replay)"歷史地震演練" else "緊急地震速報"
    val notice=if(historical)"1999/09/21 歷史情境 · 非即時警報" else if(simulation)"虛構情境 · 並非真實速報" else if(replay)"過去事件回放 · 非即時警報" else "${incident.source} · 第 ${incident.serial} 報"
    // Said plainly whose number it is: the source's own, or worked out on the phone.
    val told=if(historical||prediction.intensityOrigin==PredictionOrigin.LOCAL_MODEL)"推算震度" else "預估震度"
    val localGrade=local?.replace("以上","")?.removeSuffix("級")?.trim()?.takeIf{it.isNotBlank()&&it!="—"}
    val rank=localGrade?.let{maxOf(CwaEarthquakeParser.intensityRank(it),it.firstOrNull()?.digitToIntOrNull()?:0)}?:-1
    val shaking=when{rank>=5->"劇烈搖晃";rank==4->"強烈搖晃";rank==3->"明顯搖晃";rank in 1..2->"輕微搖晃";rank==0->"幾乎沒感覺";else->""}
    val arrived=arrival!=null&&arrival<=now
    val left=arrival?.let{kotlin.math.ceil((it-now)/1000.0).toInt().coerceAtLeast(0)}
    // The source's maximum, or the highest of the calculated counties, which is then called calculated.
    val sourceMaximum=if(historical)"7" else incident.maximumIntensity
    val maximum=sourceMaximum?:countyView.values.values.maxByOrNull{SeismicAlertThreshold.grades.indexOf(it)}
    val maximumLabel=if(historical)"歷史最大" else if(sourceMaximum!=null||!countyView.estimated)"最大震度" else "推算最大"
    val issued=java.time.Instant.ofEpochMilli(incident.issuedAtMs)
        .atZone(java.time.ZoneId.of("Asia/Taipei")).format(java.time.format.DateTimeFormatter.ofPattern("HH:mm:ss"))
    // When the ground broke, on the clock the page draws by: rings, wave and countdown all start from it.
    val origin=if(historical)started else incident.originAtMs?.takeIf{incident.depthKm!=null}
    val away=place?.let{p->val la=incident.latitude;val lo=incident.longitude;if(la==null||lo==null)null else SeismicWavePhysics.epicentralKm(la,lo,p.lat,p.lon)}
    val depth=incident.depthKm?:10.0
    val taiwan=TaiwanWaves.near(incident.latitude,incident.longitude)
    /** How far of its way to the person a wave has come. */
    fun come(at:Long,s:Boolean):Float{if(arrival!=null&&at>=arrival)return 1f;val km=away?:return 0f;val o=origin?:return 0f;return if(km<1.0)1f else (TaiwanWaves.reach((at-o)/1000.0,depth,s,taiwan)/km).toFloat().coerceIn(0f,1f)}
    // Said to have arrived, by the source or by the countdown, it is here: the wave does not tell another story.
    val remaining=if(arrived)0.0 else if(away==null||origin==null)null else (away-TaiwanWaves.reach((now-origin)/1000.0,depth,true,taiwan)).coerceAtLeast(0.0)
    val dark=palette.background.luminance()<.5f
    val ink=if(dark)Color.White else Color(0xFF16232E);val soft=ink.copy(alpha=if(dark).68f else .70f)
    val gradeInk=ShakingInk.grade(localGrade,dark=false).let{if(localGrade==null)Color(0xFF6B7480) else ShakingInk.grade(localGrade,dark=true)}
    val stages=remember(eventKey){List(4){androidx.compose.animation.core.Animatable(if(reduce)1f else 0f)}}
    LaunchedEffect(eventKey){
        if(!reduce)stages.forEachIndexed{i,a->launch{delay(70L*i);a.animateTo(1f,androidx.compose.animation.core.spring(.82f,300f))}}
    }
    fun Modifier.stage(i:Int)=graphicsLayer{val v=stages[i].value;alpha=v.coerceIn(0f,1f);translationY=(1f-v)*22.dp.toPx()}
    Dialog(onDismissRequest=onClose,properties=DialogProperties(dismissOnClickOutside=false,usePlatformDefaultWidth=false,decorFitsSystemWindows=false),adaptiveContentWidth=null){
        io.atmos.weather.ui.AdaptiveWindowProvider(Modifier.background(if(dark)Color.Black else Color(0xFFF4F8FB))){
        BoxWithConstraints(Modifier.fillMaxSize().drawBehind{
            // The colour of the shaking that is coming lies over the top of the page, brightest behind its number.
            drawRect(androidx.compose.ui.graphics.Brush.verticalGradient(if(dark)listOf(Color.Black,Color.Black) else listOf(Color(0xFFFBFCFE),Color(0xFFE6EFF6))))
            val glow=stages[0].value.coerceIn(0f,1f);val high=size.minDimension.coerceAtMost(size.height)*.86f
            drawRect(androidx.compose.ui.graphics.Brush.verticalGradient(0f to gradeInk.copy(alpha=(if(dark).17f else .30f)*glow),1f to Color.Transparent,endY=high))
            drawRect(androidx.compose.ui.graphics.Brush.radialGradient(0f to gradeInk.copy(alpha=(if(dark).26f else .34f)*glow),.55f to gradeInk.copy(alpha=(if(dark).09f else .12f)*glow),1f to Color.Transparent,
                center=androidx.compose.ui.geometry.Offset(minOf(size.width*.84f,330.dp.toPx()),170.dp.toPx()),radius=320.dp.toPx()))
        }.statusBarsPadding().navigationBarsPadding()){
            val wide=maxWidth;val tall=maxHeight;val scale=LocalDensity.current.fontScale
            val sideBySide=wide>tall*1.15f||wide>=840.dp&&wide>tall*.95f
            val short=tall<(if(sideBySide)430 else 700).dp||scale>1.25f&&tall<(if(sideBySide)560 else 860).dp
            val tiny=tall<(if(sideBySide)350 else 600).dp||scale>=1.4f&&tall<(if(sideBySide)480 else 800).dp
            val gap=if(tiny&&sideBySide)4.dp else if(short)8.dp else 14.dp;val side=16.dp
            val sheet=Modifier.fillMaxWidth().warningGlass(dark,24.dp)
            val header:@Composable ()->Unit={
                Row(Modifier.fillMaxWidth().padding(start=8.dp,top=if(short)4.dp else 8.dp),verticalAlignment=Alignment.CenterVertically){
                    val mark=if(replay||simulation)palette.tertiary else Color(0xFFFF4B4B)
                    Box(Modifier.size(17.dp).drawBehind{val b=if(reduce||replay||simulation).6f else .5f+.5f*kotlin.math.sin((frameNow.value%1300L)/1300f*6.2832f);drawCircle(mark.copy(alpha=.14f+.16f*b),size.minDimension/2);drawCircle(mark,4.6.dp.toPx())})
                    Column(Modifier.weight(1f).padding(start=10.dp,end=10.dp)){
                        Text(title,fontSize=18.sp,lineHeight=24.sp,fontWeight=FontWeight.SemiBold,color=ink,modifier=Modifier.fillMaxWidth())
                        Text(if(historical)notice else "$notice · $issued",fontSize=14.sp,lineHeight=19.sp,color=if(simulation||replay)(if(dark)Color(0xFFFFC46B) else Color(0xFF9A4D00)) else soft,modifier=Modifier.fillMaxWidth())
                    }
                    GlassIconButton(onClick=onClose){Icon(Icons.Rounded.Close,io.atmos.weather.ui.trd("關閉速報"),tint=ink)}
                }
            }
            val hero:@Composable ()->Unit={
                Row(Modifier.fillMaxWidth().stage(1).testTag("seismic-leading-pane"),horizontalArrangement=Arrangement.spacedBy(10.dp),verticalAlignment=Alignment.CenterVertically){
                    Column(Modifier.weight(1f).padding(start=8.dp).semantics{contentDescription=io.atmos.weather.ui.trd("大搖晃還有")+" "+(left?.let{if(arrived)io.atmos.weather.ui.trd("已抵達") else "$it s"}?:"—")+"；"+io.atmos.weather.ui.trd(arrivalReason)},verticalArrangement=Arrangement.Center){
                        Text(if(arrived)"大搖晃" else if(left==null)"大搖晃抵達時間" else "大搖晃還有",fontSize=if(tiny)15.sp else 17.sp,lineHeight=if(tiny)20.sp else 24.sp,fontWeight=FontWeight.Medium,color=ink,modifier=Modifier.fillMaxWidth())
                        BoxWithConstraints(Modifier.fillMaxWidth()){
                            val word=if(arrived)io.atmos.weather.ui.trd("已抵達") else left?.toString()?:"—"
                            val most=if(left==null)40f else if(tiny)52f else if(arrived)(if(short)52f else 58f) else if(short)78f else if(wide>=840.dp)150f else 118f;val signs=word.sumOf{if(it.code<128).60 else 1.02}.toFloat().coerceAtLeast(.6f)
                            val unit=if(left!=null&&!arrived)46f else 0f
                            val big=minOf(most/scale,(maxWidth.value-unit)/(signs*scale)).coerceIn(20f,most)
                            Row(Modifier.iosHeartbeat(word,strong=arrival!=null&&arrival-now<=10_000),verticalAlignment=Alignment.Bottom){
                                Text(word,color=ink,fontSize=big.sp,lineHeight=(big*1.02f).sp,fontWeight=FontWeight.Medium,letterSpacing=if(word.length>1&&word[0].code<128)(-.045f*big).sp else 0.sp,maxLines=1,softWrap=false,modifier=Modifier.width(IntrinsicSize.Max).testTag("seismic-warning-seconds"),
                                    style=androidx.compose.ui.text.TextStyle(fontFeatureSettings="tnum"))
                                if(left!=null&&!arrived)Text("秒",color=ink,fontSize=if(tiny)17.sp else 24.sp,fontWeight=FontWeight.Medium,modifier=Modifier.padding(start=9.dp,bottom=(big*.13f*scale).dp))
                            }
                        }
                        // Never a bare word or a dash: what it means, and what it was worked out from.
                        val said=when{
                            left==null->if(place==null)null else io.atmos.weather.ui.trd(arrivalReason)
                            arrived->{val since=((now-arrival!!)/1000).coerceAtLeast(0);val passed=io.atmos.weather.widgets.game.say("已經過 {n} 秒","n" to since)
                                if(origin!=null&&arrival-origin<BLIND_MS)io.atmos.weather.ui.trd("震央很近，搖晃比警報更快到")+"\n"+passed else passed}
                            else->null}
                        if(said!=null&&!tiny)Text(said,color=ink,fontSize=15.sp,lineHeight=21.sp,fontWeight=FontWeight.Medium,modifier=Modifier.padding(top=4.dp).fillMaxWidth().testTag("seismic-warning-said"))
                        SeismicUserLocation.age(place)?.takeIf{!tiny&&!historical}?.let{Text(it,color=soft,fontSize=14.sp,lineHeight=20.sp,modifier=Modifier.padding(top=2.dp).fillMaxWidth())}
                        if(place==null)Box(Modifier.padding(top=12.dp)){WarningLocationChoice{SeismicUserLocation.choose(context,it)}}
                    }
                    val on=ShakingInk.on(gradeInk)
                    Column(Modifier.width((if(tiny)104f else 120f).dp*scale.coerceIn(1f,1.35f)).iosHeartbeat(localGrade,strong=true).warningTile(gradeInk,dark).padding(horizontal=8.dp,vertical=if(tiny)5.dp else if(short)8.dp else 12.dp)
                        .semantics(mergeDescendants=false){contentDescription=io.atmos.weather.ui.trd(told)+" "+label(localGrade)+"；"+io.atmos.weather.ui.trd(intensityReason)},horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center){
                        Text(county.ifBlank{"請選擇所在地"},color=on,fontSize=14.sp,lineHeight=18.sp,fontWeight=FontWeight.Medium,textAlign=TextAlign.Center,modifier=Modifier.fillMaxWidth())
                        Text(told,color=on.copy(alpha=.86f),fontSize=14.sp,lineHeight=18.sp,textAlign=TextAlign.Center,modifier=Modifier.fillMaxWidth())
                        val g=label(localGrade);val number=if(tiny)34f else if(short)44f else 58f
                        Row(verticalAlignment=Alignment.Bottom){
                            Text(g.take(1),color=on,fontSize=(number/scale.coerceAtLeast(1f)).sp,lineHeight=(number*1.08f/scale.coerceAtLeast(1f)).sp,fontWeight=FontWeight.SemiBold,maxLines=1,softWrap=false,modifier=Modifier.width(IntrinsicSize.Max).testTag("seismic-warning-grade"))
                            if(localGrade!=null)Text(if(g.length>1)g.drop(1) else if(local?.contains("以上")==true)"級以上" else "級",color=on,fontSize=(if(g.length>1)17f else 19f).div(scale.coerceAtLeast(1f)).coerceAtLeast(14f).sp,fontWeight=FontWeight.SemiBold,modifier=Modifier.padding(start=4.dp,bottom=(number*.13f).dp))
                        }
                        if(shaking.isNotEmpty()&&!tiny)Text(shaking,color=on,fontSize=15.sp,lineHeight=20.sp,fontWeight=FontWeight.SemiBold,textAlign=TextAlign.Center,modifier=Modifier.fillMaxWidth())
                    }
                }
            }
            val wave:@Composable ()->Unit={
                // Only with a known place and moment is there a way to show; nothing is drawn for show.
                if(away!=null&&origin!=null)Column(sheet.stage(2).padding(bottom=if(short)6.dp else 10.dp)){
                    WaveOnItsWay({come(frameNow.value,true)},{come(frameNow.value,false)},dark,reduce,frameNow,Modifier.fillMaxWidth().height(if(short)36.dp else 46.dp))
                    Row(Modifier.fillMaxWidth().padding(horizontal=20.dp),verticalAlignment=Alignment.CenterVertically){
                        if((remaining?:0.0)>0.0){Text("大搖晃離你",color=soft,fontSize=14.sp,lineHeight=20.sp);Text("%.0f km".format(java.util.Locale.ROOT,remaining),color=ink,fontSize=16.sp,lineHeight=20.sp,fontWeight=FontWeight.SemiBold,modifier=Modifier.padding(start=7.dp).weight(1f))}
                        else Text("持續掩護到搖晃停止",color=ink,fontSize=15.sp,lineHeight=20.sp,fontWeight=FontWeight.SemiBold,modifier=Modifier.weight(1f))
                        Text("你",color=soft,fontSize=14.sp,lineHeight=20.sp)
                    }
                }
                val placesLine=remember(incident,now/1000){if(simulation||replay)null else SeismicCare.placesLine(context,incident,now)}
                if(placesLine!=null&&!short)Text(placesLine,fontSize=14.sp,lineHeight=20.sp,fontWeight=FontWeight.SemiBold,color=ink,maxLines=2,modifier=Modifier.fillMaxWidth().padding(horizontal=8.dp).testTag("seismic-warning-places"))
            }
            val facts:@Composable ()->Unit={
                Row(sheet.stage(3).testTag("seismic-warning-facts").height(IntrinsicSize.Min).padding(horizontal=6.dp,vertical=if(tiny)4.dp else if(short)7.dp else 11.dp),verticalAlignment=Alignment.CenterVertically){
                    @Composable fun rule()=Box(Modifier.width(.8.dp).fillMaxHeight().background(ink.copy(alpha=.13f)))
                    WarningFact("規模",SeismicDisplayFormat.magnitude(incident.magnitude).removePrefix("M "),ink,soft,Modifier.weight(1f));rule()
                    WarningFact("深度",SeismicDisplayFormat.depth(incident.depthKm),ink,soft,Modifier.weight(1.1f));rule()
                    WarningFact(maximumLabel,label(maximum),ink,soft,Modifier.weight(1.1f))
                    // The map beside it shows where; there is no room to write it on a low screen with large letters.
                    if(!(sideBySide&&tiny)){rule();WarningFact("震央",shortEpicentre(incident.epicenter),ink,soft,Modifier.weight(1.35f))}
                }
            }
            val abroadRegion=if(!abroad||incident.latitude==null||incident.longitude==null)null
                else if(incident.id.startsWith("jma-"))AbroadEew.Region.JAPAN
                else if(incident.id.startsWith("emsc-")||incident.id.startsWith("metmy-"))AbroadEew.Region.MALAYSIA else null
            val map:@Composable (Modifier)->Unit={modifier->
                if(abroadRegion!=null)AbroadWarningMap(incident,abroadRegion,frameNow,modifier.stage(2).testTag("seismic-inspector-pane"))
                else if(!abroad){val values=if(historical)ChiChi921.historicalCountyMaxima
                        // Calculated for every county: one that is left out has been found to feel nothing. A source that leaves one out says nothing about it.
                        else if(countyView.estimated&&countyView.values.isNotEmpty())SeismicWarningCounties.counties.associateWith{countyView.values[it]?:"0"} else countyView.values
                    Box(modifier.stage(2).testTag("seismic-inspector-pane")){
                        SeismicWarningIsland(incident,values,place,county,origin,dark,reduce,frameNow,islandWords(values,historical,simulation,!historical&&countyView.estimated,countyView.measured),Modifier.fillMaxSize())
                    }}
            }
            val action:@Composable ()->Unit={
                Row(Modifier.fillMaxWidth().padding(top=2.dp,bottom=if(tiny&&sideBySide)4.dp else if(short)8.dp else 14.dp).warningAlarm(if(simulation||replay)Color(0xFF3D6FD8) else Color(0xFFDE3340),dark).heightIn(min=if(short)54.dp else 62.dp).padding(start=24.dp,end=8.dp,top=6.dp,bottom=6.dp),
                    verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
                    Text("趴下 · 掩護 · 穩住",fontSize=18.sp,lineHeight=23.sp,fontWeight=FontWeight.SemiBold,color=Color.White,modifier=Modifier.weight(1f))
                    val tone=if(simulation||replay)Color(0xFF1F4799) else Color(0xFFB0182A)
                    Box(Modifier.heightIn(min=if(short)44.dp else 50.dp).iosJellyPress().appleFace(Color.White,dark=false)
                        .clickable(role=androidx.compose.ui.semantics.Role.Button,onClick=onClose).testTag("seismic-warning-dismiss")
                        .semantics{contentDescription=io.atmos.weather.ui.trd(if(simulation)"結束模擬演練" else if(replay)"結束歷史回放" else "我已採取避難措施")}.padding(horizontal=19.dp,vertical=8.dp),contentAlignment=Alignment.Center){
                        Text(if(simulation||replay)"結束演練" else "我安全了",fontSize=16.sp,lineHeight=21.sp,fontWeight=FontWeight.SemiBold,color=tone,textAlign=TextAlign.Center,modifier=Modifier.width(IntrinsicSize.Max))
                    }
                }
            }
            Box(Modifier.fillMaxSize().graphicsLayer{alpha=reveal;scaleX=reveal;scaleY=reveal}.testTag("seismic-warning-summary"),contentAlignment=Alignment.TopCenter){
                if(sideBySide)Row(Modifier.fillMaxSize().widthIn(max=1280.dp).padding(horizontal=if(wide>=840.dp)24.dp else side),horizontalArrangement=Arrangement.spacedBy(18.dp)){
                    Column(Modifier.weight(1f).fillMaxHeight(),verticalArrangement=Arrangement.spacedBy(gap)){header();Column(Modifier.weight(1f).fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(gap,Alignment.CenterVertically)){hero();if(!short)wave();facts()};action()}
                    map(Modifier.weight(1.15f).fillMaxHeight().padding(vertical=10.dp))
                }else Column(Modifier.fillMaxSize().widthIn(max=640.dp).padding(horizontal=side),verticalArrangement=Arrangement.spacedBy(gap)){
                    header();hero();if(!tiny)wave();map(Modifier.fillMaxWidth().weight(1f));facts();action()
                }
            }
        }
        }
    }
}

/** What the map says to someone who cannot see it: whose numbers they are, and every county. */
@Composable private fun islandWords(values:Map<String,String>,historical:Boolean,simulation:Boolean,estimated:Boolean,measured:Set<String>):String{
    val whose=if(historical)"縣市歷史震度 · 舊制" else if(simulation)"演練情境震度（虛構）" else if(estimated)"縣市震度推算" else "來源縣市預估震度"
    return remember(values,measured,whose){io.atmos.weather.ui.trd(whose)+"；"+SeismicWarningCounties.counties.joinToString("；"){io.atmos.weather.ui.trd(it)+" "+(values[it]?.let{g->label(g)}?:"—")+if(it in measured)" "+io.atmos.weather.ui.trd("測站實測") else ""}}
}
/** 「臺灣東部海域」 of 「臺東縣政府東方 31.0 公里 (位於臺灣東部海域)」. */
/** Sooner than this after the earthquake no warning can be out: the first stations must feel it and be read. */
private const val BLIND_MS=8_000L
internal fun shortEpicentre(raw:String):String=Regex("位於([^)）]+)").find(raw)?.groupValues?.get(1)?.trim()?:raw.substringBefore('（').substringBefore('(').substringBefore('·').trim().ifBlank{raw}

/** The glass of the home page, on a page that has no picture behind it: light from above and a fine bright rim. */
@Composable private fun Modifier.warningGlass(dark:Boolean,corner:androidx.compose.ui.unit.Dp):Modifier{
    val shape=RoundedCornerShape(corner)
    return (if(dark)this else shadow(10.dp,shape,ambientColor=Color(0x40335773),spotColor=Color(0x40335773))).clip(shape)
        .background(androidx.compose.ui.graphics.Brush.verticalGradient(if(dark)listOf(Color(0x29FFFFFF),Color(0x14FFFFFF)) else listOf(Color(0xFFFFFFFF),Color(0xEEF9FBFD))))
        .border(.8.dp,androidx.compose.ui.graphics.Brush.verticalGradient(if(dark)listOf(Color(0x73FFFFFF),Color(0x1FFFFFFF),Color(0x38FFFFFF)) else listOf(Color.White,Color(0x1A335773))),shape)
}
/** The grade: a lit tile in its colour. */
@Composable private fun Modifier.warningTile(fill:Color,dark:Boolean):Modifier{
    val shape=RoundedCornerShape(30.dp);val light=androidx.compose.ui.graphics.lerp(fill,Color.White,.42f);val deep=androidx.compose.ui.graphics.lerp(fill,Color(0xFFE05A00),.16f)
    return shadow(if(dark)22.dp else 14.dp,shape,ambientColor=fill,spotColor=fill).clip(shape).drawBehind{
        drawRect(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(androidx.compose.ui.graphics.lerp(fill,Color.White,.16f),deep)))
        drawRect(androidx.compose.ui.graphics.Brush.radialGradient(listOf(light,light.copy(alpha=0f)),center=androidx.compose.ui.geometry.Offset(size.width*.3f,0f),radius=size.width*.95f))
    }.border(1.dp,androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color(0xCCFFFFFF),Color(0x26FFFFFF))),shape)
}
@Composable private fun Modifier.warningAlarm(fill:Color,dark:Boolean):Modifier{
    val shape=RoundedCornerShape(50)
    return shadow(if(dark)18.dp else 12.dp,shape,ambientColor=fill,spotColor=fill).clip(shape).background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(androidx.compose.ui.graphics.lerp(fill,Color.White,.13f),androidx.compose.ui.graphics.lerp(fill,Color.Black,.12f))))
        .border(1.dp,androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color(0x99FFFFFF),Color(0x1AFFFFFF))),shape)
}

@Composable private fun WarningLocationChoice(onChoose:(String)->Unit){
    var expanded by remember{mutableStateOf(false)}
    Box{
        TextButton(onClick={expanded=true}){Text("選擇所在地")}
        DropdownMenu(expanded=expanded,onDismissRequest={expanded=false},modifier=Modifier.heightIn(max=300.dp)){
            SeismicUserLocation.options().drop(1).forEach{county->
                DropdownMenuItem(text={Text(county,color=MaterialTheme.colorScheme.onSurface)},
                    onClick={onChoose(county);expanded=false})
            }
        }
    }
}
@Composable private fun WarningFact(label:String,value:String,ink:Color,soft:Color,modifier:Modifier){
    Column(modifier.padding(horizontal=3.dp),horizontalAlignment=Alignment.CenterHorizontally){
        val size=if(value.length>8)14f else if(value.length>5)16f else 18f
        Text(value,color=ink,fontSize=size.sp,lineHeight=(size*1.28f).sp,fontWeight=FontWeight.SemiBold,textAlign=TextAlign.Center,modifier=Modifier.fillMaxWidth())
        Text(label,color=soft,fontSize=14.sp,lineHeight=18.sp,textAlign=TextAlign.Center,modifier=Modifier.fillMaxWidth())
    }
}

package io.atmos.weather.ui

import io.atmos.weather.core.SkyDeco
import io.atmos.weather.core.skyLook
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.*
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import io.atmos.weather.ui.AppText as Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import io.atmos.weather.AppContainer
import io.atmos.weather.domain.model.*
import io.atmos.weather.location.*
import io.atmos.weather.presentation.home.LocationFeedback
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/**
 * Places, the way iOS Weather lists them: every saved place is a card with its own sky, the time
 * there, the weather now and today's high and low; search sits on top in a glass field, and
 * results show how warm it is there before you pick one.
 */
@Composable fun CitySearchSheet(selected:WeatherCity,saved:List<WeatherCity>,results:List<WeatherCity>,
    searching:Boolean,searchError:String?,locationFeedback:LocationFeedback,onLocate:()->Unit,
    onQuery:(String)->Unit,onSelect:(WeatherCity)->Unit,onRemove:(String)->Unit,onClose:()->Unit,
    /** Opened to look for something: the field is ready at once. */ searchFirst:Boolean=false,/** Opens a feature or a setting that was found. */ onOpen:((String)->Unit)?=null) {
    WorkspaceSearchDialog(onDismissRequest=onClose,properties=DialogProperties(usePlatformDefaultWidth=false)) {
        AppSystemBars(MaterialTheme.colorScheme.background.red<.5f)
        PlacesPage(selected,saved,results,searching,searchError,locationFeedback,onLocate,onQuery,onSelect,onRemove,onClose,searchFirst=searchFirst,onOpen=onOpen)
    }
}

/** The places page itself (inside the dialog; drawn on its own in tests). */
@Composable internal fun PlacesPage(selected:WeatherCity,saved:List<WeatherCity>,results:List<WeatherCity>,
    searching:Boolean,searchError:String?,locationFeedback:LocationFeedback,onLocate:()->Unit,
    onQuery:(String)->Unit,onSelect:(WeatherCity)->Unit,onRemove:(String)->Unit,onClose:()->Unit,initialQuery:String="",
    searchFirst:Boolean=false,onOpen:((String)->Unit)?=null) {
    val context=LocalContext.current;val palette=MaterialTheme.colorScheme
    val focus=LocalFocusManager.current;val focusRequester=remember{FocusRequester()}
    var query by rememberSaveable{mutableStateOf(initialQuery)};var submitted by remember{mutableStateOf("")}
    var focused by remember{mutableStateOf(false)}
    var scope by rememberSaveable{mutableIntStateOf(0)}
    var recent by remember{mutableStateOf(RecentCityStore.read(context))}
    var history by remember{mutableStateOf(RecentSearchStore.read(context))}
    val weather=remember{mutableStateMapOf<String,PlaceNow>()}
    val searchingMode=query.isNotBlank()||focused
    // One search for everything: places, features, settings and reminders.
    val taiwanHere=remember(selected){io.atmos.weather.location.Region.of(selected.coordinate.latitude,selected.coordinate.longitude)==io.atmos.weather.location.Region.Area.TAIWAN}
    val openFound:(String)->Unit={way->if(query.isNotBlank())RecentSearchStore.record(context,query);onOpen?.invoke(way)}
    val features=remember(query,taiwanHere,onOpen!=null){if(onOpen!=null)io.atmos.weather.melt.MeltIndex.find(query,taiwanHere).size else 0}
    LaunchedEffect(Unit) {if(searchFirst&&initialQuery.isEmpty()){delay(320);runCatching{focusRequester.requestFocus()}}}
    // A search that led somewhere is remembered, so it can be repeated with one tap.
    val choose:(WeatherCity)->Unit={city->if(query.isNotBlank())RecentSearchStore.record(context,query);onSelect(city)}
    LaunchedEffect(query) {if(query.isBlank()){submitted="";onQuery("")}else {delay(280);if(submitted!=query.trim()){submitted=query.trim();onQuery(submitted)}}}
    val inTaiwan={c:WeatherCity->c.name.startsWith("台灣")||LocationLabels.probablyTaiwan(c.coordinate)||LocationLabels.isDiaoyutai(c.coordinate)}
    val shown=results.filter{scope==0||scope==1&&inTaiwan(it)||scope==2&&!inTaiwan(it)}
    val recentOnly=recent.filter{r->saved.none{it.id==r.id}}.take(10)
    // Weather for the cards on screen: one request for all of them, then from memory.
    LaunchedEffect(saved.map{it.id},recentOnly.map{it.id},selected.id) {
        weather.putAll(PlacePreview.load(AppContainer.httpClient,(listOf(selected)+saved+recentOnly).map{it.coordinate}))
    }
    LaunchedEffect(shown.take(25).map{it.id}) {
        if(shown.isEmpty())return@LaunchedEffect
        delay(350);weather.putAll(PlacePreview.load(AppContainer.httpClient,shown.take(25).map{it.coordinate}))
    }
    run {
        Column(Modifier.fillMaxSize().background(palette.background).statusBarsPadding().navigationBarsPadding().imePadding()) {
            // The large title steps aside while searching, as in iOS.
            AnimatedVisibility(!searchingMode,enter=fadeIn()+expandVertically(),exit=fadeOut()+shrinkVertically()) {
                Column {
                    Row(Modifier.fillMaxWidth().padding(start=16.dp,end=16.dp,top=6.dp),verticalAlignment=Alignment.CenterVertically) {
                        IOS27RoundControl("‹",onClose)
                        Spacer(Modifier.weight(1f))
                        Text("${saved.size}/30",color=palette.onSurfaceVariant,fontSize=14.sp)
                    }
                    Text(if(I18n.current.code.startsWith("zh"))"地點" else "地點列表",color=palette.onSurface,fontSize=34.sp,fontWeight=FontWeight.Bold,
                        modifier=Modifier.padding(start=20.dp,top=8.dp,bottom=4.dp))
                }
            }
            Row(Modifier.fillMaxWidth().padding(start=16.dp,end=if(searchingMode)8.dp else 16.dp,top=8.dp,bottom=6.dp),verticalAlignment=Alignment.CenterVertically) {
                Row(Modifier.weight(1f).clip(RoundedCornerShape(22.dp)).thinnGlass(rememberAppleReduceTransparency(),22.dp,palette.surfaceVariant,clear=.4f,refract=false)
                    .thinnSpecularEdge(22.dp).padding(horizontal=12.dp),verticalAlignment=Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Search,null,tint=palette.onSurfaceVariant,modifier=Modifier.size(21.dp))
                    Spacer(Modifier.width(8.dp))
                    androidx.compose.foundation.text.BasicTextField(query,{query=it},singleLine=true,
                        textStyle=androidx.compose.ui.text.TextStyle(color=palette.onSurface,fontSize=17.sp,fontFamily=io.atmos.weather.presentation.home.LocalAppearance.current.family,fontWeight=FontWeight(io.atmos.weather.presentation.home.LocalAppearance.current.fontWeight.toInt().coerceIn(100,900))),
                        cursorBrush=androidx.compose.ui.graphics.SolidColor(palette.primary),
                        keyboardOptions=KeyboardOptions(imeAction=ImeAction.Search),
                        keyboardActions=KeyboardActions(onSearch={submitted=query.trim();onQuery(submitted);RecentSearchStore.record(context,submitted);history=RecentSearchStore.read(context);focus.clearFocus()}),
                        modifier=Modifier.weight(1f).padding(vertical=13.dp).focusRequester(focusRequester).onFocusChanged{focused=it.isFocused},
                        decorationBox={inner->Box {if(query.isEmpty())Text(if(onOpen!=null)"搜尋地點、功能或設定" else "搜尋城市、鄉鎮、景點或座標",color=palette.onSurfaceVariant,fontSize=17.sp,maxLines=1,overflow=TextOverflow.Ellipsis);inner()}})
                    if(query.isNotEmpty())Box(Modifier.size(22.dp).clip(CircleShape).background(palette.onSurfaceVariant.copy(alpha=.45f)).clickable{query=""},contentAlignment=Alignment.Center) {
                        Icon(Icons.Rounded.Close,trd("清除搜尋"),tint=palette.surface,modifier=Modifier.size(15.dp))
                    }
                }
                AnimatedVisibility(searchingMode) {
                    Text("取消",color=palette.primary,fontSize=17.sp,modifier=Modifier.clip(RoundedCornerShape(10.dp)).clickable{query="";focus.clearFocus()}.padding(horizontal=10.dp,vertical=10.dp))
                }
            }
            if(query.isNotBlank()) {
                GlassChoiceGroup(listOf("全部","台灣","國外"),scope,{scope=it},Modifier.padding(horizontal=16.dp,vertical=4.dp))
                searchError?.let{Text(it,color=palette.onSurfaceVariant,fontSize=14.sp,modifier=Modifier.padding(horizontal=20.dp,vertical=6.dp))}
            }
            LazyColumn(Modifier.fillMaxWidth().weight(1f),contentPadding=PaddingValues(start=16.dp,end=16.dp,top=6.dp,bottom=28.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
                if(query.isNotBlank()) {
                    if(onOpen!=null)io.atmos.weather.melt.MeltPlaces.found(this,query,taiwanHere,openFound)
                    if(searching&&shown.isEmpty()) items(5,key={"skeleton-$it"}){SkeletonRow(it)}
                    else if(shown.isEmpty()) {if(features==0)item(key="empty"){NoPlaceFound(query.trim())}}
                    else {
                        item(key="count"){Text("共 ${shown.size} 個地點",color=palette.onSurfaceVariant,fontSize=14.sp,modifier=Modifier.padding(start=4.dp,top=2.dp))}
                        // With 全部, Taiwan and the rest of the world each get their own group (best match first within each).
                        val groups=if(scope==0)listOf("台灣" to shown.filter(inTaiwan),"其他地區" to shown.filterNot(inTaiwan)).filter{it.second.isNotEmpty()} else listOf("" to shown)
                        groups.forEach{(title,list)->
                            if(title.isNotEmpty()&&groups.size>1)item(key="group-$title"){SectionTitle(title)}
                            item(key="results-$title") {
                                IOSV25SettingsGroup {
                                    list.forEachIndexed{i,city->
                                        ResultRow(city,selected,saved.any{it.id==city.id},(weather[PlacePreview.key(city.coordinate)]?:PlacePreview.cached(city.coordinate)),query,choose)
                                        if(i<list.lastIndex)HorizontalDivider(Modifier.padding(start=62.dp),thickness=.5.dp,color=palette.onSurfaceVariant.copy(alpha=.18f))
                                    }
                                }
                            }
                        }
                        if(searching)item(key="more"){Row(Modifier.fillMaxWidth().padding(8.dp),horizontalArrangement=Arrangement.Center){CircularProgressIndicator(Modifier.size(20.dp),strokeWidth=2.dp)}}
                    }
                } else if(focused) {
                    // Typing has not started: what was searched before, and some ideas.
                    item(key="suggest"){SearchSuggestions(history,{query=it},{RecentSearchStore.clear(context);history=emptyList()})}
                    if(onOpen!=null)io.atmos.weather.melt.MeltPlaces.ideas(this,taiwanHere,openFound)
                } else {
                    item(key="locate"){CurrentLocationCard(locationFeedback,onLocate)}
                    item(key="saved-title"){SectionTitle("我的地點",if(saved.size>1)"左滑可移除" else null)}
                    if(saved.isEmpty())item(key="saved-empty"){EmptyPlaces()}
                    items(saved,key={"saved-${it.id}"}){city->
                        SwipeToRemove({onRemove(city.id)}) {
                            PlaceWeatherCard(city,(weather[PlacePreview.key(city.coordinate)]?:PlacePreview.cached(city.coordinate)),city.id==selected.id){onSelect(city)}
                        }
                    }
                    if(onOpen!=null)io.atmos.weather.melt.MeltPlaces.below(this,openFound)
                    if(recentOnly.isNotEmpty()) {
                        item(key="recent-title"){SectionTitle("最近查看",action="清除"){RecentCityStore.clear(context);recent=emptyList()}}
                        item(key="recent") {
                            LazyRow(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                                itemsIndexed(recentOnly,key={_,c->"recent-${c.id}"}){i,city->MiniPlaceCard(city,(weather[PlacePreview.key(city.coordinate)]?:PlacePreview.cached(city.coordinate)),Modifier.iosAppear(i)){onSelect(city)}}
                            }
                        }
                    }
                    item(key="suggest"){SearchSuggestions(history,{query=it;focusRequester.requestFocus()},{RecentSearchStore.clear(context);history=emptyList()})}
                }
                item(key="credits"){Text("天氣預覽：Open-Meteo · 鄉鎮地名與座標：GeoNames（CC BY 4.0）· 景點與地標：OpenStreetMap（ODbL）· 行政區名稱：內政部國土測繪中心",
                    color=palette.onSurfaceVariant.copy(alpha=.8f),fontSize=14.sp,lineHeight=19.sp,modifier=Modifier.padding(horizontal=4.dp,vertical=10.dp))}
            }
        }
    }
}

@Composable private fun SectionTitle(title:String,hint:String?=null,action:String?=null,onAction:()->Unit={}) {
    val p=MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().padding(start=4.dp,top=10.dp),verticalAlignment=Alignment.CenterVertically) {
        Text(title,color=p.onSurface,fontSize=20.sp,fontWeight=FontWeight.Bold,modifier=Modifier.weight(1f))
        hint?.let{Text(it,color=p.onSurfaceVariant,fontSize=14.sp)}
        action?.let{Text(it,color=p.primary,fontSize=15.sp,modifier=Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick=io.atmos.weather.haptics.snapped(onAction)).padding(horizontal=8.dp,vertical=4.dp))}
    }
}

/** The weather now, as a condition icon. */
private fun conditionIcon(c:WeatherCondition,day:Boolean):ImageVector=when(c) {
    WeatherCondition.CLEAR->if(day)Icons.Rounded.WbSunny else Icons.Rounded.NightsStay
    WeatherCondition.PARTLY_CLOUDY->if(day)Icons.Rounded.WbCloudy else Icons.Rounded.NightsStay
    WeatherCondition.CLOUDY->Icons.Rounded.Cloud
    WeatherCondition.RAIN,WeatherCondition.FREEZING_RAIN,WeatherCondition.SLEET->Icons.Rounded.WaterDrop
    WeatherCondition.THUNDERSTORM,WeatherCondition.HAIL->Icons.Rounded.Thunderstorm
    WeatherCondition.SNOW->Icons.Rounded.AcUnit
    WeatherCondition.FOG,WeatherCondition.HAZE,WeatherCondition.DUST,WeatherCondition.DUST_STORM->Icons.Rounded.Dehaze
    else->Icons.Rounded.Cloud
}

private fun localTime(now:PlaceNow):String=
    Instant.now().atOffset(ZoneOffset.ofTotalSeconds(now.utcOffsetSeconds.coerceIn(-18*3600,18*3600))).format(DateTimeFormatter.ofPattern("HH:mm"))

/** Place name and the area it is in, in the language shown. */
private fun placeParts(city:WeatherCity):Pair<String,String> {
    val parts=LocationLabels.display(city.name).split(" · ").filter{it.isNotBlank()}
    return tr(parts.lastOrNull()?:city.name) to parts.dropLast(1).joinToString(" · "){tr(it)}
}

/** The look of a place's sky: two gradient colours and what floats in it. */
private data class PlaceSky(val top:Color,val bottom:Color,val deco:SkyDeco)

/** Clear and vivid skies per weather and time of day (the palette is shared with the iPhone app). */
private fun placeSky(now:PlaceNow?):PlaceSky {
    val look=skyLook(now?.condition,now?.day?:true)
    return PlaceSky(Color(look.top),Color(look.bottom),look.deco)
}

/** What floats in the sky, drawn once (no animation): sun glow, stars, soft clouds, rain, snow or mist. */
private fun Modifier.skyDecoration(sky:PlaceSky,seed:Int):Modifier=drawBehind {
    val w=size.width;val h=size.height
    var r=seed.toLong() xor 0x5DEECE66DL
    fun rnd():Float{r=(r*0x5DEECE66DL+0xBL) and ((1L shl 48)-1);return (r ushr 24).toFloat()/(1L shl 24)}
    when(sky.deco) {
        SkyDeco.SUN->drawCircle(Brush.radialGradient(listOf(Color(0x66FFF4C2),Color(0x22FFE9A0),Color.Transparent),Offset(w*.86f,h*.08f),h*1.1f),h*1.1f,Offset(w*.86f,h*.08f))
        SkyDeco.STARS->repeat(26){val x=rnd()*w;val y=rnd()*h*.85f;drawCircle(Color.White.copy(alpha=.25f+rnd()*.55f),(.6f+rnd()*1.3f)*density,Offset(x,y))}
        SkyDeco.CLOUDS->repeat(3){i->val cx=w*(.55f+.2f*i)-rnd()*w*.1f;val cy=h*(.18f+.25f*rnd());val rr=h*(.42f+.2f*rnd())
            drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha=.16f),Color.Transparent),Offset(cx,cy),rr),rr,Offset(cx,cy))}
        SkyDeco.RAIN->repeat(34){val x=rnd()*w;val y=rnd()*h;val l=(8f+rnd()*10f)*density
            drawLine(Color.White.copy(alpha=.10f+rnd()*.12f),Offset(x,y),Offset(x-l*.28f,y+l),strokeWidth=1.1f*density)}
        SkyDeco.SNOW->repeat(30){drawCircle(Color.White.copy(alpha=.35f+rnd()*.45f),(1.1f+rnd()*1.8f)*density,Offset(rnd()*w,rnd()*h))}
        SkyDeco.MIST->repeat(3){i->val y=h*(.35f+.22f*i)
            drawRect(Brush.horizontalGradient(listOf(Color.Transparent,Color.White.copy(alpha=.13f),Color.Transparent)),Offset(0f,y),androidx.compose.ui.geometry.Size(w,h*.09f))}
        SkyDeco.NONE->Unit
    }
}

/** A saved place with its own sky (iOS Weather's places list), lit like Liquid Glass. */
@Composable private fun PlaceWeatherCard(city:WeatherCity,now:PlaceNow?,current:Boolean,onClick:()->Unit) {
    val (name,area)=placeParts(city)
    val sky=placeSky(now)
    val shape=RoundedCornerShape(26.dp)
    Box(Modifier.fillMaxWidth().iosJellyPress().clip(shape)
        .background(Brush.linearGradient(listOf(sky.top,sky.bottom),start=Offset.Zero,end=Offset(0f,Float.POSITIVE_INFINITY)))
        .skyDecoration(sky,city.id.hashCode())
        // A light sheen at the top and a little shade at the bottom keep white text readable on bright skies.
        .background(Brush.verticalGradient(listOf(Color.White.copy(alpha=.10f),Color.Transparent,Color.Black.copy(alpha=.16f))))
        .border(if(current)1.5.dp else .6.dp,if(current)Color.White.copy(alpha=.75f) else Color.White.copy(alpha=.22f),shape)
        .clickable(onClick=onClick).padding(horizontal=18.dp,vertical=15.dp)) {
        Row(verticalAlignment=Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Text(name,color=Color.White,fontSize=23.sp,fontWeight=FontWeight.SemiBold,maxLines=1,overflow=TextOverflow.Ellipsis,modifier=Modifier.weight(1f,fill=false))
                    if(current){Spacer(Modifier.width(6.dp));Icon(Icons.Rounded.CheckCircle,trd("目前顯示"),tint=Color.White,modifier=Modifier.size(18.dp))}
                }
                Text(listOfNotNull(now?.let(::localTime),area.takeIf{it.isNotBlank()}).joinToString(" · "),
                    color=Color.White.copy(alpha=.82f),fontSize=14.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
                Spacer(Modifier.height(16.dp))
                Row(verticalAlignment=Alignment.CenterVertically) {
                    if(now!=null) {
                        Icon(conditionIcon(now.condition,now.day),null,tint=Color.White,modifier=Modifier.size(17.dp));Spacer(Modifier.width(5.dp))
                        Text(WeatherDescriptions.label(now.condition,now.code,null,now.day),color=Color.White.copy(alpha=.92f),fontSize=15.sp,maxLines=1)
                    } else ShimmerBar(Modifier.width(90.dp).height(14.dp))
                }
            }
            Column(horizontalAlignment=Alignment.End) {
                if(now!=null)androidx.compose.material3.Text("${io.atmos.weather.ui.Temp.of(now.temperature)}°",color=Color.White,fontSize=50.sp,fontWeight=FontWeight.Light,lineHeight=52.sp)
                else ShimmerBar(Modifier.padding(top=8.dp).width(64.dp).height(40.dp))
                if(now?.high!=null&&now.low!=null)Text("最高 ${io.atmos.weather.ui.Temp.of(now.high)}° 最低 ${io.atmos.weather.ui.Temp.of(now.low)}°",color=Color.White.copy(alpha=.92f),fontSize=14.sp,maxLines=1)
            }
        }
    }
}

/** A recently viewed place: name and temperature on its own small sky. */
@Composable private fun MiniPlaceCard(city:WeatherCity,now:PlaceNow?,modifier:Modifier,onClick:()->Unit) {
    val (name,_)=placeParts(city)
    val sky=placeSky(now)
    val shape=RoundedCornerShape(20.dp)
    Column(modifier.width(132.dp).iosJellyPress().clip(shape).background(Brush.linearGradient(listOf(sky.top,sky.bottom),start=Offset.Zero,end=Offset(0f,Float.POSITIVE_INFINITY)))
        .skyDecoration(sky,city.id.hashCode()).background(Brush.verticalGradient(listOf(Color.Transparent,Color.Black.copy(alpha=.14f))))
        .border(.6.dp,Color.White.copy(alpha=.22f),shape).clickable(onClick=onClick).padding(14.dp)) {
        Text(name,color=Color.White,fontSize=16.sp,fontWeight=FontWeight.SemiBold,maxLines=1,overflow=TextOverflow.Ellipsis)
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment=Alignment.CenterVertically) {
            if(now!=null) {
                Icon(conditionIcon(now.condition,now.day),null,tint=Color.White,modifier=Modifier.size(18.dp));Spacer(Modifier.weight(1f))
                androidx.compose.material3.Text("${io.atmos.weather.ui.Temp.of(now.temperature)}°",color=Color.White,fontSize=26.sp,fontWeight=FontWeight.Light)
            } else ShimmerBar(Modifier.fillMaxWidth().height(26.dp))
        }
    }
}

@Composable private fun CurrentLocationCard(feedback:LocationFeedback,onLocate:()->Unit) {
    val p=MaterialTheme.colorScheme
    IOSV25SettingsGroup {
        Row(Modifier.fillMaxWidth().iosJellyPress().clickable(enabled=!feedback.inProgress,onClick=onLocate).padding(14.dp),verticalAlignment=Alignment.CenterVertically) {
            IOSIconTile(Icons.Rounded.NearMe,IOSColors.blue,34.dp);Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(if(feedback.inProgress)"正在定位…" else "目前位置",color=p.onSurface,fontSize=17.sp,fontWeight=FontWeight.SemiBold)
                Text(feedback.detail.ifBlank{"以 GPS 更新所在地天氣與警報"},color=p.onSurfaceVariant,fontSize=14.sp,maxLines=2,overflow=TextOverflow.Ellipsis)
            }
            if(feedback.inProgress)CircularProgressIndicator(Modifier.size(20.dp),strokeWidth=2.dp) else Icon(Icons.Rounded.ChevronRight,null,tint=p.onSurfaceVariant)
        }
    }
}

@Composable private fun EmptyPlaces() {
    val p=MaterialTheme.colorScheme
    IOSV25SettingsGroup {
        Column(Modifier.fillMaxWidth().padding(20.dp),horizontalAlignment=Alignment.CenterHorizontally) {
            Icon(Icons.Rounded.TravelExplore,null,tint=p.primary,modifier=Modifier.size(34.dp));Spacer(Modifier.height(8.dp))
            Text("搜尋並選取地點後，會加入這裡。",color=p.onSurfaceVariant,fontSize=15.sp)
        }
    }
}

/** Earlier searches, then well-known places: one tap fills the search. */
@Composable private fun SearchSuggestions(history:List<String>,onPick:(String)->Unit,onClear:()->Unit) {
    Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
        if(history.isNotEmpty()) {
            SectionTitle("最近搜尋",action="清除",onAction=onClear)
            ChipRow(history,Icons.Rounded.History,raw=true,onPick)
        }
        SectionTitle("熱門地點")
        ChipRow(listOf("台北","台中","高雄","花蓮","墾丁","阿里山","日月潭","合歡山","東京","大阪","首爾","香港","新加坡","曼谷","倫敦","紐約"),Icons.Rounded.Place,raw=false,onPick)
    }
}

@Composable private fun ChipRow(words:List<String>,icon:ImageVector,raw:Boolean,onPick:(String)->Unit) {
    val p=MaterialTheme.colorScheme
    // Edge to edge, so the first chip is never cut by the list's padding.
    LazyRow(Modifier.fillMaxWidth().layout{m,c->val pl=m.measure(c.copy(maxWidth=c.maxWidth+32.dp.roundToPx()));layout(c.maxWidth,pl.height){pl.place(-16.dp.roundToPx(),0)}},
        contentPadding=PaddingValues(horizontal=16.dp),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
        itemsIndexed(words,key={i,w->"$i-$w"}){i,w->
            Row(Modifier.iosAppear(i).iosJellyPress().clip(RoundedCornerShape(999.dp)).thinnGlass(rememberAppleReduceTransparency(),999.dp,p.surfaceVariant,clear=.4f,refract=false)
                .clickable{onPick(w)}.padding(horizontal=14.dp,vertical=9.dp),verticalAlignment=Alignment.CenterVertically) {
                Icon(icon,null,tint=p.primary,modifier=Modifier.size(16.dp));Spacer(Modifier.width(6.dp))
                if(raw)androidx.compose.material3.Text(w,color=p.onSurface,fontSize=15.sp,maxLines=1) else Text(w,color=p.onSurface,fontSize=15.sp,maxLines=1)
            }
        }
    }
}

/** A search result: what kind of place, where it is, how far, and how warm it is there now. */
@Composable private fun ResultRow(city:WeatherCity,selected:WeatherCity,isSaved:Boolean,now:PlaceNow?,query:String,onSelect:(WeatherCity)->Unit) {
    val p=MaterialTheme.colorScheme;val (name,fullArea)=placeParts(city)
    // Results already sit under 台灣 / 其他地區, so the country is not repeated for Taiwan.
    val area=fullArea.removePrefix(tr("台灣")).removePrefix(" · ")
    val landmark=city.id.startsWith("osm-")
    Row(Modifier.fillMaxWidth().clickable{onSelect(city)}.padding(horizontal=14.dp,vertical=11.dp),verticalAlignment=Alignment.CenterVertically) {
        IOSIconTile(if(city.id.startsWith("point-"))Icons.Rounded.MyLocation else if(landmark)Icons.Rounded.Landscape else Icons.Rounded.LocationCity,
            if(landmark)IOSColors.green else if(city.id.startsWith("point-"))IOSColors.indigo else IOSColors.blue,32.dp)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            // The matched part of the name is bold, in the language shown.
            val q=query.trim();val at=if(q.isEmpty())-1 else name.replace('臺','台').lowercase().indexOf(q.replace('臺','台').lowercase())
            Text(if(at<0)AnnotatedString(name) else buildAnnotatedString{
                append(name.substring(0,at));pushStyle(SpanStyle(fontWeight=FontWeight.Bold,color=p.primary));append(name.substring(at,at+q.length));pop();append(name.substring(at+q.length))
            },color=p.onSurface,fontSize=17.sp,fontWeight=FontWeight.Medium,maxLines=1,overflow=TextOverflow.Ellipsis)
            val km=distanceKm(selected.coordinate,city.coordinate)
            val distance=if(selected.id!=city.id&&km>=1)(if(km<100)"%.0f km".format(java.util.Locale.US,km) else "%,.0f km".format(java.util.Locale.US,km)) else null
            androidx.compose.material3.Text(listOfNotNull(area.takeIf{it.isNotBlank()},distance).joinToString(" · "),color=p.onSurfaceVariant,fontSize=14.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
        }
        if(now!=null) {
            Spacer(Modifier.width(8.dp))
            Icon(conditionIcon(now.condition,now.day),trd(WeatherDescriptions.label(now.condition,now.code,null,now.day)),tint=p.onSurfaceVariant,modifier=Modifier.size(18.dp))
            androidx.compose.material3.Text(" ${io.atmos.weather.ui.Temp.of(now.temperature)}°",color=p.onSurface,fontSize=17.sp)
        }
        Spacer(Modifier.width(6.dp))
        when {
            selected.id==city.id->Icon(Icons.Rounded.CheckCircle,trd("目前地點"),tint=p.primary,modifier=Modifier.size(20.dp))
            isSaved->Icon(Icons.Rounded.Bookmark,trd("已儲存"),tint=p.primary,modifier=Modifier.size(20.dp))
            else->Icon(Icons.Rounded.AddCircleOutline,trd("加入我的地點"),tint=p.onSurfaceVariant,modifier=Modifier.size(20.dp))
        }
    }
}

@Composable private fun NoPlaceFound(query:String) {
    val p=MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().padding(vertical=36.dp,horizontal=24.dp),horizontalAlignment=Alignment.CenterHorizontally) {
        Icon(Icons.Rounded.SearchOff,null,tint=p.onSurfaceVariant,modifier=Modifier.size(44.dp));Spacer(Modifier.height(12.dp))
        Text("找不到「$query」。試試其他寫法、英文名稱，或輸入緯度,經度",color=p.onSurfaceVariant,fontSize=15.sp,textAlign=androidx.compose.ui.text.style.TextAlign.Center)
    }
}

@Composable private fun ShimmerBar(modifier:Modifier) {
    val a by rememberInfiniteTransition(label="shimmer").animateFloat(.16f,.32f,infiniteRepeatable(tween(900),RepeatMode.Reverse),label="a")
    val reduce=rememberAppleReduceMotion()
    Box(modifier.clip(RoundedCornerShape(8.dp)).graphicsLayer{alpha=if(reduce).24f else a}.background(Color.White))
}

/** A placeholder row while the first results load. */
@Composable private fun SkeletonRow(index:Int) {
    val p=MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(p.surfaceVariant.copy(alpha=.55f)).padding(14.dp),verticalAlignment=Alignment.CenterVertically) {
        Box(Modifier.size(32.dp).clip(RoundedCornerShape(8.dp)).background(p.onSurfaceVariant.copy(alpha=.15f)));Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            ShimmerBar(Modifier.fillMaxWidth(.5f+.08f*(index%3)).height(15.dp));Spacer(Modifier.height(7.dp));ShimmerBar(Modifier.fillMaxWidth(.32f).height(12.dp))
        }
    }
}

/** Swipe a saved place to the left to remove it, as in iOS. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun SwipeToRemove(onRemove:()->Unit,content:@Composable ()->Unit) {
    val haptics=io.atmos.weather.haptics.LocalHapticEngine.current
    val state=rememberSwipeToDismissBoxState(confirmValueChange={if(it==SwipeToDismissBoxValue.EndToStart){haptics?.play(io.atmos.weather.haptics.HapticEngine.Event.SNAP);onRemove();true} else false},positionalThreshold={it*.45f})
    SwipeToDismissBox(state,enableDismissFromStartToEnd=false,backgroundContent={
        Row(Modifier.fillMaxSize().clip(RoundedCornerShape(26.dp)).background(IOSColors.red).padding(horizontal=22.dp),
            horizontalArrangement=Arrangement.End,verticalAlignment=Alignment.CenterVertically) {
            Icon(Icons.Rounded.Delete,null,tint=Color.White);Spacer(Modifier.width(6.dp));Text("移除",color=Color.White,fontSize=16.sp,fontWeight=FontWeight.SemiBold)
        }
    }){content()}
}

private fun distanceKm(a:GeoPoint,b:GeoPoint):Double {
    val r=6371.0;val dLat=Math.toRadians(b.latitude-a.latitude);val dLon=Math.toRadians(b.longitude-a.longitude)
    val h=Math.sin(dLat/2).let{it*it}+Math.cos(Math.toRadians(a.latitude))*Math.cos(Math.toRadians(b.latitude))*Math.sin(dLon/2).let{it*it}
    return 2*r*Math.asin(Math.sqrt(h.coerceIn(0.0,1.0)))
}

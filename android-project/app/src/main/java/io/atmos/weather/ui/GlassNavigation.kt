package io.atmos.weather.ui

import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import io.atmos.weather.ui.AppText as Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import io.atmos.weather.ui.AppleNavSymbols
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.atmos.weather.haptics.HapticEngine
import io.atmos.weather.haptics.LocalHapticEngine
import io.atmos.weather.presentation.home.WeatherAppearance
import kotlin.math.roundToInt

private val ink:Color @Composable get()=LocalWeatherCardPalette.current?.ink?:MaterialTheme.colorScheme.onSurface
private val soft:Color @Composable get()=LocalWeatherCardPalette.current?.secondary?:MaterialTheme.colorScheme.onSurfaceVariant
private val outline=Color.White.copy(alpha=.28f)

/** Content surfaces deliberately remain calm; only floating controls use the glass lens.
 * Honors reduce transparency, with emergency text always kept high contrast.
 */
@Composable
fun GlassSurface(modifier:Modifier=Modifier,content:@Composable ColumnScope.()->Unit) {
    val context=LocalContext.current
    val prefs=remember(context){context.getSharedPreferences("thinn_settings",android.content.Context.MODE_PRIVATE)}
    val opaque=prefs.getBoolean("reduce_transparency",false)
AppleGlassCard(modifier=modifier,radius=ThinnDesignTokens.radiusCard,
        contentPadding=PaddingValues(18.dp),content=content)
}

@Composable
fun GlassAction(title:String,subtitle:String="",modifier:Modifier=Modifier,onClick:()->Unit) {
    val feedback=LocalHapticEngine.current
    val context=LocalContext.current
    val reduce=context.getSharedPreferences("thinn_settings",android.content.Context.MODE_PRIVATE).getBoolean("reduce_motion",false)
    val interaction=remember {MutableInteractionSource()}
    val pressed by interaction.collectIsPressedAsState()
    val highlight by androidx.compose.animation.animateColorAsState(
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha=if(pressed)1f else 0f),
        tween(if(pressed)80 else 250),label="選項按壓背景")
    Row(modifier.fillMaxWidth().heightIn(min=56.dp)
        .iosJellyPress()
        .clip(RoundedCornerShape(ThinnDesignTokens.radiusRow)).background(highlight)
        .clickable(interactionSource=interaction,indication=io.atmos.weather.ui.PressOrigin) {
            feedback?.play(HapticEngine.Event.TAP);onClick()
        }
        .padding(horizontal=14.dp,vertical=12.dp),verticalAlignment=Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title,color=ink,fontSize=16.sp,lineHeight=23.sp,fontWeight=FontWeight.Medium)
            if(subtitle.isNotBlank())Text(subtitle,color=soft,fontSize=14.sp,lineHeight=17.sp)
        }
        Icon(Icons.Rounded.ChevronRight,contentDescription=null,tint=soft,modifier=Modifier.size(19.dp))
    }
}

@Composable
fun GlassToggle(label:String,description:String,value:Boolean,change:(Boolean)->Unit) {
    ThinnRow(title=label,subtitle=description,trailing={
        GlassSwitch(checked=value,onCheckedChange=change,
            modifier=Modifier.semantics { contentDescription=io.atmos.weather.ui.trd(label) })
    })
}

@Composable
fun GlassTrackingSlider(title:String,value:Float,valueLabel:String?=null,onFinished:(()->Unit)?=null,change:(Float)->Unit) {
    val bounded=value.coerceIn(0f,1f)
    Column(Modifier.fillMaxWidth().padding(horizontal=14.dp,vertical=8.dp)) {
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
            Text(title,color=ink,fontSize=15.sp)
            Text(valueLabel?:"${(bounded*100f).roundToInt()}%",color=soft,fontSize=15.sp)
        }
        GlassSlider(bounded,change,onValueChangeFinished=onFinished,modifier=Modifier.fillMaxWidth()
            .semantics { contentDescription=io.atmos.weather.ui.trd(title) })
    }
}

private data class NavTab(val label:String,val icon:androidx.compose.ui.graphics.vector.ImageVector)
private val navTabs=listOf(
    NavTab("天氣",AppleNavSymbols.weather),
    NavTab("地震",AppleNavSymbols.quake),
    NavTab("工具",AppleNavSymbols.tools),
    NavTab("設定",AppleNavSymbols.settings)
)

@Composable
fun AppGlassNavigation(selected:Int,onSelect:(Int)->Unit,modifier:Modifier=Modifier,vertical:Boolean=false,edgeSized:Boolean=false,darkBackdrop:Boolean?=null,
    minimized:Boolean=false,onExpand:()->Unit={},accessory:io.atmos.weather.next.NextToolAction?=null,onAccessory:()->Unit={}) {
    // NEXT navigation remains aligned to the existing four main Pager pages.
    // Fixed canonical destinations; migrate away from the old saved ordering.
    val context=LocalContext.current
    val feedback=LocalHapticEngine.current
    val prefs=remember(context) {context.getSharedPreferences("thinn_settings",android.content.Context.MODE_PRIVATE)}
    val canonical=listOf("weather","quake","tools","settings")
    val tabs=listOf(
        io.atmos.weather.next.NextToolAction("weather","天氣",AppleNavSymbols.weather),
        io.atmos.weather.next.NextToolAction("quake","地震",AppleNavSymbols.quake),
        io.atmos.weather.next.NextToolAction("tools","工具",AppleNavSymbols.tools),
        io.atmos.weather.next.NextToolAction("settings","設定",AppleNavSymbols.settings)
    )
    LaunchedEffect(prefs) {prefs.edit().remove("next_navigation_order").apply()}
    io.atmos.weather.next.NextReorderableToolDock(
        actions=tabs,
        selectedId=canonical.getOrNull(selected),
        onSelected={ id ->
            val page=canonical.indexOf(id)
            if(page>=0) {
                if(page != selected) feedback?.play(HapticEngine.Event.TAP)
                onSelect(page)
            }
        },
        onOrderChanged={ _ -> /* Main tabs have a fixed canonical order. */ },
        maxVisible=4,
        allowReorder=false,vertical=vertical,fillAvailableHeight=true,darkBackdrop=darkBackdrop,
        minimized=minimized,onExpand=onExpand,accessory=accessory,onAccessory=onAccessory,
        reduceMotion=rememberAppleReduceMotion(),
        reduceTransparency=rememberAppleReduceTransparency(),
        modifier=if(edgeSized)modifier else modifier.toneFade(darkBackdrop?:(MaterialTheme.colorScheme.background.red<.5f)).widthIn(max=(FloatingDockContent.length(4,androidx.compose.ui.platform.LocalDensity.current.fontScale)+32f).dp)
            .fillMaxWidth().padding(horizontal=16.dp).height(FloatingDockContent.thickness(androidx.compose.ui.platform.LocalDensity.current.fontScale).dp)
    )
}

/** What was drawn last, and what is fading out over it. */
private class TonePicture(val a:androidx.compose.ui.graphics.layer.GraphicsLayer,val b:androidx.compose.ui.graphics.layer.GraphicsLayer,var dark:Boolean){
    var first=true;var drawn=false;var hold=false;val fade=androidx.compose.animation.core.Animatable(0f)
    val now get()=if(first)a else b;val old get()=if(first)b else a
}
/**
 * The bar takes on the colours of the page that comes to lie behind it: its last picture fades out over the new one.
 * Only drawing is done again for it, nothing is composed.
 */
@Composable private fun Modifier.toneFade(dark:Boolean):Modifier {
    val a=androidx.compose.ui.graphics.rememberGraphicsLayer();val b=androidx.compose.ui.graphics.rememberGraphicsLayer()
    val tone=remember(a,b){TonePicture(a,b,dark)};val still=rememberAppleReduceMotion()
    if(tone.dark!=dark){tone.dark=dark;if(tone.drawn&&!still){tone.first=!tone.first;tone.hold=true}}
    LaunchedEffect(tone,dark){if(tone.hold){tone.fade.snapTo(1f);tone.hold=false;tone.fade.animateTo(0f,androidx.compose.animation.core.tween(240))}}
    return drawWithContent {
        tone.now.alpha=1f;tone.now.record{this@drawWithContent.drawContent()};tone.drawn=true;drawLayer(tone.now)
        val f=if(tone.hold)1f else tone.fade.value;if(f>.004f){tone.old.alpha=f;drawLayer(tone.old)}
    }
}

@Composable
fun AppGlassToolsPage(onBriefings:()->Unit,onUpdates:()->Unit,onDiagnostics:()->Unit,
    onSeismic:()->Unit,onTasks:()->Unit={},onWeatherAlarms:()->Unit={},onTyphoons:()->Unit={},onRadar:()->Unit={},onMarine:()->Unit={},onSky:()->Unit={},onStars:()->Unit={},onAlerts:()->Unit={},onInsights:()->Unit={},onUtilityOpen:()->Unit={},onLife:(String)->Unit={}) {
    val palette=MaterialTheme.colorScheme
    var query by rememberSaveable {mutableStateOf("")}
    var utility by rememberSaveable {mutableStateOf<String?>(null)}
    data class Entry(val title:String,val subtitle:String,val icon:androidx.compose.ui.graphics.vector.ImageVector,val color:Color,val action:()->Unit)
    data class EntryGroup(val title:String,val entries:List<Entry>)
    // iOS Settings style: every row has its own system colour and a white filled glyph.
    val C=IOSColors
    // On Christmas Eve (from midnight until Santa is home) the tracker leads the list.
    val santa=io.atmos.weather.santa.SantaRoute.visible(java.time.Instant.now(),java.time.ZoneId.systemDefault())
    val groups=listOfNotNull(
        if(santa)EntryGroup("節日限定",listOf(Entry("聖誕老人追蹤器","跟著雪橇環遊世界，看他何時到你家",Icons.Rounded.CardGiftcard,C.red,{onLife("santa")}))) else null,
        // Tools are things you use; settings live in 設定 and earthquakes in their own tab, so neither
        // is linked from here any more.
        EntryGroup("日常生活",listOf(Entry("天氣鬧鐘","重複星期、鈴聲與稍後提醒",Icons.Rounded.Alarm,C.orange,onWeatherAlarms),
            Entry("我的事項","待辦清單與個人提醒",Icons.Rounded.Checklist,C.blue,onTasks),
            Entry("行事曆天氣","有地點的行程旁直接看天氣",Icons.Rounded.CalendarMonth,C.red,{onLife("calendar")}),
            Entry("自訂天氣規則","條件成立才通知，像天氣版 IFTTT",Icons.Rounded.AutoAwesome,C.indigo,{onLife("rules")}),
            Entry("家人天氣關懷","家人那裡變天時提醒，一鍵傳關心小卡",Icons.Rounded.Favorite,C.pink,{onLife("family")}),
            Entry("我的 Q 版夥伴","摸摸牠，看牠今天的心情",Icons.Rounded.Pets,C.pink,{onLife("buddy")}),
            Entry("火車、高鐵與駕車模式","搭車看下一站天氣，開車看測速與前方天氣",Icons.Rounded.DirectionsCar,C.blue,{onLife("transit")}))),
        EntryGroup("天氣與防災",listOf(Entry("光點臺灣","全臺此刻的溫度、雨、風與震波",Icons.Rounded.Public,C.indigo,{onLife("isle")}),
            Entry("即時通知","快下雨與特報的開始、結束時間",Icons.Rounded.NotificationsActive,C.blue,{onLife("live")}),
            Entry("中央氣象署警特報","App 內閱讀完整公告與警戒地區",Icons.Rounded.Warning,C.red,onAlerts),
            Entry("颱風動向","官方警報、路徑與預報時間軸",Icons.Rounded.Cyclone,C.indigo,onTyphoons),
            Entry("降雨雷達","App 內操作近兩小時降雨回波",Icons.Rounded.Radar,C.green,onRadar),
            Entry("出門時段與生活指數","什麼時候出門最好、洗車晾衣、著涼與防曬",Icons.Rounded.Air,C.teal,onInsights),
            Entry("氣壓不適預警","偏頭痛、關節痛的氣壓急降預警",Icons.Rounded.Speed,C.purple,{onLife("pressure")}))),
        EntryGroup("防災與水情",listOf(
            Entry("停班停課速查","全台各縣市即時公告",Icons.Rounded.School,C.orange,{onLife("closure")}),
            Entry("水庫與水情警戒","水庫蓄水率、淹水與土石流警戒",Icons.Rounded.WaterDrop,C.cyan,{onLife("water")}),
            Entry("避難收容處所","離線也能查最近的避難地點",Icons.Rounded.MapsHomeWork,C.green,{onLife("shelter")}),
            Entry("防災包清單","物資檢查與到期提醒",Icons.Rounded.Backpack,C.brown,{onLife("kit")}),
            Entry("災難省電模式","黑底大字、關閉動畫，停電時用",Icons.Rounded.BatterySaver,C.graphite,{onLife("disaster")}))),
        EntryGroup("海洋與天文",listOf(Entry("海象與浪況","浪高、浪向、湧浪、海流與海溫",Icons.Rounded.Waves,C.blue,onMarine),
            Entry("日月與月相","月相、日月方位、日出日落與月出月沒",Icons.Rounded.DarkMode,C.indigo,onSky),
            Entry("星空與銀河","舉起手機對準天空，即時找星座、行星與銀河",Icons.Rounded.AutoAwesome,C.purple,onStars))),
        EntryGroup("時間與換算",listOf(Entry("碼錶","開始、暫停、分圈與重置",Icons.Rounded.Timer,C.orange,{onUtilityOpen();utility="碼錶"}),
            Entry("世界時鐘","五個城市，依時區自動處理夏令時間",Icons.Rounded.Public,C.graphite,{onUtilityOpen();utility="世界時鐘"}),
            Entry("氣象單位換算","溫度、風速、雨量、距離與氣壓",Icons.Rounded.SwapHoriz,C.mint,{onUtilityOpen();utility="氣象單位換算"})))
    )
    Box(Modifier.fillMaxSize()) {
    AdaptivePageFrame(Modifier.background(palette.background).imePadding(),maxContentWidth=1280.dp) {
    Column(Modifier.fillMaxSize().background(palette.background).statusBarsPadding().navigationBarsPadding()
        .appleBouncingScroll().verticalScroll(rememberScrollState()).padding(horizontal=16.dp).padding(top=18.dp,bottom=workspaceBottomPadding(120.dp)),
        verticalArrangement=Arrangement.spacedBy(18.dp)) {
        Column {
            Text("工具",color=palette.onSurface,fontSize=34.sp,fontWeight=FontWeight.Bold,letterSpacing=(-1).sp)
            Text("把每天要用的功能放在一起",color=palette.onSurfaceVariant,fontSize=14.sp)
        }
        Row(Modifier.fillMaxWidth().height(46.dp).clip(RoundedCornerShape(14.dp)).background(palette.surfaceVariant).padding(horizontal=12.dp),verticalAlignment=Alignment.CenterVertically) {
            Icon(Icons.Rounded.Search,null,tint=palette.onSurfaceVariant,modifier=Modifier.size(20.dp));Spacer(Modifier.width(8.dp))
            Box(Modifier.weight(1f)) {
                if(query.isBlank())Text("搜尋工具",color=palette.onSurfaceVariant,fontSize=16.sp)
                androidx.compose.foundation.text.BasicTextField(query,{query=it},singleLine=true,
                    textStyle=androidx.compose.ui.text.TextStyle(color=palette.onSurface,fontSize=16.sp),modifier=Modifier.fillMaxWidth())
            }
        }
        // Outside Taiwan the Taiwan-only services (中央氣象署, reservoirs, school closures, shelters, railways) are hidden.
        val taiwanOnly=setOf("中央氣象署警特報","颱風動向","降雨雷達","停班停課速查","水庫與水情警戒","避難收容處所","火車、高鐵與駕車模式")
        val here=io.atmos.weather.location.Region.taiwan
        val filtered=groups.map{group->group to group.entries.filter {(here||it.title !in taiwanOnly)&&(query.isBlank() || (io.atmos.weather.ui.I18n.t(it.title)+it.title+it.subtitle+io.atmos.weather.ui.I18n.t(it.subtitle)).contains(query.trim(),ignoreCase=true))}}
            .filter{it.second.isNotEmpty()}
        val count=filtered.sumOf{it.second.size}
        AdaptiveCardGrid(filtered.size,itemKey={filtered[it].first.title}) {index->
            val (group,shown)=filtered[index]
            Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
                Text(group.title,color=palette.onSurfaceVariant,fontSize=14.sp,modifier=Modifier.padding(horizontal=6.dp))
                IOSV25SettingsGroup {
                    shown.forEachIndexed {i,item ->IOSV25SettingsCell(item.title,"",item.icon,item.color,
                        last=i==shown.lastIndex,selected=LocalWorkspaceDetailTitle.current==item.title,onClick=item.action)}
                }
            }
        }
        if(count==0)Text("找不到符合的工具",color=palette.onSurfaceVariant,fontSize=15.sp)
    }
    }
    EverydayToolsSheet(utility,onDismiss={utility=null})
    }
}

/** The page of the settings that something outside them wants to open. */
internal object SettingsJump { var wanted by mutableStateOf<String?>(null) }

@Composable
fun AppGlassSettingsPage(appearance:WeatherAppearance,onAppearance:(WeatherAppearance)->Unit,
    automaticUpdates:Boolean,onUpdates:(Boolean)->Unit,onAdvanced:()->Unit,onDiagnostics:()->Unit,
    onLifestyle:()->Unit,onPushSettings:()->Unit,onUpdateCenter:()->Unit={},
    onWeatherAlarms:()->Unit={},onTyphoons:()->Unit={},onDetailVisibility:(Boolean)->Unit={},onAdvancedCategory:(String)->Unit={onAdvanced()},
    onBriefings:()->Unit={}) {
    val context=LocalContext.current
    val prefs=remember(context) { context.getSharedPreferences("thinn_settings",android.content.Context.MODE_PRIVATE) }
    var reduceMotion by remember { mutableStateOf(prefs.getBoolean("reduce_motion",false)) }
    var reduceTransparency by remember { mutableStateOf(prefs.getBoolean("reduce_transparency",false)) }
    var appearanceOpen by rememberSaveable { mutableStateOf(false) }
    var themeOpen by rememberSaveable {mutableStateOf(false)}
    var accessibilityOpen by rememberSaveable {mutableStateOf(false)}
    var surfacesOpen by rememberSaveable {mutableStateOf(false)}
    var islandOpen by rememberSaveable {mutableStateOf(false)}
    var languageOpen by rememberSaveable {mutableStateOf(false)}
    var unitOpen by rememberSaveable {mutableStateOf(false)}
    var sponsorOpen by rememberSaveable {mutableStateOf(false)}
    var dockOpen by rememberSaveable {mutableStateOf(false)}
    val dockDevice=LocalDevicePosture.current?.kind
    val showDockPosition=dockDevice==DeviceKind.TABLET||dockDevice==DeviceKind.FOLDABLE||
        (dockDevice==null&&LocalWorkspaceLayout.current.tablet)
    LaunchedEffect(showDockPosition){if(!showDockPosition)dockOpen=false}
    val dockPosition=rememberTabletDockPosition()
    var lastDetail by rememberSaveable {mutableStateOf("appearance")}
    val settingsScroll=rememberScrollState()
    val detailsVisible=themeOpen || appearanceOpen || accessibilityOpen || surfacesOpen || islandOpen || languageOpen || sponsorOpen || unitOpen || (dockOpen&&showDockPosition)
    SideEffect {onDetailVisibility(detailsVisible)}
    DisposableEffect(Unit) {onDispose {onDetailVisibility(false)}}
    androidx.activity.compose.BackHandler(enabled=detailsVisible) {appearanceOpen=false;themeOpen=false;accessibilityOpen=false;surfacesOpen=false;islandOpen=false;languageOpen=false;dockOpen=false;sponsorOpen=false;unitOpen=false}
    val appearanceContent:@Composable ()->Unit = {
        IOS27AppearancePage(onBack={appearanceOpen=false},advancedSettings={
            // 玻璃: a live preview card, then the three looks and the fine controls.
            Spacer(Modifier.height(6.dp))
            SettingsSectionTitle("玻璃")
            IOSV25SettingsGroup {
                var glassChoice by remember { mutableStateOf(prefs.getInt(GlassQuality.SETTING,0)) }
                Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
                    GlassPreviewArt(appearance.glassOpacity,appearance.glassFrost,appearance.edgeLight,reduceTransparency)
                    IOSSegmentedControl(listOf("自動","完整","省電"),glassChoice,{glassChoice=it;GlassQuality.choose(context,it)})
                }
                GlassDivider()
                GlassTrackingSlider("透明感",appearance.glassOpacity) { onAppearance(appearance.copy(glassOpacity=it)) }
                GlassTrackingSlider("霧化",appearance.glassFrost) { onAppearance(appearance.copy(glassFrost=it)) }
                GlassTrackingSlider("邊緣光",appearance.edgeLight) { onAppearance(appearance.copy(edgeLight=it)) }
            }
            // 動態: a springing ball shows speed and bounce as they are changed.
            Spacer(Modifier.height(6.dp))
            SettingsSectionTitle("動態")
            IOSV25SettingsGroup {
                Column(Modifier.padding(14.dp)) { MotionPreviewArt(appearance.liquidMotion,appearance.springiness,reduceMotion) }
                GlassTrackingSlider("速度",appearance.liquidMotion) { onAppearance(appearance.copy(liquidMotion=it)) }
                GlassTrackingSlider("彈性",appearance.springiness) { onAppearance(appearance.copy(springiness=it)) }
                GlassDivider()
                var highRefresh by remember { mutableStateOf(HighRefreshWindow.highRefresh(context)) }
                val activityView=androidx.compose.ui.platform.LocalView.current
                GlassToggle("最高更新率","",highRefresh) {
                    highRefresh=it; HighRefreshWindow.setHighRefresh(context,it)
                    (context as? android.app.Activity)?.let { a -> HighRefreshWindow.apply(a.window,a.window.decorView) } ?: HighRefreshWindow.apply(null,activityView)
                }
            }
            Spacer(Modifier.height(6.dp))
            SettingsSectionTitle("節慶")
            SettingsArt(SettingsArtKind.FESTIVAL)
            Spacer(Modifier.height(10.dp))
            IOSV25SettingsGroup { FestivalSettings(prefs) }
        })
    }
    // The values on the rows are read again when a detail page has closed and the page is back in front.
    var settingsRevision by remember{mutableIntStateOf(0)}
    LaunchedEffect(detailsVisible,DockHide.count){settingsRevision++}
    val palette=MaterialTheme.colorScheme
    var search by rememberSaveable {mutableStateOf("")}
    val match:(String)->Boolean={search.isBlank() || it.contains(search.trim(),ignoreCase=true)}
    val accessibilityContent:@Composable ()->Unit = {
        Column(Modifier.fillMaxSize().background(palette.background).statusBarsPadding().navigationBarsPadding()) {
            Box(Modifier.fillMaxWidth().height(58.dp).padding(horizontal=16.dp),contentAlignment=Alignment.Center) {
                IOS27RoundControl("‹",{accessibilityOpen=false},Modifier.align(Alignment.CenterStart))
                Text("輔助使用",fontSize=17.sp,fontWeight=FontWeight.SemiBold,color=palette.onSurface)
            }
            Column(Modifier.padding(16.dp)) {
                SettingsArt(SettingsArtKind.ACCESSIBILITY,Modifier.padding(bottom=14.dp),reduceMotion=reduceMotion,reduceTransparency=reduceTransparency)
                IOSV25SettingsGroup {
                    GlassToggle("減少動態效果","簡化轉場、掃光與位移",reduceMotion) {
                        reduceMotion=it;prefs.edit().putBoolean("reduce_motion",it).apply()
                    }
                    GlassDivider()
                    GlassToggle("降低透明度","以實色加強文字對比",reduceTransparency) {
                        reduceTransparency=it;prefs.edit().putBoolean("reduce_transparency",it).apply()
                    }
                }
            }
        }
    }
    AdaptivePageFrame(Modifier.background(palette.background).imePadding(),maxContentWidth=1280.dp) {
    WorkspaceSettingsStack(nested=detailsVisible,onBack={appearanceOpen=false;themeOpen=false;accessibilityOpen=false;surfacesOpen=false;islandOpen=false;languageOpen=false;dockOpen=false;sponsorOpen=false;unitOpen=false},
        modifier=Modifier.fillMaxSize(),root={
    Column(Modifier.fillMaxSize().background(palette.background).statusBarsPadding().navigationBarsPadding()) {
        // iOS Settings: a large title, the search field always under it, then inset groups.
        val titleCollapsed=settingsScroll.value>40
        Box(Modifier.fillMaxWidth().height(44.dp).padding(horizontal=16.dp),contentAlignment=Alignment.Center) {
            androidx.compose.animation.AnimatedVisibility(titleCollapsed,enter=androidx.compose.animation.fadeIn(),exit=androidx.compose.animation.fadeOut()) {
                Text("設定",fontSize=17.sp,fontWeight=FontWeight.SemiBold,color=palette.onSurface)
            }
        }
        if(titleCollapsed)Box(Modifier.fillMaxWidth().height(.5.dp).background(if(palette.background.red>.5f)
            ThinnDesignTokens.separatorLight else ThinnDesignTokens.separatorDark))
        Column(Modifier.fillMaxSize().appleBouncingScroll().verticalScroll(settingsScroll)
            .padding(horizontal=16.dp)) {
            Text("設定",fontSize=34.sp,lineHeight=41.sp,fontWeight=FontWeight.Bold,color=palette.onSurface,
                modifier=Modifier.padding(start=4.dp,bottom=10.dp).semantics{heading()})
            Row(Modifier.fillMaxWidth().height(38.dp).clip(RoundedCornerShape(10.dp))
                .background(palette.onSurface.copy(alpha=.07f)).padding(horizontal=10.dp),verticalAlignment=Alignment.CenterVertically) {
                Icon(Icons.Rounded.Search,null,Modifier.size(18.dp),tint=palette.onSurfaceVariant)
                Spacer(Modifier.width(6.dp))
                Box(Modifier.weight(1f)) {
                    if(search.isEmpty())Text("搜尋",fontSize=17.sp,color=palette.onSurfaceVariant)
                    androidx.compose.foundation.text.BasicTextField(search,{search=it},singleLine=true,
                        textStyle=androidx.compose.ui.text.TextStyle(color=palette.onSurface,fontSize=17.sp),
                        cursorBrush=androidx.compose.ui.graphics.SolidColor(palette.primary),
                        modifier=Modifier.fillMaxWidth().semantics{contentDescription=io.atmos.weather.ui.trd("搜尋設定")})
                }
                if(search.isNotEmpty())Box(Modifier.size(28.dp).clip(RoundedCornerShape(99.dp)).clickable{search=""},contentAlignment=Alignment.Center){
                    Icon(Icons.Rounded.Close,io.atmos.weather.ui.trd("清除搜尋"),Modifier.size(16.dp),tint=palette.onSurfaceVariant)
                }
            }
            Spacer(Modifier.height(22.dp))
            fun open(detail:String){appearanceOpen=false;themeOpen=false;accessibilityOpen=false;surfacesOpen=false;islandOpen=false;languageOpen=false;dockOpen=false;sponsorOpen=false;unitOpen=false
                lastDetail=detail
                when(detail){"appearance"->appearanceOpen=true;"theme"->themeOpen=true;"surfaces"->surfacesOpen=true;"island"->islandOpen=true
                    "language"->languageOpen=true;"dock"->dockOpen=true;"sponsor"->sponsorOpen=true;"unit"->unitOpen=true;else->accessibilityOpen=true}}
            // The search asked for one of these pages.
            LaunchedEffect(SettingsJump.wanted){SettingsJump.wanted?.let{SettingsJump.wanted=null;open(it)}}
            // Like the account card at the top of iOS Settings: supporting the app through Google Play.
            if(search.isEmpty()){
                io.atmos.weather.support.SponsorSettingsCard{open("sponsor")}
                Spacer(Modifier.height(22.dp))
            }
            // 26.1: sorted by what you want to do, one subject to a group, every group named, and each
            // row showing its present value: 一般 (the app itself), 通知與警報 (everything that can
            // alert you), 外觀與閱讀 (how it looks), 聲音與震動 (what you hear and feel), 桌面與生活,
            // 權限與系統. A setting lives in exactly one place.
            val haptic=remember(detailsVisible,settingsRevision){io.atmos.weather.haptics.HapticSettings.load(context)}
            val quakeFrom=remember(settingsRevision){io.atmos.weather.earthquake.SeismicDisplayFormat.symbol(io.atmos.weather.earthquake.SeismicAlertThreshold.chosen(context))}
            val categories=listOf(
                "一般" to listOf(
                    SettingsEntry("軟體更新",Icons.Rounded.SystemUpdate,IOSColors.gray,onUpdateCenter),
                    SettingsEntry("語言 · Language",Icons.Rounded.Translate,IOSColors.blue,{open("language")},"language"),
                    // One tap switches °C and °F everywhere: pages, widgets, notifications and voice.
                    SettingsEntry("溫度單位",Icons.Rounded.Thermostat,IOSColors.orange,{open("unit")},"unit",value=if(Temp.fahrenheit)"°F" else "°C"),
                    SettingsEntry("資料更新頻率",Icons.Rounded.Sync,IOSColors.teal,{onAdvancedCategory("資料")},
                        value="${remember(settingsRevision){prefs.getInt("refresh_minutes",io.atmos.weather.data.DataPace.WEATHER)}} 分鐘")),
                // Everything that can alert you. 地震設定 is the same page the 地震 tab's gear opens.
                "通知與警報" to listOf(
                    SettingsEntry("天氣提醒與通知",Icons.Rounded.NotificationsActive,IOSColors.red,onBriefings),
                    SettingsEntry("地震設定",Icons.Rounded.Sensors,IOSColors.orange,onPushSettings,value="$quakeFrom 級以上"),
                    SettingsEntry("天氣鬧鐘",Icons.Rounded.Alarm,IOSColors.indigo,onWeatherAlarms),
                    SettingsEntry("通知音效",Icons.Rounded.MusicNote,IOSColors.pink,{onAdvancedCategory("通知")}),
                    SettingsEntry("動態島與即時動態",Icons.Rounded.SmartButton,IOSColors.graphite,{open("island")},"island")),
                "外觀與閱讀" to listOfNotNull(
                    SettingsEntry("外觀",Icons.Rounded.LightMode,IOSColors.blue,{open("appearance")},"appearance"),
                    SettingsEntry("主題顏色",Icons.Rounded.Palette,IOSColors.cyan,{open("theme")},"theme"),
                    SettingsEntry("字體與閱讀",Icons.Rounded.TextFields,IOSColors.indigo,{onAdvancedCategory("外觀")},value="${(appearance.fontScale*100).toInt()}%"),
                    SettingsEntry("輔助使用",Icons.Rounded.AccessibilityNew,IOSColors.blue,{open("accessibility")},"accessibility"),
                    if(showDockPosition)SettingsEntry("平板 Dock 位置",Icons.Rounded.Dock,IOSColors.gray,{open("dock")},"dock",value=dockPosition.title) else null),
                "聲音與震動" to listOf(
                    SettingsEntry("環境音與音樂",Icons.Rounded.VolumeUp,IOSColors.pink,{onAdvancedCategory("聲音")}),
                    SettingsEntry("震動回饋",Icons.Rounded.Vibration,IOSColors.purple,{onAdvancedCategory("觸覺")},
                        value=if(!haptic.enabled)"關閉" else if(haptic.strong)"超強" else "${(haptic.master*100).toInt()}%")),
                "桌面與生活" to listOf(
                    SettingsEntry("小工具",Icons.Rounded.Widgets,IOSColors.indigo,{open("surfaces")},"surfaces"),
                    SettingsEntry("穿搭與生活偏好",Icons.Rounded.Checkroom,IOSColors.green,onLifestyle)),
                "權限與系統" to listOf(
                    SettingsEntry("權限與系統健康",Icons.Rounded.PanTool,IOSColors.green,onDiagnostics))
            )
            val filtered=categories.map{(title,rows)->title to rows.filter{match(it.title)}}.filter{it.second.isNotEmpty()}
            val resultCount=filtered.sumOf{it.second.size}
            AdaptiveCardGrid(filtered.size,itemKey={filtered[it].first}) {index->
                val (title,shown)=filtered[index]
                Column {
                    if(title.isNotEmpty())Text(title,fontSize=14.sp,color=palette.onSurfaceVariant,modifier=Modifier.padding(start=16.dp,bottom=7.dp))
                    IOSV25SettingsGroup {
                        shown.forEachIndexed {index,row ->IOSV25SettingsCell(row.title,"",row.icon,row.color,
                            trailing=row.value,last=index==shown.lastIndex,selected=LocalWorkspaceDetailTitle.current==row.title||
                                (detailsVisible&&row.detail!=null&&row.detail==lastDetail),
                            onClick={if(row.detail==null){appearanceOpen=false;themeOpen=false;accessibilityOpen=false;surfacesOpen=false;islandOpen=false;languageOpen=false;dockOpen=false;sponsorOpen=false;unitOpen=false};row.action()})}
                    }
                    Spacer(Modifier.height(28.dp))
                }
            }
            if(resultCount==0 && search.isNotBlank())Text("找不到符合的設定",fontSize=15.sp,color=palette.onSurfaceVariant,modifier=Modifier.padding(16.dp))
            Spacer(Modifier.height(22.dp))
            Text("thinn-khì ${io.atmos.weather.BuildConfig.VERSION_NAME}",color=palette.onSurfaceVariant,fontSize=14.sp,
                modifier=Modifier.fillMaxWidth(),textAlign=androidx.compose.ui.text.style.TextAlign.Center)
            Spacer(Modifier.height(workspaceBottomPadding(if(LocalWorkspaceLayout.current.tablet)24.dp else 120.dp)))
        }
    }},detail={AdaptivePageFrame(maxContentWidth=760.dp){when(lastDetail){"theme"->ThemeColorPage{themeOpen=false};"appearance"->appearanceContent();"surfaces"->WidgetSettingsPage{surfacesOpen=false};"island"->IslandSettingsPage{islandOpen=false};"language"->LanguagePage{languageOpen=false};"unit"->TemperatureUnitPage{unitOpen=false};"dock"->TabletDockSettingsPage{dockOpen=false};"sponsor"->io.atmos.weather.support.SponsorPage{sponsorOpen=false;unitOpen=false};else->accessibilityContent()}}})
    }
}
private data class SettingsEntry(val title:String,val icon:androidx.compose.ui.graphics.vector.ImageVector,
    val color:Color,val action:()->Unit,val detail:String?=null,/** The present value, shown at the end of the row. */val value:String="")

/** One festival to preview: its colours, its symbol and its name; pressing sinks it like a key. */
@Composable private fun FestivalTile(f:io.atmos.weather.festival.Festival,on:Boolean,onClick:()->Unit) {
    val (icon,colors)=when(f) {
        io.atmos.weather.festival.Festival.NEW_YEAR,io.atmos.weather.festival.Festival.NEW_YEARS_EVE->Icons.Rounded.Celebration to listOf(Color(0xFF231546),Color(0xFF6A3FD0))
        io.atmos.weather.festival.Festival.LUNAR_NEW_YEAR->Icons.Rounded.AutoAwesome to listOf(Color(0xFFB3121F),Color(0xFFFF5A3D))
        io.atmos.weather.festival.Festival.LANTERN->Icons.Rounded.Lightbulb to listOf(Color(0xFFC2410C),Color(0xFFFFB04D))
        io.atmos.weather.festival.Festival.VALENTINE,io.atmos.weather.festival.Festival.QIXI->Icons.Rounded.Favorite to listOf(Color(0xFFD81B60),Color(0xFFFF8FB4))
        io.atmos.weather.festival.Festival.CHILDREN->Icons.Rounded.ChildCare to listOf(Color(0xFF0A84FF),Color(0xFF7FD4FF))
        io.atmos.weather.festival.Festival.QINGMING->Icons.Rounded.Spa to listOf(Color(0xFF1E7A4C),Color(0xFF8EE3A8))
        io.atmos.weather.festival.Festival.MOTHERS_DAY->Icons.Rounded.LocalFlorist to listOf(Color(0xFFE0365F),Color(0xFFFFB3C6))
        io.atmos.weather.festival.Festival.DRAGON_BOAT->Icons.Rounded.Rowing to listOf(Color(0xFF0F766E),Color(0xFF5EEAD4))
        io.atmos.weather.festival.Festival.FATHERS_DAY->Icons.Rounded.Man to listOf(Color(0xFF1D4ED8),Color(0xFF93C5FD))
        io.atmos.weather.festival.Festival.GHOST_FESTIVAL->Icons.Rounded.Nightlight to listOf(Color(0xFF3B2A6B),Color(0xFF8B7BD8))
        io.atmos.weather.festival.Festival.MID_AUTUMN->Icons.Rounded.Brightness3 to listOf(Color(0xFF1E2A55),Color(0xFFFFC94D))
        io.atmos.weather.festival.Festival.TEACHERS_DAY->Icons.Rounded.School to listOf(Color(0xFF7C3AED),Color(0xFFC4B5FD))
        io.atmos.weather.festival.Festival.NATIONAL_DAY->Icons.Rounded.Flag to listOf(Color(0xFFB91C1C),Color(0xFF2563EB))
        io.atmos.weather.festival.Festival.HALLOWEEN->Icons.Rounded.Pets to listOf(Color(0xFF1C1917),Color(0xFFF97316))
        io.atmos.weather.festival.Festival.WINTER_SOLSTICE->Icons.Rounded.AcUnit to listOf(Color(0xFF0E7490),Color(0xFFBAE6FD))
        io.atmos.weather.festival.Festival.CHRISTMAS->Icons.Rounded.Park to listOf(Color(0xFF14532D),Color(0xFFDC2626))
    }
    val source=remember{androidx.compose.foundation.interaction.MutableInteractionSource()}
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if(pressed) .94f else 1f,spring(.6f,700f),label="festival-tile")
    val ring by animateFloatAsState(if(on) 1f else 0f,spring(.8f,400f),label="festival-on")
    Column(Modifier.width(92.dp).graphicsLayer{scaleX=scale;scaleY=scale}
        .clickable(source,null,onClickLabel=if(on)"停止預覽" else "預覽 ${f.label}",onClick=onClick),horizontalAlignment=Alignment.CenterHorizontally) {
        Box(Modifier.size(84.dp).drawBehind{
            if(ring>0f) drawRoundRect(colors[1].copy(alpha=.55f*ring),topLeft=Offset(-4.dp.toPx(),-4.dp.toPx()),
                size=androidx.compose.ui.geometry.Size(size.width+8.dp.toPx(),size.height+8.dp.toPx()),cornerRadius=androidx.compose.ui.geometry.CornerRadius(26.dp.toPx()),
                style=androidx.compose.ui.graphics.drawscope.Stroke(2.5.dp.toPx()))
        }.clip(RoundedCornerShape(22.dp)).background(Brush.linearGradient(colors))
            .drawBehind{drawRect(Brush.verticalGradient(listOf(Color.White.copy(alpha=.3f),Color.Transparent),0f,size.height*.55f))},contentAlignment=Alignment.Center) {
            io.atmos.weather.ui.MorphIcon(if(on) Icons.Rounded.Stop else icon,null,tint=Color.White,modifier=Modifier.size(36.dp))
        }
        Text(f.label,fontSize=14.sp,color=MaterialTheme.colorScheme.onSurface,maxLines=1,modifier=Modifier.padding(top=6.dp),
            fontWeight=if(on) FontWeight.SemiBold else null)
    }
}

/** 節慶彩蛋: on/off, sounds, and a one-minute preview of any festival. */
@Composable private fun FestivalSettings(prefs:android.content.SharedPreferences) {
    var effects by remember { mutableStateOf(prefs.getBoolean(io.atmos.weather.festival.FestivalDirector.SETTING,true)) }
    var sound by remember { mutableStateOf(prefs.getBoolean(io.atmos.weather.festival.FestivalSound.SETTING,true)) }
    GlassToggle("節慶彩蛋","",effects) {
        effects=it; prefs.edit().putBoolean(io.atmos.weather.festival.FestivalDirector.SETTING,it).apply()
        if(!it) io.atmos.weather.festival.FestivalDirector.stopPreview()
    }
    GlassDivider()
    GlassToggle("節慶音效","",sound) {
        sound=it; prefs.edit().putBoolean(io.atmos.weather.festival.FestivalSound.SETTING,it).apply()
    }
    if(effects) {
        GlassDivider()
        Text("預覽",fontSize=15.sp,color=MaterialTheme.colorScheme.onSurfaceVariant,modifier=Modifier.padding(start=16.dp,top=12.dp,bottom=8.dp))
        // One scrolling row of small picture tiles, one per festival; the playing one glows.
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(start=14.dp,end=14.dp,bottom=14.dp),
            horizontalArrangement=Arrangement.spacedBy(10.dp)) {
            io.atmos.weather.festival.Festival.entries.forEach { f ->
                val on=io.atmos.weather.festival.FestivalDirector.preview?.festival==f
                FestivalTile(f,on) { if(on) io.atmos.weather.festival.FestivalDirector.stopPreview() else io.atmos.weather.festival.FestivalDirector.startPreview(f) }
            }
        }
    }
}

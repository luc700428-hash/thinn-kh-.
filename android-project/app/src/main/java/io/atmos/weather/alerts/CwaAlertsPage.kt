package io.atmos.weather.alerts

import io.atmos.weather.ui.iosAppearNext

import android.annotation.SuppressLint
import android.os.Build
import android.view.ContextThemeWrapper
import android.webkit.*
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewFeature
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.material.icons.rounded.*
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import io.atmos.weather.ui.*
import io.atmos.weather.ui.AppText as Text
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable fun CwaAlertsPage(initialTitle:String?=null,initialUrl:String?=null,
    initialHazards:List<CwaCountyHazard> = emptyList(),initialNotices:List<CwaWarning> = emptyList(),onClose:()->Unit) {
    // A report has its own official page, not a weather-warning county map.
    initialUrl?.takeIf{CwaOfficialPages.allowed(it)&&CwaWarningTitles.earthquakeReport(initialTitle.orEmpty(),it)}?.let {
        OfficialCwaPage(it,onClose)
        return
    }
    var result by remember{mutableStateOf<CwaBulletinsResult?>(null)}
    var notices by remember{mutableStateOf(initialNotices)}
    var refresh by remember{mutableIntStateOf(0)}
    var loading by remember{mutableStateOf(true)}
    var national by remember{mutableStateOf<CwaNationalWarnings?>(null)}
    var clock by remember{mutableStateOf(Instant.now())}
    var checked by remember{mutableStateOf(Instant.now())}
    val lifecycle=LocalLifecycleOwner.current
    var selected by remember{mutableStateOf(initialTitle)}
    var officialPage by remember{mutableStateOf<String?>(null)}
    LaunchedEffect(refresh) {
        loading=true
        try {coroutineScope {
            launch{result=CwaBulletins.fetch(refresh>0)}
            launch{national=CwaNationalWarningFeed.fetch(refresh>0)}
            launch{val recent=CwaWarningFeed.fetchNational();if(recent.checkSucceeded)notices=recent.warnings}
        }}finally{loading=false;checked=Instant.now();clock=checked}
    }
    LaunchedEffect(lifecycle){lifecycle.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
        while(isActive){clock=Instant.now();if(clock.epochSecond-checked.epochSecond>=300)refresh++;delay(30000)}
    }}
    BackHandler(officialPage!=null||selected!=null){if(officialPage!=null)officialPage=null else selected=null}
    val root:@Composable ()->Unit={
        CwaAlertsContent(result,notices,initialHazards,loading,selected,
            onSelect={selected=it},onRetry={refresh++},onBack={if(selected!=null)selected=null else onClose()},
            onOfficial={title->officialPage=initialUrl?.takeIf{selected==initialTitle && CwaOfficialPages.allowed(it)}
                ?:CwaOfficialPages.forTitle(title,notices)},now=clock,national=national)
    }
    var retained by remember{mutableStateOf(CwaOfficialPages.overview)}
    officialPage?.let{retained=it}
    AppleParallaxStack(officialPage!=null,{officialPage=null},Modifier.fillMaxSize(),root) {
        OfficialCwaPage(retained){officialPage=null}
    }
}

@Composable internal fun CwaAlertsContent(result:CwaBulletinsResult?,notices:List<CwaWarning>,
    hazards:List<CwaCountyHazard>,loading:Boolean,selected:String?,onSelect:(String)->Unit,
    onRetry:()->Unit,onBack:()->Unit,onOfficial:(String)->Unit,now:Instant=Instant.now(),national:CwaNationalWarnings?=null) {
    val p=MaterialTheme.colorScheme
    val date=DateTimeFormatter.ofPattern("MM/dd HH:mm").withZone(ZoneId.of("Asia/Taipei"))
    val bulletins=result?.bulletins.orEmpty()
    val bulletin=bulletins.filter{selected!=null&&CwaWarningTitles.matches(selected,it.title)}
        .maxWithOrNull(compareBy<CwaBulletin>{it.updatedAt}.thenBy{it.issuedAt}.thenBy{it.cancelled})
    val weatherNotices=notices.filter{CwaWarningTitles.weatherNotice(it.title,it.link)}
    val notice=weatherNotices.filter{selected!=null&&CwaWarningTitles.matches(selected,it.title)}.maxByOrNull{it.issuedAt}
    val mapState=CwaWarningMapState.build(national,bulletins,hazards,selected,now)
    Column(Modifier.fillMaxSize().background(p.background).statusBarsPadding().navigationBarsPadding()) {
        IOSSettingsHeader(if(selected==null)"中央氣象署警特報" else "警特報詳情",onBack)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal=18.dp)
            .padding(top=12.dp,bottom=132.dp),verticalArrangement=Arrangement.spacedBy(14.dp)) {
            if(loading)Text("正在更新中央氣象署公告…",color=p.onSurfaceVariant,fontSize=14.sp)
            if(result?.failed==true) GlassSurface(Modifier.iosAppearNext()) {
                Text(if(result.cached)"更新未完成，顯示先前取得的公告；請核對有效時間。" else "官方公告尚未載入，請重試。未載入不代表沒有警報。",color=p.onSurface)
                Spacer(Modifier.height(10.dp))
                GlassTextButton(onRetry,busy=loading){Text("重新取得公告")}
            }
            if(selected==null) {
                // r62: a colour summary first, the map, then one card per warning with its own colour and symbol.
                val all=result?.bulletins.orEmpty()
                val activeCount=all.count{!it.cancelled&&it.active(now)}
                val upcomingCount=all.count{!it.cancelled&&it.upcoming(now)}
                WarningsHero(activeCount,upcomingCount,loading&&result==null,result?.checkedAt?.let{"最後查詢 ${date.format(it)}"})
                CwaWarningMapCard(mapState,null)
                all.forEach {b->
                    val state=when{b.cancelled->WarningState.ENDED;b.upcoming(now)->WarningState.UPCOMING;b.active(now)->WarningState.ACTIVE;else->WarningState.UNKNOWN}
                    WarningCard(b.title,b.areas.joinToString("、"),"${date.format(b.issuedAt)} 發布",state){onSelect(b.title)}
                }
                val missing=hazards.filter{h->result?.bulletins.orEmpty().none{it.title.contains(h.phenomenon)}}
                missing.distinctBy{it.title}.forEach{h->WarningCard(h.title,h.county,null,WarningState.ACTIVE){onSelect(h.title)}}
                if(weatherNotices.isNotEmpty()) {
                    Text("近期官方公告",color=p.onSurface,fontSize=20.sp,fontWeight=FontWeight.SemiBold)
                    Text("可能包含更新或解除訊息，請核對原文。",color=p.onSurfaceVariant,fontSize=14.sp)
                    weatherNotices.forEach{n->WarningCard(n.title,"",date.format(n.issuedAt),WarningState.NOTICE){onSelect(n.title)}}
                }
                GlassOutlinedButton({onOfficial("")},modifier=Modifier.fillMaxWidth()){Text("在 App 內查看官方警報總覽")}
            } else {
                val header=(hazards+national?.hazards.orEmpty()).firstOrNull{CwaWarningTitles.matches(selected,it.title)}
                val title=bulletin?.title?:header?.title?:CwaWarningTitles.display(selected)
                val issued=bulletin?.issuedAt?:notice?.issuedAt?:header?.issuedAt
                val starts=bulletin?.startsAt?:header?.startsAt
                val expires=bulletin?.expiresAt?:header?.expiresAt
                val cancelled=bulletin?.cancelled==true || notice?.let{n->listOf("解除","取消").any{it in n.title} &&
                    (bulletin==null||!n.issuedAt.isBefore(bulletin.updatedAt))}==true
                GlassSurface(Modifier.iosAppearNext()) {
                    Text(title,modifier=Modifier.fillMaxWidth(),color=p.onSurface,fontSize=24.sp,lineHeight=34.sp,fontWeight=FontWeight.Bold)
                    issued?.let{Text("官方發布 ${date.format(it)}",modifier=Modifier.fillMaxWidth(),color=p.onSurfaceVariant,fontSize=15.sp,lineHeight=23.sp)}
                    if(bulletin==null&&header!=null)Text("以下時段為 ${CwaWarningGeography.county(header.county)} 的縣市資料",color=p.onSurfaceVariant,fontSize=14.sp)
                    Text(when {
                        cancelled->"此公告已解除／取消"
                        expires!=null&&!now.isBefore(expires)->"此公告已超過有效時間"
                        starts!=null&&now.isBefore(starts)->"已發布 · 預告時段，尚未生效"
                        bulletin?.active(now)==true||header!=null->"目前生效"
                        else->"官方近期公告 · 有效狀態待確認"
                    },modifier=Modifier.fillMaxWidth(),color=p.onSurface,fontSize=16.sp,lineHeight=24.sp,fontWeight=FontWeight.SemiBold)
                    starts?.let{Text("開始時間 ${date.format(it)}",modifier=Modifier.fillMaxWidth(),color=p.onSurface,fontSize=15.sp,lineHeight=23.sp)}
                    expires?.let{Text("有效至 ${date.format(it)}"+(if(!now.isBefore(it))" · 已超過有效時間" else ""),modifier=Modifier.fillMaxWidth(),color=p.onSurface,fontSize=15.sp,lineHeight=23.sp)}
                    if(starts!=null||expires!=null)Text("以上時間均為臺灣時間",color=p.onSurfaceVariant,fontSize=14.sp)
                    if(bulletin?.areas?.isNotEmpty()==true) {
                        Spacer(Modifier.height(12.dp));Text("警戒地區",color=p.onSurface,fontWeight=FontWeight.SemiBold)
                        Text(bulletin.areas.joinToString("、"),modifier=Modifier.fillMaxWidth(),color=p.onSurface,fontSize=16.sp,lineHeight=25.sp)
                    } else if(mapState.titles.isNotEmpty()) {
                        Spacer(Modifier.height(12.dp));Text("公告涉及縣市",color=p.onSurface,fontWeight=FontWeight.SemiBold)
                        Text(mapState.titles.keys.joinToString("、"),color=p.onSurface,fontSize=16.sp,lineHeight=25.sp)
                    }
                }
                if(!CwaWarningTitles.earthquakeReport(selected)) {
                    if(mapState.complete||mapState.titles.isNotEmpty()||mapState.expiredSelection)CwaWarningMapCard(
                        if(cancelled)mapState.copy(titles=emptyMap(),upcoming=emptyMap(),expiredSelection=true) else mapState,title)
                    else Text("警戒範圍資料暫未取得；下方保留已載入的官方文字。",color=p.onSurfaceVariant,fontSize=15.sp)
                }
                GlassSurface(Modifier.iosAppearNext()) {
                    Text(if(bulletin!=null)"官方公告全文" else "官方公告摘要",color=p.onSurface,fontSize=19.sp,fontWeight=FontWeight.SemiBold)
                    Spacer(Modifier.height(12.dp))
                    if(bulletin!=null) SelectionContainer {
                        Text(bulletin.text,modifier=Modifier.fillMaxWidth(),color=p.onSurface,fontSize=17.sp,lineHeight=28.sp)
                    } else if(notice?.summary?.isNotBlank()==true)SelectionContainer {
                        Text(notice.summary,modifier=Modifier.fillMaxWidth(),color=p.onSurface,fontSize=17.sp,lineHeight=28.sp)
                    } else Text("尚未取得公告內容。",color=p.onSurfaceVariant,fontSize=16.sp)
                }
                GlassButton({onOfficial(title)},modifier=Modifier.fillMaxWidth()){Text("官方完整頁面")}
            }
            if(!loading)GlassTextButton(onRetry){Text("更新警特報")}
        }
    }
}

/** The official site stays inside the app. No Intent/UriHandler, JS bridge or file access. */
@SuppressLint("SetJavaScriptEnabled")
@Suppress("DEPRECATION")
@Composable internal fun OfficialCwaPage(url:String,onClose:()->Unit) {
    val p=MaterialTheme.colorScheme
    val dark=p.background.red<.5f
    val textZoom=(androidx.compose.ui.platform.LocalDensity.current.fontScale*100).toInt().coerceIn(100,180)
    var page by remember{mutableStateOf<WebView?>(null)}
    var error by remember{mutableStateOf<String?>(null)}
    var progress by remember{mutableIntStateOf(0)}
    var rendererLost by remember{mutableStateOf(false)}
    var browserGeneration by remember{mutableIntStateOf(0)}
    BackHandler {if(page?.canGoBack()==true)page?.goBack() else onClose()}
    DisposableEffect(Unit){onDispose{page?.stopLoading();page?.destroy();page=null}}
    Column(Modifier.fillMaxSize().background(p.background).statusBarsPadding().navigationBarsPadding().padding(bottom=96.dp)) {
        IOSSettingsHeader("中央氣象署官方資訊",onClose)
        if(progress<100)IOSLinearProgressIndicator(modifier=Modifier.fillMaxWidth())
        error?.let{message->Column(Modifier.padding(16.dp)) {
            Text(message,color=p.onSurface)
            GlassTextButton({error=null;if(rendererLost){rendererLost=false;browserGeneration++}else page?.reload()}){Text("重新載入官方頁面")}
        }}
        key(dark,browserGeneration) {
        AndroidView(modifier=Modifier.weight(1f).fillMaxWidth(),factory={context->
            WebView(ContextThemeWrapper(context,if(dark)android.R.style.Theme_Material_NoActionBar else android.R.style.Theme_Material_Light_NoActionBar)).apply {
                page=this
                settings.javaScriptEnabled=true;settings.domStorageEnabled=true
                settings.allowFileAccess=false;settings.allowContentAccess=false
                settings.mixedContentMode=WebSettings.MIXED_CONTENT_NEVER_ALLOW
                settings.setSupportZoom(true);settings.builtInZoomControls=true;settings.displayZoomControls=false
                settings.setSupportMultipleWindows(false);settings.javaScriptCanOpenWindowsAutomatically=false
                settings.safeBrowsingEnabled=true
                webViewClient=object:WebViewClient() {
                    override fun shouldOverrideUrlLoading(view:WebView,request:WebResourceRequest):Boolean {
                        if(!CwaOfficialPages.allowed(request.url.toString())) {
                            if(request.isForMainFrame)error="此連結不是氣象署官方頁面，已留在 App 內。"
                            return true
                        };return false
                    }
                    override fun onReceivedError(view:WebView,request:WebResourceRequest,e:WebResourceError) {
                        if(request.isForMainFrame)error="官方頁面連線未完成，請重試。"
                    }
                    override fun onReceivedHttpError(view:WebView,request:WebResourceRequest,response:WebResourceResponse) {
                        if(request.isForMainFrame)error="官方頁面暫時無法提供，原公告與已載入資訊仍保留。"
                    }
                    override fun onRenderProcessGone(view:WebView,detail:RenderProcessGoneDetail):Boolean {
                        (view.parent as? android.view.ViewGroup)?.removeView(view)
                        view.destroy();if(page===view)page=null
                        rendererLost=true;error="官方圖表顯示程序已停止，可重新載入；公告文字仍保留。"
                        return true
                    }
                }
                webChromeClient=object:WebChromeClient(){override fun onProgressChanged(v:WebView,value:Int){progress=value}}
                if(CwaOfficialPages.allowed(url))loadUrl(url)
            }
        },onRelease={view->
            if(page===view)page=null
            runCatching{view.stopLoading();view.destroy()}
        },update={view->
            if(!rendererLost) {
                view.setBackgroundColor(p.background.toArgb())
                view.settings.textZoom=textZoom
                try {
                    if(WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING))
                        WebSettingsCompat.setAlgorithmicDarkeningAllowed(view.settings,dark)
                }catch(_:UnsupportedOperationException) {
                    // Some WebView providers advertise the optional feature but cannot apply it.
                    // Keep the official report usable with its own colours.
                }
            }
        })
        }
    }
}


internal enum class WarningState(val label:String,val color:Color) {
    ACTIVE("目前生效",Color(0xFFFF453A)),UPCOMING("預告時段",Color(0xFFFF9F0A)),ENDED("已解除／取消",Color(0xFF8E8E93)),
    UNKNOWN("請核對有效時間",Color(0xFF5E5CE6)),NOTICE("官方公告",Color(0xFF0A84FF))
}

/** The symbol for a warning, from the words in its title. */
private fun warningIcon(title:String)=when {
    "颱風" in title->androidx.compose.material.icons.Icons.Rounded.Cyclone
    "雷" in title->androidx.compose.material.icons.Icons.Rounded.Thunderstorm
    "雨" in title->androidx.compose.material.icons.Icons.Rounded.Umbrella
    "風" in title->androidx.compose.material.icons.Icons.Rounded.Air
    "高溫" in title||"熱" in title->androidx.compose.material.icons.Icons.Rounded.Thermostat
    "低溫" in title||"寒" in title||"冷" in title||"雪" in title->androidx.compose.material.icons.Icons.Rounded.AcUnit
    "霧" in title->androidx.compose.material.icons.Icons.Rounded.Cloud
    "浪" in title||"潮" in title->androidx.compose.material.icons.Icons.Rounded.Waves
    else->androidx.compose.material.icons.Icons.Rounded.Warning
}

@Composable private fun WarningsHero(active:Int,upcoming:Int,loading:Boolean,checked:String?) {
    val calm=active==0&&upcoming==0
    val colors=when{loading->listOf(Color(0xFF3A4654),Color(0xFF66788C));active>0->listOf(Color(0xFF8E1420),Color(0xFFE0453A));
        upcoming>0->listOf(Color(0xFF8A4B00),Color(0xFFE6961E));else->listOf(Color(0xFF1C6B52),Color(0xFF3FAE84))}
    Column(Modifier.fillMaxWidth().clip(androidx.compose.foundation.shape.RoundedCornerShape(30.dp))
        .background(androidx.compose.ui.graphics.Brush.linearGradient(colors)).padding(20.dp)) {
        Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically) {
            Box(Modifier.size(56.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(18.dp)).background(Color.White.copy(alpha=.16f)),
                contentAlignment=androidx.compose.ui.Alignment.Center) {
                androidx.compose.material3.Icon(if(calm&&!loading)androidx.compose.material.icons.Icons.Rounded.CheckCircle else androidx.compose.material.icons.Icons.Rounded.Warning,
                    null,tint=Color.White,modifier=Modifier.size(32.dp))
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(when{loading->"正在更新";calm->"目前沒有生效的警特報";else->"$active 則生效中"},color=Color.White,fontSize=22.sp,fontWeight=FontWeight.Bold)
                Text(when{loading->"中央氣象署公告";upcoming>0->"另有 $upcoming 則預告";else->checked?:""},color=Color.White.copy(alpha=.85f),fontSize=14.sp)
            }
        }
    }
}

@Composable private fun WarningCard(title:String,areas:String,time:String?,state:WarningState,onOpen:()->Unit) {
    val p=MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().iosJellyPress().clip(androidx.compose.foundation.shape.RoundedCornerShape(22.dp)).background(p.surface)
        .border(1.dp,state.color.copy(alpha=if(state==WarningState.ACTIVE).6f else .3f),androidx.compose.foundation.shape.RoundedCornerShape(22.dp))
        .clickable(onClickLabel="查看 $title",onClick=onOpen).padding(14.dp),verticalAlignment=androidx.compose.ui.Alignment.CenterVertically) {
        Box(Modifier.size(46.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(15.dp))
            .background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(state.color,state.color.copy(alpha=.7f)))),
            contentAlignment=androidx.compose.ui.Alignment.Center) {
            androidx.compose.material3.Icon(warningIcon(title),null,tint=Color.White,modifier=Modifier.size(26.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(state.label,color=state.color,fontSize=14.sp,fontWeight=FontWeight.SemiBold)
            Text(title,color=p.onSurface,fontSize=17.sp,lineHeight=23.sp,fontWeight=FontWeight.SemiBold)
            if(areas.isNotBlank())Text(areas,color=p.onSurfaceVariant,fontSize=14.sp,maxLines=2,lineHeight=19.sp)
            time?.let{Text(it,color=p.onSurfaceVariant,fontSize=14.sp)}
        }
        androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Rounded.ChevronRight,null,tint=p.onSurfaceVariant)
    }
}

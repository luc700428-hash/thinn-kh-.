package io.atmos.weather.ui

import androidx.compose.ui.graphics.toArgb

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Surface
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.material3.LocalContentColor
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.*

/**
 * Display refresh. r132: every window of the app (activity, full-screen pages, sheets, popups and
 * SurfaceViews) asks the display for its highest refresh rate at the current resolution, and on
 * Android 15+ every view votes for that rate too, so animation, scrolling, the radar and the
 * satellite pictures run at 120/144/165 Hz wherever the panel offers it. 高更新率 in 外觀 is on by
 * default (a new setting key, so an old "off" from the r107 default does not carry over); the map
 * pages ask for the top rate even when it is off.
 */
internal object HighRefreshWindow {
    @Volatile private var high:Boolean?=null
    fun highRefresh(ctx:Context):Boolean = high ?: ctx.getSharedPreferences("thinn_settings",0).getBoolean(PREF,true).also { high=it }
    fun setHighRefresh(ctx:Context,on:Boolean) { high=on; DecorFrames.preferTopRate(on); ctx.getSharedPreferences("thinn_settings",0).edit().putBoolean(PREF,on).apply() }
    const val PREF="high_refresh_rate_v2"
    private fun clear(view:View) {
        if(Build.VERSION.SDK_INT<35)return
        if(viewVotes.remove(view)!=null)view.setRequestedFrameRate(View.REQUESTED_FRAME_RATE_CATEGORY_DEFAULT)
        if(view is ViewGroup)for(i in 0 until view.childCount)clear(view.getChildAt(i))
    }
    private fun update(params:WindowManager.LayoutParams,chosen:RefreshRatePolicy.Mode?):Boolean {
        val hz=chosen?.hz?:RefreshRatePolicy.FALLBACK_HZ;val mode=chosen?.id?:0
        if(params.preferredRefreshRate==hz&&params.preferredDisplayModeId==mode)return false
        params.preferredRefreshRate=hz;params.preferredDisplayModeId=mode;return true
    }
    private val viewVotes=java.util.WeakHashMap<View,Float>()
    private fun requestViews(view:View,hz:Float) {
        if(Build.VERSION.SDK_INT<35)return
        if(viewVotes[view]!=hz) {
            viewVotes[view]=hz
            view.setRequestedFrameRate(hz)
        }
        // Layout may add a SurfaceView or dialog child after the first vote.
        // Visit new children without resending the vote to every existing view.
        if(view is ViewGroup)for(i in 0 until view.childCount)requestViews(view.getChildAt(i),hz)
    }
    /** The display's highest mode at its current resolution (what every window asks for). */
    fun topMode(view:View):RefreshRatePolicy.Mode? {
        // A window that is only just coming has no display of its own yet; it opens on that of the page below it.
        val display=view.display?:runCatching{view.context.display}.getOrNull()?:return null
        @Suppress("DEPRECATION")
        val active=display.mode?:return null
        return RefreshRatePolicy.choose(display.supportedModes.map {
            RefreshRatePolicy.Mode(it.modeId,it.physicalWidth,it.physicalHeight,it.refreshRate)
        },active.physicalWidth,active.physicalHeight)
    }
    /**
     * The rate every window, view and SurfaceView asks for. r142: when the display lists no mode at
     * its current resolution, the window asked for FALLBACK_HZ while the views asked for the display's
     * current rate (often 60 while idle), so they disagreed and held the views at 60. Both now ask
     * for the same top rate; the system takes the closest rate the panel can run.
     */
    fun topHz(view:View):Float = topMode(view)?.hz ?: RefreshRatePolicy.FALLBACK_HZ
    /** Pages that must always run at the top rate (radar, satellite, weather motion) while shown. */
    private var motionVotes=0
    fun motion(view:View,on:Boolean) {
        motionVotes=(motionVotes+if(on)1 else -1).coerceAtLeast(0)
        val window=(view.parent as? DialogWindowProvider)?.window?:view.context.activity()?.window
        runCatching{apply(window,view)}
    }
    /** Views that joined a window which has already asked (a map, a world in 3D) ask for the same rate; those that have asked are left alone. */
    fun joined(view:View){if(Build.VERSION.SDK_INT>=35)viewVotes[view]?.let{hz->requestViews(view,hz)}}
    /** A view that came after its window had asked (a TextureView): it and its window ask again. */
    fun vote(view:View){runCatching{apply(null,view)}}
    fun apply(window:Window?,view:View) {
        if(!highRefresh(view.context)&&motionVotes==0) {
            window?.let {
                val params=it.attributes
                if(update(params,RefreshRatePolicy.Mode(0,0,0,0f)))it.attributes=params
                if(Build.VERSION.SDK_INT>=35) { it.setFrameRatePowerSavingsBalanced(true); it.setFrameRateBoostOnTouchEnabled(true) }
            }
            clear(view)
            return
        }
        val chosen=topMode(view)
        window?.let {
            val params=it.attributes
            if(update(params,chosen))it.attributes=params
            if(Build.VERSION.SDK_INT>=35) {
                it.setFrameRatePowerSavingsBalanced(false)
                it.setFrameRateBoostOnTouchEnabled(true)
            }
        }
        // Popup has its own WindowManager root, separate from the Activity window.
        val root=view.rootView
        val popupParams=root.layoutParams as? WindowManager.LayoutParams
        if(root!==window?.decorView&&root.isAttachedToWindow&&popupParams!=null&&update(popupParams,chosen)) {
            runCatching{(view.context.getSystemService(Context.WINDOW_SERVICE) as WindowManager).updateViewLayout(root,popupParams)}
        }
        requestViews(view,chosen?.hz?:topHz(view))
    }
    /** SurfaceView renderers vote separately; use the same target as every app window. */
    fun bindSurface(view:SurfaceView) {
        view.holder.addCallback(object:SurfaceHolder.Callback {
            private fun request(holder:SurfaceHolder) {
                if(holder.surface.isValid&&(highRefresh(view.context)||motionVotes>0))runCatching{holder.surface.setFrameRate(topHz(view),
                    Surface.FRAME_RATE_COMPATIBILITY_DEFAULT,Surface.CHANGE_FRAME_RATE_ONLY_IF_SEAMLESS)}
                apply(view.context.activity()?.window,view)
            }
            override fun surfaceCreated(holder:SurfaceHolder)=request(holder)
            override fun surfaceChanged(holder:SurfaceHolder,format:Int,width:Int,height:Int)=request(holder)
            override fun surfaceDestroyed(holder:SurfaceHolder)=Unit
        })
    }
}
private fun Context.activity():Activity?=when(this) {
    is Activity->this
    is ContextWrapper->baseContext.takeIf {it!==this}?.activity()
    else->null
}
/** Match system icons to the visible page, including full-screen dialog windows. */
@Suppress("DEPRECATION")
@Composable internal fun AppSystemBars(darkBackground:Boolean,transparentNavigation:Boolean=false) {
    val view=LocalView.current
    val navigationColor=if(darkBackground)BrandPalette.dark.background.toArgb() else BrandPalette.light.background.toArgb()
    // The opening film is dark at both ends: white icons until the page itself is on screen.
    val film=AppIntro.playing.value
    SideEffect {
        val dialogWindow=(view.parent as? DialogWindowProvider)?.window
        val window=dialogWindow?:view.context.activity()?.window
        window?.let {
            val flags=android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            it.insetsController?.setSystemBarsAppearance(if(darkBackground||film&&dialogWindow==null)0 else flags,flags)
            // Android 15+ draws gesture bars transparently over the app window.
            // Keep the underlay themed instead of relying on the retired color API.
            if(dialogWindow==null)it.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(navigationColor))
            // The bar colour can only be set before Android 15; from 15 the bars are transparent anyway.
            if(Build.VERSION.SDK_INT<35)it.navigationBarColor=if(transparentNavigation)android.graphics.Color.TRANSPARENT else navigationColor
            // Not retired: from Android 15 this keeps the system's grey scrim away from the glass Dock.
            it.isNavigationBarContrastEnforced=!transparentNavigation&&Build.VERSION.SDK_INT<35
        }
    }
}
@Composable internal fun HighRefreshHost() {
    val view=LocalView.current
    DisposableEffect(view) {
        val window=(view.parent as? DialogWindowProvider)?.window?:view.context.activity()?.window
        // Decoration goes by the display this window is on now: unfolded, turned to another resolution, or on a screen plugged in.
        fun request(){DecorFrames.on(view.display);HighRefreshWindow.apply(window,view)}
        request()
        val joined=android.view.ViewTreeObserver.OnGlobalLayoutListener{HighRefreshWindow.joined(view)}
        if(Build.VERSION.SDK_INT>=35)view.viewTreeObserver.addOnGlobalLayoutListener(joined)
        val listener=object:View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v:View){request()}
            override fun onViewDetachedFromWindow(v:View)=Unit
        }
        val manager=view.context.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
        val displayListener=object:DisplayManager.DisplayListener {
            override fun onDisplayAdded(displayId:Int)=Unit
            override fun onDisplayRemoved(displayId:Int)=Unit
            override fun onDisplayChanged(displayId:Int){if(view.isAttachedToWindow&&view.display?.displayId==displayId)request()}
        }
        view.addOnAttachStateChangeListener(listener)
        manager.registerDisplayListener(displayListener,Handler(Looper.getMainLooper()))
        onDispose {view.removeOnAttachStateChangeListener(listener);manager.unregisterDisplayListener(displayListener)
            if(Build.VERSION.SDK_INT>=35)view.viewTreeObserver.takeIf{it.isAlive}?.removeOnGlobalLayoutListener(joined)}
    }
}
@Composable internal fun rememberDisplayRefreshRate():Float? {
    val view=LocalView.current
    fun read()=view.display?.refreshRate?.takeIf{it.isFinite()&&it>0}
    var hz by remember(view){mutableStateOf(read())}
    DisposableEffect(view) {
        val manager=view.context.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
        val callback=object:DisplayManager.DisplayListener {
            override fun onDisplayAdded(displayId:Int){hz=read()}
            override fun onDisplayRemoved(displayId:Int){hz=read()}
            override fun onDisplayChanged(displayId:Int){if(view.display?.displayId==displayId)hz=read()}
        }
        val attachment=object:View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v:View){hz=read()}
            override fun onViewDetachedFromWindow(v:View)=Unit
        }
        view.addOnAttachStateChangeListener(attachment)
        manager.registerDisplayListener(callback,Handler(Looper.getMainLooper()))
        view.post{hz=read()}
        onDispose{manager.unregisterDisplayListener(callback);view.removeOnAttachStateChangeListener(attachment)}
    }
    return hz
}
/** App windows, sheets and popup menus share one refresh-rate preference. */
@Composable fun ThinnDialog(onDismissRequest:()->Unit,properties:DialogProperties=DialogProperties(),
    adaptiveContentWidth:Dp?=960.dp,content:@Composable ()->Unit) {
    val readingDensity=LocalDensity.current
    val contentColor=LocalContentColor.current
    val shot=remember{FluidShot()}
    Dialog(onDismissRequest,properties=properties){
        if(!properties.usePlatformDefaultWidth)FullPageWindow()
        CompositionLocalProvider(LocalDensity provides readingDensity,LocalContentColor provides contentColor){
            HighRefreshHost()
            if(!properties.usePlatformDefaultWidth) {
                // 一鏡到底: every page with a window of its own grows out of what was tapped, and goes back into it however it is closed.
                DevicePostureProvider { FluidPage(if(properties.dismissOnBackPress)onDismissRequest else null,shot) { FoldSafeContent {
                    if(adaptiveContentWidth!=null) AdaptiveWindowProvider { AdaptivePageFrame(maxContentWidth=adaptiveContentWidth){content()} }
                    else content()
                }}}
                io.atmos.weather.festival.FestivalOverlay(host=false)
                FluidLandingHost{shot.own=it;shot.windowed=true}
            } else content()
        }
    }
    // Remembered after the window, so it is told first: the page's picture is handed over before its window goes.
    DisposableEffect(shot){onDispose{shot.leave()}}
}
@Composable fun ThinnPopup(alignment:Alignment=Alignment.TopStart,offset:IntOffset=IntOffset.Zero,
    onDismissRequest:(()->Unit)?=null,properties:PopupProperties=PopupProperties(),content:@Composable ()->Unit) {
    val readingDensity=LocalDensity.current
    val contentColor=LocalContentColor.current
    Popup(alignment,offset,onDismissRequest,properties){
        CompositionLocalProvider(LocalDensity provides readingDensity,LocalContentColor provides contentColor){HighRefreshHost();content()}
    }
}
@Composable fun ThinnPopup(popupPositionProvider:PopupPositionProvider,onDismissRequest:(()->Unit)?=null,
    properties:PopupProperties=PopupProperties(),content:@Composable ()->Unit) {
    val readingDensity=LocalDensity.current
    val contentColor=LocalContentColor.current
    Popup(popupPositionProvider,onDismissRequest,properties){
        CompositionLocalProvider(LocalDensity provides readingDensity,LocalContentColor provides contentColor){HighRefreshHost();content()}
    }
}

/**
 * Full-screen pages are dialog windows. The platform dims everything behind a dialog, and while the
 * page animated away that dim showed as a grey sheet before the home screen came back. Pages draw
 * their own background, so the dim is removed, and [FluidPage] moves them both ways.
 */
@Composable private fun FullPageWindow() {
    val view=LocalView.current
    val rememberedReduce=rememberAppleReduceMotion()
    DisposableEffect(view) {
        val window=(view.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window
        window?.let {
            it.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            it.setDimAmount(0f)
            // As tall as the screen from the first frame. It used to be measured by its content first and by the screen after,
            // so every page was laid out twice, the second time when it was already on its way.
            it.setLayout(WindowManager.LayoutParams.MATCH_PARENT,WindowManager.LayoutParams.MATCH_PARENT)
            it.setWindowAnimations(when{rememberedReduce->io.atmos.weather.R.style.ThinnPageAnimation
                FluidLanding.any&&!LiquidGlassKit.softwareRenderedDevice->io.atmos.weather.R.style.ThinnPageHandOverAnimation;else->io.atmos.weather.R.style.ThinnPageZoomAnimation})
        }
        onDispose{}
    }
}

package io.atmos.weather

import io.atmos.weather.ui.init
import android.app.Activity
import android.app.Application
import android.os.Bundle
import io.atmos.weather.ui.HighRefreshWindow
class ThinnApplication:Application() {
    /** Before anything else of the app exists, the libraries that start by themselves included. */
    override fun attachBaseContext(base:android.content.Context) {
        super.attachBaseContext(base)
        CrashDiagnostics.install(base)
        CrashDiagnostics.phase(base,"process")
    }
    override fun onCreate() {
        super.onCreate()
        // r118: the crash recorder starts first, so a crash anywhere below is recorded with its details.
        CrashDiagnostics.install(this)
        MemoryRelief.init(this)
        night=resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK
        // Each settings file starts loading from disk on its own thread as soon as it is first
        // named; naming them all here lets them load side by side, so later reads rarely wait.
        for (name in WARM_PREFERENCES) getSharedPreferences(name, MODE_PRIVATE)
        // Code shared with the iPhone app reads settings and bundled files through this.
        io.atmos.weather.core.AndroidApp.init(this)
        // r142: Firebase is ready in every process, so a release push that starts the app is handled.
        runCatching { io.atmos.weather.push.SeismicPushRegistration.init(this) }
        io.atmos.weather.ui.Temp.onUnitChanged = { io.atmos.weather.widgets.WidgetSync.refreshCached(this) }
        MainThreadWatch.start(this)
        io.atmos.weather.ui.AppThemeColors.initialize(this)
        io.atmos.weather.ui.I18n.init(this)
        io.atmos.weather.location.Region.init(this)
        io.atmos.weather.earthquake.SeismicRegion.init(this)
        io.atmos.weather.widgets.WidgetGlassTone.install(this)
        // r140: the detailed landmark drawings load in the background, ready before the first weather page.
        io.atmos.weather.visual.LandmarkDrawings.preload()
        CrashDiagnostics.phase(this,"app ready")
        registerActivityLifecycleCallbacks(object:ActivityLifecycleCallbacks {
            override fun onActivityCreated(activity:Activity,state:Bundle?) {HighRefreshWindow.apply(activity.window,activity.window.decorView)}
            override fun onActivityResumed(activity:Activity) {
                io.atmos.weather.earthquake.SeismicForegroundWindow.resumed(activity)
                // Driving, the train, the alarm and the earthquake page have an activity of their own.
                runCatching {io.atmos.weather.ui.DecorFrames.updateFor(activity)}
                activity.window.decorView.post {HighRefreshWindow.apply(activity.window,activity.window.decorView)}
            }
            override fun onActivityStarted(activity:Activity)=Unit
            override fun onActivityPaused(activity:Activity){io.atmos.weather.earthquake.SeismicForegroundWindow.paused(activity)}
            override fun onActivityStopped(activity:Activity)=Unit
            override fun onActivitySaveInstanceState(activity:Activity,state:Bundle)=Unit
            override fun onActivityDestroyed(activity:Activity){io.atmos.weather.earthquake.SeismicForegroundWindow.paused(activity)}
        })
    }
    override fun onTrimMemory(level:Int) {
        super.onTrimMemory(level)
        MemoryRelief.onTrim(level)
    }
    companion object {
        /** Settings files read soon after launch (screens, widgets, alerts). */
        val WARM_PREFERENCES = listOf("thinn_settings", "thinn_seismic_v15", "weather_cache", "atmos_settings", "thinn_alarms")
    }
    /** Widgets in 跟隨手機 follow dark mode: when the phone switches, they are redrawn in the new look. */
    private var night=-1
    override fun onConfigurationChanged(newConfig:android.content.res.Configuration){
        super.onConfigurationChanged(newConfig)
        val now=newConfig.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK
        if(night!=-1&&now!=night)runCatching{io.atmos.weather.widgets.WidgetSync.refreshCached(this)}
        night=now
    }
}

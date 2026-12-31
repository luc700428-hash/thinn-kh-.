@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class, androidx.compose.ui.ExperimentalComposeUiApi::class)
package io.atmos.weather.phone

import android.app.Stage
import android.compat.Host
import android.compat.Prefs
import android.compat.Widgets
import android.compat.Wire
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.window.ComposeUIViewController
import kotlinx.cinterop.*
import kotlinx.coroutines.*
import platform.UIKit.UIScreen
import platform.UIKit.UIViewController

/** What only Swift can do for the app. */
interface Side {
    fun reloadWidgets()
    /** A live activity: shown or changed while [on], ended otherwise. [part] is 0…1, or below 0 when there is none; [until] in ms since 1970, or 0. */
    fun live(id: String, title: String, text: String, brief: String, part: Double, until: Double, color: Int, on: Boolean)
    fun liveAllowed(): Boolean
    /** An alarm of the system's own, which rings although the app is closed; false where there is none. [days]: "1,2,5 7 30", Monday 1, then hour and minute, for one that repeats; else empty. */
    fun alarm(id: String, at: Double, title: String, sound: String, days: String): Boolean
    fun dropAlarm(id: String)
    fun bars(darkText: Boolean, hidden: Boolean)
    fun oggOpen(path: String): Long
    fun oggChannels(h: Long): Int
    fun oggRate(h: Long): Int
    fun oggFrames(h: Long): Int
    /** Writes up to [frames] frames of 16 bit samples to memory at [address] and says how many there were. */
    fun oggRead(h: Long, address: Long, frames: Int): Int
    fun oggRewind(h: Long)
    fun oggClose(h: Long)
}

object Phone {
    private var begun = false
    /** Everything up to the first page; again when the app wakes for a moment in the background, but only once. */
    fun begin(side: Side, group: String?) {
        if (begun) return; begun = true; Host.shared = group; rememberFalls()
        android.compat.Swift.let { s -> s.reloadWidgets = { side.reloadWidgets() }; s.live = { id, a, b, c, p, u, k, on -> side.live(id, a, b, c, p, u, k, on) }; s.liveOk = { side.liveAllowed() }; s.alarm = { id, at, t, n, d -> side.alarm(id, at, t, n, d) }; s.dropAlarm = { side.dropAlarm(it) } }
        Host.ogg = object : Host.Ogg { override fun open(path: String) = side.oggOpen(path); override fun channels(h: Long) = side.oggChannels(h); override fun rate(h: Long) = side.oggRate(h); override fun frames(h: Long) = side.oggFrames(h); override fun read(h: Long, out: CPointer<ShortVar>, frames: Int) = side.oggRead(h, out.toLong(), frames); override fun rewind(h: Long) = side.oggRewind(h); override fun close(h: Long) = side.oggClose(h) }
        Host.onBars = { side.bars(Host.darkStatusText, Host.hideBars) }
        java.lang.Runtime.resources = Host.assetsDir.substringBeforeLast('/') + "/java"
        val s = UIScreen.mainScreen; Host.scale = s.scale.toFloat(); s.bounds.useContents { Host.widthPx = (size.width * s.scale).toInt(); Host.heightPx = (size.height * s.scale).toInt() }; Host.refresh = s.maximumFramesPerSecond.toFloat()
        Host.startNetwork(); Host.startAudio(); Host.refreshLeave()
        android.compat.startApp()
        Host.replan()
    }
    /** What went wrong is kept where the Files app shows it (On My iPhone › thinn-khì), and where the app's own diagnostics read it. */
    @OptIn(kotlin.experimental.ExperimentalNativeApi::class)
    private fun rememberFalls() { setUnhandledExceptionHook { e ->
        runCatching { val d = platform.Foundation.NSSearchPathForDirectoriesInDomains(platform.Foundation.NSDocumentDirectory, platform.Foundation.NSUserDomainMask, true).first().toString(); java.io.File(d, "thinn-khi-crash.txt").writeText("thinn-khì ${Host.appVersion} · ${Host.model} · iOS ${Host.version}\n${java.time.ZonedDateTime.now()}\n\n" + e.stackTraceToString()) }
        runCatching { java.lang.Thread.getDefaultUncaughtExceptionHandler()?.uncaughtException(java.lang.Thread.currentThread(), e); Prefs.flush() }
    } }
    fun page(): UIViewController = ComposeUIViewController {
        val night = isSystemInDarkTheme(); val scale = LocalDensity.current.density
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val w = constraints.maxWidth; val h = constraints.maxHeight
            if (w > 0 && h > 0) { Host.widthPx = w; Host.heightPx = h; Host.scale = scale; Host.night = night; android.compat.Root(IntSize(w, h), night) }
        }
    }
    /** The height of the status bar, in points. */
    fun top(points: Double) { Host.insetTop = (points * Host.scale).toInt() }
    /** 3: in front, 2: behind something of the system's, 1: away. */
    fun away(level: Int) { if (!begun) return; Stage.away(level); if (level == 3) Host.refreshLeave() else Prefs.flush();  }
    /** Work whose time has come, for at most [seconds]. */
    fun catchUp(seconds: Double, done: () -> Unit) { MainScope().launch { try { Host.replan(); androidx.work.WorkManager.getInstance().catchUp((seconds * 1000).toLong()); Prefs.flush() } catch (e: Throwable) { Host.log("catch up: $e") } finally { done() } } }
    /** Seconds until something is to be done next, or -1. */
    fun nextWork(): Double = androidx.work.WorkManager.getInstance().nextDue()?.let { maxOf(0.0, (it - java.lang.System.currentTimeMillis()) / 1000.0) } ?: -1.0
    /** A tap on a notice, or on one of its buttons. */
    fun notice(id: String, action: String?) = Host.tapped(id, action)
    fun widgetTapped(key: String) = Widgets.tap(key)
    /** The home screen's widgets changed: others are there, or another size. */
    fun widgetsChanged() = Widgets.redrawAll()
    /** Pictures of the widgets that are not on the home screen yet, so that a new one has something to show at once. */
    fun prepareWidgets(done: () -> Unit) { MainScope().launch { try { Widgets.fill() } catch (e: Throwable) { Host.log("widgets: $e") } finally { done() } } }
    fun opened(url: String) { val key = url.substringAfter("://tap/", ""); if (key.isNotEmpty()) widgetTapped(key.replace("%23", "#")) }
}

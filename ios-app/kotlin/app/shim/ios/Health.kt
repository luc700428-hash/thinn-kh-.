@file:Suppress("ALL")
@file:OptIn(kotlin.native.runtime.NativeRuntimeApi::class, kotlin.ExperimentalStdlibApi::class, kotlin.experimental.ExperimentalNativeApi::class)
package android.compat
import kotlin.native.runtime.GC

/** What the app's own record of stoppages needs to know on an iPhone: where the main thread stood, and what else may have held it up. */
object Health {
    private val from = Host.uptime(); private var epoch = -1L; private var many = 0; private var held = 0L; private var took = 0L; private var full = 0L
    /** Looks a few times a second whether memory was tidied up since. */
    fun look() { val i = GC.lastGCInfo ?: return; if (i.epoch == epoch) return; epoch = i.epoch; many++
        took = maxOf(took, i.endTimeNs - i.startTimeNs); held = maxOf(held, i.firstPauseEndTimeNs - i.firstPauseRequestTimeNs, (i.secondPauseEndTimeNs ?: 0L) - (i.secondPauseRequestTimeNs ?: 0L)); full = i.memoryUsageAfter.values.sumOf { it.totalObjectsSizeBytes } }
    fun stack(): Array<java.lang.StackTraceElement> = Swift.mainStack().split('\n').filter { it.isNotBlank() }.map { java.lang.StackTraceElement(it, "", null, 0) }.toTypedArray()
    /** When in the life of the app, and on which page. */
    fun place() = "開啟後 ${(Host.uptime() - from) / 1000} 秒 · ${android.app.Stage.pages.lastOrNull()?.let { it::class.simpleName } ?: "-"}"
    fun told() = "記憶體 ${full shr 20} MB · 回收 $many 次，最長 ${took / 1_000_000} ms，停住 ${held / 1_000_000} ms\n${Swift.drawNotes()}\n${if (Platform.isDebugBinary) "debug" else "release"} · ${Host.refresh.toInt()} Hz${if (Host.lowPower) " · 低耗電模式" else ""} · 待畫小工具 ${Widgets.owing}"
}

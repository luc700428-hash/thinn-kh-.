@file:Suppress("ALL")
package androidx.window.layout
import android.graphics.Rect
interface DisplayFeature { val bounds: Rect }
interface FoldingFeature : DisplayFeature { val state: State; val orientation: Orientation; val isSeparating: Boolean; val occlusionType: OcclusionType get() = OcclusionType.NONE; class OcclusionType { companion object { val NONE = OcclusionType(); val FULL = OcclusionType() } }; class State { companion object { val FLAT = State(); val HALF_OPENED = State() } }; class Orientation { companion object { val VERTICAL = Orientation(); val HORIZONTAL = Orientation() } } }
class WindowLayoutInfo(val displayFeatures: List<DisplayFeature>)
class WindowInfoTracker { fun windowLayoutInfo(a: android.app.Activity) = kotlinx.coroutines.flow.flowOf(WindowLayoutInfo(emptyList())); fun windowLayoutInfo(a: android.content.Context) = kotlinx.coroutines.flow.flowOf(WindowLayoutInfo(emptyList())); companion object { fun getOrCreate(c: android.content.Context) = WindowInfoTracker() } }
class WindowMetrics(val bounds: Rect) { val density get() = android.compat.Host.metrics().density }
class WindowMetricsCalculator { fun computeCurrentWindowMetrics(a: android.content.Context) = WindowMetrics(android.view.WindowManager.currentWindowMetrics.bounds); fun computeMaximumWindowMetrics(a: android.content.Context) = computeCurrentWindowMetrics(a); companion object { fun getOrCreate() = WindowMetricsCalculator() } }

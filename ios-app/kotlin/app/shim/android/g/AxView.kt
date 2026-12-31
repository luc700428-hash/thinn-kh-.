@file:Suppress("ALL")
package androidx.core.view
import android.view.Window
class WindowCompat { companion object { fun getInsetsController(w: Window, v: android.view.View) = WindowInsetsControllerCompat(); fun setDecorFitsSystemWindows(w: Window, b: Boolean) {}; fun enableEdgeToEdge(w: Window) {} } }
class WindowInsetsControllerCompat { var isAppearanceLightStatusBars: Boolean get() = android.compat.Host.darkStatusText; set(v) { android.compat.Host.darkStatusText = v }; var isAppearanceLightNavigationBars = false; var systemBarsBehavior = 0; fun hide(t: Int) { if (t and 1 != 0) android.compat.Host.hideBars = true }; fun show(t: Int) { if (t and 1 != 0) android.compat.Host.hideBars = false }; companion object { const val BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE = 2 } }
class WindowInsetsCompat { class Type { companion object { fun statusBars() = 1; fun navigationBars() = 2; fun systemBars() = 7 } } }

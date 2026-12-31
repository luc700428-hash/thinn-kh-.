@file:Suppress("ALL")
package androidx.activity

import android.app.Activity
import android.os.Bundle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.*

open class ComponentActivity : Activity(), LifecycleOwner, ViewModelStoreOwner {
    private val reg = LifecycleRegistry(this); override val lifecycle: Lifecycle get() = reg; override val viewModelStore = ViewModelStore()
    val content = mutableStateOf<(@Composable () -> Unit)?>(null); val onBackPressedDispatcher = OnBackPressedDispatcher(this)
    override fun before(s: Int) { reg.currentState = when (s) { 0 -> { viewModelStore.clear(); if (reg.currentState == Lifecycle.State.INITIALIZED) Lifecycle.State.INITIALIZED else Lifecycle.State.DESTROYED }; 1 -> Lifecycle.State.CREATED; 2 -> Lifecycle.State.STARTED; else -> Lifecycle.State.RESUMED } }
    fun addOnNewIntentListener(l: (android.content.Intent) -> Unit) { news += l }; private val news = ArrayList<(android.content.Intent) -> Unit>(); override fun onNewIntent(i: android.content.Intent) { news.forEach { it(i) } }; fun addOnPictureInPictureModeChangedListener(l: Any) {}; val activityResultRegistry: Any? = null
}
open class OnBackPressedDispatcher(private val a: Activity) { private val l = ArrayList<OnBackPressedCallback>(); fun addCallback(o: LifecycleOwner, c: OnBackPressedCallback) { l += c }; fun addCallback(c: OnBackPressedCallback) { l += c }; fun onBackPressed() { val c = l.lastOrNull { it.isEnabled }; if (c != null) c.handleOnBackPressed() else BackStack.last()?.invoke() ?: a.finish() }; val hasEnabledCallbacks get() = l.any { it.isEnabled } }
abstract class OnBackPressedCallback(var isEnabled: Boolean) { abstract fun handleOnBackPressed(); fun remove() { isEnabled = false } }
internal object BackStack { val l = ArrayList<() -> Unit>(); fun last() = l.lastOrNull() }
class SystemBarStyle { companion object { fun dark(s: Int) = SystemBarStyle(); fun light(s: Int, d: Int) = SystemBarStyle(); fun auto(a: Int, b: Int, f: Any? = null) = SystemBarStyle() } }
fun ComponentActivity.enableEdgeToEdge(statusBarStyle: SystemBarStyle = SystemBarStyle(), navigationBarStyle: SystemBarStyle = SystemBarStyle()) {}
class BackEventCompat(val touchX: Float, val touchY: Float, val progress: Float, val swipeEdge: Int) { companion object { const val EDGE_LEFT = 0; const val EDGE_RIGHT = 1 } }

@file:Suppress("ALL")
package android.compat

import android.app.Stage
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.unit.IntOffset
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner

/** The app's one window: the page on top, what floats above it, and Android's surroundings for both. */
@Composable fun Root(size: androidx.compose.ui.unit.IntSize, night: Boolean) {
    val conf = remember(size, night) { Host.configuration() }
    LaunchedEffect(conf) { if (Stage.pages.isNotEmpty()) { android.app.Application.current.onConfigurationChanged(conf); Stage.pages.toList().forEach { it.onConfigurationChanged(conf) } } }
    @OptIn(ExperimentalComposeUiApi::class) androidx.compose.ui.backhandler.BackHandler(Stage.pages.size > 1) { (Stage.pages.lastOrNull() as? ComponentActivity)?.onBackPressedDispatcher?.onBackPressed() }
    Box(Modifier.fillMaxSize()) {
        val top = Stage.pages.lastOrNull() as? ComponentActivity
        if (top != null) key(top) { Page(top, conf) }
        for (v in android.view.WindowManager.floating.toList()) key(v) { Floating(v) }
    }
}
@Composable private fun Page(a: ComponentActivity, conf: android.content.res.Configuration) {
    CompositionLocalProvider(LocalContext provides a, LocalView provides a.window.decorView, LocalConfiguration provides conf, LocalLifecycleOwner provides a, LocalViewModelStoreOwner provides a, androidx.activity.compose.LocalActivity provides a) {
        Box(Modifier.fillMaxSize().pointerInput(a) { awaitPointerEventScope { while (true) { val e = awaitPointerEvent(PointerEventPass.Initial); val c = e.changes.firstOrNull() ?: continue; val k = if (c.pressed && !c.previousPressed) 0 else if (!c.pressed && c.previousPressed) 1 else 2; if (k != 2) a.dispatchTouchEvent(android.view.MotionEvent(k, c.position.x, c.position.y)) } } }) {
            a.content.value?.invoke()
            for (v in a.window.over.toList()) key(v) { androidx.compose.ui.viewinterop.AndroidView({ v }, Modifier.fillMaxSize()) }
        }
    }
}
@Composable private fun BoxScope.Floating(v: android.view.View) {
    v.beat.value; val p = v.layoutParams as? android.view.WindowManager.LayoutParams; val g = p?.gravity ?: 0
    androidx.compose.ui.viewinterop.AndroidView({ v }, (if ((p?.width ?: -1) == -1) Modifier.fillMaxWidth() else Modifier.wrapContentWidth()).then(if ((p?.height ?: -1) == -1) Modifier.fillMaxHeight() else Modifier.wrapContentHeight()).align(BiasAlignment(when (g and 7) { 1 -> 0f; 5 -> 1f; else -> -1f }, when (g and 112) { 16 -> 0f; 80 -> 1f; else -> -1f })).offset { IntOffset(p?.x ?: 0, if (g and 112 == 80) -(p?.y ?: 0) else p?.y ?: 0) })
}
/** Everything Android does between a tap on the icon and the first page. */
fun startApp(first: android.content.Intent? = null) { val a = io.atmos.weather.ThinnApplication(); a.attach(); a.onCreate(); Stage.push("io.atmos.weather.MainActivity", first ?: android.content.Intent(android.content.Intent.ACTION_MAIN)) }

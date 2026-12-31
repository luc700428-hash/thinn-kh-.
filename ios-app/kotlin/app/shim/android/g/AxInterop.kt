@file:Suppress("ALL")
package androidx.compose.ui.viewinterop
import android.compat.nativeCanvas
import android.view.*
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
/** A View inside a page. What the device draws itself (a camera's picture, a world in 3D, a web page) comes from [android.compat.Host.native]. */
@Composable fun <T : View> AndroidView(factory: (android.content.Context) -> T, modifier: Modifier = Modifier, onReset: ((T) -> Unit)? = null, onRelease: (T) -> Unit = {}, update: (T) -> Unit = {}) {
    val c = LocalContext.current; val v = remember { factory(c) }; val own = android.compat.Host.native(v, modifier); SideEffect { update(v) }
    DisposableEffect(v) { v.attachAll(); onDispose { v.detachAll(); onRelease(v) } }
    if (!own) Box(modifier.layout { m, k -> val w = if (k.hasBoundedWidth) k.maxWidth else 4096; val h = if (k.hasBoundedHeight) k.maxHeight else 4096; val n = if (k.hasFixedWidth && k.hasFixedHeight) w to h else v.natural(w, h); val s = n.first.coerceIn(k.minWidth, maxOf(k.minWidth, w)) to n.second.coerceIn(k.minHeight, maxOf(k.minHeight, h)); v.place(0, 0, s.first, s.second); val p = m.measure(androidx.compose.ui.unit.Constraints.fixed(s.first, s.second)); layout(s.first, s.second) { p.place(0, 0) } }
        .pointerInput(v) { awaitPointerEventScope { while (true) { val e = awaitPointerEvent(PointerEventPass.Main); val q = e.changes.firstOrNull() ?: continue; val a = if (q.pressed && !q.previousPressed) 0 else if (!q.pressed && q.previousPressed) 1 else 2; if (v.hit(MotionEvent(a, q.position.x, q.position.y))) q.consume() } } }
        .drawBehind { v.beat.value; drawIntoCanvas { k -> v.draw(k.nativeCanvas) } })
}

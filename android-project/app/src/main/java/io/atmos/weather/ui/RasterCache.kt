package io.atmos.weather.ui

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput

/**
 * Draws a heavy picture (a county map, a typhoon chart) once into a bitmap and then only shows that
 * bitmap. A map inside a scrolling page used to be redrawn path by path on every scroll frame,
 * which is what made 警特報, 停班停課 and 颱風 stutter. The picture is drawn again only when a state
 * it reads changes or its size changes. While [live] is true (a finger is on the map) it draws
 * directly, so pinching and panning stay immediate.
 */
@Composable fun Modifier.rasterCached(live: Boolean = false, draw: DrawScope.() -> Unit): Modifier {
    val holder = remember { RasterHolder() }
    return this.drawWithCache {
        if (live || size.width < 1f || size.height < 1f) return@drawWithCache onDrawBehind { draw() }
        val w = size.width.toInt(); val h = size.height.toInt()
        val bmp = holder.bitmap?.takeIf { it.width == w && it.height == h } ?: ImageBitmap(w, h).also { holder.bitmap = it }
        bmp.asAndroidBitmap().eraseColor(android.graphics.Color.TRANSPARENT)
        CanvasDrawScope().draw(this, layoutDirection, androidx.compose.ui.graphics.Canvas(bmp), size) { draw() }
        onDrawBehind { drawImage(bmp) }
    }
}

private class RasterHolder { var bitmap: ImageBitmap? = null }

/** True while any finger is down on this element; never consumes the touch. */
fun Modifier.trackTouch(state: MutableState<Boolean>): Modifier = pointerInput(state) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        state.value = true
        try { do { val e = awaitPointerEvent(PointerEventPass.Initial) } while (e.changes.any { it.pressed }) }
        finally { state.value = false }
    }
}

@Composable fun rememberTouching(): MutableState<Boolean> = remember { mutableStateOf(false) }

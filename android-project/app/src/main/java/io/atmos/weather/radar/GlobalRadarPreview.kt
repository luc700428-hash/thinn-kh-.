package io.atmos.weather.radar

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlin.math.roundToInt

/**
 * The newest global radar frame (RainViewer, every few minutes, worldwide) over an OpenStreetMap
 * base, centred on a place outside Taiwan: what the CWA radar shows at home, abroad.
 * [onFrame] reports the frame's time (epoch s) or null when nothing could be loaded.
 */
@Composable
fun GlobalRadarPreview(latitude: Double, longitude: Double, modifier: Modifier = Modifier, attempt: Int = 0, onFrame: (Long?) -> Unit = {}) {
    val ctx = LocalContext.current.applicationContext
    val density = LocalDensity.current.density
    var size by remember { mutableStateOf(IntSize.Zero) }
    val camera = remember(latitude, longitude) { RadarCamera(latitude, longitude, 6.6).normalized() }
    val base = remember(latitude, longitude) { mutableStateMapOf<RadarTile, android.graphics.Bitmap>() }
    val radar = remember(latitude, longitude) { mutableStateMapOf<RadarTile, android.graphics.Bitmap>() }
    LaunchedEffect(camera, size, attempt) {
        if (size.width <= 0 || size.height <= 0) return@LaunchedEffect
        try {
            val frame = RadarRepository.timeline(attempt > 0).frames.lastOrNull()
            onFrame(frame?.time)
            coroutineScope {
                val baseTiles = RadarProjection.tiles(camera, size.width.toFloat(), size.height.toFloat(), density, 12)
                val radarTiles = if (frame == null) emptyList() else RadarProjection.tiles(camera, size.width.toFloat(), size.height.toFloat(), density)
                (baseTiles.map { t -> async { RadarRepository.image(ctx, null, t)?.let { base[t] = it } } } +
                    radarTiles.map { t -> async { RadarRepository.image(ctx, frame, t)?.let { radar[t] = it } } }).awaitAll()
            }
        } catch (c: CancellationException) { throw c } catch (_: Exception) { onFrame(null) }
    }
    Box(modifier.onSizeChanged { size = it }) {
        Canvas(Modifier.fillMaxSize()) {
            drawRect(Color(0xFF1B2228))
            fun layer(tiles: Map<RadarTile, android.graphics.Bitmap>, alpha: Float, dim: Boolean) = tiles.forEach { (t, b) ->
                val r = RadarTileGeometry.bounds(camera, t, size.width.toFloat(), size.height.toFloat(), density)
                drawImage(b.asImageBitmap(), dstOffset = IntOffset(r.left.roundToInt(), r.top.roundToInt()),
                    dstSize = IntSize(r.width.roundToInt() + 1, r.height.roundToInt() + 1), alpha = alpha,
                    colorFilter = if (dim) androidx.compose.ui.graphics.ColorFilter.colorMatrix(androidx.compose.ui.graphics.ColorMatrix().apply { setToSaturation(.25f) }) else null)
            }
            layer(base, .9f, true)
            layer(radar, .85f, false)
            val p = Offset(size.width / 2f, size.height / 2f)
            drawCircle(Color(0xFF14392F), 11.dp.toPx(), p)
            drawCircle(Color.White, 7.dp.toPx(), p, style = Stroke(3.dp.toPx()))
            drawCircle(Color(0xFF9CDCCA), 3.dp.toPx(), p)
        }
    }
}

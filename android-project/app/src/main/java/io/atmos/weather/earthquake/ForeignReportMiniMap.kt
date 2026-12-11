package io.atmos.weather.earthquake

import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/** A report's epicentre lies outside Taiwan's map (a JMA or MetMalaysia report, say). */
internal fun EarthquakeReport.foreign(): Boolean {
    val lat = latitude; val lon = longitude
    return lat != null && lon != null && !(lat in 20.0..27.0 && lon in 118.0..124.5)
}

/**
 * The report map for an earthquake abroad: Japan's prefectures (or Malaysia's states and the
 * neighbouring coasts) round the epicentre, each tinted by the intensity worked out from the
 * magnitude and depth, the epicentre target and, when it is in view, the blue "你" dot.
 */
@Composable internal fun ForeignReportMiniMap(report: EarthquakeReport, modifier: Modifier, place: SeismicPlace?) {
    val ctx = LocalContext.current.applicationContext
    val lat = report.latitude ?: return
    val lon = report.longitude ?: return
    val japan = lon >= 122.0 && lat >= 24.0
    val asset = if (japan) JapanPrefectureAtlas.JAPAN else JapanPrefectureAtlas.MALAYSIA
    val atlas by produceState(JapanPrefectureAtlas.cachedOrNull(asset), asset) { if (value == null) value = JapanPrefectureAtlas.load(ctx, asset) }
    val coast by produceState(JapanPrefectureAtlas.cachedOrNull(JapanPrefectureAtlas.SEA_COAST), japan) {
        if (!japan && value == null) value = JapanPrefectureAtlas.load(ctx, JapanPrefectureAtlas.SEA_COAST) }
    val dark = MaterialTheme.colorScheme.background.red < .5f
    val estimate = remember(report.id, atlas) {
        atlas?.prefectures?.associate { p ->
            val km = SeismicWavePhysics.epicentralKm(lat, lon, p.centerLat, p.centerLon)
            p.name to AbroadEew.estimate(report.magnitude, report.depthKm, km)?.let { AbroadEew.cwaGrade(it) }
        }.orEmpty()
    }
    val fill = remember { android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { style = android.graphics.Paint.Style.FILL } }
    val edge = remember { android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { style = android.graphics.Paint.Style.STROKE; strokeJoin = android.graphics.Paint.Join.ROUND } }
    Canvas(modifier.graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
        .semantics { contentDescription = io.atmos.weather.ui.trd("震央地圖：${report.location}") }) {
        val proj = (if (japan) 1100.0 else 1500.0).let { span -> JapanProjection(size.width, size.height, 0f, 0f, 0f, 1f, Offset.Zero, lon, lat, span, span) }
        val canvas = drawContext.canvas.nativeCanvas
        canvas.save(); canvas.clipRect(0f, 0f, size.width, size.height); canvas.concat(proj.matrix())
        val scale = (111.2 * proj.pxPerKm).toFloat()
        coast?.takeIf { !japan }?.prefectures?.forEach { p ->
            fill.color = (if (dark) Color(0xFF2A302E) else Color(0xFFDCE3E0)).toArgb(); canvas.drawPath(p.path, fill)
        }
        val shapes = atlas?.prefectures.orEmpty()
        edge.strokeWidth = 2.4f * density / scale
        edge.color = (if (dark) Color(0xFFE8EDE9) else Color(0xFF22302B)).toArgb()
        shapes.forEach { canvas.drawPath(it.path, edge) }
        edge.strokeWidth = .6f * density / scale
        edge.color = (if (dark) Color(0xFF151A18) else Color.White).toArgb()
        shapes.forEach { p ->
            val g = estimate[p.name]
            fill.color = (if (g == null || g == "0") (if (dark) Color(0xFF3A423F) else Color(0xFFE6EAE7)) else SeismicIntensityColors.color(g)).toArgb()
            canvas.drawPath(p.path, fill); canvas.drawPath(p.path, edge)
        }
        canvas.restore()
        place?.takeIf { it.lat.isFinite() && it.lon.isFinite() }?.let { proj.point(it.lat, it.lon) }
            ?.takeIf { it.x in 0f..size.width && it.y in 0f..size.height }?.let { me ->
                val you = Color(0xFF2563EB)
                drawCircle(you.copy(alpha = .22f), 8.dp.toPx(), me); drawCircle(Color.White, 5.dp.toPx(), me); drawCircle(you, 3.5.dp.toPx(), me)
            }
        val at = proj.point(lat, lon)
        val red = SeismicReportStyle.EPICENTRE
        listOf(20f to .16f, 14f to .28f).forEach { (r, a) ->
            drawCircle(red.copy(alpha = a * .5f), r.dp.toPx(), at)
            drawCircle(red.copy(alpha = a + .2f), r.dp.toPx(), at, style = Stroke(1.2.dp.toPx()))
        }
        drawCircle(Color.White, 7.dp.toPx(), at)
        drawCircle(red, 5.dp.toPx(), at)
    }
}

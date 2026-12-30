package io.atmos.weather.earthquake

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.atmos.weather.ui.AppText as Text
import java.util.Locale
import kotlin.math.ceil

/**
 * 地震速報 over the map: one full-width glass card.
 *
 * Left, the expected intensity where the person is, on its CWA colour. Middle, the place,
 * magnitude and depth. Right, a ring that drains as the main shaking approaches, with the
 * seconds left inside it. Under that, the counties from strongest to weakest. A new bulletin
 * slides its number in; a changed intensity rolls; a live warning's edge breathes red.
 */
@Composable internal fun SeismicEewBanner(incident: EewIncident, place: SeismicPlace?, now: State<Long>, mode: String, pulse: State<Float>,
                                          modifier: Modifier = Modifier) {
    val live = mode == "live"
    val accent = if (live) Color(0xFFFF453A) else Color(0xFFFFB340)
    val shaking by ShakingLive.found.collectAsState()
    val counties = remember(incident.id, incident.serial, shaking) { SeismicCountyEstimate.view(incident) }
    val t = now.value
    val local = SeismicLocalPrediction.resolve(incident, place, t)
    val grade = incident.localGrade ?: (local.intensity ?: SeismicCountyEstimate.forPlace(counties, place?.name))?.replace("級以上", "")?.removeSuffix("級")
    val at = incident.localArrivalAtMs ?: local.arrivalAtMs ?: run {
        val lat = incident.latitude; val lon = incident.longitude; val origin = incident.originAtMs
        if (place == null || lat == null || lon == null || origin == null) null
        else TaiwanWaves.s(incident.depthKm ?: 10.0, SeismicWavePhysics.epicentralKm(lat, lon, place.lat, place.lon), TaiwanWaves.near(lat, lon))?.minus(TaiwanWaves.MARGIN_S)?.coerceAtLeast(0.0)
            ?.let { origin + (it * 1000).toLong() }
    }
    val start = incident.originAtMs ?: incident.issuedAtMs
    val left = at?.let { ((it - t) / 1000f).coerceAtLeast(0f) }
    val total = at?.let { ((it - start) / 1000f).coerceAtLeast(1f) }
    val fraction = if (left != null && total != null) (left / total).coerceIn(0f, 1f) else 0f

    val caption = when (mode) { "replay" -> "歷史回放"; "drill" -> "演練"
        else -> if (incident.id.startsWith("emsc-") || incident.id.startsWith("metmy-")) "有感地震資訊" else "收到地震預警" }
    val edge = if (live) .45f + .55f * pulse.value else .6f
    Column(modifier.clip(RoundedCornerShape(26.dp)).background(io.atmos.weather.ui.MapChrome.Card)
        .drawBehind {
            // A warm wash from the left and an edge in the warning colour.
            drawRect(Brush.horizontalGradient(listOf(accent.copy(alpha = .22f), Color.Transparent), 0f, size.width * .7f))
            drawRoundRect(accent.copy(alpha = edge), cornerRadius = CornerRadius(26.dp.toPx()), style = Stroke(1.5.dp.toPx()))
        }.padding(12.dp).semantics(mergeDescendants = false) {
            contentDescription = io.atmos.weather.ui.trd("$caption，${SeismicDisplayFormat.location(incident.epicenter)}，${SeismicDisplayFormat.magnitude(incident.magnitude)}")
        }, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            IntensityTile(grade)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(8.dp).graphicsLayer { alpha = if (live) .4f + .6f * pulse.value else 1f }.clip(RoundedCornerShape(4.dp)).background(accent))
                    Spacer(Modifier.width(6.dp))
                    Text(caption, color = accent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    Spacer(Modifier.width(6.dp))
                    AnimatedContent(incident.serial, transitionSpec = {
                        (slideInVertically(spring(.8f, 420f)) { it } + fadeIn(tween(160))) togetherWith (slideOutVertically(tween(160)) { -it } + fadeOut(tween(120)))
                    }, label = "eew-serial") { n -> Text("第 $n 報", color = Color.White.copy(alpha = .7f), fontSize = 14.sp, maxLines = 1) }
                }
                Text(SeismicDisplayFormat.location(incident.epicenter.ifBlank { "震央待確認" }), color = Color.White, fontSize = 18.sp,
                    fontWeight = FontWeight.Bold, maxLines = 1)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    incident.magnitude?.let { Text("M ${"%.1f".format(Locale.US, it)}", color = SeismicReportStyle.magnitude(it, true), fontSize = 15.sp, fontWeight = FontWeight.Bold) }
                    Text("深度 ${SeismicDisplayFormat.depth(incident.depthKm)}", color = Color.White.copy(alpha = .72f), fontSize = 15.sp, maxLines = 1)
                }
            }
            CountdownRing(left, fraction, accent)
        }
        val ranked = remember(counties) {
            counties.values.entries.sortedByDescending { CwaEarthquakeParser.intensityRank(it.value) }.take(10)
        }
        if (ranked.isNotEmpty()) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ranked.forEachIndexed { i, (county, g) ->
                // The chips arrive one after another, strongest first.
                val appear = remember(county) { androidx.compose.animation.core.Animatable(0f) }
                androidx.compose.runtime.LaunchedEffect(county) { kotlinx.coroutines.delay(60L * i); appear.animateTo(1f, spring(.8f, 300f)) }
                val shown = appear.value
                val fill = SeismicIntensityColors.color(g)
                Row(Modifier.graphicsLayer { alpha = shown; translationX = (1f - shown) * (12 + i * 6).dp.toPx() }
                    .clip(RoundedCornerShape(12.dp)).background(Color.White.copy(alpha = .08f)).padding(start = 10.dp, end = 4.dp, top = 3.dp, bottom = 3.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(if (county == "嘉義市" || county == "新竹市") county else county.removeSuffix("縣").removeSuffix("市").ifBlank { county }, color = Color.White, fontSize = 14.sp, maxLines = 1)
                    Box(Modifier.clip(RoundedCornerShape(8.dp)).background(fill).padding(horizontal = 7.dp, vertical = 1.dp)) {
                        Text(SeismicDisplayFormat.symbol(g), color = seismicInkOn(fill), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

/** The expected intensity on its colour; a new value rolls up into place. */
@Composable private fun IntensityTile(grade: String?) {
    val fill by animateColorAsState(SeismicIntensityColors.color(grade), spring(1f, 300f), label = "eew-tile")
    Box(Modifier.size(64.dp).clip(RoundedCornerShape(18.dp)).background(fill)
        .drawBehind { drawRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = .28f), Color.Transparent), 0f, size.height * .55f)) }
        .semantics { contentDescription = io.atmos.weather.ui.trd("所在地預估震度 ${SeismicDisplayFormat.symbol(grade)}") }, contentAlignment = Alignment.Center) {
        AnimatedContent(grade, transitionSpec = {
            (slideInVertically(spring(.7f, 380f)) { it / 2 } + fadeIn(tween(140)) + scaleIn(spring(.6f, 420f), .7f)) togetherWith
                (slideOutVertically(tween(140)) { -it / 2 } + fadeOut(tween(100)))
        }, label = "eew-grade") { g ->
            Text(SeismicDisplayFormat.symbol(g), color = seismicInkOn(SeismicIntensityColors.color(g)), fontSize = 30.sp, fontWeight = FontWeight.Bold)
        }
    }
}

/** Seconds to the main shaking inside a ring that drains; full and red once it has arrived. */
@Composable private fun CountdownRing(left: Float?, fraction: Float, accent: Color) {
    val sweep by animateFloatAsState(if (left == null) 0f else if (left <= 0f) 1f else fraction, spring(Spring.DampingRatioNoBouncy, 120f), label = "eew-ring")
    val arrived = left != null && left <= 0f
    Box(Modifier.size(64.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val w = 5.dp.toPx(); val inset = w / 2
            val box = Size(size.width - w, size.height - w)
            drawArc(Color.White.copy(alpha = .12f), 0f, 360f, false, Offset(inset, inset), box, style = Stroke(w))
            drawArc(if (arrived) Color(0xFFFF453A) else accent, -90f, 360f * sweep, false, Offset(inset, inset), box, style = Stroke(w, cap = StrokeCap.Round))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(when { left == null -> "—"; arrived -> "抵達"; else -> "${ceil(left).toInt()}" }, color = Color.White,
                fontSize = if (left != null && !arrived) 20.sp else 15.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum"))
            if (left != null && !arrived) Text("秒", color = Color.White.copy(alpha = .7f), fontSize = 14.sp, lineHeight = 14.sp)
        }
    }
}

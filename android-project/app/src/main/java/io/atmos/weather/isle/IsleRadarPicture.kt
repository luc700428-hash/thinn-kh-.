package io.atmos.weather.isle

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import io.atmos.weather.comfort.RainNow
import io.atmos.weather.comfort.RainSoon
import io.atmos.weather.comfort.rain.RainRadar
import io.atmos.weather.data.DataPace
import io.atmos.weather.domain.model.WeatherSnapshot
import io.atmos.weather.melt.RadarFilm
import io.atmos.weather.melt.calmly
import io.atmos.weather.presentation.home.HomeInk
import io.atmos.weather.ui.iosJellyPress
import io.atmos.weather.ui.trd
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.min
import io.atmos.weather.ui.AppText as Text

/**
 * The radar on the home page: the very island the page behind it shows, with the rain that is measured now and the clouds
 * above it. The land is a finished picture, worked out beside the screen and only when there is something new; over it the
 * rain falls and the clouds drift, as one call to the painter each, so scrolling stays light.
 */
@Composable internal fun IsleRadarPicture(weather: WeatherSnapshot, given: Pair<RadarFilm, RadarFilm?>? = null, open: (String) -> Unit) { val c = LocalContext.current; val ink = HomeInk.primary; val soft = HomeInk.secondary; val dark = ink.luminance() > .5f; val owner = LocalLifecycleOwner.current; val lat = weather.city.coordinate.latitude; val lon = weather.city.coordinate.longitude
    val film by produceState(given?.first, given) { if (given == null) owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { while (true) { RainRadar.attach(c); calmly { RainRadar.film { f -> val n = withContext(Dispatchers.Default) { RadarFilm.of(f.takeLast(3)) }; if (n != null) value = n } }; delay(if (value == null) 60_000L else DataPace.OFFICIAL * 60_000L) } } }
    val clouds by produceState(given?.second, given) { if (given == null) owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { delay(2_500); while (true) { calmly { Clouds.film(c, 1) { value = it } }; delay(if (value == null) 120_000L else 600_000L) } } }
    val rain by produceState<RainSoon.Outlook?>(null, lat, lon) { if (given == null) owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { while (true) { calmly { RainNow.outlook(lat, lon) }?.let { value = it }; delay(120_000) } } }
    var box by remember { mutableStateOf(IntSize.Zero) }; var picture by remember { mutableStateOf<RadarScene?>(null) }
    LaunchedEffect(film, clouds, dark, box) { if (box.width < 2) return@LaunchedEffect; /* The island at once, the rain as soon as it is known. */ picture = withContext(Dispatchers.Default) { runCatching { scene(IsleStage.land(c), film, clouds, dark, box) }.getOrNull() } ?: picture }
    Column(Modifier.testTag("home-radar")) {
        Text(rain?.sentence()?.let { trd(it) } ?: trd("全臺此刻的雨和雲"), color = ink, fontSize = 17.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold)
        val seen = film?.times?.lastOrNull(); Text(if (seen == null) trd("正在取得雷達") else HOUR.format(Instant.ofEpochSecond(seen)) + " " + trd("雷達實測"), Modifier.padding(top = 2.dp), color = soft, fontSize = 14.sp)
        Box(Modifier.fillMaxWidth().height(300.dp).testTag("home-radar-picture").iosJellyPress().onSizeChanged { box = it }.clickable(role = Role.Button, onClickLabel = trd("降雨雷達")) { open("radar") }) { Crossfade(picture, Modifier.matchParentSize(), tween(520), label = "home-radar") { b -> if (b != null) Box(Modifier.fillMaxSize()) {
            Image(b.land, trd("降雨雷達"), Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds, /* The card is lighter than the page: so is the land. */ colorFilter = if (dark) androidx.compose.ui.graphics.ColorFilter.lighting(androidx.compose.ui.graphics.Color.White, androidx.compose.ui.graphics.Color(.10f, .13f, .14f)) else null)
            if (b.sky != null || b.fall != null) RadarWeather(b, dark) } } }
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), Arrangement.spacedBy(10.dp)) { @Composable fun way(name: String, icon: ImageVector, to: String) = Column(Modifier.weight(1f).iosJellyPress().clip(RoundedCornerShape(18.dp)).background(HomeInk.tile).clickable(role = Role.Button) { open(to) }.padding(vertical = 11.dp, horizontal = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) { Icon(icon, null, Modifier.size(22.dp), tint = ink); Text(name, Modifier.padding(top = 4.dp), color = ink, fontSize = 14.sp, maxLines = 1) }
            way("雲", Icons.Rounded.Cloud, "satellite"); way("溫度", Icons.Rounded.Thermostat, "radar:TEMP"); way("雪", Icons.Rounded.AcUnit, "radar:SNOW"); way("風", Icons.Rounded.Air, "radar:WIND") } }
}
private val HOUR = DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneId.of("Asia/Taipei"))
/** The land with the rain that lies on it, the clouds over it and where each drop falls: x and y above, x and y on the ground (0…1), how far on its way and how fast. */
private class RadarScene(val land: ImageBitmap, val sky: ImageBitmap?, val fall: FloatArray?, val tail: Float)
private const val DROP = 6

private fun scene(l: Island, film: RadarFilm?, clouds: RadarFilm?, dark: Boolean, box: IntSize): RadarScene { val k = min(1f, 900f / box.width); val w = (box.width * k).toInt(); val h = (box.height * k).toInt(); val o = Orbit(); o.zoom = 1.26f; repeat(60) { o.update(1 / 30f, 0f, Layer.RAIN, w, h, 0f, -.04f, true) }; val moment = film?.times?.last()?.toDouble() ?: 0.0
    val land = IsleFlat.paint(l, null, emptyList(), o, Layer.RAIN, emptyList(), 7f, w, h, film = film, moment = moment, dark = dark, falling = false)
    val sky = clouds?.let { IsleFlat.clouds(l, o, w, h, it, moment, dark) }
    return RadarScene(land.asImageBitmap().also { it.prepareToDraw() }, sky?.asImageBitmap()?.also { it.prepareToDraw() }, film?.let { drops(l, o, it, moment) }, h * .016f / k) }

/** Rain falls where the radar measures it and nowhere else, the denser the stronger the echo. */
private fun drops(l: Island, o: Orbit, film: RadarFilm, moment: Double): FloatArray? { val g = Chance(41); val out = ArrayList<Float>(); val a = FloatArray(3); val b = FloatArray(3)
    for (n in 0 until 9000) { val x = (g.next() - .5f) * 430f; val z = (g.next() - .5f) * 510f; val f = g.next(); val e = g.next(); val v = g.next(); if (out.size >= 520 * DROP) break; if (film.echo(l.lat(z), l.lon(x), moment) < 10f + e * 24f) continue; val ground = l.height(x, z) * Island.EX; o.at(x, ground + 46f, z, a); o.at(x, ground, z, b); if (b[1] > .965f || a[1] < .01f || b[0] !in .01f..<.99f) continue; out += a[0]; out += a[1]; out += b[0]; out += b[1]; out += f; out += .85f + .5f * v }
    return if (out.isEmpty()) null else out.toFloatArray() }

/** The falling rain, the rings where it lands and the drifting clouds. Only this drawing repeats, with the display. */
@Composable private fun RadarWeather(s: RadarScene, dark: Boolean) { val still = io.atmos.weather.ui.rememberAppleReduceMotion(); val fall = io.atmos.weather.ui.rememberDecorPhase(60_000, enabled = !still && s.fall != null); val drift = io.atmos.weather.ui.rememberDecorPhase(11_000, -1f, 1f, reverse = true, easing = androidx.compose.animation.core.FastOutSlowInEasing, enabled = !still && s.sky != null)
    val lines = remember(s) { Array(3) { FloatArray((s.fall?.size ?: 0) / DROP * 4) } }; val rings = remember(s) { FloatArray((s.fall?.size ?: 0) / DROP * 2) }; val ink = remember { android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { style = android.graphics.Paint.Style.STROKE; strokeCap = android.graphics.Paint.Cap.ROUND } }
    androidx.compose.foundation.Canvas(Modifier.fillMaxSize().clipToBounds().testTag("home-radar-weather")) { val w = size.width; val h = size.height; val c = drawContext.canvas.nativeCanvas
        s.fall?.let { d -> val t = fall.value * 60f; val n = d.size / DROP; val used = IntArray(3); var wet = 0
            for (i in 0 until n) { val o = i * DROP; val p = (d[o + 4] + t * d[o + 5]) % 1f; val x0 = d[o] * w; val y0 = d[o + 1] * h; val x1 = d[o + 2] * w; val y1 = d[o + 3] * h
                // It comes out of the cloud, falls ever faster and is gone on the ground.
                val q = (p / FALL).coerceAtMost(1f); val e = q * (.55f + .45f * q); val x = x0 + (x1 - x0) * e; val y = y0 + (y1 - y0) * e
                if (p < FALL) { val group = if (q < .22f) 0 else if (q < .5f) 1 else 2; val a = lines[group]; val u = used[group]; a[u] = x; a[u + 1] = maxOf(y - s.tail * (.5f + q), y0); a[u + 2] = x; a[u + 3] = y; used[group] = u + 4 } else { rings[wet++] = x1; rings[wet++] = y1 } }
            val blue = if (dark) 0x9CD2FF else 0x2470DC; ink.strokeWidth = 1.3f * density
            for (group in 0..2) { ink.color = ((if (dark) intArrayOf(70, 140, 220) else intArrayOf(60, 120, 190))[group] shl 24) or blue; c.drawLines(lines[group], 0, used[group], ink) }
            ink.strokeWidth = 2.6f * density; ink.color = ((if (dark) 150 else 130) shl 24) or blue; c.drawPoints(rings, 0, wet, ink) }
        s.sky?.let { translate(drift.value * w * .012f, 0f) { drawImage(it, dstSize = IntSize(w.toInt(), h.toInt()), filterQuality = androidx.compose.ui.graphics.FilterQuality.Low) } } }
}
/** The part of its round a drop spends in the air; the rest it is a mark on the ground. */
private const val FALL = .86f

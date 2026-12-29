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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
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
 * above it. It is a still picture, worked out beside the screen and only when there is something new, so scrolling costs nothing.
 */
@Composable internal fun IsleRadarPicture(weather: WeatherSnapshot, given: Pair<RadarFilm, RadarFilm?>? = null, open: (String) -> Unit) { val c = LocalContext.current; val ink = HomeInk.primary; val soft = HomeInk.secondary; val dark = ink.luminance() > .5f; val owner = LocalLifecycleOwner.current; val lat = weather.city.coordinate.latitude; val lon = weather.city.coordinate.longitude
    val film by produceState(given?.first, given) { if (given == null) owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { while (true) { RainRadar.attach(c); calmly { RainRadar.film { f -> val n = withContext(Dispatchers.Default) { RadarFilm.of(f.takeLast(3)) }; if (n != null) value = n } }; delay(if (value == null) 60_000L else DataPace.OFFICIAL * 60_000L) } } }
    val clouds by produceState(given?.second, given) { if (given == null) owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { delay(2_500); while (true) { calmly { Clouds.film(c, 1) { value = it } }; delay(if (value == null) 120_000L else 600_000L) } } }
    val rain by produceState<RainSoon.Outlook?>(null, lat, lon) { if (given == null) owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { while (true) { calmly { RainNow.outlook(lat, lon) }?.let { value = it }; delay(120_000) } } }
    var box by remember { mutableStateOf(IntSize.Zero) }; var picture by remember { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(film, clouds, dark, box) { if (box.width < 2) return@LaunchedEffect; /* The island at once, the rain as soon as it is known. */ picture = withContext(Dispatchers.Default) { runCatching { still(IsleStage.land(c), film, clouds, dark, box) }.getOrNull() } ?: picture }
    Column(Modifier.testTag("home-radar")) {
        Text(rain?.sentence()?.let { trd(it) } ?: trd("全臺此刻的雨和雲"), color = ink, fontSize = 17.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold)
        val seen = film?.times?.lastOrNull(); Text(if (seen == null) trd("正在取得雷達") else HOUR.format(Instant.ofEpochSecond(seen)) + " " + trd("雷達實測"), Modifier.padding(top = 2.dp), color = soft, fontSize = 14.sp)
        Box(Modifier.fillMaxWidth().height(300.dp).testTag("home-radar-picture").iosJellyPress().onSizeChanged { box = it }.clickable(role = Role.Button, onClickLabel = trd("降雨雷達")) { open("radar") }) { Crossfade(picture, Modifier.matchParentSize(), tween(520), label = "home-radar") { b -> if (b != null) Image(b, trd("降雨雷達"), Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds, /* The card is lighter than the page: so is the land. */ colorFilter = if (dark) androidx.compose.ui.graphics.ColorFilter.lighting(androidx.compose.ui.graphics.Color.White, androidx.compose.ui.graphics.Color(.10f, .13f, .14f)) else null) } }
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), Arrangement.spacedBy(10.dp)) { @Composable fun way(name: String, icon: ImageVector, to: String) = Column(Modifier.weight(1f).iosJellyPress().clip(RoundedCornerShape(18.dp)).background(HomeInk.tile).clickable(role = Role.Button) { open(to) }.padding(vertical = 11.dp, horizontal = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) { Icon(icon, null, Modifier.size(22.dp), tint = ink); Text(name, Modifier.padding(top = 4.dp), color = ink, fontSize = 14.sp, maxLines = 1) }
            way("雲", Icons.Rounded.Cloud, "satellite"); way("溫度", Icons.Rounded.Thermostat, "radar:TEMP"); way("雪", Icons.Rounded.AcUnit, "radar:SNOW"); way("風", Icons.Rounded.Air, "radar:WIND") } }
}
private val HOUR = DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneId.of("Asia/Taipei"))
private fun still(l: Island, film: RadarFilm?, clouds: RadarFilm?, dark: Boolean, box: IntSize): ImageBitmap { val k = min(1f, 900f / box.width); val w = (box.width * k).toInt(); val h = (box.height * k).toInt(); val o = Orbit(); o.zoom = 1.26f; repeat(60) { o.update(1 / 30f, 0f, Layer.RAIN, w, h, 0f, -.04f, true) }
    return IsleFlat.paint(l, null, emptyList(), o, Layer.RAIN, emptyList(), 7f, w, h, film = film, moment = film?.times?.last()?.toDouble() ?: 0.0, dark = dark, clouds = clouds, cloudy = clouds != null).asImageBitmap().also { it.prepareToDraw() } }

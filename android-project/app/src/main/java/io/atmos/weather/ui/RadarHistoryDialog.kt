package io.atmos.weather.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import io.atmos.weather.domain.model.WeatherSnapshot
import io.atmos.weather.isle.Layer

/** How far one looks at the rain from: one's own streets, the island with its clouds and its rain, all of East Asia from the satellite. */
internal enum class RadarReach(val label: String) { STREET("街道雷達"), ISLE("立體臺灣"), ASIA("衛星雲圖") }

/**
 * 降雨雷達: one page from the street to the satellite. Going from one to the next is one movement of the eye, nearer or
 * farther, never another page. Abroad there is no island, only the streets and the satellite.
 */
@Composable internal fun RadarHistoryDialog(onClose: () -> Unit, latitude: Double = 23.75, longitude: Double = 120.95, start: RadarReach? = null, layer: Layer = Layer.RAIN, weather: WeatherSnapshot? = null) {
    WorkspacePageDialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false), adaptiveContentWidth = null, edgeToEdge = true) {
        AdaptiveWindowProvider {
            val home = io.atmos.weather.location.Region.of(latitude, longitude) == io.atmos.weather.location.Region.Area.TAIWAN
            val all = if (home) RadarReach.entries else listOf(RadarReach.STREET, RadarReach.ASIA)
            var at by rememberSaveable { mutableIntStateOf((start ?: if (home) RadarReach.ISLE else RadarReach.STREET).ordinal) }
            // While the page is open, the satellite's gets ready in the background.
            val context = androidx.compose.ui.platform.LocalContext.current
            val widthPx = with(androidx.compose.ui.platform.LocalDensity.current) { androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp.dp.roundToPx() }
            androidx.compose.runtime.LaunchedEffect(Unit) {
                kotlinx.coroutines.delay(1_200)
                val prefs = context.getSharedPreferences("thinn_settings", android.content.Context.MODE_PRIVATE)
                val channel = io.atmos.weather.satellite.SatelliteSource.Channel.entries.getOrElse(prefs.getInt("satellite_channel", 0)) { io.atmos.weather.satellite.SatelliteSource.Channel.INFRARED }
                io.atmos.weather.satellite.SatelliteSource.warmUp(context, widthPx, channel) { io.atmos.weather.satellite.FieldOverlay.build(it) }
            }
            val names = if (home) all.map { it.label } else listOf("降雨雷達", "衛星雲圖")
            val switch: @Composable () -> Unit = { MapPills(names, all.indexOfFirst { it.ordinal == at }.coerceAtLeast(0), { at = all[it].ordinal }) }
            // Back leads to the island first, as one steps back from a map.
            val leave = { if (home && at != RadarReach.ISLE.ordinal && start == null) at = RadarReach.ISLE.ordinal else onClose() }
            val still = rememberAppleReduceMotion(); val glide = CubicBezierEasing(.32f, .0f, .15f, 1f)
            AnimatedContent(at, transitionSpec = {
                val out = targetState > initialState
                if (still) fadeIn(tween(160)) togetherWith fadeOut(tween(160)) else
                    (fadeIn(tween(420, 90)) + scaleIn(tween(640, easing = glide), if (out) 3.4f else .34f)) togetherWith (fadeOut(tween(430)) + scaleOut(tween(640, easing = glide), if (out) .30f else 3.2f))
            }, label = "radar-reach") { m ->
                when (RadarReach.entries[m]) {
                    RadarReach.STREET -> io.atmos.weather.radar.NativeRadarViewer(latitude, longitude, leave, switch)
                    RadarReach.ASIA -> io.atmos.weather.satellite.SatelliteViewer(latitude, longitude, leave, switch)
                    RadarReach.ISLE -> { AppSystemBars(androidx.compose.material3.MaterialTheme.colorScheme.background.red < .5f)
                        io.atmos.weather.isle.IsleLive(weather, layer, onClose, leaving = transition.targetState != EnterExitState.Visible, reach = { io.atmos.weather.isle.IslePills(names, all.indexOf(RadarReach.ISLE)) { at = all[it].ordinal } }, far = { at = if (it) RadarReach.ASIA.ordinal else RadarReach.STREET.ordinal }) }
                }
            }
        }
    }
}

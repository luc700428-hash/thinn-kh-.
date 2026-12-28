package io.atmos.weather.ui
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.compose.animation.togetherWith

/** 降雨雷達 and 衛星雲圖 share one page; a switch under the title flips between them. */
@Composable fun RadarHistoryDialog(onClose:()->Unit,latitude:Double=23.75,longitude:Double=120.95,/** 0 the radar on a street map, 1 the clouds from above. */ start:Int=0) {
    WorkspacePageDialog(onDismissRequest=onClose,properties=DialogProperties(usePlatformDefaultWidth=false),adaptiveContentWidth=null) {
        AdaptiveWindowProvider {
            var mode by rememberSaveable { mutableIntStateOf(start) }
            // While the radar is open, the satellite page gets ready in the background.
            val context=androidx.compose.ui.platform.LocalContext.current
            val widthPx=with(androidx.compose.ui.platform.LocalDensity.current){androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp.dp.roundToPx()}
            androidx.compose.runtime.LaunchedEffect(Unit) {
                val prefs=context.getSharedPreferences("thinn_settings",android.content.Context.MODE_PRIVATE)
                val channel=io.atmos.weather.satellite.SatelliteSource.Channel.entries.getOrElse(prefs.getInt("satellite_channel",0)){io.atmos.weather.satellite.SatelliteSource.Channel.INFRARED}
                io.atmos.weather.satellite.SatelliteSource.warmUp(context,widthPx,channel){ io.atmos.weather.satellite.FieldOverlay.build(it) }
            }
            val switch:@Composable ()->Unit={
                // The same pill row as every other switch on the map pages (same height, same motion).
                io.atmos.weather.ui.MapPills(listOf("降雨雷達","衛星雲圖"),mode,{mode=it})
            }
            // Switching slides the pages sideways with a fade, the way iOS segmented pages move.
            androidx.compose.animation.AnimatedContent(mode,transitionSpec={
                val dir=if(targetState>initialState)1 else -1
                (androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(260))+
                    androidx.compose.animation.slideInHorizontally(androidx.compose.animation.core.spring(.9f,380f)){dir*it/5}) togetherWith
                    (androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(180))+
                        androidx.compose.animation.slideOutHorizontally(androidx.compose.animation.core.tween(220)){-dir*it/5})
            },label="radar-satellite") { m ->
                if(m==0)io.atmos.weather.radar.NativeRadarViewer(latitude,longitude,onClose,switch)
                else io.atmos.weather.satellite.SatelliteViewer(latitude,longitude,onClose,switch)
            }
        }
    }
}

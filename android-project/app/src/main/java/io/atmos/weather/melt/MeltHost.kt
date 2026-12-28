package io.atmos.weather.melt

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalContext
import io.atmos.weather.alerts.rememberLiveNotices
import io.atmos.weather.domain.model.WeatherCity
import io.atmos.weather.domain.model.WeatherSnapshot
import io.atmos.weather.haptics.HapticEngine
import io.atmos.weather.haptics.LocalHapticEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The strip with its five pages, as the home page sets it up. [covered]: something else lies over it, so nothing of it has to move. */
@Composable internal fun MeltHost(control: MeltControl, feed: MeltFeed, news: MeltNews, weather: WeatherSnapshot?, stale: Boolean, warnings: List<String>, on: Boolean, covered: Boolean, own: Int, back: (() -> Unit)?, acts: MeltActs, capture: io.atmos.weather.ui.ThinnBackdrop? = null) {
    val here = weather?.takeIf { it.city.coordinate == feed.place.coordinate }; FeedLoops(feed, here, on && !covered, control.goal ?: control.subject, control.show(Subject.RAIN) == "globe" || !feed.here)
    MeltStrip(control, feed, on, covered, own, back, acts.search, capture) { s, f -> val zone = here?.timeZoneId; when (s) { Subject.DAY -> DayPage(control, feed, f, here, stale, warnings, acts); Subject.RAIN -> RainPage(control, feed, f, zone, acts); Subject.ISLE -> IslePage(control, feed, f, zone, acts); Subject.SAFE -> SafePage(control, feed, f, zone, news, acts); Subject.SKY -> SkyPage(control, feed, f, here, acts) } }
}

/** Keeps the list of warnings that the home page and 平安 share, without making either of them again for it. */
@Composable internal fun NewsLoop(news: MeltNews, weather: WeatherSnapshot?) { val (list, at) = rememberLiveNotices(weather); SideEffect { if (news.all != list) news.all = list; news.at = at; if (weather != null) news.known = true } }

/** Deals out the island's points while nobody waits for them, so that the first opening does not have to. */
@Composable internal fun rememberFeed(city: WeatherCity): MeltFeed { val c = LocalContext.current; val feed = remember(city.coordinate) { MeltFeed(city) }; LaunchedEffect(feed) { delay(2_500); feed.points = withContext(Dispatchers.Default) { Towns.load(c); runCatching { MeltStore.points(c) }.getOrNull() } ?: feed.points }; return feed }

/** On the home page a push to the left leads to 今天. The page gives way under the finger and springs back if it was not meant. */
@Composable internal fun Modifier.meltSwipe(on: Boolean, open: () -> Unit): Modifier { val scope = rememberCoroutineScope(); val x = remember { Animatable(0f) }; val haptics = LocalHapticEngine.current; val go by rememberUpdatedState(open); val still = io.atmos.weather.ui.rememberAppleReduceMotion()
    return if (!on) this else this.graphicsLayer { translationX = x.value }.pointerInput(Unit) { awaitEachGesture { val down = awaitFirstDown(requireUnconsumed = false); var far = 0f; val start = awaitHorizontalTouchSlopOrCancellation(down.id) { c, over -> if (over < 0) { c.consume(); far = over } } ?: return@awaitEachGesture
        val v = VelocityTracker(); v.addPosition(start.uptimeMillis, start.position); var told = false; val need = 76.dp.toPx(); val ended = horizontalDrag(start.id) { c -> far += c.position.x - c.previousPosition.x; v.addPosition(c.uptimeMillis, c.position); c.consume(); if (!still) scope.launch { x.snapTo((far * .34f).coerceIn(-size.width * .22f, 0f)) }; if (!told && far < -need) { told = true; haptics?.play(HapticEngine.Event.SNAP) }; if (told && far > -need * .7f) told = false }
        if (ended && (far < -need || v.calculateVelocity().x < -1100f && far < -need * .3f)) go(); scope.launch { x.animateTo(0f, spring(.78f, 380f)) } } } }
private val Int.dp get() = androidx.compose.ui.unit.Dp(toFloat())

package io.atmos.weather.widgets.game

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.atmos.weather.haptics.Fx
import io.atmos.weather.haptics.HapticEngine
import io.atmos.weather.widgets.game.three.Engine3

/**
 * Before anything is played, the two who will play it are made: first the traveller, then the companion,
 * then what they are called. Going back goes one step back; leaving keeps what has been made so far. Whoever
 * played before is told that everybody begins anew.
 */
@Composable internal fun BirthPage(house: House, leave: () -> Unit) {
    val from = if (Engine3.broken) 1 else 0; var step by rememberSaveable { mutableIntStateOf(from) }; val old = remember { house.save.again }
    fun on(to: Int) { step = to; house.play(Fx.CARD); house.feel(HapticEngine.Event.SELECT) }
    val below: @Composable () -> Unit = { if (old && step == from) Body("新的旅程開始了，每個人都從第 1 級重新出發。", Modifier.fillMaxWidth(), 14, TextAlign.Center); Act("下一步", { on(step + 1) }, Modifier.fillMaxWidth().testTag("birth-next")); Steps(step) }
    when (step) {
        0 -> FaceStudio(house, leave, true, "創造你的旅人", below)
        1 -> FaceStudio(house, { if (from == 1) leave() else on(0) }, false, "創造你的夥伴", below)
        else -> NamePage(house, { on(1) }, true) { house.change { it.born = true } }
    }
}

/** Three dots: how far along the making is. */
@Composable internal fun Steps(now: Int) = Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally)) {
    repeat(3) { i -> val w by animateDpAsState(if (i == now) 26.dp else 8.dp, spring(.6f, 500f), label = "step"); Box(Modifier.size(w, 8.dp).clip(CircleShape).background(if (i == now) Color(0xFF7A5CFF) else MaterialTheme.colorScheme.onSurface.copy(alpha = .18f))) } }

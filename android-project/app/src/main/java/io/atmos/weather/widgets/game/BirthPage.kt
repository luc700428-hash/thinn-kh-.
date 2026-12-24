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
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.font.FontWeight
import io.atmos.weather.ui.AppText as Text
import io.atmos.weather.haptics.Fx
import io.atmos.weather.haptics.HapticEngine
import io.atmos.weather.widgets.game.three.Engine3

/**
 * Before anything is played, the two who will play it are made: a girl or a boy, then the traveller's face, then the companion,
 * then what they are called. Going back goes one step back; leaving keeps what has been made so far. Whoever
 * played before is told that everybody begins anew.
 */
@Composable internal fun BirthPage(house: House, leave: () -> Unit) {
    val from = if (Engine3.broken) 2 else 0; var step by rememberSaveable { mutableIntStateOf(from) }; val old = remember { house.save.again }
    fun on(to: Int) { step = to; house.play(Fx.CARD); house.feel(HapticEngine.Event.SELECT) }
    val below: @Composable () -> Unit = { if (old && step == from) Body("新的旅程開始了，每個人都從第 1 級重新出發。", Modifier.fillMaxWidth(), 14, TextAlign.Center); Act("下一步", { on(step + 1) }, Modifier.fillMaxWidth().testTag("birth-next")); Steps(step) }
    when (step) {
        0 -> WhoPage(house, leave, old) { boy -> if (house.save.hero.boy != boy) house.change { it.hero = HeroStyle.fresh(boy, it.hero) }; on(1) }
        1 -> FaceStudio(house, { on(0) }, true, "創造你的旅人", below)
        2 -> FaceStudio(house, { if (from == 2) leave() else on(1) }, false, "創造你的夥伴", below)
        else -> NamePage(house, { on(2) }, true) { house.change { it.born = true } }
    }
}

/** Who goes out: two of them stand there, one is chosen. */
@Composable private fun WhoPage(house: House, leave: () -> Unit, old: Boolean, choose: (Boolean) -> Unit) = GamePage(house, "你想當誰？", leave, purse = false) { val p = MaterialTheme.colorScheme
    Body("先選一位旅人。臉、髮型、體型和衣服，下一步都能自由調整。", Modifier.fillMaxWidth(), 16, TextAlign.Center)
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(14.dp)) { for ((boy, name) in listOf(false to "女生", true to "男生")) Pressable({ choose(boy) }, Modifier.weight(1f).clip(RoundedCornerShape(30.dp)).background(p.surface).padding(9.dp).testTag(if (boy) "who-boy" else "who-girl"), label = name) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) { Picture3(if (boy) "who_boy" else "who_girl", Modifier.fillMaxWidth().aspectRatio(.62f).clip(RoundedCornerShape(23.dp)).background(Color(0xFFDCE6F6))); Text(name, Modifier.padding(top = 11.dp, bottom = 7.dp), color = p.onSurface, fontSize = 20.sp, fontWeight = FontWeight.Bold) } } }
    if (old) Body("新的旅程開始了，每個人都從第 1 級重新出發。", Modifier.fillMaxWidth(), 14, TextAlign.Center); Steps(0) }

/** Four dots: how far along the making is. */
@Composable internal fun Steps(now: Int) = Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally)) {
    repeat(4) { i -> val w by animateDpAsState(if (i == now) 26.dp else 8.dp, spring(.6f, 500f), label = "step"); Box(Modifier.size(w, 8.dp).clip(CircleShape).background(if (i == now) Color(0xFF7A5CFF) else MaterialTheme.colorScheme.onSurface.copy(alpha = .18f))) } }

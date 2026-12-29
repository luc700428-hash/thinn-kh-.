package io.atmos.weather.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.atmos.weather.haptics.HapticEngine
import io.atmos.weather.haptics.LocalHapticEngine
import io.atmos.weather.notifications.ThinnNotificationChannels
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * r124: 通知音 · 20 款任選 in the app's current look. The four groups are the Liquid Glass
 * segmented control; the sounds of a group sit in one glass card, each row with its own play
 * button on the left (it shows a sound wave while the preview plays), the name and a line about
 * it, and a check mark on the chosen one; the test notification is a glass button. Same sounds,
 * same preview, same choice and test as before.
 */
@Composable
fun NotificationTonePicker(ink: Color, soft: Color, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val haptic = LocalHapticEngine.current
    val scope = rememberCoroutineScope()
    val accent = MaterialTheme.colorScheme.primary
    var chosen by remember { mutableStateOf(ThinnNotificationChannels.selectedToneId(context)) }
    var style by remember { mutableStateOf(ThinnNotificationChannels.tone(chosen).style) }
    var playing by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(playing) { if (playing != null) { delay(1800); playing = null } }
    val styles = ThinnNotificationChannels.styles
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        IOSSegmentedControl(styles.map { it.second }, styles.indexOfFirst { it.first == style }.coerceAtLeast(0), {
            haptic?.play(HapticEngine.Event.TAP); style = styles[it].first
        })
        AppleGlassCard(Modifier.fillMaxWidth(), radius = ThinnDesignTokens.radiusCard, contentPadding = PaddingValues(0.dp)) {
            key(style) {
                val group = ThinnNotificationChannels.tones.filter { it.style == style }
                group.forEachIndexed { i, tone ->
                    if (i > 0) Box(Modifier.padding(start = 66.dp).fillMaxWidth().height(.5.dp).background(ink.copy(alpha = .12f)))
                    ToneRow(
                        // The group is already named above, so 「清鈴（經典）」 reads 「清鈴」 here.
                        title = tone.title.substringBefore("（"), note = tone.description, chosen = chosen == tone.id,
                        playing = playing == tone.id, ink = ink, soft = soft, accent = accent, index = i,
                        onPlay = { haptic?.play(HapticEngine.Event.TAP); playing = tone.id; ThinnNotificationChannels.playPreview(context, tone.id) },
                        onChoose = { haptic?.play(HapticEngine.Event.TAP); chosen = tone.id; ThinnNotificationChannels.select(context, tone.id) },
                    )
                }
            }
        }
        AppText("目前使用：${ThinnNotificationChannels.tone(chosen).title} · 更換後的新通知生效", color = soft, fontSize = 14.sp,
            modifier = Modifier.padding(horizontal = 15.dp))
        GlassButton(onClick = {
            haptic?.play(HapticEngine.Event.TAP)
            scope.launch { withContext(Dispatchers.IO) { ThinnNotificationChannels.sendTest(context) } }
        }, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Rounded.NotificationsActive, null, Modifier.size(18.dp), tint = accent)
            Spacer(Modifier.width(8.dp))
            AppText("使用所選音效發送測試通知", color = ink, fontSize = 15.sp, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
private fun ToneRow(title: String, note: String, chosen: Boolean, playing: Boolean, ink: Color, soft: Color, accent: Color, index: Int,
                    onPlay: () -> Unit, onChoose: () -> Unit) {
    val fill by animateColorAsState(accent.copy(alpha = if (chosen) .10f else 0f), tween(220), label = "通知音選取")
    Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).iosAppear(index).background(fill)
        .clickable(role = Role.RadioButton, onClickLabel = title) { onChoose() }
        .semantics { selected = chosen }
        .padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(38.dp).iosJellyPress().appleFace(accent.copy(alpha = if (playing) .26f else .14f), dark = false)
            .clickable(onClickLabel = "試聽 $title") { onPlay() }.semantics { role = Role.Button }, contentAlignment = Alignment.Center) {
            AnimatedContent(playing, transitionSpec = { (fadeIn(tween(160)) + scaleIn(initialScale = .7f)) togetherWith (fadeOut(tween(120)) + scaleOut(targetScale = .7f)) },
                label = "試聽圖示") { now ->
                io.atmos.weather.ui.MorphIcon(if (now) Icons.Rounded.GraphicEq else Icons.Rounded.PlayArrow, null, Modifier.size(20.dp), tint = accent)
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            AppText(title, color = ink, fontSize = 16.sp, fontWeight = if (chosen) FontWeight.SemiBold else FontWeight.Medium)
            AppText(note, color = soft, fontSize = 14.sp, lineHeight = 18.sp)
        }
        Spacer(Modifier.width(10.dp))
        Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
            if (chosen) Icon(Icons.Rounded.Check, null, Modifier.size(22.dp), tint = accent)
        }
    }
}

package io.atmos.weather.widgets.game

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.atmos.weather.haptics.Fx
import io.atmos.weather.haptics.HapticEngine
import io.atmos.weather.ui.AppText as Text

/** Music and sounds, each as loud as one likes, and all the songs to listen to. */
@Composable internal fun SoundPage(house: House, onClose: () -> Unit) = GamePage(house, "音樂與音效", onClose, purse = false) {
    val s = house.save; var song by remember { mutableStateOf<Tune?>(null) }; song?.let { house.Song(it, .9f) }
    Card { Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        SwitchLine("遊戲聲音", "音樂、腳步、說話和打鬥的聲音", s.sound) { on -> house.change { it.sound = on }; house.play(Fx.TAP) }
        if (s.sound) { Slide("音樂", s.musicLoud, {}) { v -> house.change { it.musicLoud = v } }; var heard by remember { mutableLongStateOf(0L) }; Slide("音效", s.soundLoud, {}) { v -> house.change { it.soundLoud = v }; val now = android.os.SystemClock.uptimeMillis(); if (now - heard > 160) { heard = now; house.play(Fx.CLINK) } } } } }
    if (s.sound) { Head("點一首來聽", Modifier.padding(top = 6.dp)); val names = listOf(Tune.HOME to "家的早晨", Tune.NIGHT to "星夜", Tune.WALK to "散步去", Tune.FIELD to "遠方的風", Tune.CAMP to "營火邊", Tune.MEET to "相遇", Tune.TRUTH to "真相", Tune.PLAY to "遊戲時間", Tune.BATTLE to "交鋒", Tune.BOSS to "暴風眼")
        BoxWithConstraints { val cols = if (maxWidth > 520.dp) 3 else 2; Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { names.chunked(cols).forEach { row -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) { row.forEach { (t, name) -> val on = song == t
            Pressable({ song = if (on) null else t; house.feel(HapticEngine.Event.SELECT) }, Modifier.weight(1f).heightIn(min = 60.dp).clip(RoundedCornerShape(20.dp)).background(if (on) Brush.linearGradient(listOf(Color(0xFF6A7BFF), Color(0xFFB06AF0))) else Brush.linearGradient(listOf(MaterialTheme.colorScheme.surface, MaterialTheme.colorScheme.surface))).padding(horizontal = 12.dp, vertical = 10.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(36.dp).clip(CircleShape).background(if (on) Color.White.copy(alpha = .25f) else Color(0x1F6A7BFF)), contentAlignment = Alignment.Center) { Icon(if (on) Icons.Rounded.Pause else if (song == null) Icons.Rounded.PlayArrow else Icons.Rounded.MusicNote, null, Modifier.size(22.dp), tint = if (on) Color.White else Color(0xFF6A7BFF)) }; Text(name, color = if (on) Color.White else MaterialTheme.colorScheme.onSurface, fontSize = 16.sp, lineHeight = 21.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 10.dp)) } } }
            repeat(cols - row.size) { Spacer(Modifier.weight(1f)) } } } } }
        Body("你在別的 App 聽音樂、手機開靜音或正在通話時，這裡會自動安靜。", size = 14) }
}

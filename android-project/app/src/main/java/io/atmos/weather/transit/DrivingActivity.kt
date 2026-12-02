package io.atmos.weather.transit

import android.Manifest
import android.app.PictureInPictureParams
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.util.Rational
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import io.atmos.weather.ui.AppText as Text
import io.atmos.weather.ui.ThinnAppTheme

/**
 * 駕車模式（全螢幕）: the driving dashboard on its own screen, kept awake, like a dedicated speed-camera
 * device. Leave the app (or tap the window button) and it shrinks to a floating window showing speed,
 * the limit and the next camera while a map or music runs on top. HUD mode mirrors it for reading off
 * the windscreen at night.
 */
class DrivingActivity : ComponentActivity() {
    private var pip by mutableStateOf(false)

    companion object {
        fun open(ctx: Context) = ctx.startActivity(Intent(ctx, DrivingActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    private fun params(): PictureInPictureParams? = runCatching {
        PictureInPictureParams.Builder().setAspectRatio(Rational(1, 1)).apply { if (Build.VERSION.SDK_INT >= 31) setAutoEnterEnabled(true); if (Build.VERSION.SDK_INT >= 31) setSeamlessResizeEnabled(true) }.build()
    }.getOrNull()

    fun floating() { params()?.let { runCatching { enterPictureInPictureMode(it) } } }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        params()?.let { runCatching { setPictureInPictureParams(it) } }
        setContent { ThinnAppTheme { DrivingScreen(pip, onExit = { finish() }, onFloat = { floating() }) } }
    }

    override fun onDestroy() {
        io.atmos.weather.notifications.LiveStatus.endDrive(this)
        super.onDestroy()
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (Build.VERSION.SDK_INT < 31) floating()
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        pip = isInPictureInPictureMode
    }
}

@Composable
fun DrivingScreen(pip: Boolean, onExit: () -> Unit, onFloat: () -> Unit) {
    BackHandler(onBack = onExit)
    val ctx = LocalContext.current
    var granted by remember { mutableStateOf(ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    LaunchedEffect(Unit) { if (!granted) ask.launch(Manifest.permission.ACCESS_FINE_LOCATION) }
    val prefs = remember { ctx.getSharedPreferences("thinn_settings", Context.MODE_PRIVATE) }
    var hud by remember { mutableStateOf(prefs.getBoolean("drive_hud", false)) }
    var soundsOpen by remember { mutableStateOf(false) }
    val motion = rememberTransitMotion(granted, saidCar = true, fast = true)
    // On this screen the person has said they are driving: show the dashboard from the first fix.
    val drive = motion.drive ?: motion.lat?.let { lat -> motion.lon?.let { lon ->
        DrivingMode.Drive(motion.speedKmh ?: 0, motion.heading ?: 0.0, lat, lon, motion.heading ?: 0.0) } }
    if (pip) { DrivingModeCard(drive, Color.White, motion, DriveLayout.PIP); return }
    Box(Modifier.fillMaxSize().background(Color(0xFF07080B))) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()
            .graphicsLayer { if (hud) scaleX = -1f }) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                DriveRound(Icons.Rounded.Close, "結束駕車模式", onExit)
                Spacer(Modifier.weight(1f))
                DriveRound(Icons.Rounded.Flip, if (hud) "關閉抬頭顯示" else "抬頭顯示（鏡像）", active = hud) { hud = !hud; prefs.edit().putBoolean("drive_hud", hud).apply() }
                Spacer(Modifier.width(8.dp))
                DriveRound(Icons.Rounded.MusicNote, "提示音與語音") { soundsOpen = true }
                Spacer(Modifier.width(8.dp))
                DriveRound(Icons.Rounded.PictureInPictureAlt, "浮動視窗", onClick = onFloat)
            }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 12.dp).padding(bottom = 16.dp)) {
                if (!granted) Column(Modifier.fillMaxWidth().padding(top = 40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("需要精確位置", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    Text("駕車模式用 GPS 算時速、找前方的測速照相。", color = Color.White.copy(alpha = .7f), fontSize = 15.sp)
                    Spacer(Modifier.height(12.dp))
                    Text("允許位置", color = Color.Black, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clip(RoundedCornerShape(99.dp))
                        .background(Color.White).clickable { ask.launch(Manifest.permission.ACCESS_FINE_LOCATION) }.padding(horizontal = 20.dp, vertical = 10.dp))
                } else if (drive == null) Column(Modifier.fillMaxWidth().padding(top = 60.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("正在等待 GPS 訊號…", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                    Text("請到看得到天空的地方，通常幾秒到半分鐘。", color = Color.White.copy(alpha = .65f), fontSize = 15.sp)
                } else DrivingModeCard(drive, Color.White, motion, DriveLayout.FULL)
            }
        }
        if (soundsOpen) DriveSoundSheet { soundsOpen = false }
    }
}

@Composable
private fun DriveRound(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) = DriveRound(icon, label, false, onClick)

@Composable
private fun DriveRound(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, active: Boolean, onClick: () -> Unit) {
    Box(Modifier.size(46.dp).clip(CircleShape).background(if (active) Color.White else Color.White.copy(alpha = .12f)).clickable(onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center) { Icon(icon, label, Modifier.size(23.dp), tint = if (active) Color.Black else Color.White) }
}

/** 提示音與語音: chime, voice pace and pitch, volume and how early to warn, with a test button. */
@Composable
private fun DriveSoundSheet(onClose: () -> Unit) {
    val ctx = LocalContext.current
    var s by remember { mutableStateOf(DriveSound.read(ctx)) }
    fun set(v: DriveSound.Settings) { s = v; DriveSound.save(ctx, v) }
    val tts = remember { arrayOfNulls<android.speech.tts.TextToSpeech>(1) }
    val player = remember { arrayOfNulls<DriveSound.Player>(1) }
    DisposableEffect(s.volume) {
        player[0] = runCatching { DriveSound.Player(ctx, s.volume) }.getOrNull()
        onDispose { player[0]?.close(); player[0] = null }
    }
    DisposableEffect(Unit) {
        tts[0] = runCatching { android.speech.tts.TextToSpeech(ctx.applicationContext) { } }.getOrNull()
        onDispose { runCatching { tts[0]?.shutdown() } }
    }
    // Picking a chime plays it, like choosing a ringtone.
    var picked by remember { mutableIntStateOf(-1) }
    LaunchedEffect(picked) { if (picked >= 0) { kotlinx.coroutines.delay(120); player[0]?.play(DriveSound.Chime.entries[picked].sound) } }
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .6f)).clickable(onClickLabel = "關閉", onClick = onClose)) {
        Column(Modifier.align(Alignment.BottomCenter).statusBarsPadding().padding(top = 20.dp).fillMaxWidth().clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
            .background(Color(0xFF1C1C1E)).clickable(enabled = false) {}.navigationBarsPadding().verticalScroll(rememberScrollState()).padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("播報、提示音與地圖", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Text("試聽", color = Color(0xFF64D2FF), fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.clip(RoundedCornerShape(99.dp)).clickable {
                    player[0]?.play(s.chime.sound)
                    tts[0]?.let { t -> runCatching { t.language = io.atmos.weather.ui.I18n.locale; t.setSpeechRate(s.pace.rate); t.setPitch(s.pitch.pitch)
                        player[0]?.let { p -> t.setAudioAttributes(p.attributesForSpeech) }
                        t.speak(io.atmos.weather.ui.I18n.t("前方五百公尺，固定測速，速限一百"), android.speech.tts.TextToSpeech.QUEUE_ADD, null, "test") } }
                }.padding(horizontal = 10.dp, vertical = 4.dp))
                Spacer(Modifier.width(6.dp))
                Text("完成", color = Color(0xFFFFD60A), fontSize = 17.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.clickable(onClick = onClose).padding(6.dp))
            }
            SoundChoice("播報方式", DriveSound.Style.entries.map { it.label }, s.style.ordinal) { set(s.copy(style = DriveSound.Style.entries[it])) }
            Text(when (s.style) {
                DriveSound.Style.DETAILED -> "例如「前方有固定測速照相，限速 80 公里」；區間測速會說起點、終點與「您已超速，目前還在區間測速路段」。"
                DriveSound.Style.NORMAL -> "說出距離、種類與速限，約 300 公尺再提醒，超速時說「您已超速」。"
                DriveSound.Style.BRIEF -> "只說種類與限速，超速時說「超速」，不報剩餘距離。"
                DriveSound.Style.TONES -> "不說話，只用提示音、倒數嗶聲與超速輕敲。"
            }, color = Color.White.copy(alpha = .6f), fontSize = 14.sp)
            SoundChoice("提示音", DriveSound.Chime.entries.map { it.label }, s.chime.ordinal) { set(s.copy(chime = DriveSound.Chime.entries[it])); picked = it }
            SoundChoice("語速", DriveSound.Pace.entries.map { it.label }, s.pace.ordinal) { set(s.copy(pace = DriveSound.Pace.entries[it])) }
            SoundChoice("音調", DriveSound.Pitch.entries.map { it.label }, s.pitch.ordinal) { set(s.copy(pitch = DriveSound.Pitch.entries[it])) }
            SoundChoice("提早提醒", DriveSound.Early.entries.map { it.label }, s.early.ordinal) { set(s.copy(early = DriveSound.Early.entries[it])) }
            SoundChoice("音量", listOf("40%", "70%", "100%"), when { s.volume <= 50 -> 0; s.volume <= 80 -> 1; else -> 2 }) { set(s.copy(volume = listOf(40, 70, 100)[it])) }
            SoundToggle("接近時仍超速，說「請減速」", s.slowDown) { set(s.copy(slowDown = it)) }
            SoundToggle("超過速限時輕敲提醒", s.overSpeedBeep) { set(s.copy(overSpeedBeep = it)) }
            SoundToggle("最後 200 公尺倒數嗶聲", s.approachTicks) { set(s.copy(approachTicks = it)) }
            SoundToggle("通過後提示「已通過」與區間平均", s.passed) { set(s.copy(passed = it)) }
            SoundToggle("時速旁顯示小地圖與路名", s.map) { set(s.copy(map = it)) }
            if (s.map) SoundChoice("地圖視角", listOf("3D", "平面"), if (s.tilt) 0 else 1) { set(s.copy(tilt = it == 0)) }
            if (s.map) SoundChoice("地圖樣式", DriveMap.Look.entries.map { it.label }, s.look.ordinal) { set(s.copy(look = DriveMap.Look.entries[it])) }
            if (s.map) SoundChoice("地圖箭頭", DriveMap.Arrow.entries.map { it.label }, s.arrow.ordinal) { set(s.copy(arrow = DriveMap.Arrow.entries[it])) }
            Text("語音使用手機內建的文字轉語音。開車請專心看路，提醒僅供參考。", color = Color.White.copy(alpha = .55f), fontSize = 14.sp)
        }
    }
}

@Composable
private fun SoundChoice(title: String, options: List<String>, selected: Int, onPick: (Int) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, color = Color.White.copy(alpha = .7f), fontSize = 14.sp)
        Row(Modifier.fillMaxWidth().horizontalScrollIfNeeded(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEachIndexed { i, o ->
                val on = i == selected
                Text(o, color = if (on) Color.Black else Color.White, fontSize = 15.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium,
                    modifier = Modifier.clip(RoundedCornerShape(99.dp)).background(if (on) Color(0xFFFFD60A) else Color.White.copy(alpha = .12f))
                        .clickable { onPick(i) }.padding(horizontal = 13.dp, vertical = 8.dp))
            }
        }
    }
}

@Composable
private fun Modifier.horizontalScrollIfNeeded(): Modifier = this.then(Modifier.horizontalScroll(rememberScrollState()))

@Composable
private fun SoundToggle(title: String, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onChange(!on) }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, color = Color.White, fontSize = 16.sp, modifier = Modifier.weight(1f))
        Box(Modifier.size(width = 50.dp, height = 30.dp).clip(RoundedCornerShape(99.dp)).background(if (on) Color(0xFF34C759) else Color.White.copy(alpha = .2f)).padding(3.dp),
            contentAlignment = if (on) Alignment.CenterEnd else Alignment.CenterStart) { Box(Modifier.size(24.dp).clip(CircleShape).background(Color.White)) }
    }
}

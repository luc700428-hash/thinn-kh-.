package io.atmos.weather.update

import android.text.format.Formatter
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.PriorityHigh
import androidx.compose.material.icons.rounded.Shop
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.atmos.weather.next.NextOtaState
import io.atmos.weather.next.UpdateVersionArtwork
import io.atmos.weather.ui.GlassButton
import io.atmos.weather.ui.GlassOutlinedButton
import io.atmos.weather.ui.HeroTone
import io.atmos.weather.ui.IOSActivityIndicator
import io.atmos.weather.ui.IOSColors
import io.atmos.weather.ui.IOSIconTile
import io.atmos.weather.ui.IOSV25SettingsCell
import io.atmos.weather.ui.IOSV25SettingsGroup
import io.atmos.weather.ui.IconToggleRow
import io.atmos.weather.ui.SettingsDisclosure
import io.atmos.weather.ui.SettingsPageScaffold
import io.atmos.weather.ui.rememberAppleReduceMotion
import kotlin.math.roundToInt
import io.atmos.weather.ui.AppText as Text

/**
 * Software update, laid out like every other settings page: a picture card that says where the
 * update stands and offers the one thing to do next, the update options as an ordinary grouped
 * list, what this version brought, and the build details folded away.
 */
@Composable
internal fun UpdateCenterContent(
    state: NextOtaState,
    installed: String,
    offered: String?,
    sizeBytes: Long?,
    automatic: Boolean,
    onAutomatic: (Boolean) -> Unit,
    onCheck: () -> Unit,
    onDownload: () -> Unit,
    onInstall: () -> Unit,
    onOpenStore: () -> Unit,
    outsideStore: Boolean,
    notes: List<Pair<InstalledReleaseNotes.Kind, String>>,
    buildId: String,
    onClose: () -> Unit,
) {
    SettingsPageScaffold("軟體更新", onClose) {
        UpdateHero(state, installed, offered, sizeBytes, outsideStore, onCheck, onDownload, onInstall, onOpenStore)

        io.atmos.weather.ui.SettingsSectionTitle("更新方式")
        IOSV25SettingsGroup {
            IconToggleRow(Icons.Rounded.Autorenew, IOSColors.blue, "自動檢查更新", automatic, onAutomatic)
            Box(Modifier.padding(start = 56.dp).fillMaxWidth().height(.5.dp).background(MaterialTheme.colorScheme.onSurface.copy(alpha = .10f)))
            IOSV25SettingsCell("在 Google Play 查看", "", Icons.Rounded.Shop, IOSColors.green, last = true, onClick = onOpenStore)
        }
        io.atmos.weather.ui.SettingsFootnote(
            if (outsideStore) "這份 thinn-khì 不是從 Google Play 安裝的。打開 Play 商店頁面，之後的更新就會由 Google Play 完成，不用重新安裝。"
            else if (automatic) "有新版本時會通知你。更新由 Google Play 下載，下載時可以繼續使用 App。"
            else "不會自動檢查。需要時回到這裡按「檢查更新」。")

        if (notes.isNotEmpty()) {
            io.atmos.weather.ui.SettingsSectionTitle("thinn-khì ${installed.removePrefix("v")} 的新功能")
            ReleaseNotesCard(notes)
        }

        IOSV25SettingsGroup {
            SettingsDisclosure("版本詳情") {
                Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    DetailLine("目前版本", installed.removePrefix("v"))
                    DetailLine("建置識別碼", buildId)
                }
            }
        }
    }
}

@Composable
private fun DetailLine(label: String, value: String) {
    val palette = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = palette.onSurfaceVariant, fontSize = 15.sp, modifier = Modifier.weight(1f))
        Text(value, color = palette.onSurface, fontSize = 15.sp)
    }
}

/** What the hero says for each state: title, status pill and its tone, and one line below. */
private data class HeroWords(val title: String, val pill: String?, val tone: HeroTone, val caption: String)

private fun heroWords(state: NextOtaState, installed: String, offered: String?, size: String?, outside: Boolean): HeroWords {
    val now = installed.removePrefix("v")
    return when (state) {
        NextOtaState.Checking -> HeroWords("正在檢查更新…", null, HeroTone.NEUTRAL, "thinn-khì $now")
        is NextOtaState.Available -> HeroWords("有新版本可以更新", (offered ?: state.version).removePrefix("v"), HeroTone.NEEDS_ACTION,
            if (outside) "這份 App 不是從 Google Play 安裝的，請到 Play 商店更新。"
            else listOfNotNull(size, "下載時可以繼續使用 App").joinToString(" · "))
        is NextOtaState.Downloading -> HeroWords("正在下載更新", (offered ?: "").removePrefix("v").ifBlank { null }, HeroTone.NEUTRAL,
            if (state.indeterminate) "正在準備下載…" else "已完成 ${(state.progress.coerceIn(0f, 1f) * 100).roundToInt()}%")
        NextOtaState.Verifying -> HeroWords("正在驗證更新", null, HeroTone.NEUTRAL, "馬上就好。")
        NextOtaState.ReadyToInstall -> HeroWords("更新已準備好", (offered ?: "").removePrefix("v").ifBlank { null }, HeroTone.GOOD,
            "安裝時 App 會重新開啟，只要幾秒鐘。")
        NextOtaState.Installing -> HeroWords("正在安裝…", null, HeroTone.NEUTRAL, "App 會自動重新開啟。")
        is NextOtaState.Failed -> HeroWords("這次沒有更新成功", "未完成", HeroTone.NEEDS_ACTION, state.message)
        NextOtaState.UpToDate, NextOtaState.Completed -> HeroWords("已是最新版本", "最新", HeroTone.GOOD, "thinn-khì $now")
        NextOtaState.Idle -> HeroWords("thinn-khì $now", null, HeroTone.NEUTRAL, "此版本已安裝在你的手機。")
    }
}

@Composable
private fun UpdateHero(
    state: NextOtaState, installed: String, offered: String?, sizeBytes: Long?, outside: Boolean,
    onCheck: () -> Unit, onDownload: () -> Unit, onInstall: () -> Unit, onOpenStore: () -> Unit,
) {
    val palette = MaterialTheme.colorScheme
    val context = LocalContext.current
    val size = sizeBytes?.takeIf { it > 0 }?.let { Formatter.formatShortFileSize(context, it) }
    val words = heroWords(state, installed, offered, size, outside)
    IOSV25SettingsGroup {
        UpdateArt(state, (offered?.takeIf { state is NextOtaState.Available || state is NextOtaState.Downloading || state == NextOtaState.ReadyToInstall } ?: installed))
        Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AnimatedContent(words.title, Modifier.weight(1f), transitionSpec = {
                    fadeIn(tween(220, 60)) togetherWith fadeOut(tween(120))
                }, label = "update-title") { t ->
                    Text(t, color = palette.onSurface, fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.SemiBold)
                }
                if (words.pill != null) HeroPill(words.pill, words.tone)
            }
            Text(words.caption, color = if (state is NextOtaState.Failed) palette.error else palette.onSurfaceVariant, fontSize = 15.sp, lineHeight = 21.sp)
            AnimatedVisibility(state is NextOtaState.Downloading,
                enter = fadeIn(tween(200)) + expandVertically(spring(1f, 400f)),
                exit = fadeOut(tween(140)) + shrinkVertically(spring(1f, 400f))) {
                val last = remember { mutableStateOf(NextOtaState.Downloading(0f)) }
                if (state is NextOtaState.Downloading) last.value = state
                ProgressBar(last.value)
            }
            val (label, action, filled) = when (state) {
                is NextOtaState.Available -> Triple(if (outside) "打開 Play 商店" else "立即更新", if (outside) onOpenStore else onDownload, true)
                NextOtaState.ReadyToInstall -> Triple("重新開啟並安裝", onInstall, true)
                is NextOtaState.Failed -> Triple("重試", if (offered != null) onDownload else onCheck, true)
                NextOtaState.Checking, NextOtaState.Verifying, NextOtaState.Installing, is NextOtaState.Downloading -> Triple(null, null, false)
                else -> Triple("檢查更新", onCheck, false)
            }
            if (label != null && action != null) {
                if (filled) GlassButton(onClick = action, modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) { Text(label) }
                else GlassOutlinedButton(onClick = action, modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) { Text(label) }
            }
        }
    }
}

@Composable
private fun HeroPill(text: String, tone: HeroTone) {
    val c = when (tone) { HeroTone.GOOD -> IOSColors.green; HeroTone.NEEDS_ACTION -> IOSColors.orange; HeroTone.NEUTRAL -> MaterialTheme.colorScheme.onSurfaceVariant }
    Row(Modifier.clip(RoundedCornerShape(99.dp)).background(c.copy(alpha = .14f)).padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(c))
        Spacer(Modifier.width(6.dp))
        Text(text, color = c, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}

@Composable
private fun ProgressBar(state: NextOtaState.Downloading) {
    val p = state.progress.coerceIn(0f, 1f)
    val reduce = rememberAppleReduceMotion()
    val shown by animateFloatAsState(p, if (reduce) snap() else spring(1f, 120f), label = "update-progress")
    // Read in the draw phase only: reading it here recomposed the page every frame (it stuttered).
    val travel: State<Float> = if (state.indeterminate && !reduce)
        rememberInfiniteTransition(label = "update-unknown").animateFloat(-.3f, 1f,
            infiniteRepeatable(tween(1400, easing = LinearEasing)), label = "update-travel")
    else remember { mutableFloatStateOf(0f) }
    val blue = MaterialTheme.colorScheme.primary
    Canvas(Modifier.fillMaxWidth().padding(top = 2.dp).height(6.dp).clip(RoundedCornerShape(99.dp))
        .semantics { progressBarRangeInfo = if (state.indeterminate) ProgressBarRangeInfo.Indeterminate else ProgressBarRangeInfo(p, 0f..1f) }) {
        drawRoundRect(Color(0x338E8E93), cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height / 2))
        val start = if (state.indeterminate) travel.value * size.width else 0f
        val length = if (state.indeterminate) size.width * .3f else size.width * shown
        drawRoundRect(blue, Offset(start, 0f), Size(length, size.height), androidx.compose.ui.geometry.CornerRadius(size.height / 2))
    }
}

/**
 * The picture: the version tile floating on a soft night-sky glow. Rings spread out from it
 * while it checks or downloads, a progress arc wraps it during the download, and a badge pops
 * in at its corner — a green check when up to date, a blue arrow when there is something new.
 */
@Composable
private fun UpdateArt(state: NextOtaState, version: String) {
    val palette = MaterialTheme.colorScheme
    val dark = palette.background.red < .5f
    val reduce = rememberAppleReduceMotion()
    val busy = state == NextOtaState.Checking || state is NextOtaState.Downloading || state == NextOtaState.Verifying || state == NextOtaState.Installing
    val ripple: State<Float> = if (busy && !reduce)
        rememberInfiniteTransition(label = "update-rings").animateFloat(0f, 1f,
            infiniteRepeatable(tween(2600, easing = LinearEasing)), label = "update-ring")
    else remember { mutableFloatStateOf(.35f) }
    // The tile settles in once when the page opens.
    val enter = remember { Animatable(if (reduce) 1f else 0f) }
    LaunchedEffect(Unit) { enter.animateTo(1f, spring(.62f, 260f)) }
    val progress = (state as? NextOtaState.Downloading)?.takeIf { !it.indeterminate }?.progress?.coerceIn(0f, 1f)
    val arc by animateFloatAsState(progress ?: if (state == NextOtaState.ReadyToInstall) 1f else 0f,
        if (reduce) snap() else spring(1f, 120f), label = "update-arc")
    val arcAlpha by animateFloatAsState(if (progress != null || state == NextOtaState.ReadyToInstall) 1f else 0f, tween(260), label = "update-arc-alpha")
    val accent = when (state) {
        NextOtaState.UpToDate, NextOtaState.Completed, NextOtaState.ReadyToInstall -> IOSColors.green
        is NextOtaState.Available -> IOSColors.blue
        is NextOtaState.Failed -> IOSColors.orange
        else -> palette.primary
    }
    val glow by animateColorAsState(accent, tween(500), label = "update-glow")
    val top = if (dark) Color(0xFF101A2C) else Color(0xFFDDE9F6)
    val bottom = if (dark) Color(0xFF1C2433) else Color(0xFFF4EEF2)
    Box(Modifier.fillMaxWidth().height(200.dp).background(Brush.verticalGradient(listOf(top, bottom))), contentAlignment = Alignment.Center) {
        Canvas(Modifier.matchParentSize()) {
            val c = Offset(size.width / 2, size.height / 2)
            val base = 52.dp.toPx()
            drawCircle(Brush.radialGradient(listOf(glow.copy(alpha = if (dark) .34f else .24f), Color.Transparent), c, base * 2.6f), base * 2.6f, c)
            for (i in 0 until 3) {
                val p = (ripple.value + i / 3f) % 1f
                drawCircle(glow.copy(alpha = (1f - p) * (if (busy) .30f else .14f)), base + p * base * 1.3f, c, style = Stroke(1.5.dp.toPx()))
            }
            if (arcAlpha > 0f) {
                val r = base + 8.dp.toPx()
                drawCircle(glow.copy(alpha = .18f * arcAlpha), r, c, style = Stroke(5.dp.toPx()))
                drawArc(glow.copy(alpha = arcAlpha), -90f, 360f * arc, false, Offset(c.x - r, c.y - r), Size(r * 2, r * 2),
                    style = Stroke(5.dp.toPx(), cap = StrokeCap.Round))
            }
        }
        Box(Modifier.graphicsLayer {
            val e = enter.value; scaleX = .86f + .14f * e; scaleY = .86f + .14f * e; alpha = e.coerceIn(0f, 1f)
        }) {
            UpdateVersionArtwork(version, 88.dp)
            val badge: Pair<androidx.compose.ui.graphics.vector.ImageVector, Color>? = when (state) {
                NextOtaState.UpToDate, NextOtaState.Completed, NextOtaState.ReadyToInstall -> Icons.Rounded.Check to IOSColors.green
                is NextOtaState.Available -> Icons.Rounded.ArrowDownward to IOSColors.blue
                is NextOtaState.Failed -> Icons.Rounded.PriorityHigh to IOSColors.orange
                else -> null
            }
            AnimatedContent(badge, Modifier.align(Alignment.BottomEnd).offset(8.dp, 8.dp), transitionSpec = {
                (fadeIn(tween(160)) + scaleIn(spring(.5f, 500f), initialScale = .4f)) togetherWith fadeOut(tween(100))
            }, label = "update-badge") { b ->
                if (b != null) Box(Modifier.size(30.dp).clip(CircleShape).background(if (dark) Color(0xFF1C2433) else Color.White).padding(3.dp)
                    .clip(CircleShape).background(b.second), contentAlignment = Alignment.Center) {
                    Icon(b.first, null, tint = Color.White, modifier = Modifier.size(16.dp))
                } else Spacer(Modifier.size(30.dp))
            }
        }
    }
}

/** The installed version's notes: the lead line, then each section under a small icon tile. */
@Composable
private fun ReleaseNotesCard(notes: List<Pair<InstalledReleaseNotes.Kind, String>>) {
    val palette = MaterialTheme.colorScheme
    IOSV25SettingsGroup {
        // r135: one line height (21 sp) for every line, 8 dp between items, and an empty line
        // (after "。") as tall as one line of text.
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            @Composable fun header(icon: androidx.compose.ui.graphics.vector.ImageVector, tint: Color, title: String, top: Boolean) =
                Row(Modifier.padding(top = if (top) 0.dp else 10.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    IOSIconTile(icon, tint, 24.dp)
                    Spacer(Modifier.width(10.dp))
                    Text(title, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = palette.onSurface)
                }
            // r136: the opening paragraph has a heading and icon of its own, like 改進 and 錯誤修正.
            if (notes.firstOrNull()?.first == InstalledReleaseNotes.Kind.LEAD) header(Icons.Rounded.NewReleases, IOSColors.blue, "本次重點", true)
            notes.forEachIndexed { i, (kind, line) ->
                when (kind) {
                    InstalledReleaseNotes.Kind.LEAD -> Text(line, fontSize = 15.sp, lineHeight = 21.sp, color = palette.onSurfaceVariant)
                    InstalledReleaseNotes.Kind.SECTION -> {
                        val fixes = line.contains("修正")
                        header(if (fixes) Icons.Rounded.Build else Icons.Rounded.AutoAwesome, if (fixes) IOSColors.gray else IOSColors.purple, line, i == 0)
                    }
                    // An empty line in the notes (after "。") is an empty line on screen.
                    InstalledReleaseNotes.Kind.GAP -> Spacer(Modifier.height(5.dp))
                    InstalledReleaseNotes.Kind.BULLET -> Row(Modifier.padding(start = 4.dp)) {
                        Box(Modifier.padding(top = 9.dp, end = 10.dp).size(5.dp).clip(CircleShape).background(palette.primary.copy(alpha = .7f)))
                        Text(line, fontSize = 15.sp, lineHeight = 21.sp, color = palette.onSurface)
                    }
                }
            }
        }
    }
}

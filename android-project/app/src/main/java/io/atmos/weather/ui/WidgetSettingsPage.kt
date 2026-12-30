package io.atmos.weather.ui

import android.content.Context
import androidx.compose.animation.AnimatedContent
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.foundation.layout.offset
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.atmos.weather.widgets.WidgetCustom
import io.atmos.weather.widgets.WidgetStyle
import io.atmos.weather.widgets.WidgetSync
import io.atmos.weather.ui.AppText as Text
import kotlin.math.roundToInt
import kotlin.math.sin

private val WidgetSpring = spring<Float>(dampingRatio = .82f, stiffness = 380f)

/**
 * 設定 › 小工具. A live widget on a sample wallpaper sits at the top and acts out every change
 * below it, as it happens. The options are grouped by what they change: the card, the
 * picture widgets, text and numbers, the clock, the buddy, what is shown, a tap, and privacy.
 */
@Composable fun WidgetSettingsPage(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val p = remember { ctx.getSharedPreferences("thinn_settings", Context.MODE_PRIVATE) }
    val palette = MaterialTheme.colorScheme
    var look by remember { mutableStateOf(WidgetStyle.read(ctx)) }
    var custom by remember { mutableStateOf(WidgetCustom.read(ctx)) }
    var textScale by remember { mutableFloatStateOf(io.atmos.weather.widgets.WidgetTypography.read(ctx)) }
    var motion by remember { mutableStateOf(p.getBoolean("widget_motion_enabled", true)) }
    var form by remember { mutableStateOf(io.atmos.weather.widgets.game.BuddyGame.peek(ctx).look.form) }
    var petHaptic by remember { mutableStateOf(p.getBoolean("widget_pet_haptic", true)) }
    var agenda by remember { mutableStateOf(p.getBoolean("widget_show_agenda", true)) }
    fun saveLook(v: WidgetStyle.Settings) { look = v; WidgetStyle.save(ctx, v) }
    var card by remember { mutableStateOf(io.atmos.weather.widgets.CardTheme.read(ctx)) }
    fun saveCard(v: io.atmos.weather.widgets.CardTheme.Settings) { card = v; io.atmos.weather.widgets.CardTheme.save(ctx, v) }
    fun saveCustom(v: WidgetCustom.Settings) { custom = v; WidgetCustom.save(ctx, v) }
    fun flag(key: String, v: Boolean) { p.edit().putBoolean(key, v).apply(); WidgetSync.refreshCached(ctx) }

    val manager = remember { android.appwidget.AppWidgetManager.getInstance(ctx) }
    val canPin = remember { manager.isRequestPinAppWidgetSupported }
    var tab by androidx.compose.runtime.saveable.rememberSaveable { mutableIntStateOf(0) }

    SettingsPageScaffold("小工具", onBack) {
        // 1. What it will look like.
        IOSV25SettingsGroup {
            CardLivePreview(card, custom, form, motion, agenda, Modifier.padding(10.dp))
        }

        // 2. Put one on the home screen: a row of cards, one tap each.
        SettingsSectionTitle("加入桌面")
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            buddyWidgetKinds.forEach { w -> WidgetAddCard(w, canPin) { runCatching { manager.requestPinAppWidget(android.content.ComponentName(ctx, w.receiver), null, null) } } }
        }
        if (!canPin) SettingsFootnote("請長按桌面 › 小工具 › thinn-khì。")

        // 3. Change it, one topic at a time.
        Spacer(Modifier.height(6.dp))
        LiquidSegments(listOf("外觀", "內容", "夥伴", "隱私"), tab, { tab = it }, Modifier.fillMaxWidth().height(44.dp),
            fill = AppleFace.chosen(palette.background.red < .5f), track = palette.onSurface.copy(alpha = .08f), ink = palette.onSurface, inkOn = if (palette.background.red < .5f) Color.White else palette.primary,
            darkGlass = palette.background.red < .5f, raised = true)
        AnimatedContent(tab, transitionSpec = {
            val dir = if (targetState > initialState) 1 else -1
            (fadeIn(tween(220)) + androidx.compose.animation.slideInHorizontally(spring(.9f, 380f)) { dir * it / 6 }) togetherWith
                (fadeOut(tween(140)) + androidx.compose.animation.slideOutHorizontally(tween(180)) { -dir * it / 6 })
        }, label = "widget-tab") { t ->
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                when (t) {
                    0 -> {
                    SettingsSectionTitle("卡片")
                    IOSV25SettingsGroup {
                        Column(Modifier.padding(horizontal = 10.dp, vertical = 10.dp)) {
                            CardModeTiles(card) { saveCard(card.copy(mode = it)) }
                        }
                        AnimatedVisibility(card.mode == io.atmos.weather.widgets.CardTheme.Mode.CUSTOM,
                            enter = fadeIn(tween(240)) + expandVertically(spring(.9f, 320f)), exit = fadeOut(tween(160)) + shrinkVertically(spring(1f, 500f))) {
                            Column {
                                GlassDivider()
                                CustomColorStudio(card) { saveCard(it) }
                            }
                        }
                        AnimatedVisibility(card.mode != io.atmos.weather.widgets.CardTheme.Mode.CLEAR,
                            enter = fadeIn(tween(200)) + expandVertically(spring(1f, 380f)), exit = fadeOut(tween(140)) + shrinkVertically(spring(1f, 500f))) {
                            Column {
                                GlassDivider()
                                PercentSlider("不透明度", card.opacity, { card = card.copy(opacity = it.coerceAtLeast(.3f)) }, .3f..1f) { saveCard(card) }
                            }
                        }
                        GlassDivider()
                        ChoiceRow("圓角", WidgetCustom.Corner.entries.map { it.label }, custom.corner.ordinal) { saveCustom(custom.copy(corner = WidgetCustom.Corner.entries[it])) }
                    }

                    SettingsSectionTitle("文字與數字")
                    IOSV25SettingsGroup {
                        Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("文字大小", color = palette.onSurface, fontSize = 16.sp)
                                Text("${(textScale * 100).roundToInt()}%", color = palette.onSurfaceVariant, fontSize = 15.sp)
                            }
                            Text("天氣夥伴  21°", fontSize = (24f * textScale).sp, lineHeight = (32f * textScale).sp, color = palette.onSurface,
                                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp))
                            GlassSlider(textScale, { textScale = it }, Modifier.fillMaxWidth(), valueRange = .8f..1.6f, steps = 7,
                                onValueChangeFinished = { io.atmos.weather.widgets.WidgetTypography.save(ctx, textScale) })
                        }
                        GlassDivider()
                        ChoiceRow("數字字型", WidgetCustom.NumberFont.entries.map { it.label }, custom.numbers.ordinal) { saveCustom(custom.copy(numbers = WidgetCustom.NumberFont.entries[it])) }
                        GlassDivider()
                        Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("溫度曲線顏色", color = palette.onSurface, fontSize = 16.sp)
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                WidgetCustom.Accent.entries.forEach { a ->
                                    val on = a == custom.accent
                                    val grow by animateFloatAsState(if (on) 1.12f else 1f, spring(.55f, 500f), label = "accent")
                                    Box(Modifier.size(34.dp).graphicsLayer { scaleX = grow; scaleY = grow }.clip(CircleShape)
                                        .background(Brush.linearGradient(listOf(Color(a.start), Color(a.end))))
                                        .border(if (on) 2.5.dp else 0.dp, palette.primary, CircleShape)
                                        .clickable(onClickLabel = a.label) { saveCustom(custom.copy(accent = a)) })
                                }
                            }
                        }
                    }

                    }
                    1 -> {
                    SettingsSectionTitle("時鐘")
                    IOSV25SettingsGroup {
                        ChoiceRow("時間格式", WidgetCustom.Clock.entries.map { it.label }, custom.clock.ordinal) { saveCustom(custom.copy(clock = WidgetCustom.Clock.entries[it])) }
                        GlassDivider()
                        PercentSlider("時鐘大小", custom.clockScale, { custom = custom.copy(clockScale = it) }, .8f..1.5f) { saveCustom(custom) }
                        GlassDivider()
                        GlassToggle("顯示日期", "", custom.showDate) { saveCustom(custom.copy(showDate = it)) }
                    }

                    SettingsSectionTitle("顯示的資訊")
                    IOSV25SettingsGroup {
                        PercentSlider("逐時顯示", custom.hours.toFloat(), { custom = custom.copy(hours = it.roundToInt()) }, 3f..8f, steps = 4, format = { "${it.roundToInt()} 小時" }) { saveCustom(custom) }
                        GlassDivider()
                        GlassToggle("地點", "", custom.showCity) { saveCustom(custom.copy(showCity = it)) }; GlassDivider()
                        GlassToggle("天氣描述", "", custom.showCondition) { saveCustom(custom.copy(showCondition = it)) }; GlassDivider()
                        GlassToggle("體感溫度", "", custom.showFeels) { saveCustom(custom.copy(showFeels = it)) }; GlassDivider()
                        GlassToggle("溫度曲線", "", custom.showCurve) { saveCustom(custom.copy(showCurve = it)) }; GlassDivider()
                        GlassToggle("天氣圖示", "", custom.showGlyphs) { saveCustom(custom.copy(showGlyphs = it)) }; GlassDivider()
                        GlassToggle("降雨機率", "", custom.showRain) { saveCustom(custom.copy(showRain = it)) }; GlassDivider()
                        GlassToggle("更新時間", "", custom.showUpdated) { saveCustom(custom.copy(showUpdated = it)); flag("widget_show_updated", it) }; GlassDivider()
                        GlassToggle("下一個事項", "", agenda) { agenda = it; flag("widget_show_agenda", it) }
                    }

                    SettingsSectionTitle("點一下小工具")
                    IOSV25SettingsGroup {
                        TapPreview(custom.tap, Modifier.padding(10.dp))
                        ChoiceRow("打開", WidgetCustom.Tap.entries.map { it.label }, custom.tap.ordinal) { saveCustom(custom.copy(tap = WidgetCustom.Tap.entries[it])) }
                    }

                    }
                    2 -> {
                    SettingsSectionTitle("Q 版夥伴")
                    BuddyMoodCard()
                    IOSV25SettingsGroup {
                        GlassToggle("顯示夥伴", "", card.buddy) { saveCard(card.copy(buddy = it)) }
                        AnimatedVisibility(card.buddy, enter = fadeIn(tween(200)) + expandVertically(spring(1f, 380f)), exit = fadeOut(tween(140)) + shrinkVertically(spring(1f, 500f))) {
                            Column {
                                GlassDivider()
                                ChoiceRow("造型", io.atmos.weather.widgets.game.Shape.entries.map { it.label }, form.ordinal) { i -> form = io.atmos.weather.widgets.game.Shape.entries[i]; io.atmos.weather.widgets.game.BuddyGame.load(ctx).let { s -> s.look.form = form; io.atmos.weather.widgets.game.BuddyGame.store(ctx, s) }; WidgetSync.refreshCached(ctx) }
                                GlassDivider()
                                ChoiceRow("大小", WidgetCustom.BuddySize.entries.map { it.label }, custom.buddySize.ordinal) { saveCustom(custom.copy(buddySize = WidgetCustom.BuddySize.entries[it])) }
                                GlassDivider()
                                GlassToggle("動畫", "", motion) { motion = it; flag("widget_motion_enabled", it) }
                                GlassDivider()
                                GlassToggle("摸摸時震動", "", petHaptic) { petHaptic = it; p.edit().putBoolean("widget_pet_haptic", it).apply() }
                            }
                        }
                    }

                    }
                    else -> {
                    SettingsSectionTitle("鎖定畫面與隱私")
                    IOSV25SettingsGroup {
                        PrivacyPreview(custom, Modifier.padding(10.dp))
                        ChoiceRow("鬧鐘與事項名稱", WidgetCustom.Privacy.entries.map { it.label }, custom.hidePersonal.ordinal) { saveCustom(custom.copy(hidePersonal = WidgetCustom.Privacy.entries[it])) }
                        GlassDivider()
                        ChoiceRow("地點", WidgetCustom.Privacy.entries.map { it.label }, custom.hidePlace.ordinal) { saveCustom(custom.copy(hidePlace = WidgetCustom.Privacy.entries[it])) }
                        GlassDivider()
                        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                            Text("自訂一句話", color = palette.onSurface, fontSize = 16.sp)
                            androidx.compose.material3.OutlinedTextField(custom.note, { custom = custom.copy(note = it.take(40)) }, Modifier.fillMaxWidth(), singleLine = true,
                                placeholder = { Text("例如：出門記得帶鑰匙", color = palette.onSurfaceVariant, fontSize = 15.sp) })
                            GlassOutlinedButton(onClick = { saveCustom(custom) }, modifier = Modifier.padding(top = 6.dp)) { Text("套用") }
                        }
                    }
                    }
                }
            }
        }
        GlassButton(onClick = { WidgetSync.request(ctx) }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { Text("立即更新桌面天氣") }
    }
}

/**
 * The real widget, drawn by the same code as on the home screen, on a sample wallpaper. The chips
 * switch between the eight widgets; the Q character moves, and a tap on it plays a reaction.
 */
@Composable private fun CardLivePreview(card: io.atmos.weather.widgets.CardTheme.Settings, custom: WidgetCustom.Settings, form: io.atmos.weather.widgets.game.Shape, motion: Boolean, agenda: Boolean, modifier: Modifier) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val palette = MaterialTheme.colorScheme
    val kinds = io.atmos.weather.widgets.CardKind.entries
    var kind by androidx.compose.runtime.saveable.rememberSaveable { mutableIntStateOf(0) }
    val drift = remember { mutableFloatStateOf(.3f) }
    val names = listOf("天氣", "時鐘", "預報", "出門", "城市", "警報", "逐時", "空氣")
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth().height(236.dp).clip(RoundedCornerShape(22.dp)), contentAlignment = Alignment.Center) {
            Wallpaper(Modifier.fillMaxSize(), drift)
            val wDp = (maxWidth.value - 28f).coerceAtMost(380f)
            val hDp = 170f
            val shown = kinds[kind]
            val picture by androidx.compose.runtime.produceState<io.atmos.weather.widgets.CardPicture?>(null, card, custom, shown, wDp, agenda) {
                // Slider drags and colour picks change these every frame: wait until they settle, then draw
                // once (drawing a widget bitmap per frame, plus a cross-fade each time, made the page stutter).
                if (value != null) kotlinx.coroutines.delay(180)
                value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                    runCatching { io.atmos.weather.widgets.cardPicture(ctx, shown, io.atmos.weather.widgets.OpticalWidgetData.read(ctx), wDp, hDp) }.getOrNull()
                }
            }
            // Cross-fades only when you pick another card; a new picture of the same card just swaps in.
            AnimatedContent(kind to (picture != null), transitionSpec = { (fadeIn(tween(260)) + androidx.compose.animation.scaleIn(spring(.8f, 400f), .96f)) togetherWith fadeOut(tween(160)) },
                label = "card-preview") { target ->
                val pic = picture.takeIf { target.second }
                Box(Modifier.size(wDp.dp, hDp.dp)) {
                    if (pic != null) {
                        pic.back?.let { androidx.compose.foundation.Image(it.asImageBitmap(), null, Modifier.fillMaxSize().clip(RoundedCornerShape(pic.corner.dp)), contentScale = androidx.compose.ui.layout.ContentScale.FillBounds) }
                        androidx.compose.foundation.Image(pic.bitmap.asImageBitmap(), null, Modifier.fillMaxSize())
                        pic.buddy?.let { spot ->
                            val entry = io.atmos.weather.widgets.Q3Resources.of(form.drawn(pic.buddyKind), pic.palette)
                            var taps by remember { mutableIntStateOf(0) }
                            // Another shape has to be filmed first; as soon as it is, it takes the place of the drawn one.
                            val here = androidx.compose.ui.platform.LocalContext.current; var filmed by remember { mutableIntStateOf(0) }
                            LaunchedEffect(form, pic.buddyKind) { repeat(40) { kotlinx.coroutines.delay(1500); if (motion && kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { io.atmos.weather.widgets.BuddyFrames.get(here, pic.buddyKind, null) } != null) { filmed++; return@LaunchedEffect } } }
                            androidx.compose.ui.viewinterop.AndroidView({ c -> android.widget.ImageView(c) },
                                Modifier.offset(spot.x.dp, spot.y.dp).size(spot.w.dp)
                                    .clickable(onClickLabel = "摸摸頭") { taps++ },
                                update = { iv ->
                                    val res = when {
                                        !motion -> entry.still
                                        taps > 0 -> entry.reactionDrawables[(taps - 1) % entry.reactionDrawables.size]
                                        else -> entry.moving
                                    }
                                    if (iv.tag != "$res/$taps/$form/$filmed") {
                                        // The game's own companion, as the widget shows it; the drawn one until it has been filmed.
                                        val own = if (!motion) null else io.atmos.weather.widgets.BuddyFrames.drawable(iv.context, pic.buddyKind, if (taps > 0) io.atmos.weather.widgets.Q3Resources.Reaction.entries[(taps - 1) % entry.reactionDrawables.size].name else null)
                                        iv.tag = "$res/$taps/$form/$filmed"; if (own != null) iv.setImageDrawable(own) else iv.setImageResource(res)
                                        (iv.drawable as? android.graphics.drawable.Animatable)?.start()
                                    }
                                })
                        }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            names.forEachIndexed { i, label ->
                val on = i == kind
                val fill = if (on) palette.primary else plainFace()
                Box(Modifier.iosJellyPress().appleFace(fill, on).clickable(onClickLabel = label) { kind = i }.padding(horizontal = 14.dp, vertical = 8.dp)) {
                    Text(label, color = io.atmos.weather.ui.inkWithFace(if (on) palette.onPrimary else palette.onSurface), fontSize = 14.sp)
                }
            }
        }
    }
}

/** One widget to add: a small picture of it, its name, and the 加入 button. */
@Composable private fun WidgetAddCard(w: BuddyWidgetKind, canPin: Boolean, onAdd: () -> Unit) {
    val palette = MaterialTheme.colorScheme
    // r129: compared by class, not by class name, so R8 renaming can never change the picture.
    val (icon, colors) = when (w.receiver) {
        io.atmos.weather.widgets.WeatherBuddyWidgetReceiver::class.java -> Icons.Rounded.WbSunny to listOf(Color(0xFF4A90E2), Color(0xFF8CC8F5))
        io.atmos.weather.widgets.BuddyClockWidgetReceiver::class.java -> Icons.Rounded.Schedule to listOf(Color(0xFF5856D6), Color(0xFF9D9BF5))
        io.atmos.weather.widgets.BuddyForecastWidgetReceiver::class.java -> Icons.Rounded.CalendarMonth to listOf(Color(0xFF34C759), Color(0xFF8EE3A8))
        io.atmos.weather.widgets.BuddyOutingWidgetReceiver::class.java -> Icons.Rounded.Umbrella to listOf(Color(0xFF0FA3B1), Color(0xFF7FD6E3))
        io.atmos.weather.widgets.ThinnCityWidgetReceiver::class.java -> Icons.Rounded.LocationCity to listOf(Color(0xFFFF9F0A), Color(0xFFFFD08A))
        io.atmos.weather.widgets.ThinnHourlyWidgetReceiver::class.java -> Icons.Rounded.ShowChart to listOf(Color(0xFF2F7BF5), Color(0xFF7FD4FF))
        else -> Icons.Rounded.Warning to listOf(Color(0xFFFF453A), Color(0xFFFF9F0A))
    }
    Column(Modifier.width(150.dp).clip(RoundedCornerShape(22.dp)).background(palette.surface).border(.6.dp, palette.outlineVariant.copy(alpha = .5f), RoundedCornerShape(22.dp))
        .clickable(enabled = canPin, onClickLabel = "加入 ${w.title}", onClick = onAdd).padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.fillMaxWidth().height(84.dp).clip(RoundedCornerShape(16.dp)).background(Brush.linearGradient(colors))
            .drawBehind { drawRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = .28f), Color.Transparent), 0f, size.height * .6f)) }, contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = Color.White, modifier = Modifier.size(38.dp))
        }
        Text(w.title, color = palette.onSurface, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        Text(w.note, color = palette.onSurfaceVariant, fontSize = 14.sp, maxLines = 2, lineHeight = 18.sp, modifier = Modifier.height(36.dp))
        if (canPin) Box(Modifier.fillMaxWidth().height(34.dp).appleFace(palette.primary, true), contentAlignment = Alignment.Center) {
            Text("加入", color = palette.onPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

/** A labelled slider showing its value as a percentage (or with [format]). */
@Composable private fun PercentSlider(title: String, value: Float, onChange: (Float) -> Unit, range: ClosedFloatingPointRange<Float> = 0f..1f,
    steps: Int = 0, format: (Float) -> String = { "${(it * 100).roundToInt()}%" }, onDone: () -> Unit) {
    val palette = MaterialTheme.colorScheme
    Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(title, color = palette.onSurface, fontSize = 16.sp)
            Text(format(value), color = palette.onSurfaceVariant, fontSize = 15.sp)
        }
        GlassSlider(value, onChange, Modifier.fillMaxWidth(), valueRange = range, steps = steps, onValueChangeFinished = onDone)
    }
}

/** A labelled row of chips; the chosen one is filled. */
@Composable private fun ChoiceRow(title: String, labels: List<String>, selected: Int, onPick: (Int) -> Unit) {
    val palette = MaterialTheme.colorScheme
    Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, color = palette.onSurface, fontSize = 16.sp)
        @OptIn(ExperimentalLayoutApi::class)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            labels.forEachIndexed { i, l -> io.atmos.weather.life.GlassChip(l, i == selected) { onPick(i) } }
        }
    }
}

/** The sample wallpaper: two soft lights drifting slowly, read only while drawing. */
@Composable private fun Wallpaper(modifier: Modifier, drift: State<Float>) {
    Canvas(modifier) {
        drawRect(Brush.linearGradient(listOf(Color(0xFF2B4C9B), Color(0xFF7A57C9), Color(0xFFF08A6C)), Offset.Zero, Offset(size.width, size.height)))
        val t = drift.value * 2f * Math.PI.toFloat()
        drawCircle(Color(0xFFFFD36B).copy(alpha = .85f), size.minDimension * .26f,
            Offset(size.width * (.24f + .05f * sin(t)), size.height * (.32f + .06f * kotlin.math.cos(t))))
        drawCircle(Color.White.copy(alpha = .55f), size.minDimension * .2f,
            Offset(size.width * (.74f - .05f * sin(t)), size.height * (.66f + .05f * sin(t * 2))))
        drawCircle(Color(0xFF5BE0C8).copy(alpha = .45f), size.minDimension * .16f, Offset(size.width * .55f, size.height * .18f))
    }
}

/** The widget as it will look: every option on the page changes it with a spring. */
@Composable private fun WidgetLivePreview(look: WidgetStyle.Settings, custom: WidgetCustom.Settings, textScale: Float, motion: Boolean, agenda: Boolean, modifier: Modifier) {
    val reduce = rememberAppleReduceMotion()
    // Like the other settings pictures: the wallpaper drifts and the buddy floats for a few
    // cycles, then both rest (they start again whenever the page is opened).
    // The wallpaper stays still: a blurred copy of a moving picture was the page's main cost.
    val drift = remember { mutableFloatStateOf(.3f) }
    val bob = rememberArtLoop(3600, .5f)
    val float = remember(motion) { derivedStateOf { if (!motion) 0f else .5f - .5f * kotlin.math.cos(bob.value * 2f * Math.PI.toFloat()) } }
    val glassy = look.mode == WidgetStyle.Mode.GLASS || look.mode == WidgetStyle.Mode.AUTO
    val solid = look.mode == WidgetStyle.Mode.SOLID
    val clear = look.mode == WidgetStyle.Mode.CLEAR
    val ink = when {
        look.ink == WidgetStyle.Ink.DARK -> Color(0xFF1C1C1E)
        look.ink == WidgetStyle.Ink.LIGHT -> Color.White
        solid -> Color(WidgetStyle.palette(look, true, 0).ink)
        else -> Color.White
    }
    val inkShown by animateColorAsState(ink, tween(240), label = "ink")
    val fill by animateColorAsState(when {
        solid -> Color(look.color).copy(alpha = look.alpha)
        glassy -> Color.White.copy(alpha = .06f + .30f * look.glassOpacity + .18f * look.frost)
        else -> Color.White.copy(alpha = 0f)
    }, tween(260), label = "fill")
    val frost by animateFloatAsState(if (glassy) look.frost else 0f, WidgetSpring, label = "frost")
    val edge by animateFloatAsState(if (glassy) 1f else 0f, WidgetSpring, label = "edge")
    val corner by animateDpAsState((custom.corner.dp ?: 24f).dp, spring(.8f, 380f), label = "corner")
    val clock by animateFloatAsState(custom.clockScale * textScale, WidgetSpring, label = "clock")
    val buddyScale by animateFloatAsState(if (look.buddy) custom.buddySize.scale else 0f, spring(.6f, 420f), label = "buddy")
    val numbers = remember(custom.numbers) { FontFamily(WidgetCustom.typeface(custom, false)) }
    val shadowed = custom.shadow || clear
    val textShadow = if (shadowed) androidx.compose.ui.graphics.Shadow(Color.Black.copy(alpha = .45f), Offset(0f, 2f), 6f) else null
    val accent = listOf(Color(custom.accent.start), Color(custom.accent.end))

    Box(modifier.fillMaxWidth().height(262.dp).clip(RoundedCornerShape(22.dp)), contentAlignment = Alignment.Center) {
        Wallpaper(Modifier.fillMaxSize(), drift)
        Box(Modifier.fillMaxWidth(.92f).widthIn(max = 400.dp).height(212.dp).clip(RoundedCornerShape(corner))) {
            // Frosted glass: the wallpaper behind the card, blurred by the frost.
            if (glassy) Wallpaper(Modifier.fillMaxSize().blur((2f + 26f * frost).dp), drift)
            Box(Modifier.fillMaxSize().background(fill))
            // Grain: the points are worked out once per size and then only redrawn at the new strength.
            if (frost > .01f) Box(Modifier.fillMaxSize().drawWithCache {
                var seed = 0x1F2E3D
                val n = (size.width * size.height / 260f).toInt().coerceAtMost(2400)
                val light = ArrayList<Offset>(n / 2 + 1); val dark = ArrayList<Offset>(n / 2 + 1)
                repeat(n) { i ->
                    seed = seed * 1103515245 + 12345; val x = ((seed ushr 8) and 0xFFFF) / 65535f * size.width
                    seed = seed * 1103515245 + 12345; val y = ((seed ushr 8) and 0xFFFF) / 65535f * size.height
                    (if (i % 2 == 0) light else dark).add(Offset(x, y))
                }
                onDrawBehind {
                    drawPoints(light, androidx.compose.ui.graphics.PointMode.Points, Color.White.copy(alpha = .14f * frost), 1.8f)
                    drawPoints(dark, androidx.compose.ui.graphics.PointMode.Points, Color.Black.copy(alpha = .08f * frost), 1.8f)
                }
            })
            if (edge > .01f) Box(Modifier.fillMaxSize().border(1.2.dp, Brush.linearGradient(listOf(Color.White.copy(alpha = .75f * edge), Color.White.copy(alpha = .08f * edge),
                Color.White.copy(alpha = .4f * edge))), RoundedCornerShape(corner)))

            Row(Modifier.fillMaxSize().padding(14.dp)) {
                if (custom.buddySide == WidgetCustom.Side.LEFT) PreviewBuddy(buddyScale, float)
                Column(Modifier.weight(1f).fillMaxHeight()) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        androidx.compose.foundation.text.BasicText("10:24", style = TextStyle(color = inkShown, fontSize = (30f * clock).sp,
                            fontFamily = numbers, fontWeight = if (custom.numbers == WidgetCustom.NumberFont.LIGHT) FontWeight.Light else FontWeight.SemiBold, shadow = textShadow))
                        Spacer(Modifier.width(8.dp))
                        androidx.compose.foundation.text.BasicText("24°", style = TextStyle(color = inkShown, fontSize = (22f * textScale).sp, fontFamily = numbers, shadow = textShadow),
                            modifier = Modifier.padding(bottom = 3.dp))
                    }
                    PreviewLine(custom.showDate, "12月8日 週二", inkShown.copy(alpha = .85f), textScale, textShadow)
                    PreviewLine(custom.showCity || custom.showCondition,
                        listOfNotNull(if (custom.showCity) (if (custom.hidePlace == WidgetCustom.Privacy.ALWAYS) "目前位置" else "臺北") else null,
                            if (custom.showCondition) "晴時多雲" else null).joinToString(" · "), inkShown.copy(alpha = .85f), textScale, textShadow)
                    PreviewLine(custom.showFeels, "體感 26°", inkShown.copy(alpha = .75f), textScale, textShadow)
                    Spacer(Modifier.weight(1f))
                    PreviewHours(custom, inkShown, accent, textScale)
                    PreviewLine(custom.showUpdated || agenda, listOfNotNull(if (agenda) "07:00 晨跑" else null, if (custom.showUpdated) "剛剛更新" else null).joinToString(" · "),
                        inkShown.copy(alpha = .65f), textScale * .9f, textShadow)
                }
                if (custom.buddySide == WidgetCustom.Side.RIGHT) PreviewBuddy(buddyScale, float)
            }
        }
    }
}

@Composable private fun PreviewLine(shown: Boolean, text: String, color: Color, scale: Float, shadow: androidx.compose.ui.graphics.Shadow?) {
    AnimatedVisibility(shown && text.isNotEmpty(), enter = fadeIn(tween(200)) + expandVertically(spring(1f, 420f)), exit = fadeOut(tween(140)) + shrinkVertically(spring(1f, 520f))) {
        androidx.compose.foundation.text.BasicText(I18n.t(text), style = TextStyle(color = color, fontSize = (13f * scale).coerceAtLeast(11f).sp, shadow = shadow), maxLines = 1)
    }
}

@Composable private fun PreviewBuddy(scale: Float, float: State<Float>) {
    if (scale <= .01f) return
    Image(painterResource(io.atmos.weather.R.drawable.buddy_vector_still_sun_day), null,
        Modifier.size(64.dp).graphicsLayer { scaleX = scale; scaleY = scale; translationY = -6.dp.toPx() * float.value })
}

/** The hourly strip: a dot per hour, rain chances and the temperature curve in the chosen colours. */
@Composable private fun PreviewHours(c: WidgetCustom.Settings, ink: Color, accent: List<Color>, scale: Float) {
    val temps = listOf(21f, 23f, 24f, 24f, 23f, 22f, 20f, 19f)
    val rain = listOf(0, 10, 20, 40, 60, 30, 10, 0)
    val count by animateFloatAsState(c.hours.toFloat(), WidgetSpring, label = "hours")
    val curve by animateFloatAsState(if (c.showCurve) 1f else 0f, WidgetSpring, label = "curve")
    val glyphs by animateFloatAsState(if (c.showGlyphs) 1f else 0f, WidgetSpring, label = "glyphs")
    val rainA by animateFloatAsState(if (c.showRain) 1f else 0f, WidgetSpring, label = "rain")
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    // Rows sized from the text, so a larger widget font never lays hours, dots and chances over each other.
    Canvas(Modifier.fillMaxWidth().height((56f * scale.coerceIn(1f, 1.8f)).dp)) {
        val n = count.coerceIn(3f, 8f)
        val step = size.width / n
        // Each label fits its column: "40%" never runs into its neighbour.
        val fontPx = minOf((10f * scale).coerceAtLeast(10f).sp.toPx(), step / 2.3f)
        val font = (fontPx / density / fontScale).sp
        val labelStyle = TextStyle(fontSize = font, color = ink.copy(alpha = .7f))
        val rainStyle = TextStyle(fontSize = font, color = Color(0xFF8ED0FF))
        val lineH = measurer.measure("10", labelStyle).size.height.toFloat()
        val bandTop = lineH + 2.dp.toPx()
        val bandBottom = size.height - (if (rainA > .01f) lineH + 2.dp.toPx() else 0f)
        val band = (bandBottom - bandTop).coerceAtLeast(4.dp.toPx())
        val dotY = bandTop + band * .72f
        if (curve > .01f) {
            val path = Path()
            for (i in 0 until kotlin.math.ceil(n).toInt()) {
                val x = step * (i + .5f); val y = bandTop + band * (.5f - (temps[i] - 19f) / 6f * .45f)
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(path, Brush.horizontalGradient(accent), alpha = curve, style = Stroke(2.2.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round,
                join = androidx.compose.ui.graphics.StrokeJoin.Round))
        }
        for (i in 0 until kotlin.math.ceil(n).toInt()) {
            val a = (n - i).coerceIn(0f, 1f)
            val x = step * (i + .5f)
            if (glyphs > .01f) drawCircle(if (rain[i] >= 40) Color(0xFF8ED0FF) else Color(0xFFFFD36B), minOf(4.dp.toPx(), band * .2f) * glyphs, Offset(x, dotY), alpha = a)
            if (rainA > .01f && rain[i] > 0) {
                val r = measurer.measure("${rain[i]}%", rainStyle)
                drawText(r, topLeft = Offset(x - r.size.width / 2f, size.height - r.size.height), alpha = a * rainA)
            }
            val label = measurer.measure("${10 + i}", labelStyle)
            drawText(label, topLeft = Offset(x - label.size.width / 2f, 0f), alpha = a)
        }
    }
}

/** 天氣圖小工具: the chosen backdrop with its dimming, and the buddy over a skyline. */
@Composable private fun PictureBackdropPreview(c: WidgetCustom.Settings, modifier: Modifier) {
    val sky = when (c.backdrop) {
        WidgetCustom.Backdrop.SKY -> listOf(Color(0xFF4A90E2), Color(0xFF8CC8F5), Color(0xFFDCEFFB))
        WidgetCustom.Backdrop.THEME -> MaterialTheme.colorScheme.primary.let { listOf(it, it.copy(alpha = .8f), it.copy(alpha = .6f)) }
        WidgetCustom.Backdrop.CLEAR -> listOf(Color(0xFF2B4C9B), Color(0xFF7A57C9), Color(0xFFF08A6C))
        else -> WidgetCustom.backdrop(c, intArrayOf(0, 0, 0), 0).map { Color(it) }
    }
    val top by animateColorAsState(sky[0], tween(360), label = "sky0")
    val mid by animateColorAsState(sky[1], tween(360), label = "sky1")
    val low by animateColorAsState(sky[2], tween(360), label = "sky2")
    val dim by animateFloatAsState(c.dim, WidgetSpring, label = "dim")
    val ink = if (WidgetCustom.darkInk(c)) Color(0xFF1C1C1E) else Color.White
    Box(modifier.fillMaxWidth().height(120.dp).clip(RoundedCornerShape(22.dp)).background(Brush.verticalGradient(listOf(top, mid, low)))) {
        Canvas(Modifier.fillMaxSize()) {
            // A small skyline along the bottom.
            val base = size.height
            val w = size.width
            listOf(.05f to .35f, .14f to .55f, .22f to .42f, .32f to .7f, .4f to .48f, .52f to .62f, .62f to .4f, .72f to .58f, .84f to .45f).forEach { (x, h) ->
                drawRect(Color.Black.copy(alpha = .22f), Offset(w * x, base - base * h * .5f), androidx.compose.ui.geometry.Size(w * .08f, base * h * .5f))
            }
            drawRect(Color.Black.copy(alpha = dim))
        }
        Column(Modifier.align(Alignment.TopStart).padding(14.dp)) {
            Text("24°", color = ink, fontSize = 30.sp, fontWeight = FontWeight.Light)
            Text("晴時多雲", color = ink.copy(alpha = .85f), fontSize = 14.sp)
        }
        Image(painterResource(io.atmos.weather.R.drawable.buddy_vector_still_sun_day), null, Modifier.align(Alignment.BottomEnd).padding(10.dp).size(58.dp))
    }
}

/** 點一下: a finger taps the widget and the chosen page slides up. */
@Composable private fun TapPreview(tap: WidgetCustom.Tap, modifier: Modifier) {
    val palette = MaterialTheme.colorScheme
    val press = remember { Animatable(0f) }
    LaunchedEffect(tap) { press.snapTo(0f); press.animateTo(1f, tween(260)); press.animateTo(0f, spring(.5f, 400f)) }
    Row(modifier.fillMaxWidth().height(84.dp).clip(RoundedCornerShape(20.dp)).background(palette.primary.copy(alpha = .08f)).padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(54.dp).graphicsLayer { val s = 1f - .1f * press.value; scaleX = s; scaleY = s }.clip(RoundedCornerShape(14.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF4A90E2), Color(0xFF8CC8F5)))), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.TouchApp, null, tint = Color.White, modifier = Modifier.graphicsLayer { alpha = .5f + .5f * press.value })
        }
        Icon(Icons.Rounded.ArrowForward, null, tint = palette.onSurfaceVariant, modifier = Modifier.padding(horizontal = 14.dp))
        AnimatedContent(tap, transitionSpec = { (fadeIn(tween(200)) + scaleIn(spring(.7f, 400f), .8f)) togetherWith (fadeOut(tween(140)) + scaleOut(tween(140), .9f)) }, label = "tap") { t ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(when (t) {
                    WidgetCustom.Tap.APP -> Icons.Rounded.WbSunny; WidgetCustom.Tap.RADAR -> Icons.Rounded.Radar
                    WidgetCustom.Tap.ALERTS -> Icons.Rounded.Warning; WidgetCustom.Tap.EARTHQUAKE -> Icons.Rounded.Sensors
                    WidgetCustom.Tap.REFRESH -> Icons.Rounded.Refresh }, null, tint = palette.primary, modifier = Modifier.size(30.dp))
                Spacer(Modifier.width(10.dp))
                Text(t.label, color = palette.onSurface, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

/** 隱私: the same widget on the home screen and on the lock screen, side by side. */
@Composable private fun PrivacyPreview(c: WidgetCustom.Settings, modifier: Modifier) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        listOf(false, true).forEach { locked ->
            val personal = WidgetCustom.hides(c.hidePersonal, locked)
            val place = WidgetCustom.hides(c.hidePlace, locked)
            Column(Modifier.weight(1f).clip(RoundedCornerShape(18.dp))
                .background(if (locked) Brush.verticalGradient(listOf(Color(0xFF1B2236), Color(0xFF3B3567))) else Brush.verticalGradient(listOf(Color(0xFF2B4C9B), Color(0xFF7A57C9))))
                .padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(if (locked) Icons.Rounded.Lock else Icons.Rounded.Home, null, tint = Color.White.copy(alpha = .8f), modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (locked) "鎖定畫面" else "桌面", color = Color.White.copy(alpha = .8f), fontSize = 14.sp)
                }
                AnimatedContent(place, transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(160)) }, label = "place") { hide ->
                    Text(if (hide) "目前位置" else "臺北市大安區", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                }
                AnimatedContent(personal, transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(160)) }, label = "personal") { hide ->
                    Text(if (hide) "07:00 · 鬧鐘" else "07:00 · 晨跑", color = Color.White.copy(alpha = .85f), fontSize = 14.sp, maxLines = 1)
                }
            }
        }
    }
}

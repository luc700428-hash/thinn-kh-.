package io.atmos.weather.ui

import android.content.Context
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import io.atmos.weather.ui.AppText as Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** UI-only appearance preference: never touches weather, alarm or OTA state. */
object IOS27AppearanceMode {
    var value by mutableStateOf("light")
        private set
    private var started = false
    fun initialize(context: Context) {
        if (!started) {
            value = context.getSharedPreferences("thinn_settings", Context.MODE_PRIVATE)
                .getString("ios27_theme_mode", "light")?.takeIf { it in setOf("light", "dark", "auto") } ?: "light"
            started = true
        }
    }
    fun update(context: Context, selection: String) {
        require(selection in setOf("light", "dark", "auto"))
        context.getSharedPreferences("thinn_settings", Context.MODE_PRIVATE).edit()
            .putString("ios27_theme_mode", selection).apply()
        value = selection
    }
}

/** One coherent 135-degree highlight, applied to controls instead of pretending to be Apple private APIs. */
@Composable
fun IOS27RoundControl(label: String, onClick: () -> Unit, modifier: Modifier = Modifier,
                      fill: Color = MaterialTheme.colorScheme.surface, foreground: Color = MaterialTheme.colorScheme.onSurface) {
    val response=iosMotionResponse()
    val interaction=remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val reduce=rememberAppleReduceMotion()
    val scale by animateFloatAsState(if(pressed && !reduce) .96f else 1f,
        animationSpec=if(reduce)tween(0) else if(pressed)tween(90) else spring(
            dampingRatio=response.damping,stiffness=response.stiffness),label="ios27-round-control")
    val feedback=LocalHapticFeedback.current
    Box(modifier.size(42.dp).graphicsLayer {
            scaleX=scale;scaleY=scale;alpha=if(pressed) .92f else 1f
        }.semantics { contentDescription=trd(when(label) { "‹" -> "返回"; "×" -> "關閉"; "✓" -> "確認";else -> label }) }.shadow(5.dp,CircleShape,ambientColor=Color.Black.copy(alpha=.08f),spotColor=Color.Black.copy(alpha=.08f)).clip(CircleShape).thinnGlass(rememberAppleReduceTransparency(),21.dp,fill,clear=.32f)
        .border(0.8.dp, Brush.linearGradient(listOf(Color.White.copy(alpha=.62f),
            Color.White.copy(alpha=.18f), Color.Transparent)), CircleShape)
        .thinnSpecularEdge(21.dp)
        .clickable(interactionSource=interaction,indication=io.atmos.weather.ui.PressOrigin) {
            feedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onClick()
        }, contentAlignment=Alignment.Center) {
        if(label in listOf("‹","×","✓")) Canvas(Modifier.size(20.dp)) {
            val w=size.width;val h=size.height;val stroke=2.dp.toPx()
            fun line(x1:Float,y1:Float,x2:Float,y2:Float) = drawLine(foreground,Offset(w*x1,h*y1),Offset(w*x2,h*y2),stroke,StrokeCap.Round)
            when(label) {
                "‹" -> {line(.63f,.16f,.29f,.5f);line(.29f,.5f,.63f,.84f)}
                "×" -> {line(.24f,.24f,.76f,.76f);line(.76f,.24f,.24f,.76f)}
                else -> {line(.15f,.52f,.4f,.76f);line(.4f,.76f,.86f,.24f)}
            }
        } else Text(label, color=foreground, fontSize=23.sp, fontWeight=FontWeight.Medium)
    }
}

@Composable
private fun LockPreview(dark: Boolean, chosen: Boolean, onChoose: () -> Unit) {
    val preview=if(dark)BrandPalette.dark else BrandPalette.light
    val background=preview.background
    val label = if (dark) "深色" else "淺色"
    Column(horizontalAlignment=Alignment.CenterHorizontally, modifier=Modifier.iosJellyPress().clickable(
        interactionSource=remember {MutableInteractionSource()},indication=null,onClick=onChoose)) {
        Box(Modifier.width(111.dp).height(181.dp).clip(RoundedCornerShape(20.dp))
            .background(Brush.verticalGradient(listOf(background,preview.primaryContainer,background)))
            .border(1.dp, Color.White.copy(alpha=.35f), RoundedCornerShape(20.dp))) {
            Text("09:41", Modifier.align(Alignment.TopCenter).padding(top=24.dp),
                fontSize=26.sp,color=preview.onBackground, fontWeight=FontWeight.Light)
            Box(Modifier.align(Alignment.Center).fillMaxWidth().padding(horizontal=9.dp).height(29.dp)
                .clip(RoundedCornerShape(10.dp)).background(preview.primary.copy(alpha=.13f)))
            Box(Modifier.align(Alignment.BottomCenter).padding(bottom=23.dp).width(45.dp).height(5.dp)
                .clip(CircleShape).background(preview.onBackground.copy(alpha=.55f)))
        }
        Spacer(Modifier.height(9.dp))
        Text(label, fontSize=16.sp, color=MaterialTheme.colorScheme.onSurface)
        Spacer(Modifier.height(7.dp))
        Box(Modifier.size(23.dp).clip(CircleShape)
            .background(if (chosen) BrandPalette.selection else Color.Transparent)
            .border(if(chosen) 0.dp else 1.5.dp, Color(0xFF8E8E93), CircleShape),
            contentAlignment=Alignment.Center) {
            if(chosen) Text("✓", color=Color.White, fontSize=15.sp, fontWeight=FontWeight.Bold)
        }
    }
}

/** 設定 › 外觀: light, dark or automatic, shown as two lock screens; then glass, motion and festivals. */
@Composable
fun IOS27AppearancePage(onBack: () -> Unit, advancedSettings: @Composable () -> Unit = {}) {
    androidx.activity.compose.BackHandler(onBack = onBack)
    val context = LocalContext.current
    IOS27AppearanceMode.initialize(context)
    val selection = IOS27AppearanceMode.value
    val auto = selection == "auto"
    val systemDark = androidx.compose.foundation.isSystemInDarkTheme()
    val darkChosen = if (auto) systemDark else selection == "dark"
    SettingsPageScaffold("外觀", onBack) {
        IOSV25SettingsGroup {
            Row(Modifier.fillMaxWidth().padding(top=22.dp,bottom=18.dp), horizontalArrangement=Arrangement.SpaceEvenly) {
                LockPreview(false,!darkChosen) { IOS27AppearanceMode.update(context,"light") }
                LockPreview(true,darkChosen) { IOS27AppearanceMode.update(context,"dark") }
            }
            GlassDivider()
            GlassToggle("自動","",auto) { selected ->
                IOS27AppearanceMode.update(context,if(selected) "auto" else if(systemDark) "dark" else "light")
            }
        }
        advancedSettings()
    }
}

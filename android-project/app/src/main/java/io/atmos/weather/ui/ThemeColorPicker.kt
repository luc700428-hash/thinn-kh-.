package io.atmos.weather.ui

import androidx.compose.material.icons.rounded.Check
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Ringtone-style gallery: tap to preview, confirm to persist, return to cancel. */
@Composable internal fun ThemeColorPage(modifier:Modifier=Modifier,onBack:()->Unit) {
 val context=LocalContext.current
 val token=remember{Any()}
 var draft by remember{mutableStateOf(AppThemeColors.saved)}
 DisposableEffect(token){
  AppThemeColors.preview(token,draft)
  onDispose{AppThemeColors.endPreview(token)}
 }
 androidx.activity.compose.BackHandler(onBack=onBack)
 val p=MaterialTheme.colorScheme
 Column(modifier.fillMaxSize().background(p.background).statusBarsPadding().navigationBarsPadding()) {
  Row(Modifier.fillMaxWidth().height(68.dp).padding(horizontal=18.dp),verticalAlignment=Alignment.CenterVertically) {
   IOS27RoundControl("‹",onBack,fill=p.surfaceVariant,foreground=p.onSurface)
   AppText("主題顏色",modifier=Modifier.weight(1f),color=p.onSurface,fontSize=19.sp,
    fontWeight=FontWeight.SemiBold,textAlign=androidx.compose.ui.text.style.TextAlign.Center)
   IOS27RoundControl("✓",{
    AppThemeColors.update(context,draft)
    io.atmos.weather.widgets.WidgetSync.refreshCached(context)
    onBack()
   },fill=p.primary,foreground=p.onPrimary)
  }
  AppText("挑選你的主題",color=p.onSurface,fontSize=25.sp,fontWeight=FontWeight.Bold,
   modifier=Modifier.padding(horizontal=20.dp,vertical=8.dp))
  SettingsArt(SettingsArtKind.THEME,Modifier.padding(start=20.dp,end=20.dp,bottom=18.dp))
  ThemeColorPicker(Modifier.weight(1f),draft){color->draft=color;AppThemeColors.preview(token,color)}
 }
}

@Composable internal fun ThemeColorPicker(modifier:Modifier=Modifier,selected:AppThemeColor=AppThemeColors.value,
 onChoose:((AppThemeColor)->Unit)?=null) {
 val context=LocalContext.current
 val dark=MaterialTheme.colorScheme.background.red<.5f
 LazyVerticalGrid(GridCells.Fixed(2),modifier.fillMaxSize().testTag("theme-color-gallery"),
  contentPadding=PaddingValues(start=20.dp,end=20.dp,bottom=workspaceBottomPadding(112.dp)),
  horizontalArrangement=Arrangement.spacedBy(12.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
  items(AppThemeColor.entries,key={it.id}) {theme->
   val chosen=selected==theme
   val colors=BrandPalette.scheme(theme,dark)
   val c1=Color(theme.primaryArgb);val s1=Color(theme.swatchArgb)
   val c2=if(theme.dual)Color(theme.secondArgb) else c1;val s2=if(theme.dual)Color(theme.secondSwatchArgb) else s1
   val ring by androidx.compose.animation.core.animateFloatAsState(if(chosen)1f else 0f,androidx.compose.animation.core.spring(.7f,380f),label="theme-ring")
   Column(Modifier.fillMaxWidth().iosJellyPress().clip(RoundedCornerShape(26.dp))
    .background(colors.surface)
    .border((1f+1.5f*ring).dp,androidx.compose.ui.graphics.lerp(colors.outlineVariant,c1,ring),RoundedCornerShape(26.dp))
    .semantics{contentDescription=io.atmos.weather.ui.trd("主題顏色：${theme.title}");stateDescription=io.atmos.weather.ui.trd(if(chosen)"已選取" else "未選取")}
    .selectable(chosen,role=Role.RadioButton,onClick={
     if(onChoose!=null)onChoose(theme) else {
      AppThemeColors.update(context,theme);io.atmos.weather.widgets.WidgetSync.refreshCached(context)
     }
    }).padding(10.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
    // A small screen painted in the theme: a gradient header, a switch, a button and a chart line.
    Box(Modifier.fillMaxWidth().height(118.dp).clip(RoundedCornerShape(18.dp))
     .background(Brush.linearGradient(listOf(s1,s2)))
     .drawWithCache {
      val line=androidx.compose.ui.graphics.Path().apply {
       moveTo(size.width*.1f,size.height*.78f);cubicTo(size.width*.3f,size.height*.55f,size.width*.45f,size.height*.9f,size.width*.62f,size.height*.62f)
       cubicTo(size.width*.75f,size.height*.42f,size.width*.82f,size.height*.55f,size.width*.92f,size.height*.4f)}
      onDrawBehind {
       drawRect(Brush.verticalGradient(listOf(Color.White.copy(alpha=.35f),Color.Transparent),0f,size.height*.5f))
       drawPath(line,Brush.horizontalGradient(listOf(c1,c2)),style=androidx.compose.ui.graphics.drawscope.Stroke(3.dp.toPx(),cap=androidx.compose.ui.graphics.StrokeCap.Round))
      }
     }.testTag("theme-swatch-${theme.id}")) {
     // Switch.
     Box(Modifier.align(Alignment.TopStart).padding(10.dp).size(38.dp,22.dp).clip(RoundedCornerShape(11.dp)).background(c1)) {
      Box(Modifier.align(Alignment.CenterEnd).padding(2.dp).size(18.dp).clip(RoundedCornerShape(9.dp)).background(Color.White))
     }
     // Button.
     Box(Modifier.align(Alignment.TopEnd).padding(10.dp).height(22.dp).width(46.dp).clip(RoundedCornerShape(11.dp))
      .background(Brush.horizontalGradient(listOf(c1,c2))))
     if(chosen)Box(Modifier.align(Alignment.BottomEnd).padding(8.dp).size(26.dp).clip(RoundedCornerShape(13.dp)).background(Color.White),
      contentAlignment=Alignment.Center){androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Rounded.Check,null,tint=c1,modifier=Modifier.size(18.dp))}
    }
    Row(Modifier.padding(horizontal=4.dp),verticalAlignment=Alignment.CenterVertically) {
     Column(Modifier.weight(1f)) {
      AppText(theme.title,color=colors.onSurface,fontSize=17.sp,fontWeight=FontWeight.Bold,maxLines=1)
      AppText(if(chosen)"目前預覽" else if(theme.dual)"雙色" else "單色",color=colors.onSurfaceVariant,fontSize=14.sp,lineHeight=20.sp)
     }
     // The theme's colours as overlapping dots.
     Box(Modifier.size(if(theme.dual)34.dp else 20.dp,20.dp)) {
      Box(Modifier.size(20.dp).clip(RoundedCornerShape(10.dp)).background(c1).border(2.dp,colors.surface,RoundedCornerShape(10.dp)))
      if(theme.dual)Box(Modifier.align(Alignment.CenterEnd).size(20.dp).clip(RoundedCornerShape(10.dp)).background(c2).border(2.dp,colors.surface,RoundedCornerShape(10.dp)))
     }
    }
   }
  }
 }
}

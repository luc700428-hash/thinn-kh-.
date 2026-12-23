package io.atmos.weather.ui
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import io.atmos.weather.ui.AppText as Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
internal val LocalOpticalFormDark=compositionLocalOf {false}
@Composable fun IOSFormSheet(title:String,onDismiss:()->Unit,onDone:(()->Unit)?=null,validate:()->Boolean={true},accent:Color=brandColor(0xFF35957A),content:@Composable ColumnScope.()->Unit){
 val reduced=rememberAppleReduceMotion();val scope=rememberCoroutineScope();val screen=LocalConfiguration.current.screenHeightDp.dp;val hidden=with(LocalDensity.current){(screen+64.dp).toPx()}
 var away by remember{mutableStateOf(false)};var closing by remember{mutableStateOf(false)};var dragging by remember{mutableStateOf(false)};var drag by remember{mutableFloatStateOf(0f)}
 // One movement only: the page grows out of what was tapped straight into this sheet, with everything on it,
 // and goes back the same way. (The sheet used to rise by itself as well; between the two there was nothing to see.)
 val y by animateFloatAsState(if(away)hidden else drag,if(reduced||dragging)snap() else if(away)tween(200,easing=AppleMotion.snap) else spring(.84f,390f),label="共用表單拖曳")
 fun finish(commit:Boolean){if(closing||(commit&&!validate()))return;closing=true;if(commit){onDone?.invoke();closing=false} else onDismiss()}
 ThinnDialog(onDismissRequest={finish(false)},properties=DialogProperties(usePlatformDefaultWidth=false,decorFitsSystemWindows=false),adaptiveContentWidth=null){
  val frame=LocalFluidFrame.current
  // Pushed down by hand: it goes on the way the finger sent it.
  fun push(){if(closing)return;closing=true;frame?.plain?.invoke();away=true;scope.launch{if(!reduced)delay(200);frame?.plain?.invoke();onDismiss()}}
  BoxWithConstraints(Modifier.fillMaxSize().statusBarsPadding().imePadding()) {
   val floating=maxWidth>=600.dp && maxHeight>=480.dp
   val shape=if(floating)RoundedCornerShape(32.dp) else RoundedCornerShape(topStart=32.dp,topEnd=32.dp)
   CompositionLocalProvider(LocalDrumEnabled provides !closing,LocalOpticalFormDark provides (MaterialTheme.colorScheme.background.red<.5f)){
    Column(Modifier.align(if(floating)Alignment.Center else Alignment.BottomCenter).padding(horizontal=if(floating)24.dp else 0.dp).widthIn(max=600.dp).fillMaxWidth().heightIn(max=(maxHeight-28.dp).coerceAtLeast(0.dp)).fluidFrame().graphicsLayer{translationY=y}.clip(shape).background(MaterialTheme.colorScheme.background).thinnSpecularEdge(32.dp).navigationBarsPadding()){
     Box(Modifier.fillMaxWidth().height(24.dp).pointerInput(hidden){detectVerticalDragGestures(onDragStart={dragging=true},onVerticalDrag={c,d->c.consume();drag=(drag+d).coerceAtLeast(0f)},onDragEnd={dragging=false;if(drag>hidden*.15f)push() else drag=0f},onDragCancel={dragging=false;drag=0f})},contentAlignment=Alignment.Center){Box(Modifier.size(36.dp,5.dp).clip(RoundedCornerShape(50)).background(Color(0xFF636366)))}
     Row(Modifier.fillMaxWidth().height(58.dp).padding(horizontal=20.dp),verticalAlignment=Alignment.CenterVertically){IOS27RoundControl("×",onClick={finish(false)},fill=MaterialTheme.colorScheme.surfaceVariant,foreground=MaterialTheme.colorScheme.onSurface);Text(title,color=MaterialTheme.colorScheme.onSurface,fontSize=18.sp,fontWeight=FontWeight.SemiBold,textAlign=TextAlign.Center,modifier=Modifier.weight(1f));if(onDone!=null)IOS27RoundControl("✓",onClick={finish(true)},fill=accent,foreground=Color.White) else Spacer(Modifier.size(42.dp))}
     Column(Modifier.fillMaxWidth().weight(1f,fill=false).appleBouncingScroll().verticalScroll(rememberScrollState()).padding(horizontal=20.dp).padding(top=8.dp,bottom=24.dp),verticalArrangement=Arrangement.spacedBy(16.dp),content=content)
    }
   }
  }
 }
}
@Composable fun IOSDurationSetting(label:String,value:Int,onValue:(Int)->Unit,min:Int=1,max:Int=120,unit:String="分鐘"){
 var open by remember{mutableStateOf(false)};var draft by remember(value){mutableIntStateOf(value)}
 Row(Modifier.fillMaxWidth().iosJellyPress().clip(RoundedCornerShape(16.dp)).thinnGlass(rememberAppleReduceTransparency(),16.dp,MaterialTheme.colorScheme.surface,clear=.58f).thinnSpecularEdge(16.dp).clickable{draft=value;open=true}.padding(16.dp),verticalAlignment=Alignment.CenterVertically){Text(label,color=MaterialTheme.colorScheme.onSurface,fontSize=17.sp,modifier=Modifier.weight(1f));Text("$value $unit",color=MaterialTheme.colorScheme.primary,fontSize=17.sp);Spacer(Modifier.width(9.dp));SettingsChevron()}
 if(open)IOSFormSheet(label,onDismiss={open=false},onDone={onValue(draft);open=false}){IOSDurationDrums(draft,{draft=it},min,max,unit)}
}

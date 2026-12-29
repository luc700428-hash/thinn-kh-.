package io.atmos.weather.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import io.atmos.weather.ui.AppText as Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.atmos.weather.haptics.HapticEngine
import io.atmos.weather.haptics.LocalHapticEngine

/** Selection is communicated by a check, weight and contrast, never tint alone. */
@Composable
fun GlassChoiceGroup(labels:List<String>,selected:Int,onSelect:(Int)->Unit,modifier:Modifier=Modifier) {
    require(labels.isNotEmpty())
    val scheme=MaterialTheme.colorScheme
    val fontScale=LocalDensity.current.fontScale
    val feedback=LocalHapticEngine.current
    BoxWithConstraints(modifier.fillMaxWidth().selectableGroup()) {
        // Large text and narrow windows get new rows instead of clipped labels.
        val widest=labels.maxOf{it.length}.coerceAtLeast(2)*14f*fontScale+48f
        val columns=((maxWidth.value+10f)/(widest+10f)).toInt().coerceIn(1,labels.size)
        Column(verticalArrangement=Arrangement.spacedBy(10.dp)) {
            labels.indices.chunked(columns).forEach { row ->
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                    row.forEach { index ->
                        val chosen=index==selected
                        val fill=if(chosen) BrandPalette.selection else plainFace()
                        val ink=inkWithFace(if(chosen) AppleFace.inkOn(BrandPalette.selection) else LocalWeatherCardPalette.current?.ink?:scheme.onSurface)
                        Row(Modifier.weight(1f).heightIn(min=48.dp).iosJellyPress()
                            .appleFace(fill,chosen,corner=22.dp)
                            .semantics {stateDescription=io.atmos.weather.ui.trd(if(chosen)"已選取" else "未選取")}
                            .selectable(selected=chosen,role=Role.RadioButton,onClick={
                                if(!chosen){feedback?.play(HapticEngine.Event.TAP);onSelect(index)}
                            }).padding(horizontal=10.dp,vertical=10.dp),
                            horizontalArrangement=Arrangement.Center,verticalAlignment=Alignment.CenterVertically) {
                            DrawnCheck(chosen,ink)
                            Text(labels[index],color=ink,fontSize=14.sp,
                                fontWeight=if(chosen)FontWeight.SemiBold else FontWeight.Normal)
                        }
                    }
                    repeat(columns-row.size){Spacer(Modifier.weight(1f))}
                }
            }
        }
    }
}

/** Multiple independent choices (weekdays): check and checked semantics stay visible. */
@Composable fun GlassToggleChoice(label:String,selected:Boolean,onToggle:()->Unit,modifier:Modifier=Modifier) {
    val p=MaterialTheme.colorScheme
    val ink=inkWithFace(if(selected)AppleFace.inkOn(BrandPalette.selection) else LocalWeatherCardPalette.current?.ink?:p.onSurface)
    Row(modifier.heightIn(min=48.dp).widthIn(min=36.dp).iosJellyPress()
        .appleFace(if(selected)BrandPalette.selection else plainFace(),selected,corner=18.dp).semantics{stateDescription=io.atmos.weather.ui.trd(if(selected)"已選取" else "未選取")}
        .toggleable(selected,role=Role.Checkbox,onValueChange={onToggle()})
        .padding(horizontal=3.dp,vertical=9.dp),verticalAlignment=Alignment.CenterVertically,
        horizontalArrangement=Arrangement.Center) {
        DrawnCheck(selected,ink,12.dp,2.dp)
        Text(label,color=ink,fontSize=15.sp,fontWeight=if(selected)FontWeight.Bold else FontWeight.Normal)
    }
}

/** Weekday choices wrap for large reading sizes, keeping every day visible. */
@Composable fun GlassWeekdayChoices(labels:List<String>,selected:Set<Int>,onToggle:(Int)->Unit) {
    val scale=LocalDensity.current.fontScale
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val minimum=maxOf(36f,15f*scale+21f)
        val fitting=((maxWidth.value+10f)/(minimum+10f)).toInt().coerceIn(1,labels.size)
        val columns=if(fitting>=labels.size)labels.size else minOf(4,fitting)
        Column(verticalArrangement=Arrangement.spacedBy(10.dp)) {
            labels.indices.chunked(columns).forEach{row->
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                    row.forEach{index->GlassToggleChoice(labels[index],index in selected,{onToggle(index)},
                        Modifier.weight(1f).semantics{contentDescription=io.atmos.weather.ui.trd("星期"+labels[index])})}
                    repeat(columns-row.size){Spacer(Modifier.weight(1f))}
                }
            }
        }
    }
}

package io.atmos.weather.ui

import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text as MaterialText
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.graphics.takeOrElse
import io.atmos.weather.presentation.home.LocalAppearance
import io.atmos.weather.presentation.home.WeatherAppearance
import kotlin.math.roundToInt

internal fun adjustedTextWeight(base:Int,user:Int)=(base+user-400).coerceIn(100,900)

/** One observable source for typography, including feature pages with explicit text sizes. */
@Composable internal fun rememberAppAppearance():WeatherAppearance {
    val context=LocalContext.current
    val prefs=remember(context){context.getSharedPreferences("thinn_settings",0)}
    var appearance by remember(context){mutableStateOf(WeatherAppearance.from(context))}
    DisposableEffect(prefs) {
        val listener=android.content.SharedPreferences.OnSharedPreferenceChangeListener {_,key->
            if(key?.startsWith("v4_")==true)appearance=WeatherAppearance.from(context)
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose{prefs.unregisterOnSharedPreferenceChangeListener(listener)}
    }
    return appearance
}
@Composable private fun readingWeight(weight:FontWeight?,style:TextStyle):FontWeight {
    val base=weight?:style.fontWeight?:LocalTextStyle.current.fontWeight?:FontWeight.Normal
    return FontWeight(adjustedTextWeight(base.weight,LocalAppearance.current.fontWeight.roundToInt()))
}
/** Languages written in Han characters or kana, which the app's layouts were drawn for. */
internal fun I18n.Lang.hanScript():Boolean = this==I18n.Lang.ZH_TW||this==I18n.Lang.ZH_HK||this==I18n.Lang.ZH_CN||this==I18n.Lang.JA

/**
 * The font for the current language. A Chinese or Japanese typeface draws Latin, Thai or Hangul
 * with its own stand-in glyphs, so in those languages the system font of the same style is used.
 */
@Composable internal fun languageFamily(explicit:FontFamily?):FontFamily {
    explicit?.let {return it}
    val appearance=LocalAppearance.current
    val lang=I18n.current
    if(lang.hanScript())return appearance.family
    val choice=FontLibrary.choice(appearance.fontChoice)
    val western=choice.group=="西文與其他"||choice.system!=null
    return if(western)appearance.family else if(choice.serif||choice.index==1||choice.index==7)FontFamily.Serif else FontFamily.SansSerif
}

/**
 * Text in a language the layouts were not drawn for. Words are longer than the Chinese they
 * replace: a line that would be cut with "…" shrinks to fit instead (down to 70%), a single word is
 * never broken letter by letter, and long words hyphenate where the language allows.
 */
@Composable private fun FittedText(shown:String,modifier:Modifier,color:Color,fontSize:TextUnit,fontStyle:FontStyle?,
    fontWeight:FontWeight,fontFamily:FontFamily,letterSpacing:TextUnit,textDecoration:TextDecoration?,textAlign:TextAlign?,
    lineHeight:TextUnit,overflow:TextOverflow,softWrap:Boolean,maxLines:Int,minLines:Int,onTextLayout:((TextLayoutResult)->Unit)?,
    style:TextStyle):Boolean {
    val singleWord=I18n.current!=I18n.Lang.TH&&!shown.trim().contains(' ')&&!shown.contains('\n')&&shown.length in 4..40
    val fit=maxLines<=2||singleWord
    if(!fit)return false
    val size=if(fontSize.isSpecified)fontSize else style.fontSize
    if(!size.isSpecified||!size.isSp)return false
    val textColor=color.takeOrElse{style.color.takeOrElse{androidx.compose.material3.LocalContentColor.current}}
    val lh=if(lineHeight.isSpecified)lineHeight else style.lineHeight
    // A fixed line height would stay tall while the letters shrink; keep it as a ratio.
    val relativeLine=if(lh.isSpecified&&lh.isSp)(lh.value/size.value).em else lh
    val merged=style.merge(TextStyle(color=textColor,fontSize=size,fontWeight=fontWeight,fontStyle=fontStyle,fontFamily=fontFamily,
        letterSpacing=letterSpacing,textDecoration=textDecoration,textAlign=textAlign?:TextAlign.Unspecified,lineHeight=relativeLine,
        localeList=androidx.compose.ui.text.intl.LocaleList(androidx.compose.ui.text.intl.Locale(I18n.locale.toLanguageTag())),
        hyphens=Hyphens.Auto,lineBreak=LineBreak.Paragraph))
    val lines=if(singleWord&&maxLines>2)1 else maxLines
    // Clip, not "…": with an ellipsis the auto size always falls to its minimum (Compose 1.8).
    androidx.compose.foundation.text.BasicText(shown,modifier,merged,onTextLayout,
        if(overflow==TextOverflow.Visible)TextOverflow.Visible else TextOverflow.Clip,softWrap,lines,minLines.coerceAtMost(lines),
        autoSize=androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize=(size.value*.7f).sp,maxFontSize=size,stepSize=.5.sp))
    return true
}

@Composable fun AppText(text:String,modifier:Modifier=Modifier,color:Color=Color.Unspecified,
    fontSize:TextUnit=TextUnit.Unspecified,fontStyle:FontStyle?=null,fontWeight:FontWeight?=null,
    fontFamily:FontFamily?=null,letterSpacing:TextUnit=TextUnit.Unspecified,textDecoration:TextDecoration?=null,
    textAlign:TextAlign?=null,lineHeight:TextUnit=TextUnit.Unspecified,overflow:TextOverflow=TextOverflow.Clip,
    softWrap:Boolean=true,maxLines:Int=Int.MAX_VALUE,minLines:Int=1,onTextLayout:((TextLayoutResult)->Unit)?=null,
    style:TextStyle=LocalTextStyle.current) {
    // 語言: drawn text goes through the translation table (unchanged in 繁體中文).
    val lang=I18n.revision
    val shown=Temp.text(if(I18n.current==I18n.Lang.ZH_TW)text else remember(text,lang){I18n.t(text)})
    val modifier=if(LocalButtonWords.current)modifier.wordsChange(shown) else modifier
    val family=languageFamily(fontFamily)
    val weight=readingWeight(fontWeight,style)
    if(!I18n.current.hanScript()&&FittedText(shown,modifier,color,fontSize,fontStyle,weight,family,letterSpacing,textDecoration,
            textAlign,lineHeight,overflow,softWrap,maxLines,minLines,onTextLayout,style))return
    MaterialText(shown,modifier,color,fontSize,fontStyle,weight,
        family,letterSpacing,textDecoration,textAlign,lineHeight,
        overflow,softWrap,maxLines,minLines,onTextLayout,style)
}
@Composable fun AppText(text:AnnotatedString,modifier:Modifier=Modifier,color:Color=Color.Unspecified,
    fontSize:TextUnit=TextUnit.Unspecified,fontStyle:FontStyle?=null,fontWeight:FontWeight?=null,
    fontFamily:FontFamily?=null,letterSpacing:TextUnit=TextUnit.Unspecified,textDecoration:TextDecoration?=null,
    textAlign:TextAlign?=null,lineHeight:TextUnit=TextUnit.Unspecified,overflow:TextOverflow=TextOverflow.Clip,
    softWrap:Boolean=true,maxLines:Int=Int.MAX_VALUE,minLines:Int=1,inlineContent:Map<String,InlineTextContent> = mapOf(),
    onTextLayout:((TextLayoutResult)->Unit)?=null,style:TextStyle=LocalTextStyle.current) {
    val lang=I18n.revision
    val shown=if(I18n.current==I18n.Lang.ZH_TW||text.spanStyles.isNotEmpty()||text.paragraphStyles.isNotEmpty())text
        else remember(text,lang){AnnotatedString(I18n.t(text.text))}
    MaterialText(shown,modifier,color,fontSize,fontStyle,readingWeight(fontWeight,style),
        languageFamily(fontFamily),letterSpacing,textDecoration,textAlign,lineHeight,
        overflow,softWrap,maxLines,minLines,inlineContent,onTextLayout?:{},style)
}

package io.atmos.weather.ui

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class AppThemeColor(val id:String,val title:String,val primaryArgb:Long,val swatchArgb:Long,
    /** A second colour for two-tone themes (0 = one colour): secondary roles, the second swatch and the blended background. */
    val secondArgb:Long=0L,val secondSwatchArgb:Long=0L) {
    AURORA("aurora","極光",0xFF1F6E78,0xFFA8E6E0,0xFF6A4FB3,0xFFD4C8FA),
    SUNSET("sunset","晚霞",0xFFB0413E,0xFFFFC2A8,0xFF7A3E9D,0xFFE5C7F5),
    SAKURA("sakura","櫻花抹茶",0xFFA23E62,0xFFF7C6D6,0xFF4C7A2E,0xFFCFE6B8),
    ISLAND("island","海島",0xFF1F5F99,0xFFB6D8F7,0xFF1E7A5F,0xFFB4EAD5),
    BERRY("berry","莓果",0xFF8E2F6B,0xFFF2C2E0,0xFF3F4FA8,0xFFC9D1F7),
    CITRUS("citrus","柑橘",0xFFA14A12,0xFFFFD3A8,0xFF7A6A00,0xFFF3E89A),
    DUSK("dusk","暮光",0xFF3D4C8C,0xFFC7D0F2,0xFFA14C6E,0xFFF4C9D9),
    MORNING("morning","森林晨光",0xFF2E6B45,0xFFBEE3C9,0xFF8A5A00,0xFFF5DDA0),
    FOREST("forest","薄荷綠",0xFF226D50,0xFFADE5C7),
    OCEAN("ocean","海藍",0xFF1F6792,0xFFAADEFC),
    LAVENDER("lavender","薰衣紫",0xFF6B4A98,0xFFD4BEF5),
    ROSE("rose","玫瑰粉",0xFF974364,0xFFF7B9CF),
    AMBER("amber","奶油杏",0xFF825B0E,0xFFFFD996),
    JADE("jade","青玉",0xFF1B6F64,0xFFA8E9DB),
    SKY("sky","晴空",0xFF1F6988,0xFFB5E9FB),
    LILAC("lilac","丁香",0xFF7D4889,0xFFE5C3EE),
    PEACH("peach","蜜桃",0xFF934D2B,0xFFFDCBAB),
    LEMON("lemon","檸檬",0xFF706515,0xFFF9EF9E),
    CORAL("coral","珊瑚",0xFF9B463B,0xFFFCB9A9),
    STONE("stone","霧灰",0xFF4D6667,0xFFCFDFDF),
    MIDNIGHT("midnight","午夜藍",0xFF234B8D,0xFFB7CFF8),
    INDIGO("indigo","靛青",0xFF394BA3,0xFFC2CAF9),
    VIOLET("violet","星空紫",0xFF5542A6,0xFFCBC1F8),
    OLIVE("olive","橄欖",0xFF5E6A1E,0xFFE2EAA8),
    MATCHA("matcha","抹茶",0xFF456E27,0xFFCDEBB3),
    WINE("wine","酒紅",0xFF942B40,0xFFF9B6C3),
    CRIMSON("crimson","朱紅",0xFFA43322,0xFFFEBBAE),
    CINNAMON("cinnamon","肉桂",0xFF8B5024,0xFFF7CBA8),
    SAND("sand","沙丘",0xFF7B663A,0xFFEFE0BC),
    GRAPHITE("graphite","石墨",0xFF455369,0xFFCDD6E3);
    val dual get()=secondArgb!=0L
    companion object {fun fromId(value:String?)=entries.firstOrNull{it.id==value}?:FOREST}
}

/** One persisted setting for Compose, drawing canvases and headless widget workers. */
object AppThemeColors {
    const val KEY="app_theme_color_v1"
    private var committed by mutableStateOf(AppThemeColor.FOREST)
    private data class Preview(val owner:Any,val color:AppThemeColor)
    private val previews=androidx.compose.runtime.mutableStateListOf<Preview>()
    val value get()=previews.lastOrNull()?.color?:committed
    val saved get()=committed
    internal fun preview(owner:Any,color:AppThemeColor){
        val index=previews.indexOfFirst{it.owner===owner}
        if(index<0)previews+=Preview(owner,color) else previews[index]=Preview(owner,color)
    }
    internal fun endPreview(owner:Any){previews.removeAll{it.owner===owner}}
    private var bound:SharedPreferences?=null
    private val listener=SharedPreferences.OnSharedPreferenceChangeListener {prefs,key->
        if(key==KEY||key==null)committed=AppThemeColor.fromId(prefs.getString(KEY,null))
    }
    fun initialize(context:Context) {
        val prefs=context.applicationContext.getSharedPreferences("thinn_settings",Context.MODE_PRIVATE)
        if(bound!==prefs) {
            bound?.unregisterOnSharedPreferenceChangeListener(listener)
            bound=prefs
            prefs.registerOnSharedPreferenceChangeListener(listener)
        }
        committed=AppThemeColor.fromId(prefs.getString(KEY,null))
    }
    fun update(context:Context,selection:AppThemeColor) {
        initialize(context)
        committed=selection
        bound!!.edit().putString(KEY,selection.id).apply()
    }
}

/** Only explicitly branded colors pass here; warning/observation colors never do. */
fun brandColor(greenArgb:Long)=ThemeMotion.current.brand(greenArgb.toInt())
fun brandArgb(greenArgb:Long)=ThemeColorTint.argb(greenArgb.toInt(),AppThemeColors.saved)

/** Preserve each material's luminance and alpha, including very pale glass highlights. */
internal object ThemeColorTint {
    private val cache=AppThemeColor.entries.associateWith{ConcurrentHashMap<Int,Int>()}
    fun argb(base:Int,theme:AppThemeColor):Int {
        if(base==0xFF2F6858.toInt())return theme.primaryArgb.toInt()
        return cache.getValue(theme).getOrPut(base){convert(base,theme)}
    }
    private fun hue(r:Double,g:Double,b:Double):Double {
        val high=max(r,max(g,b));val low=min(r,min(g,b));val delta=high-low
        if(delta<.00001)return 0.0
        val sector=when(high){r->(g-b)/delta;g->(b-r)/delta+2;else->(r-g)/delta+4}
        return ((sector*60)%360+360)%360
    }
    private fun linear(v:Double)=if(v<=.04045)v/12.92 else Math.pow((v+.055)/1.055,2.4)
    private fun luminance(v:DoubleArray)=.2126*linear(v[0])+.7152*linear(v[1])+.0722*linear(v[2])
    private fun rgb(h:Double,s:Double,l:Double):DoubleArray {
        val c=(1-abs(2*l-1))*s;val x=c*(1-abs((h/60)%2-1));val m=l-c/2
        val a=when {h<60->doubleArrayOf(c,x,0.0);h<120->doubleArrayOf(x,c,0.0)
            h<180->doubleArrayOf(0.0,c,x);h<240->doubleArrayOf(0.0,x,c)
            h<300->doubleArrayOf(x,0.0,c);else->doubleArrayOf(c,0.0,x)}
        return DoubleArray(3){(a[it]+m).coerceIn(0.0,1.0)}
    }
    private fun convert(base:Int,theme:AppThemeColor):Int {
        if(base==0xFF2F6858.toInt())return theme.primaryArgb.toInt()
        val r=(base ushr 16 and 255)/255.0;val g=(base ushr 8 and 255)/255.0;val b=(base and 255)/255.0
        val high=max(r,max(g,b));val low=min(r,min(g,b));val delta=high-low
        if(delta<.00001)return base
        val l=(high+low)/2
        val saturation=(delta/(1-abs(2*l-1))).coerceIn(0.0,.55)
        val target=theme.primaryArgb.toInt()
        val targetHue=hue((target ushr 16 and 255)/255.0,(target ushr 8 and 255)/255.0,(target and 255)/255.0)
        val offset=(hue(r,g,b)-163.16).coerceIn(-8.0,8.0)
        val h=(targetHue+offset+360)%360
        val y=luminance(doubleArrayOf(r,g,b));var a=0.0;var z=1.0
        repeat(25){val m=(a+z)/2;if(luminance(rgb(h,saturation,m))<y)a=m else z=m}
        val result=rgb(h,saturation,(a+z)/2).map{(it*255).roundToInt().coerceIn(0,255)}
        return (base and 0xFF000000.toInt()) or (result[0] shl 16) or (result[1] shl 8) or result[2]
    }
}

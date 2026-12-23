package io.atmos.weather.ui

import android.content.res.Resources
import android.os.Build
import android.view.RoundedCorner
import android.view.View
import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size

/**
 * The rounded corners of the glass itself, in pixels, as this window sees them. Every phone, tablet
 * and foldable has its own (a foldable even one set outside and another inside, and some panels are
 * rounder at the top than at the bottom), so each corner is read from the device and never guessed.
 * A page that spreads out, is held back or goes home wears these corners, and so its edge runs
 * parallel to the edge of the screen all the way.
 */
@Immutable data class ScreenCorners(val lt:Float,val rt:Float,val rb:Float,val lb:Float) {
    val most:Float get()=maxOf(maxOf(lt,rt),maxOf(rb,lb))
    /** Only the corners of [frame] that lie in a corner of the window: a page beside a sidebar is square where it meets it. */
    fun of(frame:Rect,window:Size):ScreenCorners {
        if(most<=0f)return NONE
        val l=frame.left<=1f;val t=frame.top<=1f;val r=frame.right>=window.width-1f;val b=frame.bottom>=window.height-1f;val top=minOf(frame.width,frame.height).coerceAtLeast(0f)/2f
        return ScreenCorners(if(l&&t)minOf(lt,top) else 0f,if(r&&t)minOf(rt,top) else 0f,if(r&&b)minOf(rb,top) else 0f,if(l&&b)minOf(lb,top) else 0f)
    }
    companion object {
        val NONE=ScreenCorners(0f,0f,0f,0f)
        /** What the device tells about its corners; [NONE] on a square screen or in a window that does not reach them. */
        fun of(view:View):ScreenCorners {
            if(Build.VERSION.SDK_INT>=31) {
                val insets=view.rootWindowInsets
                fun at(position:Int):Float =(if(insets!=null)insets.getRoundedCorner(position) else view.display?.getRoundedCorner(position))?.radius?.toFloat()?.coerceAtLeast(0f)?:0f
                return runCatching{ScreenCorners(at(RoundedCorner.POSITION_TOP_LEFT),at(RoundedCorner.POSITION_TOP_RIGHT),at(RoundedCorner.POSITION_BOTTOM_RIGHT),at(RoundedCorner.POSITION_BOTTOM_LEFT))}.getOrDefault(NONE)
            }
            // Before Android 12 only the system's own measures say it.
            fun size(name:String):Float {val r=Resources.getSystem();val id=r.getIdentifier(name,"dimen","android");return if(id!=0)runCatching{r.getDimensionPixelSize(id)}.getOrDefault(0).toFloat() else 0f}
            val all=size("rounded_corner_radius");val top=size("rounded_corner_radius_top").takeIf{it>0f}?:all;val bottom=size("rounded_corner_radius_bottom").takeIf{it>0f}?:all
            return if(top<=0f&&bottom<=0f)NONE else ScreenCorners(top,top,bottom,bottom)
        }
    }
}

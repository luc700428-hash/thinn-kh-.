package io.atmos.weather.ui

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import io.atmos.weather.R
import io.atmos.weather.earthquake.SeismicAlertDelivery
import kotlin.math.hypot

/**
 * Brand opening film shown over the already-running app.
 *
 * The app loads underneath, so the film never delays weather or alerts: it leaves on a tap, when it
 * ends, when anything else takes the window, when an earthquake warning arrives, or if it cannot be
 * drawn for any reason. Since 26.1 it is not a video: [IntroStage] draws it for the window as it is
 * (phone, tablet, foldable open or closed, split screen), and its sound is a file of its own that
 * rings out over the home page after the picture has gone.
 */
object AppIntro {
    const val KEY_ENABLED="app_intro_film_enabled"
    private const val FIRST_FRAME_DEADLINE_MS=2_500L
    private const val HARD_LIMIT_MS=9_000L

    /** Only an ordinary launch from the home screen plays the film; alerts, alarms and deep links open directly. */
    fun wanted(action:String?,launcher:Boolean,extraKeys:Set<String>,restored:Boolean,enabled:Boolean,reducedMotion:Boolean,warningActive:Boolean):Boolean =
        !restored&&enabled&&!reducedMotion&&!warningActive&&action==Intent.ACTION_MAIN&&launcher&&extraKeys.none{it.startsWith("open_")}

    fun attachIfAppropriate(activity:Activity,intent:Intent?,savedInstanceState:Bundle?) {
        runCatching {
            val prefs=activity.getSharedPreferences("thinn_settings",Context.MODE_PRIVATE)
            val reduced=prefs.getBoolean("reduce_motion",false)||
                runCatching{Settings.Global.getFloat(activity.contentResolver,Settings.Global.ANIMATOR_DURATION_SCALE,1f)==0f}.getOrDefault(false)
            val enabled=prefs.getBoolean(KEY_ENABLED,true)
            // Android's own launch screen is plain night green, the film's first moment. Without the film it shows the logo.
            runCatching{activity.splashScreen.setSplashScreenTheme(if(enabled&&!reduced)R.style.Theme_Atmos_Opening else R.style.Theme_Atmos)}
            val keys=runCatching{intent?.extras?.keySet()?.toSet()}.getOrNull()?:emptySet()
            if(!wanted(intent?.action,intent?.hasCategory(Intent.CATEGORY_LAUNCHER)==true,keys,savedInstanceState!=null,
                    enabled,reduced,SeismicAlertDelivery.active.value!=null))return
            activity.addContentView(Film(activity),ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.MATCH_PARENT))
        }
    }

    /**
     * True while the film is on screen. Decorative motion underneath (sky, glows, rain) waits for
     * it, so the phone spends the first seconds on the film and on loading the weather only.
     */
    val playing=androidx.compose.runtime.mutableStateOf(false)

    private class Film(context:Context):FrameLayout(context),IntroStage.Listener {
        private val stage=IntroStage(context,this)
        private val night=Paint()
        private var player:MediaPlayer?=null
        private var ready=false
        private var shown=false
        private var leaving=false
        private val giveUp=Runnable{if(!shown)leave(true)}
        private val limit=Runnable{leave(false)}
        // Twice a second: whether a warning arrived.
        private val watch=object:Runnable{
            override fun run() {
                if(leaving)return
                if(SeismicAlertDelivery.active.value!=null){leave(true);return}
                postDelayed(this,500L)
            }
        }

        init {
            setWillNotDraw(false)
            isClickable=true
            contentDescription=trd("開場動畫，輕觸即可略過")
            setOnClickListener{leave(true)}
            addView(stage,LayoutParams(LayoutParams.MATCH_PARENT,LayoutParams.MATCH_PARENT))
            sound()
            postDelayed(giveUp,FIRST_FRAME_DEADLINE_MS)
            postDelayed(limit,HARD_LIMIT_MS)
            post(watch)
            playing.value=true
        }

        /** The film's first picture, so nothing flashes before it starts or while the window changes shape. */
        override fun onSizeChanged(w:Int,h:Int,oldw:Int,oldh:Int) {
            super.onSizeChanged(w,h,oldw,oldh)
            night.shader=RadialGradient(w/2f,h/2f,(hypot(w.toFloat(),h.toFloat())/2f).coerceAtLeast(1f),
                intArrayOf(0xFF11503C.toInt(),0xFF0F4A38.toInt(),0xFF0C3D2E.toInt(),0xFF093024.toInt(),0xFF072A20.toInt()),floatArrayOf(0f,.25f,.5f,.75f,1f),Shader.TileMode.CLAMP)
        }
        override fun onDraw(canvas:Canvas) {if(stage.parent!=null)canvas.drawPaint(night)}

        override fun onAttachedToWindow() {super.onAttachedToWindow();beneath(0f)}

        /**
         * While the film covers everything the app underneath goes on loading and laying itself out, but the
         * graphics chip draws only the film. The app is drawn again as the name stands still, so its first,
         * costly pictures fall where nothing moves.
         */
        private fun beneath(alpha:Float) {
            val all=parent as? ViewGroup?:return
            for(i in 0 until all.childCount)all.getChildAt(i).let{if(it!==this)it.alpha=alpha}
        }

        override fun shown() {shown=true;play()}
        private fun play() {if(shown&&ready&&!leaving)runCatching{player?.start()}}
        override fun standing() {if(!leaving)beneath(1f)}
        override fun finished()=leave(false)
        override fun failed()=leave(true)

        /** Made ready while the film prepares, started with its first picture. Only when the phone is set to ring and nothing else is already playing. */
        private fun sound() {
            runCatching {
                val audio=context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
                if(audio.ringerMode!=AudioManager.RINGER_MODE_NORMAL||audio.isMusicActive)return
                val next=MediaPlayer()
                player=next
                context.resources.openRawResourceFd(R.raw.thinn_intro_sound).use{next.setDataSource(it.fileDescriptor,it.startOffset,it.length)}
                next.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                next.setOnErrorListener{_,_,_->silence();true}
                next.setOnCompletionListener{silence();if(leaving)remove()}
                next.setOnPreparedListener{ready=true;play()}
                next.prepareAsync()
            }.onFailure{silence()}
        }

        private fun silence() {
            player?.let{p->runCatching{p.setOnCompletionListener(null);p.release()}}
            player=null
        }

        override fun onWindowFocusChanged(hasWindowFocus:Boolean) {
            super.onWindowFocusChanged(hasWindowFocus)
            // A permission dialog, the notification shade or another app now has the user's attention.
            if(!hasWindowFocus&&shown)leave(true)
        }
        override fun onWindowVisibilityChanged(visibility:Int) {
            super.onWindowVisibilityChanged(visibility)
            if(visibility!=VISIBLE&&leaving)remove()
        }

        override fun onDetachedFromWindow() {
            removeCallbacks(giveUp);removeCallbacks(limit);removeCallbacks(watch)
            silence()
            playing.value=false
            super.onDetachedFromWindow()
            stage.release()
        }

        private fun remove() {runCatching{(parent as? ViewGroup)?.removeView(this)}}

        /** [quick]: someone wants the app now, so the sound goes with the picture; otherwise its last chord rings out. */
        private fun leave(quick:Boolean) {
            if(leaving){if(quick)hush();return}
            leaving=true
            removeCallbacks(giveUp);removeCallbacks(limit);removeCallbacks(watch)
            isClickable=false;isFocusable=false;importantForAccessibility=IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
            beneath(1f)
            playing.value=false
            if(!shown){remove();return}
            if(quick)hush()
            val ms=if(quick)220L else 420L
            stage.animate().alpha(0f).setDuration(ms).start()
            animate().alpha(0f).setDuration(ms).withEndAction {
                // From here on this is an empty view that only waits for the sound to end.
                runCatching{removeView(stage)}
                stage.release()
                if(player==null)remove() else {invalidate();postDelayed({remove()},3_000L)}
            }.start()
        }

        private fun hush() {
            val p=player?:return
            android.animation.ValueAnimator.ofFloat(1f,0f).apply {
                duration=200L
                addUpdateListener{a->runCatching{val v=a.animatedValue as Float;p.setVolume(v*v,v*v)}}
                addListener(object:android.animation.AnimatorListenerAdapter(){override fun onAnimationEnd(animation:android.animation.Animator){silence();if(stage.parent==null)remove()}})
                start()
            }
        }
    }
}

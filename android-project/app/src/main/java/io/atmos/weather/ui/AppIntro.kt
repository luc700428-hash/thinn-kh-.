package io.atmos.weather.ui

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.ViewGroup
import android.widget.FrameLayout
import io.atmos.weather.BuildConfig
import io.atmos.weather.R
import io.atmos.weather.earthquake.SeismicAlertDelivery
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.max

/**
 * Brand opening film shown over the already-running app.
 *
 * The app loads underneath, so the film never delays weather or alerts: it leaves on a tap, when it
 * ends, when anything else takes the window, when an earthquake warning arrives, or if it cannot be
 * played for any reason. There is one file per window shape ([Cut]: phone, tablet, foldable open or
 * closed, lying or standing); the nearest one is enlarged until it covers the window. Its sound is a
 * file of its own that rings out over the home page after the picture has gone.
 *
 * 26.1.002 drew the film itself on a surface of its own; the phone's own video player shows it again (as
 * up to 26.0): its surface joins after the window's first frame is out, and a start that never got past
 * the film leaves it out next time ([Guard]).
 */
object AppIntro {
    const val KEY_ENABLED="app_intro_film_enabled"
    private const val FIRST_FRAME_DEADLINE_MS=2_500L
    private const val HARD_LIMIT_MS=9_000L

    enum class Cut(val width:Int,val height:Int,val file:Int) {
        TALL(1080,2400,R.raw.thinn_film_tall),UPRIGHT(1200,1600,R.raw.thinn_film_upright),SQUARE(1440,1440,R.raw.thinn_film_square),
        LYING(1600,1200,R.raw.thinn_film_lying),WIDE(2400,1080,R.raw.thinn_film_wide);
        /** The film's size in a window it covers completely. */
        fun covering(w:Int,h:Int):Pair<Int,Int> {
            val k=max(w/width.toFloat(),h/height.toFloat())
            return ceil(width*k).toInt() to ceil(height*k).toInt()
        }
        companion object {
            /** A strip of a split screen would cut the name: there the app opens at once. */
            fun suits(w:Int,h:Int)=w>0&&h>0&&w/h.toFloat() in .36f..2.9f
            /** The one that loses least at the edges. */
            fun of(w:Int,h:Int):Cut {
                val shape=ln(w.coerceAtLeast(1).toFloat()/h.coerceAtLeast(1))
                return entries.minBy{abs(ln(it.width.toFloat()/it.height)-shape)}
            }
        }
    }

    /**
     * Remembers whether the last film ended. If the app was closed by the system while it was on
     * (froze, crashed), the next start goes straight to the home page; if that happens twice in one
     * version, the film stays off until the next version.
     */
    internal class Guard(private val prefs:SharedPreferences,private val version:Int) {
        fun allows():Boolean {
            if(prefs.getInt(VERSION,0)!=version) {prefs.edit().putInt(VERSION,version).putInt(BROKEN,0).putBoolean(OPEN,false).apply();return true}
            if(prefs.getBoolean(OPEN,false)) {prefs.edit().putBoolean(OPEN,false).putInt(BROKEN,prefs.getInt(BROKEN,0)+1).apply();return false}
            return prefs.getInt(BROKEN,0)<2
        }
        fun begins()=prefs.edit().putBoolean(OPEN,true).apply()
        fun ended() {if(prefs.getBoolean(OPEN,false))prefs.edit().putBoolean(OPEN,false).apply()}
        private companion object {const val OPEN="app_intro_open";const val BROKEN="app_intro_broken";const val VERSION="app_intro_version"}
    }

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
            val window=activity.windowManager.currentWindowMetrics.bounds
            if(!Cut.suits(window.width(),window.height()))return
            val guard=Guard(prefs,BuildConfig.VERSION_CODE)
            if(!guard.allows())return
            activity.addContentView(Film(activity,guard),ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.MATCH_PARENT))
        }
    }

    /**
     * True while the film is on screen. Decorative motion underneath (sky, glows, rain) waits for
     * it, so the phone spends the first seconds on the film and on loading the weather only.
     */
    val playing=androidx.compose.runtime.mutableStateOf(false)

    private class Film(context:Context,private val guard:Guard):FrameLayout(context),SurfaceHolder.Callback {
        private val video=SurfaceView(context)
        private val night=Paint()
        private var film:MediaPlayer?=null
        private var cut:Cut?=null
        private var music:MediaPlayer?=null
        private var musicReady=false
        private var shown=false
        private var leaving=false
        /** The app has answered since the film came on: whatever closes it now, it did not freeze at the start. */
        private var alive=false
        private var removing=false
        private val giveUp=Runnable{if(!shown)leave(true)}
        private val limit=Runnable{leave(false)}
        // Twice a second: whether a warning arrived.
        private val watch=object:Runnable{
            override fun run() {
                if(leaving)return
                if(SeismicAlertDelivery.active.value!=null){leave(true);return}
                if(video.parent!=null)alive=true
                postDelayed(this,500L)
            }
        }

        init {
            setWillNotDraw(false)
            isClickable=true
            contentDescription=trd("開場動畫，輕觸即可略過")
            setOnClickListener{leave(true)}
            video.setZOrderOnTop(true)
            video.holder.setFormat(android.graphics.PixelFormat.TRANSLUCENT)
            video.holder.addCallback(this)
            guard.begins()
            sound()
            postDelayed(giveUp,FIRST_FRAME_DEADLINE_MS)
            postDelayed(limit,HARD_LIMIT_MS)
            post(watch)
            playing.value=true
        }

        /** The video's surface joins after the window's first frame has gone out: never part of what Android waits for. */
        override fun onAttachedToWindow() {
            super.onAttachedToWindow()
            postOnAnimation{postOnAnimation{postOnAnimation{if(!leaving&&isAttachedToWindow&&video.parent==null){addView(video,LayoutParams(1,1,Gravity.CENTER));fit()}}}}
        }

        /** The film's first picture, so nothing flashes before it starts or while the window changes shape. */
        override fun onSizeChanged(w:Int,h:Int,oldw:Int,oldh:Int) {
            super.onSizeChanged(w,h,oldw,oldh)
            night.shader=RadialGradient(w/2f,h/2f,(hypot(w.toFloat(),h.toFloat())/2f).coerceAtLeast(1f),
                intArrayOf(0xFF11503C.toInt(),0xFF0F4A38.toInt(),0xFF0C3D2E.toInt(),0xFF093024.toInt(),0xFF072A20.toInt()),floatArrayOf(0f,.25f,.5f,.75f,1f),Shader.TileMode.CLAMP)
            // Rotation, folding and split screen arrive here; the activity is not recreated for them.
            post{fit()}
        }
        override fun onDraw(canvas:Canvas) {if(!leaving||video.parent!=null)canvas.drawPaint(night)}

        private fun fit() {
            if(leaving||video.parent==null||width<=0||height<=0)return
            if(!Cut.suits(width,height)){leave(true);return}
            val next=Cut.of(width,height);val (w,h)=next.covering(width,height)
            val now=video.layoutParams
            if(now.width!=w||now.height!=h)video.layoutParams=LayoutParams(w,h,Gravity.CENTER)
            if(film!=null&&cut!=next)open(next,runCatching{film?.currentPosition}.getOrNull()?:0)
        }

        override fun surfaceCreated(holder:SurfaceHolder) {if(width>0&&height>0)open(Cut.of(width,height),0)}
        override fun surfaceChanged(holder:SurfaceHolder,format:Int,width:Int,height:Int)=Unit
        override fun surfaceDestroyed(holder:SurfaceHolder) {closeFilm();if(!leaving&&shown)post{leave(true)}}

        private fun open(next:Cut,at:Int) {
            runCatching {
                closeFilm()
                cut=next
                val player=MediaPlayer()
                film=player
                context.resources.openRawResourceFd(next.file).use{player.setDataSource(it.fileDescriptor,it.startOffset,it.length)}
                player.setSurface(video.holder.surface)
                player.setOnInfoListener{_,what,_->if(what==MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START&&!shown){shown=true;play()};false}
                player.setOnPreparedListener{p->runCatching{if(at>0)p.seekTo(at.toLong(),MediaPlayer.SEEK_CLOSEST);p.start()}.onFailure{leave(true)}}
                player.setOnCompletionListener{leave(false)}
                player.setOnErrorListener{_,_,_->leave(true);true}
                player.prepareAsync()
            }.onFailure{leave(true)}
        }
        private fun closeFilm() {
            film?.let{p->runCatching{p.setOnCompletionListener(null);p.release()}}
            film=null
        }

        private fun play() {if(shown&&musicReady&&!leaving)runCatching{music?.start()}}

        /** Made ready while the film prepares, started with its first picture. Only when the phone is set to ring and nothing else is already playing. */
        private fun sound() {
            runCatching {
                val audio=context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
                if(io.atmos.weather.notifications.DoNotDisturb.silenced(context)||audio.isMusicActive)return
                val next=MediaPlayer()
                music=next
                context.resources.openRawResourceFd(R.raw.thinn_intro_sound).use{next.setDataSource(it.fileDescriptor,it.startOffset,it.length)}
                next.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                next.setOnErrorListener{_,_,_->silence();true}
                next.setOnCompletionListener{silence();if(leaving)remove()}
                next.setOnPreparedListener{musicReady=true;play()}
                next.prepareAsync()
            }.onFailure{silence()}
        }

        private fun silence() {
            music?.let{p->runCatching{p.setOnCompletionListener(null);p.release()}}
            music=null
        }

        override fun onWindowFocusChanged(hasWindowFocus:Boolean) {
            super.onWindowFocusChanged(hasWindowFocus)
            // A permission dialog, the notification shade or another app now has the user's attention.
            if(!hasWindowFocus&&shown)leave(true)
        }
        override fun onWindowVisibilityChanged(visibility:Int) {
            super.onWindowVisibilityChanged(visibility)
            // Left for another app before it ended: that is not a failure. (Also told while it comes off the window: see [remove].)
            if(visibility!=VISIBLE&&!removing&&(alive||shown)){guard.ended();if(leaving)remove()}
        }

        override fun onDetachedFromWindow() {
            removeCallbacks(giveUp);removeCallbacks(limit);removeCallbacks(watch)
            guard.ended()
            removing=true
            closeFilm();silence()
            playing.value=false
            super.onDetachedFromWindow()
        }

        /**
         * Comes off the window once, from a turn of its own. Leaving the window tells this view that it is no
         * longer visible; answering that by leaving again, inside the first leaving, went round thousands of
         * times and froze 26.1.002 and 26.1.003 on every start with the film.
         */
        private fun remove() {
            if(removing)return
            removing=true
            post{(parent as? ViewGroup)?.removeView(this)}
        }

        /** [quick]: someone wants the app now, so the sound goes with the picture; otherwise its last chord rings out. */
        private fun leave(quick:Boolean) {
            if(leaving){if(quick)hush();return}
            leaving=true
            removeCallbacks(giveUp);removeCallbacks(limit);removeCallbacks(watch)
            isClickable=false;isFocusable=false;importantForAccessibility=IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
            guard.ended()
            playing.value=false
            if(!shown){remove();return}
            if(quick)hush()
            val ms=if(quick)220L else 420L
            video.animate().alpha(0f).setDuration(ms).start()
            animate().alpha(0f).setDuration(ms).withEndAction {
                // From here on this is an empty view that only waits for the sound to end.
                closeFilm()
                runCatching{removeView(video)}
                if(music==null)remove() else {invalidate();postDelayed({remove()},3_000L)}
            }.start()
        }

        private fun hush() {
            val p=music?:return
            android.animation.ValueAnimator.ofFloat(1f,0f).apply {
                duration=200L
                addUpdateListener{a->runCatching{val v=a.animatedValue as Float;p.setVolume(v*v,v*v)}}
                addListener(object:android.animation.AnimatorListenerAdapter(){override fun onAnimationEnd(animation:android.animation.Animator){silence();if(video.parent==null)remove()}})
                start()
            }
        }
    }
}

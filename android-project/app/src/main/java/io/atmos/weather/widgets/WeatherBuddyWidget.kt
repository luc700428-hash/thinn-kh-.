package io.atmos.weather.widgets

import android.content.Context
import android.view.View
import android.widget.RemoteViews
import androidx.compose.runtime.*
import androidx.compose.ui.unit.dp
import androidx.glance.*
import androidx.glance.appwidget.*
import androidx.glance.layout.*
import io.atmos.weather.R
import kotlinx.coroutines.launch

class WeatherBuddyWidget:CardWidget(CardKind.WEATHER)
class WeatherBuddyWidgetReceiver:SyncedWidgetReceiver(){override val glanceAppWidget:GlanceAppWidget=WeatherBuddyWidget()}

/** Native vectors resolve at the launcher's final dimensions, including after a resize. */
internal fun buddyRemote(context:Context,d:OpticalWidgetData,motion:Boolean,seed:Int,sizeDp:Float=112f,layoutId:Int=R.layout.widget_buddy_scene):RemoteViews {
    // An earthquake warning or a fresh earthquake report: the buddy becomes the quake bull.
    if(d.events.any{it.kind==WidgetEvent.Kind.EEW||it.kind==WidgetEvent.Kind.QUAKE})return bullRemote(context,d,motion)
    val kind=WeatherBuddyArt.kind(d.condition,d.day)
    // 心情引擎: the face, its little sign and what the buddy says; a tap on the buddy is a pat.
    val mood=BuddyMood.now(context)
    val weather=BuddyMood.Weather(d.condition,d.temperature.filter{it.isDigit()||it=='-'}.toDoubleOrNull(),alarm=d.events.any{it.kind!=WidgetEvent.Kind.QUAKE&&it.kind!=WidgetEvent.Kind.EEW})
    val face=BuddyMood.face(mood,weather)
    val say=BuddyMood.line(face,weather,(System.currentTimeMillis()/3_600_000L).toInt())
    val pat=android.app.PendingIntent.getBroadcast(context,7301,android.content.Intent(context,BuddyPetReceiver::class.java),
        android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE)
    // Just patted: hop, hearts and an answer in a bubble, for a few seconds.
    BuddyMood.reaction(context)?.let {line->
        if(motion&&kind!=WeatherBuddyArt.Kind.UNKNOWN)return buddyReactRemote(context,d,kind,face,line,motion,seed,pat,sizeDp)
    }
    // GONE auto-start ViewFlippers still own timers in a visible launcher window.
    // Static/unknown weather has no animation views at all.
    if(!motion||kind==WeatherBuddyArt.Kind.UNKNOWN){
        return RemoteViews(context.packageName,R.layout.widget_buddy_still).apply{
            setImageViewResource(R.id.buddy_still,BuddyVectorResources.still(kind,d.day))
            setContentDescription(R.id.buddy_root,"天氣夥伴 · ${d.description()} · ${face.label}：$say")
            setOnClickPendingIntent(R.id.buddy_root,pat)
        }
    }
    val side=sizeDp.takeIf{it.isFinite()}?.coerceIn(16f,1000f)?:112f
    val wet=kind in listOf(WeatherBuddyArt.Kind.RAIN,WeatherBuddyArt.Kind.STORM,WeatherBuddyArt.Kind.SNOW)
    val unit=android.util.TypedValue.COMPLEX_UNIT_DIP
    fun RemoteViews.rect(id:Int,left:Float,top:Float,width:Float,height:Float) {
        setViewLayoutWidth(id,side*width,unit);setViewLayoutHeight(id,side*height,unit)
        setViewLayoutMargin(id,RemoteViews.MARGIN_LEFT,side*left,unit)
        setViewLayoutMargin(id,RemoteViews.MARGIN_TOP,side*top,unit)
    }
    return RemoteViews(context.packageName,if(wet)layoutId else R.layout.widget_buddy_scene_dry).apply {
        setContentDescription(R.id.buddy_root,"天氣夥伴 · ${d.description()} · ${face.label}：$say")
        setOnClickPendingIntent(R.id.buddy_root,pat)
        if(wet)setViewVisibility(R.id.buddy_ground,View.VISIBLE)
        removeAllViews(R.id.buddy_float);removeAllViews(R.id.buddy_rain)
        if(wet)removeAllViews(R.id.buddy_ground)
        val face=RemoteViews(context.packageName,R.layout.widget_buddy_face).apply {
            setImageViewResource(R.id.buddy_body,BuddyVectorResources.body(kind,d.day))
            val eyeTop=when(kind){WeatherBuddyArt.Kind.SUN->.34f;WeatherBuddyArt.Kind.MOON->.36f;else->.42f}
            setViewVisibility(R.id.buddy_eyes,if(kind==WeatherBuddyArt.Kind.UNKNOWN)View.GONE else View.VISIBLE)
            removeAllViews(R.id.buddy_eyes)
            val random=kotlin.random.Random(seed)
            // r139: one of the many moving faces that fit the mood, the weather and the hour (one
            // 24-frame loop), a different one at each widget update; calm moments often keep the
            // blinking eyes. A face is drawn in a larger box around the eyes than the blinking eyes.
            val hour=java.time.LocalTime.now().hour
            val expression=BuddyExpression.pick(BuddyExpression.pool(face,weather,hour,d.day),seed.toLong())?.let{BuddyVectorResources.face(kind,it)}
            if(expression!=null)rect(R.id.buddy_eyes,.16f,eyeTop-.10f,.68f,.40f) else rect(R.id.buddy_eyes,.28f,eyeTop,.47f,.28f)
            if(expression!=null) expression.forEach {resource->
                addView(R.id.buddy_eyes,RemoteViews(context.packageName,R.layout.widget_buddy_frame).apply {setImageViewResource(R.id.buddy_frame,resource)})
            } else repeat(2) {
                BuddyVectorResources.eyes(kind,random.nextInt(6)).forEach {resource->
                    addView(R.id.buddy_eyes,RemoteViews(context.packageName,R.layout.widget_buddy_frame).apply {
                        setImageViewResource(R.id.buddy_frame,resource)
                    })
                }
            }
            setInt(R.id.buddy_eyes,"setFlipInterval",if(expression!=null)(BuddyExpression.LOOP_MS/expression.size).toInt()
                else 90+Math.floorMod(seed,26))
            if(face.drawable!=0){setImageViewResource(R.id.buddy_mood,face.drawable);setViewVisibility(R.id.buddy_mood,View.VISIBLE)}
            else setViewVisibility(R.id.buddy_mood,View.GONE)
            setInt(R.id.buddy_eyes,"setDisplayedChild",0)
        }
        addView(R.id.buddy_float,face)
        // Living layers behind the buddy: a weather-coloured glow on its own 2.6 s rhythm and a
        // ground shadow that tightens as the 3.6 s float lifts the buddy.
        rect(R.id.buddy_halo,.04f,.02f,.92f,.92f)
        setImageViewResource(R.id.buddy_halo_image,when(kind){
            WeatherBuddyArt.Kind.SUN->R.drawable.widget_buddy_halo_sun;WeatherBuddyArt.Kind.MOON->R.drawable.widget_buddy_halo_moon
            WeatherBuddyArt.Kind.RAIN->R.drawable.widget_buddy_halo_rain;WeatherBuddyArt.Kind.SNOW->R.drawable.widget_buddy_halo_snow
            WeatherBuddyArt.Kind.STORM->R.drawable.widget_buddy_halo_storm;WeatherBuddyArt.Kind.MIST->R.drawable.widget_buddy_halo_mist
            else->R.drawable.widget_buddy_halo_cloud})
        setInt(R.id.buddy_halo,"setFlipInterval",2600)
        rect(R.id.buddy_shadow,.24f,.84f,.52f,.09f)
        setInt(R.id.buddy_shadow,"setFlipInterval",3600)
        setInt(R.id.buddy_float,"setFlipInterval",3600)
        // Tight layer bounds keep a large character sharp without full-card animated bitmaps.
        rect(R.id.buddy_rain,0f,if(wet).64f else 0f,1f,if(wet).34f else 1f)
        rect(R.id.buddy_ground,0f,.86f,1f,.10f)
        BuddyVectorResources.effects(kind).forEach {resource->
            addView(R.id.buddy_rain,RemoteViews(context.packageName,R.layout.widget_buddy_frame).apply {setImageViewResource(R.id.buddy_frame,resource)})
        }
        BuddyVectorResources.ground(kind).forEach {resource->
            addView(R.id.buddy_ground,RemoteViews(context.packageName,R.layout.widget_buddy_frame).apply {setImageViewResource(R.id.buddy_frame,resource)})
        }
        val period=if(wet)35 else 90
        setInt(R.id.buddy_rain,"setFlipInterval",period)
        setInt(R.id.buddy_rain,"setDisplayedChild",0)
        if(wet){setInt(R.id.buddy_ground,"setFlipInterval",period);setInt(R.id.buddy_ground,"setDisplayedChild",0)}
    }
}
/**
 * The answer to a pat. A widget is a picture the launcher redraws, so the motion comes from the
 * launcher's own view animations, each played once: three hops that get smaller (squash, stretch, a
 * small tilt) ending exactly at rest, hearts with each hop and its reply popping up in a bubble.
 * When the reaction is over the pat receiver redraws the widget and the buddy floats calmly again.
 */
internal fun buddyReactRemote(context:Context,d:OpticalWidgetData,kind:WeatherBuddyArt.Kind,face:BuddyMood.Face,line:String,
    motion:Boolean,seed:Int,pat:android.app.PendingIntent,sizeDp:Float=112f):RemoteViews {
    val shown=io.atmos.weather.ui.tr(line)
    return RemoteViews(context.packageName,R.layout.widget_buddy_react).apply {
        setContentDescription(R.id.buddy_root,"天氣夥伴 · ${d.description()} · ${face.label}：$shown")
        setOnClickPendingIntent(R.id.buddy_root,pat)
        setTextViewText(R.id.buddy_say,shown)
        // The reply needs room above the head; a small buddy answers with hearts and the hop only.
        val side=sizeDp.takeIf{it.isFinite()}?:112f
        if(side<96f)setViewVisibility(R.id.buddy_bubble,View.GONE)
        else setTextViewTextSize(R.id.buddy_say,android.util.TypedValue.COMPLEX_UNIT_DIP,(side*.1f).coerceIn(11f,16f))
        setTextViewText(R.id.buddy_say0,shown)
        setTextViewTextSize(R.id.buddy_say0,android.util.TypedValue.COMPLEX_UNIT_DIP,(side*.1f).coerceIn(11f,16f))
        removeAllViews(R.id.buddy_hop)
        // Two identical faces: the flipper is advanced once, so the hops play once and the buddy rests.
        fun hopFace()=RemoteViews(context.packageName,R.layout.widget_buddy_face).apply {
            setImageViewResource(R.id.buddy_body,BuddyVectorResources.body(kind,d.day))
            val eyeTop=when(kind){WeatherBuddyArt.Kind.SUN->.34f;WeatherBuddyArt.Kind.MOON->.36f;else->.42f}
            val unit=android.util.TypedValue.COMPLEX_UNIT_DIP
            // r139: a pat gets one of the pat faces (a blush, a wink, giggles, a kiss…), as in the app.
            val now=BuddyMood.read(context)
            val faceFrames=BuddyExpression.pick(BuddyExpression.reactions(BuddyExpression.Doing.PET,now.affection),seed.toLong()*31+now.petsToday)?.let{BuddyVectorResources.face(kind,it)}
            val (left,top,w,h)=if(faceFrames!=null)listOf(.16f,eyeTop-.10f,.68f,.40f) else listOf(.28f,eyeTop,.47f,.28f)
            setViewLayoutWidth(R.id.buddy_eyes,side*w,unit);setViewLayoutHeight(R.id.buddy_eyes,side*h,unit)
            setViewLayoutMargin(R.id.buddy_eyes,RemoteViews.MARGIN_LEFT,side*left,unit)
            setViewLayoutMargin(R.id.buddy_eyes,RemoteViews.MARGIN_TOP,side*top,unit)
            removeAllViews(R.id.buddy_eyes)
            val frames=faceFrames?:BuddyVectorResources.eyes(kind,Math.floorMod(seed,6))
            frames.forEach {resource->
                addView(R.id.buddy_eyes,RemoteViews(context.packageName,R.layout.widget_buddy_frame).apply {setImageViewResource(R.id.buddy_frame,resource)})
            }
            setInt(R.id.buddy_eyes,"setFlipInterval",(BuddyExpression.LOOP_MS/frames.size).toInt().coerceAtLeast(40))
            val mood=if(face==BuddyMood.Face.LOVE)R.drawable.buddy_mood_love else R.drawable.buddy_mood_happy
            setImageViewResource(R.id.buddy_mood,mood);setViewVisibility(R.id.buddy_mood,View.VISIBLE)
        }
        addView(R.id.buddy_hop,hopFace());addView(R.id.buddy_hop,hopFace())
        showNext(R.id.buddy_hop);showNext(R.id.buddy_hearts)
        if(side>=96f)showNext(R.id.buddy_bubble)
    }
}

/**
 * The quake bull: 地牛 (the earth ox) rearing up and stamping: the ground splits with a glow, stones jump, dust rolls out,
 * 24 vector frames (tools/make_quake_bull.py) looping every 1.68 s without a seam.
 */
internal val BULL_FRAMES=intArrayOf(R.drawable.widget_bull_f00,R.drawable.widget_bull_f01,R.drawable.widget_bull_f02,R.drawable.widget_bull_f03,
    R.drawable.widget_bull_f04,R.drawable.widget_bull_f05,R.drawable.widget_bull_f06,R.drawable.widget_bull_f07,R.drawable.widget_bull_f08,
    R.drawable.widget_bull_f09,R.drawable.widget_bull_f10,R.drawable.widget_bull_f11,R.drawable.widget_bull_f12,R.drawable.widget_bull_f13,
    R.drawable.widget_bull_f14,R.drawable.widget_bull_f15,R.drawable.widget_bull_f16,R.drawable.widget_bull_f17,R.drawable.widget_bull_f18,
    R.drawable.widget_bull_f19,R.drawable.widget_bull_f20,R.drawable.widget_bull_f21,R.drawable.widget_bull_f22,R.drawable.widget_bull_f23)
internal fun bullRemote(context:Context,d:OpticalWidgetData,motion:Boolean):RemoteViews {
    val eew=d.events.any{it.kind==WidgetEvent.Kind.EEW}
    val label=if(eew)"地震速報中 · 地牛" else "最新地震報告 · 地牛"
    if(!motion)return RemoteViews(context.packageName,R.layout.widget_buddy_still).apply{
        setImageViewResource(R.id.buddy_still,R.drawable.widget_bull_still);setContentDescription(R.id.buddy_root,label)
    }
    return RemoteViews(context.packageName,R.layout.widget_buddy_bull).apply{
        setContentDescription(R.id.buddy_root,label)
        removeAllViews(R.id.buddy_bull)
        BULL_FRAMES.forEach{frame->addView(R.id.buddy_bull,RemoteViews(context.packageName,R.layout.widget_buddy_frame).apply{setImageViewResource(R.id.buddy_frame,frame)})}
        setInt(R.id.buddy_bull,"setFlipInterval",70)
        setInt(R.id.buddy_bull,"setDisplayedChild",0)
    }
}
@Composable internal fun BuddyScene(context:Context,d:OpticalWidgetData,size:Float,motion:Boolean) {
    val seed=remember(d.stamp,d.condition,d.day){(d.stamp xor (d.stamp ushr 32)).toInt()}
    val reacting=BuddyMood.reaction(context)!=null
    val remote=remember(d.condition,d.day,d.stamp,motion,size,d.events,reacting){buddyRemote(context,d,motion,seed,size)}
    AndroidRemoteViews(remote,GlanceModifier.width(size.dp).height(size.dp))
}

/**
 * A tap on the buddy in a widget: a pat. A light tap is felt at once, every widget redraws with the
 * buddy hopping and answering, and a few seconds later it settles back.
 *
 * The broadcast must end within a few milliseconds. Before r126 it read the settings on the main
 * thread and then held the broadcast open across two full redraws of all eight widgets plus the
 * 3.4 s reaction; a slow redraw pushed it past Android's limit and the app was reported as not
 * responding. Now the pat itself runs off the main thread, both redraws go to WorkManager, and the
 * broadcast is finished as soon as the pat is recorded (at most a few seconds, never a redraw).
 */
class BuddyPetReceiver:android.content.BroadcastReceiver(){
    override fun onReceive(context:Context,intent:android.content.Intent){
        val app=context.applicationContext
        val pending=goAsync()
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob()+kotlinx.coroutines.Dispatchers.IO).launch {
            try {
                kotlinx.coroutines.withTimeoutOrNull(PAT_BUDGET_MS) {
                    runCatching{feel(app,io.atmos.weather.haptics.HapticSignatures.of(io.atmos.weather.haptics.HapticEngine.Event.TAP))}
                    val line=runCatching{BuddyActs.pat(app)}.getOrNull()?:return@withTimeoutOrNull
                    val resting=BuddyMood.reactionLeft(app)==0L
                    runCatching{BuddyMood.startReaction(app,line)}
                    runCatching{Q3Resources.Reaction.entries.getOrNull(BuddyActs.current(app))?.let{act->
                        if(app.getSharedPreferences("thinn_settings",Context.MODE_PRIVATE).getBoolean("widget_pet_haptic",true))
                            io.atmos.weather.haptics.HapticEngine(app).playScore(BuddyActs.score(act),background=true)}}
                    // r142: the buddy jumps and answers right away, before the full redraw.
                    // Since 2026-12-30 a card is kept in many sizes, and the phone drops a change in place of such a one
                    // without a word: the buddy moved its lips and nothing was to be read. So the tapped widget is drawn
                    // whole, at once and here; its pictures are all there, only the companion and its words are new.
                    val tapped=intent.getIntExtra(BuddyPatInstant.WIDGET,0)
                    // The broadcast does not wait for it (r126).
                    if(tapped>0)answering.launch{runCatching{WidgetSync.draw(app,tapped)}} else runCatching{BuddyPatInstant.show(app,intent,line,resting)}
                    runCatching{BuddyPetRedraw.schedule(app)}
                }
            } finally {pending.finish()}
        }
    }
    /** 26.1: the touch itself, then the rhythm of the act the buddy answers with (BuddyActs.rhythm). */
    private fun feel(context:Context,beats:List<io.atmos.weather.haptics.HapticSignatures.Beat>) {
        if(!context.getSharedPreferences("thinn_settings",Context.MODE_PRIVATE).getBoolean("widget_pet_haptic",true))return
        io.atmos.weather.haptics.HapticEngine(context).playBeats(beats,background=true)
    }
    companion object {
        /** The broadcast is never held longer than this, whatever the disk or WorkManager does. */
        const val PAT_BUDGET_MS=4_000L
        private val answering=kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob()+kotlinx.coroutines.Dispatchers.Default)
    }
}

/**
 * r142: a tap answers at once. Drawing all the widgets again takes a moment, so the receiver first
 * changes only the buddy in place (AppWidgetManager.partiallyUpdateAppWidget): the tapped buddy's
 * reaction, which its tap carries, replaces the standing buddy in every card. The full redraw that
 * follows keeps the reaction on screen until it is done, then the buddy settles as before.
 */
internal object BuddyPatInstant {
    internal const val Q3_REACTIONS="q3_reactions"
    internal const val SIDE="side_dp"
    internal const val PLACE="place_dp"
    internal const val KIND="buddy_kind"
    internal const val WIDGET="widget_id"
    internal const val CARD="card_dp"
    /** The tap on a card's Q character: it carries that character's reactions and its size. */
    fun q3Pat(context:Context,reactions:IntArray,sideDp:Float,motion:Boolean,xDp:Float=0f,kind:Q3Resources.Kind?=null,widgetId:Int=0,stand:BuddyPlace?=null):android.app.PendingIntent {
        val intent=android.content.Intent(context,BuddyPetReceiver::class.java)
        if(motion&&reactions.isNotEmpty())intent.putExtra(Q3_REACTIONS,reactions).putExtra(SIDE,sideDp).putExtra(PLACE,xDp).putExtra(KIND,kind?.name)
            .putExtra(CARD,stand?.let{"${it.box.y} ${it.wide} ${it.high}"})
        if(widgetId>0)intent.putExtra(WIDGET,widgetId)
        // One PendingIntent per kind of buddy and size; the same request code would share one set of extras.
        val code=7302+Math.floorMod(31*(31*reactions.contentHashCode()+(sideDp*10f).toInt())+(xDp*10f).toInt()*2+(if(motion)1 else 0)+widgetId*1_009,40_000)
        return android.app.PendingIntent.getBroadcast(context,code,intent,
            android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE)
    }
    /** Shows the reaction in place in every widget that has a card buddy; the rest of each widget is left as it is. */
    fun show(context:Context,intent:android.content.Intent,line:String,resting:Boolean=true) {
        val reactions=intent.getIntArrayExtra(Q3_REACTIONS)?.takeIf{it.isNotEmpty()}?:return
        val side=intent.getFloatExtra(SIDE,0f);val place=intent.getFloatExtra(PLACE,0f)
        val stand=intent.getStringExtra(CARD)?.split(' ')?.mapNotNull{it.toFloatOrNull()}?.takeIf{it.size==3}?.let{BuddyPlace(CardSpot(place,it[0],side,side),it[1],it[2])}?:BuddyPlace.alone(side,place-SPEECH_EDGE)
        val manager=android.appwidget.AppWidgetManager.getInstance(context)
        val ids=manager.getInstalledProvidersForPackage(context.packageName,null)
            .flatMap{manager.getAppWidgetIds(it.provider).toList()}.distinct()
        if(ids.isEmpty())return
        val views=RemoteViews(context.packageName,R.layout.widget_q3_still).apply {
            val kind=Q3Resources.Kind.entries.firstOrNull{it.name==intent.getStringExtra(KIND)}
            // 26.1.009: a change in place is added to what the phone keeps of the widget, pictures and all. A few pats
            // with a round of pictures each were more than a widget may weigh, and the whole widget disappeared. So
            // only the words come at once; what it does follows with the full redraw, which replaces everything.
            val idle=if(kind!=null)BuddyFrames.get(context,kind,null) else null
            if(idle!=null) {
                // Standing about, it makes room for the words at once; in the middle of an act the redraw brings them.
                if(resting)bubbleFor(context,line,side,place-SPEECH_EDGE,stand)?.let{said->
                    val at=BuddyFrames.spot(idle.box,idle.box,side,Speech.of(io.atmos.weather.ui.I18n.t(line),side,place-SPEECH_EDGE).down)
                    telling(said,stand)
                    CardShare.run{share(CardShare.BUDDY,stand.region,stand.wide,stand.high);share(CardShare.ACTOR,stand.inside(stand.onCard(android.graphics.RectF(at.x,at.y,at.x+at.w,at.y+at.h))),stand.region.width(),stand.region.height())}
                }
                return@apply
            }
            removeAllViews(R.id.card_buddy)
            addView(R.id.card_buddy,q3ReactionRemote(context,q3Pick(context,reactions),line,side,place-SPEECH_EDGE))
        }
        // A widget whose launcher view cannot take it simply waits for the full redraw.
        for(id in ids)runCatching{manager.partiallyUpdateAppWidget(id,views)}
    }
}

/**
 * The two widget redraws a pat needs: one now (the buddy hops and answers) and one after the
 * reaction ends (it settles back). Both run in WorkManager, not in the tap's broadcast.
 * Taps in quick succession share one redraw now, and each tap pushes the settle redraw back.
 */
object BuddyPetRedraw {
    internal const val NOW="thinn-buddy-pet-now"
    internal const val SETTLE="thinn-buddy-pet-settle"
    /** r148: the buddy acted on its own during a redraw; this brings it back to rest afterwards. */
    fun settle(context:Context){
        androidx.work.WorkManager.getInstance(context).enqueueUniqueWork(SETTLE,androidx.work.ExistingWorkPolicy.REPLACE,
            androidx.work.OneTimeWorkRequestBuilder<BuddyPetRedrawWorker>()
                .setInitialDelay(BuddyMood.REACTION_MS+200L,java.util.concurrent.TimeUnit.MILLISECONDS).build())
    }
    fun schedule(context:Context){
        val work=androidx.work.WorkManager.getInstance(context)
        // r142: expedited, so the hop and the reply show right after the tap (an ordinary job may start
        // seconds later); without the quota it still runs as an ordinary job.
        work.enqueueUniqueWork(NOW,androidx.work.ExistingWorkPolicy.KEEP,
            androidx.work.OneTimeWorkRequestBuilder<BuddyPetRedrawWorker>()
                .setExpedited(androidx.work.OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                .setInputData(androidx.work.workDataOf(BuddyPetRedrawWorker.PAT to true)).build())
        work.enqueueUniqueWork(SETTLE,androidx.work.ExistingWorkPolicy.REPLACE,
            androidx.work.OneTimeWorkRequestBuilder<BuddyPetRedrawWorker>()
                .setInitialDelay(BuddyMood.REACTION_MS+200L,java.util.concurrent.TimeUnit.MILLISECONDS).build())
    }
}

class BuddyPetRedrawWorker(context:Context,params:androidx.work.WorkerParameters):androidx.work.CoroutineWorker(context,params){
    override suspend fun doWork():androidx.work.ListenableWorker.Result {
        val app=applicationContext
        return try {
            if(inputData.getBoolean(PAT,false)) {
                // The pat's redraw: every widget drawn now shows the hop and the reply, and the
                // 3.2 s are counted from when the last one is on screen.
                val held=BuddyMood.holdReaction(app)
                try {WidgetSync.answer(app)} finally {if(held)BuddyMood.releaseReaction(app)}
            } else {
                // The settle redraw waits until the reaction is really over (it may have started late).
                val deadline=System.currentTimeMillis()+60_000L
                while(System.currentTimeMillis()<deadline) {
                    val left=BuddyMood.reactionLeft(app)
                    if(left<=0L)break
                    kotlinx.coroutines.delay(left+150L)
                }
                WidgetSync.answer(app)
            }
            androidx.work.ListenableWorker.Result.success()
        } catch(cancel:kotlinx.coroutines.CancellationException){throw cancel}
        catch(_:Exception){androidx.work.ListenableWorker.Result.success()}
    }
    companion object {internal const val PAT="pat"}
}

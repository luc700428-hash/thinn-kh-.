package io.atmos.weather.widgets

import androidx.glance.appwidget.compose
import android.content.Context
import androidx.work.*
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.datastore.preferences.core.longPreferencesKey
import io.atmos.weather.AppContainer
import io.atmos.weather.domain.model.*
import io.atmos.weather.domain.repository.WeatherLoadResult
import kotlinx.coroutines.CancellationException
import java.util.concurrent.TimeUnit

/** WorkManager is not an exact timer. Android allows periodic work every >=15 minutes; the ten minutes in between come from the shared look of [io.atmos.weather.comfort.RainWatch]. */
object WidgetSync {
    private const val PERIODIC = "thinn-khi-widget-interval-v3"
    private const val NOW = "thinn-khi-widget-now"
    internal val VIEW_REVISION=longPreferencesKey("view_revision")
    fun schedule(context:Context) {
        val requested=minutes(context)
        val backgroundMinutes=requested.coerceAtLeast(15)
        val request=PeriodicWorkRequestBuilder<WeatherWidgetWorker>(backgroundMinutes.toLong(),TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(context).apply {
            cancelUniqueWork("weather-widget-hourly")
            enqueueUniquePeriodicWork(PERIODIC,ExistingPeriodicWorkPolicy.UPDATE,request)
        }
    }
    /** How often the person wants new data (資料更新頻率). */
    fun minutes(context:Context):Int=context.getSharedPreferences("thinn_settings",Context.MODE_PRIVATE).getInt("refresh_minutes",io.atmos.weather.data.DataPace.WEATHER).coerceIn(5,120)
    /** Whether anything outside the app shows the weather: a widget, or the notice that stays. */
    fun shown(context:Context):Boolean=runCatching{
        val manager=android.appwidget.AppWidgetManager.getInstance(context)
        manager.getInstalledProvidersForPackage(context.packageName,null).any{manager.getAppWidgetIds(it.provider).isNotEmpty()}}.getOrDefault(true)||
        runCatching{io.atmos.weather.notifications.LiveStatus.on(context)}.getOrDefault(false)
    /** The minutes that lie between two looks for the widgets: a little less than asked for, since a job never comes to the second. Where nothing is shown, half an hour is enough. */
    fun rest(context:Context):Int=if(shown(context))(minutes(context)-2).coerceAtLeast(3) else 28
    fun request(context:Context) {
        WorkManager.getInstance(context).enqueueUniqueWork(NOW,ExistingWorkPolicy.KEEP,
            OneTimeWorkRequestBuilder<WeatherWidgetWorker>().setInputData(Data.Builder().putBoolean("asked",true).build())
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL,30,TimeUnit.SECONDS).build())
    }
    /** The receiver of every widget, with what it shows. */
    private val cards:List<Pair<Class<*>,()->CardWidget>> = listOf(
        WeatherBuddyWidgetReceiver::class.java to ::WeatherBuddyWidget,BuddyClockWidgetReceiver::class.java to ::BuddyClockWidget,
        BuddyForecastWidgetReceiver::class.java to ::BuddyForecastWidget,BuddyOutingWidgetReceiver::class.java to ::BuddyOutingWidget,
        ThinnCityWidgetReceiver::class.java to ::ThinnCityWidget,ThinnAlertWidgetReceiver::class.java to ::ThinnAlertWidget,
        ThinnHourlyWidgetReceiver::class.java to ::ThinnHourlyWidget,ThinnAirWidgetReceiver::class.java to ::ThinnAirWidget)
    /**
     * Widgets just put on the home screen, or given another size: drawn at once, by the same way as every
     * other refresh. Glance's own way knows only the sizes the launcher announced and none of the steps
     * between (WidgetRoom), and a launcher that measured a little less took the picture of the wrong one.
     */
    fun place(context:Context,ids:IntArray) {
        if(ids.isEmpty())return
        WorkManager.getInstance(context).enqueueUniqueWork("thinn-widget-place-"+ids.sorted().joinToString("-").take(80),ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<WidgetPlaceWorker>().setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                .setInputData(Data.Builder().putIntArray(WidgetPlaceWorker.IDS,ids).build()).build())
    }
    internal suspend fun draw(context:Context,appWidgetId:Int) {
        val name=android.appwidget.AppWidgetManager.getInstance(context).getAppWidgetInfo(appWidgetId)?.provider?.className?:return
        val widget=cards.firstOrNull{it.first.name==name}?.second?.invoke()?:return
        val manager=GlanceAppWidgetManager(context);val id=manager.getGlanceIdBy(appWidgetId)
        if(!renderOffMain(context,manager,widget,id)) widget.update(context,id)
    }
    /**
     * Only the companion has changed (a pat, or the end of one): the cards keep the pictures they have, nothing is painted
     * or read anew, and the answer is there as fast as the phone takes it.
     */
    suspend fun answer(context:Context) {
        io.atmos.weather.ui.AppThemeColors.initialize(context)
        val phone=android.appwidget.AppWidgetManager.getInstance(context)
        for((receiver,_) in cards)for(id in phone.getAppWidgetIds(android.content.ComponentName(context,receiver)))
            try {draw(context,id)} catch(cancel:CancellationException){throw cancel} catch(error:Exception){android.util.Log.w("WidgetPat","draw",error)}
    }
    suspend fun refreshAll(context:Context) {
        io.atmos.weather.ui.AppThemeColors.initialize(context)
        val widgets=listOf(WeatherBuddyWidget(),BuddyClockWidget(),BuddyForecastWidget(),BuddyOutingWidget(),ThinnCityWidget(),ThinnAlertWidget(),ThinnHourlyWidget(),ThinnAirWidget())
        val manager=GlanceAppWidgetManager(context)
        var failure:Exception?=null
        for(widget in widgets) {
            try {
                for(id in manager.getGlanceIds(widget.javaClass)) {
                    updateAppWidgetState(context,id){p->p[VIEW_REVISION]=(p[VIEW_REVISION]?:0L)+1L}
                    if(!renderOffMain(context,manager,widget,id)) widget.update(context,id)
                }
            } catch(cancel:CancellationException){throw cancel}
            catch(error:Exception){failure=error}
        }
        // The weather status notification follows the same data as the widgets.
        runCatching{io.atmos.weather.notifications.LiveStatus.sync(context)}
        failure?.let{throw it}
    }
    /**
     * Glance runs a widget session on the main thread: drawing the widget pictures and copying
     * their bitmaps into RemoteViews there froze the app for about a second (卡頓紀錄:
     * Bitmap.nativeCopyAshmem under RemoteViews.addStableView). So the widget is composed here, on
     * this worker's thread, for each of its sizes, and handed to the launcher directly. Glance's own
     * session is only the fallback.
     */
    @OptIn(androidx.glance.ExperimentalGlanceApi::class)
    private suspend fun renderOffMain(context:Context,manager:GlanceAppWidgetManager,widget:androidx.glance.appwidget.GlanceAppWidget,
                                      id:androidx.glance.GlanceId):Boolean = try {
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            val appId=manager.getAppWidgetId(id)
            val state=androidx.glance.appwidget.state.getAppWidgetState(context,androidx.glance.state.PreferencesGlanceStateDefinition,id)
            // Every size the launcher announced, each in several steps: see WidgetRoom.
            val options=WidgetRoom.options(context,appId)
            // A widget the phone refuses is taken off the home screen until the next one comes (its views are
            // thrown away): so it is tried again at once with fewer pictures of the companion, then with one.
            var last:Throwable?=null
            for(light in 0..2) {
                val views=synchronizedLight(light) {widget.compose(context,id,options=options,state=state)}
                try {android.appwidget.AppWidgetManager.getInstance(context).updateAppWidget(appId,views);last=null;break}
                catch(error:RuntimeException){last=error}
            }
            last?.let{throw it}
            true
        }
    } catch(cancel:CancellationException){throw cancel}
    catch(error:Throwable){false}

    private suspend fun <T> synchronizedLight(light:Int,make:suspend()->T):T {BuddyFrames.light=light;try {return make()} finally {BuddyFrames.light=0}}

    fun updateVisible(context:Context) { refreshCached(context) }
    /** Bumped by every cached-refresh request; a render in progress repeats once if it moved. */
    internal val cachedRequests=java.util.concurrent.atomic.AtomicLong(0)
    internal val cachedRendering=java.util.concurrent.atomic.AtomicBoolean(false)
    internal val cachedPendingSince=java.util.concurrent.atomic.AtomicLong(0)
    @Volatile private var cachedPendingManager:java.lang.ref.WeakReference<WorkManager>?=null
    fun refreshCached(context:Context){
        // A burst of preferences/snapshots needs only the latest cached presentation.
        // Appending one render per change lets obsolete work keep rebuilding launcher trees, and
        // replacing a render that is already drawing threw its work away and started over: during a
        // slider drag or petting the buddy the widgets were redrawn non-stop and the app stuttered.
        // So: a pending render is replaced (it reads the newest settings when it runs); a render in
        // progress is left alone and simply runs once more afterwards.
        cachedRequests.incrementAndGet()
        if(cachedRendering.get())return
        // Already waiting to run: it will read the newest settings, so a slider drag does not
        // rewrite WorkManager's database on every frame. A stale mark (work lost) is ignored.
        val manager=WorkManager.getInstance(context)
        val now=android.os.SystemClock.elapsedRealtime()
        val since=cachedPendingSince.get()
        if(since>0&&now-since<10_000L&&cachedPendingManager?.get()===manager)return
        cachedPendingSince.set(now);cachedPendingManager=java.lang.ref.WeakReference(manager)
        // Right after the app starts, the widgets wait a few seconds: redrawing every widget bitmap
        // while the first screens are being drawn made launch stutter.
        val sinceStart=android.os.SystemClock.uptimeMillis()-android.os.Process.getStartUptimeMillis()
        val delay=if(sinceStart in 0 until 8_000L)(8_000L-sinceStart).coerceAtLeast(400L) else 400L
        manager.enqueueUniqueWork("thinn-widget-cached-view",ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<WidgetCachedViewWorker>()
                .setInitialDelay(delay,TimeUnit.MILLISECONDS).build())
    }
}
class WeatherWidgetWorker(context:Context,params:WorkerParameters):CoroutineWorker(context,params){
    override suspend fun doWork():Result {
        val asked=inputData.getBoolean("asked",false)
        // The job that comes every fifteen minutes has nothing to do when the shared look was here already.
        if(!asked&&!io.atmos.weather.comfort.RainWatch.claim(applicationContext,"widgets",WidgetSync.rest(applicationContext)))return Result.success()
        return look(applicationContext,asked)
    }
    companion object {
        /** New weather for the widgets, the notice that stays and the voice of the alarm. */
        suspend fun look(context:Context,asked:Boolean):Result {
            // 目前位置 follows the phone: find where it is before fetching (see WidgetLocation).
            runCatching{WidgetLocation.refresh(context)}
            val target=WidgetSnapshotStore.target(context)
            val city=target.city
            return try {
                val result=AppContainer.repository(context).load(city,asked)
                if(WidgetSnapshotStore.target(context).revision!=target.revision)return Result.retry()
                var changed=true
                if(result is WeatherLoadResult.Success) {
                    // It rains on the widgets when it was just seen to rain, as on the home page (until 26.1.015 only with the app open).
                    val rain=io.atmos.weather.comfort.RainNow.seen(city.coordinate.latitude,city.coordinate.longitude,java.time.Instant.now())
                    val weather=io.atmos.weather.comfort.RainNow.applyTo(result.value,rain)
                    // Avoid a background request overwriting a newly selected city.
                    if (WidgetSnapshotStore.publish(context,weather,target.revision)) {
                        io.atmos.weather.alarm.WeatherAlarmSpeechCache.save(context,weather)
                    }
                    changed=drawn(context,weather)
                }
                // r148: now and then the buddy does one of its acts by itself as the new weather comes in.
                val chatted=runCatching{BuddyActs.chatter(context,null)}.getOrDefault(false)
                // Drawing them is the costly part: left out while the weather is the same as ten minutes ago.
                if(asked||changed||chatted)WidgetSync.refreshAll(context) else runCatching{io.atmos.weather.notifications.LiveStatus.sync(context)}
                if(chatted)runCatching{BuddyPetRedraw.settle(context)}
                if(result is WeatherLoadResult.Failure) Result.retry() else Result.success()
            } catch (cancel:CancellationException){throw cancel}
            catch (_:Exception){Result.retry()}
        }
        /** Whether the widgets show anything else than [w]; at the latest after half an hour they are drawn anew. */
        internal fun drawn(context:Context,w:WeatherSnapshot,now:Long=System.currentTimeMillis()):Boolean {
            val p=context.getSharedPreferences("weather_cache",Context.MODE_PRIVATE);val at=java.time.Instant.EPOCH
            val same=w.copy(observedAt=at,fetchedAt=at).toString().hashCode()
            if(p.getInt("widget_drawn",0)==same&&now-p.getLong("widget_drawn_at",0L) in 0L until 28*60_000L)return false
            p.edit().putInt("widget_drawn",same).putLong("widget_drawn_at",now).apply();return true
        }
    }
}

class WidgetPlaceWorker(context:Context,params:WorkerParameters):CoroutineWorker(context,params){
    override suspend fun doWork():Result {
        io.atmos.weather.ui.AppThemeColors.initialize(applicationContext)
        for(id in inputData.getIntArray(IDS)?:IntArray(0)) try {WidgetSync.draw(applicationContext,id)}
            catch(cancel:CancellationException){throw cancel} catch(error:Exception){android.util.Log.w("WidgetPlace","draw",error)}
        return Result.success()
    }
    companion object {const val IDS="ids"}
}
class WidgetCachedViewWorker(context:Context,params:WorkerParameters):CoroutineWorker(context,params){
    override suspend fun doWork():Result {
        WidgetSync.cachedRendering.set(true)
        WidgetSync.cachedPendingSince.set(0)
        var seen=WidgetSync.cachedRequests.get()
        return try {
            var rounds=0
            do {
                seen=WidgetSync.cachedRequests.get()
                WidgetSync.refreshAll(applicationContext)
                // Changes made while drawing: draw once more after a short pause that gathers them.
                val again=WidgetSync.cachedRequests.get()!=seen&&++rounds<6
                if(again)kotlinx.coroutines.delay(500)
            } while(again)
            Result.success()
        } catch(cancel:CancellationException){throw cancel}
        catch(_:Exception){Result.retry()}
        finally {
            WidgetSync.cachedRendering.set(false)
            // A request that arrived just as this render was finishing still gets its own render.
            if(WidgetSync.cachedRequests.get()!=seen)WidgetSync.refreshCached(applicationContext)
        }
    }
}

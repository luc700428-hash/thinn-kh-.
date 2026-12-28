package io.atmos.weather.presentation.home

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import io.atmos.weather.AppContainer
import io.atmos.weather.data.DataPace
import io.atmos.weather.domain.model.*
import io.atmos.weather.domain.repository.WeatherDataRepository
import io.atmos.weather.domain.repository.WeatherLoadResult
import io.atmos.weather.domain.visual.*
import io.atmos.weather.widgets.WidgetSync
import io.atmos.weather.widgets.WidgetSnapshotStore
import io.atmos.weather.alerts.CwaCountyHazardFeed
import io.atmos.weather.alerts.CwaCountyHazard
import io.atmos.weather.alerts.CwaWarningFeed
import io.atmos.weather.alerts.CwaAlertWorker
import io.atmos.weather.alerts.CwaWarning
import io.atmos.weather.location.SavedCityStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.async
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import io.atmos.weather.location.*

sealed interface WeatherIntent {
    data class SelectCity(val city: WeatherCity) : WeatherIntent
    data object Refresh : WeatherIntent
}
/** GPS is separate from weather loading so slow location providers never appear inert. */
enum class LocationPhase { IDLE, PERMISSION, LOCATING, GEOCODING, WEATHER, SUCCESS, ERROR, DISABLED, DENIED }
data class LocationFeedback(
    val phase: LocationPhase = LocationPhase.IDLE,
    val detail: String = ""
) {
    val inProgress: Boolean
        get() = phase == LocationPhase.PERMISSION || phase == LocationPhase.LOCATING ||
            phase == LocationPhase.GEOCODING || phase == LocationPhase.WEATHER
}

data class WeatherUiState(
    val city: WeatherCity = SampleCities.all.first(),
    val locationFeedback: LocationFeedback = LocationFeedback(),
    val loading: Boolean = false,
    val weather: WeatherSnapshot? = null,
    /** The person's own report of the sky here, shown instead of the forecast for an hour. */
    val report: io.atmos.weather.report.WeatherReports.Report? = null,
    val scene: WeatherScene? = null,
    val fromCache: Boolean = false,
    val stale: Boolean = false,
    val error: String? = null,
    val searching: Boolean = false,
    val searchResults: List<WeatherCity> = emptyList(),
    val savedCities: List<WeatherCity> = emptyList(),
    val searchExecuted: Boolean = false,
    val searchError: String? = null,
    val officialHazards: List<CwaCountyHazard> = emptyList(),
    val officialHazardsStatus: String = "尚未檢查縣市警特報",
    val cwaWarnings: List<CwaWarning> = emptyList(),
    val cwaCheckStatus: String = "尚未查詢中央氣象署特報"
)
class WeatherViewModel(
    private val repository: WeatherDataRepository,
    private val context: Context,
    /** Off only for UI tests, so a real warning issued that day cannot change the fixture scene. */
    private val liveWarnings: Boolean = true,
    /**
     * r120: check the 15-minute forecast and the nearest rain gauges, and show rain on the sky when
     * it is raining now. Off in tests (the default here), on in the app (see [Factory]).
     */
    private val liveRain: Boolean = false
) : ViewModel() {
    private val prefs = context.getSharedPreferences("atmos_settings", Context.MODE_PRIVATE)
    private val startCity = run {
        if (prefs.contains("gps_lat") && prefs.contains("gps_lon")) {
            WeatherCity("gps", prefs.getString("gps_name", "目前定位") ?: "目前定位",
                GeoPoint(Double.fromBits(prefs.getLong("gps_lat",0)),Double.fromBits(prefs.getLong("gps_lon",0))))
        } else {
            val id=prefs.getString("city_id",null)
            SampleCities.all.find { it.id==id } ?: if (id!=null && prefs.contains("lat"))
                WeatherCity(id,prefs.getString("city_name","自訂地點") ?: "自訂地點",
                    GeoPoint(Double.fromBits(prefs.getLong("lat",0)),Double.fromBits(prefs.getLong("lon",0))))
            else SampleCities.all.first()
        }
    }
    private val normalizedStartCity = LocationLabels.city(startCity)
    private val mutableState = MutableStateFlow(WeatherUiState(city = normalizedStartCity, savedCities=SavedCityStore.all(context)))
    val uiState: StateFlow<WeatherUiState> = mutableState.asStateFlow()
    private var requestJob: Job? = null
    private var rainJob: Job? = null
    private var searchJob: Job? = null
    private var warningJob: Job? = null
    /** All GPS statuses are rendered both on the home screen and in the location sheet. */
    fun setLocationFeedback(phase: LocationPhase, text: String) {
        mutableState.update { it.copy(locationFeedback = LocationFeedback(phase, text)) }
    }
    fun clearLocationFeedback(phase: LocationPhase) {
        mutableState.update {
            if (it.locationFeedback.phase == phase) it.copy(locationFeedback=LocationFeedback()) else it
        }
    }
    fun useGpsCity(city: WeatherCity, fromRecentFix: Boolean = false) {
        setLocationFeedback(LocationPhase.WEATHER,
            if (fromRecentFix) "使用最近 10 分鐘的位置：${city.name}，正在更新天氣…"
            else "已找到 ${city.name}，正在更新當地天氣…")
        onIntent(WeatherIntent.SelectCity(city))
    }
    init {
        if (!prefs.contains("city_id")) {
            prefs.edit().putString("city_id",startCity.id).putString("city_name",startCity.name)
                .putLong("lat",startCity.coordinate.latitude.toBits())
                .putLong("lon",startCity.coordinate.longitude.toBits()).apply()
        }
        WidgetSnapshotStore.select(context,normalizedStartCity)
        WidgetSync.refreshCached(context)
        load(false); loadWarnings()
    }
    fun onIntent(intent: WeatherIntent) = when (intent) {
        is WeatherIntent.SelectCity -> {
            val c = LocationLabels.city(intent.city)
            RecentCityStore.record(context,c)
            val edit=prefs.edit()
            // Background alerts remain subscribed to the last actual GPS position.
            // Saved-city previews never silently replace the user's home location.
            if (c.id=="gps") {
                edit.putString("gps_name",c.name).putLong("gps_lat",c.coordinate.latitude.toBits())
                    .putLong("gps_lon",c.coordinate.longitude.toBits())
            }
            if (c.id=="gps" || !prefs.contains("gps_lat")) {
                edit.putString("city_id", c.id).putString("city_name", c.name)
                    .putLong("lat", c.coordinate.latitude.toBits()).putLong("lon", c.coordinate.longitude.toBits())
            }
            edit.apply()
            WidgetSnapshotStore.select(context,c)
            WidgetSync.refreshCached(context)
            mutableState.update { it.copy(city=c, weather=null, scene=null, error=null, officialHazards=emptyList(), cwaWarnings=emptyList(), searchResults= emptyList(),searchExecuted=false) }
            load(false)
            loadWarnings()
            CwaAlertWorker.checkNow(context)
        }
        WeatherIntent.Refresh -> load(true)
    }
    fun addSavedCity(city:WeatherCity) {
        mutableState.update{it.copy(savedCities=SavedCityStore.add(context,city))}
    }
    fun removeSavedCity(id:String) {
        mutableState.update{it.copy(savedCities=SavedCityStore.remove(context,id))}
    }
    private var searchGeneration=0
    /** Local results appear first; old network responses cannot replace a newer query. */
    fun search(query:String) {
        searchJob?.cancel();val generation=++searchGeneration
        val q=query.trim()
        if(q.isBlank()){mutableState.update{it.copy(searchResults=emptyList(),searching=false,searchExecuted=false,searchError=null)};return}
        searchJob=viewModelScope.launch {
            val saved=mutableState.value.savedCities
            val local=withContext(Dispatchers.Default){CitySearchRules.distinct(
                OfflineCitySearch.search(context,q)+(saved+RecentCityStore.read(context)).filter{CitySearchRules.score(q,it.name)>0})}
            mutableState.update{it.copy(searchResults=io.atmos.weather.location.rankSearchResults(q,local),searching=q.length>=2,searchExecuted=true,searchError=null)}
            if(q.length<2||CitySearchRules.coordinate(q)!=null){mutableState.update{it.copy(searching=false)};return@launch}
            var succeeded=false
            val remote=supervisorScope {
                val lang=io.atmos.weather.location.placeSearchLanguage()
                // Taiwan places keep their Chinese county names (warnings are matched on them), so in
                // another language the world query leaves Taiwan to the Chinese one.
                val requests=listOf(async {withTimeoutOrNull(6500){runCatching{AppContainer.geoApi.search(q,count=40,language=lang).results.orEmpty().mapNotNull{runCatching{it.asCity()}.getOrNull()}
                    .filter{lang=="zh"||!io.atmos.weather.location.LocationLabels.probablyTaiwan(it.coordinate)}}.getOrNull()}},
                    async {withTimeoutOrNull(6500){runCatching{AppContainer.geoApi.search(q.replace('臺','台'),count=30,countryCode="TW").results.orEmpty().mapNotNull{runCatching{it.asCity()}.getOrNull()}}.getOrNull()}},
                    // Landmarks, scenic spots and villages (OpenStreetMap) beyond city names.
                    async {withTimeoutOrNull(6500){runCatching{io.atmos.weather.location.PlaceSearch.search(AppContainer.httpClient,q,language=if(Regex("[\\u4e00-\\u9fff]").containsMatchIn(q))"zh" else lang)}.getOrNull()}})
                requests.flatMap {it.await()?.also{succeeded=true}.orEmpty()}
            }
            if(generation==searchGeneration)mutableState.update{it.copy(searching=false,
                searchResults=io.atmos.weather.location.rankSearchResults(q,CitySearchRules.distinct(local+remote)),searchError=if(!succeeded)"網路搜尋暫不可用，已保留本機地點" else null)}
        }
    }
    /** Milliseconds until the official warnings are to be read again while the app is looked at: every five minutes. */
    fun nextWarnings(now:Long=System.currentTimeMillis()):Long = (warnedAt+DataPace.OFFICIAL*DataPace.MINUTE-now).coerceIn(0L,DataPace.OFFICIAL*DataPace.MINUTE)
    private var warnedAt=0L
    fun refreshWarnings() {
        loadWarnings()
        CwaAlertWorker.checkNow(context)
    }
    private fun loadWarnings() {
        warningJob?.cancel();warnedAt=System.currentTimeMillis()
        val city = mutableState.value.city
        if (!liveWarnings) {
            mutableState.update { it.copy(cwaWarnings = emptyList(), officialHazards = emptyList(),
                officialHazardsStatus = "測試資料", cwaCheckStatus = "測試資料") }
            return
        }
        if (!io.atmos.weather.location.LocationLabels.probablyTaiwan(city.coordinate) &&
            !city.name.startsWith("台灣") && !city.name.startsWith("臺灣")) {
            mutableState.update { it.copy(cwaWarnings = emptyList(), officialHazards=emptyList(),
                officialHazardsStatus="非台灣定位", cwaCheckStatus = "非台灣定位，無本地中央氣象署特報") }
            return
        }
        warningJob = viewModelScope.launch {
            val official=CwaCountyHazardFeed.fetch(city.name,city.coordinate)
            val result=CwaWarningFeed.fetch(city.name,city.coordinate)
            if (mutableState.value.city.id == city.id && mutableState.value.city.coordinate == city.coordinate) {
                mutableState.update { it.copy(
                    officialHazards=official.hazards, officialHazardsStatus=official.detail,
                    cwaWarnings=result.warnings, cwaCheckStatus=result.detail) }
                // 即時通知 lists the same hazards with their start and end.
                if(official.checkSucceeded) io.atmos.weather.alerts.LiveNotices.hazards=official.hazards
                // The widgets show the same county warnings while they are in effect.
                if(official.checkSucceeded) io.atmos.weather.widgets.WidgetEvent.warnings(context,
                    official.hazards.map{h->Triple(h.title,h.startsAt,h.expiresAt)})
            }
        }
    }
    private fun reportFor(city: WeatherCity) = io.atmos.weather.report.WeatherReports.applicable(
        io.atmos.weather.report.WeatherReports.load(context), city.coordinate.latitude, city.coordinate.longitude, System.currentTimeMillis())

    private var reportExpiry: kotlinx.coroutines.Job? = null

    /**
     * 回報目前天氣: the sky changes at once on the home page, in the animation and on the widgets,
     * then the latest observation is fetched. After an hour the official data returns by itself.
     */
    fun reportWeather(kind: io.atmos.weather.report.WeatherReports.Kind, minutes: Int = 60) {
        val city = mutableState.value.city
        val r = io.atmos.weather.report.WeatherReports.Report(kind, System.currentTimeMillis(), city.coordinate.latitude, city.coordinate.longitude, minutes)
        io.atmos.weather.report.WeatherReports.save(context, r)
        mutableState.value.weather?.let { w ->
            val shown = io.atmos.weather.report.WeatherReports.apply(w, r)
            mutableState.update { it.copy(weather = shown, scene = sceneFor(shown), report = r) }
            if (WidgetSnapshotStore.publish(context, shown)) WidgetSync.updateVisible(context)
        }
        reportExpiry?.cancel()
        reportExpiry = viewModelScope.launch {
            kotlinx.coroutines.delay(r.lifetimeMs + 1_000L); load(false)
        }
        load(true)
    }

    /** Back to the official data for this place. */
    fun withdrawReport() {
        val city = mutableState.value.city
        io.atmos.weather.report.WeatherReports.clear(context, city.coordinate.latitude, city.coordinate.longitude)
        reportExpiry?.cancel()
        mutableState.update { it.copy(report = null) }
        load(true)
    }

    private var askedAt = 0L
    /** Milliseconds until the weather is to be asked for again while the app is looked at: at once after the app was away for longer than [minutes]. */
    fun nextLoad(minutes: Int, now: Long = System.currentTimeMillis()): Long = DataPace.pause(mutableState.value.weather?.fetchedAt?.toEpochMilli(), askedAt, now, minutes)
    /** The look every ten minutes. Nobody asked for it, so nothing on the page says that it is loading. */
    fun keepFresh() { load(true, quiet = true) }

    private fun load(force: Boolean, quiet: Boolean = false) {
        if (force) loadWarnings()
        requestJob?.cancel(); askedAt = System.currentTimeMillis()
        val city = mutableState.value.city
        requestJob = viewModelScope.launch {
            if (!quiet || mutableState.value.weather == null) mutableState.update { it.copy(loading = true, error = null) }
            val result = repository.load(city, force)
            if(mutableState.value.city.id!=city.id||mutableState.value.city.coordinate!=city.coordinate)return@launch
            when (result) {
                is WeatherLoadResult.Success -> {
                    val report = reportFor(city)
                    measured = result.value
                    // The rain seen a moment ago stays on the sky until it has been looked at again, so the sky does not stop raining for a second with every look.
                    val seen = rainSeen?.takeIf { (at, _) -> at == city.coordinate && System.currentTimeMillis() - rainSeenAt in 0..15 * DataPace.MINUTE }?.second
                    val shown = report?.let { io.atmos.weather.report.WeatherReports.apply(result.value, it) } ?: io.atmos.weather.comfort.RainNow.applyTo(result.value, seen)
                    mutableState.update {
                        it.copy(loading = false, weather = shown, scene = sceneFor(shown), report = report,
                            fromCache = result.fromCache, stale = result.stale, error = null)
                    }
                    if (city.id=="gps" && mutableState.value.locationFeedback.phase==LocationPhase.WEATHER) {
                        setLocationFeedback(LocationPhase.SUCCESS,"已定位至 ${city.name}，天氣更新完成")
                    }
                    if(mutableState.value.city.id == city.id) {
                        if(WidgetSnapshotStore.publish(context,shown))WidgetSync.updateVisible(context)
                    }
                    if (report == null) checkRainNow(city, result.value)
                }
                is WeatherLoadResult.Failure -> {
                    mutableState.update { it.copy(loading=false,error=result.cause) }
                    if (city.id=="gps" && mutableState.value.locationFeedback.phase==LocationPhase.WEATHER) {
                        setLocationFeedback(LocationPhase.ERROR,"定位成功，但天氣更新失敗：${result.cause}")
                    }
                }
            }
        }
    }
    /**
     * r120: it is raining now (by the nearest rain gauges, or the 15-minute forecast) while the sky
     * still says 陰: the sky, its animation and the widgets show the rain too, the same answer the
     * 即時降雨 card and the home page's rain line give. A report from the person still wins.
     */
    private fun checkRainNow(city: WeatherCity, base: WeatherSnapshot) {
        if (!liveRain) return
        rainJob?.cancel()
        rainJob = viewModelScope.launch {
            val outlook = try {
                withTimeoutOrNull(15_000L) {
                    io.atmos.weather.comfort.RainNow.outlook(city.coordinate.latitude, city.coordinate.longitude)
                }
            } catch (cancel: CancellationException) { throw cancel } catch (_: Exception) { null }
            val state = mutableState.value
            // Only onto the very snapshot it was checked for, and never over a report made since.
            if (outlook == null || state.city.id != city.id || measured !== base || state.report != null) return@launch
            rainSeen = city.coordinate to outlook; rainSeenAt = System.currentTimeMillis()
            // Both ways: it begins to rain on the sky, and it stops.
            val now = io.atmos.weather.comfort.RainNow.applyTo(base, outlook)
            if (now == state.weather) return@launch
            mutableState.update { it.copy(weather = now, scene = sceneFor(now)) }
            if (WidgetSnapshotStore.publish(context, now)) WidgetSync.updateVisible(context)
        }
    }
    /** What the last answer said, before the rain was looked at. */
    private var measured: WeatherSnapshot? = null
    private var rainSeen: Pair<GeoPoint, io.atmos.weather.comfort.RainSoon.Outlook>? = null
    private var rainSeenAt = 0L
    /** Whether rain was about at the last look. */
    fun rainAbout(): Boolean = io.atmos.weather.comfort.RainNow.about(rainSeen?.second)
    /** Looks at the rain alone, between two looks at the weather: every three minutes while rain is about (see rememberRainBeat). */
    fun checkRain() { val base = measured ?: return; if (mutableState.value.report == null) checkRainNow(mutableState.value.city, base) }

    class Factory(private val repository: WeatherDataRepository, private val context: Context,
                  private val liveWarnings: Boolean = true,
                  private val liveRain: Boolean = liveWarnings) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T: ViewModel> create(modelClass: Class<T>): T {
            require(modelClass.isAssignableFrom(WeatherViewModel::class.java))
            if (liveRain) { io.atmos.weather.comfort.RainNow.useGauges = true; io.atmos.weather.comfort.RainNow.attach(context) }
            return WeatherViewModel(repository, context.applicationContext, liveWarnings, liveRain) as T
        }
    }
}

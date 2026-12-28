package io.atmos.weather.data.repository

import io.atmos.weather.data.remote.WeatherProvider
import io.atmos.weather.domain.model.WeatherCity
import io.atmos.weather.domain.model.WeatherSnapshot
import io.atmos.weather.domain.repository.WeatherDataRepository
import io.atmos.weather.domain.repository.WeatherLoadResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Clock
import java.time.Duration

class DefaultWeatherDataRepository(
    private val providers: List<WeatherProvider>,
    private val clock: Clock = Clock.systemUTC(),
    private val ttl: Duration = Duration.ofMinutes(io.atmos.weather.data.DataPace.WEATHER.toLong()),
    private val diskCache: WeatherDiskCache? = null
) : WeatherDataRepository {
    init { require(providers.isNotEmpty()) }
    private val mutex = Mutex()
    private val memory = mutableMapOf<String, WeatherSnapshot>()
    override suspend fun load(city: WeatherCity, forceRefresh: Boolean): WeatherLoadResult {
        val displayCity=io.atmos.weather.location.LocationLabels.city(city)
        val cached = (mutex.withLock { memory["${city.id}@${city.coordinate.latitude},${city.coordinate.longitude}"] } ?: diskCache?.load(displayCity))?.copy(city=displayCity)
        // Good until new measurements come out; whoever asks before that gets the same answer.
        if (!forceRefresh && cached != null && io.atmos.weather.domain.model.WeatherDataQuality.cacheFresh(cached,clock.instant(),ttl) &&
            !io.atmos.weather.data.DataPace.newer(cached.fetchedAt.toEpochMilli(),clock.millis())) {
            return WeatherLoadResult.Success(cached, fromCache = true, stale = false)
        }
        var lastError: Throwable? = null
        for (provider in providers) {
            try {
                val loaded = provider.get(displayCity)
                // The forecast starts from what is observed now, so the page never says two things (see WeatherConsistency).
                val result = io.atmos.weather.domain.model.WeatherConsistency.align(loaded.copy(city=io.atmos.weather.location.LocationLabels.city(loaded.city)))
                check(io.atmos.weather.domain.model.WeatherDataQuality.current(result,clock.instant())) {"氣象資料時間或數值異常，暫不視為最新觀測"}
                mutex.withLock { memory["${city.id}@${city.coordinate.latitude},${city.coordinate.longitude}"] = result }
                diskCache?.save(result)
                return WeatherLoadResult.Success(result, fromCache = false, stale = false)
            } catch (cancel: CancellationException) { throw cancel }
            catch (error: Exception) { lastError = error }
        }
        return if (cached != null) WeatherLoadResult.Success(cached, fromCache = true, stale = true)
        else WeatherLoadResult.Failure(lastError?.localizedMessage ?: "目前無法取得氣象資料")
    }
}

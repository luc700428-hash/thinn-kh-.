package io.atmos.weather.location

import io.atmos.weather.core.PlaceNames
import io.atmos.weather.domain.model.GeoPoint

/** Presentation policy: always use「台灣」, never the spurious province suffix. The rules live in
 * :core ([PlaceNames]) so the iPhone app names places exactly the same way. */
object LocationLabels {
    init { PlaceNames.traditional = { io.atmos.weather.ui.HanVariants.traditional(it) } }
    fun isTaiwan(countryCode: String?, countryName: String?): Boolean = PlaceNames.isTaiwan(countryCode, countryName)
    fun clean(raw: String): String = PlaceNames.clean(raw)
    fun name(countryCode: String?, country: String?, region: String?, city: String?, point: GeoPoint? = null): String =
        PlaceNames.name(countryCode, country, region, city, point)
    /** Presentation only. Keep full county/district label in storage for weather alerts. */
    fun compact(raw: String): String = PlaceNames.compact(raw)
    /** Main location line: Taiwan + municipality/county + actual town/district. */
    fun display(raw: String): String = PlaceNames.display(raw)
    /** Microcity caption preserves county + district while omitting country-level repetition. */
    fun microcity(raw: String): String = PlaceNames.microcity(raw)
    fun countyFromPoint(point: GeoPoint): String? = PlaceNames.countyFromPoint(point)
    fun probablyTaiwan(point: GeoPoint): Boolean = PlaceNames.probablyTaiwan(point)
    fun fallback(point: GeoPoint): String = PlaceNames.fallback(point)
    fun isDiaoyutai(p: GeoPoint) = PlaceNames.isDiaoyutai(p)
    fun city(c: io.atmos.weather.domain.model.WeatherCity) = c.copy(name = if (isDiaoyutai(c.coordinate)) "台灣 · 釣魚台" else clean(c.name))
}

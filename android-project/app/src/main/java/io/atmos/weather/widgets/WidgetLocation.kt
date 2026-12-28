package io.atmos.weather.widgets

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.CancellationSignal
import io.atmos.weather.domain.model.GeoPoint
import io.atmos.weather.domain.model.WeatherCity
import io.atmos.weather.location.LocationLabels
import io.atmos.weather.location.ReverseGeocoder
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/**
 * When the widgets follow 目前位置, each background refresh (every 更新頻率 minutes, at least the
 * 15 minutes Android allows in the background) finds where the phone is now before it fetches the
 * weather, so the place and the weather move with you even while the app stays closed.
 * Needs 位置「一律允許」; without it the last place the app saw is kept.
 */
internal object WidgetLocation {
    /** Moves shorter than this keep the place (and its name) as it is. */
    const val MOVE_METERS = 300f

    fun canFollow(ctx: Context): Boolean {
        fun has(p: String) = ctx.checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED
        return (has(Manifest.permission.ACCESS_FINE_LOCATION) || has(Manifest.permission.ACCESS_COARSE_LOCATION)) &&
            has(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
    }

    fun moved(from: GeoPoint, to: GeoPoint): Boolean {
        val out = FloatArray(1)
        Location.distanceBetween(from.latitude, from.longitude, to.latitude, to.longitude, out)
        return out[0] >= MOVE_METERS
    }

    /** Updates the widget's place if the phone has moved; returns true when it changed. */
    suspend fun refresh(ctx: Context): Boolean {
        val target = WidgetSnapshotStore.target(ctx)
        if (target.city.id != "gps" || !canFollow(ctx)) return false
        val manager = ctx.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return false
        if (!manager.isLocationEnabled) return false
        // Asking the phone where it is costs far more than asking for the weather there: a place up to half an hour old will do.
        val minutes = WidgetSync.minutes(ctx).coerceAtLeast(30)
        val fix = recent(manager, minutes * 60_000L) ?: fresh(manager) ?: return false
        val point = GeoPoint(fix.latitude, fix.longitude)
        if (!moved(target.city.coordinate, point)) return false
        val label = withTimeoutOrNull(8_000L) { ReverseGeocoder.resolve(ctx, point) } ?: LocationLabels.fallback(point)
        val city = WeatherCity("gps", label, point)
        // The app opens on the same place the widgets show.
        val prefs = ctx.getSharedPreferences("atmos_settings", Context.MODE_PRIVATE)
        val edit = prefs.edit().putString("gps_name", label).putLong("gps_lat", point.latitude.toBits()).putLong("gps_lon", point.longitude.toBits())
        if (prefs.getString("city_id", "gps") == "gps")
            edit.putString("city_id", "gps").putString("city_name", label).putLong("lat", point.latitude.toBits()).putLong("lon", point.longitude.toBits())
        edit.apply()
        WidgetSnapshotStore.select(ctx, city)
        return true
    }

    /** The same for the rain notices, whatever place the widgets show: where the phone is now, if one may know. */
    suspend fun follow(ctx: Context) { if (!canFollow(ctx)) return; val prefs = ctx.getSharedPreferences("atmos_settings", Context.MODE_PRIVATE); if (!prefs.contains("gps_lat")) return
        val manager = ctx.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return; if (!manager.isLocationEnabled) return
        val fix = recent(manager, 20 * 60_000L) ?: fresh(manager) ?: return; val was = GeoPoint(Double.fromBits(prefs.getLong("gps_lat", 0L)), Double.fromBits(prefs.getLong("gps_lon", 0L))); val point = GeoPoint(fix.latitude, fix.longitude)
        if (!moved(was, point)) return; val label = withTimeoutOrNull(8_000L) { ReverseGeocoder.resolve(ctx, point) } ?: LocationLabels.fallback(point)
        val edit = prefs.edit().putString("gps_name", label).putLong("gps_lat", point.latitude.toBits()).putLong("gps_lon", point.longitude.toBits())
        if (prefs.getString("city_id", "gps") == "gps") edit.putString("city_id", "gps").putString("city_name", label).putLong("lat", point.latitude.toBits()).putLong("lon", point.longitude.toBits())
        edit.apply() }

    private fun recent(manager: LocationManager, maxAge: Long): Location? = try {
        manager.getProviders(true).mapNotNull { runCatching { manager.getLastKnownLocation(it) }.getOrNull() }
            .filter { System.currentTimeMillis() - it.time in 0..maxAge }.maxByOrNull { it.time }
    } catch (_: SecurityException) { null }

    private suspend fun fresh(manager: LocationManager): Location? {
        val providers = listOf(LocationManager.FUSED_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER)
            .filter { runCatching { manager.isProviderEnabled(it) }.getOrDefault(false) }
        for (provider in providers) {
            val fix = withTimeoutOrNull(10_000L) {
                suspendCancellableCoroutine<Location?> { c ->
                    val cancel = CancellationSignal()
                    c.invokeOnCancellation { cancel.cancel() }
                    try { manager.getCurrentLocation(provider, cancel, Runnable::run) { if (c.isActive) c.resume(it) } }
                    catch (_: SecurityException) { if (c.isActive) c.resume(null) }
                    catch (_: IllegalArgumentException) { if (c.isActive) c.resume(null) }
                }
            }
            if (fix != null) return fix
        }
        return null
    }
}

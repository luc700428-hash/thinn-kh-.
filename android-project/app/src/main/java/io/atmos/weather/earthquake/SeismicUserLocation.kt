package io.atmos.weather.earthquake

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Build
import androidx.core.content.ContextCompat

/** GPS-first, manual location is an explicit user choice. No automatic city fallback. */
data class SeismicPlace(val name:String, val lat:Double, val lon:Double, val source:String, val ageMs:Long=0L)
object SeismicUserLocation {
    private const val PREFS="thinn_seismic_v15"
    private val counties=listOf(
        Triple("臺北市",25.04,121.54),Triple("新北市",25.01,121.46),Triple("基隆市",25.13,121.74),
        Triple("桃園市",24.99,121.31),Triple("新竹市",24.81,120.97),Triple("新竹縣",24.84,121.02),
        Triple("苗栗縣",24.56,120.82),Triple("臺中市",24.15,120.67),Triple("彰化縣",24.07,120.54),
        Triple("南投縣",23.91,120.68),Triple("雲林縣",23.71,120.54),Triple("嘉義市",23.48,120.45),
        Triple("嘉義縣",23.46,120.29),Triple("臺南市",22.99,120.21),Triple("高雄市",22.63,120.31),
        Triple("屏東縣",22.68,120.49),Triple("宜蘭縣",24.75,121.75),Triple("花蓮縣",23.99,121.60),
        Triple("臺東縣",22.76,121.14),Triple("澎湖縣",23.57,119.56),Triple("金門縣",24.45,118.37),
        Triple("連江縣",26.16,119.95))
    fun options():List<String> = listOf("跟隨手機定位")+counties.map { it.first }
    fun chosen(ctx:Context):String = ctx.getSharedPreferences(PREFS,Context.MODE_PRIVATE).getString("seismic_location_override", "") ?: ""
    fun choose(ctx:Context,city:String?) {
        val name=city?.takeIf { proposed -> counties.any { it.first==proposed } } ?: ""
        ctx.getSharedPreferences(PREFS,Context.MODE_PRIVATE).edit().putString("seismic_location_override",name).apply()
    }
    private fun locationPermission(ctx:Context):Boolean = listOf(Manifest.permission.ACCESS_COARSE_LOCATION,Manifest.permission.ACCESS_FINE_LOCATION).any {
        ContextCompat.checkSelfPermission(ctx,it)==PackageManager.PERMISSION_GRANTED
    }
    @Suppress("MissingPermission")
    fun current(ctx:Context):SeismicPlace? {
        val manual=chosen(ctx)
        counties.find { it.first==manual }?.let { return SeismicPlace(it.first,it.second,it.third,"使用者自選地區（地標中心示意）") }
        if(!locationPermission(ctx)) return null
        val manager=ctx.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val available=runCatching { manager.getProviders(true) }.getOrDefault(emptyList())
        val now=System.currentTimeMillis()
        val loc=available.mapNotNull { runCatching { manager.getLastKnownLocation(it) }.getOrNull() }
            .filter { now-it.time in 0..KEPT_MS && it.latitude in 18.0..28.0 && it.longitude in 115.0..124.0 }
            .maxByOrNull { it.time }?.let { Fix(it.latitude,it.longitude,it.time) }
        val fix=listOfNotNull(loc,kept(ctx)).filter { now-it.at in 0..KEPT_MS }.maxByOrNull { it.at } ?: return null
        if(loc!=null)keep(ctx,loc)
        val county=counties.minByOrNull { SeismicWavePhysics.epicentralKm(fix.lat,fix.lon,it.second,it.third) }
        return SeismicPlace(county?.first?.plus("附近") ?: "使用者所在地",fix.lat,fix.lon,"手機定位（縣市名稱依鄰近中心推估）",now-fix.at)
    }

    /**
     * Until 2026-12-30 a position older than a quarter of an hour counted for nothing: a phone that had lain still all
     * night had no place, and a real warning would have shown a dash instead of the seconds. One's own last position is
     * used for up to a week, and every page says how old it is. Whether a warning is let through at all is another
     * matter: only a [fresh] position may keep one quiet.
     */
    const val FRESH_MS=900_000L
    const val KEPT_MS=7*24*3_600_000L
    fun fresh(ctx:Context):SeismicPlace? = current(ctx)?.takeIf { it.ageMs<=FRESH_MS }
    /** "依你 8 小時前的位置", or null while the position is a new one. */
    fun age(place:SeismicPlace?):String? { val m=(place?.ageMs?:0L)/60_000; return when {m*60_000<=FRESH_MS->null;m<90->io.atmos.weather.widgets.game.say("依你 {m} 分鐘前的位置","m" to m);m<48*60->io.atmos.weather.widgets.game.say("依你 {h} 小時前的位置","h" to (m+30)/60)
        else->io.atmos.weather.widgets.game.say("依你 {d} 天前的位置","d" to m/1440)} }

    private class Fix(val lat:Double,val lon:Double,val at:Long)
    private fun kept(ctx:Context):Fix? { val p=ctx.getSharedPreferences(PREFS,Context.MODE_PRIVATE); if(!p.contains("last_fix_at"))return null
        return Fix(Double.fromBits(p.getLong("last_fix_lat",0)),Double.fromBits(p.getLong("last_fix_lon",0)),p.getLong("last_fix_at",0)).takeIf { it.lat in 18.0..28.0 && it.lon in 115.0..124.0 } }
    private fun keep(ctx:Context,f:Fix) { val p=ctx.getSharedPreferences(PREFS,Context.MODE_PRIVATE); if(f.at-p.getLong("last_fix_at",0L)<60_000L)return
        p.edit().putLong("last_fix_lat",f.lat.toBits()).putLong("last_fix_lon",f.lon.toBits()).putLong("last_fix_at",f.at).apply() }

    /** Asks the phone where it is right now; the answer is found by [current] a moment later. */
    @Suppress("MissingPermission")
    fun ask(ctx:Context) { if(chosen(ctx).isNotEmpty()||!locationPermission(ctx))return
        val manager=ctx.getSystemService(Context.LOCATION_SERVICE) as? LocationManager?:return
        for(provider in listOf(LocationManager.NETWORK_PROVIDER,LocationManager.FUSED_PROVIDER,LocationManager.GPS_PROVIDER))runCatching {
            if(manager.isProviderEnabled(provider))manager.getCurrentLocation(provider,null,ctx.mainExecutor) { l -> if(l!=null&&l.latitude in 18.0..28.0&&l.longitude in 115.0..124.0)keep(ctx,Fix(l.latitude,l.longitude,l.time)) }
        } }
}

package io.atmos.weather.earthquake

/** The simulated incident is constructed locally and must never go to notification,
 * FCM, persistence, live feeds, report lists, analytics, or upstream providers.
 */
object SeismicSimulation {
    const val ID="TRAINING_LOCAL_ONLY"
    fun scenario(nowMs:Long,strong:Boolean=false):EewIncident = EewIncident(
        id=if(strong) ChiChi921.ID else ID, serial=1,
        source=if(strong) "中央氣象署 921 歷史資料 · 本機情境演練" else "thinn-khì 本機防災演練",
        issuedAtMs=nowMs, epicenter=if(strong) "南投縣集集鎮 · 日月潭地震站西偏南 10 公里" else "花蓮縣近海（模擬）", magnitude=if(strong) 7.3 else 6.2,
        depthKm=if(strong) 8.0 else 18.0, latitude=if(strong) 23.85 else 23.9, longitude=if(strong) 120.82 else 121.72, cancelled=false,
        test=true, urgent=false, originAtMs=nowMs-2000L,
        // A historical-source scenario runs on a fresh, local-only simulation clock.
        // Recorded maxima remain historical observations, not modern EEW predictions.
        // Official CWA scale is 0–7 (5/6 have weak/strong), NOT intensity 8.
        localIntensityByCounty=if(strong) ChiChi921.historicalCountyMaxima else expected(6.2,18.0,23.9,121.72)
    )

    /** Where a custom drill can be centred: real seismic zones around Taiwan. */
    enum class Place(val label:String,val lat:Double,val lon:Double,val depthKm:Double) {
        HUALIEN("花蓮外海",23.90,121.72,18.0), YILAN("宜蘭外海",24.62,122.00,20.0),
        TAIPEI("臺北",25.05,121.55,10.0), TAICHUNG("臺中",24.20,120.75,10.0),
        CHIAYI("嘉義",23.45,120.55,12.0), TAINAN("臺南",23.05,120.30,12.0),
        TAITUNG("臺東",22.90,121.25,15.0), PINGTUNG("屏東外海",22.20,120.40,25.0),
    }

    /** A drill the person sets up: any of [Place] and a magnitude; county intensities are estimated locally. */
    fun custom(nowMs:Long,place:Place,magnitude:Double):EewIncident {
        val m=magnitude.coerceIn(4.0,8.0)
        return EewIncident(id=ID,serial=1,source="thinn-khì 本機防災演練",issuedAtMs=nowMs,
            epicenter="${place.label}（模擬）",magnitude=m,depthKm=place.depthKm,latitude=place.lat,longitude=place.lon,
            cancelled=false,test=true,urgent=false,originAtMs=nowMs-2000L,
            localIntensityByCounty=expected(m,place.depthKm,place.lat,place.lon))
    }

    /** What a real earthquake of this size would do, county by county: the same calculation as in a real warning. */
    private fun expected(m:Double,depthKm:Double,lat:Double,lon:Double):Map<String,String> {
        val told=ShakingModel.Quake.of(m,depthKm,lat,lon)?.let(ShakingModel::counties).orEmpty()
        return SeismicCountyEstimate.towns.keys.associateWith{told[it]?.let(ShakingModel::grade)?:"0"}
    }
}

package io.atmos.weather.earthquake

/** The simulated incident is constructed locally and must never go to notification,
 * FCM, persistence, live feeds, report lists, analytics, or upstream providers.
 */
object SeismicSimulation {
    fun scenario(nowMs:Long,strong:Boolean=false):EewIncident = EewIncident(
        id=if(strong) ChiChi921.ID else "TRAINING_LOCAL_ONLY", serial=1,
        source=if(strong) "中央氣象署 921 歷史資料 · 本機情境演練" else "thinn-khì 本機防災演練",
        issuedAtMs=nowMs, epicenter=if(strong) "南投縣集集鎮 · 日月潭地震站西偏南 10 公里" else "花蓮縣近海（模擬）", magnitude=if(strong) 7.3 else 6.2,
        depthKm=if(strong) 8.0 else 18.0, latitude=if(strong) 23.85 else 23.9, longitude=if(strong) 120.82 else 121.72, cancelled=false,
        test=true, urgent=false, originAtMs=nowMs-2000L,
        // A historical-source scenario runs on a fresh, local-only simulation clock.
        // Recorded maxima remain historical observations, not modern EEW predictions.
        // Official CWA scale is 0–7 (5/6 have weak/strong), NOT intensity 8.
        localIntensityByCounty=if(strong) ChiChi921.historicalCountyMaxima else mapOf(
            "花蓮縣" to "4", "宜蘭縣" to "3", "臺東縣" to "3", "南投縣" to "2",
            "臺中市" to "2", "臺北市" to "2", "新北市" to "2", "桃園市" to "1",
            "基隆市" to "1", "新竹縣" to "1", "新竹市" to "1", "苗栗縣" to "1",
            "彰化縣" to "1", "雲林縣" to "1", "嘉義縣" to "1", "嘉義市" to "1",
            "臺南市" to "1", "高雄市" to "1", "屏東縣" to "1",
            "澎湖縣" to "0", "金門縣" to "0", "連江縣" to "0")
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
        // Peak ground acceleration at each county's nearest town, read on CWA's 2020 intensity scale.
        val counties=SeismicCountyEstimate.towns.mapValues{(_,pts)->
            val km=pts.minOf{(la,lo)->TaiwanEewScope.haversineKm(place.lat,place.lon,la,lo)}
            val r=kotlin.math.hypot(km,place.depthKm).coerceAtLeast(10.0)
            val pga=1.657*kotlin.math.exp(1.533*m)*Math.pow(r,-1.607)
            when{pga<.8->"0";pga<2.5->"1";pga<8->"2";pga<25->"3";pga<80->"4";pga<140->"5弱";pga<250->"5強";pga<440->"6弱";pga<800->"6強";else->"7"}
        }
        return EewIncident(id="TRAINING_LOCAL_ONLY",serial=1,source="thinn-khì 本機防災演練",issuedAtMs=nowMs,
            epicenter="${place.label}（模擬）",magnitude=m,depthKm=place.depthKm,latitude=place.lat,longitude=place.lon,
            cancelled=false,test=true,urgent=false,originAtMs=nowMs-2000L,
            localIntensityByCounty=SeismicCountyEstimate.towns.keys.associateWith{counties[it]?:"0"})
    }
}

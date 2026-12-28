package io.atmos.weather.data.remote

import com.google.gson.annotations.SerializedName
import retrofit2.http.GET
import retrofit2.http.Query

/** Air-quality model estimates, not Taiwan EPA station measurements. */
interface OpenMeteoAirQualityApi {
    @GET("v1/air-quality")
    suspend fun currentAir(
        @Query("latitude") latitude: Double,
        @Query("longitude") longitude: Double,
        @Query("current") current: String = "us_aqi,pm2_5,pm10,sulphur_dioxide,nitrogen_dioxide,ozone,carbon_monoxide,aerosol_optical_depth,dust",
        @Query("timezone") timezone: String = "auto"
    ): AirQualityResponse
}
/** The air here now. The model gives a value for every hour, so it is asked for once an hour. */
internal suspend fun OpenMeteoAirQualityApi.now(at: io.atmos.weather.domain.model.GeoPoint, kept: KeptAnswers?, now: Long): AirQualityCurrent? {
    if (kept == null) return currentAir(at.latitude, at.longitude).current
    val text = kept.text("air %.2f %.2f".format(java.util.Locale.US, at.latitude, at.longitude), 3_600_000L, now) { requireNotNull(currentAir(at.latitude, at.longitude).current) { "Missing air quality" }.write() }
    return readAir(text)
}
internal fun AirQualityCurrent.write(): String = org.json.JSONArray(listOf(usAqi, pm25, pm10, sulfurDioxide, nitrogenDioxide, ozone, carbonMonoxide, aerosolOpticalDepth, dust).map { v -> v?.toDouble()?.takeIf { it.isFinite() } ?: org.json.JSONObject.NULL }).toString()
internal fun readAir(text: String): AirQualityCurrent? = runCatching {
    val a = org.json.JSONArray(text); fun v(i: Int) = a.optDouble(i, Double.NaN).takeIf { it.isFinite() }
    AirQualityCurrent(v(0)?.toInt(), v(1), v(2), v(3), v(4), v(5), v(6), v(7), v(8))
}.getOrNull()
data class AirQualityResponse(val current: AirQualityCurrent?)
data class AirQualityCurrent(
    @SerializedName("us_aqi") val usAqi: Int?,
    @SerializedName("pm2_5") val pm25: Double?,
    @SerializedName("pm10") val pm10: Double?,
    @SerializedName("sulphur_dioxide") val sulfurDioxide: Double?,
    @SerializedName("nitrogen_dioxide") val nitrogenDioxide: Double?,
    @SerializedName("ozone") val ozone: Double?,
    @SerializedName("carbon_monoxide") val carbonMonoxide: Double?,
    @SerializedName("aerosol_optical_depth") val aerosolOpticalDepth: Double?,
    @SerializedName("dust") val dust: Double?
)

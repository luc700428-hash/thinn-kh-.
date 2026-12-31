package io.atmos.weather.earthquake
import android.content.Context
/** The key a person types in is kept by the device's own keychain, as Android's keystore keeps it there. */
object EarthquakeSecurity {
    fun save(context: Context, key: String) = android.compat.Host.secret("cwa_key", key.trim())
    fun load(context: Context): String? = android.compat.Host.secret("cwa_key")
    fun enabled(context: Context): Boolean = !load(context).isNullOrBlank()
}

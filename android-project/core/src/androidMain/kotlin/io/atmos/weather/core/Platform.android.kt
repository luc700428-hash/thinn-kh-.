package io.atmos.weather.core

import android.annotation.SuppressLint
import android.content.Context
import android.content.SharedPreferences
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/** The application, set once at start (ThinnApplication, or I18n.init in tests). */
object AndroidApp {
    @SuppressLint("StaticFieldLeak") @Volatile private var app: Context? = null
    val context: Context get() = app ?: error("AndroidApp.init(context) was not called")
    val ready: Boolean get() = app != null
    fun init(context: Context) { app = context.applicationContext ?: context }
}

actual class Prefs actual constructor(private val name: String) {
    private val prefs: SharedPreferences get() = AndroidApp.context.getSharedPreferences(name, Context.MODE_PRIVATE)
    actual fun getString(key: String, default: String?): String? = prefs.getString(key, default)
    actual fun getInt(key: String, default: Int): Int = prefs.getInt(key, default)
    actual fun getLong(key: String, default: Long): Long = prefs.getLong(key, default)
    actual fun getFloat(key: String, default: Float): Float = prefs.getFloat(key, default)
    actual fun getBoolean(key: String, default: Boolean): Boolean = prefs.getBoolean(key, default)
    actual fun contains(key: String): Boolean = prefs.contains(key)
    actual fun edit(change: PrefsEditor.() -> Unit) {
        val e = prefs.edit()
        object : PrefsEditor {
            override fun putString(key: String, value: String?) { e.putString(key, value) }
            override fun putInt(key: String, value: Int) { e.putInt(key, value) }
            override fun putLong(key: String, value: Long) { e.putLong(key, value) }
            override fun putFloat(key: String, value: Float) { e.putFloat(key, value) }
            override fun putBoolean(key: String, value: Boolean) { e.putBoolean(key, value) }
            override fun remove(key: String) { e.remove(key) }
        }.change()
        e.apply()
    }
}

actual object Bundled {
    actual fun text(path: String): String? =
        runCatching { AndroidApp.context.assets.open(path).bufferedReader(Charsets.UTF_8).use { it.readText() } }.getOrNull()
}

actual object Phone {
    actual fun languageTag(): String = Locale.getDefault().toLanguageTag()
    actual fun region(): String? = Locale.getDefault().country.takeIf { it.isNotEmpty() }
}

actual class SharedCache actual constructor() {
    private val map = ConcurrentHashMap<String, String>()
    actual operator fun get(key: String): String? = map[key]
    actual operator fun set(key: String, value: String) { map[key] = value }
    actual fun clear() = map.clear()
    actual val size: Int get() = map.size
}

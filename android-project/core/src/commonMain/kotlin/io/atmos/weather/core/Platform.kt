package io.atmos.weather.core

/**
 * A named settings file. On Android it is the SharedPreferences file of the same name, so every
 * setting saved before the code moved here reads back unchanged; on iPhone it is a UserDefaults suite.
 */
expect class Prefs(name: String) {
    fun getString(key: String, default: String?): String?
    fun getInt(key: String, default: Int): Int
    fun getLong(key: String, default: Long): Long
    fun getFloat(key: String, default: Float): Float
    fun getBoolean(key: String, default: Boolean): Boolean
    fun contains(key: String): Boolean
    /** Changes are saved in the background (like SharedPreferences.apply). */
    fun edit(change: PrefsEditor.() -> Unit)
}

interface PrefsEditor {
    fun putString(key: String, value: String?)
    fun putInt(key: String, value: Int)
    fun putLong(key: String, value: Long)
    fun putFloat(key: String, value: Float)
    fun putBoolean(key: String, value: Boolean)
    fun remove(key: String)
}

/** Files shipped inside the app (Android assets; on iPhone, the same files in the app bundle). */
expect object Bundled {
    /** The file's text, or null when it is not in the app. */
    fun text(path: String): String?
}

/** What the phone says about its user. */
expect object Phone {
    /** The phone's language as a BCP-47 tag (zh-Hant-TW, en-US, in-ID…). */
    fun languageTag(): String
    /** The phone's region (TW, US…). */
    fun region(): String?
}

/** A string cache that several threads may use at once (translations are read by widgets and workers too). */
expect class SharedCache() {
    operator fun get(key: String): String?
    operator fun set(key: String, value: String)
    fun clear()
    val size: Int
}

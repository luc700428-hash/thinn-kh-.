package io.atmos.weather.core

import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSBundle
import platform.Foundation.NSLocale
import platform.Foundation.NSRecursiveLock
import platform.Foundation.NSString
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.NSUserDefaults
import platform.Foundation.countryCode
import platform.Foundation.currentLocale
import platform.Foundation.preferredLanguages
import platform.Foundation.stringWithContentsOfFile

actual class Prefs actual constructor(private val name: String) {
    // Each settings file is its own UserDefaults suite, named like the Android file.
    private val d: NSUserDefaults get() = NSUserDefaults(suiteName = "io.atmos.weather.$name")
    actual fun getString(key: String, default: String?): String? = d.stringForKey(key) ?: default
    actual fun getInt(key: String, default: Int): Int = if (contains(key)) d.integerForKey(key).toInt() else default
    actual fun getLong(key: String, default: Long): Long = if (contains(key)) d.integerForKey(key) else default
    actual fun getFloat(key: String, default: Float): Float = if (contains(key)) d.floatForKey(key) else default
    actual fun getBoolean(key: String, default: Boolean): Boolean = if (contains(key)) d.boolForKey(key) else default
    actual fun contains(key: String): Boolean = d.objectForKey(key) != null
    actual fun edit(change: PrefsEditor.() -> Unit) {
        val d = d
        object : PrefsEditor {
            override fun putString(key: String, value: String?) { if (value == null) d.removeObjectForKey(key) else d.setObject(value, key) }
            override fun putInt(key: String, value: Int) { d.setInteger(value.toLong(), key) }
            override fun putLong(key: String, value: Long) { d.setInteger(value, key) }
            override fun putFloat(key: String, value: Float) { d.setFloat(value, key) }
            override fun putBoolean(key: String, value: Boolean) { d.setBool(value, key) }
            override fun remove(key: String) { d.removeObjectForKey(key) }
        }.change()
    }
}

actual object Bundled {
    @OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
    actual fun text(path: String): String? {
        // The Android assets are copied into the app bundle as the same folders (see ios-app/project.yml).
        val file = NSBundle.mainBundle.resourcePath?.let { "$it/$path" } ?: return null
        return NSString.stringWithContentsOfFile(file, NSUTF8StringEncoding, null)
    }
}

actual object Phone {
    actual fun languageTag(): String = (NSLocale.preferredLanguages.firstOrNull() as? String) ?: "zh-Hant-TW"
    actual fun region(): String? = NSLocale.currentLocale.countryCode
}

actual class SharedCache actual constructor() {
    private val lock = NSRecursiveLock()
    private val map = HashMap<String, String>()
    private inline fun <T> locked(block: () -> T): T { lock.lock(); try { return block() } finally { lock.unlock() } }
    actual operator fun get(key: String): String? = locked { map[key] }
    actual operator fun set(key: String, value: String) { locked { map[key] = value } }
    actual fun clear() { locked { map.clear() } }
    actual val size: Int get() = locked { map.size }
}

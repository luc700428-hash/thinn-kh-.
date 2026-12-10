package io.atmos.weather

import android.content.ComponentCallbacks2
import android.util.LruCache

/**
 * Gives memory back when Android asks. Picture caches (radar, satellite, map tiles, widget art)
 * kept up to ~120 MB of bitmaps after the screen that used them was gone; Google Play now measures
 * an app's memory and bitmap use against fixed limits. When the app's screens are hidden every
 * cache is emptied (they refill from disk in a moment); under pressure while visible, they halve.
 */
object MemoryRelief {
    private val caches = java.util.concurrent.CopyOnWriteArrayList<LruCache<*, *>>()

    /** Registers [cache] and returns it, so a declaration can wrap itself. */
    fun <K : Any, V : Any> track(cache: LruCache<K, V>): LruCache<K, V> = cache.also { caches += it }

    /** Picture-cache budget: [preferred] bytes, but at most an eighth of this app's heap allowance. */
    fun budget(preferred: Int): Int {
        val heap = Runtime.getRuntime().maxMemory().coerceAtLeast(64L * 1024 * 1024)
        return minOf(preferred.toLong(), heap / 8).toInt().coerceAtLeast(4 * 1024 * 1024)
    }

    fun onTrim(level: Int) {
        @Suppress("DEPRECATION")
        val all = level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN || level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL
        caches.forEach { c -> synchronized(c) { if (all) c.evictAll() else c.trimToSize(c.maxSize() / 2) } }
    }
}

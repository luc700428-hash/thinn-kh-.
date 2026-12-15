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

    /**
     * How much memory this phone can spare, judged once at start from its RAM, the heap Android gives
     * the app and whether it is a low-RAM device. Caches, widget picture sharpness and how soon things
     * are let go all follow it, so a roomy phone keeps more ready and a modest one stays light.
     */
    enum class Tier(val label: String, val cacheFactor: Float, val heapShare: Int, val pictureSide: Float) {
        LIGHT("精簡", .5f, 12, 820f), STANDARD("標準", 1f, 8, 1100f), ROOMY("高效能", 1.6f, 6, 1400f)
    }

    @Volatile var tier: Tier = Tier.STANDARD
        private set
    @Volatile var totalRamGb: Double = 0.0
        private set

    fun tierFor(totalRam: Long, memoryClassMb: Int, lowRam: Boolean): Tier = when {
        lowRam || totalRam < 3L * 1024 * 1024 * 1024 || memoryClassMb < 128 -> Tier.LIGHT
        totalRam >= 7L * 1024 * 1024 * 1024 && memoryClassMb >= 256 -> Tier.ROOMY
        else -> Tier.STANDARD
    }

    fun init(ctx: android.content.Context) {
        runCatching {
            val am = ctx.getSystemService(android.content.Context.ACTIVITY_SERVICE) as android.app.ActivityManager
            val info = android.app.ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
            totalRamGb = info.totalMem / 1024.0 / 1024 / 1024
            tier = tierFor(info.totalMem, am.memoryClass, am.isLowRamDevice)
        }
    }

    /** Registers [cache] and returns it, so a declaration can wrap itself. */
    fun <K : Any, V : Any> track(cache: LruCache<K, V>): LruCache<K, V> = cache.also { caches += it }

    /** Picture-cache budget: [preferred] bytes, but at most an eighth of this app's heap allowance. */
    fun budget(preferred: Int): Int {
        val heap = Runtime.getRuntime().maxMemory().coerceAtLeast(64L * 1024 * 1024)
        val t = tier
        return minOf((preferred * t.cacheFactor).toLong(), heap / t.heapShare).toInt().coerceAtLeast(4 * 1024 * 1024)
    }

    fun onTrim(level: Int) {
        @Suppress("DEPRECATION")
        val all = level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN || level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL
        caches.forEach { c -> synchronized(c) { if (all) c.evictAll() else c.trimToSize(c.maxSize() / 2) } }
        // Widget pictures already handed to the launcher are only kept to skip a redraw: let them go.
        // How early depends on the phone: a light one lets go as soon as the app is hidden.
        if (releasesPictures(level, tier)) io.atmos.weather.widgets.WidgetPictures.clear()
    }

    @Suppress("DEPRECATION")
    fun releasesPictures(level: Int, t: Tier): Boolean = when (t) {
        Tier.LIGHT -> level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN || level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW
        Tier.STANDARD -> level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND || level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW
        Tier.ROOMY -> level >= ComponentCallbacks2.TRIM_MEMORY_MODERATE || level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL
    }
}

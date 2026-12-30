package io.atmos.weather.widgets

import android.appwidget.AppWidgetManager
import android.content.Context
import android.os.Bundle
import android.util.SizeF
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sqrt

/**
 * The room a widget really gets on the home screen.
 *
 * A launcher says how large a widget will be upright and lying down, and then takes the view that
 * fits: the nearest one that is not larger than the place, and where none fits simply the smallest.
 * On a Pixel 8 Pro (2026-12-30) the place was a few dp smaller than announced, so the upright card
 * did not "fit", the lying one was the smaller of the two, and an 830 × 126 picture was pressed into
 * 432 × 252: narrow letters, an egg for a dot, a thin Taiwan.
 *
 * So every announced size is offered in several steps, a little larger and ever smaller. A step shows
 * the same picture and the same live views, all of them larger or smaller by one factor, in the middle
 * of the card; the card's own background fills whatever is left. Nothing is ever pressed out of shape,
 * whatever the launcher measures, and no step costs another picture.
 */
internal object WidgetRoom {
    /** [base]: the size the card is painted for. [scale]: how much larger or smaller it is shown. */
    data class Room(val base: DpSize, val scale: Float)

    /** RemoteViews takes at most 16 sizes. */
    const val MOST = 16
    private val rooms = ConcurrentHashMap<DpSize, Room>()

    /** What to paint for [size], and how large to show it. */
    fun of(size: DpSize): Room = rooms[size] ?: Room(size, 1f)

    /** The steps for each of [n] announced sizes: finest just below the announced size, where launchers differ most. */
    fun steps(n: Int): FloatArray = when {
        n <= 1 -> floatArrayOf(1.4f, 1.22f, 1.08f, 1f, .97f, .94f, .9f, .85f, .78f, .68f, .5f)
        n == 2 -> floatArrayOf(1.25f, 1.08f, 1f, .965f, .92f, .85f, .72f, .5f)
        n == 3 -> floatArrayOf(1f, .96f, .9f, .78f, .55f)
        else -> floatArrayOf(1f, .95f, .82f, .58f)
    }

    /** The sizes the launcher announced, those that fit the screen as it is held now first; at most four. */
    fun announced(options: Bundle, screenWidth: Float, least: DpSize): List<DpSize> {
        @Suppress("DEPRECATION") val told = options.getParcelableArrayList<SizeF>(AppWidgetManager.OPTION_APPWIDGET_SIZES).orEmpty()
            .map { DpSize(it.width.dp, it.height.dp) }
        fun d(key: String) = options.getInt(key, 0).toFloat()
        val upright = DpSize(d(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH).dp, d(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT).dp)
        val lying = DpSize(d(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH).dp, d(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT).dp)
        val all = told.ifEmpty { listOf(upright, lying) }.filter { it.width.value >= 20f && it.height.value >= 20f }
            .fold(emptyList<DpSize>()) { kept, s -> if (kept.any { abs(it.width.value - s.width.value) < 1.5f && abs(it.height.value - s.height.value) < 1.5f }) kept else kept + s }
        // The widest that still goes on the screen is the one for the way the phone is held.
        val here = all.filter { it.width.value <= screenWidth + 1f }.sortedByDescending { it.width.value }
        return (here + (all - here.toSet()).sortedBy { it.width.value }).take(4).ifEmpty { listOf(least) }
    }

    /** Every size offered for [bases], each remembered with what it shows. */
    fun offered(bases: List<DpSize>): List<DpSize> {
        val steps = steps(bases.size)
        val out = LinkedHashMap<DpSize, Room>()
        bases.forEachIndexed { i, b ->
            steps.forEachIndexed { k, step ->
                // Where nothing fits the launcher takes the smallest: that is always the picture for the way the phone is held now.
                val f = if (i == 0 && k == steps.lastIndex && bases.size > 1)
                    min(step, .9f * step * sqrt(bases.drop(1).minOf { area(it) } / area(b))) else step
                val s = if (f == 1f) b else DpSize((b.width.value * f).dp, (b.height.value * f).dp)
                // A small step of the lying card would fit an upright place too: it is not offered.
                if (i > 0 && f < 1f && b.width.value > bases[0].width.value * 1.2f && s.width.value <= bases[0].width.value * 1.05f) return@forEachIndexed
                if (f == 1f || s !in out) out[s] = Room(b, f)
            }
        }
        rooms.putAll(out)
        return out.keys.take(MOST)
    }

    private fun area(s: DpSize) = s.width.value * s.height.value

    /** The announced sizes of one widget. */
    fun bases(context: Context, appWidgetId: Int): List<DpSize> {
        val manager = AppWidgetManager.getInstance(context)
        val density = context.resources.displayMetrics.density
        val info = runCatching { manager.getAppWidgetInfo(appWidgetId) }.getOrNull()
        val least = DpSize((info?.minWidth?.div(density) ?: 250f).coerceAtLeast(40f).dp, (info?.minHeight?.div(density) ?: 110f).coerceAtLeast(40f).dp)
        val options = runCatching { manager.getAppWidgetOptions(appWidgetId) }.getOrNull() ?: Bundle()
        return announced(options, context.resources.configuration.screenWidthDp.toFloat(), least)
    }

    /** The widget's own options with every offered size in them, for Glance to build the card at each. */
    fun options(context: Context, appWidgetId: Int): Bundle {
        val own = runCatching { AppWidgetManager.getInstance(context).getAppWidgetOptions(appWidgetId) }.getOrNull()
        return Bundle(own ?: Bundle()).apply {
            putParcelableArrayList(AppWidgetManager.OPTION_APPWIDGET_SIZES, ArrayList(offered(bases(context, appWidgetId)).map { SizeF(it.width.value, it.height.value) }))
        }
    }
}

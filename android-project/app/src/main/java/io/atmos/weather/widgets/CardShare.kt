package io.atmos.weather.widgets

import android.content.Context
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.view.View
import android.widget.RemoteViews
import io.atmos.weather.R
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/**
 * Places on a widget as shares of the drawn card, not as lengths.
 *
 * 2027-01-01, a Xiaomi tablet: the launcher shows a widget larger than the size it tells the app, so a card laid out in
 * dp was four fifths as large as its place, small in the middle of a wide empty background. The drawn card now fills
 * its place whatever that is, and the clock, the date, the countdown, the warning and the companion stand on it at a
 * share of its width and height. Four LinearLayouts, one in the other, do that: how much of itself each gives to the
 * next is its weightSum, one of the few measures a widget may set that is no length.
 */
internal object CardShare {
    class Slot(val fromLeft: Int, val wide: Int, val fromTop: Int, val high: Int)

    val TIME = Slot(R.id.card_time_at_from_left, R.id.card_time_at_wide, R.id.card_time_at_from_top, R.id.card_time_at_high)
    val DATE = Slot(R.id.card_date_at_from_left, R.id.card_date_at_wide, R.id.card_date_at_from_top, R.id.card_date_at_high)
    val COUNTDOWN = Slot(R.id.card_countdown_at_from_left, R.id.card_countdown_at_wide, R.id.card_countdown_at_from_top, R.id.card_countdown_at_high)
    val BADGE = Slot(R.id.card_badge_at_from_left, R.id.card_badge_at_wide, R.id.card_badge_at_from_top, R.id.card_badge_at_high)
    val BUDDY = Slot(R.id.card_buddy_at_from_left, R.id.card_buddy_at_wide, R.id.card_buddy_at_from_top, R.id.card_buddy_at_high)
    /** Inside the companion's place. */
    val ACTOR = Slot(R.id.buddy3_at_from_left, R.id.buddy3_at_wide, R.id.buddy3_at_from_top, R.id.buddy3_at_high)
    val WORDS = Slot(R.id.buddy3_say_at_from_left, R.id.buddy3_say_at_wide, R.id.buddy3_say_at_from_top, R.id.buddy3_say_at_high)

    /** Puts [slot] at [at] of a place that is [wide] × [high], in whatever unit all of them are in. */
    fun RemoteViews.share(slot: Slot, at: RectF, wide: Float, high: Float) {
        val l = at.left.coerceIn(0f, wide * .98f); val t = at.top.coerceIn(0f, high * .98f)
        val w = min(at.right, wide).minus(l).coerceAtLeast(wide * .005f); val h = min(at.bottom, high).minus(t).coerceAtLeast(high * .005f)
        setFloat(slot.fromLeft, "setWeightSum", wide / (wide - l)); setFloat(slot.wide, "setWeightSum", ((wide - l) / w).coerceAtLeast(1f))
        setFloat(slot.fromTop, "setWeightSum", high / (high - t)); setFloat(slot.high, "setWeightSum", ((high - t) / h).coerceAtLeast(1f))
    }

    fun RemoteViews.show(slot: Slot, on: Boolean) = setViewVisibility(slot.fromLeft, if (on) View.VISIBLE else View.GONE)

    /**
     * How high one line of [sample] is at [font], in the same unit: the launcher sizes the clock to fill its place, so
     * the place has to be exactly as high as the line. Measured large, as the launcher will lay it out itself.
     */
    fun line(sample: String, font: Float, family: String): Float {
        val p = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 200f; typeface = Typeface.create(family, Typeface.NORMAL) }
        val lay = StaticLayout.Builder.obtain(sample, 0, sample.length, p, ceil(p.measureText(sample)).toInt() + 40)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL).setIncludePad(false).setUseLineSpacingFromFallbacks(true).build()
        return lay.height * font / 200f
    }

    /** The drawn card says it is far larger than any place, so that the launcher makes it as large as the place allows, in its own proportions. */
    fun boundless(b: android.graphics.Bitmap, context: Context) { b.density = max(1, context.resources.displayMetrics.densityDpi / 12) }
}

/**
 * Where the companion stands on a card of [wide] × [high]: [box] is its place standing about. What it does and says may
 * need more room; [region] is the place on the card that holds all of it.
 */
internal class BuddyPlace(val box: CardSpot, val wide: Float, val high: Float) {
    var region = RectF(box.x, box.y, box.x + box.w, box.y + box.h); private set
    /** What of [r] (from the box's corner) is on the card, in the card's measure. */
    fun onCard(r: RectF) = RectF((box.x + r.left).coerceIn(0f, wide), (box.y + r.top).coerceIn(0f, high), (box.x + r.right).coerceIn(0f, wide), (box.y + r.bottom).coerceIn(0f, high))
    fun hold(vararg parts: RectF?) { region = RectF(region).apply { parts.forEach { if (it != null) union(it) } } }
    /** [r], on the card, as seen from the region's corner. */
    fun inside(r: RectF) = RectF(r).apply { offset(-region.left, -region.top) }

    companion object {
        /** A companion on no card, with [room] to its left. */
        fun alone(side: Float, room: Float) = BuddyPlace(CardSpot(room + SPEECH_EDGE, side * .6f, side, side), room + SPEECH_EDGE + side, side * 1.6f)
    }
}

package io.atmos.weather.widgets

import android.app.Application
import android.appwidget.AppWidgetManager
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.os.Bundle
import android.util.SizeF
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.RemoteViews
import android.widget.ViewFlipper
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.compose
import io.atmos.weather.R
import io.atmos.weather.widgets.game.BuddyGame
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.math.sqrt

/**
 * 2026-12-30: 「Q版夥伴又不會講話了」. Since a card is offered in many sizes (WidgetRoom), the bubble was painted once for
 * each of them; the whole widget became heavier than the phone takes, and the lighter one sent instead has a companion
 * that stands still and says nothing. Here the very widget that goes to the launcher is made, weighed and laid out.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w392dp-h872dp-440dpi", application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class BuddyAnswersTest {
    private val app: Application get() = RuntimeEnvironment.getApplication()
    private val words = "嘿嘿，再摸一下嘛！今天也要記得帶傘喔"
    private fun size(w: Number, h: Number) = DpSize(w.toFloat().dp, h.toFloat().dp)
    private fun all(v: View): List<View> = listOf(v) + (if (v is ViewGroup) (0 until v.childCount).flatMap { all(v.getChildAt(it)) } else emptyList())

    /** As heavy as the films ever get on this phone. */
    @Before fun films() {
        BuddyFrames.forget(); BuddyFrames.light = 0
        val n = sqrt(BuddyFrames.dots(BuddyFrames.most(app)).toDouble()).toInt()
        val b = Bitmap.createBitmap(n * 6, n * 6, Bitmap.Config.ARGB_8888); b.eraseColor(0xFFFFC24A.toInt()); val out = java.io.ByteArrayOutputStream(); b.compress(Bitmap.CompressFormat.PNG, 100, out); b.recycle(); val sheet = out.toByteArray()
        for (kind in Q3Resources.Kind.entries) { val key = BuddyFrames.key(app, BuddyGame.peek(app), kind)
            for (act in listOf("IDLE") + Q3Resources.Reaction.entries.map { it.name }) { val f = File(app.filesDir, "buddy3/$key/$act.webp"); f.parentFile!!.mkdirs(); f.writeBytes(sheet); File(f.path + ".box").writeText("0.25 0.35 0.75 0.9") } }
    }

    private fun make(widget: CardWidget, sizes: List<DpSize>): RemoteViews {
        val options = Bundle().apply { putParcelableArrayList(AppWidgetManager.OPTION_APPWIDGET_SIZES, ArrayList(sizes.map { SizeF(it.width.value, it.height.value) })) }
        val job = java.util.concurrent.Executors.newSingleThreadExecutor().submit<RemoteViews> { runBlocking { with(widget) { compose(app, options = options) } } }
        while (!job.isDone) { org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); Thread.sleep(5) }; return job.get()
    }
    private fun weight(v: RemoteViews) = (RemoteViews::class.java.getMethod("estimateMemoryUsage").invoke(v) as Int).toLong()
    private fun shown(v: RemoteViews, at: DpSize): View {
        val den = app.resources.displayMetrics.density; val apply = RemoteViews::class.java.getMethod("apply", android.content.Context::class.java, ViewGroup::class.java, Class.forName("android.widget.RemoteViews\$InteractionHandler"), SizeF::class.java)
        val view = apply.invoke(v, app, FrameLayout(app), null, SizeF(at.width.value, at.height.value)) as View
        view.measure(View.MeasureSpec.makeMeasureSpec((at.width.value * den).toInt(), View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec((at.height.value * den).toInt(), View.MeasureSpec.EXACTLY)); view.layout(0, 0, view.measuredWidth, view.measuredHeight); return view
    }
    private fun says(v: View) = all(v).filterIsInstance<ImageView>().any { it.id == R.id.buddy3_say && it.visibility == View.VISIBLE && (it.drawable as? BitmapDrawable)?.bitmap != null && it.width > 20 && it.height > 10 }

    private val homes = listOf(listOf(size(360, 176), size(760, 150)), listOf(size(360, 176)), listOf(size(364, 380), size(780, 300)), listOf(size(170, 176), size(380, 150)))

    @Test(timeout = 900_000) fun aPatIsAnsweredInWordsOnEveryCard() {
        val told = ArrayList<String>()
        for (still in listOf(false, true)) for ((i, bases) in (if (still) homes.take(1) else homes).withIndex()) for (widget in listOf(WeatherBuddyWidget(), BuddyClockWidget(), BuddyForecastWidget(), BuddyOutingWidget(), ThinnCityWidget(), ThinnAlertWidget(), ThinnHourlyWidget(), ThinnAirWidget()).filterIndexed { n, _ -> still || n % 2 == i % 2 }) {
            System.gc() // The films are heavy; a build machine is small.
            app.getSharedPreferences("thinn_settings", 0).edit().putBoolean("widget_motion_enabled", !still).commit(); val from = System.nanoTime()
            BuddyMood.startReaction(app, words); val offered = WidgetRoom.offered(bases)
            assertTrue(BuddyMood.holdReaction(app)); val v = make(widget, offered); BuddyMood.releaseReaction(app)
            val w = weight(v); val screen = app.resources.displayMetrics.let { 6L * it.widthPixels * it.heightPixels }
            val view = shown(v, bases[0]); val side = all(view).firstOrNull { it.id == R.id.card_buddy && it.visibility == View.VISIBLE }?.let { it.width / app.resources.displayMetrics.density } ?: 0f
            val quiet = side >= 60f && !says(view)
            println("PAT still=$still ${(System.nanoTime() - from) / 1_000_000} ms ${widget.javaClass.simpleName} ${bases[0]} n=${offered.size} weight=${w * 100 / screen}% side=$side quiet=$quiet turning=${all(view).filterIsInstance<ViewFlipper>().maxOfOrNull { it.childCount }}")
            if (w > screen || quiet) told += "${widget.javaClass.simpleName} ${bases[0]}: ${w * 100 / screen} %, quiet=$quiet"
        }
        assertEquals("", told.joinToString("\n"))
    }

    /** A change in place is lost on a card kept in many sizes: this is why the tapped widget is drawn whole. Should a phone's RemoteViews ever take it, the detour can go. */
    @Test(timeout = 300_000) fun aChangeInPlaceDoesNotReachACardOfManySizes() {
        val v = make(WeatherBuddyWidget(), WidgetRoom.offered(homes[0])); assertFalse(says(shown(v, homes[0][0])))
        val part = RemoteViews(app.packageName, R.layout.widget_q3_still).apply { BuddyPlace.alone(90f, 60f).let { telling(bubbleFor(app, words, 90f, 60f, it)!!, it) } }
        RemoteViews::class.java.getMethod("mergeRemoteViews", RemoteViews::class.java).invoke(v, part); assertFalse(says(shown(v, homes[0][0])))
    }

    @Test fun theTapNamesItsWidget() {
        val a = org.robolectric.Shadows.shadowOf(BuddyPatInstant.q3Pat(app, intArrayOf(1, 2), 90f, false, 10f, null, 41)).savedIntent; val b = org.robolectric.Shadows.shadowOf(BuddyPatInstant.q3Pat(app, intArrayOf(1, 2), 90f, true, 10f, null, 42)).savedIntent
        assertEquals(41, a.getIntExtra(BuddyPatInstant.WIDGET, 0)); assertEquals(42, b.getIntExtra(BuddyPatInstant.WIDGET, 0))
    }
}

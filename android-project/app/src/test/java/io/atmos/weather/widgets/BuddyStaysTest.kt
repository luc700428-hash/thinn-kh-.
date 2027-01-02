package io.atmos.weather.widgets

import android.app.Application
import android.appwidget.AppWidgetManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import android.os.Bundle
import android.os.Parcel
import android.util.SizeF
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.RemoteViews
import android.widget.ViewFlipper
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.compose
import io.atmos.weather.R
import io.atmos.weather.widgets.game.BuddyGame
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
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
 * 2027-01-02: 「手機的Q版夥伴點一下還會消失」. The widget as the launcher has it, tapped: the new views are put on the old ones, as a
 * launcher does, and the companion has to be there before, during and after its act, and the widget light enough throughout.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w392dp-h872dp-440dpi", application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class BuddyStaysTest {
    private val app: Application get() = RuntimeEnvironment.getApplication()
    private val den get() = app.resources.displayMetrics.density
    private val tone = 0xFFFF00C8.toInt()
    private fun size(w: Number, h: Number) = DpSize(w.toFloat().dp, h.toFloat().dp)
    private fun all(v: View): List<View> = listOf(v) + (if (v is ViewGroup) (0 until v.childCount).flatMap { all(v.getChildAt(it)) } else emptyList())

    /** Standing about it fills its box; what it does reaches far out, over the edge of the card as well. */
    @Before fun films() {
        BuddyFrames.forget(); BuddyFrames.light = 0
        val n = sqrt(BuddyFrames.dots(BuddyFrames.most(app)).toDouble()).toInt(); val b = Bitmap.createBitmap(n * 6, n * 6, Bitmap.Config.ARGB_8888); b.eraseColor(tone)
        val out = java.io.ByteArrayOutputStream(); b.compress(Bitmap.CompressFormat.PNG, 100, out); b.recycle(); val sheet = out.toByteArray()
        for (kind in Q3Resources.Kind.entries) { val key = BuddyFrames.key(app, BuddyGame.peek(app), kind)
            for (act in listOf("IDLE") + Q3Resources.Reaction.entries.map { it.name }) { val f = File(app.filesDir, "buddy3/$key/$act.webp"); f.parentFile!!.mkdirs(); f.writeBytes(sheet); File(f.path + ".box").writeText(if (act == "IDLE") "0.3 0.4 0.7 0.9" else "0.02 0.05 0.98 0.97") } }
    }
    private fun make(widget: CardWidget, bases: List<DpSize>): RemoteViews {
        val options = Bundle().apply { putParcelableArrayList(AppWidgetManager.OPTION_APPWIDGET_SIZES, ArrayList(WidgetRoom.offered(bases).map { SizeF(it.width.value, it.height.value) })) }
        val job = java.util.concurrent.Executors.newSingleThreadExecutor().submit<RemoteViews> { runBlocking { with(widget) { compose(app, options = options) } } }
        while (!job.isDone) { org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); Thread.sleep(5) }; return job.get()
    }
    private val handler = Class.forName("android.widget.RemoteViews\$InteractionHandler")
    private fun put(v: RemoteViews, at: DpSize, on: View?): View {
        val size = SizeF(at.width.value, at.height.value)
        val view = if (on == null) RemoteViews::class.java.getMethod("apply", android.content.Context::class.java, ViewGroup::class.java, handler, SizeF::class.java).invoke(v, app, FrameLayout(app), null, size) as View
            else on.also { RemoteViews::class.java.declaredMethods.first { m -> m.name == "reapply" && m.parameterTypes.size == 5 && SizeF::class.java in m.parameterTypes }.apply { isAccessible = true }.invoke(v, app, it, null, size, null) }
        val w = (at.width.value * den).toInt(); val h = (at.height.value * den).toInt()
        view.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)); view.layout(0, 0, w, h); return view
    }
    /** How wide and high the companion is to be seen on the card, in dp, for the picture that is its turn. */
    private fun seen(v: View): Rect { val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888); v.draw(Canvas(b)); val px = IntArray(b.width * b.height); b.getPixels(px, 0, b.width, 0, 0, b.width, b.height); val r = Rect(9999, 9999, -1, -1)
        for (i in px.indices) if (px[i] == tone) { val x = (i % b.width / den).toInt(); val y = (i / b.width / den).toInt(); r.union(x, y); if (x < r.left) r.left = x; if (y < r.top) r.top = y }; b.recycle(); return r }

    @Test(timeout = 900_000) fun itStaysOnAWideCard() = pats(listOf(size(360, 176), size(760, 150)), BuddyOutingWidget(), ThinnCityWidget())
    @Test(timeout = 900_000) fun itStaysOnATallCard() = pats(listOf(size(364, 380), size(780, 300)), ThinnCityWidget())
    @Test(timeout = 900_000) fun itStaysOnASmallCard() = pats(listOf(size(170, 176), size(380, 150)), ThinnCityWidget())

    private fun pats(bases: List<DpSize>, vararg widgets: CardWidget) {
        val wrong = ArrayList<String>(); val most = app.resources.displayMetrics.let { 6L * it.widthPixels * it.heightPixels }
            for (widget in widgets) {
                WidgetPictures.clear(); System.gc(); System.runFinalization(); app.getSharedPreferences("thinn_settings", 0).edit().putBoolean("widget_motion_enabled", true).commit()
                val name = "${widget.javaClass.simpleName} ${bases[0].width.value.toInt()}×${bases[0].height.value.toInt()}"
                fun weigh(v: RemoteViews, at: String) { val w = (RemoteViews::class.java.getMethod("estimateMemoryUsage").invoke(v) as Int).toLong() * 100 / most; println("STAY $name $at weight=$w%"); if (w > 100) wrong += "$name $at: $w %" }
                val rest = make(widget, bases); weigh(rest, "rest"); val view = put(rest, bases[0], null); val a = seen(view); val had = all(view).any { it.id == R.id.card_buddy && it.isShown || it.id == R.id.card_buddy && it.width > 0 }
                BuddyMood.startReaction(app, "嘿嘿，再摸一下嘛！今天也要記得帶傘喔"); BuddyMood.holdReaction(app); val pat = make(widget, bases); BuddyMood.releaseReaction(app); weigh(pat, "pat")
                put(pat, bases[0], view); val b = seen(view)
                app.getSharedPreferences("thinn_buddy_mood", 0).edit().clear().commit(); val after = make(widget, bases); put(after, bases[0], view); val c = seen(view)
                println("STAY $name had=$had rest=$a pat=$b after=$c flips=${all(view).filterIsInstance<ViewFlipper>().map { it.childCount }}")
                if (had && (a.width() < 10 || b.width() < 10 || b.height() < 10 || c != a)) wrong += "$name rest=$a pat=$b after=$c"
            }
        assertEquals("", wrong.joinToString("\n"))
    }
}

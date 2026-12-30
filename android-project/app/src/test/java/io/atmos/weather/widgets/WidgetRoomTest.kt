package io.atmos.weather.widgets

import android.appwidget.AppWidgetManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.os.Bundle
import android.util.SizeF
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.RemoteViews
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.compose
import io.atmos.weather.R
import io.atmos.weather.alerts.WarningCountyAtlas
import io.atmos.weather.domain.model.WeatherCondition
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
import kotlin.math.abs

/**
 * 2026-12-30, Pixel 8 Pro: the warnings widget showed the picture for the phone lying down, pressed into
 * the upright place. Here the phone's own RemoteViews chooses among what is offered, for places of every
 * size around the announced one, and nothing may be out of proportion.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w448dp-h997dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WidgetRoomTest {
    private val context get() = RuntimeEnvironment.getApplication()
    private fun size(w: Number, h: Number) = DpSize(w.toFloat().dp, h.toFloat().dp)
    private fun told(s: List<DpSize>) = Bundle().apply { putParcelableArrayList(AppWidgetManager.OPTION_APPWIDGET_SIZES, ArrayList(s.map { SizeF(it.width.value, it.height.value) })) }
    private val least = size(250, 110)

    @Before fun seed() {
        context.getSharedPreferences("weather_cache", 0).edit().putLong("widget_target_lat", 24.15.toBits()).putLong("widget_target_lon", 120.65.toBits())
            .putString("widget_county", "臺中市").putString("widget_locality", "大庄里").putString("widget_city", "台中市").commit()
        context.getSharedPreferences("thinn_settings", 0).edit().putInt("widget_card_mode", CardTheme.Mode.DARK.ordinal).putFloat("widget_card_opacity", 1f).commit()
    }

    /** What the phone takes for a place of [place]: RemoteViews.findBestFitLayout, or the smallest where nothing fits. */
    private fun chosen(offered: List<DpSize>, place: DpSize): DpSize {
        fun fits(s: DpSize) = kotlin.math.ceil(place.width.value) + 1 > s.width.value && kotlin.math.ceil(place.height.value) + 1 > s.height.value
        fun far(s: DpSize) = (s.width.value - place.width.value).let { it * it } + (s.height.value - place.height.value).let { it * it }
        return offered.filter(::fits).minByOrNull(::far) ?: offered.minBy { it.width.value * it.height.value }
    }

    @Test fun theUprightPlaceGetsTheUprightPictureHoweverItIsMeasured() {
        val upright = size(432, 256); val lying = size(830, 126)
        // Before: only the two announced sizes; a place 4 dp lower took the lying one.
        assertEquals(lying, chosen(listOf(upright, lying), size(431.7, 252.3)))
        for (order in listOf(listOf(upright, lying), listOf(lying, upright))) {
            val bases = WidgetRoom.announced(told(order), 448f, least); assertEquals(upright, bases[0])
            val offered = WidgetRoom.offered(bases); assertTrue(offered.size <= WidgetRoom.MOST)
            for (w in 60..448 step 4) for (h in 60..700 step 4) {
                val room = WidgetRoom.of(chosen(offered, size(w, h)))
                assertEquals("$w × $h", upright, room.base)
            }
            for (k in 80..130) { val place = size(830 * k / 100f, 126 * k / 100f); if (place.width.value > 448f) assertEquals("lying $k %", lying, WidgetRoom.of(chosen(offered, place)).base) }
            // Close to the announced size hardly anything is left over.
            for (dw in 0..14) for (dh in 0..8) { val s = chosen(offered, size(432 - dw, 256 - dh)); assertTrue("$dw $dh: $s", s.width.value >= (432 - dw) * .93f && s.height.value >= (256 - dh) * .93f) }
        }
    }

    @Test fun everyKindOfAnnouncementIsUnderstood() {
        // More sizes than two (a second display, an unfolded phone): the one for this screen is always among them.
        val many = told(listOf(size(830, 126), size(1200, 200), size(1000, 180), size(900, 150), size(1500, 300), size(432, 256)))
        assertEquals(size(432, 256), WidgetRoom.announced(many, 448f, least)[0]); assertEquals(4, WidgetRoom.announced(many, 448f, least).size)
        assertTrue(WidgetRoom.offered(WidgetRoom.announced(many, 448f, least)).size <= 16)
        // Launchers that tell only the smallest and the largest.
        val old = Bundle().apply { putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 360); putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 700); putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 110); putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 200) }
        assertEquals(listOf(size(360, 200), size(700, 110)), WidgetRoom.announced(old, 448f, least))
        // Nothing told yet, or nonsense.
        assertEquals(listOf(least), WidgetRoom.announced(Bundle(), 448f, least)); assertEquals(listOf(least), WidgetRoom.announced(told(listOf(size(0, 0))), 448f, least))
        for (n in 1..4) assertTrue(WidgetRoom.steps(n).size * n <= WidgetRoom.MOST)
    }

    private fun data() = OpticalWidgetData("台中市", "17°", WeatherCondition.CLOUDY, false, System.currentTimeMillis(), WidgetPresentationRules.Freshness.FRESH, "20%", "", "68%", "2 m/s", "40", "3",
        List(6) { WidgetHour("0$it:00", "17°", if (it < 3) "20%" else "10%", 3, false) }, "尚未設定鬧鐘", null, "", "", "", false, 2, emptyList(), "", "", "", null, emptyList())

    /** The whole way: the phone's own RemoteViews picks, inflates and lays out the card. */
    @Test(timeout = 600_000) fun theCardKeepsItsProportionsInEveryPlace() {
        val atlas = runBlocking { WarningCountyAtlas.load(context) }; val d = data(); val den = context.resources.displayMetrics.density
        val out = File("build/widget-room").apply { mkdirs() }
        val offered = WidgetRoom.offered(WidgetRoom.announced(told(listOf(size(432, 256), size(830, 126))), 448f, least))
        for (kind in listOf(CardKind.ALERT, CardKind.CLOCK, CardKind.CITY, CardKind.HOURLY)) {
            val pictures = HashMap<DpSize, CardPicture>()
            val views = RemoteViews(offered.associate { s -> val room = WidgetRoom.of(s); val pic = pictures.getOrPut(room.base) { cardPicture(context, kind, d, room.base.width.value, room.base.height.value, atlas) }
                SizeF(s.width.value, s.height.value) to cardRemote(context, d, pic, null, true, room = room) })
            for ((name, place) in listOf("pixel" to size(431.7, 252.3), "same" to size(432, 256), "low" to size(432, 200), "narrow" to size(360, 256), "large" to size(440, 330), "lying" to size(822, 124), "tiny" to size(150, 100))) {
                val host = FrameLayout(context); val pw = (place.width.value * den).toInt(); val ph = (place.height.value * den).toInt()
                val apply = RemoteViews::class.java.getMethod("apply", android.content.Context::class.java, android.view.ViewGroup::class.java, Class.forName("android.widget.RemoteViews\$InteractionHandler"), SizeF::class.java)
                val v = apply.invoke(views, context, host, null, SizeF(place.width.value, place.height.value)) as View
                v.measure(View.MeasureSpec.makeMeasureSpec(pw, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(ph, View.MeasureSpec.EXACTLY)); v.layout(0, 0, pw, ph)
                val card = v.findViewById<ImageView>(R.id.card_bg); val b = (card.drawable as BitmapDrawable).bitmap
                val sx = card.width / b.width.toFloat(); val sy = card.height / b.height.toFloat()
                assertTrue("$kind/$name keeps its proportions: $sx × $sy", abs(sx / sy - 1f) < .01f)
                val back = v.findViewById<View>(R.id.card_back); assertEquals(pw, back.width); assertEquals(ph, back.height)
                val stage = v.findViewById<View>(R.id.card_stage)
                if (name != "tiny") assertTrue("$kind/$name is whole", stage.left >= -3 && stage.top >= -3 && stage.right <= pw + 3 && stage.bottom <= ph + 3)
                val bmp = Bitmap.createBitmap(pw, ph, Bitmap.Config.ARGB_8888); Canvas(bmp).also { it.drawColor(0xFFC9A77C.toInt()); v.draw(it) }
                File(out, "$kind-$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
            for (n in listOf(1, 2, 8, offered.size)) { val part = RemoteViews(offered.take(n).associate { s -> SizeF(s.width.value, s.height.value) to cardRemote(context, d, pictures[WidgetRoom.of(s).base]!!, null, true, room = WidgetRoom.of(s)) })
                val p = android.os.Parcel.obtain(); part.writeToParcel(p, 0); println("ROOM $kind sizes=$n parcel=${p.dataSize()}"); p.recycle() }
            val frame = Bitmap.createBitmap(210, 210, Bitmap.Config.ARGB_8888); fun round() = RemoteViews(context.packageName, R.layout.widget_buddy3).apply { repeat(36) { addView(R.id.q3_actor, RemoteViews(context.packageName, R.layout.widget_buddy3_frame).apply { setImageViewBitmap(R.id.buddy3_frame, frame) }) } }
            for (n in listOf(1, 8, 16)) { val part = if (n == 1) round() else RemoteViews((1..n).associate { SizeF(100f + it, 100f) to round() }); val p = android.os.Parcel.obtain(); part.writeToParcel(p, 0); println("ROOM frames sizes=$n parcel=${p.dataSize()}"); p.recycle() }
        }
    }

    /** What is really sent to the launcher: Glance makes one card for every offered size, and the pictures are sent once. */
    @Test(timeout = 300_000) fun theWholeWidgetIsMadeForEveryOfferedSize() {
        val offered = WidgetRoom.offered(WidgetRoom.announced(told(listOf(size(432, 256), size(830, 126))), 448f, least)); val den = context.resources.displayMetrics.density
        fun make(sizes: List<DpSize>): RemoteViews { val job = java.util.concurrent.Executors.newSingleThreadExecutor().submit<RemoteViews> { runBlocking { with(BuddyForecastWidget()) { compose(context, options = told(sizes)) } } }
            while (!job.isDone) { org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); Thread.sleep(10) }; return job.get() }
        fun weight(v: RemoteViews) = RemoteViews::class.java.getMethod("estimateMemoryUsage").invoke(v) as Int
        val two = make(listOf(size(432, 256), size(830, 126))); val all = make(offered)
        println("ROOM whole two=${weight(two)} all=${weight(all)}")
        assertEquals("no step costs another picture", weight(two), weight(all))
        val place = SizeF(431.7f, 252.3f); val apply = RemoteViews::class.java.getMethod("apply", android.content.Context::class.java, android.view.ViewGroup::class.java, Class.forName("android.widget.RemoteViews\$InteractionHandler"), SizeF::class.java)
        val v = apply.invoke(all, context, FrameLayout(context), null, place) as View; val pw = (place.width * den).toInt(); val ph = (place.height * den).toInt()
        v.measure(View.MeasureSpec.makeMeasureSpec(pw, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(ph, View.MeasureSpec.EXACTLY)); v.layout(0, 0, pw, ph)
        val card = v.findViewById<ImageView>(R.id.card_bg); val b = (card.drawable as BitmapDrawable).bitmap
        assertEquals(432f / 256f, card.width / card.height.toFloat(), .02f); assertEquals(432f / 256f, b.width / b.height.toFloat(), .02f)
    }
}

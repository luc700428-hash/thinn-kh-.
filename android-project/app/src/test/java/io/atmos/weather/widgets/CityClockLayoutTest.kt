package io.atmos.weather.widgets

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import io.atmos.weather.R
import io.atmos.weather.domain.model.WeatherCondition
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** The city clock widget as the launcher lays it out: clock, date and city stacked, nothing drawn under them. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "zh-rTW-xxhdpi", application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CityClockLayoutTest {
    private val context get() = RuntimeEnvironment.getApplication()
    private val output = File("build/widget-renders").apply { mkdirs() }
    private fun data() = OpticalWidgetData("臺中市", "22°", WeatherCondition.CLOUDY, false, System.currentTimeMillis(),
        WidgetPresentationRules.Freshness.FRESH, "40%", "最高 26°  最低 21°", "68%", "2.8 m/s", "32", "3.2",
        (5..9).map { WidgetHour("%02d:00".format(it), "21°", "10%", 3, true) },
        "", null, "", "", "", false, null, emptyList())

    @Test fun clockDateAndCityNeverOverlapAndTheBuddyStaysClear() {
        val density = context.resources.displayMetrics.density
        // The three sizes from the report: square, 4×2 and 5×2 on a phone.
        for ((w, h) in listOf(190f to 190f, 280f to 190f, 380f to 190f, 150f to 150f, 320f to 320f)) {
            val views = cityRemote(context, data(), w, h)
            // Attached to a window, as on a launcher, so the TextClocks show the time.
            val activity = org.robolectric.Robolectric.buildActivity(android.app.Activity::class.java).setup().get()
            val parent = FrameLayout(activity)
            activity.setContentView(parent)
            val root = views.apply(activity, parent)
            val wp = (w * density).toInt(); val hp = (h * density).toInt()
            root.layoutParams = FrameLayout.LayoutParams(wp, hp)
            parent.addView(root)
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            root.measure(View.MeasureSpec.makeMeasureSpec(wp, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(hp, View.MeasureSpec.EXACTLY))
            root.layout(0, 0, wp, hp)
            fun box(id: Int): Rect? = root.findViewById<View>(id)?.takeIf { it.visibility == View.VISIBLE && it.width > 0 }?.let { v ->
                val at = IntArray(2); var x = 0; var y = 0; var p: View? = v
                while (p != null && p !== root) { x += p.left; y += p.top; p = p.parent as? View }
                Rect(x, y, x + v.width, y + v.height)
            }
            val time = box(R.id.city_time)!!; val date = box(R.id.city_date); val city = box(R.id.city_name)!!
            if (date != null) { assertFalse("date over clock $w×$h", Rect.intersects(time, date)); assertFalse("city over date $w×$h", Rect.intersects(date, city)) }
            assertFalse("city over clock $w×$h", Rect.intersects(time, city))
            PictureWidgets.buddyAt?.let { b ->
                val buddy = Rect(b.left.toInt(), b.top.toInt(), b.right.toInt(), b.bottom.toInt())
                listOfNotNull(time, date, city).forEach { t ->
                    val inter = Rect(); if (inter.setIntersect(buddy, t)) assertTrue("buddy over words $w×$h: $inter", inter.width() * inter.height() < t.width() * t.height() / 20)
                }
            }
            val bmp = Bitmap.createBitmap(wp, hp, Bitmap.Config.ARGB_8888)
            root.draw(Canvas(bmp))
            File(output, "city-clock-${w.toInt()}x${h.toInt()}.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
}

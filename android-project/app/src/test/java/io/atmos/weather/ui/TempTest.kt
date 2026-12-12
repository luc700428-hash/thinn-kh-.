package io.atmos.weather.ui

import android.app.Application
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class TempTest {
    private val ctx get() = RuntimeEnvironment.getApplication()
    @After fun back() = Temp.set(ctx, false)

    @Test fun celsiusIsUnchanged() {
        Temp.set(ctx, false)
        assertEquals(25, Temp.of(25.4)); assertEquals(8, Temp.gap(8.0)); assertEquals("低於 4°C", Temp.text("低於 4°C"))
    }

    @Test fun fahrenheitConvertsTemperaturesAndDifferences() {
        Temp.set(ctx, true)
        assertEquals(77, Temp.of(25.0)); assertEquals(32, Temp.of(0)); assertEquals(-4, Temp.of(-20.0))
        // A difference has no offset: 10 °C warmer is 18 °F warmer.
        assertEquals(18, Temp.gap(10.0))
        assertEquals("低於 39°F，特別留意低溫", Temp.text("低於 4°C，特別留意低溫"))
        assertEquals("預報氣溫約 68～77°F", Temp.text("預報氣溫約 20～25°C"))
        // Plain degrees (angles, already converted numbers) are left alone.
        assertEquals("方位 245°", Temp.text("方位 245°"))
    }

    @Test fun choiceIsRemembered() {
        Temp.set(ctx, true); Temp.init(ctx); assertEquals(true, Temp.fahrenheit)
        Temp.set(ctx, false); Temp.init(ctx); assertEquals(false, Temp.fahrenheit)
    }
}

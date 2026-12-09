package io.atmos.weather.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class PrecipitationKindTest {
    @Test fun rainAndSnowAreNeverMixedUp() {
        assertEquals(PrecipitationKind.RAIN, PrecipitationKind.of(61, 18.0))
        assertEquals(PrecipitationKind.SNOW, PrecipitationKind.of(73, -2.0, 1.2))
        assertEquals(PrecipitationKind.SLEET, PrecipitationKind.of(61, 1.5, .3))
        assertEquals(PrecipitationKind.GRAUPEL, PrecipitationKind.of(77, 0.0))
        assertEquals(PrecipitationKind.HAIL, PrecipitationKind.of(99, 24.0))
        assertEquals(PrecipitationKind.FREEZING_RAIN, PrecipitationKind.of(66, -1.0))
        assertEquals("降雪量", PrecipitationKind.SNOW.amountLabel); assertEquals("公分", PrecipitationKind.SNOW.unit)
        assertEquals("降雨量", PrecipitationKind.RAIN.amountLabel); assertEquals("毫米", PrecipitationKind.RAIN.unit)
        assertFalse(PrecipitationKind.RAIN.icy)
    }
}

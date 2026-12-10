package io.atmos.weather.earthquake

import android.Manifest
import android.app.Application
import android.content.Context
import android.media.AudioManager
import io.atmos.weather.ui.I18n
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Abroad warnings take the same path as Taiwan's: ticket, warning page, local estimate and voice. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class AbroadWarningParityTest {
    private val ctx: Context get() = RuntimeEnvironment.getApplication()
    private fun jma(now: Long = System.currentTimeMillis()) = EewIncident("jma-20261210041500", 3, "日本氣象廳 JMA", now - 2_000,
        "千葉県東方沖", 6.4, 30.0, 35.6, 140.9, false, false, originAtMs = now - 9_000,
        localGrade = "5弱", localArrivalAtMs = now + 14_000)

    @Before fun reset() {
        listOf("thinn_seismic_v15", "thinn_seismic_delivery_v27").forEach { ctx.getSharedPreferences(it, 0).edit().clear().commit() }
        SeismicAlertDelivery.active.value = null
        shadowOf(RuntimeEnvironment.getApplication()).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        (ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager).ringerMode = AudioManager.RINGER_MODE_SILENT
    }

    @Test fun theLocalEstimateMadeAbroadIsWhatTheWarningShows() {
        val e = jma()
        val p = SeismicLocalPrediction.resolve(e, null)
        assertEquals("5弱", p.intensity)
        assertEquals(e.localArrivalAtMs, p.arrivalAtMs)
        assertEquals(PredictionOrigin.LOCAL_MODEL, p.intensityOrigin)
    }

    @Test fun anAbroadWarningOpensTheSameWarningPageAsInTaiwan() {
        val e = jma()
        assertTrue(SeismicAlertThreshold.accepts(ctx, e))
        val ticket = SeismicAlertDelivery.publish(ctx, e)
        assertNotNull(ticket)
        // The page reopened from the lock screen keeps the local grade and arrival.
        val again = SeismicAlertDelivery.resolve(ctx, ticket!!.key)
        assertNotNull(again)
        assertEquals("5弱", again!!.incident.localGrade)
        assertEquals(e.localArrivalAtMs, again.incident.localArrivalAtMs)
        assertEquals(ticket.key, SeismicAlertDelivery.active.value?.key)
    }

    @Test fun theSpokenWarningFollowsThePhonesLanguage() {
        val en = EewVoiceText.warning(I18n.Lang.EN, 6.4, "5弱", 40)
        assertTrue(en, en.contains("Magnitude 6.4") && en.contains("5 lower") && en.contains("40 seconds"))
        val ja = EewVoiceText.warning(I18n.Lang.JA, 6.4, "5強", 40)
        assertTrue(ja, ja.contains("マグニチュード6.4") && ja.contains("5強") && ja.contains("40秒"))
        val ms = EewVoiceText.warning(I18n.Lang.MS, 6.4, "4", 12)
        assertTrue(ms, ms.startsWith("Gempa bumi!") && ms.contains("4"))
        val fr = EewVoiceText.warning(I18n.Lang.FR, 6.4, null, 0)
        assertTrue(fr, fr.contains("6,4") && fr.contains("déjà"))
        assertTrue(EewVoiceText.mandarin(I18n.Lang.ZH_TW))
        assertFalse(EewVoiceText.mandarin(I18n.Lang.KO))
        I18n.Lang.entries.filter { it != I18n.Lang.SYSTEM }.forEach { lang ->
            assertTrue(lang.name, EewVoiceText.warning(lang, 5.0, "3", 30).isNotBlank())
            assertTrue(lang.name, EewVoiceText.arrivedNow(lang).isNotBlank())
        }
    }

    @Test fun drillsSayTheyArePracticeInThePhonesLanguage() {
        val zh = EewVoiceText.practice(I18n.Lang.ZH_TW, "4")
        assertTrue(zh, zh.contains("演練") && zh.contains("4級") && zh.contains("趴下"))
        val ja = EewVoiceText.practice(I18n.Lang.JA, "5弱")
        assertTrue(ja, ja.contains("訓練") && ja.contains("5弱"))
        val en = EewVoiceText.practice(I18n.Lang.EN, null)
        assertTrue(en, en.contains("drill") && !en.contains("intensity"))
    }

    @Test fun japanFitsWholeOnANarrowPhone() {
        // A 1080 × 2000 px free area: Yonaguni and Hokkaido both inside.
        val pr = JapanProjection(1080f, 2000f, 0f, 0f, 0f, 1f, androidx.compose.ui.geometry.Offset.Zero)
        listOf(24.45 to 122.95, 45.5 to 141.9, 43.4 to 145.8, 26.2 to 127.7).forEach { (lat, lon) ->
            val p = pr.point(lat, lon)
            assertTrue("$lat,$lon → $p", p.x in 0f..1080f && p.y in 0f..2000f)
        }
        val wide = JapanProjection(2400f, 1000f, 0f, 0f, 0f, 1f, androidx.compose.ui.geometry.Offset.Zero)
        listOf(24.45 to 122.95, 45.5 to 141.9).forEach { (lat, lon) ->
            val p = wide.point(lat, lon); assertTrue("$p", p.y in 0f..1000f)
        }
    }
}

package io.atmos.weather.notifications

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.app.NotificationManager.INTERRUPTION_FILTER_ALARMS
import android.app.NotificationManager.INTERRUPTION_FILTER_ALL
import android.app.NotificationManager.INTERRUPTION_FILTER_NONE
import android.app.NotificationManager.INTERRUPTION_FILTER_PRIORITY
import android.app.NotificationManager.INTERRUPTION_FILTER_UNKNOWN
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.AudioManager.RINGER_MODE_NORMAL
import android.media.AudioManager.RINGER_MODE_SILENT
import android.media.AudioManager.RINGER_MODE_VIBRATE
import android.provider.Settings
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** 26.1.015: 勿擾 keeps nothing quiet; a phone on silent makes no sound, but every notice is still shown. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class DoNotDisturbTest {
    private val ctx: Context get() = RuntimeEnvironment.getApplication()
    private val nm get() = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    private val audio get() = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    @Before fun allowed() { shadowOf(RuntimeEnvironment.getApplication()).grantPermissions(Manifest.permission.POST_NOTIFICATIONS); shadowOf(nm).setNotificationPolicyAccessGranted(true) }

    @Test fun aNoticeIsShownWhateverTheRingerAndDoNotDisturbSay() {
        ThinnNotificationChannels.ensure(ctx); var id = 50_000
        for (ringer in listOf(RINGER_MODE_SILENT, RINGER_MODE_VIBRATE, RINGER_MODE_NORMAL)) for (filter in listOf(INTERRUPTION_FILTER_ALL, INTERRUPTION_FILTER_PRIORITY, INTERRUPTION_FILTER_ALARMS, INTERRUPTION_FILTER_NONE)) {
            audio.ringerMode = ringer; nm.setInterruptionFilter(filter); id++
            val rain = Notification.Builder(ctx, ThinnNotificationChannels.channelId(ctx, ThinnNotificationChannels.Type.RAIN)).setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle("正在下雨").setContentText("小雨").build()
            assertTrue("ringer $ringer, 勿擾 $filter", WeatherNotificationDispatcher.post(ctx, id, rain, "正在下雨", "小雨", XiaomiFocusBridge.Kind.WEATHER_BRIEFING))
            assertNotNull("ringer $ringer, 勿擾 $filter", shadowOf(nm).getNotification(id))
        }
    }

    @Test fun theRingerIsTheOneThePersonSet() {
        // Without 勿擾 it is what Android says.
        for (r in listOf(RINGER_MODE_SILENT, RINGER_MODE_VIBRATE, RINGER_MODE_NORMAL)) assertEquals(r, DoNotDisturb.ringer(r, INTERRUPTION_FILTER_ALL, RINGER_MODE_NORMAL, RINGER_MODE_NORMAL))
        // While 勿擾 is on Android says silent; the phone's own setting tells.
        for (r in listOf(RINGER_MODE_SILENT, RINGER_MODE_VIBRATE, RINGER_MODE_NORMAL)) assertEquals(r, DoNotDisturb.ringer(RINGER_MODE_SILENT, INTERRUPTION_FILTER_PRIORITY, r, RINGER_MODE_NORMAL))
        // 僅限鬧鐘 and 完全靜音 switch that off as well and note what it was.
        for (f in listOf(INTERRUPTION_FILTER_ALARMS, INTERRUPTION_FILTER_NONE)) { assertEquals(RINGER_MODE_NORMAL, DoNotDisturb.ringer(RINGER_MODE_SILENT, f, RINGER_MODE_SILENT, RINGER_MODE_NORMAL)); assertEquals(RINGER_MODE_SILENT, DoNotDisturb.ringer(RINGER_MODE_SILENT, f, RINGER_MODE_SILENT, RINGER_MODE_SILENT)) }
        // A phone that does not say whether 勿擾 is on: rather quiet than loud on a silent phone.
        assertEquals(RINGER_MODE_SILENT, DoNotDisturb.ringer(RINGER_MODE_SILENT, INTERRUPTION_FILTER_UNKNOWN, RINGER_MODE_NORMAL, RINGER_MODE_NORMAL))
    }

    @Test fun soundsGoOnDuringDoNotDisturbButNeverOnASilentPhone() {
        val usual = AudioAttributes.USAGE_NOTIFICATION_EVENT
        audio.ringerMode = RINGER_MODE_SILENT; nm.setInterruptionFilter(INTERRUPTION_FILTER_PRIORITY)
        Settings.Global.putInt(ctx.contentResolver, Settings.Global.MODE_RINGER, RINGER_MODE_NORMAL)
        assertFalse(DoNotDisturb.silenced(ctx)); assertEquals(AudioAttributes.USAGE_MEDIA, DoNotDisturb.usage(ctx, usual))
        Settings.Global.putInt(ctx.contentResolver, Settings.Global.MODE_RINGER, RINGER_MODE_SILENT)
        assertTrue(DoNotDisturb.silenced(ctx)); assertEquals(usual, DoNotDisturb.usage(ctx, usual))
        nm.setInterruptionFilter(INTERRUPTION_FILTER_ALL); assertTrue(DoNotDisturb.silenced(ctx))
        audio.ringerMode = RINGER_MODE_NORMAL; assertFalse(DoNotDisturb.silenced(ctx)); assertEquals(usual, DoNotDisturb.usage(ctx, usual))
    }

    @Test fun theAlarmAndTheEarthquakeWarningsKeepWaysOfTheirOwn() {
        val normal = NotificationManager.IMPORTANCE_DEFAULT
        assertTrue(DoNotDisturb.passes("thinn_cwa_clear_bell_v2", NotificationManager.IMPORTANCE_HIGH)); assertTrue(DoNotDisturb.passes("thinn_briefing_clear_bell_v154", normal))
        assertFalse("somebody made it quiet", DoNotDisturb.passes("thinn_briefing_clear_bell_v154", NotificationManager.IMPORTANCE_LOW))
        assertFalse(DoNotDisturb.passes("thinn_eq_eew_first_v151_audio", NotificationManager.IMPORTANCE_HIGH)); assertFalse(DoNotDisturb.passes("thinn_weather_alarm_v1", NotificationManager.IMPORTANCE_HIGH))
    }

    @Test fun rainComesDownOverTheScreenUnlessItWasTurnedOff() {
        assertEquals(NotificationManager.IMPORTANCE_HIGH, ThinnNotificationChannels.rainImportance(NotificationManager.IMPORTANCE_DEFAULT)); assertEquals(NotificationManager.IMPORTANCE_HIGH, ThinnNotificationChannels.rainImportance(NotificationManager.IMPORTANCE_HIGH))
        assertEquals(NotificationManager.IMPORTANCE_LOW, ThinnNotificationChannels.rainImportance(NotificationManager.IMPORTANCE_LOW)); assertEquals(NotificationManager.IMPORTANCE_NONE, ThinnNotificationChannels.rainImportance(NotificationManager.IMPORTANCE_NONE))
    }
}

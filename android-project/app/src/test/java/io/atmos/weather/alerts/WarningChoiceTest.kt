package io.atmos.weather.alerts

import android.app.NotificationManager
import android.content.Context
import androidx.core.app.NotificationCompat
import io.atmos.weather.notifications.LiveStatus
import io.atmos.weather.notifications.LiveStatusReceiver
import io.atmos.weather.widgets.WidgetEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Instant

/** 警特報類型: someone wants rain and temperature, not every 強風特報 (2027-01-02). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "zh-rTW")
class WarningChoiceTest {
    private val c: Context = RuntimeEnvironment.getApplication()
    private val nm get() = c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    private val now = Instant.now()

    @Before fun ready() {
        shadowOf(RuntimeEnvironment.getApplication()).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        runCatching { androidx.work.WorkManager.initialize(c, androidx.work.Configuration.Builder().build()) }
        c.getSharedPreferences("thinn_settings", 0).edit().clear().commit()
        WidgetEvent.warnings(c, listOf("陸上強風特報", "大雨特報").map { Triple(it, now.minusSeconds(600), now.plusSeconds(7200)) })
    }

    @Test fun everythingIsToldUntilChosenOtherwise() {
        for (t in listOf("豪雨特報", "大雷雨即時訊息", "陸上強風特報", "低溫特報", "高溫資訊", "濃霧特報", "長浪即時訊息", "停班停課")) assertTrue(t, WarningChoice.tells(c, t))
        assertEquals(listOf(WarningChoice.Type.STORM), WarningChoice.types("大雷雨即時訊息"))
        assertEquals(listOf(WarningChoice.Type.WIND), WarningChoice.types("海上陸上強風特報"))
    }

    @Test fun nothingSilencesATyphoonAnEarthquakeOrATsunami() {
        WarningChoice.set(c, WarningChoice.Type.entries, WarningChoice.Way.OFF)
        for (t in listOf("海上陸上颱風警報（強風、豪雨）", "海嘯警報", "地震報告", "停班停課")) { assertTrue(t, WarningChoice.tells(c, t)); assertNull(WarningChoice.quietIntent(c, t)) }
        assertFalse(WarningChoice.shows(c, "豪雨特報"))
    }

    @Test fun aWarningOfTwoKindsGoesByTheLouder() {
        WarningChoice.set(c, listOf(WarningChoice.Type.WIND), WarningChoice.Way.OFF)
        assertTrue(WarningChoice.tells(c, "大雨及強風特報"))
        assertFalse(WarningChoice.shows(c, "陸上強風特報"))
    }

    @Test fun onlyShownStaysOnTheWidgetsAndLeavesTheShade() {
        LiveStatus.sync(c)
        assertEquals("陸上強風特報", nm.activeNotifications.first { it.id == LiveStatus.ID }.notification.extras.getCharSequence(NotificationCompat.EXTRA_TITLE).toString())
        nm.notify(7, NotificationCompat.Builder(c, "thinn_live_status_v1").setSmallIcon(android.R.drawable.ic_dialog_alert).setContentTitle("x").build()); WarningChoice.posted(c, 7, "陸上強風特報")
        WarningChoice.set(c, listOf(WarningChoice.Type.WIND), WarningChoice.Way.SHOW)
        // The line in the shade turns to the next warning, the wind's own notice is gone, the widgets still know of it.
        assertEquals("大雨特報", nm.activeNotifications.first { it.id == LiveStatus.ID }.notification.extras.getCharSequence(NotificationCompat.EXTRA_TITLE).toString())
        assertTrue(nm.activeNotifications.none { it.id == 7 })
        assertEquals(setOf("陸上強風特報", "大雨特報"), WidgetEvent.all(c).map { it.title }.toSet())
        WarningChoice.set(c, listOf(WarningChoice.Type.WIND), WarningChoice.Way.OFF)
        assertEquals(listOf("大雨特報"), WidgetEvent.all(c).map { it.title }); assertEquals("大雨特報", WidgetEvent.current(c)!!.title)
        WarningChoice.set(c, listOf(WarningChoice.Type.WIND), WarningChoice.Way.TELL)
        assertEquals(2, WidgetEvent.all(c).size)
    }

    @Test fun theButtonOnTheNoticeQuietensThatKindOnly() {
        LiveStatus.sync(c)
        val actions = nm.activeNotifications.first { it.id == LiveStatus.ID }.notification.actions.map { it.title.toString() }
        assertTrue(actions.toString(), WarningChoice.QUIET_LABEL in actions)
        assertNotNull(WarningChoice.quietIntent(c, "陸上強風特報"))
        LiveStatusReceiver().onReceive(c, android.content.Intent(WarningChoice.ACTION_QUIET).putExtra("title", "陸上強風特報"))
        assertEquals(WarningChoice.Way.SHOW, WarningChoice.way(c, WarningChoice.Type.WIND)); assertEquals(WarningChoice.Way.TELL, WarningChoice.way(c, WarningChoice.Type.RAIN))
    }

    @Test fun thePageLeavesOutWhatIsNotWantedButNeverTheRain() {
        fun n(id: String, kind: LiveNotices.Kind, title: String, official: Boolean) = LiveNotices.Notice(id, kind, title, "", now, now, null, hazardTitle = title.takeIf { official })
        val all = listOf(n("rain", LiveNotices.Kind.RAIN, "正在下雨", false), n("cwa-w", LiveNotices.Kind.WIND, "陸上強風特報", true), n("wind", LiveNotices.Kind.WIND, "強風", false),
            n("typhoon", LiveNotices.Kind.TYPHOON, "某颱風陸上警報", false), n("cwa-c", LiveNotices.Kind.COLD, "低溫特報", true))
        assertEquals(all, WarningChoice.shown(c, all))
        WarningChoice.set(c, listOf(WarningChoice.Type.WIND, WarningChoice.Type.RAIN), WarningChoice.Way.OFF)
        assertEquals(listOf("rain", "typhoon", "cwa-c"), WarningChoice.shown(c, all).map { it.id })
    }
}

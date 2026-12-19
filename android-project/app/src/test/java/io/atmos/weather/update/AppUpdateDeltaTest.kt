package io.atmos.weather.update
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test
class AppUpdateDeltaTest {
    @Test fun fullReleaseWithoutInternalMarkerIsNotDiscarded()=runTest {
        val notes="# 25.0.300\n\n修正說明\n- 地圖\n- 鬧鐘\n\nhttps://example.com/release"
        val release=ReleaseInfo("25.0.300",notes,"https://example.com/app.apk","a".repeat(64))
        val shown=AppUpdateDelta.describe("25.0.299",release)
        assertTrue(shown.contains(notes));assertTrue(shown.contains("25.0.299 → 25.0.300"))
    }
    @Test fun targetIncrementalBlockIsCompleteAndDoesNotIncludeOldHistory() {
        val entries=(1..30).joinToString("\n") {"- 更新 $it"}
        val notes="舊版累積紀錄\n"+AppUpdateDelta.MARKER+"\n"+entries+"\n<!-- END_THINN_INCREMENTAL_CHANGES -->\n其他舊版"
        assertEquals(entries,AppUpdateDelta.displayNotes(notes))
        assertEquals(30,AppUpdateDelta.changes(notes)!!.size)
    }
    @Test fun anUnclosedTargetBlockStopsBeforePreviousReleaseHistory() {
        val notes=AppUpdateDelta.MARKER+"\n- 本次換色動畫\n\n---\n- 舊版雷達改版"
        assertEquals("- 本次換色動畫",AppUpdateDelta.displayNotes(notes))
        assertEquals(listOf("本次換色動畫"),AppUpdateDelta.changes(notes))
    }
    @Test fun emptyNotesDoNotInventChanges()=runTest {
        val shown=AppUpdateDelta.describe("25.0.299",ReleaseInfo("25.0.300","","https://example.com/app.apk","a".repeat(64)))
        assertTrue(shown.contains("尚未提供更新說明"));assertFalse(shown.contains("iOS"))
    }
    @Test fun notesBreakAfterCommasAndLeaveAnEmptyLineAfterFullStops() {
        val notes="<!-- THINN_INCREMENTAL_CHANGES -->\n我們重新打造了底層架構，\n讓日常操作更加流暢、可靠。\n\n\n註：\n完成後，\n一切將回歸最流暢的表現。\n\n### 改進\n- 通知音恢復正常，\n  選單換上新的玻璃樣式\n- 雷達平順輪播\n<!-- END_THINN_INCREMENTAL_CHANGES -->"
        val parsed=InstalledReleaseNotes.parse(notes)
        assertEquals(listOf(
            InstalledReleaseNotes.Kind.LEAD to "我們重新打造了底層架構，",
            InstalledReleaseNotes.Kind.LEAD to "讓日常操作更加流暢、可靠。",
            InstalledReleaseNotes.Kind.GAP to "",
            InstalledReleaseNotes.Kind.GAP to "",
            InstalledReleaseNotes.Kind.LEAD to "註：",
            InstalledReleaseNotes.Kind.LEAD to "完成後，",
            InstalledReleaseNotes.Kind.LEAD to "一切將回歸最流暢的表現。",
            InstalledReleaseNotes.Kind.SECTION to "改進",
            InstalledReleaseNotes.Kind.BULLET to "通知音恢復正常，\n選單換上新的玻璃樣式",
            InstalledReleaseNotes.Kind.BULLET to "雷達平順輪播"),parsed)
        assertEquals(listOf("通知音恢復正常，選單換上新的玻璃樣式","雷達平順輪播"),AppUpdateDelta.changes(notes))
    }
}

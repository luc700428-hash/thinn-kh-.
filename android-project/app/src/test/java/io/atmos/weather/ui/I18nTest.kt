package io.atmos.weather.ui

import android.app.Application
import org.robolectric.RuntimeEnvironment
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class I18nTest {
    private val ctx: Application get() = RuntimeEnvironment.getApplication()

    @After fun back() = I18n.set(ctx, I18n.Lang.ZH_TW)

    @Test fun traditionalChineseIsTheSource() {
        I18n.set(ctx, I18n.Lang.ZH_TW)
        assertEquals("多雲", I18n.t("多雲"))
    }

    @Test fun everyLanguageTranslatesWordsTemplatesAndCompositeLines() {
        I18n.set(ctx, I18n.Lang.EN)
        assertEquals("Cloudy", I18n.t("多雲"))
        assertEquals("In 5 min", I18n.t("5 分鐘後"))
        assertEquals("07:30 alarm ringing", I18n.t("07:30 鬧鐘響鈴中"))
        assertEquals("Cloudy · 25°", I18n.t("多雲 · 25°"))
        I18n.set(ctx, I18n.Lang.JA)
        assertEquals("くもり", I18n.t("多雲"))
        I18n.set(ctx, I18n.Lang.ZH_CN)
        assertEquals("台湾", I18n.t("臺灣"))
        for (lang in I18n.Lang.entries.filter { it != I18n.Lang.SYSTEM && it != I18n.Lang.ZH_TW }) {
            I18n.set(ctx, lang)
            val out = I18n.t("設定")
            assertTrue("${lang.code}: $out", out.isNotBlank())
            if (lang != I18n.Lang.ZH_CN && lang != I18n.Lang.ZH_HK && lang != I18n.Lang.JA) assertFalse("${lang.code} untranslated", out == "設定")
        }
    }

    @Test fun sentencesBuiltAtRunTimeAreTranslatedWhole() {
        val han = Regex("[\\u4e00-\\u9fff]")
        val samples = listOf(
            "今天 20–25°，大致不會下雨。氣壓明顯下降，容易頭痛的人留意。",
            "明天 18–27°，降雨機率 40%，備把折傘；早晚溫差 9°，多帶件外套。沒有警特報，空氣與氣壓也都平穩。",
            "要帶", "建議帶", "厚外套", "設定")
        for (lang in I18n.Lang.entries.filter { it != I18n.Lang.SYSTEM && it != I18n.Lang.ZH_TW && it != I18n.Lang.ZH_HK && it != I18n.Lang.ZH_CN && it != I18n.Lang.JA }) {
            I18n.set(ctx, lang)
            for (s in samples) {
                val out = I18n.t(s)
                assertFalse("${lang.code}: $s -> $out", han.containsMatchIn(out))
            }
        }
        I18n.set(ctx, I18n.Lang.EN)
        assertEquals("Settings", I18n.t("設定"))
        assertEquals("Today 20–25°, mostly dry. Pressure dropping noticeably; watch out if you get headaches.",
            I18n.t("今天 20–25°，大致不會下雨。氣壓明顯下降，容易頭痛的人留意。"))
    }

    @Test fun hongKongUsesHongKongWords() {
        I18n.set(ctx, I18n.Lang.ZH_HK)
        // Whole sentences from the table, and the word list for live text the table has never seen.
        assertEquals("軟件更新", I18n.t("軟體更新"))
        assertEquals("網絡暫時不穩，降雨概率 30%", I18n.t("網路暫時不穩，降雨機率 30%"))
        assertEquals("颱風", I18n.t("颱風"))
        // r147: Hong Kong reads in Cantonese, whole sentences, sentence pieces and templates alike.
        assertEquals("出街帶遮", I18n.t("出門帶傘"))
        assertEquals("落緊雨", I18n.t("正在下雨"))
        assertEquals("之後兩個鐘都唔會落雨", I18n.t("接下來兩小時不會下雨"))
        assertEquals("大約 25 分鐘後開始落大雨", I18n.t("約 25 分鐘後開始下大雨"))
        assertEquals(I18n.Lang.ZH_HK, I18n.fromSystem(java.util.Locale.forLanguageTag("zh-Hant-HK")))
        assertEquals(I18n.Lang.ZH_HK, I18n.fromSystem(java.util.Locale("zh", "MO")))
        assertEquals(I18n.Lang.ZH_TW, I18n.fromSystem(java.util.Locale.TAIWAN))
        assertEquals(I18n.Lang.ZH_CN, I18n.fromSystem(java.util.Locale.SIMPLIFIED_CHINESE))
    }

    @Test fun neverCallsTaiwanAPartOfChina() {
        for (lang in I18n.Lang.entries.filter { it != I18n.Lang.SYSTEM }) {
            val text = runCatching { ctx.assets.open("i18n/${lang.code}.tsv").bufferedReader().readText() }.getOrDefault("")
            for (bad in listOf("中国台湾", "中國台灣", "中华台北", "中華台北", "Chinese Taipei", "Taiwan, China", "Taiwan Province", "台湾省", "中國香港", "中国香港", "Hong Kong, China"))
                assertFalse("${lang.code} contains $bad", text.contains(bad))
        }
    }
}

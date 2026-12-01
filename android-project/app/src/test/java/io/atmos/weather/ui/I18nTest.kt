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
            if (lang != I18n.Lang.ZH_CN && lang != I18n.Lang.JA) assertFalse("${lang.code} untranslated", out == "設定")
        }
    }

    @Test fun neverCallsTaiwanAPartOfChina() {
        for (lang in I18n.Lang.entries.filter { it != I18n.Lang.SYSTEM }) {
            val text = runCatching { ctx.assets.open("i18n/${lang.code}.tsv").bufferedReader().readText() }.getOrDefault("")
            for (bad in listOf("中国台湾", "中國台灣", "中华台北", "中華台北", "Chinese Taipei", "Taiwan, China", "Taiwan Province", "台湾省"))
                assertFalse("${lang.code} contains $bad", text.contains(bad))
        }
    }
}

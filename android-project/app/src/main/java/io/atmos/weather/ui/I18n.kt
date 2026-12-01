package io.atmos.weather.ui

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.CRC32

/**
 * 語言 / Language. The app is written in Traditional Chinese (Taiwan); every other language is a
 * table of translations keyed by the exact source sentence (a 32-bit checksum of it), shipped in
 * assets/i18n/<code>.tsv and applied where text is drawn ([AppText], widgets, notifications).
 *
 * Sentences built at run time ("{0} 公里", "{0}月{1}日") are matched against templates; their
 * pieces (numbers, names) are kept, and words inside them are translated too. A sentence with no
 * translation shows in Chinese rather than wrong, and composite lines ("多雲 · 25°") are translated
 * piece by piece.
 */
object I18n {
    enum class Lang(val code: String, val label: String, val locale: Locale) {
        SYSTEM("system", "跟隨系統", Locale.getDefault()),
        ZH_TW("zh-TW", "繁體中文（臺灣）", Locale.TAIWAN), ZH_CN("zh-CN", "简体中文", Locale.SIMPLIFIED_CHINESE),
        EN("en", "English", Locale.ENGLISH), JA("ja", "日本語", Locale.JAPANESE), KO("ko", "한국어", Locale.KOREAN),
        VI("vi", "Tiếng Việt", Locale("vi")), MS("ms", "Bahasa Melayu", Locale("ms")), ID("id", "Bahasa Indonesia", Locale("in")),
        TH("th", "ไทย", Locale("th")), FR("fr", "Français", Locale.FRENCH), DE("de", "Deutsch", Locale.GERMAN),
        ES("es", "Español", Locale("es")), PT("pt", "Português", Locale("pt")),
    }

    const val PREF = "app_language"
    /** Bumped when the language changes, so text redraws. */
    var revision by mutableIntStateOf(0); private set
    @Volatile var current: Lang = Lang.ZH_TW; private set
    @Volatile private var table: Map<Long, String> = emptyMap()
    @Volatile private var templates: List<Template> = emptyList()
    private val cache = ConcurrentHashMap<String, String>()
    @Volatile private var app: Context? = null

    /** [key] is the longest literal piece, used to skip templates cheaply before trying the regex. */
    private class Template(val regex: Regex, val translated: String, val literal: String, val key: String)

    /** The language to use for "follow the system". */
    fun fromSystem(locale: Locale = Locale.getDefault()): Lang {
        val tag = locale.toLanguageTag()
        return when {
            locale.language == "zh" && (tag.contains("Hans") || locale.country in listOf("CN", "SG")) -> Lang.ZH_CN
            locale.language == "zh" -> Lang.ZH_TW
            locale.language == "in" || locale.language == "id" -> Lang.ID
            else -> Lang.entries.firstOrNull { it != Lang.SYSTEM && it.locale.language == locale.language } ?: Lang.EN
        }
    }

    fun chosen(ctx: Context): Lang = Lang.entries.firstOrNull { it.code == ctx.getSharedPreferences("thinn_settings", 0).getString(PREF, "system") } ?: Lang.SYSTEM

    fun init(ctx: Context) {
        app = ctx.applicationContext
        val chosen = chosen(ctx)
        load(ctx, if (chosen == Lang.SYSTEM) fromSystem() else chosen)
    }

    fun set(ctx: Context, lang: Lang) {
        ctx.getSharedPreferences("thinn_settings", 0).edit().putString(PREF, lang.code).apply()
        load(ctx, if (lang == Lang.SYSTEM) fromSystem() else lang)
    }

    private fun load(ctx: Context, lang: Lang) {
        current = lang
        cache.clear()
        if (lang == Lang.ZH_TW) { table = emptyMap(); templates = emptyList(); revision++; return }
        val map = HashMap<Long, String>(8192)
        runCatching {
            ctx.assets.open("i18n/${lang.code}.tsv").bufferedReader().useLines { lines ->
                lines.forEach { line ->
                    val tab = line.indexOf('\t'); if (tab <= 0) return@forEach
                    val id = line.substring(0, tab).toLongOrNull(16) ?: return@forEach
                    map[id] = line.substring(tab + 1).replace("\\n", "\n")
                }
            }
        }
        table = map
        templates = runCatching {
            ctx.assets.open("i18n/templates.tsv").bufferedReader().readLines().mapNotNull { line ->
                val tab = line.indexOf('\t'); if (tab <= 0) return@mapNotNull null
                val id = line.substring(0, tab).toLongOrNull(16) ?: return@mapNotNull null
                val pattern = line.substring(tab + 1).replace("\\n", "\n")
                val out = map[id] ?: return@mapNotNull null
                val pieces = pattern.split(Regex("\\{\\d+\\}"))
                val literal = pieces.joinToString("")
                if (literal.isBlank()) return@mapNotNull null
                val key = pieces.maxBy { it.length }
                // Literal parts must match exactly; each {n} takes the shortest text that fits.
                val rx = buildString {
                    append('^'); var i = 0
                    Regex("\\{(\\d+)\\}").findAll(pattern).forEach { m -> append(Regex.escape(pattern.substring(i, m.range.first))); append("(.+?)"); i = m.range.last + 1 }
                    append(Regex.escape(pattern.substring(i))); append('$')
                }
                Template(Regex(rx, RegexOption.DOT_MATCHES_ALL), out, literal, key)
            }.sortedByDescending { it.literal.length }
        }.getOrDefault(emptyList())
        revision++
    }

    fun id(s: String): Long = CRC32().apply { update(s.toByteArray(Charsets.UTF_8)) }.value

    private val han = Regex("[\\u4e00-\\u9fff]")
    private val separators = listOf(" · ", "・", "，", "；", "\n", "：", " / ", "、")

    /** The text in the chosen language (unchanged in Traditional Chinese or when untranslated). */
    fun t(s: String): String {
        if (current == Lang.ZH_TW || s.isEmpty() || !han.containsMatchIn(s)) return s
        cache[s]?.let { return it }
        val out = translate(s, 0)
        if (cache.size > 6000) cache.clear()
        cache[s] = out
        return out
    }

    fun t(s: CharSequence?): CharSequence? = s?.let { t(it.toString()) }

    private fun translate(s: String, depth: Int): String {
        table[id(s)]?.let { return it }
        if (depth > 3) return s
        val trimmed = s.trim()
        if (trimmed != s && trimmed.isNotEmpty()) table[id(trimmed)]?.let { return s.replace(trimmed, it) }
        for (tp in templates) {
            if (!s.contains(tp.key)) continue
            val m = tp.regex.matchEntire(s) ?: continue
            // Tiny patterns ("{0}時", "{0} 級") only take numbers and names written in other scripts,
            // so a word that merely ends in that character ("小時") is never cut apart.
            if (tp.literal.trim().length <= 2 && m.groupValues.drop(1).any { han.containsMatchIn(it) }) continue
            var out = tp.translated
            m.groupValues.drop(1).forEachIndexed { i, g -> out = out.replace("{$i}", if (han.containsMatchIn(g)) translate(g, depth + 1) else g) }
            return out
        }
        // Composite lines: translate each piece between separators.
        for (sep in separators) if (s.contains(sep)) {
            val parts = s.split(sep)
            if (parts.size > 1) return parts.joinToString(localSeparator(sep)) { if (han.containsMatchIn(it)) translate(it, depth + 1) else it }
        }
        return s
    }

    /** Chinese punctuation becomes the target language's. */
    private fun localSeparator(sep: String): String = if (current == Lang.ZH_CN || current == Lang.JA) sep else when (sep) {
        "，" -> ", "; "；" -> "; "; "：" -> ": "; "、" -> ", "; else -> sep
    }

    /** The locale for dates, numbers and the voice. */
    val locale: Locale get() = if (current == Lang.ZH_TW) Locale.TAIWAN else current.locale
}

/** Shorthand for code outside Compose text (notifications, speech, widget views). */
fun tr(s: String): String = I18n.t(s)

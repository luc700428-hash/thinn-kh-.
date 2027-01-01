package io.atmos.weather.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import io.atmos.weather.core.Bundled
import io.atmos.weather.core.Crc32
import io.atmos.weather.core.HanChars
import io.atmos.weather.core.Phone
import io.atmos.weather.core.Prefs
import io.atmos.weather.core.SharedCache
import kotlin.concurrent.Volatile

/**
 * 語言 / Language. The app is written in Traditional Chinese (Taiwan); every other language is a
 * table of translations keyed by the exact source sentence (a 32-bit checksum of it), shipped in
 * assets/i18n/<code>.tsv and applied where text is drawn ([AppText], widgets, notifications).
 *
 * Sentences built at run time ("{0} 公里", "{0}月{1}日") are matched against templates; their
 * pieces (numbers, names) are kept, and words inside them are translated too. A sentence with no
 * translation shows in Chinese rather than wrong, and composite lines ("多雲 · 25°") are translated
 * piece by piece.
 *
 * Shared by the Android and iPhone apps (both read the same tables); Android adds `locale` and the
 * Context-taking helpers in androidMain.
 */
object I18n {
    /** [tag] is the language for dates, numbers and the voice ("" = the phone's own). */
    enum class Lang(val code: String, val label: String, val tag: String) {
        SYSTEM("system", "跟隨系統", ""),
        ZH_TW("zh-TW", "繁體中文（臺灣）", "zh-TW"), ZH_HK("zh-HK", "繁體中文（香港）", "zh-HK"), ZH_CN("zh-CN", "简体中文", "zh-CN"),
        EN("en", "English", "en"), JA("ja", "日本語", "ja"), KO("ko", "한국어", "ko"),
        VI("vi", "Tiếng Việt", "vi"), MS("ms", "Bahasa Melayu", "ms"), ID("id", "Bahasa Indonesia", "in"),
        TH("th", "ไทย", "th"), FR("fr", "Français", "fr"), DE("de", "Deutsch", "de"),
        ES("es", "Español", "es"), PT("pt", "Português", "pt"),
    }

    const val PREF = "app_language"
    /** Bumped when the language changes, so text redraws. */
    var revision by mutableIntStateOf(0); private set
    @Volatile var current: Lang = Lang.ZH_TW; private set
    @Volatile private var table: Map<Long, String> = emptyMap()
    @Volatile private var templates: List<Template> = emptyList()
    @Volatile private var hkWords: List<Pair<String, String>> = emptyList()
    @Volatile private var hkPattern: Regex? = null
    @Volatile private var hkMap: Map<String, String> = emptyMap()
    private fun hongKongWords(s: String): String {
        val rx = hkPattern ?: return s
        val map = hkMap
        return rx.replace(s) { m -> map[m.value] ?: m.value }
    }
    private val cache = SharedCache()

    /** [key] is the longest literal piece, used to skip templates cheaply before trying the regex. */
    private class Template(val regex: Regex, val translated: String, val literal: String, val key: String)

    /** The language to use for "follow the system". */
    fun fromSystem(tag: String = Phone.languageTag()): Lang {
        val parts = tag.replace('_', '-').split('-').filter { it.isNotEmpty() }
        val language = parts.firstOrNull()?.lowercase().orEmpty()
        val rest = parts.drop(1)
        val country = rest.firstOrNull { it.length == 2 && it.all { c -> c.isLetter() } }?.uppercase()
        return when {
            language == "zh" && (rest.any { it.equals("Hans", true) } || country in listOf("CN", "SG")) -> Lang.ZH_CN
            language == "zh" && country in listOf("HK", "MO") -> Lang.ZH_HK
            language == "zh" -> Lang.ZH_TW
            language == "in" || language == "id" -> Lang.ID
            else -> Lang.entries.firstOrNull { it != Lang.SYSTEM && it.tag == language } ?: Lang.EN
        }
    }

    fun chosen(): Lang = Lang.entries.firstOrNull { it.code == Prefs("thinn_settings").getString(PREF, "system") } ?: Lang.SYSTEM

    fun init() {
        val chosen = chosen()
        load(if (chosen == Lang.SYSTEM) fromSystem() else chosen)
    }

    fun set(lang: Lang) {
        Prefs("thinn_settings").edit { putString(PREF, lang.code) }
        load(if (lang == Lang.SYSTEM) fromSystem() else lang)
    }

    private fun load(lang: Lang) {
        HanVariants.init()
        Temp.init()
        current = lang
        cache.clear()
        if (lang == Lang.ZH_TW) { table = emptyMap(); templates = emptyList(); revision++; return }
        val map = HashMap<Long, String>(8192)
        runCatching {
            Bundled.text("i18n/${lang.code}.tsv")!!.lineSequence().let { lines ->
                lines.forEach { line ->
                    val tab = line.indexOf('\t'); if (tab <= 0) return@forEach
                    val id = line.substring(0, tab).toLongOrNull(16) ?: return@forEach
                    map[id] = line.substring(tab + 1).replace("\\n", "\n")
                }
            }
        }
        table = map
        if (lang == Lang.ZH_HK) {
            // r147: Hong Kong reads in Cantonese. The table holds the app's sentences written the way
            // Hong Kong people speak (睇、喺、唔、咗…) and is used like any other language's, templates
            // and sentence pieces included; text it does not hold (live forecasts, server messages)
            // still gets Hong Kong words from the word list.
            hkWords = runCatching {
                Bundled.text("i18n/zh-HK-words.tsv")!!.lines().mapNotNull { l ->
                    val t = l.indexOf('\t'); if (t <= 0) null else l.substring(0, t) to l.substring(t + 1)
                }.sortedByDescending { it.first.length }
            }.getOrDefault(emptyList())
            hkMap = hkWords.toMap()
            hkPattern = hkWords.takeIf { it.isNotEmpty() }?.let { w -> Regex(w.joinToString("|") { Regex.escape(it.first) }) }
        }
        templates = runCatching {
            Bundled.text("i18n/templates.tsv")!!.lines().mapNotNull { line ->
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
                    // A long sentence may have a piece that is empty at run time ("…比較{0}；…" with no extra note).
                    val slot = if (literal.length >= 8) "(.*?)" else "(.+?)"
                    Regex("\\{(\\d+)\\}").findAll(pattern).forEach { m -> append(Regex.escape(pattern.substring(i, m.range.first))); append(slot); i = m.range.last + 1 }
                    append(Regex.escape(pattern.substring(i))); append('$')
                }
                Template(Regex(rx, RegexOption.DOT_MATCHES_ALL), out, literal, key)
            }.sortedByDescending { it.literal.length }
        }.getOrDefault(emptyList())
        revision++
    }

    fun id(s: String): Long = Crc32.of(s)

    private val han = Regex("[\\u4e00-\\u9fff]")
    private val separators = listOf("\n", " · ", "・", "；", "，", "：", " / ", "、")

    /** The text in the chosen language (unchanged in Traditional Chinese or when untranslated). */
    fun t(s: String): String = Own.of(s, current) ?: fit(plain(s), s)
    private fun fit(o: String, s: String): String { if ("Google" !in o && "Android" !in o && "Play" !in o) return o; var r = o; for (n in stores) r = r.replace(n, "App Store"); r = r.replace("Android 16", "iOS").replace("Android", "iOS"); return if ("Google 帳戶" in s) r.replace("Google", "Apple") else r }
    private val stores = listOf("Google Play Store", "Google Play-Store", "Google Play ストア", "Google Play 스토어", "Google Play 商店", "Google Play", "Play Store", "Play-Store", "Play ストア", "Play 스토어", "Play 商店")
    private fun plain(s: String): String {
        if (current == Lang.ZH_TW || s.isEmpty() || !han.containsMatchIn(s)) return s
        cache[s]?.let { return it }
        val out = translate(s, 0)
        if (cache.size > 6000) cache.clear()
        cache[s] = out
        return out
    }

    fun t(s: CharSequence?): CharSequence? = s?.let { t(it.toString()) }

    /**
     * Pieces of sentences built at run time were written with the punctuation that joins them
     * ("，大致不會下雨", "；偏涼，記得保暖", "氣壓明顯下降。"), so a piece is looked up with and
     * without it. The translation's own leading punctuation is dropped; the caller joins pieces.
     */
    private fun lookup(s: String): String? {
        table[id(s)]?.let { return it }
        val core = s.trim().trim('，', '；', '。', '、')
        if (core.isEmpty()) return null
        for (variant in listOf(core, "，$core", "；$core", "$core。", "，$core。", "；$core。", "、$core")) {
            if (variant == s) continue
            table[id(variant)]?.let { found -> return found.trim().trimStart(',', ';', '，', '；', '、').trim().trimEnd('.', '。') }
        }
        return null
    }

    /** A known sentence or template, also when written with the punctuation that joined it. */
    private fun whole(s: String, depth: Int): String? {
        lookup(s)?.let { return it }
        val core = s.trim().trim('，', '；', '。', '、')
        if (core.isEmpty()) return null
        for (variant in listOf(s, core, "，$core", "；$core", "$core。", "，$core。", "；$core。").distinct())
            template(variant, depth)?.let { return it.trim().trimStart(',', ';', '，', '；', '、').trim().let { o -> if (variant.endsWith('。') && !s.endsWith('。')) o.trimEnd('.', '。') else o } }
        return null
    }

    private fun template(s: String, depth: Int, multiSentence: Boolean = false): String? {
        for (tp in templates) {
            if (!s.contains(tp.key)) continue
            if (multiSentence && !tp.literal.trimEnd().dropLast(1).contains('。') && !tp.literal.contains('\n')) continue
            val m = tp.regex.matchEntire(s) ?: continue
            // Tiny patterns ("{0}時", "{0} 級") only take numbers and names written in other scripts,
            // so a word that merely ends in that character ("小時") is never cut apart.
            if (tp.literal.trim().length <= 2 && m.groupValues.drop(1).any { han.containsMatchIn(it) }) continue
            var out = tp.translated
            m.groupValues.drop(1).forEachIndexed { i, g -> out = out.replace("{$i}", if (han.containsMatchIn(g)) translate(g, depth + 1) else g) }
            if (m.groupValues.drop(1).any { it.isEmpty() }) out = out.replace(Regex(" {2,}"), " ").replace(Regex(" ([,.;:!?])"), "$1").trim()
            return out
        }
        return null
    }

    /** Text no table entry covers: unchanged, except that Hong Kong gets its own words. */
    private fun leaf(s: String): String = if (current == Lang.ZH_HK) hongKongWords(s) else s

    private fun translate(s: String, depth: Int): String {
        table[id(s)]?.let { return it }
        if (depth > 5) return leaf(s)
        val trimmed = s.trim()
        if (trimmed != s && trimmed.isNotEmpty()) table[id(trimmed)]?.let { return s.replace(trimmed, it) }
        // A template written as several sentences (with line breaks or 。 inside it) is matched whole first.
        if (s.trimEnd().dropLast(1).contains('。') || s.contains('\n')) template(s, depth, multiSentence = true)?.let { return it }
        // Several sentences: each one on its own.
        if (s.trimEnd().dropLast(1).contains('。') || (s.contains('。') && !s.trimEnd().endsWith('。'))) {
            val sentences = s.split('。')
            val pieces = sentences.mapIndexedNotNull { i, x -> if (x.isBlank()) null else translate(if (i < sentences.lastIndex) "$x。" else x, depth + 1) }
            return joinSentences(pieces, s.trimEnd().endsWith('。'))
        }
        whole(s, depth)?.let { return it + if (s.trimEnd().endsWith('。') && !it.endsWith('.') && !current.hanScriptOutput() && current != Lang.TH) "." else "" }
        // Composite lines: translate each piece between separators. Neighbouring pieces are first
        // tried together, longest first, so a sentence written with commas inside it
        // ("，{0}起可能下雨，出門帶傘") is still found whole.
        for (sep in separators) if (s.contains(sep)) {
            val parts = s.split(sep)
            if (parts.size < 2) continue
            val out = mutableListOf<String>()
            var i = 0
            while (i < parts.size) {
                var j = parts.lastIndex; var hit: String? = null
                while (j > i) { hit = whole(parts.subList(i, j + 1).joinToString(sep), depth); if (hit != null) break; j-- }
                if (hit != null) { out += hit; i = j + 1 }
                else { out += if (han.containsMatchIn(parts[i])) translate(parts[i], depth + 1) else parts[i]; i++ }
            }
            return out.mapIndexed { k, piece ->
                // Inside one sentence, a clause after a comma continues in lower case ("Today, mostly dry").
                if (k > 0 && (sep == "，" || sep == "；" || sep == "、") && current != Lang.DE && !current.hanScriptOutput() &&
                    piece.length > 1 && piece[0].isUpperCase() && !piece[1].isUpperCase()) piece.replaceFirstChar { c -> c.lowercaseChar() } else piece
            }.joinToString(localSeparator(sep))
        }
        // Words between spaces ("今天 20–25°").
        if (s.contains(' ')) {
            val words = s.split(' ')
            if (words.size > 1 && words.any { han.containsMatchIn(it) })
                return words.joinToString(" ") { w -> if (han.containsMatchIn(w)) (lookup(w) ?: translate(w, depth + 1)) else w }
        }
        return leaf(s)
    }

    private fun Lang.hanScriptOutput() = this == Lang.ZH_CN || this == Lang.ZH_HK || this == Lang.JA

    private fun joinSentences(pieces: List<String>, closed: Boolean): String {
        if (current.hanScriptOutput()) return pieces.joinToString("") { if (it.endsWith('。')) it else "$it。" }.let { if (closed) it else it.removeSuffix("。") }
        if (current == Lang.TH) return pieces.joinToString(" ") { it.trim() }
        val out = StringBuilder()
        pieces.forEachIndexed { i, p ->
            val piece = p.trim().replaceFirstChar { it.uppercaseChar() }
            if (out.isNotEmpty()) out.append(' ')
            out.append(piece)
            val last = i == pieces.lastIndex
            if ((!last || closed) && !piece.endsWith('.') && !piece.endsWith('!') && !piece.endsWith('?') && !piece.endsWith('…')) out.append('.')
        }
        return out.toString()
    }

    /** Chinese punctuation becomes the target language's. */
    private fun localSeparator(sep: String): String = if (current == Lang.ZH_CN || current == Lang.ZH_HK || current == Lang.JA) sep else when (sep) {
        "，" -> ", "; "；" -> "; "; "：" -> ": "; "、" -> ", "; else -> sep
    }
}

fun I18n.Lang.hanScriptChinese() = code.startsWith("zh")


/**
 * Simplified Chinese characters in place names from map services (中国, 重庆, 福岛) written the
 * Traditional way. One character to one, without the ones that are ambiguous in names (台, 里, 谷…).
 */
object HanVariants {
    fun init() {
        if (HanChars.ready) return
        Bundled.text("i18n/s2t-chars.txt")?.let { HanChars.load(it) }
    }
    /** For tests and previews that do not load the language tables. */
    fun use(pairs: Map<Char, Char>) { HanChars.use(pairs) }
    fun traditional(s: String): String = if (I18n.current == I18n.Lang.ZH_CN) s else HanChars.traditional(s)
}

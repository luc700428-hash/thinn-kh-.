package io.atmos.weather.core

/** CRC-32 (IEEE), the same value as java.util.zip.CRC32: the key of every translated sentence. */
object Crc32 {
    private val table = LongArray(256) { n ->
        var c = n.toLong()
        repeat(8) { c = if (c and 1L != 0L) 0xEDB88320L xor (c ushr 1) else c ushr 1 }
        c
    }
    fun of(s: String): Long {
        var c = 0xFFFFFFFFL
        for (b in s.encodeToByteArray()) c = table[((c xor b.toLong()) and 0xFF).toInt()] xor (c ushr 8)
        return c xor 0xFFFFFFFFL
    }
}

/** One language's table (i18n/<code>.tsv: crc32 in hex, a tab, the translation). */
class TranslationTable(private val map: Map<Long, String>) {
    operator fun get(s: String): String? = map[Crc32.of(s)]
    val size: Int get() = map.size

    companion object {
        val EMPTY = TranslationTable(emptyMap())
        fun parse(tsv: String): TranslationTable {
            val map = HashMap<Long, String>(8192)
            tsv.lineSequence().forEach { line ->
                val tab = line.indexOf('\t'); if (tab <= 0) return@forEach
                val id = line.substring(0, tab).toLongOrNull(16) ?: return@forEach
                map[id] = line.substring(tab + 1).replace("\\n", "\n")
            }
            return TranslationTable(map)
        }
    }
}

/** The app's languages, by the code of their table. Traditional Chinese (Taiwan) is the source text. */
object Languages {
    val codes = listOf("zh-TW", "zh-HK", "zh-CN", "en", "ja", "ko", "vi", "ms", "id", "th", "fr", "de", "es", "pt")
    val names = mapOf(
        "zh-TW" to "繁體中文（臺灣）", "zh-HK" to "繁體中文（香港）", "zh-CN" to "简体中文", "en" to "English", "ja" to "日本語",
        "ko" to "한국어", "vi" to "Tiếng Việt", "ms" to "Bahasa Melayu", "id" to "Bahasa Indonesia", "th" to "ไทย",
        "fr" to "Français", "de" to "Deutsch", "es" to "Español", "pt" to "Português",
    )

    /** BCP-47 tag of the phone's language (zh-Hant-TW, zh-Hans-CN, en-US, in-ID…) → table code. */
    fun fromTag(tag: String?): String {
        val parts = tag.orEmpty().replace('_', '-').split('-').filter { it.isNotEmpty() }
        val lang = parts.firstOrNull()?.lowercase() ?: return "en"
        val rest = parts.drop(1).map { it.uppercase() }
        return when {
            lang == "zh" && ("HANS" in rest || "CN" in rest || "SG" in rest) -> "zh-CN"
            lang == "zh" && ("HK" in rest || "MO" in rest) -> "zh-HK"
            lang == "zh" -> "zh-TW"
            lang == "in" || lang == "id" -> "id"
            lang in codes -> lang
            else -> "en"
        }
    }
}

/** Simplified → Traditional, one character at a time (i18n/s2t-chars.txt holds pairs). */
object HanChars {
    @kotlin.concurrent.Volatile private var map: Map<Char, Char> = emptyMap()
    val ready: Boolean get() = map.isNotEmpty()
    /**
     * r146: the pairs are read one character (code point) at a time. Before, the file was read in UTF-16
     * units, and the two pairs with a character outside the basic plane (暅𣈶, 毶𣯶) shifted every pair
     * between them by one unit: about a hundred traditional characters were "converted" into wrong ones,
     * 歡 into 欤 (合歡山 showed as 合欤山) and 樓 into 榄. A pair whose character does not fit one unit is skipped.
     */
    fun load(pairs: String) {
        val chars = ArrayList<String>(pairs.length)
        var i = 0
        while (i < pairs.length) {
            val c = pairs[i]
            if (c.isWhitespace()) { i++; continue }
            val wide = c.isHighSurrogate() && i + 1 < pairs.length && pairs[i + 1].isLowSurrogate()
            chars.add(pairs.substring(i, if (wide) i + 2 else i + 1)); i += if (wide) 2 else 1
        }
        map = HashMap<Char, Char>(chars.size).apply {
            var k = 0
            while (k + 1 < chars.size) { val a = chars[k]; val b = chars[k + 1]; if (a.length == 1 && b.length == 1) put(a[0], b[0]); k += 2 }
        }
    }
    fun use(pairs: Map<Char, Char>) { map = pairs }
    /** True for a character the table turns into another (a simplified one). */
    fun isSimplified(c: Char): Boolean = map[c]?.let { it != c } == true
    fun traditional(s: String): String {
        val m = map
        if (m.isEmpty()) return s
        var changed = false
        val out = CharArray(s.length) { i -> val c = s[i]; m[c]?.also { changed = true } ?: c }
        return if (changed) out.concatToString() else s
    }
}

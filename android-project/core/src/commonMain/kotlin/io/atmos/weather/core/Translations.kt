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
    fun load(pairs: String) {
        map = HashMap<Char, Char>(pairs.length).apply { var i = 0; while (i + 1 < pairs.length) { put(pairs[i], pairs[i + 1]); i += 2 } }
    }
    fun use(pairs: Map<Char, Char>) { map = pairs }
    fun traditional(s: String): String {
        val m = map
        if (m.isEmpty()) return s
        var changed = false
        val out = CharArray(s.length) { i -> val c = s[i]; m[c]?.also { changed = true } ?: c }
        return if (changed) out.concatToString() else s
    }
}

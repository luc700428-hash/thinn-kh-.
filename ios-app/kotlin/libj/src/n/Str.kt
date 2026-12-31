@file:Suppress("ALL")
/** Kotlin keeps functions of these names to itself on Apple's systems: here they have a place of their own. */
package java.lang.str
fun String(b: ByteArray, c: java.nio.charset.Charset = Charsets.UTF_8): String = if (c.name == "ISO-8859-1") b.map { (it.toInt() and 255).toChar() }.joinToString("") else b.decodeToString()
fun String(b: ByteArray, o: Int, n: Int, c: java.nio.charset.Charset = Charsets.UTF_8): String = b.decodeToString(o, o + n)
fun String(c: CharArray): String = c.concatToString(); fun String(c: CharArray, o: Int, n: Int): String = c.concatToString(o, o + n)
fun String.codePointAt(i: Int): Int = if (this[i].isHighSurrogate() && i + 1 < length) 0x10000 + (this[i].code - 0xD800 shl 10) + (this[i + 1].code - 0xDC00) else this[i].code
fun StringBuilder.appendCodePoint(c: Int): StringBuilder = append(java.lang.Character.toChars(c).concatToString())

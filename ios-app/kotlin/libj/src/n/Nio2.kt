package java.nio.charset
class Charset(val name: String) { fun name() = name; companion object { fun forName(n: String) = Charset(n.uppercase()) } }
class StandardCharsets { companion object { val UTF_8 = Charset("UTF-8"); val US_ASCII = Charset("US-ASCII"); val ISO_8859_1 = Charset("ISO-8859-1") } }

@file:Suppress("ALL")
package test_
import java.time.*
import java.time.format.*
import java.time.temporal.*
import java.util.Locale
import java.lang.Math
import java.lang.Thread

fun main() {
    val o = StringBuilder(); fun p(n: String, f: () -> Any?) { val v = try { f().toString() } catch (e: Throwable) { "!" + e::class.simpleName }; o.append(n).append(" = ").append(v).append('\n') }
    val r = java.util.Random(42); p("rnd") { List(6) { r.nextInt(100) }.toString() + r.nextGaussian() + r.nextFloat() + r.nextDouble() + r.nextLong() + r.nextBoolean() }
    val nums = listOf(0.0, -0.0, 1.0, 1.005, 2.5, 0.05, 0.125, 1234567.891, -3.14159, 99.995, 1e-7, 123456789012.5, 0.5, 1.5, 8.45, 0.045, 1e21, 5e-324, 25.049999, 9.96)
    for (f in listOf("%.0f", "%.1f", "%.2f", "%.3f", "%,.2f", "%5.1f|", "%-8.2f|", "%08.3f", "%+.1f", "%.6f", "%e")) for (d in nums) if (!(f == "%e" && (d == 5e-324))) p("$f $d") { f.format(d) }
    for (d in nums) p("f$d") { "%.1f".format(d.toFloat()) }
    for (f in listOf("%d", "%02d", "%,d", "%5d|", "%-5d|", "%x", "%08X", "%04d", "%+d")) for (i in listOf(0, 7, -7, 1234567, Int.MIN_VALUE)) p("$f $i") { f.format(i) }
    p("mix") { String.format(Locale.US, "%s %5s|%-5s|%02x %c %b %% %2\$s", "a", "b", "c", 200.toByte(), 'x', true) }
    val zones = listOf("Asia/Taipei", "America/New_York", "Europe/London", "Australia/Sydney", "UTC", "Asia/Kathmandu", "+05:30"); val ts = listOf(0L, 1767152145123L, 1773000000000L, 1774742400000L, 1775000000000L, 1793500000000L, 951782400000L, -86400001L, 1798732799999L, 4102444800000L)
    for (z in zones) for (t in ts) p("z $z $t") { val i = Instant.ofEpochMilli(t); val d = i.atZone(ZoneId.of(z)); "$i $d ${d.dayOfYear} ${d.dayOfWeek} ${d.toEpochSecond()} ${d.plusDays(1)} ${d.plusHours(5)} ${d.withHour(2).withMinute(30)} ${d.toLocalDate().plusMonths(1)} ${d.toLocalDate().withDayOfMonth(1).minusDays(1)} ${d.truncatedTo(ChronoUnit.HOURS)} ${i.truncatedTo(ChronoUnit.DAYS)} ${d.toLocalDate().atStartOfDay(ZoneId.of(z))} ${ChronoUnit.DAYS.between(LocalDate.of(2020, 2, 29), d)}" }
    val z = ZonedDateTime.of(LocalDate.of(2026, 12, 31), LocalTime.of(13, 5, 9), ZoneId.of("Asia/Taipei"))
    for (f in listOf("HH:mm", "MM/dd HH:mm", "M/d H:mm", "yyyy/MM/dd HH:mm:ss", "uuuuMMddHHmm", "yyyy-MM-dd'T'HH:mm:ss'Z'", "''yy  M  d", "h:mm", "yyyyMMdd-HHmmss", "MMM d · HH:mm", "EEE", "D", "yyyy-MM-dd'T'HH:mm:ssXXX", "HH'點'")) p(f) { DateTimeFormatter.ofPattern(f, Locale.US).format(z) }
    p("rfc") { DateTimeFormatter.RFC_1123_DATE_TIME.format(z.withZoneSameInstant(ZoneOffset.UTC)) }; for (s in listOf("Thu, 31 Dec 2026 05:05:09 GMT", "Wed, 1 Jul 2026 00:00:00 +0800")) p(s) { ZonedDateTime.parse(s, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant() }
    for (s in listOf("2026-12-31T05:05:09Z", "2026-12-31T05:05:09.123456Z", "2026-12-31T13:05:09+08:00", "2026-12-31", "x", "2026-13-01T00:00:00Z")) { p("I $s") { Instant.parse(s) }; p("O $s") { OffsetDateTime.parse(s).toInstant() }; p("D $s") { LocalDate.parse(s) } }
    for ((s, f) in listOf("202612311305" to "uuuuMMddHHmm", "2026/12/31 13:05" to "yyyy/MM/dd HH:mm[:ss]", "2026/12/31 13:05:09" to "yyyy/MM/dd HH:mm[:ss]", "2026-12-31 13:05:09" to "yyyy-MM-dd HH:mm:ss", "2026/7/3 4:05:06" to "yyyy/M/d H:mm:ss", "20261231130509" to "yyyyMMddHHmmss", "bad" to "yyyyMMdd")) p("P $s") { LocalDateTime.parse(s, DateTimeFormatter.ofPattern(f)) }
    p("ldt") { LocalDateTime.parse("2026-12-31T13:05").toString() + LocalDateTime.parse("2026-12-31T13:05:09.5") + LocalTime.of(23, 50).plusMinutes(20) + LocalTime.MIDNIGHT }
    p("dur") { listOf(Duration.between(Instant.ofEpochMilli(1500), Instant.ofEpochMilli(100)).toMillis(), Duration.parse("PT1H30M5.5S").toMillis(), Duration.parse("P2DT3M").seconds, Duration.ofMillis(-1).seconds, Duration.ofMinutes(90).toHours()) }
    p("adj") { listOf(1, 2, 4, -1).map { LocalDate.of(2026, 11, 5).with(TemporalAdjusters.dayOfWeekInMonth(it, DayOfWeek.THURSDAY)) } }; p("cu") { listOf(ChronoUnit.HOURS, ChronoUnit.MINUTES, ChronoUnit.DAYS).map { it.between(z, z.plusDays(3).minusMinutes(1)) } }; p("bw") { ChronoUnit.DAYS.between(LocalDate.of(2026, 12, 31), LocalDate.of(2024, 2, 29)) }
    for (a in listOf(-7, 7)) p("fl$a") { "${Math.floorMod(a, 3)} ${Math.floorDiv(a, 3)} ${Math.round(a / 2.0)} ${Math.round(a / 2f)} ${Math.IEEEremainder(a * 1.3, 2.0)} ${Math.toRadians(a * 10.0)}" }
    val msg = ByteArray(5000) { (it * 7 % 251).toByte() }; for (n in listOf(0, 1, 55, 56, 64, 5000)) for (a in listOf("SHA-256", "SHA-1")) p("$a $n") { java.security.MessageDigest.getInstance(a).digest(msg.copyOf(n)).joinToString("") { "%02x".format(it) } }
    p("gz") { val b = java.io.ByteArrayOutputStream(); java.util.zip.GZIPOutputStream(b).use { it.write(msg) }; java.util.zip.GZIPInputStream(java.io.ByteArrayInputStream(b.toByteArray())).readBytes().contentEquals(msg) }
    p("defl") { val d = java.util.zip.Deflater(9, true); d.setInput(msg); d.finish(); val b = ByteArray(6000); var n = 0; while (!d.finished()) n += d.deflate(b, n, b.size - n); d.end(); val i = java.util.zip.Inflater(true); i.setInput(b, 0, n); val c = ByteArray(6000); val k = i.inflate(c); "$k ${i.finished()} ${c.copyOf(k).contentEquals(msg)}" }
    p("bb") { val b = java.nio.ByteBuffer.allocate(32).order(java.nio.ByteOrder.LITTLE_ENDIAN); b.putFloat(1.5f).putInt(-7).putShort(300.toShort()); b.asFloatBuffer().put(2.5f); b.flip(); "${b.getFloat()} ${b.getInt()} ${b.getShort()} ${b.remaining()} ${b.capacity()}" }
    p("file") { val f = java.io.File("/tmp/zz_t/a b/c.txt"); f.parentFile!!.mkdirs(); f.writeText("一\n二\r\n三"); val l = f.readLines(); f.appendText("x"); val s = "${f.length()} ${f.exists()} ${f.isFile} ${f.parentFile!!.isDirectory} $l ${f.name} ${f.parentFile!!.list()!!.toList()} ${f.readText().length}"; f.delete(); s + f.exists() }
    p("url") { val u = java.net.URL("https://a.b.c:81/x/y.json?q=1&r=2#z"); "${u.host} ${u.port} ${u.path} ${u.query} ${u.protocol} ${java.net.URL(u, "/k")} ${java.net.URL(u, "k")} ${java.net.URLEncoder.encode("a b+中/~", "UTF-8")} ${java.net.URI("https://me@h/x").userInfo}" }
    p("loc") { listOf("zh-Hant-TW", "zh-HK", "en", "id-ID").map { Locale.forLanguageTag(it).let { l -> l.language + "/" + l.country + "/" + l.toLanguageTag() } } }
    p("sync") { val a = ArrayList<Int>(); val m = Any(); val th = List(4) { k -> Thread { repeat(2000) { synchronized(m) { synchronized(m) { a += k } } } }.also { it.start() } }; th.forEach { it.join() }; a.size }
    p("lru") { val c = java.util.concurrent.ConcurrentHashMap<String, Int>(); c["a"] = 1; c.putIfAbsent("a", 2); c.merge("a", 5) { x, y -> x + y }; c.toString() + c.getOrDefault("q", 9) }
    p("ident") { val a = charArrayOf('x', 'y').concatToString(); val m = java.util.IdentityHashMap<Any, Int>(); m[a] = 1; "${m[a]} ${m.size}" }
    print(o)
}

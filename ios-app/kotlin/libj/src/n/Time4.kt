package java.time.zone
import java.time.*
class ZoneRulesException(m: String) : DateTimeException(m)
class ZoneRules(private val f: (Long) -> Int) { fun getOffset(i: Instant): ZoneOffset = ZoneOffset.ofTotalSeconds(f(i.epochSecond)); fun getOffset(l: LocalDateTime): ZoneOffset = getOffset(l.toInstant(ZoneOffset.ofTotalSeconds(f(l.toEpochSecond(ZoneOffset.UTC))))); fun isDaylightSavings(i: Instant): Boolean = false }

package kotlinx.datetime
internal fun offsetAt_(z: TimeZone, i: Instant): Int = z.offsetAt(i).totalSeconds

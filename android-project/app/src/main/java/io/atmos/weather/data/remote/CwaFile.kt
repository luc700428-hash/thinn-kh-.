package io.atmos.weather.data.remote

import java.io.ByteArrayOutputStream
import java.io.File
import java.net.URL
import javax.net.ssl.HttpsURLConnection

/**
 * A file of the Weather Administration's open data: whole, or only the bytes one needs of it, and nothing at all when
 * it has not changed. The platform answers with a way to its public copy ([CwaSurfaceObservations.MIRROR_HOST]); that
 * way is remembered, so a look costs one short request.
 */
internal class CwaFile(private val source: String, private val limit: Int) {
    /** [same]: nothing new since [tag]. */
    class Answer(val bytes: ByteArray, val tag: String?, val same: Boolean = false)
    /** Where the public copy is. */ @Volatile var mirror: String? = null

    fun read(tag: String? = null, from: Long = -1, until: Long = -1): Answer {
        mirror?.let { known -> if (allowed(known)) runCatching { ask(URL(known), tag, from, until) }.getOrNull()?.let { return it }; mirror = null }
        var url = URL(source)
        repeat(3) { val next = ask(url, tag, from, until, follow = { url = it }); if (next != null) { if (url.host == CwaSurfaceObservations.MIRROR_HOST) mirror = url.toString(); return next } }
        error("CWA observation redirect loop")
    }
    private fun ask(url: URL, tag: String?, from: Long, until: Long, follow: ((URL) -> Unit)? = null): Answer? {
        val c = url.openConnection() as HttpsURLConnection; c.connectTimeout = 6000; c.readTimeout = 10000; c.instanceFollowRedirects = false
        c.setRequestProperty("Accept", "application/json"); if (tag != null) c.setRequestProperty("If-None-Match", tag); if (from >= 0) c.setRequestProperty("Range", "bytes=$from-$until")
        try {
            val code = c.responseCode
            if (code == 304) return Answer(ByteArray(0), tag, same = true)
            if (code in 301..308) { val next = URL(url, c.getHeaderField("Location") ?: error("CWA redirect without location")); check(allowed(next.toString())) { "Unexpected CWA redirect" }; (follow ?: error("Unexpected CWA redirect"))(next); return null }
            check((code == 200 || code == 206) && c.contentLengthLong <= limit) { "HTTP $code" }
            val out = ByteArrayOutputStream(); c.inputStream.use { i -> val b = ByteArray(8192); while (true) { val n = i.read(b); if (n < 0) break; check(out.size() + n <= limit); out.write(b, 0, n) } }
            return Answer(out.toByteArray(), c.getHeaderField("ETag"))
        } finally { c.disconnect() }
    }
    companion object {
        internal fun allowed(address: String) = runCatching { URL(address).let { it.protocol == "https" && it.host == CwaSurfaceObservations.MIRROR_HOST } }.getOrDefault(false)
        private val ID = Regex("\"StationId\"\\s*:\\s*\"([^\"]{1,30})\"")
        /** Where every station stands in the file, in bytes. */
        internal fun places(bytes: ByteArray): Map<String, Int> = ID.findAll(String(bytes, Charsets.ISO_8859_1)).associate { it.groupValues[1] to it.range.first }
        /** The whole entry of station [id] out of a [part] of the file, or null where the part does not hold it. */
        internal fun entry(part: ByteArray, id: String): String? {
            val s = String(part, Charsets.ISO_8859_1); val at = ID.findAll(s).firstOrNull { it.groupValues[1] == id }?.range?.first ?: return null
            val start = s.lastIndexOf('{', at).takeIf { it >= 0 } ?: return null; var depth = 0; var quoted = false; var i = start
            while (i < s.length) { val c = s[i]; if (quoted) { if (c == '\\') i++ else if (c == '"') quoted = false } else when (c) { '"' -> quoted = true; '{' -> depth++; '}' -> if (--depth == 0) return String(part, start, i + 1 - start, Charsets.UTF_8) }; i++ }
            return null
        }
    }
}

/**
 * Single stations out of a [file] that holds hundreds. Where each one stands is noted when the whole file has been
 * loaded, and kept in [index] for the next start of the app; a station then costs 7 KB in place of a megabyte.
 */
internal class CwaParts(private val file: CwaFile, private val index: File) {
    class Place(val id: String, val lat: Double, val lon: Double, val altitude: Double, val at: Int)
    var places: List<Place> = emptyList(); private set
    /** The whole file has been read: [stations] gives id, place and height of those it holds. */
    fun note(bytes: ByteArray, stations: List<Place>, time: Long) {
        val at = CwaFile.places(bytes); places = stations.mapNotNull { p -> at[p.id]?.let { Place(p.id, p.lat, p.lon, p.altitude, it) } }
        runCatching { index.writeText(places.joinToString("\n", prefix = file.mirror.orEmpty() + "\n") { "${it.id}\t${it.lat}\t${it.lon}\t${it.altitude}\t${it.at}" }); index.setLastModified(time) }
    }
    /** What was noted up to three days ago; false when there is nothing. */
    fun ready(time: Long): Boolean {
        if (places.isEmpty() && index.isFile && time - index.lastModified() in 0L..3L * 86_400_000L) runCatching {
            val lines = index.readLines(); if (file.mirror == null) file.mirror = lines.first().takeIf { CwaFile.allowed(it) }
            places = lines.drop(1).mapNotNull { l -> val f = l.split('\t'); if (f.size != 5) null else Place(f[0], f[1].toDouble(), f[2].toDouble(), f[3].toDouble(), f[4].toInt()) }
        }
        return places.isNotEmpty()
    }
    /** The entry of [p] as a file of its own. Throws when the file cannot be reached; null, and everything noted is forgotten, when it is another file by now. */
    fun read(p: Place): String? {
        val part = file.read(from = maxOf(0L, p.at - SLACK), until = p.at + ENTRY + SLACK).bytes
        val entry = CwaFile.entry(part, p.id) ?: return null.also { places = emptyList(); index.delete() }
        return "{\"records\":{\"Station\":[$entry]}}"
    }
    private companion object {
        /** How far a station may have moved since it was noted: one more or one less before it. */ const val SLACK = 2_600L
        const val ENTRY = 2_000L
    }
}

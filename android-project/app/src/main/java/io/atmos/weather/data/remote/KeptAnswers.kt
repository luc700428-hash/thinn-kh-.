package io.atmos.weather.data.remote

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Answers that change a few times a day (a township's forecast, the air of an hour), kept for as long as they are
 * good. The weather is looked at every ten minutes; only what is measured is loaded that often. They lie on
 * disk, because the look with the app closed begins with an empty memory every time.
 */
class KeptAnswers(private val folder: File) {
    private val locks = java.util.concurrent.ConcurrentHashMap<String, Mutex>()
    /** The answer named [key] if it is younger than [keep], or a new one of [ask]; when that fails, the old one for up to [spare]. */
    suspend fun text(key: String, keep: Long, now: Long, spare: Long = 6 * 3_600_000L, ask: suspend () -> String): String = locks.getOrPut(key) { Mutex() }.withLock {
        withContext(Dispatchers.IO) {
            val file = File(folder, name(key)); fun kept(most: Long): String? = file.takeIf { it.isFile && now - it.lastModified() in -60_000L until most }?.let { f -> runCatching { f.readText() }.getOrNull()?.takeIf { it.isNotBlank() } }
            kept(keep)?.let { return@withContext it }
            try { ask().also { save(file, it, now) } }
            catch (cancel: CancellationException) { throw cancel }
            catch (error: Exception) { kept(spare) ?: throw error }
        }
    }
    private fun save(file: File, text: String, now: Long) { runCatching { folder.mkdirs(); val part = File(file.path + ".part"); part.writeText(text); part.setLastModified(now); part.renameTo(file); trim(now) } }
    private fun trim(now: Long) { val all = folder.listFiles() ?: return; if (all.size > 40) all.filter { now - it.lastModified() > 24 * 3_600_000L }.forEach { it.delete() } }
    /** A name a file can have; what was asked for is not told by it. */
    internal fun name(key: String) = java.security.MessageDigest.getInstance("SHA-1").digest(key.toByteArray()).joinToString("") { "%02x".format(it) }
}

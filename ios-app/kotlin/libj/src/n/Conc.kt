@file:Suppress("ALL")
package kotlin.concurrent
fun thread(start: Boolean = true, isDaemon: Boolean = false, name: String? = null, priority: Int = -1, block: () -> Unit): java.lang.Thread = java.lang.Thread(java.lang.Runnable { block() }, name ?: "thread").also { if (start) it.start() }
inline fun <T> java.util.concurrent.locks.ReentrantLock.withLock(f: () -> T): T { lock(); try { return f() } finally { unlock() } }

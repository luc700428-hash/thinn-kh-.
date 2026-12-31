@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)
package java.io
import kotlinx.cinterop.*
import platform.Foundation.*
import platform.posix.*
internal object Clock_ { fun changed(s: stat) = s.st_mtimespec.tv_sec * 1000 + s.st_mtimespec.tv_nsec / 1_000_000; fun touch(p: String, t: Long): Boolean = memScoped { val v = allocArray<timeval>(2); for (i in 0..1) { v[i].tv_sec = t / 1000; v[i].tv_usec = (t % 1000 * 1000).toInt() }; utimes(p, v) == 0 }; fun room(p: String): Long = (NSFileManager.defaultManager.attributesOfFileSystemForPath(p, null)?.get(NSFileSystemFreeSize) as? NSNumber)?.longLongValue ?: 0L }

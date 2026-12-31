@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)
package java.io
import kotlinx.cinterop.*
import platform.posix.*
internal object Clock_ { fun changed(s: stat) = s.st_mtim.tv_sec * 1000 + s.st_mtim.tv_nsec / 1_000_000; fun touch(p: String, t: Long): Boolean = true; fun room(p: String) = 1_000_000_000L }

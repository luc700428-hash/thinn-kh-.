@file:Suppress("ALL")
@file:OptIn(kotlin.experimental.ExperimentalNativeApi::class, kotlinx.cinterop.ExperimentalForeignApi::class)
package kotlin
import kotlin.native.identityHashCode
import kotlinx.cinterop.*
import kotlinx.coroutines.IO
import platform.posix.*
import java.lang.Class as Class_

typealias Volatile = kotlin.concurrent.Volatile
val kotlinx.coroutines.Dispatchers.IO: kotlinx.coroutines.CoroutineDispatcher get() = kotlinx.coroutines.Dispatchers.`IO`
/** One lock an owner may enter again, as every Java object carries one. */
class Monitor_ { private val a = nativeHeap.alloc<pthread_mutex_t>(); internal var users = 0; init { memScoped { val t = alloc<pthread_mutexattr_t>(); pthread_mutexattr_init(t.ptr); pthread_mutexattr_settype(t.ptr, PTHREAD_MUTEX_RECURSIVE.convert()); pthread_mutex_init(a.ptr, t.ptr) } }; fun lock() { pthread_mutex_lock(a.ptr) }; fun unlock() { pthread_mutex_unlock(a.ptr) }; fun tryLock() = pthread_mutex_trylock(a.ptr) == 0; val ptr get() = a.ptr; private val c = kotlin.native.ref.createCleaner(a) { pthread_mutex_destroy(it.ptr); nativeHeap.free(it) } }
class Same_(val o: Any) { private val h = o.identityHashCode(); override fun hashCode() = h; override fun equals(other: Any?) = other is Same_ && other.o === o }
private val gate = Monitor_(); private val inUse = HashMap<Same_, Monitor_>(); private val spare = ArrayList<Monitor_>()
@PublishedApi internal fun enter_(o: Any): Monitor_ { gate.lock(); val k = Same_(o); val m = inUse.getOrPut(k) { spare.removeLastOrNull() ?: Monitor_() }; m.users++; gate.unlock(); m.lock(); return m }
@PublishedApi internal fun leave_(o: Any, m: Monitor_) { m.unlock(); gate.lock(); if (--m.users == 0) { inUse.remove(Same_(o)); if (spare.size < 64) spare.add(m) }; gate.unlock() }
inline fun <R> synchronized(lock: Any, block: () -> R): R { val m = enter_(lock); try { return block() } finally { leave_(lock, m) } }
val <T : Any> T.javaClass: Class_<T> get() = Class_(this::class as kotlin.reflect.KClass<T>)
val <T : Any> kotlin.reflect.KClass<T>.java: Class_<T> get() = Class_(this)
val Throwable.stackTrace: Array<java.lang.StackTraceElement> get() = getStackTrace().map { java.lang.StackTraceElement(it, "", null, 0) }.toTypedArray()
val Throwable.localizedMessage: String? get() = message
fun Long.Companion.valueOf(s: String) = s.toLong()
fun Double.Companion.isNaN(d: Double) = d.isNaN()
typealias Synchronized_ = Unit

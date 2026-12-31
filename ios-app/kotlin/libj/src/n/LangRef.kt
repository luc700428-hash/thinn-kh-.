@file:Suppress("ALL")
@file:OptIn(kotlin.experimental.ExperimentalNativeApi::class)
package java.lang.ref
class WeakReference<T : Any>(v: T?) { private var r: kotlin.native.ref.WeakReference<T>? = v?.let { kotlin.native.ref.WeakReference(it) }; fun get(): T? = r?.get(); fun clear() { r = null } }
typealias SoftReference<T> = WeakReference<T>

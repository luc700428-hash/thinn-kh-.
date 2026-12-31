@file:Suppress("ALL")
package androidx.lifecycle
class LiveData<T>(@kotlin.concurrent.Volatile var value: T) { private val l = ArrayList<Observer<T>>(); fun observeForever(o: Observer<*>) { l += o as Observer<T>; o.onChanged(value) }; fun removeObserver(o: Observer<*>) { l -= o as Observer<T> }; internal fun set(v: T) { value = v; l.toList().forEach { it.onChanged(v) } } }
fun interface Observer<T> { fun onChanged(v: T) }

@file:Suppress("ALL")
package androidx.datastore.preferences.core
open class Preferences { class Key<T>(val name: String); internal val m = LinkedHashMap<String, Any>(); operator fun <T> get(k: Key<T>): T? = m[k.name] as T?; fun contains(k: Key<*>) = k.name in m }
class MutablePreferences : Preferences() { operator fun <T> set(k: Key<T>, v: T) { m[k.name] = v as Any }; fun remove(k: Key<*>) { m.remove(k.name) } }
fun longPreferencesKey(n: String) = Preferences.Key<Long>(n); fun intPreferencesKey(n: String) = Preferences.Key<Int>(n); fun stringPreferencesKey(n: String) = Preferences.Key<String>(n); fun booleanPreferencesKey(n: String) = Preferences.Key<Boolean>(n)

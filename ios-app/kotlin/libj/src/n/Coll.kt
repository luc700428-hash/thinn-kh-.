@file:Suppress("ALL")
package kotlin.collections
fun <K, V> MutableMap<K, V>.computeIfAbsent(k: K, f: (K) -> V): V = this[k] ?: f(k).also { this[k] = it }
fun <K, V> MutableMap<K, V>.computeIfPresent(k: K, f: (K, V) -> V?): V? { val o = this[k] ?: return null; val n = f(k, o); if (n == null) remove(k) else this[k] = n; return n }
fun <K, V> MutableMap<K, V>.compute(k: K, f: (K, V?) -> V?): V? { val n = f(k, this[k]); if (n == null) remove(k) else this[k] = n; return n }
fun <K, V> MutableMap<K, V>.merge(k: K, v: V, f: (V, V) -> V?): V? { val o = this[k]; val n = if (o == null) v else f(o, v); if (n == null) remove(k) else this[k] = n; return n }
fun <K, V> MutableMap<K, V>.putIfAbsent(k: K, v: V): V? { val o = this[k]; if (o == null) this[k] = v; return o }
fun <K, V> Map<K, V>.getOrDefault(k: K, d: V): V = this[k] ?: d
fun <K, V> MutableMap<K, V>.remove(k: K, v: V): Boolean = if (this[k] == v) { remove(k); true } else false
fun <K, V> MutableMap<K, V>.replaceAll(f: (K, V) -> V) { for (e in entries) e.setValue(f(e.key, e.value)) }
fun <T> MutableCollection<T>.removeIf(f: (T) -> Boolean): Boolean { val i = iterator(); var n = false; while (i.hasNext()) if (f(i.next())) { i.remove(); n = true }; return n }
fun <T : Comparable<T>> sortedSetOf(vararg a: T): java.util.TreeSet<T> = java.util.TreeSet<T>().also { it.addAll(a) }
fun <T : Comparable<T>> Iterable<T>.toSortedSet(): java.util.TreeSet<T> = java.util.TreeSet<T>().also { it.addAll(this) }
fun <K : Comparable<K>, V> Map<K, V>.toSortedMap(): Map<K, V> = entries.sortedBy { it.key }.associateTo(LinkedHashMap()) { it.key to it.value }
fun <K, V> Map<K, V>.toSortedMap(c: Comparator<in K>): Map<K, V> = entries.sortedWith { a, b -> c.compare(a.key, b.key) }.associateTo(LinkedHashMap()) { it.key to it.value }
fun <T> Array<T>.stream() = asSequence()
inline fun <T> MutableList<T>.getFirst_() = first()
private inline fun find_(from: Int, to: Int, c: (Int) -> Int): Int { var a = from; var b = to - 1; while (a <= b) { val m = (a + b) ushr 1; val d = c(m); if (d < 0) a = m + 1 else if (d > 0) b = m - 1 else return m }; return -(a + 1) }
fun DoubleArray.binarySearch(v: Double, fromIndex: Int = 0, toIndex: Int = size) = find_(fromIndex, toIndex) { this[it].compareTo(v) }; fun FloatArray.binarySearch(v: Float, fromIndex: Int = 0, toIndex: Int = size) = find_(fromIndex, toIndex) { this[it].compareTo(v) }; fun IntArray.binarySearch(v: Int, fromIndex: Int = 0, toIndex: Int = size) = find_(fromIndex, toIndex) { this[it].compareTo(v) }; fun LongArray.binarySearch(v: Long, fromIndex: Int = 0, toIndex: Int = size) = find_(fromIndex, toIndex) { this[it].compareTo(v) }

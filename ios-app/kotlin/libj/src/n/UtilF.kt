package java.util.function
fun interface Consumer<T> { fun accept(t: T) }; fun interface Supplier<T> { fun get(): T }; fun interface Function<A, B> { fun apply(a: A): B }

@file:Suppress("ALL")
package retrofit2
class HttpException(private val c: Int) : RuntimeException("HTTP $c") { fun code() = c }

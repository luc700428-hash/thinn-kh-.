@file:Suppress("ALL")
package com.google.common.util.concurrent
interface ListenableFuture<T> { fun get(): T; fun addListener(r: () -> Unit, e: java.util.concurrent.Executor) }
class Now<T>(private val v: T) : ListenableFuture<T> { override fun get(): T = v; override fun addListener(r: () -> Unit, e: java.util.concurrent.Executor) = e.execute(java.lang.Runnable { r() }) }

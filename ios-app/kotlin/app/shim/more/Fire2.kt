@file:Suppress("ALL")
package com.google.android.gms.tasks
/** An answer that comes later; here always the one the device can give at once. */
class Task<T>(private val v: T?, private val e: Exception?) { fun addOnSuccessListener(f: (T) -> Unit) = apply { if (e == null) android.compat.Host.onMain { f(v as T) } }; fun addOnFailureListener(f: (Exception) -> Unit) = apply { e?.let { x -> android.compat.Host.onMain { f(x) } } }; fun addOnCompleteListener(f: (Task<T>) -> Unit) = apply { android.compat.Host.onMain { f(this) } }; val isSuccessful get() = e == null; val result: T get() = v as T; val exception get() = e }
fun <T> no(s: String): Task<T> = Task(null, IllegalStateException(s))

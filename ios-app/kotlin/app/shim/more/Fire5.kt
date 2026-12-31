@file:Suppress("ALL")
package com.google.firebase.functions
import com.google.android.gms.tasks.*
class HttpsCallableResult(val data: Any?); class HttpsCallableReference { fun call(m: Any?): Task<HttpsCallableResult> = no("no server") }
class FirebaseFunctions { fun getHttpsCallable(n: String) = HttpsCallableReference(); companion object { fun getInstance(r: String) = FirebaseFunctions() } }

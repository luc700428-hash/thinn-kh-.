@file:Suppress("ALL")
package com.google.firebase.messaging
import com.google.android.gms.tasks.*
class FirebaseMessaging { fun subscribeToTopic(s: String): Task<Unit> = no("no push"); fun unsubscribeFromTopic(s: String): Task<Unit> = no("no push"); val token: Task<String> get() = no("no push"); companion object { fun getInstance() = FirebaseMessaging() } }
abstract class FirebaseMessagingService : android.app.Service() { open fun onNewToken(token: String) {}; open fun onMessageReceived(message: RemoteMessage) {} }
class RemoteMessage(val data: Map<String, String>)

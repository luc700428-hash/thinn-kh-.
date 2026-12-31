@file:Suppress("ALL")
package com.google.firebase
class FirebaseOptions { class Builder { fun setApplicationId(s: String) = this; fun setApiKey(s: String) = this; fun setGcmSenderId(s: String) = this; fun setProjectId(s: String) = this; fun build() = FirebaseOptions() } }
class FirebaseApp { companion object { fun getApps(c: android.content.Context): List<FirebaseApp> = emptyList(); fun initializeApp(c: android.content.Context, o: FirebaseOptions): FirebaseApp = FirebaseApp(); fun initializeApp(c: android.content.Context): FirebaseApp? = null } }

@file:Suppress("ALL")
package com.google.firebase.auth
import com.google.android.gms.tasks.*
class AuthResult; class FirebaseUser; class FirebaseAuth { val currentUser: FirebaseUser? = null; fun signInAnonymously(): Task<AuthResult> = no("no account"); companion object { fun getInstance() = FirebaseAuth() } }

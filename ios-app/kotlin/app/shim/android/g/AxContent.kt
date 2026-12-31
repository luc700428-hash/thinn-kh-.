@file:Suppress("ALL")
package androidx.core.content
import android.content.Context
import android.content.Intent
open class ContextCompat { companion object { const val RECEIVER_NOT_EXPORTED = 4; const val RECEIVER_EXPORTED = 2; fun checkSelfPermission(c: Context, p: String) = c.checkSelfPermission(p); fun getDrawable(c: Context, i: Int) = c.getDrawable(i); fun getMainExecutor(c: Context): java.util.concurrent.Executor = c.mainExecutor; fun startForegroundService(c: Context, i: Intent) { c.startService(i) }; fun getColor(c: Context, i: Int) = c.getColor(i); fun registerReceiver(c: Context, r: android.content.BroadcastReceiver?, f: android.content.IntentFilter, fl: Int) = c.registerReceiver(r, f, fl); fun <T : Any> getSystemService(c: Context, k: java.lang.Class<T>): T? = c.getSystemService(k) } }
open class FileProvider { companion object { fun getUriForFile(c: Context, a: String, f: java.io.File): android.net.Uri = android.compat.Shelf.add(f) } }
inline fun android.content.SharedPreferences.edit(commit: Boolean = false, action: android.content.SharedPreferences.Editor.() -> Unit) { val e = edit(); action(e); if (commit) e.commit() else e.apply() }

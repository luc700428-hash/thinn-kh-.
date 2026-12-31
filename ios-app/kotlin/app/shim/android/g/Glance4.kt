@file:Suppress("ALL")
package androidx.glance.appwidget.state
import android.content.Context
import androidx.datastore.preferences.core.*
import androidx.glance.GlanceId
internal fun kept(id: Int): MutablePreferences { val p = android.compat.Prefs.of("compat_widget_$id"); return MutablePreferences().also { m -> p.all.forEach { (k, v) -> m.m[k] = v as Any } } }
suspend fun <T> getAppWidgetState(c: Context, d: androidx.glance.state.GlanceStateDefinition<T>, id: GlanceId): T = kept((id as androidx.glance.appwidget.Wid).id) as T
suspend fun updateAppWidgetState(c: Context, id: GlanceId, f: suspend (MutablePreferences) -> Unit) { val n = (id as androidx.glance.appwidget.Wid).id; val m = kept(n); f(m); val e = android.compat.Prefs.of("compat_widget_$n").edit(); m.m.forEach { (k, v) -> when (v) { is Long -> e.putLong(k, v); is Int -> e.putInt(k, v); is Boolean -> e.putBoolean(k, v); is Float -> e.putFloat(k, v); else -> e.putString(k, v.toString()) } }; e.apply() }

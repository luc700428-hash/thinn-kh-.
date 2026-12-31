@file:Suppress("ALL")
package android.compat
import android.app.PendingIntent
import android.content.*
import org.json.JSONObject
/** What a tap is to do, as text, so that it still does it after the app was closed. */
object Wire {
    fun write(p: PendingIntent): String { val i = p.intent; val x = JSONObject(); i.extras?.keySet()?.forEach { k -> when (val v = i.extras!!.get(k)) { is Boolean -> x.put(k, "b$v"); is Int -> x.put(k, "i$v"); is Long -> x.put(k, "l$v"); is Float -> x.put(k, "f$v"); is Double -> x.put(k, "d$v"); is CharSequence -> x.put(k, "s$v") } }
        return JSONObject().put("t", p.type).put("r", p.code).put("c", i.component?.className ?: "").put("a", i.action ?: "").put("d", i.data?.toString() ?: "").put("f", i.flags).put("x", x).toString() }
    fun read(s: String): PendingIntent? = runCatching { val o = JSONObject(s); val c = android.app.Application.current; val i = Intent(o.optString("a").ifEmpty { null }); o.optString("d").takeIf { it.isNotEmpty() }?.let { i.setData(android.net.Uri.parse(it)) }; o.optString("c").takeIf { it.isNotEmpty() }?.let { i.setClassName(c, it) }; i.setFlags(o.optInt("f")); val x = o.getJSONObject("x"); x.keys().forEach { k -> val v = x.getString(k); val r = v.drop(1); when (v.first()) { 'b' -> i.putExtra(k, r == "true"); 'i' -> i.putExtra(k, r.toInt()); 'l' -> i.putExtra(k, r.toLong()); 'f' -> i.putExtra(k, r.toFloat()); 'd' -> i.putExtra(k, r.toDouble()); else -> i.putExtra(k, r) } }
        when (o.getInt("t")) { 0 -> PendingIntent.getActivity(c, o.getInt("r"), i, 0); 1 -> PendingIntent.getBroadcast(c, o.getInt("r"), i, 0); else -> PendingIntent.getService(c, o.getInt("r"), i, 0) } }.getOrNull()
    /** A small shelf of taps by name; the oldest go first. */
    class Book(name: String, private val most: Int) { private val p = Prefs.of(name)
        operator fun set(k: String, v: PendingIntent) { put(k, write(v)) }; fun put(k: String, v: String) { if (p.getString(k, null) == v) return; val e = p.edit().putString(k, v); val order = (p.getString("#", "") ?: "").split('\n').filter { it.isNotEmpty() && it != k } + k; order.dropLast(most).forEach { e.remove(it) }; e.putString("#", order.takeLast(most).joinToString("\n")).apply() }
        fun text(k: String) = p.getString(k, null); operator fun get(k: String): PendingIntent? = text(k)?.let(::read); val keys get() = (p.getString("#", "") ?: "").split('\n').filter { it.isNotEmpty() }
        fun remove(k: String) { if (p.contains(k)) p.edit().remove(k).putString("#", keys.filter { it != k }.joinToString("\n")).apply() } }
}

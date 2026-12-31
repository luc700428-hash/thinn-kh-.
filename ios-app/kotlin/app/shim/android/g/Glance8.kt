@file:Suppress("ALL")
package androidx.glance.action
class Action(val i: android.content.Intent?); class ActionParameters
fun androidx.glance.GlanceModifier.clickable(a: Action) = androidx.glance.GlanceModifier(m, a.i).also { if (android.compat.Widgets.keeping && android.compat.Widgets.whole == null) android.compat.Widgets.whole = a.i }

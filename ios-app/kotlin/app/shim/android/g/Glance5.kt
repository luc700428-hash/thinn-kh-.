@file:Suppress("ALL")
package androidx.glance.state
interface GlanceStateDefinition<T>
object PreferencesGlanceStateDefinition : GlanceStateDefinition<androidx.datastore.preferences.core.Preferences>

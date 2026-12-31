@file:Suppress("ALL")
package androidx.glance.appwidget.action
import androidx.glance.action.Action
interface ActionCallback { suspend fun onAction(context: android.content.Context, glanceId: androidx.glance.GlanceId, parameters: androidx.glance.action.ActionParameters) }
fun actionStartActivity(i: android.content.Intent, p: androidx.glance.action.ActionParameters? = null) = Action(i); inline fun <reified T : ActionCallback> actionRunCallback(p: androidx.glance.action.ActionParameters? = null) = Action(null)

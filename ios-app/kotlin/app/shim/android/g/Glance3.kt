@file:Suppress("ALL")
package androidx.glance.appwidget
import android.appwidget.AppWidgetManager
import android.content.Context
import android.os.Bundle
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.*
import androidx.compose.ui.layout.*
import androidx.glance.*
internal class Wid(val id: Int) : GlanceId { override fun equals(other: Any?) = other is Wid && other.id == id; override fun hashCode() = id }
sealed class SizeMode { object Exact : SizeMode(); object Single : SizeMode(); class Responsive(val sizes: Set<DpSize>) : SizeMode() }
val LocalAppWidgetOptions = compositionLocalOf { Bundle() }
abstract class GlanceAppWidget(val errorUiLayout: Int = 0) { open val sizeMode: SizeMode = SizeMode.Single; open val stateDefinition: androidx.glance.state.GlanceStateDefinition<*>? = null; internal var page: (@Composable () -> Unit)? = null; abstract suspend fun provideGlance(context: Context, id: GlanceId); open suspend fun onDelete(context: Context, glanceId: GlanceId) {}; suspend fun update(c: Context, id: GlanceId) = android.compat.Widgets.draw(this, (id as Wid).id)
    /** The widget as a picture, [w] × [h] dp. */
    suspend fun picture(c: Context, id: Int, w: Float, h: Float, density: Float): android.graphics.Bitmap { page = null; val g = Wid(id); kotlinx.coroutines.withTimeoutOrNull(1) { }; try { provideGlance(c, g) } catch (e: Drawn) {}; val p = page ?: return android.graphics.Bitmap.createBitmap(1, 1, android.graphics.Bitmap.Config.ARGB_8888)
        val st = androidx.glance.appwidget.state.kept(id); val o = AppWidgetManager.getInstance(c).getAppWidgetOptions(id)
        return android.compat.Widgets.picture((w * density).toInt(), (h * density).toInt(), density) { CompositionLocalProvider(LocalSize provides DpSize(w.dp, h.dp), LocalGlanceId provides g, LocalState provides st, LocalAppWidgetOptions provides o) { p() } } } }
internal class Drawn : Exception()
suspend fun GlanceAppWidget.provideContent(c: @Composable () -> Unit): Nothing { page = c; throw Drawn() }
@OptIn(ExperimentalGlanceApi::class) suspend fun GlanceAppWidget.compose(c: Context, id: GlanceId? = null, options: Bundle? = null, size: DpSize? = null, state: Any? = null): android.widget.RemoteViews = android.widget.RemoteViews("", 0)
abstract class GlanceAppWidgetReceiver : android.appwidget.AppWidgetProvider() { abstract val glanceAppWidget: GlanceAppWidget }
class GlanceAppWidgetManager(private val c: Context) { fun getAppWidgetId(g: GlanceId) = (g as Wid).id; fun getGlanceIdBy(i: Int): GlanceId = Wid(i); suspend fun <T : GlanceAppWidget> getGlanceIds(k: java.lang.Class<T>): List<GlanceId> = android.compat.Widgets.placed().filter { android.compat.Widgets.widgetOf(it.kind)?.let { w -> w::class.qualifiedName == k.name } == true }.map { Wid(it.id) } }
/** The device rounds the card itself. */ fun GlanceModifier.cornerRadius(d: Dp) = if (android.compat.Widgets.keeping && !android.compat.Widgets.round) this.also { android.compat.Widgets.round = true } else w(Modifier.clip(androidx.compose.foundation.shape.RoundedCornerShape(d)))
@Composable fun AndroidRemoteViews(remoteViews: android.widget.RemoteViews, modifier: GlanceModifier = GlanceModifier.INSTANCE) { var held by remember { mutableStateOf<android.compat.Remote?>(null, neverEqualPolicy()) }; androidx.compose.ui.viewinterop.AndroidView({ c -> android.compat.Remote(c) }, modifier.m.then(Modifier.onGloballyPositioned { val p = it.positionInRoot(); held?.let { r -> r.atX = p.x; r.atY = p.y } })) { held = it; it.show(remoteViews) } }

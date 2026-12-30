package io.atmos.weather.widgets

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.DpSize
import androidx.glance.GlanceId
import androidx.glance.LocalGlanceId
import androidx.glance.LocalSize
import androidx.glance.appwidget.GlanceAppWidgetManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

/**
 * Drawn widget pictures, made away from the main thread.
 *
 * Glance composes every widget on the app's main thread. The picture widgets used to draw their
 * whole bitmap there (the warnings widget's county map took 1.4–1.8 s on a mid-range phone), so
 * whenever a widget refreshed while the app was open, the app froze until it finished. Pictures
 * are now drawn on a background thread: before a session composes ([prepare], for each size the
 * launcher asked for) and again whenever their inputs change ([rememberWidgetPicture]); until a
 * new picture is ready the widget keeps showing the previous one instead of going blank.
 */
internal object WidgetPictures {
    private class Entry(val key: Any, val value: Any)
    private val pictures = ConcurrentHashMap<String, Entry>()
    /** One drawing at a time: the renderers share scratch state (PictureWidgets.buddyAt), and
     *  drawing one after another also keeps memory flat when several widgets refresh together. */
    private val drawing = Any()

    fun slot(id: GlanceId, shown: DpSize): String { val size = WidgetRoom.of(shown).base; return "$id@${size.width.value}x${size.height.value}" }

    fun <T : Any> draw(render: () -> T): T = synchronized(drawing) { render() }

    internal fun has(slot: String, key: Any) = pictures[slot]?.key == key
    @Suppress("UNCHECKED_CAST") internal fun <T : Any> peek(slot: String): T? = pictures[slot]?.value as T?
    internal fun put(slot: String, key: Any, value: Any) { pictures[slot] = Entry(key, value) }

    /** Frees every kept picture (they are redrawn when next needed). */
    fun clear() = pictures.clear()

    /** A picture job: what it depends on (compared to decide whether to redraw) and how to draw it. */
    class Job<T : Any>(val key: Any, val render: () -> T)

    /** Draws the picture for every size of [id] on a background thread, before the session composes. */
    suspend fun <T : Any> prepare(context: Context, id: GlanceId, job: (DpSize) -> Job<T>) {
        val sizes = runCatching { WidgetRoom.bases(context, GlanceAppWidgetManager(context).getAppWidgetId(id)) }.getOrDefault(emptyList())
        withContext(Dispatchers.Default) {
            sizes.forEach { size ->
                val slot = slot(id, size)
                runCatching {
                    val j = job(size)
                    if (!has(slot, j.key)) put(slot, j.key, draw(j.render))
                }
            }
        }
    }
}

/**
 * The picture for this widget size. Returns at once with the newest picture already drawn; when
 * [job]'s key has changed it is redrawn on a background thread and the widget updates when ready.
 * Only if this size has never been drawn at all is it drawn here, so the widget is never empty.
 */
@Composable internal fun <T : Any> rememberWidgetPicture(job: WidgetPictures.Job<T>): T {
    val slot = WidgetPictures.slot(LocalGlanceId.current, LocalSize.current)
    val state = remember(slot) {
        mutableStateOf(WidgetPictures.peek<T>(slot) ?: WidgetPictures.draw(job.render).also { WidgetPictures.put(slot, job.key, it) })
    }
    LaunchedEffect(slot, job.key) {
        if (!WidgetPictures.has(slot, job.key)) {
            val fresh = withContext(Dispatchers.Default) { WidgetPictures.draw(job.render) }
            WidgetPictures.put(slot, job.key, fresh)
            state.value = fresh
        } else {
            WidgetPictures.peek<T>(slot)?.let { if (it !== state.value) state.value = it }
        }
    }
    return state.value
}

package io.atmos.weather.melt

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue

/** Where the strip is and what every page of it shows; the way in for everything that used to have a page of its own. */
@Stable internal class MeltControl {
    /** [far]: the page has to open or travel first. */ class Wish(val card: String, val far: Boolean)
    var open by mutableStateOf(false); /** The page that lies still. */ var subject by mutableStateOf(Subject.DAY); /** Where the strip is on its way to by itself. */ var goal by mutableStateOf<Subject?>(null); var wanted by mutableStateOf<Wish?>(null)
    val seg = mutableStateMapOf<Subject, String>().apply { putAll(FIRST) }
    /** What lies over the island on the rain page: clouds, wind, how thick the rain is drawn. */ var cloud by mutableStateOf(true); var wind by mutableStateOf(false); var thick by mutableFloatStateOf(.85f)
    /** The earthquake that is played, by its own id; null: the newest. */ var quake by mutableStateOf<String?>(null); /** Counts up when it is to be played from the start. */ var replay by mutableStateOf(0); /** The storm that is shown. */ var storm by mutableStateOf<String?>(null)
    /** The canvas, kept between two openings. */ var ui: MeltUi? = null
    /** The canvas for these points; the one from before when it still fits. */ fun canvas(points: MeltPoints, c: android.content.Context): MeltUi = ui?.takeIf { it.points === points } ?: MeltUi(points, c.getSystemService(android.os.PerformanceHintManager::class.java)).also { quit(); ui = it }
    fun quit() { ui?.stage?.quit(); ui = null }
    fun show(s: Subject) = seg[s] ?: FIRST.getValue(s)
    fun pick(s: Subject, to: String) { seg[s] = to }
    fun go(s: Subject, to: String? = null, card: String? = null) { val far = !open || subject != s; if (to != null) seg[s] = to; if (open) { if (subject != s) goal = s } else { subject = s; goal = null }; open = true; wanted = card?.let { Wish(it, far) } }
    /** Follows a way in, written as 「melt:RAIN:near:r-layer」: the page, what it shows, the card. */
    fun follow(way: String) { val w = way.removePrefix("melt:").split(':'); go(Subject.valueOf(w[0]), w.getOrNull(1)?.ifEmpty { null }, w.getOrNull(2)?.ifEmpty { null }) }
    fun close() { open = false; goal = null; wanted = null }
    companion object { val FIRST = mapOf(Subject.DAY to "temp", Subject.RAIN to "isle", Subject.ISLE to "temp", Subject.SAFE to "calm", Subject.SKY to "moon")
        val saver = Saver<MeltControl, List<String>>({ c -> listOf(c.open.toString(), (c.goal ?: c.subject).name) + Subject.entries.map { c.show(it) } + listOf(c.cloud.toString(), c.wind.toString(), c.thick.toString()) }, { l -> MeltControl().apply { open = l[0].toBoolean(); subject = Subject.valueOf(l[1]); Subject.entries.forEachIndexed { i, s -> seg[s] = l[2 + i] }; cloud = l[7].toBoolean(); wind = l[8].toBoolean(); thick = l[9].toFloat() } })
    }
}
@Composable internal fun rememberMeltControl(): MeltControl = rememberSaveable(saver = MeltControl.saver) { MeltControl() }

/** What the pages can ask of the rest of the app. */
internal class MeltActs(/** Opens one of the full pages over the strip, by the names the home page uses. */ val open: (String) -> Unit, val search: () -> Unit, val places: () -> Unit, val report: () -> Unit, val refresh: () -> Unit)

package io.atmos.weather.widgets.game

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import io.atmos.weather.widgets.WeatherBuddyArt
import io.atmos.weather.widgets.game.three.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Small pictures taken in the world itself: what one can wear, the places, the weapons, the beasts. */
internal object Pictures3 { private val kept = object : LruCache<String, Bitmap>(24 * 1024 * 1024) { override fun sizeOf(key: String, value: Bitmap) = value.allocationByteCount }
    fun now(name: String): Bitmap? = kept.get(name)
    fun load(c: android.content.Context, name: String): Bitmap? = kept.get(name) ?: runCatching { c.assets.open("buddy3d/pic/$name.webp").use { BitmapFactory.decodeStream(it) } }.getOrNull()?.also { kept.put(name, it) } }
@Composable internal fun rememberPicture(name: String?): Bitmap? { val c = LocalContext.current; return produceState(name?.let { Pictures3.now(it) }, name) { if (name != null && value == null || name != null && Pictures3.now(name) !== value) value = withContext(Dispatchers.IO) { Pictures3.load(c, name) } }.value }
@Composable internal fun Picture3(name: String?, modifier: Modifier, crop: Boolean = true, dim: Float = 1f) { val b = rememberPicture(name); if (b != null) Image(remember(b) { b.asImageBitmap() }, null, modifier, contentScale = if (crop) ContentScale.Crop else ContentScale.Fit, alpha = dim) else Box(modifier) }

/** The companion's colours: its own, or those of what it is in this weather. [body]: 0 sun, 1 cloud, 2 moon. */
internal fun mateColors(l: Look, body: Int, wet: Boolean): IntArray { fun q(c: Int): Int { return c and 0xFFFFFF }
    return if (l.ownBody) { val a = l[Trait.BODY_HUE]; val b = l[Trait.BODY_RICH]; val c = l[Trait.BODY_LIGHT]; intArrayOf(q(Look.hsl(a, b, c)), q(Look.hsl(a + 6f, b * .8f, (c * 1.12f).coerceAtMost(.95f))), q(Look.hsl(a + 28f, b, c * .82f)), q(Look.hsl(a + 6f, b, (c * 1.08f).coerceAtMost(.92f)))) } else when (body) { 0 -> intArrayOf(0xFFCF66, 0xFFE08A, 0xFF9F5A, 0xFFD16A); 2 -> intArrayOf(0xFFF0BE, 0xFFF0BE, 0x9FB4EE, 0xFFFFFF); else -> if (wet) intArrayOf(0xAFC2DE, 0xD3DEF0, 0xF3C64B, 0xFFFFFF) else intArrayOf(0xF2FAFF, 0xF6FBFF, 0x6DB3E8, 0xFFFFFF) } }
internal fun grownSize(level: Int): Float = Age.of(level).size
/** The companion alone, for the widgets; [kind] is their weather (Q3Resources.Kind). */
internal fun widgetDress(s: BuddySave, kind: String): Dress3 { val body = s.look.form.body(if (kind.startsWith("SUN") || kind == "PARTLY_DAY") 0 else if (kind == "MOON" || kind == "PARTLY_NIGHT") 2 else 1); return s.hero.dress(body = body, colors = mateColors(s.look, body, kind == "RAIN" || kind == "STORM"), mate = s.look.copy(), worn = s.worn.filterKeys { it != Slot.SCENE }.map { it.key.name to it.value }.toMap(), grown = grownSize(s.level)) }
/** Both of them as they look now, for the world. */
internal fun House.cast(look: Look? = null, style: HeroStyle? = null, wear: Map<Slot, String>? = null, armed: Boolean = false): Dress3 { val s = save; val l = look ?: s.look; val h = style ?: s.hero; val k = kind; val body = l.form.body(if (k == WeatherBuddyArt.Kind.SUN) 0 else if (k == WeatherBuddyArt.Kind.MOON) 2 else 1)
    val colors = mateColors(l, body, k == WeatherBuddyArt.Kind.RAIN || k == WeatherBuddyArt.Kind.STORM)
    val charm = Journey.worn(s, GearSlot.CHARM)?.kind?.rarity?.color?.toInt() ?: 0x54D6FF; val worn = (wear ?: s.worn).filterKeys { it != Slot.SCENE }.map { it.key.name to it.value }.toMap()
    return h.dress(charm, Journey.worn(s, GearSlot.ARMOR) != null, if (armed) Journey.worn(s, GearSlot.WEAPON)?.kind?.id ?: "stick" else null, body, colors, l.copy(), worn, Growth.stage(s).size) }
/** Somebody as the world wants them; [body], [colors], [mate] and [worn] are the companion's. */
internal fun HeroStyle.dress(charm: Int = 0x54D6FF, plates: Boolean = false, weapon: String? = null, body: Int = 0, colors: IntArray = IntArray(4), mate: Look = Look(), worn: Map<String, String> = emptyMap(), /** How big it has grown. */ grown: Float = 1f): Dress3 = Dress3(body, colors, mate, worn, mate[Trait.BODY_WIDE] * grown, mate[Trait.BODY_TALL] * grown, mate[Trait.HANDS] * grown, mate[Trait.FEET] * grown, colors(charm), look.copy(), rear, 0xFF000000.toInt() or hairInk, cape, plates, weapon, tall * look[Trait.BODY_TALL], form(), hat.ifEmpty { null }, glasses.ifEmpty { null })

/** Tells a world where it is and who is in it, whenever that changes. */
@Composable internal fun House.fill(w: Base3, place: String? = null, armed: Boolean = false, look: Look? = null, style: HeroStyle? = null, wear: Map<Slot, String>? = null, tick: Int = 0, dark: Boolean? = null, air: Sky? = null) { val s = save; val where = place ?: s.worn[Slot.SCENE] ?: "weather"; val k = kind; val n = dark ?: night; val y = air ?: sky; remember(w, where, n, y) { w.place = where; w.night = n; w.sky = y; w.knock = { k, f -> knock(k, f) }; w.stepped = { wet, f -> step(where, wet, f) }; 0 }; remember(w, tick, k, s.worn.toMap(), s.trip.gear.size, armed, look, style, wear) { w.dress = cast(look, style, wear, armed); 0 } }

/** The world on the page; the place's picture lies over it until it moves. */
@Composable internal fun Stage(world: Base3, modifier: Modifier, running: Boolean = true, onStage: (Engine3.Stage) -> Unit = {}) = Box(modifier) { WorldView(world, Modifier.fillMaxSize(), running, onStage) { Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF9CCBF0), Color(0xFF8DB86A))))); Picture3("place_" + Weather3.place(world.place, world.sky), Modifier.fillMaxSize()) } }

/** A finger that turns the view; what is thrown goes on turning for a while. */
internal fun Modifier.orbit(w: Stage3World, free: Boolean): Modifier = pointerInput(w, free) { detectDragGestures(onDragEnd = { w.lookX = 0f; w.lookY = 0f }) { c, d -> w.orbit -= d.x / size.width * 3.4f; if (free) w.orbitUp = (w.orbitUp + d.y / size.height * .9f).coerceIn(-.16f, .55f); w.lookX = (c.position.x / size.width * 2f - 1f).coerceIn(-1f, 1f); w.lookY = (c.position.y / size.height * 2f - 1f).coerceIn(-1f, 1f) } }

package io.atmos.weather.widgets

import android.content.Context
import android.content.Intent
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.Preferences
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.AndroidRemoteViews
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.LocalAppWidgetOptions
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.state.getAppWidgetState
import androidx.glance.currentState
import androidx.glance.layout.Box
import androidx.glance.layout.fillMaxSize
import androidx.glance.state.PreferencesGlanceStateDefinition
import io.atmos.weather.MainActivity
import io.atmos.weather.R
import io.atmos.weather.alerts.WarningCountyAtlas
import io.atmos.weather.ui.tr
import io.atmos.weather.widgets.CardShare.share
import io.atmos.weather.widgets.CardShare.show
import io.atmos.weather.ui.locale
import kotlin.math.abs

/**
 * The r89 widgets: one clean card each (white, dark, weather sky or clear, see [CardTheme]) with a
 * big temperature, 體感, the colour pill and the coming hours or days, and a Q character that is
 * always moving (an AnimatedVectorDrawable the launcher runs by itself) and answers a tap with one
 * of six reactions. Clock, date, alarm countdown and warning badges stay live launcher views.
 *
 * Every widget keeps its receiver, so widgets already on a home screen simply take the new look.
 */
abstract class CardWidget internal constructor(private val kind: CardKind) : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact
    override val stateDefinition = PreferencesGlanceStateDefinition

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val atlas = if (kind == CardKind.ALERT) runCatching { WarningCountyAtlas.load(context) }.getOrNull() else null
        val revision0 = runCatching { getAppWidgetState<Preferences>(context, PreferencesGlanceStateDefinition, id)[WidgetSync.VIEW_REVISION] }.getOrNull() ?: 0L
        val data0 = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { OpticalWidgetData.read(context) }
        val locked0 = runCatching {
            val wid = androidx.glance.appwidget.GlanceAppWidgetManager(context).getAppWidgetId(id)
            android.appwidget.AppWidgetManager.getInstance(context).getAppWidgetOptions(wid)
                .getInt(android.appwidget.AppWidgetManager.OPTION_APPWIDGET_HOST_CATEGORY, 1) == android.appwidget.AppWidgetProviderInfo.WIDGET_CATEGORY_KEYGUARD
        }.getOrDefault(false)
        WidgetPictures.prepare(context, id) { size -> cardJob(context, kind, shown(context, data0, locked0), revision0, size, atlas) }
        provideContent {
            val revision = currentState<Preferences>()[WidgetSync.VIEW_REVISION] ?: 0L
            val size = LocalSize.current
            val raw = remember(revision, size) { if (revision == revision0) data0 else OpticalWidgetData.read(context) }
            CardWidgetContent(context, kind, raw, revision, size, atlas)
        }
    }
}

/** On the lock screen (or always, as chosen in 小工具進階自訂) alarm and to-do titles stay private. */
private fun shown(context: Context, raw: OpticalWidgetData, locked: Boolean) = WidgetCustom.private(raw, WidgetCustom.read(context), locked)

@Composable internal fun CardWidgetContent(context: Context, kind: CardKind, raw: OpticalWidgetData, revision: Long, size: DpSize, atlas: WarningCountyAtlas?) {
    val custom = WidgetCustom.read(context)
    val locked = LocalAppWidgetOptions.current.getInt(android.appwidget.AppWidgetManager.OPTION_APPWIDGET_HOST_CATEGORY, 1) ==
        android.appwidget.AppWidgetProviderInfo.WIDGET_CATEGORY_KEYGUARD
    val data = shown(context, raw, locked)
    val picture = rememberWidgetPicture(cardJob(context, kind, data, revision, size, atlas))
    val reaction = BuddyMood.reaction(context)
    val motion = widgetMotion(context)
    val room = WidgetRoom.of(size)
    // The tap says which widget it was: that one answers first.
    val glance = androidx.glance.LocalGlanceId.current; val widgetId = remember(glance) { runCatching { androidx.glance.appwidget.GlanceAppWidgetManager(context).getAppWidgetId(glance) }.getOrDefault(0) }
    val remote = remember(picture, reaction, motion, custom, data, room, widgetId) { cardRemote(context, data, picture, reaction, motion, custom, room, widgetId) }
    Box(GlanceModifier.fillMaxSize().cornerRadius(picture.corner.dp)
        .clickable(actionStartActivity(cardTap(context, kind, data, custom)))) {
        AndroidRemoteViews(remote, GlanceModifier.fillMaxSize())
    }
}

/** Where a tap on the card goes: the chosen place, the earthquake centre for a quake, alarms from the clock. */
internal fun cardTap(context: Context, kind: CardKind, d: OpticalWidgetData, custom: WidgetCustom.Settings): Intent =
    (if (custom.tap != WidgetCustom.Tap.APP) WidgetCustom.tapIntent(context, custom) else Intent(context, MainActivity::class.java)).apply {
        if (d.event?.kind == WidgetEvent.Kind.EEW || d.event?.kind == WidgetEvent.Kind.QUAKE) putExtra("open_earthquake_center", true)
        if (kind == CardKind.CLOCK) putExtra("open_weather_alarms", true)
    }

/** The card picture is drawn off the main thread (see [WidgetPictures]); the key lists everything it shows. */
internal fun cardJob(context: Context, kind: CardKind, data: OpticalWidgetData, revision: Long, shown: DpSize, atlas: WarningCountyAtlas?): WidgetPictures.Job<CardPicture> {
    // Every step of one announced size shows the same picture.
    val size = WidgetRoom.of(shown).base
    val theme = CardTheme.read(context)
    val dark = CardTheme.systemDark(context)
    val custom = WidgetCustom.read(context)
    val density = context.resources.displayMetrics.density
    val key = listOf("card", kind, revision, size.width.value, size.height.value, density, io.atmos.weather.ui.I18n.current.code, theme, dark, custom,
        widgetPlace(context), io.atmos.weather.ui.Temp.fahrenheit, data, atlas != null, CardOptions.of(context, custom))
    return WidgetPictures.Job(key) { cardPicture(context, kind, data, size.width.value, size.height.value, atlas) }
}

/** Draws one card (also used by tests and previews). */
internal fun cardPicture(context: Context, kind: CardKind, data: OpticalWidgetData, wDp: Float, hDp: Float, atlas: WarningCountyAtlas? = null): CardPicture {
    val theme = CardTheme.read(context)
    val colors = CardTheme.colors(theme, CardTheme.systemDark(context), data.condition, data.day)
    val corner = WidgetCustom.cornerDp(WidgetCustom.read(context), wDp, hDp)
    val custom = WidgetCustom.read(context)
    return CardPainter.paint(context, kind, CardData.read(context, data), wDp, hDp, colors, corner, theme.buddy, atlas, opts = CardOptions.of(context, custom))
}

/** The card picture plus the launcher's live views on top of it. */
internal fun cardRemote(context: Context, d: OpticalWidgetData, pic: CardPicture, reaction: String?, motion: Boolean,
                        custom: WidgetCustom.Settings = WidgetCustom.read(context), room: WidgetRoom.Room? = null, widgetId: Int = 0): RemoteViews =
    RemoteViews(context.packageName, R.layout.widget_card).apply {
        val dip = TypedValue.COMPLEX_UNIT_DIP
        // Picture, clock, date, badge and buddy are shares of the card: they stay where they belong however large the launcher
        // makes it. Only the warning's words and the stand-in character's reply are set in dp, by this factor.
        val f = room?.scale ?: 1f
        val wide = pic.wide; val high = pic.high
        CardShare.boundless(pic.bitmap, context)
        if (pic.back != null) {
            setImageViewBitmap(R.id.card_back, pic.back); setViewVisibility(R.id.card_back, View.VISIBLE)
            setViewOutlinePreferredRadius(R.id.card_back, pic.corner, dip)
        } else setViewVisibility(R.id.card_back, View.GONE)
        setImageViewBitmap(R.id.card_bg, pic.bitmap)
        setContentDescription(R.id.card_bg, pic.description)
        fun at(slot: CardShare.Slot, x: Float, y: Float, w: Float, h: Float) { show(slot, true); share(slot, android.graphics.RectF(x, y, x + w, y + h), wide, high) }
        for (slot in listOf(CardShare.TIME, CardShare.DATE, CardShare.COUNTDOWN, CardShare.BADGE, CardShare.BUDDY)) show(slot, false)
        pic.time?.let { spot ->
            val id = if (pic.shadow) R.id.card_time_shadow else R.id.card_time
            at(CardShare.TIME, spot.x, spot.y, wide - spot.x, CardShare.line("08:08", spot.font, "sans-serif-light"))
            setViewVisibility(id, View.VISIBLE); setViewVisibility(if (pic.shadow) R.id.card_time else R.id.card_time_shadow, View.GONE); setTextColor(id, spot.color)
            when (custom.clock) {
                WidgetCustom.Clock.H12 -> { setCharSequence(id, "setFormat12Hour", "h:mm"); setCharSequence(id, "setFormat24Hour", "h:mm") }
                WidgetCustom.Clock.H24 -> { setCharSequence(id, "setFormat12Hour", "HH:mm"); setCharSequence(id, "setFormat24Hour", "HH:mm") }
                WidgetCustom.Clock.SYSTEM -> { setCharSequence(id, "setFormat12Hour", "h:mm"); setCharSequence(id, "setFormat24Hour", "HH:mm") }
            }
            setContentDescription(id, tr("目前時間，依手機時鐘自動更新"))
        }
        pic.date?.takeIf { custom.showDate }?.let { spot ->
            val id = if (pic.shadow) R.id.card_date_shadow else R.id.card_date
            val pattern = android.text.format.DateFormat.getBestDateTimePattern(io.atmos.weather.ui.I18n.locale, "MMMdEEE")
            val today = runCatching { java.time.LocalDate.now().format(java.time.format.DateTimeFormatter.ofPattern(pattern, io.atmos.weather.ui.I18n.locale)) }.getOrDefault("1月1日 週五")
            at(CardShare.DATE, spot.x, spot.y, wide - spot.x, CardShare.line(today, spot.font, "sans-serif-medium")); setViewVisibility(id, View.VISIBLE); setViewVisibility(if (pic.shadow) R.id.card_date else R.id.card_date_shadow, View.GONE)
            setCharSequence(id, "setFormat12Hour", pattern); setCharSequence(id, "setFormat24Hour", pattern)
            setTextColor(id, spot.color)
        }
        pic.countdown?.let { spot ->
            d.alarmAt?.let { alarm -> WidgetPresentationRules.countdownBase(alarm, System.currentTimeMillis(), android.os.SystemClock.elapsedRealtime()) }?.let { base ->
                at(CardShare.COUNTDOWN, spot.x, spot.y, wide - spot.x, CardShare.line("08:08:08", spot.font, "sans-serif-medium"))
                setChronometer(R.id.card_countdown, base, null, true); setChronometerCountDown(R.id.card_countdown, true)
                setTextColor(R.id.card_countdown, spot.color)
            }
        }
        removeAllViews(R.id.card_badge)
        pic.badge?.takeIf { d.events.isNotEmpty() }?.let { place -> val spot = place.times(f)
            at(CardShare.BADGE, place.x, place.y, place.w, place.h)
            addView(R.id.card_badge, eventBadge(context, d, WidgetRegion(WidgetRegion.Kind.TEXT, spot.x, spot.y, spot.w, spot.h, d.event?.title ?: "", spot.font), motion))
        }
        removeAllViews(R.id.card_buddy)
        pic.buddy?.let { place -> val spot = place.times(f); val stand = BuddyPlace(place, wide, high)
            at(CardShare.BUDDY, place.x, place.y, place.w, place.h)
            if (quakeBull(d)) {
                // r142: during an earthquake warning, and for half an hour after a new earthquake report,
                // the buddy becomes the quake bull (地牛) again. The r89 cards had dropped it: only the old
                // buddy scene drew it, and no widget on a home screen uses that scene any more.
                // A tap goes to the card, which opens the earthquake centre.
                addView(R.id.card_buddy, bullRemote(context, d, motion))
                setContentDescription(R.id.card_buddy, tr(if (d.events.any { it.kind == WidgetEvent.Kind.EEW }) "地震速報中 · 地牛" else "最新地震報告 · 地牛"))
                return@let
            }
            val entry = Q3Resources.of(io.atmos.weather.widgets.game.BuddyGame.peek(context).look.form.drawn(pic.buddyKind), palette(pic))
            // 26.1.008: the companion from the game, as it was shaped there; the drawn one only until its pictures are made.
            addView(R.id.card_buddy, buddyRemote(context, pic.buddyKind, entry, reaction, motion, spot.w, spot.x - SPEECH_EDGE * f, pic.bitmap.byteCount * 2L, f, stand))
            share(CardShare.BUDDY, stand.region, wide, high)
            // r142: the tap carries this buddy's reactions, so the receiver can show one at once.
            setOnClickPendingIntent(R.id.card_buddy, BuddyPatInstant.q3Pat(context, entry.reactions, place.w, motion, place.x, pic.buddyKind, widgetId, stand))
            setContentDescription(R.id.card_buddy, tr("天氣夥伴，輕點摸摸頭"))
        }
    }

private fun palette(pic: CardPicture) = pic.palette

/** An earthquake warning, or an earthquake report from the last half hour, is showing on the widgets. */
internal fun quakeBull(d: OpticalWidgetData): Boolean =
    d.events.any { it.kind == WidgetEvent.Kind.EEW || it.kind == WidgetEvent.Kind.QUAKE }

/** The game's companion, or the drawn character where its pictures are not there yet: everything it does and says stays the same. */
internal fun buddyRemote(context: Context, kind: Q3Resources.Kind, entry: Q3Resources.Entry, reaction: String?, motion: Boolean, sideDp: Float, roomDp: Float = 0f, other: Long = 0L, f: Float = 1f,
                         place: BuddyPlace = BuddyPlace.alone(sideDp / f, roomDp / f)): RemoteViews {
    val act = if (reaction == null || !motion) null else Q3Resources.Reaction.entries[entry.reactions.indexOf(q3Pick(context, entry.reactions)).coerceAtLeast(0)].name
    // [f]: how much larger or smaller the card is offered than it was painted. Everything is worked out for the painted size, so one picture and one bubble serve every step.
    val side = sideDp / f; val room = roomDp / f
    val down = if (reaction == null || side < 60f) 0f else Speech.of(tr(reaction), side, room).down
    val said = if (reaction == null) null else bubbleFor(context, reaction, side, room, place)
    val own = BuddyFrames.remote(context, kind, act, motion, side, down, other, reaction != null, place, said?.second) ?: return q3Remote(context, entry, reaction, motion, sideDp, roomDp, (place.wide - place.box.x - place.box.w - 2f) * f)
    return if (said == null) own else own.apply { telling(said, place) }
}

/** The Q character: idle animation, one of six tap reactions (with a reply when there is room), or standing still. */
internal fun q3Remote(context: Context, entry: Q3Resources.Entry, reaction: String?, motion: Boolean, sideDp: Float, roomDp: Float = 0f, rightDp: Float = 1000f): RemoteViews {
    if (!motion) return RemoteViews(context.packageName, R.layout.widget_q3_still).apply { setImageViewResource(R.id.q3_still, entry.still) }
    if (reaction == null) return RemoteViews(context.packageName, entry.idle)
    return q3ReactionRemote(context, q3Pick(context, entry.reactions), reaction, sideDp, roomDp, rightDp)
}

/**
 * The act the buddy plays: the one its feelings chose ([BuddyActs]), else one picked from the pat
 * (hop, spin, hearts, laugh, wave or shy), the same for every redraw of one pat.
 */
internal fun q3Pick(context: Context, reactions: IntArray): Int {
    val act = BuddyActs.current(context)
    if (act in reactions.indices) return reactions[act]
    return reactions[abs((BuddyMood.reactionSeed(context) / 997L).toInt()) % minOf(reactions.size, 6)]
}

/**
 * Where the reply goes, in dp, for a buddy [side] wide with [room] free to its left: the words' size,
 * how far it reaches to the left of the buddy, and how much the buddy steps down for it.
 */
internal data class Speech(val font: Float, val lines: Int, val reach: Float, val height: Float, val down: Float) {
    companion object {
        private const val SIDES = 19f
        /**
         * The whole catchphrase, beside or above the face and never over it (2026-12-22: two lines hid
         * the eyes). One line when it can be read at 11 dp or more, using the room at the left; else two.
         */
        fun of(words: String, side: Float, room: Float): Speech {
            val units = words.sumOf { if (it.code >= 0x2e80) 1.0 else .60 }.toFloat().coerceAtLeast(1f)
            val most = side + room.coerceIn(0f, side * 1.3f)
            val one = ((most - SIDES) / units).coerceAtMost(13.5f); val lines = if (one >= 11f) 1 else 2
            val font = if (lines == 1) one else ((most - SIDES) * 1.72f / units).coerceIn(9f, 13f)
            val width = (if (lines == 1) units * font else minOf(units * font, most - SIDES)) + SIDES
            val height = lines * font * 1.33f + 6f
            // Every character leaves the upper eighth of its place empty; the reply may use that.
            return Speech(font, lines, (width - side).coerceIn(0f, most - side), height, ((height - side * .12f) / .88f).coerceIn(0f, side * .55f))
        }
    }
}

/**
 * One reaction of the Q character, with the reply above it when there is room. The reply may reach out
 * of the buddy's own place, up to [roomDp] to the left.
 */
internal fun q3ReactionRemote(context: Context, layout: Int, reaction: String, sideDp: Float, roomDp: Float = 0f, rightDp: Float = 1000f): RemoteViews =
    RemoteViews(context.packageName, layout).apply { saying(context, reaction, sideDp, roomDp, rightDp) }

/** Puts the reply over whoever stands there; [rightDp]: how far the card goes on to the right of it. */
internal fun RemoteViews.saying(context: Context, reaction: String, sideDp: Float, roomDp: Float, rightDp: Float = 1000f) {
        if (sideDp >= 60f) {
            val words = tr(reaction); val s = Speech.of(words, sideDp, roomDp); val px = context.resources.displayMetrics.density
            setTextViewText(R.id.q3_say, words)
            setTextViewTextSize(R.id.q3_say, TypedValue.COMPLEX_UNIT_DIP, s.font)
            setInt(R.id.q3_say, "setMaxLines", s.lines)
            setViewVisibility(R.id.q3_say, View.VISIBLE)
            // The buddy stays where it stood, a little smaller, its head just under the words.
            setViewPadding(R.id.q3_actor, 0, (s.down * px).toInt(), 0, 0)
            // Margins below zero let the reply be wider than the buddy's place, its right end kept over the buddy.
            if (s.reach > .5f) {
                // On a small card the end of the sentence was cut off at the edge.
                val right = (s.reach * .25f).coerceAtMost(rightDp.coerceAtLeast(0f))
                setViewLayoutMargin(R.id.q3_say, RemoteViews.MARGIN_LEFT, right - s.reach, TypedValue.COMPLEX_UNIT_DIP)
                setViewLayoutMargin(R.id.q3_say, RemoteViews.MARGIN_RIGHT, -right, TypedValue.COMPLEX_UNIT_DIP)
            }
        }
    }

/** The reply of the filmed companion, and where on the card it goes: over the middle of the companion, reaching out to the left when it is wider than its place. */
internal fun bubbleFor(context: Context, reaction: String, side: Float, room: Float, place: BuddyPlace): Pair<android.graphics.Bitmap, android.graphics.RectF>? {
    val words = tr(reaction).trim(); if (side < 60f || words.isEmpty()) return null
    val s = Speech.of(words, side, room); val px = context.resources.displayMetrics.density; val b = bubbleOf(words, s, side + s.reach, px); val w = b.width / px; val h = b.height / px
    val x = place.box.x + if (w <= side) (side - w) / 2 else -s.reach * .75f - (w - side - s.reach) / 2
    val left = x.coerceIn(0f, (place.wide - w).coerceAtLeast(0f))
    return b to android.graphics.RectF(left, place.box.y, left + w, place.box.y + h)
}

/** Bubble and words in one picture, so that neither is ever there without the other. */
internal fun RemoteViews.telling(said: Pair<android.graphics.Bitmap, android.graphics.RectF>, place: BuddyPlace) {
    place.hold(said.second)
    setImageViewBitmap(R.id.buddy3_say, said.first); share(CardShare.WORDS, place.inside(said.second), place.region.width(), place.region.height())
    setViewVisibility(R.id.buddy3_say, View.VISIBLE)
}
/**
 * The last few bubbles. A card is sent in up to sixteen sizes: painted anew for each, the bubbles alone weighed a third of
 * what a widget may, the phone refused it, and the lighter one sent in its place did not speak (2026-12-30).
 */
private val bubbles = object : LinkedHashMap<List<Any>, android.graphics.Bitmap>(8, .75f, true) { override fun removeEldestEntry(e: MutableMap.MutableEntry<List<Any>, android.graphics.Bitmap>?) = size > 6 }
internal fun bubbleOf(words: String, s: Speech, mostDp: Float, px: Float): android.graphics.Bitmap = synchronized(bubbles) { bubbles.getOrPut(listOf(words, s, mostDp, px)) { bubble(words, s, mostDp, px) } }
internal fun bubble(words: String, s: Speech, mostDp: Float, px: Float): android.graphics.Bitmap {
    val p = android.text.TextPaint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { textSize = s.font * px; color = 0xFF2B2F38.toInt(); typeface = android.graphics.Typeface.DEFAULT_BOLD }
    val inner = ((mostDp - 16f) * px).toInt().coerceAtLeast(1); if (s.lines == 1) { val wide = p.measureText(words); if (wide > inner) p.textSize *= inner / wide }
    fun lay(w: Int) = android.text.StaticLayout.Builder.obtain(words, 0, words.length, p, w).setAlignment(android.text.Layout.Alignment.ALIGN_CENTER).setMaxLines(s.lines).setEllipsize(android.text.TextUtils.TruncateAt.END).setIncludePad(false).build()
    val first = lay(kotlin.math.ceil(p.measureText(words)).toInt().coerceIn(1, inner) + 1); val w = first.width + (16f * px).toInt(); val h = first.height + (6f * px).toInt()
    return android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888).also { b -> val c = android.graphics.Canvas(b); val r = android.graphics.RectF(px / 2, px / 2, w - px / 2, h - px / 2); val q = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG); val round = minOf(h / 2f, 12f * px)
        q.color = 0xF2FFFFFF.toInt(); c.drawRoundRect(r, round, round, q); q.style = android.graphics.Paint.Style.STROKE; q.strokeWidth = px; q.color = 0x1F000000; c.drawRoundRect(r, round, round, q); c.translate(8f * px, 3f * px); first.draw(c) }
}

/** The reply keeps this far from the card's edge. */
internal const val SPEECH_EDGE = 6f

class ThinnAirWidget : CardWidget(CardKind.AIR)
class ThinnAirWidgetReceiver : SyncedWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = ThinnAirWidget() }

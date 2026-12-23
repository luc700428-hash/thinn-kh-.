package io.atmos.weather.widgets

import android.content.Context
import io.atmos.weather.R
import io.atmos.weather.domain.model.WeatherCondition
import java.time.Instant
import java.time.ZoneId
import kotlin.math.exp

/**
 * 心情引擎 — the Q buddy's feelings, kept on the phone. Three needs move slowly like a small pet's:
 * 開心 (happiness) fades when nobody visits and rises with each pat, 精神 (energy) follows the day
 * (sleepy late at night, lively in the morning), 親密 (affection) grows with care and is never lost
 * quickly. The weather and warnings colour the moment (wet and gloomy in rain, flushed in heat,
 * frightened during an earthquake warning), and the face, a small sign and a line of speech follow.
 */
object BuddyMood {
    enum class Face(val label: String, val drawable: Int) {
        LOVE("好幸福", R.drawable.buddy_mood_love), HAPPY("開心", R.drawable.buddy_mood_happy), EXCITED("好興奮", R.drawable.buddy_mood_excited),
        CALM("悠閒", 0), SLEEPY("想睡覺", R.drawable.buddy_mood_sleepy), LONELY("有點寂寞", R.drawable.buddy_mood_lonely),
        SAD("悶悶的", R.drawable.buddy_mood_sad), HOT("好熱", R.drawable.buddy_mood_hot), COLD("好冷", R.drawable.buddy_mood_cold),
        SCARED("好害怕", R.drawable.buddy_mood_scared),
    }

    data class State(val happy: Float = 70f, val energy: Float = 70f, val affection: Float = 30f,
                     val lastPet: Long = 0L, val lastVisit: Long = 0L, val petsToday: Int = 0, val day: Long = 0L, val updated: Long = 0L)

    /** What the weather is doing, as far as the buddy cares. */
    data class Weather(val condition: WeatherCondition?, val temperatureC: Double?, val alarm: Boolean = false, val quake: Boolean = false)

    private const val FILE = "thinn_buddy_mood"

    fun read(ctx: Context): State = ctx.getSharedPreferences(FILE, 0).let { p ->
        State(p.getFloat("happy", 70f), p.getFloat("energy", 70f), p.getFloat("affection", 30f), p.getLong("last_pet", 0L),
            p.getLong("last_visit", 0L), p.getInt("pets_today", 0), p.getLong("day", 0L), p.getLong("updated", 0L))
    }

    /** As when they first met: the game has begun again. */
    fun anew(ctx: Context) = write(ctx, State())
    private fun write(ctx: Context, s: State) {
        ctx.getSharedPreferences(FILE, 0).edit().putFloat("happy", s.happy).putFloat("energy", s.energy).putFloat("affection", s.affection)
            .putLong("last_pet", s.lastPet).putLong("last_visit", s.lastVisit).putInt("pets_today", s.petsToday).putLong("day", s.day)
            .putLong("updated", s.updated).apply()
    }

    /** Lets time pass: happiness drifts down while alone, energy follows the clock. */
    fun advance(s: State, now: Long, zone: ZoneId = ZoneId.systemDefault()): State {
        val hours = if (s.updated == 0L) 0f else ((now - s.updated) / 3_600_000f).coerceIn(0f, 24f * 14)
        val alone = if (s.lastVisit == 0L && s.lastPet == 0L) 0f else ((now - maxOf(s.lastVisit, s.lastPet)) / 3_600_000f)
        // Content for a few hours, then missing you a little more each hour (never below 15).
        val decay = if (alone > 6f) hours * 1.6f else hours * .3f
        val happy = (s.happy - decay).coerceIn(15f, 100f)
        val hour = Instant.ofEpochMilli(now).atZone(zone).hour
        val target = when (hour) { in 6..10 -> 85f; in 11..15 -> 75f; in 16..20 -> 70f; in 21..23 -> 45f; else -> 25f }
        val energy = s.energy + (target - s.energy) * (1f - exp(-hours / 2f))
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate().toEpochDay()
        return s.copy(happy = happy, energy = energy.coerceIn(0f, 100f), petsToday = if (today != s.day) 0 else s.petsToday, day = today, updated = now)
    }

    /** A pat (tap on the widget, a stroke in the app). Returns what the buddy says back. */
    fun pet(ctx: Context, now: Long = System.currentTimeMillis()): String {
        val s = advance(read(ctx), now)
        val quick = now - s.lastPet < 4000
        // Pats count for less after the twentieth of the day: affection is earned over days.
        val worth = if (s.petsToday < 20) 1f else .25f
        val next = s.copy(happy = (s.happy + 9f * worth).coerceAtMost(100f), affection = (s.affection + 2.2f * worth).coerceAtMost(100f),
            energy = (s.energy + 2f).coerceAtMost(100f), lastPet = now, petsToday = s.petsToday + 1)
        write(ctx, next)
        return when {
            quick && next.petsToday % 5 == 0 -> "好癢～哈哈哈！"
            next.affection > 80 -> listOf("最喜歡你了！", "再摸一下嘛～", "有你在真好").random()
            next.happy > 85 -> listOf("嘿嘿～", "好舒服！", "開心！").random()
            else -> listOf("謝謝你摸摸我", "嗯～", "陪我玩！").random()
        }
    }

    /** Things to do together in 我的 Q 版夥伴, beyond a pat. */
    enum class Care { FEED, PLAY, SLEEP, WAKE, HUG, TICKLE }

    /** It slept not long ago: more of it does nothing for now. */
    fun rested(ctx: Context, now: Long = System.currentTimeMillis()): Boolean { val last = ctx.getSharedPreferences(FILE, 0).getLong("last_sleep", 0L); return last in 1..now && now - last < 4 * 3_600_000L }

    /** Feed, play, tuck in, wake, hug or tickle. Each moves the needs a little; returns the reply. */
    fun care(ctx: Context, what: Care, now: Long = System.currentTimeMillis()): String {
        val s = advance(read(ctx), now)
        val tired = s.energy < 30; val sleepless = what == Care.SLEEP && rested(ctx, now)
        val next = when (what) {
            Care.FEED -> s.copy(happy = s.happy + 6f, energy = s.energy + 12f, affection = s.affection + 1f)
            Care.PLAY -> s.copy(happy = s.happy + (if (tired) 2f else 12f), energy = s.energy - 8f, affection = s.affection + 1.5f)
            // Rest is had by sleeping, not by being tucked in again and again: once in a while, and then no more.
            Care.SLEEP -> if (rested(ctx, now)) s else s.copy(energy = s.energy + 25f, happy = s.happy + 2f).also { ctx.getSharedPreferences(FILE, 0).edit().putLong("last_sleep", now).apply() }
            Care.WAKE -> s
            Care.HUG -> s.copy(happy = s.happy + 8f, affection = s.affection + 3f)
            Care.TICKLE -> s.copy(happy = s.happy + 5f)
        }.let { it.copy(happy = it.happy.coerceIn(0f, 100f), energy = it.energy.coerceIn(0f, 100f), affection = it.affection.coerceIn(0f, 100f),
            lastPet = now) }
        write(ctx, next)
        return when (what) {
            Care.FEED -> listOf("好好吃！", "嚼嚼嚼～", "還有嗎？", "謝謝招待！").random()
            Care.PLAY -> if (tired) "好累…想休息了" else listOf("接到了！", "再一次！", "好好玩～").random()
            Care.SLEEP -> if (sleepless) "剛剛才睡過，現在一點都不睏。" else "晚安…Zzz"
            Care.WAKE -> listOf("早安！", "嗯…我醒了", "睡飽了！").random()
            Care.HUG -> listOf("抱抱～好溫暖", "最喜歡你了", "不要放開我").random()
            Care.TICKLE -> listOf("好癢～哈哈哈！", "不要啦～", "哈哈停不下來").random()
        }
    }

    /** How long the hop, hearts and reply last on the widget once they are shown. */
    const val REACTION_MS = 3200L

    /** r142: a pat still shows if the widget redraw comes this late (WorkManager can be slow to start). */
    const val SHOW_WITHIN_MS = 20_000L

    /** While the pat's own redraw is under way every widget keeps the reaction (see [holdReaction]). */
    private const val HELD = Long.MAX_VALUE

    fun startReaction(ctx: Context, line: String, now: Long = System.currentTimeMillis()) {
        ctx.getSharedPreferences(FILE, 0).edit().putString("react_line", line).putLong("react_at", now)
            .putLong("react_until", now + REACTION_MS).putBoolean("react_shown", false).apply()
    }

    /**
     * The reply while the buddy is still reacting to a pat, else null.
     *
     * Before r142 the 3.2 s were counted from the tap, but the widgets are redrawn by WorkManager,
     * which can take longer than that to start and to draw all eight widgets; by then the reaction was
     * already over, so a tap showed nothing and the buddy never answered. Now the reaction lasts
     * 3.2 s from the moment a widget first shows it (or from the end of the pat's redraw).
     */
    fun reaction(ctx: Context, now: Long = System.currentTimeMillis()): String? {
        val p = ctx.getSharedPreferences(FILE, 0)
        val line = p.getString("react_line", null) ?: return null
        val at = p.getLong("react_at", 0L)
        val until = p.getLong("react_until", 0L)
        if (until == HELD) return if (now - at in 0..60_000L) line else null
        if (until > 0L && !p.getBoolean("react_shown", true) && now - at in 0..SHOW_WITHIN_MS) {
            p.edit().putBoolean("react_shown", true).putLong("react_until", now + REACTION_MS).apply()
            return line
        }
        return if (now < until && until - now <= REACTION_MS) line else null
    }

    /** The pat's redraw starts: every widget drawn until [releaseReaction] shows the reaction. */
    fun holdReaction(ctx: Context, now: Long = System.currentTimeMillis()): Boolean {
        val p = ctx.getSharedPreferences(FILE, 0)
        val shown = p.getBoolean("react_shown", true)
        val at = p.getLong("react_at", 0L)
        val until = p.getLong("react_until", 0L)
        val pending = (!shown && until > 0L && now - at in 0..SHOW_WITHIN_MS) || (until != HELD && now < until)
        if (!pending || p.getString("react_line", null) == null) return false
        p.edit().putBoolean("react_shown", true).putLong("react_until", HELD).commit()
        return true
    }

    /** The pat's redraw is done: the reaction lasts [REACTION_MS] more from now. */
    fun releaseReaction(ctx: Context, now: Long = System.currentTimeMillis()) {
        val p = ctx.getSharedPreferences(FILE, 0)
        if (p.getLong("react_until", 0L) == HELD) p.edit().putLong("react_until", now + REACTION_MS).commit()
    }

    /** How long until the reaction is over (0 when there is none). */
    fun reactionLeft(ctx: Context, now: Long = System.currentTimeMillis()): Long {
        val p = ctx.getSharedPreferences(FILE, 0)
        val at = p.getLong("react_at", 0L)
        val until = p.getLong("react_until", 0L)
        return when {
            p.getString("react_line", null) == null -> 0L
            until == HELD -> if (now - at in 0..60_000L) 1_000L else 0L
            !p.getBoolean("react_shown", true) && until > 0L && now - at in 0..SHOW_WITHIN_MS -> REACTION_MS
            else -> (until - now).coerceIn(0L, REACTION_MS)
        }
    }

    /** Picks which of the six reactions this pat plays (the same for every redraw of one pat). */
    fun reactionSeed(ctx: Context): Long = ctx.getSharedPreferences(FILE, 0).let { p -> p.getLong("react_at", 0L).takeIf { it > 0L } ?: p.getLong("react_until", 0L) }

    /** Opening the app counts as a visit. */
    fun visit(ctx: Context, now: Long = System.currentTimeMillis()) {
        val s = advance(read(ctx), now)
        val missed = s.lastVisit > 0 && now - s.lastVisit > 12 * 3_600_000L
        write(ctx, s.copy(lastVisit = now, happy = (s.happy + if (missed) 12f else 3f).coerceAtMost(100f)))
    }

    /** The face for this moment. Warnings and weather come first, then needs, then affection. */
    fun face(s: State, w: Weather, now: Long = System.currentTimeMillis()): Face {
        val petJustNow = now - s.lastPet < 90_000
        return when {
            w.quake || w.alarm -> Face.SCARED
            petJustNow && s.affection > 60 -> Face.LOVE
            petJustNow -> Face.HAPPY
            s.energy < 35 -> Face.SLEEPY
            (w.temperatureC ?: 22.0) >= 33 -> Face.HOT
            (w.temperatureC ?: 22.0) <= 12 -> Face.COLD
            w.condition == WeatherCondition.THUNDERSTORM -> Face.SCARED
            w.condition == WeatherCondition.RAIN && s.happy < 60 -> Face.SAD
            s.happy < 35 -> Face.LONELY
            s.happy > 85 && s.energy > 70 -> Face.EXCITED
            s.happy > 65 -> Face.HAPPY
            else -> Face.CALM
        }
    }

    /** One line of speech for the face, in the buddy's own voice. */
    fun line(f: Face, w: Weather, seed: Int = 0): String {
        val pick = { list: List<String> -> list[Math.floorMod(seed, list.size)] }
        return when (f) {
            Face.SCARED -> if (w.quake) "地在搖！先躲好、保護頭部" else if (w.alarm) "有警報，出門小心" else "打雷了…抱抱我"
            Face.LOVE -> pick(listOf("最喜歡你了", "再摸摸我～", "被你摸好幸福"))
            Face.HAPPY -> pick(listOf("今天也一起加油！", "嘿嘿，心情很好", "陪你看天氣～"))
            Face.EXCITED -> pick(listOf("天氣好好，出去走走！", "我好有精神！", "一起出門吧！"))
            Face.SLEEPY -> pick(listOf("好睏…晚安", "Zzz…", "該睡覺囉"))
            Face.LONELY -> pick(listOf("好久沒摸摸我了…", "你在忙嗎？", "點我一下嘛"))
            Face.SAD -> pick(listOf("下雨天，心情濕濕的", "記得帶傘喔", "雨聲好吵…"))
            Face.HOT -> pick(listOf("好熱！記得補水", "要融化了…", "防曬做了嗎？"))
            Face.COLD -> pick(listOf("好冷，多穿一件！", "抖抖抖…", "喝杯熱的吧"))
            Face.CALM -> pick(listOf("今天平平安安", "慢慢來就好", "我在這裡陪你"))
        }
    }

    /** The current state after time has passed (saved, so widgets and the app agree). */
    fun now(ctx: Context, now: Long = System.currentTimeMillis()): State = advance(read(ctx), now).also { write(ctx, it) }
}

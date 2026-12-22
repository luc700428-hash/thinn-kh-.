package io.atmos.weather.widgets

import android.content.Context
import io.atmos.weather.domain.model.WeatherCondition
import io.atmos.weather.haptics.HapticSignatures
import io.atmos.weather.haptics.HapticSignatures.Beat

/**
 * r148: what the widget's Q character does when it is touched, or now and then by itself, and what
 * it says while doing it. Asked for on 2026-12-22: more life, feelings that show, and the year's
 * catchphrases with the matching moves (看我浪子踢球 and it really kicks a ball; 67 and both hands go
 * up and down).
 *
 * The feelings come from [BuddyMood] (開心, 精神, 親密 and the weather): an excited buddy shows off
 * (kicks, headers, 67), a content one chats and waves, a sleepy one yawns, a lonely one is shy and
 * wants a cuddle. The same act is not played twice in a row. Each act is one of the character's
 * animations ([Q3Resources.Reaction], drawn by tools/generate_q3_characters.py).
 */
object BuddyActs {
    enum class Feeling { SHOW_OFF, CHEERFUL, CALM, SLEEPY, LONELY, UNEASY }

    /** The catchphrase that goes with each act (several for the classic ones). */
    internal fun lines(act: Q3Resources.Reaction, feeling: Feeling): List<String> = when (act) {
        Q3Resources.Reaction.KICK -> listOf("看我浪子踢球！", "射門！", "這球很頂！")
        Q3Resources.Reaction.SIX_SEVEN -> listOf("67～67～", "Six Seven！")
        Q3Resources.Reaction.HAT_TRICK -> listOf("帽子戲法！", "連進三球！")
        Q3Resources.Reaction.YBSG -> listOf("YBSG！太扯了吧", "也太扯了吧！", "好扯！", "這也太 Peak 了")
        Q3Resources.Reaction.LIU_YOU_KAN -> listOf("留友看～", "先留言卡位", "推推 +1")
        Q3Resources.Reaction.YAWN -> listOf("哈～好睏", "想睡覺了…", "電量剩 1%…")
        Q3Resources.Reaction.AURA -> listOf("Aura 拉滿！", "氣場全開", "今天很有 Aura")
        Q3Resources.Reaction.CHILL -> listOf("好 Chill～", "放鬆一下", "喝杯珍奶先")
        Q3Resources.Reaction.SNEAKY -> listOf("偷感很重…", "噓～偷偷的", "沒人看到吧")
        Q3Resources.Reaction.OPEN_MIND -> listOf("格局打開！", "整個打開", "心胸放寬～")
        Q3Resources.Reaction.STUDY -> listOf("嚴肅學習", "我將嚴肅學習之", "筆記做起來")
        Q3Resources.Reaction.HOT -> listOf("熱甲扣八！", "熱到融化…", "快開冷氣！")
        Q3Resources.Reaction.COOL -> listOf("真冰涼！", "透心涼～", "這口太讚")
        Q3Resources.Reaction.HOME_RUN -> listOf("全壘打！", "這球出去了！", "轟出去啦！")
        Q3Resources.Reaction.LIFT -> listOf("練起來！", "再一下！", "今天練胸")
        Q3Resources.Reaction.POPCORN -> listOf("坐等後續", "先吃爆米花", "這集好看")
        Q3Resources.Reaction.COINS -> listOf("發財啦！", "財富自由！", "錢錢來～")
        Q3Resources.Reaction.HEARTS -> if (feeling == Feeling.LONELY) listOf("你終於來了！", "好想你喔") else listOf("最喜歡你了！", "有你在真好", "情緒價值拉滿")
        Q3Resources.Reaction.SHY -> if (feeling == Feeling.LONELY) listOf("抱抱我…", "不要走嘛") else listOf("好害羞～", "嘿嘿～")
        Q3Resources.Reaction.LAUGH -> listOf("好癢～哈哈哈！", "哈哈停不下來", "笑死")
        Q3Resources.Reaction.WAVE -> if (feeling == Feeling.LONELY) listOf("歡回！", "你終於來了！") else listOf("嗨～", "歡回！", "哈囉哈囉")
        Q3Resources.Reaction.SPIN -> listOf("轉圈圈～", "開心！", "我很可以")
        Q3Resources.Reaction.HOP -> listOf("嗯～", "好舒服！", "確實～")
    }

    /** The acts that fit a feeling, the more typical ones listed more than once. */
    internal fun pool(feeling: Feeling, temperatureC: Int? = null): List<Q3Resources.Reaction> {
        val base = when (feeling) {
            Feeling.SHOW_OFF -> listOf(Q3Resources.Reaction.KICK, Q3Resources.Reaction.KICK, Q3Resources.Reaction.SIX_SEVEN, Q3Resources.Reaction.SIX_SEVEN, Q3Resources.Reaction.HAT_TRICK, Q3Resources.Reaction.HOME_RUN, Q3Resources.Reaction.HOME_RUN, Q3Resources.Reaction.LIFT, Q3Resources.Reaction.AURA, Q3Resources.Reaction.AURA, Q3Resources.Reaction.COINS, Q3Resources.Reaction.YBSG, Q3Resources.Reaction.OPEN_MIND, Q3Resources.Reaction.SPIN, Q3Resources.Reaction.LAUGH)
            Feeling.CHEERFUL -> listOf(Q3Resources.Reaction.SIX_SEVEN, Q3Resources.Reaction.KICK, Q3Resources.Reaction.LIU_YOU_KAN, Q3Resources.Reaction.YBSG, Q3Resources.Reaction.AURA, Q3Resources.Reaction.OPEN_MIND, Q3Resources.Reaction.CHILL, Q3Resources.Reaction.HEARTS, Q3Resources.Reaction.WAVE, Q3Resources.Reaction.HAT_TRICK, Q3Resources.Reaction.SNEAKY, Q3Resources.Reaction.HOME_RUN, Q3Resources.Reaction.LIFT, Q3Resources.Reaction.POPCORN, Q3Resources.Reaction.COINS, Q3Resources.Reaction.STUDY)
            Feeling.CALM -> listOf(Q3Resources.Reaction.CHILL, Q3Resources.Reaction.CHILL, Q3Resources.Reaction.LIU_YOU_KAN, Q3Resources.Reaction.POPCORN, Q3Resources.Reaction.POPCORN, Q3Resources.Reaction.STUDY, Q3Resources.Reaction.STUDY, Q3Resources.Reaction.SNEAKY, Q3Resources.Reaction.WAVE, Q3Resources.Reaction.SIX_SEVEN, Q3Resources.Reaction.SHY)
            Feeling.SLEEPY -> listOf(Q3Resources.Reaction.YAWN, Q3Resources.Reaction.YAWN, Q3Resources.Reaction.YAWN, Q3Resources.Reaction.CHILL, Q3Resources.Reaction.SHY)
            Feeling.LONELY -> listOf(Q3Resources.Reaction.SHY, Q3Resources.Reaction.HEARTS, Q3Resources.Reaction.HEARTS, Q3Resources.Reaction.WAVE, Q3Resources.Reaction.SNEAKY)
            Feeling.UNEASY -> listOf(Q3Resources.Reaction.SHY, Q3Resources.Reaction.SNEAKY, Q3Resources.Reaction.YBSG)
        }
        // On a hot day it fans itself and asks for something cold, whatever its mood (not when frightened).
        val hot = temperatureC != null && temperatureC >= 30 && feeling != Feeling.UNEASY
        return if (hot) base + List(maxOf(1, base.size / 5)) { Q3Resources.Reaction.HOT } + List(maxOf(1, base.size / 5)) { Q3Resources.Reaction.COOL } else base
    }

    /** The temperature the widgets show, when there is one. */
    internal fun temperature(ctx: Context): Int? = ctx.getSharedPreferences("weather_cache", 0).let { p -> if (p.contains("widget_temp")) p.getInt("widget_temp", 20) else null }

    /**
     * 26.1: the rhythm felt while an act plays, beat by beat like its animation (the kick winds up
     * and lands, 67 goes left-right, three headers then the hat). Delays are from the beat before.
     */
    internal fun rhythm(act: Q3Resources.Reaction): List<HapticSignatures.Beat> = with(HapticSignatures) {
        when (act) {
            Q3Resources.Reaction.KICK -> listOf(Beat(RISE, .6f, 380), Beat(THUD, 1f, 40), Beat(CLICK, .8f, 20))
            Q3Resources.Reaction.SIX_SEVEN -> List(7) { Beat(if (it % 2 == 0) CLICK else TICK, if (it % 2 == 0) .9f else .7f, 260) }
            Q3Resources.Reaction.HAT_TRICK -> listOf(Beat(CLICK, .7f, 320), Beat(CLICK, .85f, 370), Beat(CLICK, 1f, 370), Beat(THUD, 1f, 840))
            Q3Resources.Reaction.HOME_RUN -> listOf(Beat(RISE, .7f, 800), Beat(CLICK, 1f, 20), Beat(THUD, 1f, 30))
            Q3Resources.Reaction.LIFT -> listOf(Beat(THUD, .8f, 640), Beat(THUD, .9f, 700), Beat(THUD, 1f, 700))
            Q3Resources.Reaction.YBSG -> listOf(Beat(RISE, .6f, 200), Beat(THUD, 1f, 480), Beat(CLICK, 1f, 300), Beat(CLICK, 1f, 90))
            Q3Resources.Reaction.COINS -> List(6) { Beat(TICK, .5f + .08f * it, if (it == 0) 500 else 130) } + Beat(CLICK, 1f, 120)
            Q3Resources.Reaction.AURA -> listOf(Beat(CLICK, 1f, 700), Beat(SLOW, .5f, 220), Beat(CLICK, .7f, 40))
            Q3Resources.Reaction.OPEN_MIND -> listOf(Beat(RISE, .7f, 420), Beat(THUD, .9f, 60))
            Q3Resources.Reaction.POPCORN -> List(3) { Beat(TICK, .8f, if (it == 0) 560 else 580) }
            Q3Resources.Reaction.COOL -> listOf(Beat(TICK, .5f, 650)) + List(6) { Beat(LOW, .9f - .1f * it, if (it == 0) 650 else 60) }
            Q3Resources.Reaction.LIU_YOU_KAN -> List(4) { Beat(TICK, .55f, if (it == 0) 600 else 180) } + Beat(CLICK, 1f, 500)
            Q3Resources.Reaction.SNEAKY -> List(5) { Beat(LOW, .7f, 260) }
            Q3Resources.Reaction.HEARTS -> listOf(Beat(LOW, .8f, 200), Beat(CLICK, .6f, 110), Beat(LOW, .8f, 480), Beat(CLICK, .6f, 110))
            Q3Resources.Reaction.LAUGH -> List(5) { Beat(TICK, .8f, 150) }
            else -> listOf(Beat(TICK, .7f, 200), Beat(CLICK, .6f, 120))
        }
    }

    /** [rhythm] at its moments in the animation. */
    internal fun score(act: Q3Resources.Reaction): List<HapticSignatures.Cue> {
        var at = 0
        return rhythm(act).map { at += it.delayMs; HapticSignatures.Cue(at, it.primitive, it.scale) }
    }

    fun feeling(s: BuddyMood.State, w: BuddyMood.Weather?, now: Long = System.currentTimeMillis()): Feeling {
        val face = BuddyMood.face(s, w ?: BuddyMood.Weather(null, null), now)
        return when {
            face == BuddyMood.Face.SCARED -> Feeling.UNEASY
            s.energy < 30 || face == BuddyMood.Face.SLEEPY -> Feeling.SLEEPY
            s.happy < 35 -> Feeling.LONELY
            s.happy > 80 && s.energy > 60 -> Feeling.SHOW_OFF
            s.happy > 55 -> Feeling.CHEERFUL
            w?.condition == WeatherCondition.RAIN || w?.condition == WeatherCondition.THUNDERSTORM -> Feeling.CALM
            else -> Feeling.CALM
        }
    }

    /** Picks an act for [feeling] (never [last] again when there is a choice) and its line. */
    internal fun choose(feeling: Feeling, seed: Long, last: Int = -1, temperatureC: Int? = null): Pair<Q3Resources.Reaction, String> {
        val pool = pool(feeling, temperatureC)
        var h = seed * -0x61c8864680b583ebL; h = h xor (h ushr 29)
        val start = Math.floorMod(h, pool.size.toLong()).toInt()
        val act = (0 until pool.size).map { pool[(start + it) % pool.size] }.firstOrNull { it.ordinal != last } ?: pool[start]
        val words = lines(act, feeling)
        return act to words[Math.floorMod(h ushr 7, words.size.toLong()).toInt()]
    }

    private const val FILE = "thinn_buddy_mood"
    private const val ACT = "react_act"
    private const val LAST = "last_act"
    private const val CHATTED = "chatted_at"
    private const val ACT_AT = "react_act_at"

    /** Remembers which act the coming reaction plays, so every widget plays the same one. */
    internal fun remember(ctx: Context, act: Q3Resources.Reaction, now: Long = System.currentTimeMillis()) {
        ctx.getSharedPreferences(FILE, 0).edit().putInt(ACT, act.ordinal).putInt(LAST, act.ordinal).putLong(ACT_AT, now).apply()
    }

    /**
     * The act of the reaction under way (an index into a character's reactions), or -1 when the
     * reaction was started some other way (then the widget picks one as before).
     */
    fun current(ctx: Context): Int {
        val p = ctx.getSharedPreferences(FILE, 0)
        val at = p.getLong(ACT_AT, 0L); val react = p.getLong("react_at", 0L)
        return if (at > 0L && kotlin.math.abs(react - at) < 10_000L) p.getInt(ACT, -1) else -1
    }

    fun last(ctx: Context): Int = ctx.getSharedPreferences(FILE, 0).getInt(LAST, -1)

    /**
     * A pat on the widget: the buddy is petted (its needs move as before) and answers with an act
     * that fits how it feels. Returns the line it says.
     */
    fun pat(ctx: Context, now: Long = System.currentTimeMillis()): String {
        val plain = BuddyMood.pet(ctx, now)
        val s = BuddyMood.now(ctx)
        // Tickled by quick pats: it laughs, as it always has.
        if (plain.startsWith("好癢")) { remember(ctx, Q3Resources.Reaction.LAUGH, now); return plain }
        val (act, line) = choose(feeling(s, null, now), now / 997L + s.petsToday, last(ctx), temperature(ctx))
        remember(ctx, act, now)
        return line
    }

    /**
     * Now and then, when the widgets are redrawn with new weather, the buddy does something on its
     * own: at most once every 40 minutes, never at night, more often when it is lively. Returns true
     * when it started an act (the caller's redraw shows it, a settle redraw follows).
     */
    fun chatter(ctx: Context, w: BuddyMood.Weather?, now: Long = System.currentTimeMillis(), roll: Double = Math.random()): Boolean {
        val p = ctx.getSharedPreferences(FILE, 0)
        if (now - p.getLong(CHATTED, 0L) < 40 * 60_000L) return false
        val hour = java.time.Instant.ofEpochMilli(now).atZone(java.time.ZoneId.systemDefault()).hour
        if (hour < 7 || hour >= 23) return false
        if (BuddyMood.reaction(ctx, now) != null) return false
        val s = BuddyMood.now(ctx)
        val feeling = feeling(s, w, now)
        val chance = when (feeling) { Feeling.SHOW_OFF -> .6; Feeling.CHEERFUL -> .45; Feeling.CALM -> .3; Feeling.SLEEPY -> .25; Feeling.LONELY -> .35; Feeling.UNEASY -> .15 }
        if (roll >= chance) return false
        val (act, line) = choose(feeling, now / 1009L, last(ctx), temperature(ctx))
        p.edit().putLong(CHATTED, now).apply()
        remember(ctx, act, now)
        BuddyMood.startReaction(ctx, line, now)
        return true
    }
}

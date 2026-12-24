package io.atmos.weather.widgets.game

import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.ZoneId
import kotlin.random.Random

/** Something that turns up unannounced and is gone after an hour or so. [goal] times [key] while it lasts earns its present; [key] "": a stall one can buy from once. [skies]: only in that weather. */
internal enum class Surprise(val label: String, val tale: String, val task: String, val key: String, val goal: Int, val color: Long, val skies: Set<Sky> = emptySet()) {
    METEORS("流星掉下來了", "先接到的先許願。", "接住 {n} 顆星星", "star", 15, 0xFF5B6BFF), STALL("旅行商人", "他背著一個很大的箱子，只停一下子。", "用 {n} 金幣換一份禮物", "", 160, 0xFFB8742E), STRAY("迷路的怪獸", "它不是來打架的，只是找不到路。", "打敗 {n} 隻怪獸", "beast", 2, 0xFFE05A4A),
    RAINBOW("彩虹出現了", "跑快一點，也許能走到底。", "散步 {n} 次", "walk", 1, 0xFF2FA8C8), PICNIC("臨時野餐會", "有人鋪好了墊子，還缺你們兩個。", "餵食 {n} 次", "feed", 2, 0xFFE8903A), PARTY("雲朵派對", "音樂是風放的。", "玩 {n} 場小遊戲", "game", 2, 0xFFD45FD0),
    BUBBLES("泡泡風", "整條街都是泡泡，連郵差也滑倒了。", "洗澡 {n} 次", "bath", 1, 0xFF38A9E0), BALLS("球滿天飛", "不知道是誰把整袋球倒出來。", "玩球 {n} 次", "ball", 2, 0xFFEF5B4C), WELL("會唱歌的井", "今天它唱的是你的名字。", "遇到 {n} 次奇遇", "event", 1, 0xFF7A5CE0), CHOIR("路燈合唱團", "它們只在有人聽的時候唱。", "抱抱 {n} 次", "hug", 3, 0xFFE0508A),
    RAINMAN("雨中的信差", "他的信都濕了，字卻更清楚。", "散步 {n} 次", "walk", 1, 0xFF3F7FD0, setOf(Sky.RAIN)), THUNDER("打雷音樂會", "雲在上面敲鼓，下面的人負責鼓掌。", "抱抱 {n} 次", "hug", 3, 0xFF6A56C8, setOf(Sky.STORM)), FLAKE("第一片雪", "它落得很慢，像在找一個人。", "抱抱 {n} 次", "hug", 3, 0xFF4FA3D8, setOf(Sky.SNOW)), PRINTS("霧裡的腳印", "腳印走到一半，就往天上去了。", "打敗 {n} 隻怪獸", "beast", 1, 0xFF6F8A9E, setOf(Sky.FOG)), KITES("風箏日", "風今天力氣很大，心情很好。", "玩球 {n} 次", "ball", 2, 0xFF3FAE86, setOf(Sky.SAND));
    val byWeather: Boolean get() = skies.isNotEmpty()
}
/** One of them at one time: [key] is the same for everybody who looks at that moment. */
internal class Live(val what: Surprise, val key: String, val from: Long, val until: Long) { fun left(now: Long): Int = ((until - now + 59_999) / 60_000).toInt().coerceAtLeast(0) }
/** What a whole week is about: the things that count, and how much. */
internal class Theme(val label: String, val tale: String, val counts: Map<String, Int>)
internal class Rung(val at: Int, val coins: Int = 0, val tickets: Int = 0, val hearts: Int = 0)

internal class LiveSave { var key = ""; var from = 0; var done = ""; var week = 0L; var points = 0; var day = 0L; var today = 0; var rungs = 0
    fun json() = JSONObject().apply { put("key", key); put("from", from); put("done", done); put("week", week); put("points", points); put("day", day); put("today", today); put("rungs", rungs) }
    companion object { fun from(o: JSONObject?) = LiveSave().apply { if (o == null) return@apply; key = o.optString("key"); from = o.optInt("from"); done = o.optString("done"); week = o.optLong("week"); points = o.optInt("points").coerceAtLeast(0); day = o.optLong("day"); today = o.optInt("today"); rungs = o.optInt("rungs").coerceIn(0, Happenings.rungs.size) } } }

/**
 * 不定時活動 and the week's theme. The times of the surprises come out of the date alone, so they are the
 * same on every phone and need no server; rain, snow, fog, storm and strong wind bring their own.
 */
internal object Happenings {
    private const val PART = 3 * 3_600_000L; const val DAILY = 70
    val rungs = listOf(Rung(20, coins = 60), Rung(60, hearts = 1), Rung(120, tickets = 1), Rung(200, coins = 120, hearts = 1), Rung(300, tickets = 2, hearts = 2))
    val themes = listOf(Theme("散步週", "這個星期，路自己會變長。", mapOf("walk" to 10, "lesson" to 3)), Theme("美食週", "每一口都要慢慢吃。", mapOf("feed" to 4, "harvest" to 8, "lesson" to 3)), Theme("勇者週", "怕也沒關係，走過去就是了。", mapOf("beast" to 5, "boss" to 15, "lesson" to 3)), Theme("遊戲週", "贏了開心，輸了也開心。", mapOf("game" to 6, "ball" to 3, "lesson" to 3)),
        Theme("泡泡週", "洗乾淨，抱起來更香。", mapOf("bath" to 10, "hug" to 3, "lesson" to 3)), Theme("求知週", "問題比答案可愛。", mapOf("lesson" to 9, "event" to 6)), Theme("園丁週", "種下去的時候，花已經開了一半。", mapOf("plant" to 6, "water" to 3, "harvest" to 10, "lesson" to 3)), Theme("夢想週", "先睡著，才會到。", mapOf("dream" to 12, "sleep" to 8, "lesson" to 3)))
    fun week(day: Long): Long = Math.floorDiv(day - 4, 7L)
    /** Days until the next theme. */
    fun daysLeft(day: Long): Int = (7 - Math.floorMod(day - 4, 7L)).toInt()
    fun theme(day: Long): Theme = themes[Math.floorMod(week(day) * 3, themes.size.toLong()).toInt()]

    /** What is on right now. In each three hours from six in the morning one may turn up, at any minute, for 50 to 110 minutes. */
    fun now(at: Long, sky: Sky, zone: ZoneId = ZoneId.systemDefault()): Live? {
        val date = Instant.ofEpochMilli(at).atZone(zone).toLocalDate(); val start = date.atStartOfDay(zone).toInstant().toEpochMilli(); val day = date.toEpochDay(); val part = ((at - start) / PART).toInt()
        // One that began late in the part before may still be on.
        for (p in listOf(part, part - 1)) if (p >= 2) one(day, p, start)?.let { if (at in it.from until it.until) return it }
        val by = Surprise.entries.firstOrNull { sky in it.skies } ?: return null
        return Live(by, "w$day-$part-${by.name}", start + part * PART, start + (part + 1) * PART)
    }
    private fun one(day: Long, part: Int, start: Long): Live? { val r = Random(day * 1_000_003L + part * 97L + 11L); if (r.nextInt(100) >= 76) return null; val from = start + part * PART + r.nextInt(150) * 60_000L; val any = Surprise.entries.filter { !it.byWeather }
        val first = Random(day * 31L + 7L).nextInt(any.size); return Live(any[(first + part * 3) % any.size], "s$day-$part", from, from + (50 + r.nextInt(61)) * 60_000L) }

    /** Takes note of what is on, so that only what is done from now on counts. */
    fun notice(s: BuddySave, at: Long, sky: Sky): Live? { val l = now(at, sky) ?: return null; if (s.live.key != l.key) { s.live.key = l.key; s.live.from = s.ever[l.what.key] ?: 0 }; return l }
    fun done(s: BuddySave, l: Live): Boolean = s.live.done == l.key
    fun progress(s: BuddySave, l: Live): Int = if (done(s, l)) l.what.goal else if (l.what.key.isEmpty() || s.live.key != l.key) 0 else ((s.ever[l.what.key] ?: 0) - s.live.from).coerceIn(0, l.what.goal)
    fun ready(s: BuddySave, l: Live): Boolean = !done(s, l) && (if (l.what.key.isEmpty()) s.coins >= l.what.goal else progress(s, l) >= l.what.goal)
    fun take(s: BuddySave, l: Live, at: Long, r: Random = Random.Default): Reward? { if (at >= l.until || !ready(s, l)) return null; s.live.done = l.key; val stall = l.what.key.isEmpty(); if (stall) s.coins -= l.what.goal; s.ever["surprise"] = (s.ever["surprise"] ?: 0) + 1
        val stuff = Stuff.entries.random(r); s.trip.stuff[stuff.ordinal] += if (stall) 4 else 2; return BuddyGame.gain(s, Reward(coins = if (stall) 0 else 45, xp = 40, tickets = if (stall) 2 else if (l.what.byWeather) 1 else 0, hearts = 1)) }

    // ---------------------------------------------------------------- the week
    private fun turn(s: BuddySave) { val w = week(s.today); if (s.live.week != w) { s.live.week = w; s.live.points = 0; s.live.rungs = 0; s.live.today = 0 }; if (s.live.day != s.today) { s.live.day = s.today; s.live.today = 0 } }
    /** Called for everything that is counted: what fits the week's theme brings points, up to [DAILY] a day. */
    fun tally(s: BuddySave, key: String, by: Int) { val worth = theme(s.today).counts[key] ?: return; turn(s); val n = (worth * by).coerceAtMost(DAILY - s.live.today).coerceAtLeast(0); s.live.today += n; s.live.points += n }
    fun points(s: BuddySave): Int = if (s.live.week == week(s.today)) s.live.points else 0
    fun taken(s: BuddySave): Int = if (s.live.week == week(s.today)) s.live.rungs else 0
    fun waiting(s: BuddySave): Int = rungs.count { points(s) >= it.at } - taken(s)
    fun climb(s: BuddySave): Reward? { turn(s); if (waiting(s) <= 0) return null; val r = rungs[s.live.rungs++]; return BuddyGame.gain(s, Reward(coins = r.coins, xp = 25, tickets = r.tickets, hearts = r.hearts)) }
}

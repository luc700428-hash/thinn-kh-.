package io.atmos.weather.widgets.game

import android.content.Context
import io.atmos.weather.widgets.BuddyMood
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.random.Random
import org.json.JSONArray
import org.json.JSONObject

/** Everything the buddy's game remembers. Kept on the phone only. */
class BuddySave {
    var xp = 0L; var coins = 200; var shards = 0; var tickets = 1
    var full = 70f; var clean = 80f; var updated = 0L
    val owned = LinkedHashSet<String>().apply { add("weather") }
    val worn = HashMap<Slot, String>()
    /** Things not looked at yet, for the small dot. */
    val fresh = LinkedHashSet<String>()
    // Check-in: the last day, days in a row, the place in the seven-day round, all days together.
    var lastDay = 0L; var streak = 0; var round = 0; var days = 0; var bestStreak = 0
    // Capsules: since the last SSR and the last SR.
    var sinceSsr = 0; var sinceSr = 0; var pulls = 0
    // Today: what was done and which tasks were rewarded.
    var today = 0L; val done = HashMap<String, Int>(); val claimed = HashSet<String>()
    /** Since the beginning, for the achievements, and the steps already rewarded. */
    val ever = HashMap<String, Int>(); val medals = HashMap<String, Int>()
    val best = HashMap<String, Int>()
    var eventKey = ""; var tokens = 0; /** What of the event has been looked at: its key, and the goods that could already be had then. */ var eventSeen = ""; val goodsSeen = HashSet<String>()
    /** Since when the buddy has been collecting coins by itself. */
    var away = 0L
    var moved = false
    /** The beginning this belongs to ([BuddyGame.SEASON]). */ var season = BuddyGame.SEASON
    /** Somebody who played before the last new beginning. */ var again = false
    /** Its own name and looks, and the adventure. */
    var name = ""; var look = Look(); internal var hero = HeroStyle(); var trip = JourneySave(); var sound = true
    /** What the traveller is called, and whether the two of them have been made: before that, nobody plays. */ var heroName = ""; var born = false
    /** How it is growing up. */ internal var growth = GrowthSave()
    /** The garden, the dreams, the talents; and what is going on out there. */ internal var nurture = NurtureSave(); internal var live = LiveSave()
    /** How loud the game's music and its sounds are, 0…1. */ var musicLoud = .7f; var soundLoud = .8f
    /** Looks put aside: what one has made and wants back some day. */ internal val shelf = ArrayList<SavedLook>()

    val level: Int get() = BuddyGame.levelAt(xp)

    fun json(): String = JSONObject().apply {
        put("v", 1); put("xp", xp); put("coins", coins); put("shards", shards); put("tickets", tickets)
        put("full", full.toDouble()); put("clean", clean.toDouble()); put("updated", updated)
        put("owned", JSONArray(owned.toList())); put("fresh", JSONArray(fresh.toList()))
        put("worn", JSONObject().also { o -> worn.forEach { (k, v) -> o.put(k.name, v) } })
        put("lastDay", lastDay); put("streak", streak); put("round", round); put("days", days); put("bestStreak", bestStreak)
        put("sinceSsr", sinceSsr); put("sinceSr", sinceSr); put("pulls", pulls)
        put("today", today); put("done", map(done)); put("claimed", JSONArray(claimed.toList()))
        put("ever", map(ever)); put("medals", map(medals)); put("best", map(best))
        put("eventKey", eventKey); put("tokens", tokens); if (eventSeen.isNotEmpty()) put("eventSeen", eventSeen); if (goodsSeen.isNotEmpty()) put("goodsSeen", JSONArray(goodsSeen.toList())); put("away", away); put("moved", moved)
        put("name", name); put("heroName", heroName); put("born", born); put("season", season); put("again", again); put("growth", growth.json()); put("nurture", nurture.json()); put("live", live.json()); put("look", look.json()); put("hero", hero.json()); put("trip", trip.json()); put("sound", sound); put("musicLoud", musicLoud.toDouble()); put("soundLoud", soundLoud.toDouble()); if (shelf.isNotEmpty()) put("shelf", org.json.JSONArray().also { a -> shelf.forEach { a.put(it.json()) } })
    }.toString()
    private fun map(m: Map<String, Int>) = JSONObject().also { o -> m.forEach { (k, v) -> o.put(k, v) } }

    companion object {
        /** Reads a save; anything damaged or missing keeps its starting value, so a save is never lost for one bad field. */
        fun from(text: String?): BuddySave {
            val s = BuddySave(); val o = runCatching { JSONObject(text ?: return s) }.getOrNull() ?: return s
            fun map(name: String, into: HashMap<String, Int>) { o.optJSONObject(name)?.let { m -> m.keys().forEach { into[it] = m.optInt(it) } } }
            fun list(name: String, into: MutableSet<String>) { o.optJSONArray(name)?.let { a -> for (i in 0 until a.length()) into.add(a.optString(i)) } }
            s.xp = o.optLong("xp").coerceAtLeast(0); s.coins = o.optInt("coins", 200).coerceAtLeast(0); s.shards = o.optInt("shards").coerceAtLeast(0); s.tickets = o.optInt("tickets", 1).coerceAtLeast(0)
            s.full = o.optDouble("full", 70.0).toFloat().coerceIn(0f, 100f); s.clean = o.optDouble("clean", 80.0).toFloat().coerceIn(0f, 100f); s.updated = o.optLong("updated")
            list("owned", s.owned); s.owned.removeAll { BuddyItems[it] == null }; list("fresh", s.fresh)
            o.optJSONObject("worn")?.let { w -> Slot.entries.forEach { slot -> w.optString(slot.name).takeIf { it in s.owned && BuddyItems[it]?.slot == slot }?.let { s.worn[slot] = it } } }
            s.lastDay = o.optLong("lastDay"); s.streak = o.optInt("streak"); s.round = o.optInt("round"); s.days = o.optInt("days"); s.bestStreak = o.optInt("bestStreak")
            s.sinceSsr = o.optInt("sinceSsr"); s.sinceSr = o.optInt("sinceSr"); s.pulls = o.optInt("pulls")
            s.today = o.optLong("today"); map("done", s.done); list("claimed", s.claimed); map("ever", s.ever); map("medals", s.medals); map("best", s.best)
            s.eventKey = o.optString("eventKey"); s.eventSeen = o.optString("eventSeen"); list("goodsSeen", s.goodsSeen); s.tokens = o.optInt("tokens").coerceAtLeast(0); s.away = o.optLong("away"); s.moved = o.optBoolean("moved")
            s.name = BuddyGame.cleanName(o.optString("name")); s.heroName = BuddyGame.cleanName(o.optString("heroName")); s.born = o.optBoolean("born"); s.season = o.optInt("season"); s.again = o.optBoolean("again"); s.growth = GrowthSave.from(o.optJSONObject("growth")); s.nurture = NurtureSave.from(o.optJSONObject("nurture")); s.live = LiveSave.from(o.optJSONObject("live")); s.look = Look.from(o.optJSONObject("look")); s.hero = HeroStyle.from(o.optJSONObject("hero")); s.musicLoud = o.optDouble("musicLoud", .7).toFloat().takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: .7f; s.soundLoud = o.optDouble("soundLoud", .8).toFloat().takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: .8f; o.optJSONArray("shelf")?.let { a -> for (i in 0 until minOf(a.length(), SavedLook.MOST)) SavedLook.from(a.optJSONObject(i))?.let { s.shelf += it } }; s.trip = JourneySave.from(o.optJSONObject("trip")); s.sound = o.optBoolean("sound", true)
            return s
        }
    }
}

/** What something brought in; levels reached on the way are listed with what they gave. */
class Reward(var coins: Int = 0, var xp: Int = 0, var tickets: Int = 0, var shards: Int = 0, var tokens: Int = 0, var hearts: Int = 0) {
    val levels = ArrayList<Int>(); val items = ArrayList<Item>()
    val empty: Boolean get() = coins == 0 && xp == 0 && tickets == 0 && shards == 0 && tokens == 0 && hearts == 0 && items.isEmpty()
}
class Pull(val item: Item, val again: Boolean, val shards: Int)

/** One of the day's tasks: do [key] [goal] times. */
class Quest(val id: String, val label: String, val key: String, val goal: Int, val coins: Int)
class Medal(val id: String, val label: String, val key: String, val steps: List<Int>)

/**
 * The rules of 我的 Q 版夥伴 as a game: levels 1 to 99, coins, the daily check-in, tasks, capsules with
 * published odds and a guarantee, events and achievements. Pure arithmetic on a [BuddySave] and a
 * given time, so every rule is tested. Coins are only ever earned by playing; nothing here can be
 * bought with money.
 */
object BuddyGame {
    const val MAX_LEVEL = 99
    private const val PREFS = "thinn_buddy_game"
    private const val KEY = "save"
    /** Raised when everybody starts again from the beginning. */ const val SEASON = 3; private const val BEFORE = "save_before_3"; private const val BEFORE_BOND = "bond_before_3"

    // ---------------------------------------------------------------- levels
    /** Experience from [level] to the next. */
    fun need(level: Int): Int = 30 + 8 * level + level * level / 8
    private val starts = LongArray(MAX_LEVEL + 1).also { a -> for (l in 2..MAX_LEVEL) a[l] = a[l - 1] + need(l - 1) }
    fun startOf(level: Int): Long = starts[level.coerceIn(1, MAX_LEVEL)]
    fun levelAt(xp: Long): Int { var l = 1; while (l < MAX_LEVEL && xp >= starts[l + 1]) l++; return l }
    fun progress(xp: Long): Float { val l = levelAt(xp); return if (l >= MAX_LEVEL) 1f else ((xp - starts[l]).toFloat() / need(l)).coerceIn(0f, 1f) }
    private val titles = listOf(1 to "新手夥伴", 10 to "好奇夥伴", 20 to "默契夥伴", 30 to "活力夥伴", 40 to "閃亮夥伴", 50 to "勇敢夥伴", 60 to "智慧夥伴", 70 to "夢想夥伴", 80 to "傳說夥伴", 90 to "星耀夥伴", 99 to "永恆夥伴")
    fun title(level: Int): String = titles.last { it.first <= level }.second
    fun levelCoins(level: Int) = 20 + level
    fun levelTickets(level: Int) = if (level == MAX_LEVEL) 10 else if (level % 5 == 0) 1 else 0

    /** Adds what was earned and everything the levels reached on the way give. */
    fun gain(s: BuddySave, r: Reward): Reward {
        val before = s.level
        s.xp = (s.xp + r.xp).coerceAtMost(starts[MAX_LEVEL])
        for (l in before + 1..s.level) {
            r.levels += l; r.coins += levelCoins(l); r.tickets += levelTickets(l)
            BuddyItems.all.filter { it.level == l }.forEach { if (own(s, it)) r.items += it }
        }
        s.coins += r.coins; s.tickets += r.tickets; s.shards += r.shards; s.tokens += r.tokens; s.nurture.hearts += r.hearts
        return r
    }
    fun own(s: BuddySave, item: Item): Boolean = s.owned.add(item.id).also { if (it) s.fresh.add(item.id) }

    // ---------------------------------------------------------------- time
    fun day(now: Long, zone: ZoneId = ZoneId.systemDefault()): Long = Instant.ofEpochMilli(now).atZone(zone).toLocalDate().toEpochDay()
    /** Lets time pass: hunger and dust, a new day's tasks, an event that began or ended. */
    fun advance(s: BuddySave, now: Long, zone: ZoneId = ZoneId.systemDefault()) {
        if (s.updated > 0L) {
            val h = ((now - s.updated) / 3_600_000f).coerceIn(0f, 24f * 14)
            // Never below a small rest: it gets hungry and dusty, it does not suffer.
            s.full = (s.full - (if (Nurture.has(s, Talent.BELLY)) 2.5f else 3.6f) * h).coerceIn(minOf(s.full, 12f), 100f); s.clean = (s.clean - (if (Nurture.has(s, Talent.TIDY)) 1.4f else 2f) * h).coerceIn(minOf(s.clean, 12f), 100f)
        }
        s.updated = maxOf(s.updated, now); if (s.away == 0L || s.away > now) s.away = now
        val d = day(now, zone)
        // A clock turned back does not bring yesterday's tasks again.
        if (d > s.today) { s.today = d; s.done.clear(); s.claimed.clear() }
        val run = Event.on(LocalDate.ofEpochDay(d))
        if (run != null && run.key != s.eventKey) { if (s.tokens > 0) { s.coins += s.tokens * 2; s.tokens = 0 }; s.eventKey = run.key }
    }
    fun count(s: BuddySave, key: String, by: Int = 1) { s.done[key] = (s.done[key] ?: 0) + by; s.ever[key] = (s.ever[key] ?: 0) + by; Happenings.tally(s, key, by) }
    fun doneToday(s: BuddySave, key: String): Int = s.done[key] ?: 0

    // ---------------------------------------------------------------- check-in
    class Day(val coins: Int, val tickets: Int, val food: Boolean = false)
    val round = listOf(Day(40, 0), Day(45, 0), Day(55, 0), Day(60, 1), Day(70, 0), Day(85, 0), Day(120, 2))
    fun canCheckIn(s: BuddySave): Boolean = s.today > s.lastDay
    /** Up to half again as much for coming every day: a tenth more for each full week. */
    fun streakBonus(streak: Int): Int = (streak / 7 * 10).coerceAtMost(50)
    /** The place in the round today's check-in takes (0…6), and the streak it makes. */
    fun nextRound(s: BuddySave): Int = if (s.lastDay == 0L) 0 else s.round % 7
    fun checkIn(s: BuddySave): Reward? {
        if (!canCheckIn(s)) return null
        val place = nextRound(s)
        s.streak = if (s.lastDay > 0L && s.today == s.lastDay + 1) s.streak + 1 else 1
        s.lastDay = s.today; s.round = (place + 1) % 7; s.days++; s.bestStreak = maxOf(s.bestStreak, s.streak)
        val d = round[place]; val event = Event.on(LocalDate.ofEpochDay(s.today))
        s.ever["streak"] = maxOf(s.ever["streak"] ?: 0, s.streak)
        return gain(s, Reward(coins = d.coins * (100 + streakBonus(s.streak)) / 100, xp = 30, tickets = d.tickets, tokens = if (event != null) 20 else 0))
    }

    // ---------------------------------------------------------------- things done together
    /** Full pay for the first few of a day. After that, what only takes a tap pays nothing at all, and a whole walk or game a little: it is earned over days, not by tapping. */
    private fun first(s: BuddySave, key: String, free: Int): Int = if (doneToday(s, key) < free) 1 else 0
    private fun worth(s: BuddySave, key: String, free: Int): Float = if (doneToday(s, key) < free) 1f else .1f
    fun pet(s: BuddySave): Reward { count(s, "pet"); return Reward() }
    fun hug(s: BuddySave): Reward { val w = first(s, "hug", 6); count(s, "hug"); Growth.care(s, "hug"); return gain(s, Reward(coins = 3 * w, xp = 5 * w)) }
    fun ball(s: BuddySave): Reward { val w = first(s, "ball", 5); count(s, "ball"); Growth.care(s, "ball"); s.full = (s.full - 3f).coerceAtLeast(5f); return gain(s, Reward(coins = 6 * w, xp = 8 * w)) }
    fun sleep(s: BuddySave): Reward { val w = first(s, "sleep", 1); count(s, "sleep"); Growth.care(s, "sleep"); return gain(s, Reward(coins = 5 * w, xp = 6 * w)) }
    /** Null: not enough coins, or it is full. */
    fun feed(s: BuddySave, food: Food): Reward? {
        if (s.coins < food.price || s.full >= 99f) return null
        s.coins -= food.price; val w = worth(s, "feed", 8); count(s, "feed"); Growth.care(s, "feed"); s.full = (s.full + food.fills).coerceAtMost(100f)
        return gain(s, Reward(xp = (8 * w).toInt() + if (food == Food.craving(s.today)) 6 else 0))
    }
    fun bath(s: BuddySave): Reward { val dusty = s.clean < 90f; val w = first(s, "bath", 2); count(s, "bath"); Growth.care(s, "bath"); s.clean = 100f
        return gain(s, Reward(coins = if (dusty) 15 * w else 0, xp = if (dusty) 20 * w else 0)) }
    /** A walk: what was picked up on the way ([coins], [tokens]) and how far it went, in metres. */
    fun walk(s: BuddySave, coins: Int, tokens: Int, metres: Int): Reward {
        val w = worth(s, "walk", 3); count(s, "walk"); Growth.care(s, "walk"); count(s, "coin", coins); count(s, "metres", metres)
        s.full = (s.full - 8f).coerceAtLeast(5f); s.clean = (s.clean - 14f).coerceAtLeast(5f)
        val event = Event.on(LocalDate.ofEpochDay(s.today))
        return gain(s, Reward(coins = (coins.coerceIn(0, 60) * w * (if (Nurture.has(s, Talent.LEGS)) 1.25f else 1f)).toInt(), xp = (30 * w).toInt(), tokens = if (event != null) (tokens.coerceIn(0, 30) * w).toInt() else 0))
    }
    /** One round of a small game: [score] out of what a very good round makes ([good]). */
    fun play(s: BuddySave, game: String, score: Int, good: Int): Reward {
        val w = worth(s, "game_$game", 3); count(s, "game_$game"); count(s, "game"); Growth.care(s, "game"); s.full = (s.full - 3f).coerceAtLeast(5f)
        s.best[game] = maxOf(s.best[game] ?: 0, score); s.ever["best_$game"] = s.best[game]!!
        if (game == "stars") count(s, "star", score)
        return gain(s, Reward(coins = ((6 + 34f * (score / good.toFloat()).coerceIn(0f, 1f)) * w).toInt(), xp = (20 * w).toInt()))
    }

    // ---------------------------------------------------------------- what it found while you were away
    const val FOUND_AFTER = 2L * 3_600_000L; const val FOUND_MOST = 10
    fun found(s: BuddySave, now: Long): Int { val h = ((now - s.away) / 3_600_000L).toInt(); return if (now - s.away < FOUND_AFTER) 0 else h.coerceAtMost(FOUND_MOST) * (4 + s.level / 15) }
    fun collect(s: BuddySave, now: Long): Reward? { val c = found(s, now); if (c <= 0) return null; s.away = now; return gain(s, Reward(coins = c)) }

    // ---------------------------------------------------------------- tasks
    private val pool = listOf(Quest("bath", "幫夥伴洗澡 1 次", "bath", 1, 40), Quest("walk", "帶夥伴散步 1 次", "walk", 1, 45), Quest("feed", "餵夥伴吃東西 2 次", "feed", 2, 30),
        Quest("pet", "摸摸夥伴 10 次", "pet", 10, 25), Quest("game", "玩 1 場小遊戲", "game", 1, 40), Quest("hug", "抱抱夥伴 3 次", "hug", 3, 25),
        Quest("coin", "散步時撿 30 枚金幣", "coin", 30, 45), Quest("wear", "換一個造型", "wear", 1, 25), Quest("sleep", "哄夥伴睡覺 1 次", "sleep", 1, 25), Quest("ball", "一起玩球 2 次", "ball", 2, 30),
        Quest("star", "接星星拿到 20 分", "star", 20, 45), Quest("pull", "轉 1 次扭蛋", "pull", 1, 30))
    /** Five a day, the same for the whole day, never the same five two days running. */
    fun quests(day: Long): List<Quest> = pool.shuffled(Random(day * 7919L + 13L)).take(5)
    fun reached(s: BuddySave, q: Quest): Boolean = doneToday(s, q.key) >= q.goal
    fun claim(s: BuddySave, q: Quest): Reward? {
        if (quests(s.today).none { it.id == q.id } || !reached(s, q) || !s.claimed.add(q.id)) return null
        return gain(s, Reward(coins = q.coins * 7 / 10, xp = 20))
    }
    fun chestReady(s: BuddySave): Boolean = "chest" !in s.claimed && quests(s.today).all { it.id in s.claimed }
    fun chest(s: BuddySave): Reward? { if (!chestReady(s)) return null; s.claimed += "chest"; return gain(s, Reward(coins = 60, xp = 40, tickets = 1)) }

    // ---------------------------------------------------------------- capsules
    const val PRICE = 100; const val TEN = 900; const val SSR_AT = 60; const val SR_AT = 10
    /** In thousandths, as shown in the app. */
    val odds = linkedMapOf(Rarity.UR to 5, Rarity.SSR to 30, Rarity.SR to 180, Rarity.R to 785)
    fun canPull(s: BuddySave, times: Int): Boolean = if (times == 1) s.tickets > 0 || s.coins >= PRICE else s.tickets >= times || s.coins >= TEN
    fun pull(s: BuddySave, times: Int, random: Random = Random.Default): List<Pull> {
        if (!canPull(s, times)) return emptyList()
        if (s.tickets >= times) s.tickets -= times else s.coins -= if (times == 1) PRICE else TEN
        count(s, "pull", times)
        return List(times) {
            s.pulls++; s.sinceSsr++; s.sinceSr++
            var roll = random.nextInt(1000); var rarity = Rarity.R
            for ((r, share) in odds) { if (roll < share) { rarity = r; break }; roll -= share }
            if (s.sinceSsr >= SSR_AT && rarity < Rarity.SSR) rarity = Rarity.SSR
            if (s.sinceSr >= SR_AT && rarity < Rarity.SR) rarity = Rarity.SR
            if (rarity >= Rarity.SSR) s.sinceSsr = 0
            if (rarity >= Rarity.SR) s.sinceSr = 0
            // Within a rarity, something still missing is likelier than one already there.
            val list = BuddyItems.capsule.getValue(rarity); val missing = list.filter { it.id !in s.owned }
            val item = if (missing.isNotEmpty() && random.nextInt(100) < 60) missing.random(random) else list.random(random)
            val again = !own(s, item); if (again) s.shards += rarity.shards
            Pull(item, again, if (again) rarity.shards else 0)
        }
    }
    fun canExchange(s: BuddySave, item: Item): Boolean = item.fromCapsule && item.id !in s.owned && s.shards >= item.rarity.price
    fun exchange(s: BuddySave, item: Item): Boolean { if (!canExchange(s, item)) return false; s.shards -= item.rarity.price; return own(s, item) }
    // ---------------------------------------------------------------- events
    fun tokenPrice(item: Item): Int = if (item.slot == Slot.SCENE) 150 else 80
    /** News of an event: that it has begun, and later each thing one can afford for the first time. Looked at once, it is no news any more. */
    fun eventNews(s: BuddySave, run: Event.Companion.Run?): Int = if (run == null) 0 else if (s.eventSeen != run.key) 1 else BuddyItems.all.count { canTrade(s, it, run) && it.id !in s.goodsSeen }
    fun sawEvent(s: BuddySave, run: Event.Companion.Run?) { if (run == null) return; if (s.eventSeen != run.key) { s.eventSeen = run.key; s.goodsSeen.clear() }; BuddyItems.all.forEach { if (canTrade(s, it, run)) s.goodsSeen += it.id } }
    fun canTrade(s: BuddySave, item: Item, run: Event.Companion.Run?): Boolean = run != null && item.event == run.event && item.id !in s.owned && s.tokens >= tokenPrice(item)
    fun trade(s: BuddySave, item: Item, run: Event.Companion.Run?): Boolean { if (!canTrade(s, item, run)) return false; s.tokens -= tokenPrice(item); return own(s, item) }

    // ---------------------------------------------------------------- wardrobe
    fun wear(s: BuddySave, item: Item) {
        if (item.id !in s.owned) return
        if (s.worn[item.slot] == item.id && item.slot != Slot.SCENE) s.worn.remove(item.slot) else s.worn[item.slot] = item.id
        s.fresh.remove(item.id); count(s, "wear")
    }

    // ---------------------------------------------------------------- achievements
    val medals = listOf(Medal("cook", "小小廚師", "feed", listOf(10, 100, 500)), Medal("foam", "泡泡大師", "bath", listOf(5, 50, 200)), Medal("walker", "散步達人", "walk", listOf(5, 50, 200)),
        Medal("pet", "摸摸高手", "pet", listOf(100, 1000, 5000)), Medal("capsule", "扭蛋收藏家", "pull", listOf(10, 100, 500)), Medal("closet", "衣櫃滿滿", "owned", listOf(10, 30, 60)),
        Medal("daily", "天天見面", "streak", listOf(7, 30, 100)), Medal("grown", "一起長大", "level", listOf(10, 50, 99)), Medal("stars", "接星高手", "star", listOf(100, 1000, 5000)),
        Medal("memory", "過目不忘", "game_memory", listOf(5, 30, 100)), Medal("sky", "雲端跳躍", "best_jump", listOf(100, 300, 800)))
    fun reachedOf(s: BuddySave, m: Medal): Int = when (m.key) { "owned" -> s.owned.size; "level" -> s.level; else -> s.ever[m.key] ?: 0 }
    /** The next step that has been reached and not rewarded yet (0…2), or -1. */
    fun medalReady(s: BuddySave, m: Medal): Int { val next = s.medals[m.id] ?: 0; return if (next < m.steps.size && reachedOf(s, m) >= m.steps[next]) next else -1 }
    fun claim(s: BuddySave, m: Medal): Reward? {
        val step = medalReady(s, m); if (step < 0) return null
        s.medals[m.id] = step + 1
        return gain(s, Reward(coins = listOf(80, 220, 600)[step], xp = listOf(30, 80, 200)[step], tickets = listOf(0, 1, 5)[step]))
    }

    /** How many things wait to be collected, for the dots on the tiles. */
    fun waitingTasks(s: BuddySave) = quests(s.today).count { reached(s, it) && it.id !in s.claimed } + if (chestReady(s)) 1 else 0
    fun waitingMedals(s: BuddySave) = medals.count { medalReady(s, it) >= 0 }

    /** A name as it is kept: one line, no more than twelve characters. */
    fun cleanName(t: String): String = t.replace(Regex("[\\p{Cntrl}{}]"), " ").trim().let { if (it.codePointCount(0, it.length) <= 12) it else it.substring(0, it.offsetByCodePoints(0, 12)) }

    // ---------------------------------------------------------------- keeping it
    fun load(ctx: Context, now: Long = System.currentTimeMillis()): BuddySave {
        val prefs = ctx.getSharedPreferences(PREFS, 0); val text = prefs.getString(KEY, null); var s = BuddySave.from(text)
        if (s.season < SEASON) {
            // 26.1.008: the game begins anew for everybody, so that all start alike. What was there is put aside
            // on the phone, unseen, and only how loud the game is stays as it was.
            val before = s; s = BuddySave().apply { season = SEASON; moved = true; again = text != null; sound = before.sound; musicLoud = before.musicLoud; soundLoud = before.soundLoud }
            if (text != null) { prefs.edit().putString(BEFORE, text).putFloat(BEFORE_BOND, BuddyMood.read(ctx).affection).apply(); BuddyMood.anew(ctx) }
            advance(s, now); store(ctx, s); return s
        }
        s.moved = true
        advance(s, now); return s
    }
    /** The game as it was last kept, only to look at (the widgets). */
    fun peek(ctx: Context): BuddySave = BuddySave.from(ctx.getSharedPreferences(PREFS, 0).getString(KEY, null)).takeIf { it.season >= SEASON } ?: BuddySave()
    fun store(ctx: Context, s: BuddySave) = ctx.getSharedPreferences(PREFS, 0).edit().putString(KEY, s.json()).apply()
    /** What it wears, for the widgets. */
    fun worn(ctx: Context): Map<Slot, String> = BuddySave.from(ctx.getSharedPreferences(PREFS, 0).getString(KEY, null)).takeIf { it.season >= SEASON }?.worn ?: emptyMap()
}

package io.atmos.weather.widgets.game

import org.json.JSONArray
import org.json.JSONObject
import kotlin.random.Random

/** What it can make its own, three for each virtue. [need]: stars of that virtue; [cost]: hearts. */
internal enum class Talent(val label: String, val gives: String, val virtue: Virtue, val need: Int, val cost: Int) {
    FIRST("先聲奪人", "攻擊力多 5%", Virtue.BRAVE, 1, 2), AGAIN("不認輸", "倒下後帶著八成五的生命再站起來", Virtue.BRAVE, 2, 4), BOSS("魔王剋星", "打敗魔王的金幣和經驗多三成", Virtue.BRAVE, 4, 7),
    LEARN("過目不忘", "每一課學到的多兩成", Virtue.CLEVER, 1, 2), THRIFT("精打細算", "鍛造的金幣少兩成", Virtue.CLEVER, 2, 4), SPARK("靈光一閃", "技能威力多 8%", Virtue.CLEVER, 4, 7),
    LEGS("長腿", "散步撿到的金幣多 25%", Virtue.NIMBLE, 1, 2), FEATHER("身輕如燕", "體力多 12", Virtue.NIMBLE, 2, 4), KEEN("眼尖", "更容易撿到裝備", Virtue.NIMBLE, 4, 7),
    GREEN("綠手指", "花園長得快四分之一", Virtue.GENTLE, 1, 2), WARM("暖暖的手", "露營時多恢復兩成生命", Virtue.GENTLE, 2, 4), FEEL("將心比心", "完成心願多得 1 顆心", Virtue.GENTLE, 4, 7),
    BELLY("不容易餓", "肚子餓得慢三成", Virtue.STEADY, 1, 2), TIDY("愛乾淨", "髒得慢三成", Virtue.STEADY, 2, 4), CALM("處變不驚", "防禦多 8%", Virtue.STEADY, 4, 7)
}
/** What it would like today. */
internal class Wish(val text: String, val key: String, val goal: Int)
/** What grows in the garden: hours until it is ripe, what it costs, and what it teaches when the two of you eat it. */
internal enum class Seed(val label: String, val tale: String, val hours: Int, val price: Int, val virtue: Virtue, val stuff: Stuff, val color: Long) {
    COTTON("雲朵棉", "摘下來的時候要輕，不然會飄走。", 3, 10, Virtue.GENTLE, Stuff.FLUFF, 0xFFBFD8EE), BELL("雨鈴花", "快下雨的時候，會自己響。", 5, 14, Virtue.CLEVER, Stuff.FLUFF, 0xFF6FA8F0), SUN("太陽果", "切開來是熱的。", 7, 18, Virtue.BRAVE, Stuff.SAND, 0xFFFFB02E), GRASS("星星草", "晚上看，比白天多一倍。", 8, 20, Virtue.NIMBLE, Stuff.DUST, 0xFF7ED6A0),
    FROST("霜葉", "含在嘴裡，會想起冬天。", 10, 24, Virtue.STEADY, Stuff.RIME, 0xFF9BE8FF), PEPPER("雷椒", "吃了會說出真心話。", 12, 28, Virtue.BRAVE, Stuff.SPARK, 0xFFFFE14A), BERRY("彩虹莓", "七種味道，順序每天不一樣。", 16, 34, Virtue.GENTLE, Stuff.DUST, 0xFFFF7FAE), MOON("月光菇", "只在沒有人看的時候長大。", 20, 40, Virtue.CLEVER, Stuff.DUST, 0xFFB9A6FF)
}
internal class Plot(var seed: Seed? = null, var at: Long = 0L, var hurried: Long = 0L, var watered: Long = 0L, var waters: Int = 0)
/** A journey it makes while it sleeps. */
internal enum class Dream(val label: String, val tale: String, val hours: Int, val virtue: Virtue, val color: Long) {
    WHALE("鯨魚圖書館", "書都借給了海，還書的日期寫著「等你長大」。", 2, Virtue.CLEVER, 0xFF3A6FC8), TRAIN("開往昨天的列車", "車掌說，坐過站也沒關係，昨天很長。", 2, Virtue.STEADY, 0xFF8A6A4A), STAIRS("雲上的樓梯", "每一階都比上一階輕，最後連鞋子都不需要了。", 2, Virtue.NIMBLE, 0xFF6FB6E8), LION("怕黑的獅子", "我們一起數到十，天就亮了。它請我不要說出去。", 2, Virtue.BRAVE, 0xFFE0963A),
    MARKET("賣聲音的市場", "我買了你的笑聲，老闆說不用錢。", 4, Virtue.GENTLE, 0xFFE0608A), CLOCK("修時鐘的兔子", "它說時間沒有壞，只是累了。", 4, Virtue.CLEVER, 0xFF7A6AD8), ISLAND("沒有名字的島", "我幫它取了名字，醒來就忘了，但是島記得。", 4, Virtue.BRAVE, 0xFF2FA88A), KITCHEN("外婆的廚房", "湯一直是熱的，好像早就知道我會來。", 4, Virtue.GENTLE, 0xFFD88A4A),
    RACE("跟影子賽跑", "它贏了，然後在終點等我。", 4, Virtue.NIMBLE, 0xFF5A6480), MOUNTAIN("會呼吸的山", "我坐在它肚子上，一起一伏，一整個晚上。", 8, Virtue.STEADY, 0xFF5E8A5A), LETTER("寄給未來的信", "收信人寫的是我們兩個。", 8, Virtue.GENTLE, 0xFFC85A7A), SKYDOOR("天空的門", "門後面還是天空，只是你也在。", 8, Virtue.CLEVER, 0xFF4A55B8)
}

internal class NurtureSave { var hearts = 0; val talents = LinkedHashSet<Talent>(); var wished = 0L; val plots = List(3) { Plot() }; val picked = LinkedHashSet<Seed>(); var dream: Dream? = null; var asleep = 0L; val album = LinkedHashSet<Dream>()
    fun json() = JSONObject().apply { put("hearts", hearts); put("talents", JSONArray(talents.map { it.name })); put("wished", wished); put("plots", JSONArray(plots.map { p -> JSONObject().put("s", p.seed?.name ?: "").put("a", p.at).put("h", p.hurried).put("w", p.watered).put("n", p.waters) })); put("picked", JSONArray(picked.map { it.name })); put("dream", dream?.name ?: ""); put("asleep", asleep); put("album", JSONArray(album.map { it.name })) }
    companion object { fun from(o: JSONObject?) = NurtureSave().apply { if (o == null) return@apply; fun names(k: String): List<String> { return o.optJSONArray(k)?.let { a -> List(a.length()) { a.optString(it) } } ?: emptyList() }; hearts = o.optInt("hearts").coerceAtLeast(0); names("talents").forEach { n -> Talent.entries.firstOrNull { it.name == n }?.let { talents += it } }; wished = o.optLong("wished")
        o.optJSONArray("plots")?.let { a -> for (i in plots.indices) a.optJSONObject(i)?.let { q -> plots[i].apply { seed = Seed.entries.firstOrNull { it.name == q.optString("s") }; at = q.optLong("a"); hurried = q.optLong("h"); watered = q.optLong("w"); waters = q.optInt("n") } } }; names("picked").forEach { n -> Seed.entries.firstOrNull { it.name == n }?.let { picked += it } }; dream = Dream.entries.firstOrNull { it.name == o.optString("dream") }; asleep = o.optLong("asleep"); names("album").forEach { n -> Dream.entries.firstOrNull { it.name == n }?.let { album += it } } } } }

/**
 * The deeper side of raising it: a wish a day, a garden the real rain waters, dreams it brings something
 * home from, and talents bought with the hearts all of that earns. Nothing withers and nothing is lost.
 */
internal object Nurture {
    private const val HOUR = 3_600_000L
    val wishes = listOf(Wish("今天想走遠一點的路。", "walk", 1), Wish("想吃兩頓，第二頓也要熱的。", "feed", 2), Wish("想被抱三下，不說為什麼。", "hug", 3), Wish("想玩球，這次換我先踢。", "ball", 2), Wish("想洗得香香的。", "bath", 1), Wish("想學一件新的事。", "lesson", 1), Wish("想贏一場給你看。", "beast", 1), Wish("想玩小遊戲，兩場就好。", "game", 2), Wish("想換一套衣服，像要出門一樣。", "wear", 1), Wish("今天想早點睡。", "sleep", 1), Wish("想種一點什麼，看它長出來。", "plant", 1), Wish("想做一個很長的夢。", "dream", 1), Wish("想遇見奇怪的事。", "event", 1), Wish("想接星星，接到手痠。", "star", 12))
    fun has(s: BuddySave, t: Talent): Boolean = t in s.nurture.talents
    // ---------------------------------------------------------------- the wish of the day
    fun wish(s: BuddySave): Wish = wishes[Math.floorMod(s.today * 5L + s.trip.story.seed, wishes.size.toLong()).toInt()]
    fun wished(s: BuddySave): Boolean = s.nurture.wished == s.today
    fun wishReady(s: BuddySave): Boolean = !wished(s) && BuddyGame.doneToday(s, wish(s).key) >= wish(s).goal
    fun fulfil(s: BuddySave): Reward? { if (!wishReady(s)) return null; s.nurture.wished = s.today; s.ever["wish"] = (s.ever["wish"] ?: 0) + 1; return BuddyGame.gain(s, Reward(xp = 45, hearts = if (has(s, Talent.FEEL)) 3 else 2)) }
    // ---------------------------------------------------------------- talents
    fun open(s: BuddySave, t: Talent): Boolean = Growth.rank(s.growth.points[t.virtue.ordinal]) >= t.need && Talent.entries.none { it.virtue == t.virtue && it.need < t.need && !has(s, it) }
    fun can(s: BuddySave, t: Talent): Boolean = !has(s, t) && open(s, t) && s.nurture.hearts >= t.cost
    fun take(s: BuddySave, t: Talent): Boolean { if (!can(s, t)) return false; s.nurture.hearts -= t.cost; s.nurture.talents += t; Growth.note(s, "talent", t.name); return true }
    // ---------------------------------------------------------------- the garden
    fun plant(s: BuddySave, plot: Int, seed: Seed, now: Long): Boolean { val p = s.nurture.plots[plot]; if (p.seed != null || s.coins < seed.price) return false; s.coins -= seed.price; p.seed = seed; p.at = now; p.hurried = 0L; p.watered = 0L; p.waters = 0; BuddyGame.count(s, "plant"); return true }
    private fun span(s: BuddySave, p: Plot): Long = ((p.seed?.hours ?: 0) * HOUR * (if (has(s, Talent.GREEN)) .75 else 1.0)).toLong()
    /** How far it has grown, 0…1. */
    fun grown(s: BuddySave, p: Plot, now: Long): Float = if (p.seed == null) 0f else ((now - p.at + p.hurried).toDouble() / span(s, p)).toFloat().coerceIn(0f, 1f)
    fun left(s: BuddySave, p: Plot, now: Long): Long = (span(s, p) - (now - p.at) - p.hurried).coerceAtLeast(0L)
    fun thirsty(s: BuddySave, p: Plot, now: Long): Boolean = p.seed != null && grown(s, p, now) < 1f && p.waters < 3 && now - p.watered >= HOUR
    /** Water makes it hurry by a sixth of its time. */
    fun water(s: BuddySave, plot: Int, now: Long): Boolean { val p = s.nurture.plots[plot]; if (!thirsty(s, p, now)) return false; p.watered = now; p.waters++; p.hurried += span(s, p) / 6; BuddyGame.count(s, "water"); return true }
    /** It rains outside: the garden is watered by itself. */
    fun rain(s: BuddySave, now: Long): Int = s.nurture.plots.indices.count { water(s, it, now) }
    class Picked(val seed: Seed, val points: Int, val first: Boolean, val reward: Reward)
    fun pick(s: BuddySave, plot: Int, now: Long): Picked? { val p = s.nurture.plots[plot]; val seed = p.seed ?: return null; if (grown(s, p, now) < 1f) return null; p.seed = null; val first = s.nurture.picked.add(seed); val n = 3 + seed.hours / 3; Growth.teach(s, seed.virtue, n); s.trip.stuff[seed.stuff.ordinal] += 1 + seed.hours / 8; BuddyGame.count(s, "harvest"); return Picked(seed, n, first, BuddyGame.gain(s, Reward(xp = 10 + 2 * seed.hours, hearts = if (first) 1 else 0))) }
    // ---------------------------------------------------------------- dreams
    fun offers(s: BuddySave): List<Dream> = listOf(2, 4, 8).map { h -> Dream.entries.filter { it.hours == h }.shuffled(Random(s.today * 17L + h + s.nurture.album.size)).let { l -> l.firstOrNull { it !in s.nurture.album } ?: l.first() } }
    fun dream(s: BuddySave, d: Dream, now: Long): Boolean { if (s.nurture.dream != null || d !in offers(s)) return false; s.nurture.dream = d; s.nurture.asleep = now; BuddyGame.count(s, "dream"); return true }
    fun dreamLeft(s: BuddySave, now: Long): Long = s.nurture.dream?.let { (it.hours * HOUR - (now - s.nurture.asleep)).coerceIn(0L, it.hours * HOUR) } ?: 0L
    class Woken(val dream: Dream, val points: Int, val first: Boolean, val reward: Reward)
    fun wake(s: BuddySave, now: Long, r: Random = Random.Default): Woken? { val d = s.nurture.dream ?: return null; if (dreamLeft(s, now) > 0L) return null; s.nurture.dream = null; val first = s.nurture.album.add(d); val n = 4 + d.hours; Growth.teach(s, d.virtue, n); s.trip.stuff[r.nextInt(Stuff.entries.size)] += 1 + d.hours / 4; if (first) Growth.note(s, "dream", d.name); return Woken(d, n, first, BuddyGame.gain(s, Reward(xp = 15 + 6 * d.hours, hearts = if (first) 1 else 0))) }
    /** What waits to be collected. */
    fun waiting(s: BuddySave, now: Long): Int = (if (wishReady(s)) 1 else 0) + s.nurture.plots.count { it.seed != null && grown(s, it, now) >= 1f } + (if (s.nurture.dream != null && dreamLeft(s, now) == 0L) 1 else 0)
}

package io.atmos.weather.widgets.game

import io.atmos.weather.ui.trd
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.sqrt
import kotlin.random.Random

/** What a companion can grow into. Each comes from a way of spending time with it, and helps in the fights in its own way. */
internal enum class Virtue(val label: String, val nature: String, val saying: String, val helps: String, val color: Long) {
    BRAVE("勇敢", "天不怕地不怕", "前面有什麼聲音？走，我們去看看！", "攻擊力", 0xFFFF6B4A), CLEVER("聰明", "愛問為什麼", "我想通了一件事，你要不要聽？", "技能威力", 0xFF5E8BFF),
    NIMBLE("靈活", "一刻也靜不下來", "再跑一圈，再一圈就好！", "出手速度與體力", 0xFF34C77B), GENTLE("溫柔", "總是先想到別人", "你今天累不累？來，靠著我。", "生命", 0xFFFF7FAE), STEADY("沉穩", "天塌下來也不慌", "慢慢來，雲也是一朵一朵走過去的。", "防禦", 0xFF9A7BFF)
}
/** How big it has become. */
internal enum class Age(val label: String, val from: Int, val size: Float) { BABY("幼年", 1, .80f), CHILD("少年", 10, .90f), YOUTH("青年", 25, 1f), GROWN("成熟", 50, 1.07f), LEGEND("傳說", 80, 1.14f);
    companion object { fun of(level: Int): Age = entries.last { it.from <= level } } }
/** Something to do with a part of the day. [gives]: what it teaches; [sky]: the weather in which it teaches half as much again. */
internal class Lesson(val id: String, val label: String, val tale: String, val act: Act, val gives: Map<Virtue, Int>, val skies: Set<Sky> = emptySet(), /** The stars it takes before this one is offered. */ val need: Pair<Virtue, Int>? = null)
/** What came of a lesson. */
internal class Learned(val lesson: Lesson, val points: Map<Virtue, Int>, val suited: Boolean, val reward: Reward)

/** The growing up of one companion, as it is kept: how much of each virtue, today's plan, the diary, and the size last celebrated. */
internal class GrowthSave { val points = IntArray(Virtue.entries.size); var day = 0L; val plan = arrayOfNulls<String>(3); var seen = -1; var nature = ""; val diary = ArrayList<Page>()
    /** One line of the diary: how many days in, what happened, and the word that goes into it. */ class Page(val day: Int, val what: String, val word: String)
    fun json() = JSONObject().apply { put("points", JSONArray().also { a -> points.forEach { a.put(it) } }); put("day", day); put("plan", JSONArray().also { a -> plan.forEach { a.put(it ?: "") } }); put("seen", seen); put("nature", nature); put("diary", JSONArray().also { a -> diary.forEach { a.put(JSONObject().put("d", it.day).put("w", it.what).put("x", it.word)) } }) }
    companion object { fun from(o: JSONObject?) = GrowthSave().apply { if (o == null) return@apply; o.optJSONArray("points")?.let { a -> for (i in points.indices) points[i] = a.optInt(i).coerceIn(0, Growth.MOST) }; day = o.optLong("day"); o.optJSONArray("plan")?.let { a -> for (i in plan.indices) plan[i] = a.optString(i).takeIf { x -> Growth.lessons.any { it.id == x } } }; seen = o.optInt("seen", -1).coerceIn(-1, Age.entries.size - 1); nature = o.optString("nature").takeIf { x -> Virtue.entries.any { it.name == x } } ?: ""; o.optJSONArray("diary")?.let { a -> for (i in 0 until a.length()) a.optJSONObject(i)?.let { diary += Page(it.optInt("d"), it.optString("w"), it.optString("x")) } } } }
}

/**
 * Raising it: three parts of a day, one thing done together in each; feeding, bathing, walks, play and
 * comfort teach their share too. What it is taught most becomes its nature, and every virtue helps in the
 * adventure. Nothing is ever lost: a day without a visit teaches nothing, and that is all.
 */
internal object Growth {
    const val MOST = 9999; const val DIARY = 120
    val lessons = listOf(
        Lesson("book", "一起讀繪本", "{name}把同一頁看了三遍，因為那一頁有雲。", Act.THINK, mapOf(Virtue.CLEVER to 9), setOf(Sky.RAIN, Sky.STORM)), Lesson("run", "練習跑步", "{name}跑到一半回頭，確定你還在。", Act.RUN, mapOf(Virtue.NIMBLE to 9), setOf(Sky.CLEAR)),
        Lesson("moves", "練習出招", "{name}對著樹喊了一聲，樹沒有逃走。牠很滿意。", Act.CROSS, mapOf(Virtue.BRAVE to 9), setOf(Sky.CLEAR, Sky.SAND)), Lesson("water", "幫忙澆花", "{name}把最後一點水留給最小的那朵。", Act.CHEER, mapOf(Virtue.GENTLE to 9), setOf(Sky.CLEAR)),
        Lesson("clouds", "躺著看雲", "{name}說那朵像你。你看了很久，真的有點像。", Act.SIT, mapOf(Virtue.STEADY to 9), setOf(Sky.CLEAR, Sky.FOG)), Lesson("draw", "畫今天的天空", "{name}用了七種藍色，說還是不夠。", Act.THINK, mapOf(Virtue.CLEVER to 5, Virtue.GENTLE to 5), setOf(Sky.NIGHT, Sky.SNOW)),
        Lesson("climb", "爬上小山坡", "到山頂的時候，{name}沒有說話，只是把手伸給你。", Act.JUMP, mapOf(Virtue.BRAVE to 5, Virtue.NIMBLE to 5), setOf(Sky.CLEAR)), Lesson("rain", "聽雨的聲音", "{name}數到第一百滴就睡著了。", Act.SLEEP, mapOf(Virtue.STEADY to 5, Virtue.GENTLE to 5), setOf(Sky.RAIN)),
        Lesson("map", "研究探險地圖", "{name}在空白的地方畫了一個叉，說那裡一定有什麼。", Act.POINT, mapOf(Virtue.CLEVER to 5, Virtue.BRAVE to 5), setOf(Sky.FOG, Sky.NIGHT)), Lesson("balance", "走平衡木", "掉下來三次，第四次{name}走到了底。", Act.WALK, mapOf(Virtue.NIMBLE to 5, Virtue.STEADY to 5), setOf(Sky.CLEAR, Sky.SNOW)),
        Lesson("cook", "一起做飯", "{name}偷吃了三口，第三口分給你。", Act.EAT, mapOf(Virtue.GENTLE to 9, Virtue.CLEVER to 4), setOf(Sky.RAIN, Sky.SNOW), Virtue.GENTLE to 2), Lesson("star", "認識星座", "{name}自己連了一個，說那是我們家。", Act.POINT, mapOf(Virtue.CLEVER to 9, Virtue.STEADY to 4), setOf(Sky.NIGHT), Virtue.CLEVER to 2),
        Lesson("swim", "學游泳", "{name}喝了好幾口水，還是說再一次。", Act.JUMP, mapOf(Virtue.NIMBLE to 9, Virtue.BRAVE to 4), setOf(Sky.CLEAR), Virtue.NIMBLE to 2), Lesson("camp", "在外面過夜", "{name}說不怕，然後整晚抓著你的袖子。", Act.SIT, mapOf(Virtue.BRAVE to 9, Virtue.STEADY to 4), setOf(Sky.NIGHT, Sky.CLEAR), Virtue.BRAVE to 2),
        Lesson("still", "靜靜坐一刻鐘", "{name}說，原來安靜也有聲音。", Act.SIT, mapOf(Virtue.STEADY to 9, Virtue.GENTLE to 4), setOf(Sky.FOG, Sky.RAIN), Virtue.STEADY to 2), Lesson("teach", "教小雲朵唱歌", "{name}第一次被叫老師，走路都不一樣了。", Act.CHEER, mapOf(Virtue.GENTLE to 9, Virtue.CLEVER to 9), setOf(Sky.CLEAR, Sky.NIGHT), Virtue.GENTLE to 3))
    val parts = listOf("早上", "下午", "晚上")
    /** Which part of the day the clock [hour] belongs to. */
    fun part(hour: Int): Int = if (hour in 4..11) 0 else if (hour in 12..17) 1 else 2
    fun stage(s: BuddySave): Age = Age.of(s.level)
    /** Four lessons to choose from for each part, others every day. */
    fun offers(s: BuddySave, part: Int): List<Lesson> { val rand = Random(s.today * 31L + part * 7L + 5L); val (more, plain) = lessons.filter { l -> l.need == null || rank(s.growth.points[l.need.first.ordinal]) >= l.need.second }.shuffled(rand).partition { it.need != null }; return more.take(1) + plain.take(4 - more.take(1).size) }
    /** How well it knows a lesson, 1 to 5: after 3, 8, 15 and 25 times. Each step teaches a tenth more. */
    fun mastery(s: BuddySave, l: Lesson): Int = 1 + intArrayOf(3, 8, 15, 25).count { (s.ever["lesson_${l.id}"] ?: 0) >= it }
    private fun turn(s: BuddySave) { val g = s.growth; if (g.day != s.today) { g.day = s.today; g.plan.fill(null) } }
    fun done(s: BuddySave, part: Int): Lesson? = if (s.growth.day != s.today) null else s.growth.plan[part]?.let { id -> lessons.first { it.id == id } }
    /** A part can be used once, from when it begins until the day is over. */
    fun open(s: BuddySave, part: Int, hour: Int): Boolean = done(s, part) == null && part <= part(hour)
    fun waiting(s: BuddySave, hour: Int): Int = (0..2).count { open(s, it, hour) }
    fun learn(s: BuddySave, part: Int, l: Lesson, sky: Sky, hour: Int, r: Random = Random.Default): Learned? { turn(s); if (!open(s, part, hour) || l !in offers(s, part)) return null; s.growth.plan[part] = l.id; val suited = sky in l.skies
        val well = (.9f + .1f * mastery(s, l)) * (if (Nurture.has(s, Talent.LEARN)) 1.2f else 1f); val got = l.gives.mapValues { (_, n) -> ((n + r.nextInt(4)) * (if (suited) 1.5f else 1f) * well).toInt() }; got.forEach { (v, n) -> add(s, v, n) }; if (s.ever["lesson_${l.id}"] == null) write(s, "lesson", l.id); BuddyGame.count(s, "lesson"); BuddyGame.count(s, "lesson_${l.id}")
        return Learned(l, got, suited, BuddyGame.gain(s, Reward(xp = 26))) }
    /** What everyday care teaches, a little and only the first times of a day. */
    fun care(s: BuddySave, key: String) { val (v, n, free) = when (key) { "feed" -> Triple(Virtue.GENTLE, 1, 3); "bath" -> Triple(Virtue.STEADY, 2, 1); "walk" -> Triple(Virtue.NIMBLE, 3, 2); "ball" -> Triple(Virtue.BRAVE, 1, 3); "hug" -> Triple(Virtue.GENTLE, 1, 3); "sleep" -> Triple(Virtue.STEADY, 2, 1); "game" -> Triple(Virtue.CLEVER, 2, 2); "won" -> Triple(Virtue.BRAVE, 3, 3); else -> return }; if (BuddyGame.doneToday(s, "care_$key") >= free) return; BuddyGame.count(s, "care_$key"); add(s, v, n) }
    /** What the garden and the dreams teach. */ fun teach(s: BuddySave, v: Virtue, n: Int) = add(s, v, n)
    private fun add(s: BuddySave, v: Virtue, n: Int) { val g = s.growth; val before = rank(g.points[v.ordinal]); g.points[v.ordinal] = (g.points[v.ordinal] + n).coerceIn(0, MOST); if (rank(g.points[v.ordinal]) > before) { write(s, "rank${rank(g.points[v.ordinal])}", v.name); s.nurture.hearts += rank(g.points[v.ordinal]) - before }; val now = nature(s)?.name ?: ""; if (now.isNotEmpty() && now != g.nature) { g.nature = now; write(s, "nature", now) } }
    /** Stars of a virtue, 0 to 5: 30, 90, 200, 400 and 750 points. */
    fun rank(points: Int): Int = intArrayOf(30, 90, 200, 400, 750).count { points >= it }
    /** What it has been taught most, once it is more than a whim and clearly ahead. */
    fun nature(s: BuddySave): Virtue? { val p = s.growth.points; if (p.sum() < 40) return null; val top = p.indices.maxBy { p[it] }; val second = p.indices.filter { it != top }.maxOf { p[it] }; return if (p[top] >= second * 1.12f + 2) Virtue.entries[top] else Virtue.entries.firstOrNull { it.name == s.growth.nature } }
    /** How much a virtue adds in a fight: 0 to a quarter; its nature counts a little more. */
    fun help(s: BuddySave, v: Virtue): Float = (sqrt(s.growth.points[v.ordinal] / 900f) * .20f).coerceAtMost(.20f) + (if (s.growth.nature == v.name) .05f else 0f)
    /** The size it has reached and nobody has seen yet. The first look only takes note. */
    fun grew(s: BuddySave): Age? { val now = stage(s); if (s.growth.seen < 0) { s.growth.seen = now.ordinal; write(s, "met", now.name); return null }; return if (now.ordinal > s.growth.seen) now else null }
    fun celebrated(s: BuddySave) { val now = stage(s); if (now.ordinal > s.growth.seen) { s.growth.seen = now.ordinal; write(s, "stage", now.name) } }
    fun note(s: BuddySave, what: String, word: String) = write(s, what, word)
    private fun write(s: BuddySave, what: String, word: String) { s.growth.diary += GrowthSave.Page(s.days.coerceAtLeast(1), what, word); while (s.growth.diary.size > DIARY) s.growth.diary.removeAt(0) }
    /** A diary line in words. */
    fun tell(p: GrowthSave.Page, name: String): String { val v = trd(Virtue.entries.firstOrNull { it.name == p.word }?.label ?: ""); val st = trd(Age.entries.firstOrNull { it.name == p.word }?.label ?: "")
        return when { p.what == "met" -> say("開始寫{name}的成長日記。", "name" to name); p.what == "stage" -> say("{name}長大了，現在是{word}期。", "name" to name, "word" to st); p.what == "nature" -> say("{name}變成{word}的孩子。", "name" to name, "word" to v); p.what.startsWith("rank") -> say("{word}到了 {n} 顆星。", "word" to v, "n" to p.what.removePrefix("rank")); p.what == "talent" -> say("學會了「{what}」。", "what" to trd(Talent.entries.firstOrNull { it.name == p.word }?.label ?: "")); p.what == "dream" -> say("夢見了「{what}」。", "what" to trd(Dream.entries.firstOrNull { it.name == p.word }?.label ?: "")); p.what == "lesson" -> say("第一次{what}。", "what" to trd(lessons.firstOrNull { it.id == p.word }?.label ?: "")); else -> "" } }
}

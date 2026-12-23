package io.atmos.weather.widgets.game

import kotlin.math.abs
import kotlin.random.Random

/** The four things an answer leans towards, each with its other side. A choice moves one of them; where they stand shapes what comes. */
enum class Belief(val label: String, val other: String) { MEMORY("記得", "遺忘"), FAITH("相信", "懷疑"), STAY("留下", "離開"), COMPANY("一起", "獨自") }

/** One answer: what is said, which way it leans (+1 the first side, -1 the other), and what follows. */
class Answer(val text: String, val belief: Belief, val way: Int, val echo: String = "", val stage: Story.Line? = null)
/** A forecast that asks something. [key] never changes: it is how a save remembers the answer. */
class Chapter(val key: String, val title: String, val place: String, val beasts: List<Beast>, val boss: Beast, val opening: List<String>, val question: String, val answers: List<Answer>, val closing: String)

/** What a save keeps of the story: how far, what was answered (chapter → answer), and the beliefs. */
class StorySave { var chapter = 0; val answers = LinkedHashMap<String, Int>(); val beliefs = IntArray(Belief.entries.size); var seed = 0L }

/**
 * 《沒有人看見的天氣》. Weather only happens once somebody has looked up; what nobody saw falls to the
 * back of the sky, and the buddy is one of those days. Twelve written chapters, each a question
 * without a right answer. After them the road: people met on it, each looking for something, for as
 * long as one walks. Such a story has three chapters – the meeting, the clue, the answer – and is put
 * together from who it is (84), what they look for (12), which weather is in the way (9) and what
 * nobody knew (8): 72,576 stories, and none comes twice before all have been told. What was promised
 * in the first chapter is remembered in the third, the clue and the hint of the second come true in
 * it, and the one who was helped writes a card that arrives at the next beginning.
 */
object Story {
    private fun a(text: String, belief: Belief, way: Int, echo: String = "") = Answer(text, belief, way, echo)
    private val M = Belief.MEMORY; private val F = Belief.FAITH; private val S = Belief.STAY; private val T = Belief.COMPANY
    val written = listOf(
        Chapter("dawn", "沒有人記得的早晨", "meadow", listOf(Beast.PUFF, Beast.DROP), Beast.PUFF, listOf("那天早上沒有下雨，也沒有放晴。沒有人抬頭，所以那天的天空沒有形狀。", "{name}從草叢裡醒來，第一句話是：「我是哪一天？」", "遠處的烏雲說，沒被看見的天氣，就不算發生過。"),
            "一件沒有人看見、也沒有人記得的事，算是發生過嗎？", listOf(a("算。發生就是發生。", M, 1, "{name}點點頭，把這句話收進口袋，說以後會用到。"), a("不算。被記得才開始存在。", T, 1, "{name}靠近你一點：「那你要一直看著我喔。」"), a("要看是誰在問。", F, -1, "{name}想了很久：「那現在是我在問，還是你在問？」")), "烏雲散開，露出一扇很舊的門。門上寫著：天空的背面。"),
        Chapter("clock", "準時的雨", "beach", listOf(Beast.DROP, Beast.PUFF), Beast.DROP, listOf("這座城市的預報從來沒有錯過。三點零七分下雨，就是三點零七分。", "每個人都帶著傘，但沒有人再抬頭。", "雨滴精抱著時刻表哭：「如果我今天不想下呢？」"),
            "預報永遠準確的世界，還有自由嗎？", listOf(a("有。知道結果，還是可以選擇怎麼走過去。", F, 1, "{name}把傘收起來：「那我們就淋得漂亮一點。」"), a("沒有。被說中的選擇，不是選擇。", F, -1, "時刻表上有一格變成空白。沒有人知道那一分鐘會發生什麼事。"), a("把時刻表撕掉。", S, -1, "紙片飛上天，變成今年第一場沒有名字的雨。")), "三點零八分，全城的人第一次同時抬頭。"),
        Chapter("cloud", "同一朵雲", "castle", listOf(Beast.PUFF, Beast.TWISTER), Beast.TWISTER, listOf("雲每一秒都在換掉自己的一部分。到了晚上，早上的那朵已經一滴不剩。", "雲還是說：「我是我。」", "{name}摸摸自己的臉。那張臉，是你一點一點捏出來的。"),
            "把{name}的臉、顏色和身體全部換掉，牠還是牠嗎？", listOf(a("是。叫牠的時候，牠會回頭。", M, 1, "你叫了牠的名字。牠回頭了。"), a("不是。但是新的牠，也值得認識。", M, -1, "{name}伸出手：「你好，初次見面，請多指教。」"), a("「同一個」只是我們方便的說法。", F, -1, "雲笑了，笑到一半就變成另一朵雲。")), "天黑之後，沒有人分得出哪一朵是原來的。大家還是各自回家。"),
        Chapter("rainbow", "彩虹的證人", "mist", listOf(Beast.GHOST, Beast.DROP), Beast.GHOST, listOf("彩虹不在天上。它在陽光、水滴和眼睛剛好排成一線的地方。", "兩個站在一起的人，看見的是兩道不同的彩虹。", "迷霧靈說：「我在這裡等了三百年，沒有人來。所以我從來沒有漂亮過。」"),
            "沒有人看見的彩虹，存在過嗎？", listOf(a("存在過。美不需要證人。", T, -1, "迷霧靈第一次沒有哭。它說，那它可以自己看自己。"), a("不存在。所以我們來當證人。", T, 1, "你們三個站成一排。三道彩虹，沒有一道一樣。"), a("它是一個邀請，不是一件東西。", F, 1, "{name}舉起手，光從指縫漏下來，掉成七種顏色。")), "霧散的時候，地上多了一個位子，剛好夠下一個人站。"),
        Chapter("erase", "刪掉那一天", "frost", listOf(Beast.SNOWBALL, Beast.HAIL), Beast.SNOWBALL, listOf("雪地裡有一台機器，只有一個按鈕：刪除最難過的一天。", "排隊的人很多。走出來的人都笑著，只是他們不再唱歌了。", "雪球怪是那些被刪掉的日子，滾在一起長大的。"),
            "能刪掉最難過的那一天，你刪不刪？", listOf(a("不刪。那天也是我。", M, 1, "雪球怪停下來，把一小塊雪還給你。裡面有一首歌。"), a("刪。先讓自己好過一點。", M, -1, "按鈕按下去，什麼聲音也沒有。{name}說，牠會替你記得你很勇敢。"), a("先留著，等我準備好再說。", S, 1, "機器把按鈕蓋上蓋子。蓋子上寫：不急。")), "雪停了。大家發現，隊伍其實可以不用排。"),
        Chapter("roads", "風暴的兩條路", "valley", listOf(Beast.SPIKE, Beast.TWISTER), Beast.TYPHOON, listOf("颱風停在海上，問你要往哪裡走。", "左邊是一座有五百盞燈的城。右邊是一座燈塔，和燈塔裡的一個人。", "風暴說：「我總要登陸。你不選，也是一種選。」"),
            "你要替風暴選一條路嗎？", listOf(a("往右。五百比一多。", T, -1, "燈塔的人遠遠揮手。他說他早就知道，只是想有人親口告訴他。"), a("我不選。不該由我決定誰的燈熄掉。", S, -1, "風暴在海上等了三天，累了，變成一場普通的雨。那三天，沒有人睡得著。"), a("叫醒所有人，一起面對。", T, 1, "五百盞燈一盞一盞亮起來。燈塔也轉過來，照著回家的路。")), "後來沒有人記得風有多大，只記得那天晚上很亮。"),
        Chapter("machine", "完美的晴天", "desert", listOf(Beast.FLAME, Beast.TWISTER), Beast.FLAME, listOf("有一個地方永遠是二十三度、微風、藍天，每個人都很快樂。", "門口寫著：這裡的快樂是真的，只有世界是假的。", "熱浪魔守著出口。它說，從來沒有人想出來。"),
            "假的晴天，給你真的快樂，你要住進去嗎？", listOf(a("不要。我想淋真的雨。", S, -1, "你一走出來就被淋濕。{name}笑得比裡面任何一個人都大聲。"), a("要。快樂是真的就夠了。", S, 1, "你們住了一天。{name}小聲說：「好奇怪，沒有雲，我就不知道時間過了。」"), a("如果分不出來，真假還有差別嗎？", F, -1, "熱浪魔愣住了，開始檢查自己是不是畫上去的。")), "出口其實沒有鎖。牌子的背面寫著：歡迎回來。"),
        Chapter("valley", "回聲谷的寄物處", "valley", listOf(Beast.SPIKE, Beast.GHOST), Beast.SPIKE, listOf("山谷會把你說過的話還給你，只是會晚幾年。", "今天傳回來的，是你小時候說過的一個願望。", "雷雷獸說：「那個小孩把這件事寄放在我這裡。你要不要領回去？」"),
            "你欠以前的自己一個交代嗎？", listOf(a("欠。我去把它做完。", M, 1, "雷聲變得很輕，像有人在旁邊鼓掌。"), a("不欠。他不認識現在的我。", M, -1, "山谷把願望放走了。它飛得很高，看起來很輕鬆。"), a("我想先跟他聊一聊。", T, 1, "你對著山谷說了很久。回聲只回了一句：「原來你長這樣。」")), "幾年以後，會有人聽見你今天說的話。"),
        Chapter("flake", "最後一片雪", "frost", listOf(Beast.HAIL, Beast.SNOWBALL), Beast.HAIL, listOf("雪人每融化一片，就問一次：「我還算雪人嗎？」", "它已經問了四千次，每一次大家都說算。", "現在只剩最後一片。"),
            "從哪一片開始，它就不再是雪人了？", listOf(a("從沒有人再叫它雪人開始。", T, 1, "大家圍成一圈，一起叫它的名字。那一片雪，撐了整個冬天。"), a("沒有那一片。界線是我們畫的。", F, -1, "冰雹蟹把地上的線擦掉，發現自己一直站在兩邊。"), a("它沒有消失，它去當河了。", S, -1, "春天的時候，{name}在河邊聽見有人問：「我還算河嗎？」")), "最後一片雪落在你的手上，沒有融化，也沒有說話。"),
        Chapter("market", "別人眼中的你", "market", listOf(Beast.GHOST, Beast.FLAME), Beast.GHOST, listOf("夜市有一個攤位，賣的是別人眼中的你。", "每一個都很像，每一個都差一點。", "老闆說：「你買回去的那一個，會慢慢變成你。」"),
            "別人眼中的你，和你自己，哪一個比較真？", listOf(a("我自己。只有我全程在場。", T, -1, "老闆送你一面空的鏡框：「這個不用錢，本來就是你的。」"), a("別人。我看不見自己的背影。", T, 1, "{name}繞到你背後看了看：「你的背影，看起來很想被叫住。」"), a("都是真的，只是時間不同。", F, 1, "攤位上的你們同時轉過頭，互相點了點頭。")), "收攤以後，燈還亮著。留著影子，比較好找路。"),
        Chapter("eye", "颱風眼裡的茶", "eye", listOf(Beast.TWISTER, Beast.SPIKE), Beast.TYPHOON, listOf("颱風的正中央沒有風。有人在那裡擺了一張桌子和兩杯茶。", "颱風王說：「留下來吧。走出去，每個方向都是風。」", "茶很好喝，而且永遠不會涼。"),
            "如果平靜只在原地，你要留下嗎？", listOf(a("留下。能喝完一杯茶，就是勝利。", S, 1, "你們喝了一杯。颱風王說，幾百年來，第一次有人把茶喝完。"), a("走。平靜是帶得走的東西。", S, -1, "你把茶杯放進口袋。風裡面，有一小塊地方是安靜的。"), a("請颱風也坐下。", T, 1, "颱風王坐下來的那一刻，外面的風全部停了。原來它只是一直站著。")), "桌上多了第三杯茶。不知道是給誰的。"),
        Chapter("day", "你是哪一天", "aurora", listOf(Beast.GHOST, Beast.HAIL), Beast.TYPHOON, listOf("門的最後面，是一個很普通的下午。沒有雨，也沒有特別的雲。", "{name}說：「我想起來了。我是你低頭的那一天。」", "「那天你很累，沒有抬頭。所以我一直在等，等你看我一眼。」"),
            "找回那一天之後，{name}要去哪裡？", listOf(a("留在我身邊。", S, 1, "牠說好，又補了一句：「可是偶爾也要看看今天的天空。」"), a("回到天上，當一場真正的天氣。", S, -1, "那天傍晚的雲特別像牠。隔天早上，牠又坐在你旁邊：「上班也可以通勤啊。」"), a("去找其他沒有被看見的日子。", F, 1, "牠背起小背包：「那要快一點，沒有人看見的天氣，比看見的多很多。」")), "門關上的時候，你聽見後面還有很多扇門，一扇一扇打開。"))

    val echoOpenings = listOf("有一扇門自己打開了。門後的天氣，沒有名字。", "今天的天空長得像一個問題。", "{name}撿到一張預報，日期是昨天，內容是明天。", "路邊有人在賣二手的晴天，標籤上寫著：用過一次，還很新。", "雨下到一半停在空中，像是忘了自己要說什麼。", "有一朵雲一直跟著你們。它說它迷路了，但不想回家。",
        "夜裡傳來敲門聲。門外是一陣風，它說它只是想確認有人在。", "天空少了一塊。缺口的形狀，剛好和你們認識的某個人一樣。", "所有的時鐘都停在同一刻，只有雲還在走。", "{name}說牠做了一個夢，夢見自己不是天氣，而是看天氣的人。", "山頂有一座郵筒，收信人都寫著：以後的我。", "地上的水窪裡，是另一片天空，而且正在下雪。")
    val echoQuestions = listOf(
        "如果明天和今天一模一樣，明天算是新的一天嗎？" to listOf(a("算，因為我又活了一次。", F, 1), a("不算，重複不是前進。", S, -1), a("要到後天才知道。", F, -1)),
        "一個秘密告訴了雲，還算秘密嗎？" to listOf(a("算，雲不會說。", F, 1), a("不算，說出口就變了。", F, -1), a("說給雲聽，就是為了讓它飄走。", M, -1)),
        "為了保護一個人說的謊，是傘還是雨？" to listOf(a("是傘。", T, 1), a("是雨。", F, -1), a("先是傘，後來是雨。", M, 1)),
        "如果沒有人會知道，你還會做同樣的選擇嗎？" to listOf(a("會。我知道就夠了。", T, -1), a("不一定，這樣說才誠實。", F, -1), a("會，因為風會知道。", F, 1)),
        "忘記一個人，是失去他，還是放他走？" to listOf(a("是失去。", M, 1), a("是放他走。", M, -1), a("是換一種方式留著。", S, 1)),
        "幸運是天氣，還是氣候？" to listOf(a("是天氣，一陣一陣的。", M, -1), a("是氣候，要很久才看得出來。", S, 1), a("是出門前有沒有抬頭。", F, 1)),
        "完全懂一個人，和一直想懂他，哪一個比較近？" to listOf(a("完全懂他。", S, 1), a("一直想懂他。", T, 1), a("保持一點距離，才看得清楚。", T, -1)),
        "如果只能留下一種天氣，你要留哪一種？" to listOf(a("晴天。", F, 1), a("雨天。", M, 1), a("都不留，讓它自己決定。", S, -1)),
        "走錯的路，算不算路？" to listOf(a("算，風景是真的。", S, 1), a("不算，但它教我轉彎。", S, -1), a("沒有走錯，只有走到。", F, 1)),
        "你想被記得，還是想被理解？" to listOf(a("被記得。", M, 1), a("被理解。", T, 1), a("都不用，我在就好。", T, -1)),
        "影子是光的缺席，還是光的證明？" to listOf(a("是缺席。", F, -1), a("是證明。", F, 1), a("是陪伴。", T, 1)),
        "等待的時候，時間是在流走，還是在累積？" to listOf(a("在流走。", S, -1), a("在累積。", S, 1), a("看等的是誰。", T, 1)))
    val echoTurns = listOf("天空想了一下，把你的答案寫成一朵雲。", "{name}沒有說話，只是把手放到你的手上。", "遠處的雷答了一聲，聽不出是同意還是嘆氣。", "你的答案落在地上，長出一株很小的草。", "風把這句話帶走了。它說會還，但沒有說什麼時候。", "{name}問：「那你小時候也這樣想嗎？」", "有一顆星星亮了一下，像是做了記號。", "沒有對，也沒有錯。只是從這裡開始，路往左彎。", "你聽見自己的聲音，比想像中還要確定。", "門後面有人輕輕笑了，那個笑聲很像你。")
    val echoClosings = listOf("門關上了。鑰匙孔裡，還看得見一點光。", "{name}打了個哈欠：「明天的天空，也會有問題嗎？」", "你們走了很遠才發現，雨一直下在別的地方。", "這一天被記下來了，雖然只有你們知道。", "天空的背面，又少了一格空白。", "有些雲散了，有些雲只是換了地方。", "{name}把今天摺成紙飛機，往還沒發生的方向丟出去。", "你回頭看，來的路已經長滿了花。", "什麼都沒有解決，可是你們都覺得輕了一點。", "遠方亮起一盞燈，像是有人替你們留的。")
    /** A line for whoever leans far to one side: first side, other side, for each belief. */
    val leaning = listOf("你記得的事太多，門認得你，自己先開了。" to "你走過的地方很乾淨，連腳印都沒有怨言。", "相信走在前面，替你們把霧推開。" to "懷疑走在後面，替你們數有沒有少了什麼。", "這裡的椅子都替你留著。" to "你的鞋子比你先醒來。", "影子比人還要多，沒有人問為什麼。" to "安靜是你帶來的客人，大家都對它很有禮貌。")
    /** The answers that were not given come back. */
    val returned = listOf("怪獸擋在路中央。它說：「我是你沒有選的那句話：{answer}」", "牆上有一行字，是很久以前你沒有說出口的：{answer}", "有人替你說出了另一個答案：{answer}", "{name}在口袋裡找到一張紙條，上面寫著：{answer}")
    internal val places = listOf("meadow", "beach", "castle", "mist", "frost", "valley", "desert", "market", "eye", "aurora", "sakura", "ocean", "space", "camp", "moon", "onsen")

    /**
     * One line of the story: the text as written, and the answer to be put into it, if any. [who] says it
     * or is what it is about – n the road itself, g the guest, m the companion, h the traveller, b the
     * beast – with which expression ([mien]) and movement ([act]).
     */
    class Line(val text: String, val answer: String? = null, val who: Char = 'n', val mien: String? = null, val act: String? = null)
    /** [before]: told after the last fight, before the question. [over]: the words over the title; [guest]: who walks along. */
    class Told(val chapter: Chapter, val lines: List<Line>, val echo: Boolean, val before: List<Line> = emptyList(), val closing: Line = Line(chapter.closing), val over: String = "第 {n} 章", val guest: Int = -1, val foe: Beast? = null)

    const val WRITTEN = 12
    /** The parts of one story of the road. */
    class Plot(val guest: Int, val wish: Int, val trouble: Int, val truth: Int)
    val plots: Int get() = Tales.guests.size * Tales.wishes.size * Tales.troubles.size * Tales.truths.size
    /** Story [i] of the road for this save: walks through every plot once, and nothing that made up one story is in the next. */
    fun plot(seed: Long, i: Int): Plot { val r = Random(seed * 31 + 7); val size = intArrayOf(Tales.guests.size, Tales.wishes.size, Tales.troubles.size, Tales.truths.size); val all = plots
        val first = (1 until size[0] - 1).filter { a -> size.all { gcd(a, it) == 1 } }.random(r); var step = first; var unit = size[0]; for (k in 1..3) { step += unit * (1 + r.nextInt(size[k] - 2)); unit *= size[k] }
        var x = Math.floorMod(r.nextInt(all) + step.toLong() * i, all.toLong()).toInt(); val g = x % size[0]; x /= size[0]; val w = x % size[1]; x /= size[1]; val b = x % size[2]; x /= size[2]; return Plot(g, w, b, x) }
    private fun gcd(a: Int, b: Int): Int = if (b == 0) a else gcd(b, a % b)

    /** Chapter [n] (0 the first) for this save. The same save always gets the same chapter, however often it is opened. */
    fun chapter(n: Int, s: StorySave): Told {
        written.getOrNull(n)?.let { c -> return Told(c, c.opening.mapIndexed { i, x -> staged(x, c, i) }, false, closing = staged(c.closing, c, 3)) }
        val arc = (n - WRITTEN) / 3; val part = (n - WRITTEN) % 3; val p = plot(s.seed, arc); val g = Tales.guests[p.guest]; val w = Tales.wishes[p.wish]; val b = Tales.troubles[p.trouble]; val t = Tales.truths[p.truth]; val r = Random(s.seed xor (n * 0x9E3779B9L)); val whole = Random(s.seed xor (arc * 0x51ED270BL)); val promise = Tales.promises[whole.nextInt(Tales.promises.size)]
        // Each walks its list in an order of its own, so an opening or a farewell only comes back after all the others.
        fun turn(all: List<String>, salt: Int): String { val k = n - WRITTEN; return all.shuffled(Random(s.seed + k / all.size * 977L + salt))[k % all.size] }
        val where = places.shuffled(whole); val others = Beast.entries.filter { it != b.beast && it != Beast.TYPHOON }.shuffled(whole); val open = Line(turn(echoOpenings, 1)); val end = Line(turn(echoClosings, 2)); val key = "tale$arc.$part"
        val strong = Belief.entries.maxByOrNull { abs(s.beliefs[it.ordinal]) }!!; val lean = s.beliefs[strong.ordinal]; val lines = ArrayList<Line>()
        return when (part) {
            0 -> { if (arc > 0) lines += Tales.guests[plot(s.seed, arc - 1).guest].card; lines += open; lines += g.met; lines += w.told; lines += b.cause
                Told(Chapter(key, w.title, where[0], listOf(others[0], others[1]), others[2], lines.map { it.text }, promise.question, promise.answers, end.text), lines, true, closing = end, over = Tales.parts[0], guest = p.guest, foe = b.beast) }
            1 -> { lines += open; if (abs(lean) >= 3) lines += Line(leaning[strong.ordinal].let { if (lean > 0) it.first else it.second }); lines += g.habit; lines += w.clue; unspoken(s).takeIf { it.isNotEmpty() && r.nextInt(3) == 0 }?.random(r)?.let { lines += Line(returned.random(r), it.text) }; lines += b.sign; lines += t.hint
                val q = echoQuestions[p.wish]; val echoes = echoTurns.shuffled(r); Told(Chapter(key, w.title, where[1], listOf(others[3], others[0]), others[4], lines.map { it.text }, q.first, q.second.mapIndexed { i, x -> Answer(x.text, x.belief, x.way, echoes[i], staged(echoes[i], null, i)) }, end.text), lines, true, closing = end, over = Tales.parts[1], guest = p.guest, foe = b.beast) }
            else -> { lines += promise.recalled[s.answers["tale$arc.0"] ?: 0]; lines += w.found; lines += b.faced
                Told(Chapter(key, w.title, where[2], listOf(others[1], others[3]), b.beast, lines.map { it.text }, t.question, t.answers.map { Answer(it.text, it.belief, it.way, t.end.text, t.end) }, g.farewell.text), lines, true, before = listOf(b.after, t.told), closing = g.farewell, over = Tales.parts[2], guest = p.guest, foe = b.beast) } }
    }
    /** How the written chapters are played: expression and movement for each line and the closing one. */
    private val directions = mapOf("dawn" to "n h:look m:confused:look b n:look", "clock" to "n n b:roar n", "cloud" to "n b m:curious:look n", "rainbow" to "n n b n", "erase" to "n n:sad b n", "roads" to "b h:serious:look b n", "machine" to "n h:suspicious:look b n", "valley" to "n h:listen:look b n:look", "flake" to "n n:sad h:worried:look n:touched", "market" to "n h:suspicious:look g n", "eye" to "n b h:calm:sit n:curious", "day" to "n m:touched:give m:teary:look n:amazed:look")
    private fun staged(x: String, c: Chapter?, i: Int): Line { val d = c?.let { directions[it.key] }?.split(' ')?.getOrNull(i)?.split(':'); if (d != null) return if (d[0].length == 1) Line(x, null, d[0][0], d.getOrNull(1)?.takeIf { Mien[it] != null }, d.getOrNull(2) ?: d.getOrNull(1)?.takeIf { Mien[it] == null }) else Line(x)
        return if (x.startsWith("{name}")) Line(x, null, 'm', "smile", "talk") else Line(x) }
    /** Every answer that was possible and not given, of the written chapters already answered. */
    fun unspoken(s: StorySave): List<Answer> = written.flatMap { c -> val given = s.answers[c.key] ?: return@flatMap emptyList(); c.answers.filterIndexed { i, _ -> i != given } }
    fun answer(s: StorySave, told: Told, i: Int): Answer { val x = told.chapter.answers[i]; if (told.chapter.key !in s.answers) { s.beliefs[x.belief.ordinal] = (s.beliefs[x.belief.ordinal] + x.way).coerceIn(-20, 20); s.answers[told.chapter.key] = i; while (s.answers.size > 60) s.answers.keys.firstOrNull { it.startsWith("echo") || it.startsWith("tale") && it != told.chapter.key && !it.startsWith(told.chapter.key.substringBefore('.') + ".") }?.let { s.answers.remove(it) } ?: break }; return x }
}

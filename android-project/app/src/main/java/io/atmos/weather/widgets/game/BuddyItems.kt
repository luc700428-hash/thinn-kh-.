package io.atmos.weather.widgets.game

/** Where something is worn, held or shown. */
enum class Slot(val label: String) { HAT("帽子"), GLASSES("眼鏡"), NECK("脖子"), HAND("手上"), AURA("光效"), SCENE("場景") }

/** [shards]: what a second one of the same turns into; [price]: what one costs in shards. */
enum class Rarity(val label: String, val color: Long, val glow: Long, val shards: Int, val price: Int) {
    R("R", 0xFF5AA9E6, 0xFFBFE3FF, 5, 60), SR("SR", 0xFFAF7BFF, 0xFFE3D0FF, 20, 200),
    SSR("SSR", 0xFFFFB020, 0xFFFFE9B0, 80, 700), UR("UR", 0xFFFF5C8A, 0xFFFFD0E6, 240, 1800)
}

/** One thing the buddy can wear or live in. [level] > 0: given at that level; [event]: only from that event; otherwise from the capsules. */
class Item(val id: String, val name: String, val slot: Slot, val rarity: Rarity, val level: Int = 0, val event: Event? = null, val start: Boolean = false) {
    val fromCapsule: Boolean get() = level == 0 && event == null && !start
}

/** The whole wardrobe. An id is stored in saves: never rename one, never reuse one. */
object BuddyItems {
    val all: List<Item> = buildList {
        fun add(slot: Slot, rarity: Rarity, vararg pairs: Pair<String, String>) = pairs.forEach { add(Item(it.first, it.second, slot, rarity)) }
        add(Slot.HAT, Rarity.R, "beanie_red" to "紅色毛帽", "beanie_blue" to "藍色毛帽", "straw" to "草帽", "cap" to "鴨舌帽", "sprout" to "小樹芽", "chef" to "廚師帽", "rainhat" to "黃色雨帽")
        add(Slot.HAT, Rarity.SR, "cat" to "貓耳", "bunny" to "兔耳", "flower" to "花冠", "party" to "派對帽", "wizard" to "魔法帽")
        add(Slot.HAT, Rarity.SSR, "helmet" to "太空頭盔", "dragon" to "龍角")
        add(Slot.HAT, Rarity.UR, "crown" to "金色皇冠", "halo" to "天使光環")
        add(Slot.GLASSES, Rarity.R, "round" to "圓框眼鏡", "shades" to "墨鏡", "threed" to "3D 眼鏡")
        add(Slot.GLASSES, Rarity.SR, "hearts" to "愛心眼鏡", "stars" to "星星眼鏡")
        add(Slot.GLASSES, Rarity.SSR, "visor" to "未來面罩")
        add(Slot.NECK, Rarity.R, "scarf_red" to "紅圍巾", "scarf_green" to "綠圍巾", "bow" to "小領結", "bell" to "金鈴鐺")
        add(Slot.NECK, Rarity.SR, "lei" to "花圈項鍊", "pearls" to "珍珠項鍊")
        add(Slot.NECK, Rarity.SSR, "cape" to "英雄披風")
        add(Slot.HAND, Rarity.R, "umbrella" to "透明雨傘", "balloon" to "紅氣球", "boba" to "珍珠奶茶", "icecream" to "冰淇淋")
        add(Slot.HAND, Rarity.SR, "kite" to "風箏", "sparkler" to "仙女棒")
        add(Slot.HAND, Rarity.SSR, "wand" to "魔法杖")
        add(Slot.HAND, Rarity.UR, "rainbow" to "彩虹雨傘")
        add(Slot.AURA, Rarity.R, "bubbles" to "泡泡", "leaves" to "落葉")
        add(Slot.AURA, Rarity.SR, "petals" to "花瓣", "love" to "愛心", "notes" to "音符")
        add(Slot.AURA, Rarity.SSR, "fireflies" to "螢火蟲", "snow" to "雪花")
        add(Slot.AURA, Rarity.UR, "galaxy" to "銀河星塵")
        add(Slot.SCENE, Rarity.R, "meadow" to "青草坡", "beach" to "海邊")
        add(Slot.SCENE, Rarity.SR, "peaks" to "雪山", "market" to "夜市", "onsen" to "溫泉", "sakura" to "櫻花林")
        add(Slot.SCENE, Rarity.SSR, "ocean" to "海底", "space" to "太空站")
        add(Slot.SCENE, Rarity.UR, "aurora" to "極光湖")
        // From the first day, and along the way to Lv.99.
        add(Item("weather", "跟著天氣", Slot.SCENE, Rarity.R, start = true))
        add(Item("camp", "星空露營", Slot.SCENE, Rarity.SR, level = 10))
        add(Item("grad", "畢業帽", Slot.HAT, Rarity.SR, level = 20))
        add(Item("monocle", "單片眼鏡", Slot.GLASSES, Rarity.SR, level = 30))
        add(Item("laurel", "月桂冠", Slot.HAT, Rarity.SSR, level = 50))
        add(Item("castle", "雲端城堡", Slot.SCENE, Rarity.SSR, level = 75))
        add(Item("starcrown", "星耀王冠", Slot.HAT, Rarity.UR, level = 99))
        // Only during their own days.
        add(Item("santa", "聖誕帽", Slot.HAT, Rarity.SR, event = Event.CHRISTMAS))
        add(Item("antler", "馴鹿角", Slot.HAT, Rarity.SR, event = Event.CHRISTMAS))
        add(Item("cabin", "雪夜小屋", Slot.SCENE, Rarity.SSR, event = Event.CHRISTMAS))
        add(Item("fireworks", "煙火", Slot.AURA, Rarity.SSR, event = Event.NEW_YEAR))
        add(Item("redpacket", "紅包", Slot.HAND, Rarity.SR, event = Event.SPRING))
        add(Item("lantern", "花燈", Slot.HAND, Rarity.SR, event = Event.LANTERN))
        add(Item("rose", "玫瑰", Slot.HAND, Rarity.SR, event = Event.VALENTINE))
        add(Item("jester", "小丑帽", Slot.HAT, Rarity.SR, event = Event.APRIL_FOOLS))
        add(Item("disguise", "鬍子眼鏡", Slot.GLASSES, Rarity.SR, event = Event.APRIL_FOOLS))
        add(Item("upside", "顛倒世界", Slot.SCENE, Rarity.SSR, event = Event.APRIL_FOOLS))
        add(Item("zongzi", "粽子", Slot.HAND, Rarity.SR, event = Event.DRAGON_BOAT))
        add(Item("pomelo", "柚子帽", Slot.HAT, Rarity.SR, event = Event.MID_AUTUMN))
        add(Item("moon", "團圓月夜", Slot.SCENE, Rarity.SSR, event = Event.MID_AUTUMN))
        add(Item("pumpkin", "南瓜帽", Slot.HAT, Rarity.SR, event = Event.HALLOWEEN))
    }
    private val byId = all.associateBy { it.id }
    operator fun get(id: String?): Item? = byId[id]
    val capsule: Map<Rarity, List<Item>> = all.filter { it.fromCapsule }.groupBy { it.rarity }
}

/** The year's events: when each is on, what is found on walks during it, and what the buddy says. */
enum class Event(val label: String, val token: String, val line: String) {
    NEW_YEAR("新年活動", "煙火棒", "新的一年，也請多多指教！"),
    SPRING("春節活動", "紅包", "恭喜發財，紅包拿來！"),
    LANTERN("元宵活動", "燈謎", "來猜燈謎，吃湯圓！"),
    VALENTINE("情人節活動", "巧克力", "這顆巧克力是給你的"),
    APRIL_FOOLS("愚人節活動", "惡作劇券", "今天我說的話，不要全部相信喔"),
    DRAGON_BOAT("端午活動", "香包", "一起划龍舟，嘿咻嘿咻！"),
    MID_AUTUMN("中秋活動", "月餅", "月亮好圓，一起賞月"),
    HALLOWEEN("萬聖節活動", "糖果", "不給糖，就搗蛋！"),
    CHRISTMAS("聖誕活動", "禮物", "今年我有當乖寶寶！");

    val items: List<Item> get() = BuddyItems.all.filter { it.event == this }

    /** First and last day of the event that belongs to [year]. */
    fun days(year: Int): Pair<java.time.LocalDate, java.time.LocalDate> {
        fun d(m: Int, day: Int) = java.time.LocalDate.of(year, m, day)
        val c = io.atmos.weather.festival.FestivalCalendar
        return when (this) {
            NEW_YEAR -> d(12, 30) to d(12, 30).plusDays(4)
            SPRING -> c.lunarNewYear(year).let { it.minusDays(2) to it.plusDays(7) }
            LANTERN -> c.lunar(year, 1, 15).let { it.minusDays(2) to it.plusDays(2) }
            VALENTINE -> d(2, 12) to d(2, 16)
            APRIL_FOOLS -> d(3, 30) to d(4, 3)
            DRAGON_BOAT -> c.lunar(year, 5, 5).let { it.minusDays(3) to it.plusDays(3) }
            MID_AUTUMN -> c.lunar(year, 8, 15).let { it.minusDays(4) to it.plusDays(3) }
            HALLOWEEN -> d(10, 25) to d(11, 1)
            CHRISTMAS -> d(12, 18) to d(12, 27)
        }
    }
    companion object {
        class Run(val event: Event, val from: java.time.LocalDate, val to: java.time.LocalDate) { val key: String get() = "${event.name}-${from.year}" }
        private fun around(day: java.time.LocalDate) = (day.year - 1..day.year + 1).flatMap { y -> entries.map { e -> e.days(y).let { Run(e, it.first, it.second) } } }
        fun on(day: java.time.LocalDate): Run? = around(day).filter { day >= it.from && day <= it.to }.minByOrNull { it.to }
        fun coming(day: java.time.LocalDate): List<Run> = around(day).filter { it.to >= day }.sortedBy { it.from }.distinctBy { it.event }
    }
}

/** What there is to eat. [likes]: how much it cheers up; [price] 0 is always there. */
enum class Food(val label: String, val price: Int, val fills: Float, val joy: Float) {
    RICE("飯糰", 0, 18f, 2f), SWEET_POTATO("烤地瓜", 8, 26f, 4f), DUMPLING("小籠包", 12, 30f, 6f), PINEAPPLE("鳳梨酥", 14, 16f, 10f),
    TANGYUAN("湯圓", 16, 24f, 9f), BUBBLE_TEA("珍珠奶茶", 18, 14f, 14f), MANGO_ICE("芒果冰", 22, 18f, 16f), CAKE("草莓蛋糕", 30, 34f, 18f);
    companion object { /** What the buddy feels like eating today: worth twice the joy. */ fun craving(day: Long): Food = entries[1 + Math.floorMod(day * 5 + 2, (entries.size - 1).toLong()).toInt()] }
}

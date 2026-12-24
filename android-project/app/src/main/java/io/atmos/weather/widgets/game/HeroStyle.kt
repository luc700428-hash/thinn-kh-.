package io.atmos.weather.widgets.game

import io.atmos.weather.widgets.game.three.Clay
import io.atmos.weather.widgets.game.three.Form3
import io.atmos.weather.widgets.game.three.Sculpt
import org.json.JSONObject
import kotlin.random.Random

/** The traveller: a face and a body of its own, hair put together from pieces, ears, tail, skin and clothes. Kept in the save beside the companion's looks. */
internal class HeroStyle {
    var look = plain(); var bang = 0; var side = 0; var rear = 0; var ears = 0; var tail = 0; var hairColor = 0; var skin = 1; var outfit = 0; var cape = true; var tall = 1f; /** A boy; otherwise a girl. */ var boy = false; /** From the wardrobe, by the shop's names; empty for none. */ var hat = ""; var glasses = ""
    /** Colours of one's own for the seven pieces of clothing (numbers of [CLOTHS]); -1: as the outfit has it. */
    val dye = IntArray(PIECES.size) { -1 }
    fun copy(): HeroStyle = from(json())
    fun json(): JSONObject = JSONObject().apply { put("look", look.json()); put("boy", boy); put("bang", bang); put("side", side); put("rear", rear); put("ears", ears); put("tail", tail); put("hairColor", hairColor); put("skin", skin); put("outfit", outfit); put("cape", cape); put("tall", tall.toDouble()); if (dye.any { it >= 0 }) put("dye", dye.joinToString(",")); if (hat.isNotEmpty()) put("hat", hat); if (glasses.isNotEmpty()) put("glasses", glasses) }
    class Outfit(val name: String, val cloth: Int, val trim: Int, val hide: Int, val shirt: Int, val scarf: Int, val pants: Int, val boots: Int)

    private fun rgb(c: Int) = c and 0xFFFFFF
    val hairInk: Int get() = if (look.ownHair) rgb(Look.hsl(look[Trait.HAIR_HUE], look[Trait.HAIR_RICH], look[Trait.HAIR_LIGHT])) else DYES[hairColor].second
    /** The skin chosen, made warmer or cooler, lighter or darker, richer or paler. */
    val skinInk: Int get() { val c = SKINS[skin].second; var r = ((c shr 16) and 255) / 255f; var g = ((c shr 8) and 255) / 255f; var b = (c and 255) / 255f; val w = look[Trait.SKIN_WARM]; r *= 1f + .06f * w; b *= 1f - .10f * w; val l = look[Trait.SKIN_LIGHT]; val k = 1f + .22f * l; r *= k; g *= k; b *= k; val m = (r + g + b) / 3f; val s = 1f + .45f * look[Trait.SKIN_RICH]; fun q(x: Float): Int { return ((m + (x - m) * s) * 255f + .5f).toInt().coerceIn(0, 255) }; return (q(r) shl 16) or (q(g) shl 8) or q(b) }
    /** The eleven colours of the figure: skin, hair, cloth, trim, leather, shirt, scarf, steel, trousers, boots, charm. */
    fun colors(charm: Int = 0x54D6FF): IntArray { val o = OUTFITS[outfit]; val base = intArrayOf(o.cloth, o.trim, o.hide, o.shirt, o.scarf, o.pants, o.boots); fun p(i: Int): Int { return if (dye[i] >= 0) CLOTHS[dye[i].coerceAtMost(CLOTHS.lastIndex)] else base[i] }; return intArrayOf(skinInk, hairInk, p(0), p(1), p(2), p(3), p(4), 0xC9CFDA, p(5), p(6), charm and 0xFFFFFF) }
    fun form(): Form3 { val v = Sculpt.usual(); for (c in Clay.entries) TRAITS[c]?.let { v[c.ordinal] = look[it] }; return Form3(bang, side, rear, ears, tail, v, rgb(Look.hsl(look[Trait.TIP_HUE], .72f, .58f)), look[Trait.TIP_MIX], look[Trait.STREAK], look[Trait.HAIR_SHINE], boy) }

    companion object {
        /** Softer than the companion's usual face: a little less blush, longer lashes. */
        fun plain(): Look = Look().apply { classic = false; set(Trait.BLUSH, .45f); set(Trait.LASHES, .55f) }
        private val OLD_BANG = intArrayOf(0, 1, 1, 2, 1, 2, 3, 0); private val OLD_SIDE = intArrayOf(0, 3, 1, 2, 2, 1, 0, 2)
        private val TRAITS: Map<Clay, Trait> = Clay.entries.mapNotNull { c -> Trait.entries.firstOrNull { it.name == c.name }?.let { c to it } }.toMap()
        fun from(o: JSONObject?): HeroStyle = HeroStyle().apply { if (o == null) return@apply; o.optJSONObject("look")?.let { look = Look.from(it) }; look.classic = false; boy = o.optBoolean("boy")
            if (o.has("rear")) { bang = o.optInt("bang").coerceIn(0, BANGS.lastIndex); side = o.optInt("side").coerceIn(0, SIDES.lastIndex); rear = o.optInt("rear").coerceIn(0, REARS.lastIndex) } else { val h = o.optInt("hair").coerceIn(0, 7); bang = OLD_BANG[h]; side = OLD_SIDE[h]; rear = h }
            ears = o.optInt("ears").coerceIn(0, EARS.lastIndex); tail = o.optInt("tail").coerceIn(0, TAILS.lastIndex); hairColor = o.optInt("hairColor").coerceIn(0, DYES.lastIndex); skin = o.optInt("skin", 1).coerceIn(0, SKINS.lastIndex); outfit = o.optInt("outfit").coerceIn(0, OUTFITS.lastIndex); cape = o.optBoolean("cape", true); tall = o.optDouble("tall", 1.0).toFloat().takeIf { it.isFinite() }?.coerceIn(.88f, 1.12f) ?: 1f
            hat = o.optString("hat").takeIf { BuddyItems[it]?.slot == Slot.HAT } ?: ""; glasses = o.optString("glasses").takeIf { BuddyItems[it]?.slot == Slot.GLASSES } ?: ""
            o.optString("dye").split(',').forEachIndexed { i, x -> if (i < dye.size) dye[i] = x.toIntOrNull()?.coerceIn(-1, CLOTHS.lastIndex) ?: -1 } }
        fun random(r: Random, boy: Boolean = r.nextBoolean()): HeroStyle = if (boy) randomBoy(r) else HeroStyle().apply { look = Look.random(r).also { it.classic = false }; bang = r.nextInt(10); side = r.nextInt(6); rear = r.nextInt(16); ears = if (r.nextInt(3) == 0) r.nextInt(EARS.size) else 0; tail = when (ears) { 3 -> 1; 4 -> 2; 5 -> 3; else -> 0 }; hairColor = r.nextInt(DYES.size); skin = r.nextInt(SKINS.size); outfit = r.nextInt(OUTFITS.size); cape = r.nextInt(3) > 0; tall = .94f + .12f * r.nextFloat(); if (r.nextInt(3) == 0) for (i in dye.indices) if (r.nextBoolean()) dye[i] = r.nextInt(CLOTHS.size) }
        /** What makes a face and a body a boy's to begin with; everything stays free to change. */
        fun manly(l: Look): Look = l.apply { classic = false; eye = EyeShape.SHARP; brow = BrowShape.SWORD; lash = LashShape.NONE; nose = NoseShape.LINE; set(Trait.EYE_SIZE, 1.05f); set(Trait.EYE_TALL, .97f); set(Trait.LASHES, 0f); set(Trait.LINER, .32f); set(Trait.BROW_THICK, .74f); set(Trait.BLUSH, .10f); set(Trait.FACE_LONG, .04f); set(Trait.JAW, .88f); set(Trait.CHIN_WIDE, .82f); set(Trait.CHIN_LONG, -.08f); set(Trait.CHEEK, -.14f); set(Trait.NOSE_OUT, .4f)
            set(Trait.SHOULDERS, 1.13f); set(Trait.CHEST, 1.05f); set(Trait.WAIST, 1.06f); set(Trait.HIPS, .94f); set(Trait.ARM_THICK, 1.08f); set(Trait.LEG_THICK, 1.06f); set(Trait.LEG_LONG, 1.04f); set(Trait.NECK_LONG, .12f); set(Trait.HEAD_SIZE, .97f) }
        /** Where each begins: a girl or a boy one can go out with at once. Colours and clothes already chosen are kept. */
        fun fresh(boy: Boolean, keep: HeroStyle? = null): HeroStyle = HeroStyle().apply { this.boy = boy; if (boy) { look = manly(Look()); bang = 13; side = 6; rear = 16; tall = 1.04f; cape = false }; if (keep != null) { hairColor = keep.hairColor; skin = keep.skin; outfit = keep.outfit; keep.dye.copyInto(dye); hat = keep.hat; glasses = keep.glasses } }
        private fun randomBoy(r: Random): HeroStyle = HeroStyle().apply { boy = true; look = manly(Look.random(r))
            fun near(t: Trait, k: Float) { look.set(t, look[t] + (r.nextFloat() * 2f - 1f) * k * (t.high - t.low)) }
            for (t in listOf(Trait.EYE_SIZE, Trait.EYE_TALL, Trait.JAW, Trait.CHIN_WIDE, Trait.CHIN_LONG, Trait.CHEEK, Trait.SHOULDERS, Trait.WAIST, Trait.ARM_THICK, Trait.BROW_THICK, Trait.FACE_LONG)) near(t, .14f); look.eye = MEN_EYES.random(r); look.brow = MEN_BROWS.random(r); look.mouth = MEN_MOUTHS.random(r); if (r.nextInt(3) > 0) { rear = 16 + r.nextInt(6); bang = 10 + r.nextInt(4); side = 6 + r.nextInt(2) } else { rear = intArrayOf(0, 6, 8, 10, 12)[r.nextInt(5)]; bang = intArrayOf(0, 2, 3, 4, 6, 7, 9)[r.nextInt(7)]; side = 0 }
            ears = if (r.nextInt(4) == 0) r.nextInt(EARS.size) else 0; tail = when (ears) { 3 -> 1; 4 -> 2; 5 -> 3; else -> 0 }; hairColor = r.nextInt(DYES.size); skin = r.nextInt(SKINS.size); outfit = r.nextInt(OUTFITS.size); cape = r.nextInt(3) == 0; tall = .98f + .12f * r.nextFloat(); if (r.nextInt(3) == 0) for (i in dye.indices) if (r.nextBoolean()) dye[i] = r.nextInt(CLOTHS.size) }
        internal val MEN_EYES = listOf(EyeShape.SHARP, EyeShape.ALMOND, EyeShape.WOLF, EyeShape.PHOENIX, EyeShape.ROUND, EyeShape.DROOP, EyeShape.SLEEPY); internal val MEN_BROWS = listOf(BrowShape.SWORD, BrowShape.STRAIGHT, BrowShape.BUSHY, BrowShape.SPLIT, BrowShape.SOFT); internal val MEN_MOUTHS = listOf(MouthShape.SMILE, MouthShape.LINE, MouthShape.SMIRK, MouthShape.FANG, MouthShape.TEETH)
        val BANGS = listOf("自然瀏海", "齊瀏海", "斜瀏海", "鋸齒瀏海", "分撥瀏海", "遮眼瀏海", "眉上瀏海", "平剪瀏海", "空氣瀏海", "尖角瀏海", "飛機頭", "側分短瀏海", "露額", "碎蓋瀏海")
        val SIDES = listOf("短鬢", "內彎側髮", "長側髮", "貼臉側髮", "翹側髮", "捲側髮", "短鬢角", "推高兩側")
        val REARS = listOf("短髮", "鮑伯頭", "長直髮", "高馬尾", "雙馬尾", "側麻花辮", "刺蝟頭", "丸子頭", "低馬尾", "大波浪", "層次短髮", "姬髮式", "捲捲頭", "側馬尾", "雙麻花辮", "公主頭", "俐落短髮", "推高短髮", "後梳油頭", "狼尾", "寸頭", "短捲髮")
        val EARS = listOf("人類", "精靈耳", "長精靈耳", "貓耳", "狐狸耳", "兔耳", "熊耳", "犄角", "鹿角", "光環", "嫩芽"); val TAILS = listOf("沒有尾巴", "貓尾巴", "狐狸尾巴", "兔尾巴")
        /** What can be dyed, in the order of [dye]. */
        val PIECES = listOf("上衣", "滾邊", "皮件", "襯衫", "圍巾", "褲子", "靴子")
        val CLOTHS = intArrayOf(0xFFFFFF, 0xE9E4D8, 0xBFC4CE, 0x7B8494, 0x3C424E, 0x1F2128, 0xF6C9C9, 0xE85D5D, 0xB02E3A, 0x7A2230, 0xF7B267, 0xF08A3C, 0xB8602A, 0xF9E08B, 0xF2BE3C, 0xA8862C, 0xCFE8B0, 0x7FB85A, 0x3F7A45, 0x24503A, 0xB9ECE0, 0x4FB8AC, 0x2E7F86, 0xBFE0FA, 0x5FA5E8, 0x2F5FA8, 0x243A78, 0xD9CCFF, 0x9A78E8, 0x5E3FA0, 0xF7C6E4, 0xE070B0, 0x8E3A72, 0xD8B896, 0x8C5A34, 0x523420)
        val DYES = listOf("栗子" to 0xB8623A, "黑檀" to 0x453A42, "蜂蜜" to 0xEBC878, "天空" to 0x8FB8EC, "櫻花" to 0xEE94B2, "紫藤" to 0x9474D6, "月銀" to 0xE2E6F0, "深海" to 0x3A66A0, "森林" to 0x5FA072, "楓紅" to 0xCC4450, "薄荷" to 0x92E0CC, "夕陽" to 0xF39250)
        val SKINS = listOf("瓷白" to 0xFFF1E6, "象牙" to 0xFFE6D4, "杏桃" to 0xFAD8BE, "蜜糖" to 0xEDC3A2, "小麥" to 0xDCA682, "焦糖" to 0xBC835F, "可可" to 0x936044, "黑檀木" to 0x704936)
        val OUTFITS = listOf(Outfit("湖水旅裝", 0x3E8A8C, 0xE9C46A, 0x8A5A3A, 0xFBF6EA, 0xE2574C, 0x5B4A42, 0x7A4B30), Outfit("紅葉斗篷", 0xB8443E, 0xF2D08A, 0x6E4630, 0xFFF4E4, 0xF2A83C, 0x4A3A38, 0x5E3A28), Outfit("星夜法師", 0x3B3F8C, 0xC9B6FF, 0x5A4A78, 0xE9E6FF, 0x8A6CE0, 0x2C2C54, 0x4A3E66), Outfit("森林遊俠", 0x4F7A3E, 0xD8C27A, 0x7A5632, 0xF2EDD6, 0x9A4A2E, 0x4E4430, 0x6A4628), Outfit("雪國使者", 0xE6EEF8, 0x7FB4E8, 0x9AA6BC, 0xFFFFFF, 0x4F8FD8, 0x6A7690, 0x8390AA),
            Outfit("櫻花浴衣", 0xF2A8C0, 0xFFFFFF, 0xB86A86, 0xFFF6FA, 0xD84F7E, 0x8A5A74, 0xA85E78), Outfit("海風水手", 0x2F5FA8, 0xFFFFFF, 0x3A4A6A, 0xFFFFFF, 0xE8433F, 0xF4F1E8, 0x3E4C6C), Outfit("沙漠行者", 0xD9A35C, 0xFFF0C8, 0x8C5A34, 0xFFF6E0, 0x3E8F98, 0x7A5A3E, 0x8A5C36), Outfit("夜貓黑衣", 0x33343F, 0xE05A78, 0x26262E, 0x5A5C6C, 0xE05A78, 0x24242C, 0x2E2E38), Outfit("向日葵", 0xF2BE3C, 0x7A5230, 0x8A5A30, 0xFFFBEA, 0x5F9A4A, 0x6A5236, 0x7C5230))
    }
}

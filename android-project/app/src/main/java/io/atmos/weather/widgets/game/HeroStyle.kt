package io.atmos.weather.widgets.game

import org.json.JSONObject

/** The traveller: a face of its own, hair, skin and clothes. Kept in the save beside the companion's looks. */
internal class HeroStyle {
    var look = plain(); var hair = 0; var hairColor = 0; var skin = 1; var outfit = 0; var cape = true; var tall = 1f
    fun copy(): HeroStyle = from(json())
    fun json(): JSONObject = JSONObject().apply { put("look", look.json()); put("hair", hair); put("hairColor", hairColor); put("skin", skin); put("outfit", outfit); put("cape", cape); put("tall", tall.toDouble()) }
    class Outfit(val name: String, val cloth: Int, val trim: Int, val hide: Int, val shirt: Int, val scarf: Int, val pants: Int, val boots: Int)
    companion object {
        /** Softer than the companion's usual face: a little less blush, longer lashes. */
        fun plain(): Look = Look().apply { classic = false; set(Trait.BLUSH, .45f); set(Trait.LASHES, .55f) }
        fun from(o: JSONObject?): HeroStyle = HeroStyle().apply { if (o == null) return@apply; o.optJSONObject("look")?.let { look = Look.from(it) }; look.classic = false; hair = o.optInt("hair").coerceIn(0, HAIRS.lastIndex); hairColor = o.optInt("hairColor").coerceIn(0, DYES.lastIndex); skin = o.optInt("skin", 1).coerceIn(0, SKINS.lastIndex); outfit = o.optInt("outfit").coerceIn(0, OUTFITS.lastIndex); cape = o.optBoolean("cape", true); tall = o.optDouble("tall", 1.0).toFloat().takeIf { it.isFinite() }?.coerceIn(.88f, 1.12f) ?: 1f }
        fun random(r: kotlin.random.Random): HeroStyle = HeroStyle().apply { look = Look.random(r).also { it.classic = false }; hair = r.nextInt(HAIRS.size); hairColor = r.nextInt(DYES.size); skin = r.nextInt(SKINS.size); outfit = r.nextInt(OUTFITS.size); cape = r.nextInt(3) > 0; tall = .94f + .12f * r.nextFloat() }
        val HAIRS = listOf("短髮", "鮑伯頭", "長髮", "高馬尾", "雙馬尾", "麻花辮", "刺蝟頭", "丸子頭")
        val DYES = listOf("栗子" to 0xB8623A, "黑檀" to 0x453A42, "蜂蜜" to 0xEBC878, "天空" to 0x8FB8EC, "櫻花" to 0xEE94B2, "紫藤" to 0x9474D6, "月銀" to 0xE2E6F0, "深海" to 0x3A66A0, "森林" to 0x5FA072, "楓紅" to 0xCC4450, "薄荷" to 0x92E0CC, "夕陽" to 0xF39250)
        val SKINS = listOf("瓷白" to 0xFFF1E6, "象牙" to 0xFFE6D4, "杏桃" to 0xFAD8BE, "蜜糖" to 0xEDC3A2, "小麥" to 0xDCA682, "焦糖" to 0xBC835F, "可可" to 0x936044, "黑檀木" to 0x704936)
        val OUTFITS = listOf(Outfit("湖水旅裝", 0x3E8A8C, 0xE9C46A, 0x8A5A3A, 0xFBF6EA, 0xE2574C, 0x5B4A42, 0x7A4B30), Outfit("紅葉斗篷", 0xB8443E, 0xF2D08A, 0x6E4630, 0xFFF4E4, 0xF2A83C, 0x4A3A38, 0x5E3A28), Outfit("星夜法師", 0x3B3F8C, 0xC9B6FF, 0x5A4A78, 0xE9E6FF, 0x8A6CE0, 0x2C2C54, 0x4A3E66), Outfit("森林遊俠", 0x4F7A3E, 0xD8C27A, 0x7A5632, 0xF2EDD6, 0x9A4A2E, 0x4E4430, 0x6A4628), Outfit("雪國使者", 0xE6EEF8, 0x7FB4E8, 0x9AA6BC, 0xFFFFFF, 0x4F8FD8, 0x6A7690, 0x8390AA),
            Outfit("櫻花浴衣", 0xF2A8C0, 0xFFFFFF, 0xB86A86, 0xFFF6FA, 0xD84F7E, 0x8A5A74, 0xA85E78), Outfit("海風水手", 0x2F5FA8, 0xFFFFFF, 0x3A4A6A, 0xFFFFFF, 0xE8433F, 0xF4F1E8, 0x3E4C6C), Outfit("沙漠行者", 0xD9A35C, 0xFFF0C8, 0x8C5A34, 0xFFF6E0, 0x3E8F98, 0x7A5A3E, 0x8A5C36), Outfit("夜貓黑衣", 0x33343F, 0xE05A78, 0x26262E, 0x5A5C6C, 0xE05A78, 0x24242C, 0x2E2E38), Outfit("向日葵", 0xF2BE3C, 0x7A5230, 0x8A5A30, 0xFFFBEA, 0x5F9A4A, 0x6A5236, 0x7C5230))
    }
}

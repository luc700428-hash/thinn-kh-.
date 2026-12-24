package io.atmos.weather.widgets.game

import io.atmos.weather.widgets.BuddyFace
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import org.json.JSONObject

/** One thing about the face or body that can be set freely, on a slider without steps. [who]: 0 both, 1 only the traveller (it needs a head with bones in it), 2 only the companion. */
enum class Trait(val label: String, val group: Group, val low: Float, val high: Float, val usual: Float, val who: Int = 0) {
    EYE_SIZE("眼睛大小", Group.EYES, .62f, 1.5f, 1f), EYE_WIDE("眼睛寬度", Group.EYES, .74f, 1.34f, 1f), EYE_TALL("眼睛長度", Group.EYES, .65f, 1.4f, 1f), EYE_GAP("眼睛間距", Group.EYES, .68f, 1.32f, 1f), EYE_HIGH("眼睛高低", Group.EYES, -7f, 6f, 0f), EYE_TILT("眼角角度", Group.EYES, -22f, 22f, 0f),
    EYE_ROUND("眼型圓潤", Group.EYES, 0f, 1f, .5f), EYE_INNER("內眼角", Group.EYES, -1f, 1f, 0f), EYE_OUTER("外眼角", Group.EYES, -1f, 1f, 0f), EYE_LOW("下眼線弧度", Group.EYES, -1f, 1f, 0f), LID("眼皮", Group.EYES, 0f, .55f, 0f), FOLD("雙眼皮", Group.EYES, 0f, 1f, .4f), POUCH("臥蠶", Group.EYES, 0f, 1f, .1f), WHITE("眼白明暗", Group.EYES, 0f, 1f, 1f),
    IRIS_HUE("瞳孔顏色", Group.IRIS, 0f, 360f, 205f), IRIS_RICH("瞳孔濃淡", Group.IRIS, 0f, 1f, .62f), IRIS_LIGHT("瞳孔亮度", Group.IRIS, .18f, .9f, .46f), IRIS_TWO("瞳孔第二色", Group.IRIS, -180f, 180f, 0f), IRIS_MIX("雙色比例", Group.IRIS, 0f, 1f, .5f), ODD_EYE("異色瞳", Group.IRIS, -180f, 180f, 0f), IRIS_SIZE("瞳孔大小", Group.IRIS, .5f, 1f, .84f), IRIS_TALL("瞳孔長度", Group.IRIS, .75f, 1.25f, 1f), IRIS_IN("瞳孔靠內靠外", Group.IRIS, -1f, 1f, 0f), IRIS_EDGE("瞳孔外圈", Group.IRIS, 0f, 1f, .5f), PATTERN("花紋深淺", Group.IRIS, 0f, 1f, .5f), PUPIL("瞳仁大小", Group.IRIS, .15f, .8f, .46f), SHINE("眼神光", Group.IRIS, 0f, 1f, .8f), SHINE_TURN("眼神光角度", Group.IRIS, -180f, 180f, 0f), IRIS_GLOW("瞳孔發光", Group.IRIS, 0f, 1f, 0f),
    LASHES("睫毛", Group.LASH, 0f, 1f, .35f), LASH_THICK("睫毛濃密", Group.LASH, 0f, 1f, .5f), LASH_LOW("下睫毛", Group.LASH, 0f, 1f, 0f), LINER("眼線粗細", Group.LASH, 0f, 1f, .4f), WING("眼尾拉長", Group.LASH, 0f, 1f, .2f), SHADOW("眼影濃淡", Group.LASH, 0f, 1f, 0f), SHADOW_HUE("眼影顏色", Group.LASH, 0f, 360f, 340f), SHADOW_HIGH("眼影範圍", Group.LASH, .3f, 1.6f, 1f), GLITTER("眼妝亮粉", Group.LASH, 0f, 1f, 0f),
    BROW_THICK("眉毛粗細", Group.BROWS, 0f, 1f, .35f), BROW_LONG("眉毛長度", Group.BROWS, .5f, 1.5f, 1f), BROW_TILT("眉毛角度", Group.BROWS, -24f, 24f, 0f), BROW_HIGH("眉毛高低", Group.BROWS, -5f, 5f, 0f), BROW_GAP("眉毛間距", Group.BROWS, -4f, 5f, 0f), BROW_ARCH("眉峰高低", Group.BROWS, -.6f, 1.6f, .5f), BROW_PEAK("眉峰位置", Group.BROWS, -.6f, .7f, .15f), BROW_DEEP("眉色深淺", Group.BROWS, 0f, 1f, .55f), BROW_HUE("眉毛顏色", Group.BROWS, -180f, 180f, 0f),
    NOSE_HIGH("鼻子高低", Group.NOSE, -4f, 4f, 0f), NOSE_SIZE("鼻子大小", Group.NOSE, .4f, 2f, 1f), NOSE_DEEP("鼻影深淺", Group.NOSE, 0f, 1f, .5f), NOSE_OUT("鼻梁高度", Group.NOSE, -1f, 2f, 0f, 1), NOSE_TIP("鼻尖翹度", Group.NOSE, -1f, 1f, 0f, 1), NOSE_WIDE("鼻翼寬度", Group.NOSE, -1f, 1.6f, 0f, 1),
    MOUTH_WIDE("嘴巴寬度", Group.MOUTH, .5f, 1.8f, 1f), MOUTH_HIGH("嘴巴高低", Group.MOUTH, -5f, 6f, 0f), MOUTH_CURL("嘴角弧度", Group.MOUTH, -.6f, 1.4f, .8f), MOUTH_SKEW("嘴巴歪斜", Group.MOUTH, -1f, 1f, 0f), MOUTH_LINE("嘴線粗細", Group.MOUTH, .5f, 1.8f, 1f), LIP_FULL("嘴唇厚薄", Group.MOUTH, 0f, 1f, 0f), LIP_RICH("唇色濃淡", Group.MOUTH, 0f, 1f, 0f), LIP_HUE("唇色", Group.MOUTH, -60f, 60f, 0f), LIP_LIGHT("唇色亮度", Group.MOUTH, .2f, .9f, .55f), LIP_GLOSS("唇蜜光澤", Group.MOUTH, 0f, 1f, 0f),
    BLUSH("腮紅濃淡", Group.SKIN, 0f, 1f, .55f), BLUSH_SIZE("腮紅大小", Group.SKIN, .5f, 1.9f, 1f), BLUSH_HUE("腮紅顏色", Group.SKIN, -60f, 60f, 0f), BLUSH_OUT("腮紅左右", Group.SKIN, -6f, 5f, 0f), BLUSH_HIGH("腮紅高低", Group.SKIN, -6f, 6f, 0f), FRECKLES("雀斑", Group.SKIN, 0f, 1f, 0f), SKIN_WARM("膚色冷暖", Group.SKIN, -1f, 1f, 0f, 1), SKIN_LIGHT("膚色明暗", Group.SKIN, -1f, 1f, 0f, 1), SKIN_RICH("膚色飽和", Group.SKIN, -1f, 1f, 0f, 1),
    MARKS("花紋濃淡", Group.MARK, 0f, 1f, .8f), MARK_SIZE("花紋大小", Group.MARK, .4f, 3f, 1f), MARK_X("花紋左右", Group.MARK, -26f, 26f, 0f), MARK_Y("花紋上下", Group.MARK, -26f, 20f, 0f), MARK_TURN("花紋角度", Group.MARK, -180f, 180f, 0f), MARK_HUE("花紋顏色", Group.MARK, -180f, 180f, 0f),
    MARK2_SIZE("第二花紋大小", Group.MARK, .4f, 3f, 1f), MARK2_X("第二花紋左右", Group.MARK, -26f, 26f, 0f), MARK2_Y("第二花紋上下", Group.MARK, -26f, 20f, 0f), MARK2_TURN("第二花紋角度", Group.MARK, -180f, 180f, 0f), MARK2_HUE("第二花紋顏色", Group.MARK, -180f, 180f, 0f),
    FACE_WIDE("臉寬", Group.HEAD, -1f, 1f, 0f, 1), FACE_LONG("臉長", Group.HEAD, -1f, 1f, 0f, 1), FOREHEAD("額頭飽滿", Group.HEAD, -1f, 1f, 0f, 1), TEMPLE("太陽穴寬窄", Group.HEAD, -1f, 1f, 0f, 1), CHEEKBONE("顴骨", Group.HEAD, -1f, 1f, 0f, 1), CHEEK("臉頰肉", Group.HEAD, -1f, 1.4f, 0f, 1), JAW("下顎寬窄", Group.HEAD, -1f, 1f, 0f, 1), CHIN_LONG("下巴長短", Group.HEAD, -1f, 1f, 0f, 1), CHIN_WIDE("下巴寬窄", Group.HEAD, -1f, 1f, 0f, 1), CHIN_OUT("下巴前後", Group.HEAD, -1f, 1f, 0f, 1), EYE_DEEP("眼窩深淺", Group.HEAD, -1f, 1f, 0f, 1), LIP_OUT("嘴部前後", Group.HEAD, -1f, 1f, 0f, 1), HEAD_BACK("後腦勺", Group.HEAD, -1f, 1f, 0f, 1), EAR_SIZE("耳朵大小", Group.HEAD, .5f, 1.8f, 1f, 1), EAR_OUT("耳朵張開", Group.HEAD, -1f, 1f, 0f, 1), EAR_HIGH("耳朵高低", Group.HEAD, -1f, 1f, 0f, 1),
    HAIR_PUFF("頭髮蓬鬆", Group.HAIR, -1f, 1f, 0f, 1), HAIR_FRINGE("瀏海長度", Group.HAIR, -1f, 1f, 0f, 1), HAIR_LONG("後髮長度", Group.HAIR, .5f, 1.4f, 1f, 1), HAIR_WIDE("髮束分開", Group.HAIR, -1f, 1f, 0f, 1), HAIR_HUE("自訂髮色", Group.HAIR, 0f, 360f, 20f, 1), HAIR_RICH("髮色濃淡", Group.HAIR, 0f, 1f, .45f, 1), HAIR_LIGHT("髮色亮度", Group.HAIR, .08f, .95f, .5f, 1), TIP_HUE("髮尾顏色", Group.HAIR, 0f, 360f, 330f, 1), TIP_MIX("髮尾漸層", Group.HAIR, 0f, 1f, 0f, 1), STREAK("挑染", Group.HAIR, 0f, 1f, 0f, 1), HAIR_SHINE("頭髮光澤", Group.HAIR, 0f, 2f, 1f, 1),
    BODY_HUE("身體顏色", Group.BODY, 0f, 360f, 45f, 2), BODY_RICH("身體濃淡", Group.BODY, 0f, 1f, .6f, 2), BODY_LIGHT("身體亮度", Group.BODY, .35f, .95f, .72f, 2), BODY_WIDE("身形胖瘦", Group.BODY, .86f, 1.16f, 1f), BODY_TALL("身形高矮", Group.BODY, .86f, 1.14f, 1f), HEAD_SIZE("頭部大小", Group.BODY, .84f, 1.18f, 1f, 1), NECK_LONG("脖子長短", Group.BODY, -1f, 1f, 0f, 1), SHOULDERS("肩膀寬窄", Group.BODY, .8f, 1.25f, 1f, 1), CHEST("胸膛厚薄", Group.BODY, .84f, 1.22f, 1f, 1), WAIST("腰身", Group.BODY, .82f, 1.25f, 1f, 1), HIPS("臀部寬窄", Group.BODY, .86f, 1.22f, 1f, 1), ARM_LONG("手臂長短", Group.BODY, .88f, 1.14f, 1f, 1), ARM_THICK("手臂粗細", Group.BODY, .8f, 1.35f, 1f, 1), LEG_LONG("腿長", Group.BODY, .86f, 1.18f, 1f, 1), LEG_THICK("腿部粗細", Group.BODY, .8f, 1.35f, 1f, 1), HANDS("手掌大小", Group.BODY, .6f, 1.5f, 1f), FEET("腳掌大小", Group.BODY, .6f, 1.5f, 1f);
    enum class Group(val label: String) { HEAD("臉型"), EYES("眼睛"), IRIS("瞳孔"), LASH("眼妝"), BROWS("眉毛"), NOSE("鼻子"), MOUTH("嘴巴"), SKIN("皮膚"), MARK("花紋"), HAIR("頭髮"), BODY("身體") }
    /** Can be set for the left side alone. */
    val sided: Boolean get() = (group == Group.EYES || group == Group.IRIS || group == Group.LASH || group == Group.BROWS) && this != EYE_GAP && this != ODD_EYE && this != BROW_GAP
}
/** Things chosen from shapes. */
enum class EyeShape(val label: String, val wide: Float = 1f, val tall: Float = 1f, val tilt: Float = 0f, val round: Float = 0f, val inner: Float = 0f, val outer: Float = 0f, val low: Float = 0f, val lid: Float = 0f) {
    ROUND("圓眼"), ALMOND("杏眼", 1.08f, .92f, 3f, -.26f, .22f, -.1f, -.15f), CAT("貓眼", 1.10f, .88f, 9f, -.30f, .42f, -.52f, -.25f), DROOP("垂眼", 1.04f, .94f, -7f, .05f, -.12f, .46f, .1f), PHOENIX("鳳眼", 1.22f, .70f, 8f, -.42f, .36f, -.42f, -.4f), SLEEPY("睡眼", 1.06f, .90f, -2f, .05f, 0f, .16f, .1f, .24f), SHARP("銳眼", 1.12f, .72f, 6f, -.55f, .30f, -.20f, -.55f), DOLL("娃娃眼", .98f, 1.16f, 0f, .34f, 0f, 0f, .35f), BUTTON("豆豆眼", .66f, .74f, 0f, .50f, 0f, 0f, .4f), MOON("月牙眼", 1.10f, .74f, 0f, .30f, -.1f, .1f, -.85f), WOLF("狼眼", 1.10f, .80f, 11f, -.48f, .50f, -.30f, -.1f, .10f), DEER("鹿眼", 1.02f, 1.08f, 2f, .16f, .16f, .10f, .20f) }
enum class PupilShape(val label: String) { ROUND("圓形"), STAR("星星"), HEART("愛心"), CAT("貓眼"), DROP("水滴"), RING("光環"), DIAMOND("菱形"), CLOVER("幸運草"), MOON("月亮"), CROSS("十字"), BLOSSOM("花瓣"), NONE("無瞳仁") }
enum class IrisPattern(val label: String) { PLAIN("素面"), RAYS("放射紋"), RINGS("年輪"), GALAXY("星河"), PETALS("花瓣紋"), SNOW("雪花紋"), CLOCK("時鐘"), FLAME("火焰紋"), WAVES("水波"), FACETS("寶石切面"), LEAF("葉脈"), HALF("上下雙色") }
enum class ShineShape(val label: String) { OVAL("橢圓"), ROUND("雙圓點"), WINDOW("窗格"), STAR("星光"), HEART("愛心"), CRESCENT("月牙"), LONG("長條"), DUST("碎光") }
enum class LashShape(val label: String) { SOFT("自然"), OUTER("眼尾"), DOLL("根根分明"), FAN("扇形"), CROSS("交叉"), DROOPY("垂墜"), SPIKE("尖刺"), NONE("無") }
enum class BrowShape(val label: String) { SOFT("自然眉"), STRAIGHT("一字眉"), ARCH("彎月眉"), SWORD("劍眉"), WORRY("八字眉"), SHORT("短眉"), DOT("圓點眉"), THIN("細線眉"), BUSHY("野生眉"), SPLIT("斷眉"), WAVE("波浪眉"), NONE("無眉") }
enum class NoseShape(val label: String) { SHADE("陰影"), DOT("小圓點"), LINE("側線"), BUTTON("圓鼻頭"), POINT("尖鼻"), SPARK("亮點"), HOLES("小鼻孔"), CAT("貓鼻"), NONE("無") }
enum class MouthShape(val label: String) { SMILE("微笑"), CAT("貓嘴"), OPEN("張嘴"), SMALL("小嘴"), FANG("小虎牙"), SMIRK("壞笑"), LINE("一直線"), POUT("嘟嘴"), HEART("心形嘴"), TEETH("露齒笑"), TONGUE("吐舌"), WAVE("波浪嘴"), FROWN("撇嘴"), DOT("一點點") }
enum class BlushShape(val label: String) { SOFT("暈染"), ROUND("圓點"), LINES("斜線"), HEARTS("愛心"), STARS("星星"), BRIDGE("橫過鼻梁"), LOW("曬傷妝"), PETALS("花瓣") }
enum class Mark(val label: String) { NONE("無"), FRECKLES("雀斑"), STAR("星星"), HEART("愛心"), DROP("雨滴"), WHISKERS("鬍鬚"), PLASTER("繃帶"), STRIPES("條紋"), MOLE("淚痣"), MOLES("三顆痣"), SCAR("疤痕"), CROSS_SCAR("十字疤"), CLAW("爪痕"), MOON("月亮"), SUN("太陽"), SNOW("雪花"), BOLT("閃電"), CLOUD("雲朵"), FLAME("火焰"), WAVE("海浪"), VINE("藤蔓"), LEAF("葉子"), BLOSSOM("櫻花"), CLOVER("幸運草"), BUTTERFLY("蝴蝶"), FEATHER("羽毛"), PAW("貓掌"), NOTE("音符"), CROWN("皇冠"), GEM("寶石"), TEARS("淚滴彩繪"), WAR("戰紋"), RUNE("符文"), HALF("半臉彩繪"), DOTS("圓點彩繪"), GLITTER("亮片") }

/** How this buddy looks: every trait free, on the left as on the right or each by itself, shapes by choice. [ownBody]: a colour of its own instead of the weather's. */
class Look {
    private val v = FloatArray(Trait.entries.size) { Trait.entries[it].usual }; private val side = HashMap<Trait, Float>()
    var eye = EyeShape.ROUND; var pupil = PupilShape.ROUND; var iris = IrisPattern.RAYS; var shine = ShineShape.OVAL; var lash = LashShape.SOFT; var brow = BrowShape.SOFT; var nose = NoseShape.SHADE; var mouth = MouthShape.SMILE; var blush = BlushShape.SOFT; var mark = Mark.NONE; var mark2 = Mark.NONE
    /** The marks on both sides of the face. */
    var mirror = false; var mirror2 = false
    var ownBody = false; var ownHair = false
    /** The seventy moving faces from the widgets instead of a face of its own. */
    var classic = false
    /** Chosen by hand it must be seen: whoever has hardly any lashes, or cheeks without colour, gets enough of it to tell the styles apart. */
    fun choose(l: LashShape) { lash = l; if (l != LashShape.NONE && this[Trait.LASHES] < .5f) { this[Trait.LASHES] = .6f; left(Trait.LASHES, null) } }
    fun choose(b: BlushShape) { blush = b; if (this[Trait.BLUSH] < .4f) this[Trait.BLUSH] = .55f }
    /** Before a slider is moved whose subject is not there at all. */
    fun ready(t: Trait) { if (t == Trait.LASHES && lash == LashShape.NONE) lash = LashShape.SOFT; if (t == Trait.LASH_THICK || t == Trait.LASH_LOW) { if (lash == LashShape.NONE || this[Trait.LASHES] < .3f) choose(if (lash == LashShape.NONE) LashShape.SOFT else lash) }; if (t == Trait.BLUSH_SIZE || t == Trait.BLUSH_HUE || t == Trait.BLUSH_OUT || t == Trait.BLUSH_HIGH) choose(blush)
        if ((t == Trait.LIP_HUE || t == Trait.LIP_LIGHT || t == Trait.LIP_GLOSS) && this[Trait.LIP_RICH] < .3f) this[Trait.LIP_RICH] = .55f; if ((t == Trait.SHADOW_HUE || t == Trait.SHADOW_HIGH) && this[Trait.SHADOW] < .3f) this[Trait.SHADOW] = .55f; if (t == Trait.IRIS_MIX && kotlin.math.abs(this[Trait.IRIS_TWO]) < 20f) this[Trait.IRIS_TWO] = 90f; if (t == Trait.TIP_HUE && this[Trait.TIP_MIX] < .2f) this[Trait.TIP_MIX] = .5f }
    operator fun get(t: Trait) = v[t.ordinal]
    operator fun set(t: Trait, x: Float) { v[t.ordinal] = clean(t, x) }
    private fun clean(t: Trait, x: Float) = if (x.isFinite()) x.coerceIn(t.low, t.high) else t.usual
    /** [s] −1: the traveller's own right, +1: the left. */
    fun at(t: Trait, s: Int): Float = if (s > 0 && side.isNotEmpty()) side[t] ?: v[t.ordinal] else v[t.ordinal]
    fun left(t: Trait): Float? = side[t]
    fun left(t: Trait, x: Float?) { if (x == null || !t.sided) side.remove(t) else side[t] = clean(t, x) }
    val uneven: Boolean get() = side.isNotEmpty()
    fun even() = side.clear()
    fun copy(): Look = from(json())
    fun json(): JSONObject = JSONObject().apply { Trait.entries.forEach { if (get(it) != it.usual) put(it.name, get(it).toDouble()) }; if (side.isNotEmpty()) put("left", JSONObject().also { o -> side.forEach { (t, x) -> o.put(t.name, x.toDouble()) } }); put("eye", eye.name); put("pupil", pupil.name); put("iris", iris.name); put("shine", shine.name); put("lash", lash.name); put("brow", brow.name); put("nose", nose.name); put("mouth", mouth.name); put("blush", blush.name); put("mark", mark.name); put("mark2", mark2.name); put("mirror", mirror); put("mirror2", mirror2); put("ownBody", ownBody); put("ownHair", ownHair); put("classic", classic) }
    companion object {
        private inline fun <reified E : Enum<E>> pick(o: JSONObject, key: String, usual: E): E = enumValues<E>().firstOrNull { it.name == o.optString(key) } ?: usual
        fun from(o: JSONObject?): Look = Look().apply { if (o == null) return@apply; Trait.entries.forEach { t -> if (o.has(t.name)) set(t, o.optDouble(t.name, t.usual.toDouble()).toFloat()) }; o.optJSONObject("left")?.let { l -> Trait.entries.forEach { t -> if (t.sided && l.has(t.name)) left(t, l.optDouble(t.name, t.usual.toDouble()).toFloat()) } }
            eye = pick(o, "eye", eye); pupil = pick(o, "pupil", pupil); iris = pick(o, "iris", iris); shine = pick(o, "shine", shine); lash = pick(o, "lash", lash); brow = pick(o, "brow", brow); nose = pick(o, "nose", nose); mouth = pick(o, "mouth", mouth); blush = pick(o, "blush", blush); mark = pick(o, "mark", mark); mark2 = pick(o, "mark2", mark2); mirror = o.optBoolean("mirror"); mirror2 = o.optBoolean("mirror2"); ownBody = o.optBoolean("ownBody"); ownHair = o.optBoolean("ownHair"); classic = o.optBoolean("classic") }
        /** A new face at a throw: around the usual, now and then far from it, and still somebody one would like to know. */
        fun random(r: kotlin.random.Random): Look = Look().apply { Trait.entries.forEach { t -> val wild = r.nextInt(7) == 0; val a = r.nextFloat() * 2f - 1f; val b = r.nextFloat(); val k = if (wild) a else a * b * .75f
                set(t, when (t) { Trait.IRIS_HUE, Trait.BODY_HUE, Trait.HAIR_HUE, Trait.TIP_HUE, Trait.SHADOW_HUE -> r.nextFloat() * 360f; Trait.ODD_EYE -> if (r.nextInt(8) == 0) a * 180f else 0f; Trait.IRIS_TWO -> if (r.nextInt(3) == 0) a * 90f else a * 20f; Trait.SHADOW, Trait.GLITTER, Trait.LIP_RICH, Trait.LIP_FULL, Trait.LIP_GLOSS, Trait.FRECKLES, Trait.TIP_MIX, Trait.STREAK, Trait.IRIS_GLOW, Trait.LASH_LOW -> if (r.nextInt(3) == 0) b else 0f
                    Trait.SHINE_TURN, Trait.MARK_X, Trait.MARK_Y, Trait.MARK2_X, Trait.MARK2_Y, Trait.MOUTH_SKEW -> 0f; else -> if (k > 0f) t.usual + (t.high - t.usual) * k else t.usual + (t.usual - t.low) * k }) }
            if (get(Trait.LID) > .2f) set(Trait.LID, .1f); if (get(Trait.SHINE) < .4f) set(Trait.SHINE, .7f); eye = EyeShape.entries.random(r); pupil = if (r.nextInt(3) == 0) PupilShape.entries.random(r) else PupilShape.ROUND; iris = IrisPattern.entries.random(r); shine = ShineShape.entries.random(r); lash = LashShape.entries.random(r); brow = BrowShape.entries[r.nextInt(BrowShape.entries.size - 1)]; nose = NoseShape.entries.random(r); mouth = MouthShape.entries.random(r); blush = BlushShape.entries.random(r); mark = if (r.nextInt(3) == 0) Mark.entries.random(r) else Mark.NONE; mirror = r.nextBoolean(); ownBody = r.nextBoolean(); ownHair = r.nextInt(3) == 0 }
        /** Ready-made ones to start from. */
        val presets: List<Pair<String, Look>> by lazy { listOf("經典" to Look(),
            "甜甜" to Look().apply { set(Trait.EYE_SIZE, 1.24f); set(Trait.LASHES, .9f); set(Trait.IRIS_HUE, 335f); set(Trait.IRIS_LIGHT, .56f); set(Trait.BLUSH, .95f); set(Trait.BLUSH_SIZE, 1.35f); eye = EyeShape.DOLL; pupil = PupilShape.HEART; mouth = MouthShape.CAT; lash = LashShape.DOLL; ownBody = true; set(Trait.BODY_HUE, 342f); set(Trait.BODY_LIGHT, .86f); set(Trait.LIP_RICH, .4f) },
            "酷酷" to Look().apply { eye = EyeShape.SHARP; set(Trait.LID, .12f); set(Trait.IRIS_HUE, 268f); set(Trait.BROW_THICK, .7f); brow = BrowShape.SWORD; mouth = MouthShape.SMIRK; set(Trait.BLUSH, .1f); mark = Mark.SCAR; ownBody = true; set(Trait.BODY_HUE, 228f); set(Trait.BODY_LIGHT, .55f); set(Trait.JAW, .3f) },
            "貓貓" to Look().apply { eye = EyeShape.CAT; pupil = PupilShape.CAT; nose = NoseShape.CAT; mouth = MouthShape.CAT; mark = Mark.WHISKERS; mirror = true; set(Trait.IRIS_HUE, 96f); set(Trait.IRIS_LIGHT, .58f); set(Trait.LINER, .8f); set(Trait.WING, .7f); ownBody = true; set(Trait.BODY_HUE, 28f); set(Trait.BODY_LIGHT, .66f) },
            "星空" to Look().apply { iris = IrisPattern.GALAXY; set(Trait.PATTERN, 1f); set(Trait.IRIS_TWO, 70f); mark = Mark.STAR; set(Trait.IRIS_HUE, 232f); set(Trait.IRIS_LIGHT, .5f); set(Trait.SHINE, 1f); shine = ShineShape.STAR; set(Trait.GLITTER, .8f); set(Trait.SHADOW, .6f); set(Trait.SHADOW_HUE, 262f); ownBody = true; set(Trait.BODY_HUE, 252f); set(Trait.BODY_LIGHT, .6f); set(Trait.BODY_RICH, .7f) },
            "軟軟" to Look().apply { eye = EyeShape.DROOP; set(Trait.EYE_GAP, 1.14f); set(Trait.EYE_SIZE, .92f); brow = BrowShape.SHORT; set(Trait.BODY_WIDE, 1.13f); set(Trait.BODY_TALL, .92f); mouth = MouthShape.SMALL; set(Trait.BLUSH_SIZE, 1.6f); set(Trait.CHEEK, .9f); ownBody = true; set(Trait.BODY_HUE, 158f); set(Trait.BODY_LIGHT, .86f); set(Trait.BODY_RICH, .45f) },
            "精靈" to Look().apply { eye = EyeShape.ALMOND; iris = IrisPattern.LEAF; set(Trait.PATTERN, .9f); set(Trait.IRIS_HUE, 142f); set(Trait.IRIS_TWO, -60f); set(Trait.IRIS_LIGHT, .52f); set(Trait.LASHES, .8f); mark = Mark.VINE; set(Trait.MARK_HUE, 0f); set(Trait.CHIN_LONG, .3f); set(Trait.JAW, -.4f); set(Trait.SHADOW, .4f); set(Trait.SHADOW_HUE, 110f); ownBody = true; set(Trait.BODY_HUE, 130f); set(Trait.BODY_LIGHT, .74f) },
            "武者" to Look().apply { eye = EyeShape.WOLF; pupil = PupilShape.ROUND; iris = IrisPattern.FLAME; set(Trait.PATTERN, .9f); set(Trait.IRIS_HUE, 18f); set(Trait.IRIS_LIGHT, .48f); set(Trait.IRIS_GLOW, .5f); brow = BrowShape.BUSHY; set(Trait.BROW_THICK, .8f); mark = Mark.WAR; mirror = true; mouth = MouthShape.LINE; set(Trait.BLUSH, .05f); set(Trait.JAW, .5f); ownBody = true; set(Trait.BODY_HUE, 8f); set(Trait.BODY_LIGHT, .56f) },
            "人偶" to Look().apply { eye = EyeShape.DOLL; iris = IrisPattern.CLOCK; set(Trait.PATTERN, .9f); set(Trait.ODD_EYE, 150f); set(Trait.IRIS_HUE, 42f); lash = LashShape.FAN; set(Trait.LASHES, 1f); set(Trait.LASH_LOW, .8f); set(Trait.LIP_RICH, .8f); set(Trait.LIP_FULL, .4f); set(Trait.LIP_HUE, -10f); mouth = MouthShape.SMALL; blush = BlushShape.ROUND; mark = Mark.GEM; ownBody = true; set(Trait.BODY_HUE, 300f); set(Trait.BODY_LIGHT, .8f); set(Trait.BODY_RICH, .3f) },
            "海精靈" to Look().apply { eye = EyeShape.DEER; iris = IrisPattern.WAVES; set(Trait.PATTERN, .9f); set(Trait.IRIS_HUE, 186f); set(Trait.IRIS_TWO, 50f); set(Trait.IRIS_LIGHT, .56f); shine = ShineShape.DUST; mark = Mark.TEARS; mirror = true; set(Trait.SHADOW, .7f); set(Trait.SHADOW_HUE, 190f); set(Trait.GLITTER, .5f); set(Trait.LIP_GLOSS, .7f); set(Trait.LIP_RICH, .3f); ownBody = true; set(Trait.BODY_HUE, 192f); set(Trait.BODY_LIGHT, .72f) }) }
        fun hsl(h: Float, s: Float, l: Float, a: Int = 255): Int { val c = (1f - abs(2f * l - 1f)) * s; val hh = ((h % 360f) + 360f) % 360f / 60f; val x = c * (1f - abs(hh % 2f - 1f)); val m = l - c / 2f
            val (r, g, b) = when (hh.toInt()) { 0 -> Triple(c, x, 0f); 1 -> Triple(x, c, 0f); 2 -> Triple(0f, c, x); 3 -> Triple(0f, x, c); 4 -> Triple(x, 0f, c); else -> Triple(c, 0f, x) }
            fun q(k: Float): Int { return ((k + m) * 255f + .5f).toInt().coerceIn(0, 255) }
            return (a shl 24) or (q(r) shl 16) or (q(g) shl 8) or q(b) }
    }
}

/** What the face is feeling; it changes the free face without changing whose face it is. */
internal enum class Feeling { CALM, HAPPY, LAUGH, FIERCE, HURT, SAD, SLEEPY, SHOCK, LOVE, PROUD, DIZZY, EAT, FOCUS;
    companion object { fun of(f: BuddyFace?): Feeling = when (f) { BuddyFace.LOVE, BuddyFace.HEART_POP, BuddyFace.KISS, BuddyFace.BLUSH, BuddyFace.DREAMY, BuddyFace.HUG, BuddyFace.NUZZLE -> LOVE; BuddyFace.HAPPY, BuddyFace.GRIN, BuddyFace.WINK, BuddyFace.CHEER, BuddyFace.EXCITED, BuddyFace.HYPER, BuddyFace.SPARKLE_EYES, BuddyFace.PLAY_BALL -> HAPPY; BuddyFace.GIGGLE, BuddyFace.TICKLE -> LAUGH
        BuddyFace.SLEEPY, BuddyFace.DOZE, BuddyFace.NOD, BuddyFace.BUBBLE, BuddyFace.RUB_EYES -> SLEEPY; BuddyFace.SAD, BuddyFace.LONELY, BuddyFace.TEARY, BuddyFace.SOB, BuddyFace.SIGH, BuddyFace.SNIFF, BuddyFace.GLOOMY, BuddyFace.HUNGRY -> SAD; BuddyFace.SCARED, BuddyFace.SHOCK, BuddyFace.WOW, BuddyFace.SURPRISED_HAPPY, BuddyFace.THUNDER_STARTLE -> SHOCK; BuddyFace.DIZZY, BuddyFace.DIZZY_HEAT -> DIZZY; BuddyFace.MUNCH, BuddyFace.DROOL -> EAT; else -> CALM } } }

/** The state of the skin in a close-up. All 0…1. */
internal class Skin(var sweat: Float = 0f, var rain: Float = 0f, var dust: Float = 0f, var frost: Float = 0f, var flush: Float = 0f, var scratches: Float = 0f, var rim: Int = 0xFFFFE0A8.toInt())

/** The free face of the companion, with (0, 0) between the eyes. [detail] 0: at play; 1: a close-up, with the light in the iris, single lashes and everything on the skin. */
internal object FreeFace {
    fun draw(p: Pen, look: Look, feel: Feeling, t: Float, lx: Float, ly: Float, detail: Float = 0f, wide: Float = 1f, browInk: Int = 0) = FacePaint.draw(p, look, Mien.of(feel), null, false, t, lx, ly, detail, if (browInk != 0) browInk else 0xFF53363E.toInt(), wide)

    /** Everything on the skin of a close-up, over the body's own outline [form] in its 100-unit box. */
    fun skin(p: Pen, form: Form, k: Skin, t: Float) = with(p) {
        val n = c.save(); c.clipPath(form.path)
        // Fine grain, and light that goes a little way in and comes out warm along the edge.
        for (i in 0 until 150) { val x = 14f + chance(i, 31) * 74f; val y = 18f + chance(i, 32) * 54f; dot(x, y, .16f + chance(i, 33) * .16f, if (i % 2 == 0) 0x24FFFFFF else 0x1F6A3A1A) }
        haze(18f, 40f, 24f, 34f, k.rim, .55f); haze(86f, 60f, 22f, 30f, 0xFFFF6A4A.toInt(), .20f + .25f * k.flush)
        if (k.flush > 0f) haze(50f, 56f, 40f, 20f, 0xFFFF4A4A.toInt(), .30f * k.flush)
        if (k.dust > 0f) for (i in 0 until (46 * k.dust).toInt()) dot(18f + chance(i, 41) * 66f, 22f + chance(i, 42) * 46f, .3f + chance(i, 43) * .8f, 0x808A6A44.toInt())
        if (k.frost > 0f) for (i in 0 until (14 * k.frost).toInt()) { val x = 20f + chance(i, 51) * 62f; val y = 22f + chance(i, 52) * 44f; for (j in 0 until 3) { val a = j * 1.0472f + i; val r = 1f + chance(i, 53) * 1.6f; line(x - cos(a) * r, y - sin(a) * r, x + cos(a) * r, y + sin(a) * r, .25f, 0xD9FFFFFF.toInt()) } }
        if (k.scratches > 0f) for (i in 0 until (5 * k.scratches + .5f).toInt()) { val x = 26f + chance(i, 61) * 48f; val y = 28f + chance(i, 62) * 34f; for (j in 0..1) line(x + j * 1.5f, y, x + 4f + j * 1.5f, y + 2.6f, .45f, 0xB3D8434F.toInt()) }
        for (i in 0 until (9 * k.sweat).toInt()) { val slow = .05f + chance(i, 81) * .05f; val u = (t * slow + chance(i, 82)) % 1f; bead(p, 22f + chance(i, 83) * 58f, 24f + u * 34f, 1f + chance(i, 84) * .9f, ease(u * 5f) * ease((1f - u) * 5f)) }
        for (i in 0 until (16 * k.rain).toInt()) { val u = (t * (.16f + chance(i, 91) * .22f) + chance(i, 92)) % 1f; val x = 16f + chance(i, 93) * 70f + sin(u * 9f + i) * .8f; val y = 16f + u * 56f; line(x, y - 7f * (1f - u * .4f), x, y, .55f, 0x40FFFFFF); bead(p, x, y, .8f + chance(i, 94) * .8f, 1f) }
        c.restoreToCount(n)
        stroke(form.path, mixColor(k.rim, -1, .35f), .55f)
    }
    private fun bead(p: Pen, x: Float, y: Float, r: Float, k: Float) = p.faded(k) { oval(x, y + r * .15f, r * .86f, r * 1.12f, 0x40204060); oval(x, y, r * .78f, r * 1.02f, 0x73E6F6FF); oval(x, y + r * .5f, r * .46f, r * .28f, 0x99FFFFFF.toInt()); dot(x - r * .26f, y - r * .42f, r * .22f, -1) }
}

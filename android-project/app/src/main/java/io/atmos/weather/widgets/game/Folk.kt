package io.atmos.weather.widgets.game

import io.atmos.weather.widgets.game.three.Guest3
import kotlin.random.Random

/**
 * What the people of the road look like: one line for each guest of [Tales], in the same order. What is
 * not said – the face above all – comes from a throw of the dice that always falls the same for the same
 * person, so whoever meets the lighthouse keeper again knows them again.
 */
internal object Folk {
    private val lines = """
        boy=1 rear=16 bang=12 hair=D8DCE4 outfit=6 hat=beanie_blue hold=lantern tall=1.04
        boy=1 rear=17 bang=10 hair=6B4A32 outfit=6 hat=cap cape=1 tall=1.0 dye=25,13,33,0,7,5,33
        boy=1 rear=18 bang=12 hair=8A8F9C outfit=8 glasses=monocle iris=CLOCK tall=.96
        rear=8 bang=8 hair=4A3A34 outfit=3 hat=straw hold=umbrella tall=1.05
        rear=9 bang=2 hair=B8623A outfit=1 hat=beanie_red hold=wand tall=1.0
        boy=1 rear=20 bang=12 hair=C9CED8 outfit=6 hat=cap glasses=round tall=1.06
        boy=1 rear=21 bang=12 hair=E8B060 outfit=9 hat=chef tall=1.0 cheek=1.2
        rear=15 bang=8 hair=7A5230 outfit=3 glasses=round hat=grad tall=1.02
        boy=1 rear=6 bang=3 hair=EBC878 outfit=4 plates=1 cape=1 tall=1.08
        rear=14 bang=1 hair=5FA072 outfit=3 hat=straw hold=rose tall=.98 ears=10
        rear=13 bang=4 hair=CC4450 outfit=1 hat=flower tall=1.0
        boy=1 rear=19 bang=11 hair=8FB8EC outfit=4 hat=rainhat tall=1.05
        rear=7 bang=8 hair=453A42 outfit=2 glasses=round tall=.95
        rear=3 bang=9 hair=F39250 outfit=7 hold=kite tall=.97 ears=3 tail=1
        boy=1 rear=8 bang=2 hair=9474D6 outfit=2 hat=wizard tall=1.03
        rear=5 bang=1 hair=B8623A outfit=5 glasses=round tall=1.0
        boy=1 rear=16 bang=11 hair=EBC878 outfit=9 hat=straw tall=1.03
        boy=1 rear=16 bang=13 hair=3A66A0 outfit=8 tall=.98
        rear=9 bang=8 hair=92E0CC outfit=5 hat=flower tall=1.0
        boy=1 rear=17 bang=13 hair=E2E6F0 outfit=4 hat=beanie_blue hold=icecream tall=1.03
        rear=2 bang=5 hair=9474D6 outfit=2 cape=1 hold=lantern tall=.96
        boy=1 rear=20 bang=12 hair=4A3A34 outfit=7 hat=straw tall=1.07
        rear=0 bang=1 hair=453A42 outfit=6 ears=3 tail=1 tall=.92
        rear=11 bang=1 hair=D8DCE4 outfit=5 tall=1.0
        boy=1 rear=19 bang=13 hair=F4F0E6 outfit=4 hat=straw cape=1 tall=1.04
        boy=1 rear=17 bang=10 hair=F39250 outfit=1 hat=cap tall=1.02
        rear=13 bang=9 hair=CC4450 outfit=7 hold=balloon tall=.98
        rear=4 bang=1 hair=EE94B2 outfit=5 hold=umbrella tall=.94
        boy=1 rear=20 bang=12 hair=8A8F9C outfit=8 hold=lantern tall=1.02
        rear=8 bang=4 hair=453A42 outfit=5 glasses=monocle hold=redpacket tall=1.0
        boy=1 rear=16 bang=11 hair=7A5230 outfit=3 glasses=round tall=1.01
        rear=7 bang=8 hair=D8DCE4 outfit=5 tall=.97
        boy=1 rear=6 bang=9 hair=B8623A outfit=7 tall=1.06
        rear=14 bang=1 hair=5FA072 outfit=9 hold=lantern tall=.90
        boy=1 rear=0 bang=9 hair=E8803A outfit=1 ears=4 tail=2 tall=.95
        boy=1 rear=18 bang=12 hair=33343F outfit=8 glasses=disguise tall=1.0
        rear=12 bang=6 hair=EBC878 outfit=2 hat=chef hold=wand tall=1.02
        rear=7 bang=1 hair=E2E6F0 outfit=5 glasses=round tall=.94
        rear=5 bang=2 hair=7A5230 outfit=8 tall=1.0
        boy=1 rear=16 bang=13 hair=8FB8EC outfit=6 hat=cap cape=1 tall=1.0
        rear=1 bang=9 hair=F4F0E6 outfit=9 ears=5 tail=3 tall=.93
        boy=1 rear=19 bang=13 hair=92E0CC outfit=3 hat=sprout tall=.95
        rear=11 bang=1 hair=9474D6 outfit=8 tall=.99
        boy=1 rear=16 bang=11 hair=3A66A0 outfit=4 hat=rainhat hold=umbrella tall=1.0
        rear=4 bang=2 hair=F39250 outfit=9 hat=party tall=.96
        boy=1 rear=18 bang=12 hair=4A3A34 outfit=4 plates=1 cape=1 tall=1.10
        rear=2 bang=5 hair=D8DCE4 outfit=8 hold=lantern tall=1.02
        rear=14 bang=6 hair=8FB8EC outfit=6 tall=.91
        rear=15 bang=8 hair=B8623A outfit=3 ears=8 glasses=round tall=1.0
        boy=1 rear=20 bang=12 hair=453A42 outfit=1 hat=pomelo tall=.98
        boy=1 rear=17 bang=11 hair=3A66A0 outfit=4 tall=1.0
        boy=1 rear=16 bang=13 hair=EBC878 outfit=6 hat=straw tall=.95
        boy=1 rear=17 bang=10 hair=CC4450 outfit=7 hold=balloon glasses=shades tall=1.04
        boy=1 rear=21 bang=13 hair=EBC878 outfit=2 hat=crown cape=1 tall=.99
        boy=1 rear=8 bang=7 hair=C9CED8 outfit=4 plates=1 cape=1 tall=1.09
        rear=1 bang=5 hair=9474D6 outfit=2 hat=wizard hold=wand tall=.93
        boy=1 rear=19 bang=11 hair=7A5230 outfit=7 hat=cap tall=1.05
        boy=1 rear=18 bang=12 hair=24222C outfit=8 cape=1 tall=1.02
        rear=9 bang=8 hair=EE94B2 outfit=5 hat=flower hold=rose tall=1.0
        rear=8 bang=4 hair=453A42 outfit=8 hold=lantern tall=1.01
        boy=1 rear=17 bang=13 hair=F39250 outfit=3 hat=cap tall=1.0
        boy=1 rear=17 bang=10 hair=33343F outfit=8 glasses=shades hat=beanie_red tall=1.03
        rear=7 bang=8 hair=8A8F9C outfit=2 glasses=round tall=.98
        rear=4 bang=9 hair=5FA072 outfit=3 ears=10 tall=.94
        boy=1 rear=21 bang=12 hair=4A3A34 outfit=1 hat=straw tall=1.03
        rear=14 bang=0 hair=E2E6F0 outfit=3 ears=8 tall=1.0
        rear=11 bang=1 hair=EE94B2 outfit=5 glasses=monocle tall=.97
        boy=1 rear=8 bang=7 hair=D8DCE4 outfit=7 hat=straw cape=1 tall=1.02
        rear=1 bang=7 hair=453A42 outfit=6 glasses=round tall=.96
        boy=1 rear=16 bang=10 hair=F39250 outfit=9 hold=sparkler tall=.98
        rear=3 bang=8 hair=8FB8EC outfit=4 hat=straw tall=1.02
        rear=14 bang=1 hair=7FC06A outfit=3 ears=10 hat=sprout tall=.88
        boy=1 rear=0 bang=2 hair=33343F outfit=2 ears=7 cape=1 tall=1.10
        rear=9 bang=0 hair=F8E8B0 outfit=4 ears=9 tall=.97
        boy=1 rear=6 bang=4 hair=C9CED8 outfit=8 glasses=visor tall=1.0
        boy=1 rear=16 bang=13 hair=E2E6F0 outfit=4 hat=beanie_blue tall=.96
        boy=1 rear=20 bang=12 hair=4A3A34 outfit=1 hat=chef tall=1.05
        rear=8 bang=8 hair=7A5230 outfit=5 glasses=round tall=1.01
        rear=1 bang=2 hair=5FA072 outfit=6 hat=cap tall=.99
        boy=1 rear=6 bang=9 hair=92E0CC outfit=8 glasses=visor cape=1 tall=1.02
        rear=13 bang=2 hair=CC4450 outfit=5 hat=flower tall=.99
        rear=5 bang=8 hair=EBC878 outfit=3 ears=1 glasses=round tall=1.0
        boy=1 rear=19 bang=11 hair=24222C outfit=2 cape=1 ears=2 tall=1.05
        boy=1 rear=16 bang=13 hair=B8623A outfit=9 hold=wand tall=.88
    """.trimIndent().lines()
    /** Colours that go together, for cloth, trim, leather, shirt, scarf, trousers and boots (numbers of [HeroStyle.CLOTHS]). */
    private val SCHEMES = arrayOf(intArrayOf(26, 14, 34, 1, 8, 4, 35), intArrayOf(18, 13, 34, 1, 11, 35, 34), intArrayOf(9, 10, 35, 1, 14, 4, 35), intArrayOf(22, 1, 34, 0, 10, 3, 34), intArrayOf(29, 27, 4, 0, 14, 26, 4), intArrayOf(33, 34, 34, 1, 22, 35, 35), intArrayOf(1, 12, 34, 0, 12, 34, 35), intArrayOf(6, 32, 34, 0, 32, 3, 34), intArrayOf(25, 23, 35, 1, 14, 26, 34), intArrayOf(4, 14, 35, 2, 7, 5, 5), intArrayOf(16, 18, 34, 0, 13, 34, 34), intArrayOf(12, 1, 35, 1, 19, 35, 35), intArrayOf(23, 25, 3, 0, 31, 26, 3), intArrayOf(20, 22, 34, 1, 30, 22, 34))
    val count: Int get() = lines.size
    private val made = HashMap<Int, Guest3>()
    /** Guest [i] ready for the stage; null for none. */
    fun of(i: Int): Guest3? { val line = lines.getOrNull(i) ?: return null; return made.getOrPut(i) { val f = line.trim().split(' ').associate { val (k, v) = it.split('='); k to v }; Guest3(style(i, f).dress(plates = f["plates"] == "1"), f["hat"], f["glasses"], f["hold"], if (i % 7 == 3) .97f else 1f) } }
    internal fun style(i: Int, f: Map<String, String> = lines[i].trim().split(' ').associate { val (k, v) = it.split('='); k to v }): HeroStyle { val r = Random(i * 7919 + 41); fun n(k: String): Int? { return f[k]?.toIntOrNull() }
        return HeroStyle().apply { boy = f["boy"] == "1"; look = Look().apply { classic = false; eye = EyeShape.entries.random(r); brow = BrowShape.entries[r.nextInt(BrowShape.entries.size - 1)]; lash = LashShape.entries[r.nextInt(4)]; nose = NoseShape.entries.random(r).takeIf { it != NoseShape.CAT } ?: NoseShape.SHADE; mouth = listOf(MouthShape.SMILE, MouthShape.SMALL, MouthShape.CAT, MouthShape.LINE, MouthShape.SMIRK, MouthShape.HEART).random(r); iris = f["iris"]?.let { IrisPattern.valueOf(it) } ?: IrisPattern.entries.random(r); shine = ShineShape.entries.random(r); blush = BlushShape.entries.random(r)
                mark = if (r.nextInt(3) == 0) listOf(Mark.MOLE, Mark.FRECKLES, Mark.PLASTER, Mark.MOLES, Mark.SCAR, Mark.DROP, Mark.STAR).random(r) else Mark.NONE; mirror = false; fun soft(t: Trait, k: Float) = set(t, t.usual + (r.nextFloat() * 2f - 1f) * k * (if (r.nextBoolean()) t.high - t.usual else t.usual - t.low))
                for (t in listOf(Trait.EYE_SIZE, Trait.EYE_GAP, Trait.EYE_TILT, Trait.EYE_TALL, Trait.BROW_TILT, Trait.BROW_THICK, Trait.MOUTH_WIDE, Trait.FACE_WIDE, Trait.FACE_LONG, Trait.CHEEK, Trait.JAW, Trait.CHIN_LONG, Trait.CHIN_WIDE, Trait.SHOULDERS, Trait.WAIST, Trait.LEG_LONG, Trait.ARM_THICK, Trait.HAIR_LONG, Trait.HAIR_PUFF)) soft(t, .5f); set(Trait.IRIS_HUE, r.nextFloat() * 360f); set(Trait.IRIS_LIGHT, .36f + .2f * r.nextFloat()); set(Trait.LASHES, .3f + .5f * r.nextFloat()); set(Trait.BLUSH, .2f + .4f * r.nextFloat()); f["cheek"]?.let { set(Trait.CHEEK, it.toFloat()) }
                f["hair"]?.toInt(16)?.let { c -> val x = ((c shr 16) and 255) / 255f; val y = ((c shr 8) and 255) / 255f; val z = (c and 255) / 255f; val hi = maxOf(x, y, z); val lo = minOf(x, y, z); val l = (hi + lo) / 2f; val d = hi - lo; val s = if (d < .001f) 0f else d / (1f - kotlin.math.abs(2f * l - 1f)); val h = if (d < .001f) 0f else 60f * (if (hi == x) ((y - z) / d + 6f) % 6f else if (hi == y) (z - x) / d + 2f else (x - y) / d + 4f); ownHair = true; set(Trait.HAIR_HUE, h); set(Trait.HAIR_RICH, s); set(Trait.HAIR_LIGHT, l) } }
            if (boy) { val l = look; val was = Trait.entries.associateWith { l[it] - it.usual }; val i0 = l.iris; HeroStyle.manly(l); l.iris = i0; l.eye = HeroStyle.MEN_EYES.random(r); l.brow = HeroStyle.MEN_BROWS.random(r); l.mouth = HeroStyle.MEN_MOUTHS.random(r); l.nose = listOf(NoseShape.LINE, NoseShape.SHADE, NoseShape.POINT).random(r); l.lash = LashShape.NONE; l.blush = BlushShape.SOFT; for (t in listOf(Trait.EYE_SIZE, Trait.EYE_GAP, Trait.FACE_WIDE, Trait.FACE_LONG, Trait.CHEEK, Trait.JAW, Trait.CHIN_LONG, Trait.SHOULDERS, Trait.WAIST, Trait.ARM_THICK)) l[t] = l[t] + was[t]!! * .6f; f["cheek"]?.let { l[Trait.CHEEK] = it.toFloat() * .5f } }
            rear = n("rear") ?: 0; bang = n("bang") ?: 0; side = if (boy) (if (rear >= 16) 6 + r.nextInt(2) else 0) else r.nextInt(6); ears = n("ears") ?: 0; tail = n("tail") ?: 0; outfit = n("outfit") ?: 0; cape = f["cape"] == "1"; skin = if (r.nextInt(5) < 3) r.nextInt(3) else r.nextInt(HeroStyle.SKINS.size - 1); tall = f["tall"]?.toFloat() ?: 1f; f["dye"]?.split(',')?.forEachIndexed { k, v -> if (k < dye.size) dye[k] = v.toInt() } ?: run { if (i >= 18 && r.nextInt(5) < 3) { val q = SCHEMES[(i * 5 + 3) % SCHEMES.size]; for (k in dye.indices) dye[k] = q[k] } } } }
}

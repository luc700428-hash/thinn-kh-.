import json,numpy as np
from tt import *
z=np.load('model.npz');sts=json.load(open('sts.json'));b=z['b'];s=z['s']
P='/home/claude/main/android-project/app/src/main/java/io/atmos/weather/earthquake/'
D=[0,2,5,8,10,15,20,25,30,35,40,50,60,75,100];X=np.arange(0,401,10.)
def rows(V):return ',\n'.join('        intArrayOf('+','.join(str(int(round(v*100))) for v in table(V,float(d),X))+')' for d in D)
open(P+'TaiwanWaves.kt','w').write('''package io.atmos.weather.earthquake

/**
 * When the P and the S wave of an earthquake reach a place in Taiwan, and how far they have come by now.
 *
 * The rings on every map were drawn with two fixed speeds until r175, while the countdown came from a travel-time table:
 * against 3,099 S arrivals picked at Taiwanese stations (29 earthquakes of 2018–2024, International Seismological Centre)
 * the fixed speed was wrong by 2.2 s in the middle and by 9 s for one in ten; the tables by 1.2 s and 3.7 s. Rings and
 * countdown now ask the same table, so the ring reaches the person when the countdown ends.
 *
 * Two models of the ground are asked and the earlier S wave counts: IASP91 and the 1-D model the Central Weather
 * Administration locates earthquakes with (Chen 1995, in EPS 57, 809–823, table 1). Rebuild: tools/seismic/build_waves.py.
 */
internal object TaiwanWaves {
    /** The countdown ends this much before the calculated moment: half of all real arrivals come before it. */
    const val MARGIN_S = 1.0
    private const val STEP = 10.0
    private val depths = doubleArrayOf('''+','.join(f'{float(d)}' for d in D)+''')
    fun near(latitude: Double?, longitude: Double?) = latitude != null && longitude != null && latitude in 20.5..27.0 && longitude in 118.0..125.5

    /** Seconds until the S wave, the strong shaking, is there; null beyond what the tables know. */
    fun s(depthKm: Double, km: Double, taiwan: Boolean = true): Double? {
        val world = SeismicLocalPrediction.travelSeconds(depthKm, km); val here = if (taiwan) read(sTable, depthKm, km) else null
        return if (world != null && here != null) minOf(world, here) else world ?: here
    }

    /** Seconds until the P wave, the first light tremor. */
    fun p(depthKm: Double, km: Double, taiwan: Boolean = true): Double? = (if (taiwan) read(pTable, depthKm, km) else null) ?: SeismicLocalPrediction.travelSeconds(depthKm, km)?.div(1.76)

    /** How far from the epicentre the ground has begun to shake [seconds] after the earthquake: 0 while the wave is still below. */
    fun reach(seconds: Double, depthKm: Double, s: Boolean, taiwan: Boolean = true): Double {
        fun time(km: Double) = if (s) s(depthKm, km, taiwan) else p(depthKm, km, taiwan)
        if (seconds <= (time(0.0) ?: return 0.0)) return 0.0
        var low = 0.0; var high = 1200.0; time(high)?.let { if (it <= seconds) return high } ?: return 0.0
        repeat(26) { val mid = (low + high) / 2; if ((time(mid) ?: Double.MAX_VALUE) <= seconds) low = mid else high = mid }
        return low
    }

    private fun read(t: Array<IntArray>, depthKm: Double, km: Double): Double? {
        if (!depthKm.isFinite() || !km.isFinite() || depthKm !in 0.0..depths.last() || km !in 0.0..STEP * (t[0].size - 1)) return null
        var i = 0; while (i < depths.size - 2 && depths[i + 1] <= depthKm) i++
        val a = (depthKm - depths[i]) / (depths[i + 1] - depths[i]); val j = (km / STEP).toInt().coerceAtMost(t[0].size - 2); val b = km / STEP - j
        fun row(r: IntArray) = r[j] + (r[j + 1] - r[j]) * b
        return (row(t[i]) * (1 - a) + row(t[i + 1]) * a) / 100.0
    }
    /** Hundredths of a second, every 10 km. */
    private val sTable = arrayOf(
'''+rows(VS)+''')
    private val pTable = arrayOf(
'''+rows(VP)+''')
}
''')
cs=sorted(set(c for *_,c in sts))
txt=''.join(f'{la:.2f} {lo:.2f} {cs.index(c)} {v:+.2f};' for (la,lo,c),v in zip(sts,s))
lines=[txt[i:i+150] for i in range(0,len(txt),150)]
open('/tmp/gm/sites.txt','w').write(' +\n        '.join('"'+l+'"' for l in lines));json.dump(cs,open('/tmp/gm/cs.json','w'),ensure_ascii=False)
print([round(v,4) for v in b],cs,len(lines));m=[(e['m'],e['h'],e['lat'],e['lon']) for e in json.load(open('evs.json'))];m=np.array(m);print(m.min(0),m.max(0))

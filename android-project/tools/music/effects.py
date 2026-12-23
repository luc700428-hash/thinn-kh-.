"""Short sounds of the buddy's world: steps, coins, stones, blades and the voices of the story. All worked out, nothing sampled.

    python3 -I effects.py OUTDIR [name ...]
"""
import sys, pathlib, subprocess, tempfile
import numpy as np
sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
from synth import *
import scipy.io.wavfile as wav
R = np.random.default_rng(77)
def noise(d): return R.standard_normal(int(d * SR))
def env(d, a, tau): t = T(d); return np.minimum(1, t / a) * np.exp(-np.maximum(0, t - a) / tau)
def at(x, y, s): i = int(s * SR); n = max(len(x), i + len(y)); z = np.zeros(n); z[:len(x)] += x; z[i:i + len(y)] += y; return z
def mix(*parts):
    n = max(len(p) for p in parts); return sum(np.concatenate([p, np.zeros(n - len(p))]) for p in parts)
def thud(f, d, tau, drop=.5): t = T(d); return np.sin(2 * np.pi * np.cumsum(f * (1 + drop * np.exp(-t / .012))) / SR) * np.exp(-t / tau)
def grains(d, n, lo, hi, tau, spread):
    """Many tiny crackles, close together at first."""
    x = np.zeros(int(d * SR))
    for _ in range(n):
        i = int(min(d * .9, abs(R.normal(0, spread))) * SR); g = bp(noise(.02), lo * R.uniform(.8, 1.2), hi) * np.exp(-T(.02) / tau) * R.uniform(.3, 1); e = min(len(g), len(x) - i); x[i:i + e] += g[:e]
    return x
def ring(fs, d, a=.0008):
    t = T(d); return sum(np.sin(2 * np.pi * f * t + R.uniform(0, 6)) * g * np.exp(-t / q) for f, g, q in fs) * np.minimum(1, t / a)
def step_grass(): return mix(.5 * thud(88, .22, .030) + .55 * bp(noise(.22), 900, 5200) * env(.22, .020, .040), .5 * at(np.zeros(1), bp(noise(.13), 2200, 7600) * env(.13, .012, .026), .055))
def step_stone(): return mix(.75 * thud(150, .20, .018) + .5 * bp(noise(.20), 1300, 4200) * env(.20, .0015, .010), .22 * at(np.zeros(1), bp(noise(.09), 1800, 6000) * env(.09, .001, .008), .046))
def step_sand(): return .35 * thud(78, .26, .032) + .75 * bp(noise(.26), 600, 3400) * env(.26, .032, .052) + .3 * grains(.26, 40, 2000, 7000, .002, .07)
def step_snow(): return .40 * thud(92, .28, .030) + 1.1 * grains(.28, 120, 1400, 6200, .0035, .075) + .22 * bp(noise(.28), 500, 2200) * env(.28, .020, .060)
def step_wood(): return ring(((118, .9, .050), (236, .45, .034), (415, .25, .022), (690, .12, .012)), .26) + .30 * bp(noise(.26), 900, 3000) * env(.26, .001, .008)
def bubble(f, d, up=.6): t = T(d); return np.sin(2 * np.pi * np.cumsum(f * (1 + up * t / d)) / SR) * np.exp(-t / (d * .28)) * np.minimum(1, t / .002)
def step_water():
    x = .6 * bp(noise(.36), 700, 5200) * env(.36, .010, .070) + .3 * thud(130, .36, .030)
    for s, f in ((.03, 620), (.07, 900), (.12, 760), (.17, 1150)): x = at(x, .30 * bubble(f, .07), s)
    return x
def clink(k=1.): return ring(((2893 * k, .55, .16), (4610 * k, .42, .11), (6745 * k, .30, .07), (9120 * k, .15, .04), (3010 * k, .25, .14)), .42) + .10 * hp(noise(.42), 6000) * env(.42, .0005, .003)
def coins():
    x = np.zeros(int(1.15 * SR)); s = 0.
    for i in range(15): x = at(x, clink(R.uniform(.82, 1.24)) * (.9 - .045 * i), s); s += .025 + .0045 * i * R.uniform(.7, 1.3)
    return x
def stone(): x = thud(74, .5, .070, .9) + .75 * bp(noise(.5), 240, 1900) * env(.5, .001, .030); return at(at(x, .4 * step_stone(), .12), .22 * step_stone(), .21)
def ball(): t = T(.34); return np.sin(2 * np.pi * np.cumsum(150 + 170 * np.exp(-t / .030)) / SR) * np.exp(-t / .060) + .24 * bp(noise(.34), 500, 2400) * env(.34, .001, .010) + .16 * ring(((610, .6, .05), (980, .3, .03)), .34)
def blade():
    t = T(1.0); x = ring(((1840, .5, .22), (2960, .55, .30), (4130, .45, .26), (5480, .35, .18), (7260, .25, .12), (9400, .15, .08), (2975, .3, .34)), 1.0, .0004); sw = hp(noise(1.0), 3200) * env(1.0, .0006, .022); return .7 * x * (1 + .12 * np.sin(2 * np.pi * 27 * t)) + .8 * sw + .5 * thud(170, 1.0, .02)
def sparkle():
    x = np.zeros(int(1.0 * SR))
    for i, n in enumerate((84, 88, 91, 96, 100, 103)): f = hz(n); x = at(x, ring(((f, .5, .22), (f * 2.76, .16, .06), (f * 2, .12, .12)), .6) * (.95 - .10 * i), .045 * i)
    return x
def page(): t = T(.34); return bp(noise(.34), 1100, 8200) * (np.exp(-((t - .07) / .042) ** 2) * .7 + np.exp(-((t - .19) / .030) ** 2) * 1.) * (1 + .5 * np.sin(2 * np.pi * 41 * t)) + .18 * thud(170, .34, .02) * (t > .19)
def sweep(d, lo, hi, w=.5):
    """Air that rushes by: a band of noise that climbs and falls again."""
    n = int(d * SR); t = T(d); u = t / d; x = noise(d); y = np.zeros(n); lp_ = 0.; bp_ = 0.; fc = lo * (hi / lo) ** np.sin(np.pi * np.clip(u, 0, 1)) ; f = 2 * np.sin(np.pi * np.minimum(fc, SR / 7) / SR)
    for i in range(n): hp_ = x[i] - lp_ - w * bp_; bp_ += f[i] * hp_; lp_ += f[i] * bp_; y[i] = bp_
    return y * np.sin(np.pi * u) ** 1.6
def whoosh(): return sweep(.55, 260, 2600)
def plop(): x = .9 * bubble(330, .16, 1.3); x = at(x, .4 * bubble(720, .10, .8), .075); return at(x, .5 * bp(noise(.3), 900, 4800) * env(.3, .006, .055), .01)
def roar():
    t = T(1.5); f = 78 * (1 + .35 * np.sin(np.pi * np.clip(t / 1.2, 0, 1))) * (1 + .03 * np.cumsum(noise(1.5)) / 300); ph = 2 * np.pi * np.cumsum(f) / SR; g = (np.sin(ph) + .7 * np.sin(2 * ph + .4) + .5 * np.sin(3 * ph) + .35 * np.sin(4.02 * ph) + .25 * np.sin(6 * ph)) * (1 + .5 * np.sin(2 * np.pi * 31 * t)); g = np.tanh(1.5 * g); g = bp(g, 70, 900) + .5 * bp(g, 900, 2100); n = bp(noise(1.5), 180, 1500) * .7
    return (g + n) * np.minimum(1, t / .11) * np.clip((1.5 - t) / .55, 0, 1) ** 1.4
def syllable(f0, vowels, d, breath=.05, rough=0., glide=.06):
    """A tiny voice: a buzz through the two or three hollows of a mouth, sliding from one vowel into the next."""
    t = T(d + .05); u = np.clip(t / d, 0, 1); f = f0 * (1 + glide * np.sin(np.pi * u) - .03 * u) * (1 + .010 * np.sin(2 * np.pi * 6.2 * t)); ph = np.cumsum(f) / SR; x = np.zeros(len(t))
    F = np.array([vowels[0]]).T * (1 - u) + np.array([vowels[-1]]).T * u
    for k in range(1, 40):
        fk = f * k
        if fk.max() > 9000: break
        a = sum(g * np.exp(-((fk - F[i]) / bw) ** 2) for i, (g, bw) in enumerate(((1., 170), (.55, 230), (.26, 360)))) + .03; x += a / k ** .35 * np.sin(2 * np.pi * k * ph)
    if rough: x *= 1 + rough * np.sin(2 * np.pi * 24 * t)
    return (x + breath * bp(noise(d + .05), 1200, 6500)[:len(t)]) * np.minimum(1, t / .012) * np.clip((d + .05 - t) / .055, 0, 1) ** 1.3
A, E, I, O, U = (820, 1300, 2700), (560, 1950, 2700), (330, 2400, 3100), (500, 950, 2600), (360, 820, 2500)
def say_mate(): return syllable(560, (I, E), .085, .05, 0, .14)
def say_low(): return syllable(172, (O, A), .10, .06)
def say_high(): return syllable(272, (E, A), .095, .06)
def say_self(): return syllable(236, (A, O), .095, .05)
def say_beast(): return syllable(72, (O, U), .26, .16, .5, .10)
def cheer(): x = syllable(430, (E, A), .13, .06, 0, .10); return at(x, 1.1 * syllable(610, (A, I), .24, .06, 0, .16), .14)
def sigh(): d = .62; t = T(d); return mix(.8 * bp(noise(d), 500, 2600) * np.minimum(1, t / .10) * np.exp(-np.maximum(0, t - .10) / .17), .25 * at(np.zeros(1), syllable(330, (A, U), .34, .3, 0, -.18), .05))
def gasp(): t = T(.22); return at(.6 * bp(noise(.22), 1500, 6200) * (t / .22) ** 1.5, .8 * syllable(620, (A, O), .10, .10, 0, .2), .19)
LOUD = dict(step_grass=.42, step_sand=.40, step_snow=.42, step_stone=.50, step_wood=.52, step_water=.45, sigh=.40, page=.45, whoosh=.55)
NAMES = 'step_grass step_stone step_sand step_snow step_wood step_water coins clink stone ball blade sparkle page whoosh plop roar say_mate say_low say_high say_self say_beast cheer sigh gasp'.split()
if __name__ == '__main__':
    out = pathlib.Path(sys.argv[1]); out.mkdir(parents=True, exist_ok=True); hall = Room(.9, 5200, .008, 5)
    for n in (sys.argv[2:] or NAMES):
        x = globals()[n](); x = hp(x, 45); wet = .05 if n.startswith(('step', 'say')) else .16; y = np.stack([np.concatenate([x, np.zeros(int(.5 * SR))])] * 2); r = hall(np.stack([x, x])); m = min(y.shape[1], r.shape[1]); y[:, :m] += wet * r[:, :m]; peak = np.abs(y).max(); y *= LOUD.get(n, .8) / peak
        q = np.where(np.abs(y).max(0) > .0012)[0]; y = y[:, :min(y.shape[1], q[-1] + 1)]; k = min(400, y.shape[1]); y[:, -k:] *= np.linspace(1, 0, k)
        w = tempfile.mktemp('.wav'); wav.write(w, SR, (y.T * 32767).astype(np.int16)); f = out / f'buddy_fx_{n}.ogg'; subprocess.run(['ffmpeg', '-y', '-loglevel', 'error', '-i', w, '-c:a', 'libvorbis', '-q:a', '4', '-map_metadata', '-1', str(f)], check=True); pathlib.Path(w).unlink(); print(n, '%.2f s' % (y.shape[1] / SR), f.stat().st_size // 1024, 'KB')

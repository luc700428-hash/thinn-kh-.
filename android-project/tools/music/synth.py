"""A small orchestra in numpy: every instrument is worked out from its physics or its spectrum, nothing is sampled."""
import numpy as np
from scipy.signal import butter, sosfilt, fftconvolve, lfilter
SR = 44100
def T(d): return np.arange(max(1, int(d * SR))) / SR
def hz(n): return 440.0 * 2 ** ((n - 69) / 12)
NAMES = {'c': 0, 'd': 2, 'e': 4, 'f': 5, 'g': 7, 'a': 9, 'b': 11}
def midi(s):
    n = NAMES[s[0]]; i = 1
    while i < len(s) and s[i] in '#b': n += 1 if s[i] == '#' else -1; i += 1
    return n + 12 * (int(s[i:]) + 1)
def lp(x, f, o=2): return sosfilt(butter(o, min(f, SR * .45), 'low', fs=SR, output='sos'), x)
def hp(x, f, o=2): return sosfilt(butter(o, f, 'high', fs=SR, output='sos'), x)
def bp(x, a, b, o=2): return sosfilt(butter(o, [a, min(b, SR * .45)], 'band', fs=SR, output='sos'), x)
def adsr(t, d, a, r, dec=0., sus=1.):
    e = np.minimum(1, t / max(a, 1e-4)); e = np.where(t > a, sus + (1 - sus) * np.exp(-(t - a) / max(dec, 1e-4)) if dec > 0 else 1., e); return e * np.clip((d + r - t) / r, 0, 1) ** 1.5

# ---- instruments: note number, length in seconds, strength 0..1 -> mono
def piano(n, d, v, rng):
    f = hz(n); L = min(6.5, d + 1.6); t = T(L); x = np.zeros(len(t)); B = 2.2e-4 * 2 ** ((n - 60) / 14); tau = 2.6 * 2 ** (-(n - 60) / 20)
    for k in range(1, 15):
        fk = f * k * np.sqrt(1 + B * k * k)
        if fk > 15000: break
        a = (1 / k ** (1.35 - .45 * v)) * (abs(np.sin(np.pi * k * .117)) + .15); q = tau / (1 + .33 * (k - 1))
        for det, g in ((-.00035, .5), (.0004, .5)): x += a * g * np.sin(2 * np.pi * fk * (1 + det) * t + rng.uniform(0, 6.28)) * (.72 * np.exp(-t / (q * .35)) + .28 * np.exp(-t / (q * 1.6)))
    h = bp(rng.standard_normal(min(len(t), int(.03 * SR))), 300, 3500) * np.exp(-T(.03)[:min(len(t), int(.03 * SR))] / .006); x[:len(h)] += .22 * v * h
    rel = np.where(t > d, np.exp(-(t - d) / .22), 1.); return x * rel * np.minimum(1, t / .0018) * .55
def pluck(n, d, v, rng, bright=.5, body=1., tau=None):
    """A string that is plucked (harp, lute, guitar): partials that die the faster the higher they are."""
    f = hz(n); L = min(4.5, d + 1.9); t = T(L); x = np.zeros(len(t)); p = .14 + .10 * rng.random(); base = tau or 1.7 * 2 ** (-(n - 60) / 17)
    for k in range(1, 26):
        if f * k > 14000: break
        a = abs(np.sin(np.pi * k * p)) / k ** (1.55 - .6 * bright * (.6 + .4 * v)); x += a * np.sin(2 * np.pi * f * k * (1 + 4e-5 * k * k) * t + rng.uniform(0, 6.28) * .3) * np.exp(-t / (base / (1 + .22 * (k - 1))))
    c = bp(rng.standard_normal(int(.012 * SR)), 900, 6000) * np.exp(-T(.012) / .003); x[:len(c)] += .16 * v * bright * c; return x * np.minimum(1, t / .0012) * np.where(t > d + .5, np.exp(-(t - d - .5) / .4), 1.) * .62 * body
def musicbox(n, d, v, rng): f = hz(n); t = T(2.4); return (np.sin(2 * np.pi * f * t) * np.exp(-t / .62) + .32 * np.sin(2 * np.pi * f * 3.01 * t) * np.exp(-t / .16) + .20 * np.sin(2 * np.pi * f * 6.24 * t) * np.exp(-t / .05) + .10 * np.sin(2 * np.pi * f * 2 * t) * np.exp(-t / .4)) * np.minimum(1, t / .0012) * .46
def celesta(n, d, v, rng): f = hz(n); t = T(2.2); return (np.sin(2 * np.pi * f * t) * np.exp(-t / .75) + .24 * np.sin(2 * np.pi * f * 4 * t) * np.exp(-t / .14) + .14 * np.sin(2 * np.pi * f * 2 * t) * np.exp(-t / .5)) * np.minimum(1, t / .002) * .46
def marimba(n, d, v, rng): f = hz(n); t = T(1.2); c = bp(rng.standard_normal(len(t)), 700, 5000) * np.exp(-t / .004); return (np.sin(2 * np.pi * f * t) * np.exp(-t / (.30 * 2 ** (-(n - 60) / 26))) + .26 * np.sin(2 * np.pi * f * 3.93 * t) * np.exp(-t / .05) + .10 * np.sin(2 * np.pi * f * 9.6 * t) * np.exp(-t / .016) + .10 * c) * np.minimum(1, t / .0009) * .58
def flute(n, d, v, rng, breath=.10, dark=0.):
    f = hz(n); r = .12; t = T(d + r); vib = np.clip((t - .22) / .35, 0, 1) * (.0052 + .002 * v) * np.sin(2 * np.pi * (5.1 + rng.uniform(-.2, .2)) * t + rng.uniform(0, 6)); ph = 2 * np.pi * np.cumsum(f * (1 + vib) * (1 - .012 * np.exp(-t / .03))) / SR; am = 1 + 9 * vib
    x = np.sin(ph) + (.34 - .16 * dark) * np.sin(2 * ph + .4) + (.13 - .08 * dark) * np.sin(3 * ph + 1.) + .035 * np.sin(4 * ph) + .02 * np.sin(5 * ph); nz = bp(rng.standard_normal(len(t)), max(200, f * .8), min(f * 5, 9000)); e = adsr(t, d, .045, r, .5, .86); chiff = np.exp(-t / .035) * .9 + .35
    return (x * am * .62 + nz * breath * chiff * 2.2) * e * .55
def whistle(n, d, v, rng): f = hz(n); r = .08; t = T(d + r); g = f * (1 - .035 * np.exp(-t / .028)) * (1 + np.clip((t - .15) / .2, 0, 1) * .009 * np.sin(2 * np.pi * 5.8 * t)); ph = 2 * np.pi * np.cumsum(g) / SR; return (np.sin(ph) + .06 * np.sin(2 * ph) + .05 * bp(rng.standard_normal(len(t)), f * .7, f * 1.6)) * adsr(t, d, .03, r) * .44
def saw(ph): return 2 * (ph / (2 * np.pi) % 1) - 1
def softsaw(f, t, rng, cut, voices=5, spread=.0045, vib=.0035):
    x = np.zeros(len(t)); top = min(int(cut * 1.9 / max(f, 1)), 34)
    for i in range(voices):
        q = f * (1 + spread * (i / max(1, voices - 1) * 2 - 1) + rng.uniform(-.0006, .0006)); ph = 2 * np.pi * np.cumsum(q * (1 + vib * np.sin(2 * np.pi * (4.6 + rng.uniform(-.5, .7)) * t + rng.uniform(0, 6)) * np.clip(t / .5, 0, 1))) / SR + rng.uniform(0, 6.28)
        for k in range(1, max(2, top)): x += np.sin(k * ph) / k / (1 + (k * f / cut) ** 2.4)
    return x / voices
def strings(n, d, v, rng, a=.16, r=.42): t = T(d + r); f = hz(n); return softsaw(f, t, rng, 1500 + 2200 * v, 5) * adsr(t, d, a, r, 1.2, .9) * .42
def cello(n, d, v, rng): t = T(d + .30); f = hz(n); x = softsaw(f, t, rng, 1100 + 1500 * v, 2, .0012, .0058); return (x + .30 * bp(x, 220, 420) + .22 * bp(x, 900, 1500)) * adsr(t, d, .09, .30, 1., .9) * .46
def stacc(n, d, v, rng): t = T(.30); f = hz(n); return softsaw(f, t, rng, 1700 + 2600 * v, 4) * adsr(t, .07, .010, .20) * .58
def pizz(n, d, v, rng): f = hz(n); t = T(.55); x = sum(np.sin(2 * np.pi * f * k * t) / k ** 1.3 * np.exp(-t / (.17 / (1 + .35 * k))) for k in range(1, 9)); return x * np.minimum(1, t / .0016) * .62
def choir(n, d, v, rng, vowel='a'):
    t = T(d + .7); f = hz(n); F = {'a': ((760, 1.), (1180, .55), (2700, .22)), 'o': ((430, 1.), (820, .5), (2600, .12)), 'u': ((330, 1.), (720, .28), (2500, .08))}[vowel]; x = np.zeros(len(t))
    for i in range(6):
        q = 2 * np.pi * np.cumsum(f * (1 + rng.uniform(-.004, .004) + .0052 * np.sin(2 * np.pi * rng.uniform(4.6, 5.8) * t + rng.uniform(0, 6)))) / SR
        for k in range(1, min(30, int(5200 / f) + 1)): fk = f * k; a = sum(g / (1 + ((fk - c) / (90 + c * .07)) ** 2) for c, g in F) + .04; x += a * np.sin(k * q + i) / k ** .35
    return x / 6 * adsr(t, d, .30, .7) * .34
def bass(n, d, v, rng): f = hz(n); t = T(d + .12); return (np.sin(2 * np.pi * f * t) + .42 * np.sin(4 * np.pi * f * t) * np.exp(-t / .5) + .16 * np.sin(6 * np.pi * f * t) * np.exp(-t / .25)) * adsr(t, d, .006, .12, .9, .62) * .60
def pad(n, d, v, rng): t = T(d + 1.1); f = hz(n); x = sum(np.sin(2 * np.pi * f * m * (1 + c) * t + p) * g for m, g in ((1, 1.), (2, .30), (3, .10)) for c, p in ((-.0028, 0), (.0031, 2), (.0004, 4))) / 3; return x * adsr(t, d, .75, 1.1) * .30
def clarinet(n, d, v, rng): t = T(d + .09); f = hz(n); ph = 2 * np.pi * np.cumsum(f * (1 + .0025 * np.sin(2 * np.pi * 4.8 * t) * np.clip((t - .25) / .4, 0, 1))) / SR; return sum(np.sin(k * ph) * g for k, g in ((1, 1.), (3, .42), (5, .20), (7, .10), (2, .05), (9, .05))) * adsr(t, d, .030, .09, .6, .88) * .40
def brass(n, d, v, rng, a=.05):
    t = T(d + .16); f = hz(n); ph = 2 * np.pi * np.cumsum(f * (1 + .0030 * np.sin(2 * np.pi * 5 * t) * np.clip((t - .25) / .3, 0, 1) - .012 * np.exp(-t / .022))) / SR; op = np.minimum(1, t / (a * 1.7)) * (.70 + .30 * np.exp(-t / .35)); x = np.zeros(len(t))
    for det in (-.0022, .0022):
        for k in range(1, min(26, int(9000 / f) + 1)): x += np.sin(k * ph * (1 + det) + k * det * 90) / k ** .72 / (1 + (k * f / (420 + (1300 + 2300 * v) * op)) ** 2.6)
    return x / 2 * adsr(t, d, a, .16) * .36
def accordion(n, d, v, rng):
    t = T(d + .10); f = hz(n); x = np.zeros(len(t)); trem = 1 + .05 * np.sin(2 * np.pi * 5.5 * t)
    for det in (-.0035, 0, .0038):
        for k in range(1, min(22, int(8000 / f) + 1)): x += np.sin(2 * np.pi * f * k * (1 + det) * t + k * det * 400) / k ** .85 * (1.25 if k % 2 else .8) / (1 + (k * f / 2600) ** 2)
    return x / 3 * trem * adsr(t, d, .045, .10) * .30

# ---- drums
def kick(v, rng): t = T(.45); f = 48 + 105 * np.exp(-t / .028); return (np.sin(2 * np.pi * np.cumsum(f) / SR) * np.exp(-t / .13) + .25 * bp(rng.standard_normal(len(t)), 1500, 6000) * np.exp(-t / .003)) * .9
def taiko(v, rng, f0=72): t = T(1.1); f = f0 * (1 + .55 * np.exp(-t / .035)); x = np.sin(2 * np.pi * np.cumsum(f) / SR) * np.exp(-t / .26) + .42 * np.sin(2 * np.pi * np.cumsum(f * 1.59) / SR) * np.exp(-t / .13) + .22 * np.sin(2 * np.pi * np.cumsum(f * 2.14) / SR) * np.exp(-t / .08); return np.tanh((x + .55 * lp(rng.standard_normal(len(t)), 1900) * np.exp(-t / .018)) * (.8 + .7 * v)) * .8
def timpani(n, v, rng): t = T(1.8); f = hz(n); return (sum(np.sin(2 * np.pi * f * m * t) * g * np.exp(-t / q) for m, g, q in ((1, 1., .55), (1.5, .55, .38), (1.98, .30, .26), (2.44, .18, .18))) + .3 * lp(rng.standard_normal(len(t)), 900) * np.exp(-t / .02)) * .6
def snare(v, rng): t = T(.34); return (.55 * np.sin(2 * np.pi * 188 * t) * np.exp(-t / .055) + .9 * hp(rng.standard_normal(len(t)), 1600) * np.exp(-t / .075) * .5) * .8
def shaker(v, rng): t = T(.13); return bp(rng.standard_normal(len(t)), 5200, 12500) * np.minimum(1, t / .022) * np.exp(-np.maximum(0, t - .022) / .024) * .42
def hat(v, rng, d=.035): t = T(.22); return hp(rng.standard_normal(len(t)), 7600) * np.exp(-t / d) * .36
def cymbal(v, rng, d=1.4): t = T(d * 2.4); return (hp(rng.standard_normal(len(t)), 3600) * .5 + .12 * sum(np.sin(2 * np.pi * f * t + f) for f in (3127, 4217, 5381, 6733, 8171))) * np.exp(-t / d) * np.minimum(1, t / .004) * .40
def swell(d, rng): t = T(d); return hp(rng.standard_normal(len(t)), 3000) * (t / d) ** 2.6 * .30
def frame(v, rng, tone=True): t = T(.5); return (np.sin(2 * np.pi * np.cumsum(96 + 50 * np.exp(-t / .02)) / SR) * np.exp(-t / .10) * (1. if tone else .25) + bp(rng.standard_normal(len(t)), 900, 4200) * np.exp(-t / (.012 if tone else .02)) * (.35 if tone else .8)) * .7
def block(v, rng, f=880): t = T(.14); return (np.sin(2 * np.pi * f * t) + .5 * np.sin(2 * np.pi * f * 1.51 * t)) * np.exp(-t / .020) * np.minimum(1, t / .0007) * .5
def triangle(v, rng): t = T(1.8); return sum(np.sin(2 * np.pi * f * t) * g for f, g in ((3950, .5), (6120, .35), (8430, .25), (10950, .12))) * np.exp(-t / .5) * .22
def tamb(v, rng): t = T(.2); return (hp(rng.standard_normal(len(t)), 6000) * .6 + .2 * sum(np.sin(2 * np.pi * f * t + f) for f in (5230, 6870, 8120, 9410))) * np.exp(-t / .045) * .4

class Room:
    """One hall for all: early walls, then a tail that loses its brightness."""
    def __init__(s, length=2.2, dark=4200, pre=.018, seed=3):
        r = np.random.default_rng(seed); t = T(length); s.ir = []
        for c in (0, 1):
            x = r.standard_normal(len(t)) * np.exp(-t / (length * .19)); lo = lp(x, dark * .35); x = lp(x, dark) * np.exp(-t / (length * .12)) * .8 + lo * .9; x = hp(x, 140); y = np.zeros(len(t) + int(pre * SR)); y[int(pre * SR):] = x
            for k in range(7): i = int((.007 + .009 * k + r.uniform(0, .005)) * SR); y[i] += .75 * (.78 ** k) * (1 if r.random() > .4 else -1) * 9
            s.ir.append(y / np.sqrt((y ** 2).sum()))
    def __call__(s, x): return np.stack([fftconvolve(x[c], s.ir[c])[:x.shape[1] + int(2.4 * SR)] for c in (0, 1)])

class Song:
    """Two stems of two channels: what always plays, and what comes in when it grows exciting. Wraps round: the tail of the end lies under the beginning, so it loops without a seam."""
    def __init__(s, bpm, beats, seed=1, swing=0., room=None, human=.006): s.bpm = bpm; s.beat = 60 / bpm; s.beats = beats; s.n = int(round(beats * s.beat * SR)); pad_ = int(8 * SR); s.dry = np.zeros((2, 2, s.n + pad_)); s.wet = np.zeros((2, 2, s.n + pad_)); s.rng = np.random.default_rng(seed); s.swing = swing; s.room = room or Room(); s.human = human
    def put(s, x, at, g, pan=0., wet=.25, stem=0, width=0.):
        t = at
        if s.swing and abs(at * 2 % 2 - 1) < .01: t += s.swing
        i = int(max(0, t * s.beat + s.rng.normal(0, s.human) * (at > .01)) * SR); e = min(len(x), s.dry.shape[2] - i)
        if e <= 0: return
        a = (pan + 1) * np.pi / 4; l, r = np.cos(a) * 1.25 * g, np.sin(a) * 1.25 * g; s.dry[stem, 0, i:i + e] += x[:e] * l; s.dry[stem, 1, i:i + e] += x[:e] * r; s.wet[stem, 0, i:i + e] += x[:e] * l * wet; s.wet[stem, 1, i:i + e] += x[:e] * r * wet
    def play(s, ins, notes, at=0., g=.5, pan=0., wet=.25, stem=0, up=0, legato=1., shape=None, repeat=1, every=None, **k):
        """notes: 'c5:1 e5+g5:.5 -:1' – names, + for chords, : beats, a trailing ! for an accent, ? for a soft one."""
        ev = []; b = 0.
        for w in notes.split():
            if w == '|': continue
            p, d = (w.split(':') + ['1'])[:2]; acc = 1.
            if d.endswith('!'): acc = 1.25; d = d[:-1]
            elif d.endswith('?'): acc = .72; d = d[:-1]
            d = float(eval(d)) if '/' in d else float(d)
            if p != '-': ev.append((b, [midi(q) + up for q in p.split('+')], d, acc))
            b += d
        every = every or b
        for z in range(repeat):
            for bb, ns, d, acc in ev:
                t = at + z * every + bb
                if t >= s.beats: continue
                v = np.clip(.62 * acc * (shape(bb / max(b, 1e-6)) if shape else 1.) * s.rng.uniform(.93, 1.07), .05, 1.2)
                for q in ns: s.put(ins(q, d * s.beat * legato, min(1, v), s.rng, **k), t, g * v * 1.5, pan, wet, stem)
        return b
    def hit(s, drum, pattern, at=0., g=.5, pan=0., wet=.15, stem=0, step=.25, repeat=1, **k):
        """pattern: one sign for each step – x a stroke, X a hard one, o a soft one, . nothing."""
        for z in range(repeat):
            for i, c in enumerate(pattern.replace(' ', '')):
                if c == '.': continue
                v = {'x': .75, 'X': 1., 'o': .45}[c] * s.rng.uniform(.92, 1.06); t = at + (z * len(pattern.replace(' ', '')) + i) * step
                if t < s.beats: s.put(drum(v, s.rng, **k), t, g * v, pan, wet, stem)
    def done(s, loud=-17., bright=1.):
        """Hall, wrap-round, a gentle press, and the same loudness for all."""
        out = []
        for st in (0, 1):
            w = s.room(s.wet[st]); n = max(w.shape[1], s.dry.shape[2]); y = np.zeros((2, n)); y[:, :s.dry.shape[2]] += s.dry[st]; y[:, :w.shape[1]] += w * 1.5; z = y[:, :s.n].copy(); rest = y[:, s.n:]; k = min(rest.shape[1], s.n); z[:, :k] += rest[:, :k]; out.append(np.stack([hp(c, 32) for c in z]))
        x = out[0] + out[1]; m = np.abs(x).max(0); e = np.sqrt(np.maximum(1e-9, lfilter([1 - np.exp(-1 / (.09 * SR))], [1, -np.exp(-1 / (.09 * SR))], np.concatenate([m[-SR:], m]) ** 2)))[SR:]; ref = np.percentile(e, 82); gain = 1 / (1 + np.maximum(0, e / ref - .75) * .42)
        x = x * gain; w = np.stack([hp(c, 70) + .5 * hp(c, 2200) for c in x]); rms = 20 * np.log10(np.sqrt((w ** 2).mean()) + 1e-9); g = 10 ** ((loud - rms) / 20); y = np.concatenate([out[0], out[1]]) * gain * g; peak = np.abs(y[:2] + y[2:]).max(); lim = .93
        if peak > lim: q = np.abs(y[:2] + y[2:]).max(0); q = np.maximum.reduce([np.roll(q, i) for i in range(-60, 61, 12)]); k = np.minimum(1, lim / np.maximum(q, 1e-6)); k = np.minimum.reduce([np.roll(k, i) for i in range(-220, 221, 20)]); kern = np.hanning(441); kern /= kern.sum(); k = np.convolve(np.concatenate([k[-441:], k, k[:441]]), kern, 'same')[441:-441]; y = y * k
        return np.clip(y, -.99, .99)

#!/usr/bin/env python3
"""r106: every alarm ringtone and notification tone, composed and arranged here, synthesised by
tools/synth_tones.c (physical and FM models: no recordings, no samples, no borrowed melodies).

  alarms        res/raw/thinn_alarm_<theme>[_clear|_rain|_snow].ogg  44.1 kHz stereo Ogg Vorbis
                seamless loops: three cycles are rendered and the middle one is kept, so reverb
                tails and the bus compressor carry across the loop point exactly as in the music.
  rings         res/raw/thinn_ring_<style>_<n>.ogg                    same format
  notification  res/raw/thinn_tone_*.flac, thinn_notify_*.flac        48 kHz stereo FLAC (lossless)

Deterministic: the same script always writes the same audio.
Usage: python3 tools/make_tones.py [name ...]
"""
from pathlib import Path
import hashlib, json, random, subprocess, sys, tempfile
import numpy as np

ROOT = Path(__file__).resolve().parents[1]
RAW = ROOT / 'app/src/main/res/raw'
LIB = ROOT / 'tools/audio_sources/R22_SOFT_SOUND_LIBRARY.json'

# ---------------------------------------------------------------- music theory
SCALES = {'major': [0, 2, 4, 5, 7, 9, 11], 'minor': [0, 2, 3, 5, 7, 8, 10]}
QUAL = {'M': [0, 4, 7], 'm': [0, 3, 7], 'M7': [0, 4, 7, 11], 'm7': [0, 3, 7, 10], '7': [0, 4, 7, 10],
        'M9': [0, 4, 7, 11, 14], 'm9': [0, 3, 7, 10, 14], 'add9': [0, 4, 7, 14], 'sus2': [0, 2, 7],
        'sus4': [0, 5, 7], '6': [0, 4, 7, 9], '13': [0, 4, 10, 14, 21], 'm11': [0, 3, 7, 10, 17]}


def degree(key, scale, tok):
    """'5' fifth, "5'" octave up, '5,' octave down, 'b7' flat seventh, '#4' sharp fourth."""
    acc = 0
    while tok and tok[0] in 'b#':
        acc += -1 if tok[0] == 'b' else 1; tok = tok[1:]
    octv = tok.count("'") - tok.count(',')
    d = int(tok.strip("',")) - 1
    sc = SCALES[scale]
    return key + sc[d % 7] + 12 * (d // 7) + 12 * octv + acc


def chord(key, scale, tok):
    """'1' diatonic triad, '6m7', '4M7', '5sus4', 'b7M' ... returns pitch classes (from root, ascending)."""
    acc = 0
    while tok and tok[0] in 'b#':
        acc += -1 if tok[0] == 'b' else 1; tok = tok[1:]
    d = int(tok[0]) - 1; q = tok[1:]
    root = key + SCALES[scale][d] + acc
    if q:
        return root, QUAL[q]
    sc = SCALES[scale]
    third = (sc[(d + 2) % 7] - sc[d]) % 12; fifth = (sc[(d + 4) % 7] - sc[d]) % 12
    return root, [0, third, fifth]


def melody(key, scale, text):
    """'5:1 1\\':.5 r:1 | ...' -> [(beat, midi or None, dur)]."""
    out, t = [], 0.0
    for tok in text.replace('|', ' ').split():
        n, d = tok.split(':'); d = float(d)
        out.append((t, None if n == 'r' else degree(key, scale, n), d)); t += d
    return out, t


def voicing(root, ivs, prev, lo=55, hi=76):
    """Close voicing in [lo, hi] nearest the previous chord (smooth voice leading); rootless for 5-note chords."""
    pcs = sorted({(root + i) % 12 for i in ivs})
    if len(pcs) > 4:
        pcs.remove(root % 12)
    best, score = None, 1e9
    for start in range(lo, lo + 12):
        cand = sorted(start + ((pc - start) % 12) for pc in pcs)
        if cand[-1] > hi:
            continue
        s = sum(abs(a - b) for a, b in zip(cand, prev)) if prev and len(prev) == len(cand) else abs(np.mean(cand) - (lo + hi) / 2)
        if s < score:
            best, score = cand, s
    return best or sorted(lo + ((pc - lo) % 12) for pc in pcs)


# ---------------------------------------------------------------- arrangement
class Score:
    def __init__(self, rate):
        self.rate = rate; self.notes = []; self.head = []

    def n(self, inst, t, midi, dur, vel, pan=0.0, rev=.2, dly=0.0):
        if midi is None:
            return
        self.notes.append((inst, t, midi, dur, max(.02, min(1.0, vel)), pan, rev, dly))

    def text(self, loop=None, cycles=1):
        """One cycle of notes; for a loop it is repeated note-for-note (same timing, same noise seed)."""
        lines = []
        for c in range(cycles):
            for seed, (inst, t, m, d, v, p, r, y) in enumerate(self.notes):
                t = (round(t * self.rate) + c * round((loop or 0) * self.rate)) / self.rate   # sample-exact
                if t >= 0:
                    lines.append(f'n {inst} {t:.5f} {m:.3f} {d:.4f} {v:.3f} {p:.3f} {r:.3f} {y:.3f} {seed}')
        return '\n'.join(self.head + lines) + '\n'


DRUMS = {  # beat, kind, velocity  (4/4 bar unless noted)
    'pop': [(0, 'kick', .9), (1, 'snare', .7), (2, 'kick', .75), (2.5, 'kick', .45), (3, 'snare', .75)] +
           [(i / 2, 'hat', .55 if i % 2 else .35) for i in range(8)],
    'four': [(i, 'kick', .85) for i in range(4)] + [(1, 'clap', .6), (3, 'clap', .65)] +
            [(i + .5, 'ohat', .5) for i in range(4)] + [(i / 4, 'shaker', .3 + .15 * (i % 2)) for i in range(16)],
    'soft': [(0, 'kick', .55), (2, 'kick', .4), (1, 'brush', .8), (3, 'brush', .85)] + [(i / 2, 'shaker', .45 if i % 2 else .3) for i in range(8)],
    'tropical': [(i, 'kick', .65) for i in range(4)] + [(x, 'rim', .55) for x in (0, .75, 1.5, 2.5, 3)] +
                [(i / 4, 'shaker', .25 + .2 * (i % 2)) for i in range(16)],
    'neosoul': [(0, 'kick', .8), (1.75, 'kick', .5), (2.5, 'kick', .6), (1.04, 'snare', .6), (3.04, 'snare', .65)] +
               [(i / 2, 'hat', .45 if i % 2 else .3) for i in range(8)],
    'brush': [(0, 'kick', .35), (2, 'kick', .3)] + [(i, 'brush', .55 + .25 * (i % 2)) for i in range(4)] + [(1, 'rim', .25), (3, 'rim', .3)],
    'light': [(0, 'kick', .6), (2, 'kick', .5), (1, 'snap', .55), (3, 'snap', .6)] + [(i / 2, 'shaker', .4 if i % 2 else .25) for i in range(8)],
    'shaker': [(i / 2, 'shaker', .4 if i % 2 else .22) for i in range(8)],
    'waltz': [(0, 'kick', .4), (1, 'shaker', .35), (2, 'shaker', .3)],
}
SEND = {'kick': .02, 'snare': .14, 'clap': .15, 'rim': .12, 'snap': .16, 'brush': .1, 'hat': .05, 'ohat': .08, 'shaker': .06}
DRUM_PAN = {'hat': .35, 'ohat': .3, 'shaker': -.3, 'rim': .2, 'snap': -.1, 'brush': .1}


def arrange(spec, variant, cycles=3):
    """Returns (score text, loop seconds)."""
    rnd = random.Random(f"{spec['id']}/{variant}")
    key, scale, bpm, meter = spec['key'], spec.get('scale', 'major'), spec['bpm'], spec.get('meter', 4)
    spb = 60.0 / bpm
    bars = spec['chords'].split('|')
    mel, beats = melody(key, scale, spec['melody'])
    assert abs(beats - len(bars) * meter) < 1e-6, (spec['id'], beats, len(bars) * meter)
    loop = round(len(bars) * meter * spb * 44100) / 44100   # a whole number of samples
    s = Score(44100)
    rt, damp = spec.get('rt', 1.8), spec.get('damp', .35)
    eq_hi = spec.get('air', 2.5)   # presence and air: phone speakers need the 4 kHz region
    drums = spec.get('drums')
    lead, lead_oct = spec['lead'], spec.get('lead_oct', 0)
    lead_vel = spec.get('lead_vel', .78)
    swing = spec.get('swing', 0.0)
    extras = list(spec.get('extras', []))
    comp = spec.get('comp')
    bass_pat = spec.get('bass')
    if variant == 'clear':
        extras.append('sparkle'); eq_hi += 1.5; rt -= .2
        if drums in (None, 'waltz'):
            drums = 'shaker' if meter == 4 else drums
    elif variant == 'rain':
        drums = {'pop': 'soft', 'four': 'light', 'tropical': 'soft', 'neosoul': 'brush', 'light': 'brush'}.get(drums, drums)
        extras += ['drops', 'warmpad']; rt += .6; eq_hi -= 1.2; lead_vel *= .9
    elif variant == 'snow':
        drums = 'shaker' if drums and meter == 4 else (None if meter == 4 else drums)
        extras += ['flurry', 'bells', 'air']; rt += 1.0; eq_hi += .5

    def T(beat, cyc):
        b = beat
        frac = b % 1.0
        if swing and abs(frac - .5) < 1e-6:
            b += swing / 6.0
        return (cyc * len(bars) * meter + b) * spb + rnd.gauss(0, .004)

    def hv(v):
        return v * (1 + rnd.uniform(-.06, .06))

    # chords per bar, each split evenly
    chords = []
    for bi, bar in enumerate(bars):
        toks = bar.split()
        for k, tok in enumerate(toks):
            span = meter / len(toks)
            chords.append((bi * meter + k * span, span, *chord(key, scale, tok)))

    for cyc in (0,):
        prev = None
        # ---- melody
        for b, m, d in mel:
            if m is None:
                continue
            mm = m + 12 * lead_oct
            s.n(lead, T(b, cyc), mm, d * spb * .92, hv(lead_vel), spec.get('lead_pan', 0), spec.get('lead_rev', .26), spec.get('lead_dly', 0))
            if spec.get('double'):
                inst, octs, v = spec['double']
                s.n(inst, T(b, cyc) + .006, mm + 12 * octs, d * spb * .9, hv(v), .25, .3)
            if 'sparkle' in extras and d >= .5:
                s.n('glock', T(b, cyc) + .004, mm + 12, d * spb, hv(.32), .35, .34)
        # ---- harmony
        for start, span, root, ivs in chords:
            v = voicing(root, ivs, prev, *spec.get('range', (55, 76))); prev = v
            dur = span * spb
            r = root
            while r > 50: r -= 12
            while r < 38: r += 12
            fifth = r + 7
            if comp:
                inst, pat, vel = comp
                if pat == 'block':
                    for k, m in enumerate(v):
                        s.n(inst, T(start, cyc) + k * .002, m, dur * .98, hv(vel), (k / max(1, len(v) - 1) - .5) * .6, .34)
                elif pat == 'offbeat':
                    for x in np.arange(.5, span, 1.0):
                        for k, m in enumerate(v):
                            s.n(inst, T(start + x, cyc) + k * .003, m, .42 * spb, hv(vel), (k - 1.5) * .15, .22)
                elif pat == 'push':
                    for x, l in ((0, 1.5), (1.5, 1.0), (2.5, 1.5)):
                        if x < span:
                            for k, m in enumerate(v):
                                s.n(inst, T(start + x, cyc) + k * .004, m, min(l, span - x) * spb * .9, hv(vel * (1 if x == 0 else .8)), (k - 1.5) * .15, .25)
                elif pat in ('arp8', 'arp16', 'arp8up'):
                    step = .5 if pat != 'arp16' else .25
                    seq = v + [v[0] + 12] + (v[1:][::-1] if pat != 'arp8up' else [])
                    for i, x in enumerate(np.arange(0, span - 1e-6, step)):
                        m = seq[i % len(seq)]
                        s.n(inst, T(start + x, cyc), m, step * spb * 1.6, hv(vel * (1 if i % 2 == 0 else .82)), ((i % 4) - 1.5) * .25, .3)
                elif pat == 'broken':
                    seq = [r + 12, fifth + 12, r + 24, v[1] if len(v) > 1 else v[0]]
                    for i, x in enumerate(np.arange(0, span - 1e-6, .5)):
                        s.n(inst, T(start + x, cyc), seq[i % 4], .9 * spb, hv(vel * (1 if i % 4 == 0 else .75)), -.15 + (i % 4) * .1, .26)
                elif pat == 'strum':
                    for x, up in ((0, False), (1.5, True), (2, False), (2.5, True), (3.5, True)):
                        if x >= span:
                            continue
                        order = v[::-1] if up else [r + 12] + v
                        for k, m in enumerate(order):
                            s.n(inst, T(start + x, cyc) + k * .014, m, (span - x) * spb, hv(vel * (.7 if up else 1)), (k - 2) * .12, .2)
                elif pat == 'travis':
                    for i, x in enumerate(np.arange(0, span - 1e-6, .5)):
                        if i % 2 == 0:
                            s.n(inst, T(start + x, cyc), r + 12 if i % 4 == 0 else fifth, spb * 1.1, hv(vel * .9), -.2, .18)
                        else:
                            s.n(inst, T(start + x, cyc), v[(i // 2) % len(v)] + 12 if v[0] < 60 else v[(i // 2) % len(v)], spb * .9, hv(vel * .7), .2, .22)
                elif pat == 'waltz':
                    s.n(inst, T(start, cyc), r + 12, spb * 1.2, hv(vel), -.1, .2)
                    for x in (1, 2):
                        if x < span:
                            for k, m in enumerate(v):
                                s.n(inst, T(start + x, cyc) + k * .004, m, spb * .7, hv(vel * .65), (k - 1) * .2, .25)
                elif pat == 'waltzarp':
                    seq = [r + 12, fifth + 12, v[1] + 12 if v[1] < 64 else v[1], fifth + 12 + 12, v[-1] + 12 if v[-1] < 70 else v[-1], fifth + 12]
                    for i, x in enumerate(np.arange(0, span - 1e-6, .5)):
                        s.n(inst, T(start + x, cyc), seq[i % 6], spb * 1.5, hv(vel * (1 if i == 0 else .72)), -.3 + .12 * (i % 6), .3)
                elif pat == 'comp2':
                    for x in (0, 1.5):
                        if x < span:
                            for k, m in enumerate(v):
                                s.n(inst, T(start + x, cyc) + k * .003, m, .9 * spb, hv(vel), (k - 1.5) * .15, .24)
                elif pat == 'interlock':
                    seq = [v[0] + 12, v[-1], v[1] + 12 if len(v) > 1 else v[0] + 12, v[0]]
                    for i, x in enumerate(np.arange(.25, span, .5)):
                        s.n(inst, T(start + x, cyc), seq[i % 4], spb * .8, hv(vel * (.9 if i % 2 else .7)), .35 if i % 2 else -.35, .3)
            # ---- bass
            if bass_pat:
                inst, pat, vel = bass_pat
                vel *= .78
                if pat == 'whole':
                    s.n(inst, T(start, cyc), r, dur * .95, hv(vel), 0, .04)
                elif pat == 'half':
                    for x in np.arange(0, span - 1e-6, 2):
                        s.n(inst, T(start + x, cyc), r, min(2, span - x) * spb * .9, hv(vel), 0, .04)
                elif pat == 'pop8':
                    for i, x in enumerate(np.arange(0, span - 1e-6, .5)):
                        s.n(inst, T(start + x, cyc), r + (12 if i % 2 else 0), .42 * spb, hv(vel * (1 if i % 2 == 0 else .7)), 0, .03)
                elif pat == 'synco':
                    for x, m, l in ((0, r, 1.3), (1.5, r, .4), (2.5, fifth - 12 if fifth - 12 >= 33 else fifth, .9), (3.5, r + 12, .4)):
                        if x < span:
                            s.n(inst, T(start + x, cyc), m, l * spb, hv(vel), 0, .03)
                elif pat == 'walk':
                    nxt = chords[(chords.index((start, span, root, ivs)) + 1) % len(chords)][2]
                    while nxt > 50: nxt -= 12
                    while nxt < 38: nxt += 12
                    seq = [r, r + ivs[1] if len(ivs) > 1 else r + 4, fifth, nxt + (1 if nxt < r else -1)]
                    for i, x in enumerate(np.arange(0, span - 1e-6, 1)):
                        s.n(inst, T(start + x, cyc), seq[i % 4], spb * .85, hv(vel * (1 if i == 0 else .82)), 0, .05)
                elif pat == 'tropical':
                    for x, m in ((0, r), (1.5, r), (2, fifth), (3.5, r + 12)):
                        if x < span:
                            s.n(inst, T(start + x, cyc), m, .45 * spb, hv(vel), 0, .03)
                elif pat == 'waltz':
                    s.n(inst, T(start, cyc), r, span * spb * .9, hv(vel), 0, .05)
            # ---- extras that follow the harmony
            if 'pad' in extras or 'warmpad' in extras:
                inst = 'warmpad' if 'warmpad' in extras else 'pad'
                for k, m in enumerate(v):
                    s.n(inst, T(start, cyc), m, dur, hv(spec.get('pad_vel', .55)), (k - 1.5) * .3, .45)
            if 'strings' in extras:
                for k, m in enumerate(v[:3]):
                    s.n('strings', T(start, cyc), m + 12, dur, hv(.45), (k - 1) * .4, .45)
            if 'flurry' in extras:
                seq = [m + 24 for m in v] + [v[0] + 36]
                for i, x in enumerate(np.arange(0, span - 1e-6, .5)):
                    s.n('musicbox', T(start + x, cyc), seq[i % len(seq)], spb, hv(.28), ((i % 4) - 1.5) * .3, .42)
            if 'bells' in extras and start % (4 * meter) == 0:
                s.n('bell', T(start, cyc), v[-1] + 12, 2.2, hv(.4), .25, .5)
            if 'air' in extras and start % (4 * meter) == 0:
                s.n('air', T(start, cyc), 84, 4 * meter * spb * .9, .35, 0, .3)
            if 'drops' in extras:
                penta = [0, 2, 4, 7, 9]
                for _ in range(int(span * rnd.choice((.5, .75, 1.0)))):
                    x = rnd.choice(np.arange(0, span, .25))
                    m = key + 24 + penta[rnd.randrange(5)] + 12 * rnd.randrange(2)
                    s.n('drop', T(start + x, cyc), m, .2, hv(.22), rnd.uniform(-.7, .7), .5)
        # ---- drums
        if drums:
            pat = DRUMS[drums]
            for bi in range(len(bars)):
                for b, k, v in pat:
                    if b >= meter:
                        continue
                    if drums == 'pop' and k == 'kick' and b == 2.5 and bi % 2 == 0:
                        continue
                    s.n(k, T(bi * meter + b, cyc), 60, .2, hv(v * spec.get('drum_vel', .8)), DRUM_PAN.get(k, 0), SEND.get(k, .1))
            if spec.get('fill', True) and drums not in ('shaker', 'waltz'):
                fb = (len(bars) - 1) * meter
                for x in (meter - 1, meter - .5):
                    s.n('snare' if drums in ('pop', 'neosoul') else 'rim', T(fb + x, cyc), 60, .2, hv(.45), .1, .15)

    s.head = ['rate 44100', f'length {loop * cycles + 4:.4f}', f'window {loop:.6f} {2 * loop:.6f}',
              f'reverb {rt:.2f} {damp:.2f} {spec.get("pre", 22)} {spec.get("size", 1.0)}',
              f'eq {spec.get("warm", -3)} {eq_hi:.2f}', 'hpf 70', 'master rms -17 -1.0']
    if spec.get('delay'):
        s.head.append('delay %.4f %.2f %d' % (spec['delay'][0] * spb, spec['delay'][1], spec['delay'][2]))
    return s.text(loop, cycles), loop


# ---------------------------------------------------------------- the pieces
# key: MIDI tonic. Melodies in scale degrees: ' octave up, , octave down, b/# accidentals; ':' beats.
THEMES = {
    # ---- 天氣流行 (weather-adaptive pop suite)
    'citypop': dict(bpm=104, key=65, chords='4M7|3m7 6m7|2m7|5sus4 5|4M7|3m7 6m7|2m7 5|1M9',
        melody="r:.5 5:.5 6:.5 1':1 7:.5 6:.5 5:.5 | 3':1.5 2':.5 1':1 6:1 | r:.5 4:.5 5:.5 6:.5 1':1 6:1 | 5:3 r:1 |"
               " r:.5 5:.5 6:.5 1':1 7:.5 1':.5 2':.5 | 3':1 5':1 3':1 2':1 | 1':1 6:.5 1':1 2':1.5 | 1':3 r:1",
        lead='ep', lead_oct=0, lead_vel=.85, comp=('ep', 'offbeat', .42), bass=('bass', 'pop8', .7), drums='pop',
        double=('vibes', 1, .3), extras=['pad'], pad_vel=.35, swing=.4),
    'tropical': dict(bpm=110, key=67, chords='1|5|6m|4|1|5|4|1',
        melody="3:.75 3:.75 5:.5 6:1 5:1 | 2:.75 2:.75 5,:.5 7,:1 2:1 | 1:.75 1:.75 3:.5 5:1 3:1 | 4:.75 3:.75 2:.5 1:2 |"
               " 3:.75 3:.75 5:.5 1':1 7:1 | 6:.75 5:.75 2:.5 5:2 | 6:.75 6:.75 1':.5 3':1 2':1 | 1':3 r:1",
        lead='marimba', lead_oct=1, lead_vel=.85, comp=('steel', 'offbeat', .38), bass=('bass', 'tropical', .7), drums='tropical',
        extras=['pad'], pad_vel=.3, delay=(.75, .25, 3200), lead_dly=.12),
    'indiepop': dict(bpm=116, key=62, chords='1|5|6m|4|1|5|4|4',
        melody="1':1 7:.5 1':.5 3':1 1':1 | 7:1 5:.5 7:.5 2':2 | 1':1 3':.5 1':.5 6:1 5:1 | 4:1 6:1 5:2 |"
               " 3':1 2':.5 1':.5 5':1 3':1 | 2':1.5 1':.5 7:2 | 6:1 1':1 4':1 3':1 | 2':2 1':2",
        lead='glock', lead_oct=0, lead_vel=.8, comp=('nylon', 'strum', .5), bass=('bass', 'pop8', .62), drums='pop',
        double=('celesta', 0, .35), extras=[]),
    'rnb': dict(bpm=86, key=63, chords='2m9|5 7|1M9|6m7|4M9|3m7|2m9|5sus4',
        melody="r:1 3':.5 2':.5 1':1 6:1 | 7:1.5 6:.5 5:2 | r:.5 5:.5 7:.5 2':.5 3':1 2':1 | 1':2 6:1 r:1 |"
               " r:1 6:.5 1':.5 3':1 2':1 | 2':1.5 1':.5 7:1 5:1 | r:.5 4:.5 6:.5 1':.5 3':1.5 2':.5 | 2':2 1':1 r:1",
        lead='vibes', lead_oct=0, lead_vel=.8, comp=('ep', 'comp2', .5), bass=('bass', 'synco', .75), drums='neosoul',
        extras=['pad'], pad_vel=.3, swing=.9, rt=2.0),
    'futurepop': dict(bpm=120, key=57, chords='4M7|5|3m7|6m|4M7|5|1|1',
        melody="3':.5 3':.5 2':.5 3':.5 5':1 3':1 | 2':.5 2':.5 1':.5 2':.5 5:2 | 3':.5 3':.5 5':.5 6':.5 5':1 3':1 | 1':1 2':1 3':2 |"
               " 3':.5 3':.5 2':.5 3':.5 5':1 6':1 | 5':1 3':.5 2':.5 2':2 | 1':.5 2':.5 3':1 5':1 3':1 | 1':3 r:1",
        lead='pluck', lead_oct=1, lead_vel=.8, comp=('pluck', 'arp16', .3), bass=('bass', 'pop8', .7), drums='four',
        double=('glass', 1, .32), extras=['pad'], pad_vel=.45, delay=(.75, .3, 4000), lead_dly=.15),
    'daybreak': dict(bpm=92, key=60, chords='1|5|6m|3m|4|1|2m7|5sus4 5',
        melody="5:1 3':1 2':1 1':1 | 7:1.5 1':.5 2':2 | 3':1 1':1 6:1 1':1 | 7:2 5:2 |"
               " 6:1 1':1 4':1 3':1 | 3':1.5 2':.5 1':2 | 2':1 4':1 3':1 1':1 | 2':2 r:2",
        lead='piano', lead_oct=1, lead_vel=.8, comp=('piano', 'broken', .45), bass=('bass', 'half', .5), drums='soft',
        extras=['strings'], rt=2.0),
    'guitar': dict(bpm=94, key=55, chords='1|1|4|1|6m|4|2m 5|1',
        melody="3:1 5:1 1':1.5 7:.5 | 6:1 5:1 3:2 | 4:1 6:1 1':1.5 6:.5 | 5:3 r:1 |"
               " 3:1 6:1 1':1 3':1 | 2':1 1':1 6:2 | 4:1 6:1 5:1 7:1 | 1':3 r:1",
        lead='nylon', lead_oct=1, lead_vel=.9, comp=('nylon', 'travis', .55), drums='shaker', drum_vel=.6, extras=[], rt=1.6),
    'flute': dict(bpm=88, key=62, meter=3, chords='1|6m|4|5|1|6m|2m 5|1',
        melody="1':1.5 2':.5 3':1 | 5':1 3':1 2':1 | 1':1.5 6:.5 5:1 | 6:2 r:1 | 3:1.5 5:.5 6:1 | 1':1 2':1 3':1 | 2':1.5 1':.5 6:1 | 1':2 r:1",
        lead='flute', lead_oct=0, lead_vel=.85, comp=('harp', 'waltzarp', .5), bass=('bass', 'waltz', .4), drums='waltz',
        extras=['warmpad'], pad_vel=.4, rt=2.2),
    'rhodes': dict(bpm=76, key=53, chords='2m9|5 7|1M9|1M9|4M9|3m7|2m9|5 7',
        melody="r:1 3':.5 2':.5 1':1 6:1 | 7:2 5:1 r:1 | r:.5 5:.5 7:.5 2':.5 3':2 | 2':1 1':1 7:2 |"
               " r:1 6:.5 1':.5 3':1 2':1 | 1':1.5 7:.5 5:2 | r:.5 4:.5 6:.5 1':.5 3':1.5 2':.5 | 1':2 r:2",
        lead='vibes', lead_oct=1, lead_vel=.78, comp=('ep', 'comp2', .5), bass=('bass', 'walk', .65), drums='brush',
        swing=1.0, rt=2.1),
    'kalimba': dict(bpm=102, key=57, meter=3, chords='1|1|4|4|6m|5|4|1',
        melody="1:.5 3:.5 5:.5 1':.5 5:.5 3:.5 | 2':.5 1':.5 5:.5 3':1 5:.5 | 4:.5 6:.5 1':.5 4':.5 1':.5 6:.5 | 3':1 2':.5 1':1.5 |"
               " 6:.5 1':.5 3':.5 6':.5 3':.5 1':.5 | 7:.5 2':.5 5':.5 2':1 7:.5 | 6:.5 4:.5 1':.5 6:.5 3':1 | 1':1.5 r:1.5",
        lead='kalimba', lead_oct=1, lead_vel=.85, comp=('kalimba', 'interlock', .45), bass=('bass', 'waltz', .35), drums='waltz',
        extras=['warmpad'], pad_vel=.3),
    'strings': dict(bpm=82, key=58, meter=3, chords='1|3m|4|1|6m|2m|4 5|1',
        melody="5:2 1':1 | 7:1.5 6:.5 5:1 | 6:2 1':1 | 5:3 | 3':2 2':1 | 1':1.5 7:.5 6:1 | 6:1 1':1 2':1 | 1':3",
        lead='strings', lead_oct=1, lead_vel=.95, comp=('harp', 'waltzarp', .5), bass=('bass', 'waltz', .45), drums=None,
        double=('flute', 0, .4), extras=['warmpad'], pad_vel=.35, rt=2.4),
    'musicbox': dict(bpm=108, key=65, chords='1|4|1|5|6m|4|2m 5|1',
        melody="1':.5 3':.5 5':1 3':.5 1':.5 5:1 | 6:.5 1':.5 4':1 3':.5 2':.5 1':1 | 3':.5 5':.5 1'':1 7':.5 5':.5 3':1 | 2':1 7:1 5:2 |"
               " 6:.5 1':.5 3':1 2':.5 1':.5 6:1 | 4':1 3':.5 2':.5 1':2 | 2':1 4':1 5':1 7:1 | 1':3 r:1",
        lead='musicbox', lead_oct=1, lead_vel=.8, comp=('celesta', 'arp8up', .35), bass=('harp', 'half', .5), drums=None,
        extras=['warmpad'], pad_vel=.3, rt=2.0),
    'synth': dict(bpm=84, key=62, chords='1M7|2M|1M7|2M|6m7|5|4M7|5sus4',
        melody="3:1.5 5:.5 7:2 | 6:1.5 #4:.5 2':2 | 3':1 2':1 7:1 5:1 | 6:3 r:1 |"
               " 1':1.5 7:.5 6:1 3:1 | 2:1 5:1 7:2 | 1':1 6:1 3:1 5:1 | 2':2 1':2",
        lead='glass', lead_oct=1, lead_vel=.75, comp=('pluck', 'arp16', .28), bass=('bass', 'whole', .5), drums=None,
        extras=['pad', 'air'], pad_vel=.6, delay=(.75, .35, 3600), lead_dly=.2, rt=2.6),
    'groove': dict(bpm=118, key=60, chords='1|b7M|4|1|1|b7M|4|5',
        melody="1':.5 r:.25 1':.25 3':.5 5':.5 r:.5 3':.5 1':1 | b7:.5 r:.5 b7:.5 2':.5 4':1 2':1 | 6:.5 r:.5 1':.5 4':.5 3':1 1':1 | 5:2 r:2 |"
               " 1':.5 r:.25 1':.25 3':.5 5':.5 r:.5 6':.5 5':1 | 4':.5 r:.5 2':.5 b7:.5 1':1 2':1 | 4':1 3':.5 1':.5 6:1 1':1 | 2':1 7:1 5:2",
        lead='harp', lead_oct=0, lead_vel=.9, comp=('marimba', 'offbeat', .4), bass=('bass', 'pop8', .72), drums='light',
        extras=[]),
    # ---- the six original weather-adaptive tones
    'dawn': dict(bpm=84, key=62, chords='1|5|6m|4|1|4|2m7|5sus4',
        melody="3:1 5:1 1':1.5 7:.5 | 7:1 2':1 5:2 | 6:1 1':1 3':1.5 2':.5 | 1':2 6:2 |"
               " 5:1 3':1 2':1 1':1 | 1':1 6:1 4:2 | 6:1 1':1 4':1 3':1 | 2':2 r:2",
        lead='piano', lead_oct=1, lead_vel=.8, comp=('piano', 'broken', .42), bass=('bass', 'whole', .45), drums=None,
        extras=['strings'], rt=2.2),
    'rain': dict(bpm=96, key=63, chords='6m|4|1|5|6m|4|1|5',
        melody="3':1 1':.5 3':.5 6':1 5':1 | 4':1 3':.5 1':.5 6:2 | 5:1 1':.5 3':.5 5':1 3':1 | 2':1.5 1':.5 7:2 |"
               " 3':1 1':.5 3':.5 6':1 1'':1 | 6':1 4':.5 3':.5 1':2 | 5:1 7:.5 1':.5 3':1 2':1 | 2':2 r:2",
        lead='piano', lead_oct=0, lead_vel=.8, comp=('ep', 'offbeat', .36), bass=('bass', 'half', .55), drums='light',
        extras=['pad'], pad_vel=.35),
    'wood': dict(bpm=104, key=55, chords='1|2m|4|1|6m|2m|4|5',
        melody="5:.5 1':.5 3':.5 1':.5 5:1 3:1 | 4:.5 6:.5 2':.5 6:.5 4:1 6:1 | 6:.5 1':.5 4':.5 1':.5 3':1 1':1 | 5:3 r:1 |"
               " 3':.5 1':.5 6:.5 1':.5 3':1 5':1 | 4':.5 2':.5 6:.5 2':.5 1':1 6:1 | 1':.5 6:.5 4:.5 6:.5 1':1 3':1 | 2':2 7:1 5:1",
        lead='marimba', lead_oct=1, lead_vel=.85, comp=('nylon', 'offbeat', .4), bass=('bass', 'half', .55), drums='soft',
        extras=[]),
    'water': dict(bpm=90, key=64, chords='1M7|4M7|1M7|4M7|6m7|2m7|4M7|5sus4',
        melody="5:1 7:1 3':2 | 4':1 3':.5 1':.5 6:2 | 5:.5 7:.5 2':.5 3':.5 5':1 3':1 | 3':1 1':1 6:2 |"
               " 1':1 3':1 5':1.5 3':.5 | 4':1 2':1 6:2 | 3':1 1':1 6:1 4:1 | 2':2 r:2",
        lead='harp', lead_oct=1, lead_vel=.9, comp=('harp', 'arp8', .38), bass=('bass', 'whole', .4), drums=None,
        extras=['pad'], pad_vel=.4, rt=2.4, delay=(.5, .25, 3000), lead_dly=.1),
    'fire': dict(bpm=112, key=62, chords='1|5|2m|4|1|5|4|4 5',
        melody="1':.5 1':.5 2':.5 3':1 2':.5 1':1 | 7:.5 7:.5 1':.5 2':1 5:1.5 | 6:.5 6:.5 1':.5 2':1 4':1.5 | 3':2 r:2 |"
               " 5':.5 5':.5 3':.5 5':1 6':.5 5':1 | 4':.5 3':.5 2':.5 3':1 7:1.5 | 1':.5 6:.5 1':.5 4':1 3':.5 1':1 | 2':2 1':2",
        lead='steel', lead_oct=0, lead_vel=.8, comp=('nylon', 'strum', .45), bass=('bass', 'pop8', .62), drums='soft',
        double=('marimba', 0, .35), extras=[]),
    'metal': dict(bpm=100, key=60, chords='1M7|6m7|2m7|5|1M7|6m7|4M7|5sus4',
        melody="3':.5 5':.5 7':1 5':1 r:1 | 1':.5 3':.5 6':1 5':1 r:1 | 4':.5 6':.5 1'':1 6':1 r:1 | 7':1 5':1 2':2 |"
               " 3':.5 5':.5 7':1 1'':1 7':1 | 6':1.5 5':.5 3':2 | 4':.5 6':.5 1'':1 5':1 6':1 | 5':2 r:2",
        lead='glock', lead_oct=-1, lead_vel=.8, comp=('vibes', 'push', .42), bass=('bass', 'whole', .45), drums='shaker',
        extras=['pad'], pad_vel=.35, delay=(1.0, .3, 3500), lead_dly=.22, rt=2.2),
}

RINGS = {
    'ring_bright_1': dict(bpm=96, key=64, chords='1|6m|4|5|1|6m|4|5sus4',
        melody="1':.5 5:.5 3':.5 5:.5 5':.5 3':.5 1':.5 5:.5 | 1':.5 6:.5 3':.5 6:.5 6':.5 3':.5 1':.5 6:.5 |"
               " 1':.5 6:.5 4':.5 6:.5 6':.5 4':.5 1':.5 6:.5 | 2':.5 7:.5 5':.5 7:.5 7':.5 5':.5 2':.5 7:.5 |"
               " 1':.5 5:.5 3':.5 5:.5 5':.5 3':.5 1':.5 5:.5 | 1':.5 6:.5 3':.5 6:.5 6':.5 3':.5 1':.5 6:.5 |"
               " 1':.5 6:.5 4':.5 6:.5 6':.5 4':.5 1':.5 6:.5 | 2':.5 5:.5 4':.5 5:.5 5':2",
        lead='celesta', lead_oct=0, lead_vel=.8, double=('glock', 0, .22), extras=['pad'], pad_vel=.35, bass=('bass', 'whole', .35)),
    'ring_bright_2': dict(bpm=100, key=65, chords='1M7|3m7|4M7|5|1M7|3m7|4M7|5',
        melody="5:1 1':.5 3':.5 5':1.5 3':.5 | 2':1 3':.5 5':.5 7:2 | 6:1 1':.5 3':.5 6':1.5 5':.5 | 4':1 3':1 2':2 |"
               " 5:1 1':.5 3':.5 5':1.5 6':.5 | 5':1 3':.5 2':.5 7:2 | 6:1 1':.5 4':.5 6':1 5':1 | 5':2 r:2",
        lead='vibes', lead_oct=0, lead_vel=.85, comp=('harp', 'arp8up', .3), bass=('bass', 'half', .45), drums='shaker', drum_vel=.6),
    'ring_bright_3': dict(bpm=92, key=57, chords='1|4|6m|5|1|4|2m|5',
        melody="3':.5 3':.5 r:.5 5':.5 3':.5 1':.5 r:1 | 4':.5 4':.5 r:.5 6':.5 4':.5 1':.5 r:1 | 3':.5 3':.5 r:.5 6':.5 3':.5 1':.5 r:1 |"
               " 2':.5 2':.5 r:.5 5':.5 2':.5 7:.5 r:1 | 3':.5 3':.5 r:.5 5':.5 3':.5 1':.5 r:1 | 4':.5 4':.5 r:.5 6':.5 4':.5 1':.5 r:1 |"
               " 2':.5 2':.5 r:.5 4':.5 6':.5 4':.5 r:1 | 5':.5 4':.5 2':.5 7:.5 5:2",
        lead='marimba', lead_oct=0, lead_vel=.85, comp=('marimba', 'offbeat', .3), bass=('marimba', 'half', .55), extras=['pad'], pad_vel=.3),
    'ring_bright_4': dict(bpm=104, key=62, chords='1|4|5|6m|1|4|5|1',
        melody="1:.5 5:.5 1':.5 5:.5 3':.5 5:.5 1':.5 5:.5 | 1:.5 6:.5 1':.5 6:.5 4':.5 6:.5 1':.5 6:.5 |"
               " 7,:.5 5:.5 2':.5 5:.5 5':.5 5:.5 2':.5 5:.5 | 6,:.5 6:.5 1':.5 6:.5 3':.5 6:.5 1':.5 6:.5 |"
               " 1:.5 5:.5 1':.5 5:.5 5':.5 5:.5 3':.5 5:.5 | 1:.5 6:.5 1':.5 6:.5 6':.5 6:.5 4':.5 6:.5 |"
               " 7,:.5 5:.5 2':.5 5:.5 7':.5 5:.5 5':.5 2':.5 | 1':1 3':1 5':2",
        lead='marimba', lead_oct=0, lead_vel=.8, double=('vibes', 1, .2), bass=('bass', 'whole', .45), extras=['pad'], pad_vel=.3),
    'ring_warm_1': dict(bpm=80, key=56, chords='1|3m|6m|4|1|5|4|1',
        melody="3':1.5 2':.5 1':1 5:1 | 7:1.5 1':.5 2':2 | 1':1.5 7:.5 6:1 3:1 | 4:1 6:1 1':2 |"
               " 3':1.5 2':.5 1':1 5':1 | 5':1.5 4':.5 2':2 | 1':1 6:1 4:1 6:1 | 1':3 r:1",
        lead='piano', lead_oct=1, lead_vel=.78, comp=('piano', 'broken', .4), bass=('bass', 'whole', .4), extras=['warmpad'], pad_vel=.45, rt=2.2),
    'ring_warm_2': dict(bpm=90, key=67, chords='1|5|6m|4|1|5|6m|4',
        melody="5:.5 1':.5 3':.5 5':.5 3':1 1':1 | 5:.5 7:.5 2':.5 5':.5 2':1 7:1 | 6:.5 1':.5 3':.5 6':.5 3':1 1':1 | 4:.5 6:.5 1':.5 4':.5 1':1 6:1 |"
               " 5:.5 1':.5 3':.5 5':.5 3':1 1':1 | 5:.5 7:.5 2':.5 5':.5 2':1 7:1 | 6:.5 1':.5 3':.5 6':.5 3':1 1':1 | 4:.5 6:.5 1':.5 3':.5 2':2",
        lead='kalimba', lead_oct=0, lead_vel=.88, bass=('bass', 'half', .45), drums='brush', extras=['warmpad'], pad_vel=.35),
    'ring_warm_3': dict(bpm=84, key=60, chords='1M7|4M7|1M7|4M7|6m7|2m7|4M7|5sus4',
        melody="1:.5 5:.5 7:.5 3':.5 5':.5 3':.5 7:.5 5:.5 | 4,:.5 1:.5 3:.5 6:.5 1':.5 6:.5 3:.5 1:.5 |"
               " 1:.5 5:.5 7:.5 3':.5 5':.5 3':.5 7:.5 5:.5 | 4,:.5 1:.5 3:.5 6:.5 1':.5 6:.5 3:.5 1:.5 |"
               " 6,:.5 3:.5 5:.5 1':.5 3':.5 1':.5 5:.5 3:.5 | 2:.5 6:.5 1':.5 4':.5 6':.5 4':.5 1':.5 6:.5 |"
               " 4,:.5 1:.5 3:.5 6:.5 3':.5 1':.5 6:.5 3:.5 | 5,:.5 2:.5 4:.5 1':.5 2':2",
        lead='harp', lead_oct=1, lead_vel=.82, bass=('bass', 'whole', .4), extras=['warmpad'], pad_vel=.4, rt=2.3),
    'ring_warm_4': dict(bpm=88, key=65, chords='1|3m|4|1|6m|2m|4|5',
        melody="1':.5 5:.5 3':1 2':.5 1':.5 5:1 | 3':.5 7:.5 5':1 3':1 7:1 | 4':.5 1':.5 6':1 4':1 1':1 | 3':2 1':2 |"
               " 6:.5 3':.5 1':1 6:1 3:1 | 2':.5 6:.5 4':1 2':1 6:1 | 4':.5 6':.5 1'':1 6':1 4':1 | 5':2 2':1 7:1",
        lead='kalimba', lead_oct=0, lead_vel=.85, comp=('kalimba', 'interlock', .3), bass=('bass', 'whole', .4), extras=['warmpad'], pad_vel=.55, rt=2.2),
    'ring_modern_1': dict(bpm=96, key=58, chords='1M9|6m9|4M9|5sus4|1M9|6m9|4M9|5sus4',
        melody="3':1 5':.5 3':.5 2':1 1':1 | 6:1 1':.5 3':.5 5':2 | 6':1 5':.5 3':.5 2':1 3':1 | 2':3 r:1 |"
               " 3':1 5':.5 3':.5 2':1 1':1 | 6:1 1':.5 2':.5 3':2 | 4':1 3':.5 2':.5 1':1 6:1 | 1':3 r:1",
        lead='ep', lead_oct=0, lead_vel=.85, comp=('ep', 'push', .38), bass=('bass', 'half', .55), drums='light', extras=['pad'], pad_vel=.35),
    'ring_modern_2': dict(bpm=100, key=63, chords='2m7|5|1M7|6m7|2m7|5|1M7|6m7',
        melody="r:.5 1':.5 2':.5 3':.5 r:.5 2':1 1':.5 | 7:1.5 5:.5 2':2 | r:.5 3':.5 5':.5 3':.5 r:.5 2':1 3':.5 | 1':2 6:2 |"
               " r:.5 1':.5 2':.5 3':.5 r:.5 2':1 1':.5 | 7:1 2':1 5':2 | r:.5 3':.5 5':.5 3':.5 r:.5 2':1 3':.5 | 6':2 5':2",
        lead='ep', lead_oct=0, lead_vel=.85, comp=('ep', 'offbeat', .35), bass=('bass', 'synco', .7), drums='neosoul', swing=.6, extras=['pad'], pad_vel=.3),
    'ring_modern_3': dict(bpm=104, key=57, chords='6m|4|1|5|6m|4|1|5',
        melody="3':.5 3':.5 1':.5 3':.5 6':1 5':1 | 4':.5 4':.5 1':.5 4':.5 6':1 4':1 | 3':.5 3':.5 1':.5 3':.5 5':1 3':1 | 2':.5 2':.5 7:.5 2':.5 5':2 |"
               " 3':.5 3':.5 1':.5 3':.5 6':1 5':1 | 4':.5 4':.5 1':.5 4':.5 6':1 4':1 | 3':.5 3':.5 1':.5 3':.5 5':1 3':1 | 2':.5 2':.5 7:.5 5':.5 7':2",
        lead='glass', lead_oct=0, lead_vel=.78, comp=('pluck', 'arp16', .26), bass=('bass', 'pop8', .55), drums='four', drum_vel=.6,
        extras=['pad'], pad_vel=.4, delay=(.75, .3, 3800), lead_dly=.15),
    'ring_modern_4': dict(bpm=90, key=62, chords='1|6m|4|5|1|6m|4|5',
        melody="5':2 3':1 2':1 | 1':2 3':2 | 1':1.5 2':.5 6:2 | 7:3 r:1 | 5':2 6':1 5':1 | 3':2 1':2 | 4':1.5 3':.5 1':2 | 2':3 r:1",
        lead='glass', lead_oct=0, lead_vel=.8, comp=('harp', 'arp8', .3), bass=('bass', 'whole', .4), extras=['strings', 'pad'], pad_vel=.35,
        rt=2.6, delay=(1.0, .3, 3200), lead_dly=.18),
}

SNOW = {'citypop', 'tropical', 'indiepop', 'rnb', 'futurepop', 'daybreak', 'guitar', 'flute', 'rhodes', 'kalimba', 'strings', 'musicbox', 'synth', 'groove'}

# ---------------------------------------------------------------- notification tones (seconds, not beats)
def tone(*notes, rt=1.6, delay=None, eq=(0, .5), length=None):
    return dict(notes=notes, rt=rt, delay=delay, eq=eq, length=length)

TONES = {
    # 輕柔
    'thinn_tone_bright_1': tone(('celesta', 0, 88, .25, .9, -.15, .3), ('celesta', .16, 84, .5, .8, .15, .32), ('glass', .16, 96, .3, .18, .2, .35), rt=1.4),
    'thinn_tone_bright_2': tone(('marimba', 0, 84, .2, .8, -.25, .2), ('marimba', .11, 88, .2, .82, 0, .2), ('marimba', .22, 91, .4, .88, .25, .25)),
    'thinn_tone_bright_3': tone(('vibes', 0, 74, .4, .8, -.2, .3), ('vibes', .14, 78, .4, .8, 0, .3), ('vibes', .28, 81, 1.0, .9, .2, .35), ('glass', .28, 93, .4, .15, .3, .4), rt=1.8),
    'thinn_tone_bright_4': tone(('celesta', 0, 91, .2, .75, .3, .3, .3), ('celesta', .09, 88, .2, .7, 0, .3, .3), ('celesta', .18, 84, .2, .7, -.3, .3, .3),
                                ('celesta', .27, 79, .6, .75, 0, .35, .3), delay=(.18, .35, 4500), rt=1.7),
    # 溫暖
    'thinn_tone_warm_1': tone(('kalimba', 0, 69, .4, .85, -.2, .25), ('kalimba', .16, 76, .7, .9, .2, .3), ('warmpad', 0, 57, .5, .3, 0, .3), rt=1.5),
    'thinn_tone_warm_2': tone(('piano', 0, 60, .9, .55, -.25, .25), ('piano', .045, 64, .9, .55, -.08, .25), ('piano', .09, 67, .9, .58, .08, .25),
                              ('piano', .135, 71, .9, .6, .2, .28), ('piano', .18, 74, 1.0, .62, .3, .3), rt=1.8),
    'thinn_tone_warm_3': tone(*[('harp', i * .07, m, .8, .8 - i * .04, -.4 + i * .2, .32) for i, m in enumerate((60, 64, 67, 72, 76))], rt=1.9),
    'thinn_tone_warm_4': tone(('kalimba', 0, 76, .3, .7, .25, .3), ('kalimba', .14, 74, .3, .7, 0, .3), ('kalimba', .28, 71, .3, .7, -.15, .3), ('kalimba', .42, 67, .8, .78, -.3, .35), rt=1.7),
    # 空靈
    'thinn_tone_modern_1': tone(('glass', 0, 86, .3, .8, -.3, .3, .35), ('glass', .15, 93, .5, .75, .3, .35, .35), delay=(.2, .4, 5000), rt=2.0),
    'thinn_tone_modern_2': tone(('ep', 0, 72, .25, .8, 0, .25), ('ep', .12, 76, .25, .8, 0, .25), ('ep', .24, 79, .7, .85, 0, .3), rt=1.6),
    'thinn_tone_modern_3': tone(('pluck', 0, 76, .15, .8, -.3, .3, .3), ('pluck', .1, 83, .15, .85, .3, .3, .3), ('pluck', .2, 79, .5, .8, 0, .35, .3),
                                delay=(.15, .4, 4000), rt=2.0),
    'thinn_tone_modern_4': tone(('pad', 0, 62, .5, .35, -.3, .5), ('pad', 0, 69, .5, .35, .3, .5), ('ep', 0, 74, .4, .7, -.2, .35),
                                ('ep', .1, 76, .4, .7, 0, .35), ('ep', .2, 81, .8, .75, .25, .4), ('glass', .2, 93, .3, .15, .3, .5), rt=2.4),
    # 經典
    'thinn_notify_clear_bell': tone(('tubular', 0, 79, .6, .7, -.15, .3), ('tubular', .2, 86, .9, .7, .15, .35), rt=1.8),
    'thinn_notify_crystal': tone(('glass', 0, 93, .6, .85, 0, .45), ('celesta', 0, 81, .6, .4, 0, .4), rt=2.4),
    'thinn_notify_morning': tone(('vibes', 0, 84, .4, .8, -.2, .3), ('vibes', .17, 91, .8, .85, .2, .35), rt=1.8),
    'thinn_notify_raindrop': tone(('drop', 0, 79, .2, .9, -.25, .3), ('drop', .16, 86, .2, .85, .25, .3), ('marimba', .16, 86, .3, .3, .25, .3), rt=1.6),
    'thinn_notify_starlight': tone(('musicbox', 0, 88, .3, .75, -.25, .35), ('musicbox', .1, 92, .3, .75, 0, .35), ('musicbox', .2, 95, .6, .8, .25, .4), rt=2.0),
    'thinn_notify_breeze': tone(('air', 0, 72, .8, .5, 0, .3), *[('harp', .05 + i * .09, m, .7, .55 + i * .06, -.3 + i * .2, .4) for i, m in enumerate((67, 71, 74, 79))], rt=2.2),
    'thinn_notify_clear_sky': tone(('glass', 0, 81, .3, .75, -.2, .3), ('glass', .14, 88, .6, .8, .2, .35), rt=1.6),
    'thinn_notify_ripple': tone(('marimba', 0, 69, .2, .7, -.3, .3, .3), ('marimba', .1, 76, .2, .7, .3, .3, .3), ('marimba', .2, 69, .2, .55, -.3, .3, .3),
                                ('marimba', .3, 76, .4, .6, .3, .35, .3), delay=(.2, .35, 3800), rt=1.8),
}


# ---------------------------------------------------------------- rendering
def synth(exe, text):
    out = subprocess.run([str(exe)], input=text.encode(), check=True, capture_output=True).stdout
    return np.frombuffer(out, '<f4').reshape(-1, 2)


def loudness(x, rate):
    r = subprocess.run(['ffmpeg', '-hide_banner', '-nostats', '-f', 'f32le', '-ar', str(rate), '-ac', '2', '-i', 'pipe:0',
                        '-af', 'ebur128', '-f', 'null', '-'], input=x.astype('<f4').tobytes(), capture_output=True, check=True).stderr.decode()
    return float(r.split('Summary:')[1].split('I:')[1].split('LUFS')[0])


def level(x, rate, target):
    gain = 10 ** ((target - loudness(x, rate)) / 20)
    if gain > 1.0:
        print(f'   note: {20 * np.log10(gain):.1f} dB short of {target} LUFS (kept below the ceiling)')
        gain = 1.0
    return x * gain


def encode(x, rate, path, fmt):
    pcm = x.astype('<f4').tobytes()
    args = ['ffmpeg', '-hide_banner', '-loglevel', 'error', '-y', '-f', 'f32le', '-ar', str(rate), '-ac', '2', '-i', 'pipe:0',
            '-map_metadata', '-1', '-fflags', '+bitexact', '-flags:a', '+bitexact']
    if fmt == 'ogg':
        args += ['-c:a', 'libvorbis', '-q:a', '5', str(path)]
    else:
        args += ['-af', 'aresample=osf=s16:dither_method=triangular_hp', '-c:a', 'flac', '-compression_level', '12', str(path)]
    subprocess.run(args, input=pcm, check=True)


def render_notification(exe, name, spec):
    rate = 48000
    s = Score(rate)
    for n in spec['notes']:
        inst, t, m, d, v, p, r = n[:7]; y = n[7] if len(n) > 7 else 0
        s.n(inst, t + .01, m, d, v, p, r, y)
    end = max(n[1] + n[3] for n in spec['notes']) + spec['rt'] * 1.1 + .4
    s.head = [f'rate {rate}', f'length {end + 1:.3f}', f'window 0 {end:.3f}', f'reverb {spec["rt"]} .3 14 .9',
              f'eq {spec["eq"][0]} {spec["eq"][1]}', 'hpf 140', 'master peak -1.0 -1.0']
    if spec['delay']:
        s.head.append('delay %.4f %.2f %d' % spec['delay'])
    x = synth(exe, s.text()).copy()
    # trim the silent tail and fade the last 60 ms so the file ends exactly at silence
    level = np.abs(x).max(axis=1)
    last = np.nonzero(level > 10 ** (-66 / 20))[0]
    x = x[: (last[-1] + 1 if len(last) else len(x))]
    k = min(len(x), int(.06 * rate)); x[-k:] *= np.linspace(1, 0, k)[:, None] ** 2
    return x, rate


def main(only):
    lib = json.loads(LIB.read_text())
    with tempfile.TemporaryDirectory() as tmp:
        exe = Path(tmp) / 'synth_tones'
        subprocess.run(['gcc', '-O3', '-march=native', '-ffast-math', '-o', str(exe), str(ROOT / 'tools/synth_tones.c'), '-lm'], check=True)
        jobs = []
        for theme, spec in THEMES.items():
            for mood in ['', '_clear', '_rain'] + (['_snow'] if theme in SNOW else []):
                jobs.append((f'thinn_alarm_{theme}{mood}', 'alarms', dict(spec, id=theme), mood.strip('_') or 'base'))
        for ring, spec in RINGS.items():
            jobs.append((f'thinn_{ring}', 'rings', dict(spec, id=ring), 'base'))
        for name, spec in TONES.items():
            jobs.append((name, 'tones' if name.startswith('thinn_tone_') else 'classic', spec, None))
        for name, group, spec, variant in jobs:
            if only and not any(o in name for o in only):
                continue
            if variant is not None:
                text, loop = arrange(spec, variant)
                x = level(synth(exe, text), 44100, -16.5); rate, fmt = 44100, 'ogg'
            else:
                x, rate = render_notification(exe, name, spec); fmt = 'flac'
                x = level(x, rate, -16.0)
            for old in RAW.glob(name + '.*'):
                old.unlink()
            path = RAW / f'{name}.{fmt}'
            encode(x, rate, path, fmt)
            data = path.read_bytes()
            entry = lib[group].get(name, {})
            entry.update(bytes=len(data), sha256=hashlib.sha256(data).hexdigest(), format=f'{fmt} {rate} Hz stereo',
                         source='tools/make_tones.py + tools/synth_tones.c (r106, original)')
            entry.setdefault('title', variant or name)
            lib[group][name] = entry
            print(f'{name:34s} {len(x) / rate:6.2f}s {len(data) / 1024:7.1f} KB', flush=True)
    LIB.write_text(json.dumps(lib, ensure_ascii=False, indent=1) + '\n')


if __name__ == '__main__':
    main(sys.argv[1:])

"""The music of the buddy's world. All of it original; one small tune (THEME) runs through home, the meeting, the truth, the fights and the night.

    python3 -I songs.py OUTDIR [name ...]   – writes four-channel ogg files (two stems) that loop without a seam
"""
import sys, pathlib, subprocess, tempfile
import numpy as np
sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
from synth import *
import scipy.io.wavfile as wav

ROOT = {'C': 0, 'D': 2, 'E': 4, 'F': 5, 'G': 7, 'A': 9, 'B': 11}; KIND = {'': (0, 4, 7), 'm': (0, 3, 7), '7': (0, 4, 7, 10), 'm7': (0, 3, 7, 10), 'maj7': (0, 4, 7, 11), 'sus4': (0, 5, 7), 'sus2': (0, 2, 7), 'dim': (0, 3, 6), 'add9': (0, 4, 7, 14), '6': (0, 4, 7, 9), 'madd9': (0, 3, 7, 14)}
def chord(n):
    n, _, low = n.partition('/'); r = ROOT[n[0]]; k = n[1:]
    if k[:1] in ('#', 'b'): r += 1 if k[0] == '#' else -1; k = k[1:]
    l = r if not low else ROOT[low[0]] + (1 if low[1:] == '#' else -1 if low[1:] == 'b' else 0); return r % 12, KIND[k], l % 12
def near(pcs, centre):
    """The notes of a chord as close to [centre] as they lie."""
    return sorted({min((p + 12 * o for o in range(1, 9)), key=lambda q: abs(q - centre - i * 3)) for i, p in enumerate(pcs)})
class Harmony:
    def __init__(s, song, text, per): s.song = song; s.per = per; s.list = [chord(c) for c in text.replace('|', ' ').split()]
    def each(s, at=0.):
        for i, c in enumerate(s.list): yield at + i * s.per, c
    def hold(s, ins, centre, g, at=0., pan=0., wet=.4, stem=0, legato=1.02, vel=.55, spread=.35, **k):
        for t, (r, kind, low) in s.each(at):
            ns = near([r + q for q in kind], centre)
            for i, n in enumerate(ns):
                if t < s.song.beats: s.song.put(ins(n, s.per * s.song.beat * legato, vel, s.song.rng, **k), t, g, pan + spread * (i / max(1, len(ns) - 1) - .5) * 2 * (1 if spread else 0), wet, stem)
    def low(s, ins, pattern, g, at=0., octave=2, wet=.08, stem=0, vel=.7, pan=0., **k):
        """pattern: 'R:1 5:1 8:1' – root, fifth, octave, third."""
        P = [(w.split(':')[0], float(w.split(':')[1])) for w in pattern.split()]; total = sum(d for _, d in P)
        for t, (r, kind, low) in s.each(at):
            b = 0.
            while b < s.per - 1e-6:
                for w, d in P:
                    if w != '-' and t + b < s.song.beats: n = low + 12 * (octave + 1) + {'R': 0, '5': 7, '8': 12, '3': 0, '4': 5}[w]; n = (r + kind[1] + 12 * (octave + 1)) if w == '3' else n; s.song.put(ins(n, d * s.song.beat * .95, vel, s.song.rng, **k), t + b, g, pan, wet, stem)
                    b += d
                    if b >= s.per - 1e-6: break
    def arp(s, ins, pattern, step, centre, g, at=0., pan=0., wet=.3, stem=0, vel=.55, ring=2.2, width=.25, **k):
        """pattern: digits choose the notes of the spread chord from the lowest, '.' rests."""
        for t, (r, kind, low) in s.each(at):
            base = near([r + q for q in kind[:3]], centre); wide = sorted(set(base + [n + 12 for n in base] + [n + 24 for n in base[:2]])); m = int(round(s.per / step))
            for i in range(m):
                c = pattern[i % len(pattern)]
                if c == '.' or t + i * step >= s.song.beats: continue
                n = wide[min(int(c), len(wide) - 1)]; s.song.put(ins(n, step * s.song.beat * ring, vel * (1.12 if i == 0 else .9 + .1 * np.sin(i)), s.song.rng, **k), t + i * step, g, pan + width * np.sin(i * 1.7), wet, stem)

A3 = 'c5:1 f5:1 g5:1 | a5:2 g5:1 | f5:1 a5:1 c6:1 | d6:3 | c6:2 a5:1 | g5:1 a5:1 f5:1 | g5:3 | -:3 | c5:1 f5:1 g5:1 | a5:2 g5:1 | f5:1 a5:1 c6:1 | d6:2 f6:1 | e6:1 d6:1 c6:1 | a5:1 c6:1 g5:1 | f5:3 | -:3'
B3 = 'a5:1.5 g5:.5 f5:1 | e5:2 c5:1 | d5:1.5 e5:.5 f5:1 | c5:3 | bb5:1.5 a5:.5 g5:1 | f5:1 a5:1 d6:1 | c6:2 bb5:1 | g5:3 | a5:1.5 g5:.5 f5:1 | e5:2 a5:1 | bb5:1.5 c6:.5 d6:1 | c6:3 | bb5:1 a5:1 g5:1 | e5:1 f5:1 g5:1 | f5:3 | -:3'
HA = 'F C/E Dm Bb F/A Gm7 C C7 F C/E Dm Bb F/A C7 F F'; HB = 'Dm Am Bb F Gm Dm Bb C Dm Am Bb F Gm7 C7 F C7'

def home():
    s = Song(98, 144, 1); a = Harmony(s, HA, 3); b = Harmony(s, HB, 3); W = 48
    for at in (0, 2 * W): a.arp(pluck, '024354', .5, 53, .30, at, -.25, .30, bright=.35); a.low(pizz, 'R:1 -:1 5:1', .34, at)
    b.arp(pluck, '0.2.4.', .5, 53, .24, W, -.25, .3, bright=.3); b.low(pizz, 'R:1 5:1 8:1', .30, W); b.hold(strings, 60, .13, W, vel=.35, a=.5)
    s.play(musicbox, A3, 0, .62, .15, .35, up=12); s.play(flute, B3, W, .52, .10, .38); s.play(flute, A3, 2 * W, .50, .08, .38); s.play(celesta, A3, 2 * W, .22, .35, .4, up=12)
    s.play(cello, 'a3:3 g3:3 f3:3 d3:3 c4:3 bb3:3 g3:2 a3:1 bb3:3 a3:3 g3:3 f3:3 bb3:3 a3:3 bb3:2 g3:1 a3:3 -:3', 2 * W, .24, -.35, .4); a.hold(strings, 62, .11, 2 * W, vel=.32, a=.6)
    # when there is something going on: a little percussion and a second voice
    s.hit(shaker, 'x.oxox', 0, .30, .4, stem=1, step=.5, repeat=48); s.hit(frame, 'X..o.o', 0, .30, -.2, stem=1, step=.5, repeat=48); a.arp(marimba, '4.5.3.', .5, 60, .24, 0, .3, .2, 1); b.arp(marimba, '3.4.5.', .5, 60, .24, W, .3, .2, 1); a.arp(marimba, '4.5.3.', .5, 60, .24, 2 * W, .3, .2, 1)
    return s.done(-19.5)
def night():
    s = Song(66, 96, 2, room=Room(3.4, 3000, .03)); a = Harmony(s, 'Fmaj7 C/E Dm7x Bb F/A Gm7 Bb C F C/E Dm Bb F/A C7 F F'.replace('Dm7x', 'Dm'), 3)
    for at in (0, 48): a.hold(pad, 58, .22, at, vel=.4, spread=.7); a.arp(pluck, '0.2.4.', .5, 50, .17, at, -.2, .45, bright=.15)
    s.play(musicbox, A3, 0, .50, .1, .55, up=12, legato=1.); s.play(celesta, 'c5:1 f5:1 g5:1 a5:2 g5:1 f5:1 a5:1 c6:1 d6:3 c6:2 a5:1 g5:1 a5:1 f5:1 g5:3 -:3 c5:1 f5:1 g5:1 a5:2 g5:1 f5:1 a5:1 c6:1 d6:2 f6:1 e6:1 d6:1 c6:1 a5:1 c6:1 g5:1 f5:3 -:3', 48, .34, -.1, .55, up=12); Harmony(s, 'F C Dm Bb F Gm Bb C F C Dm Bb F C F F', 3).hold(choir, 60, .20, 48, vel=.3, vowel='u', spread=.8)
    s.play(cello, 'f2:6 d2:6 a2:6 g2:3 c3:3 f2:6 d2:6 a2:3 c3:3 f2:6', 0, .20, 0, .4, repeat=2); s.play(flute, B3, 0, .22, .25, .6, 1, up=-12, dark=.6); s.play(flute, B3, 48, .22, .25, .6, 1, up=-12, dark=.6)
    return s.done(-22.)
def walk():
    s = Song(114, 128, 3, swing=.055); ha = 'G Em C D G Em Am7 D7'; hb = 'C Bm Am G C Cm G/B D'; a = Harmony(s, ha, 4); b = Harmony(s, hb, 4); MA = 'd5:.5 g5:.5 b5:.5 d6:.5 b5:1 g5:1 | a5:.5 b5:.5 g5:1 e5:2 | c5:.5 e5:.5 g5:.5 a5:.5 b5:1 a5:1 | d5:3 -:1 | d5:.5 g5:.5 b5:.5 d6:.5 e6:1 d6:1 | b5:.5 d6:.5 b5:1 g5:2 | a5:.5 b5:.5 c6:.5 b5:.5 a5:1 f#5:1 | g5:3 -:1'; MB = 'e6:1 d6:.5 c6:.5 b5:1 c6:1 | d6:1.5 b5:.5 f#5:2 | c6:1 b5:.5 a5:.5 g5:1 a5:1 | b5:3 -:1 | e6:1 d6:.5 c6:.5 b5:1 c6:1 | eb6:1 d6:1 c6:1 g5:1 | b5:1 a5:.5 g5:.5 a5:1 b5:1 | a5:2 d5:2'
    for at, h in ((0, a), (32, a), (64, b), (96, a)): h.arp(pluck, '.2.4.3.4', .5, 57, .34, at, -.3, .18, ring=1.2, bright=.6); h.low(pizz, 'R:1 -:1 5:1 -:1', .46, at)
    s.play(whistle, MA, 0, .44, .1, .30); s.play(clarinet, MA, 32, .34, -.1, .25, up=-12); s.play(whistle, MA, 32, .26, .25, .30); s.play(flute, MB, 64, .46, .12, .32); b.hold(strings, 62, .12, 64, vel=.35, a=.3); s.play(whistle, MA, 96, .42, .1, .30); s.play(marimba, 'b4:.5 d5:.5 g5:1 d5:.5 b4:.5 d5:1 | g4:.5 b4:.5 e5:1 b4:.5 g4:.5 b4:1 | e5:.5 g5:.5 c5:1 g4:.5 c5:.5 e5:1 | f#5:.5 a5:.5 d5:1 a4:.5 d5:.5 f#5:1', 96, .32, -.35, .2, repeat=2)
    s.hit(shaker, 'x.o.x.oo', 0, .30, .45, step=.5, repeat=32); s.hit(block, '..x...x.', 32, .22, -.45, step=.5, repeat=8); s.hit(block, '..x...xo', 96, .22, -.45, step=.5, repeat=8, f=1100)
    s.hit(kick, 'x.......', 0, .42, 0, stem=1, step=.5, repeat=32); s.hit(tamb, '....x...', 0, .36, .2, stem=1, step=.5, repeat=32); s.hit(snare, '....o...', 0, .20, 0, stem=1, step=.5, repeat=32)
    for at, h in ((0, a), (32, a), (64, b), (96, a)): h.arp(accordion, '.3.3.3.3', .5, 62, .20, at, .35, .2, 1, ring=.55)
    return s.done(-18.5)
def field():
    s = Song(300, 384, 4, human=.004); A = 'D C G D D C Am7 D'; B = 'Bm G D A Bm G A A'; C = 'G D/F# Em D C G A D'; h = Harmony(s, ' '.join((A, A, B, C, A, B, C, A)), 6); U = 48
    M = 'a4:1 d5:1 e5:1 f#5:2 a5:1 | g5:2 e5:1 c5:2 e5:1 | d5:1 e5:1 g5:1 b5:2 a5:1 | f#5:3 d5:3 | a4:1 d5:1 e5:1 f#5:2 a5:1 | c6:2 b5:1 g5:2 e5:1 | a5:1 g5:1 e5:1 d5:1 c5:1 e5:1 | d5:6'; MB = 'b5:3 d6:2 c#6:1 | b5:3 g5:3 | a5:2 f#5:1 d5:2 f#5:1 | e5:6 | b5:3 d6:2 e6:1 | d6:3 b5:3 | c#6:2 b5:1 a5:2 g5:1 | a5:6'; MC = 'b5:2 c6:1 d6:3 | a5:2 b5:1 a5:3 | g5:2 a5:1 b5:2 g5:1 | f#5:3 a5:3 | c6:2 b5:1 g5:3 | b5:2 a5:1 g5:3 | e5:2 f#5:1 g5:1 a5:1 c#6:1 | d6:6'
    h.arp(pluck, '024354', 1, 50, .32, 0, -.30, .25, ring=2.6, bright=.5); h.low(bass, 'R:3 5:3', .30)
    for at, m, g in ((0, M, .50), (U, M, .50), (2 * U, MB, .50), (3 * U, MC, .50), (4 * U, M, .46), (5 * U, MB, .46), (6 * U, MC, .46), (7 * U, M, .50)): s.play(flute, m, at, g, .08, .36)
    for at in (2 * U, 3 * U, 5 * U, 6 * U): Harmony(s, B if at in (2 * U, 5 * U) else C, 6).hold(strings, 60, .17, at, vel=.45, a=.25)
    for at, m in ((5 * U, MB), (6 * U, MC)): s.play(strings, m, at, .30, -.2, .4, up=-12)
    s.play(accordion, M, 4 * U, .24, -.35, .25); s.hit(frame, 'X.ox.o', U, .40, -.1, step=1, repeat=56); s.hit(shaker, 'x.xx.x', U, .20, .45, step=1, repeat=56)
    # the road grows dangerous: drums, low strings, horns
    s.hit(taiko, 'X..x..', 0, .42, 0, stem=1, step=1, repeat=64); h.arp(stacc, '0.00.0', 1, 45, .34, 0, .2, .25, 1, ring=.8); Harmony(s, ' '.join((A, A, B, C, A, B, C, A)), 6).hold(brass, 52, .10, 0, vel=.35, stem=1, a=.2)
    return s.done(-18.5)
def camp():
    s = Song(82, 128, 5, room=Room(2.6, 3600, .022)); h = Harmony(s, 'G Em7x C D G Em C D Em C G D Am7 C G G'.replace('Em7x', 'Em') + ' Em C G D Em C Am7 D G Em C D Am7 D7 G G', 4)
    h.arp(pluck, '02431243', .5, 50, .42, 0, -.15, .28, ring=3.2, bright=.45); h.hold(pad, 59, .12, 0, vel=.35, spread=.7); h.low(pluck, 'R:4', .22, 0, 2, .2, bright=.25)
    s.play(flute, 'b4:1.5 d5:.5 g5:2 | g5:1 f#5:.5 e5:.5 b4:2 | c5:1.5 e5:.5 g5:1 e5:1 | d5:4 | b4:1.5 d5:.5 g5:2 | b5:1 a5:.5 g5:.5 e5:2 | e5:1 d5:.5 c5:.5 e5:1 g5:1 | a5:3 -:1 | g5:1.5 f#5:.5 e5:2 | e5:1 d5:.5 c5:.5 g4:2 | b4:1 d5:1 g5:1 b5:1 | a5:4 | c6:1.5 b5:.5 a5:1 g5:1 | e5:1.5 f#5:.5 g5:2 | d5:1 b4:1 g4:2 | -:4', 0, .40, .15, .5, dark=.55); s.play(cello, 'e3:4 c3:4 g3:4 f#3:2 d3:2 e3:4 g3:4 a3:4 d3:4 g3:4 e3:4 c3:4 d3:4 a3:2 c4:2 d4:2 c4:2 b3:4 g3:4', 64, .30, -.25, .42)
    s.play(clarinet, '-:2 e5:1 f#5:1 | g5:3 e5:1 | d5:3 b4:1 | a4:4 | -:2 g5:1 a5:1 | b5:2 a5:1 g5:1 | e5:2 c5:2 | d5:4 | b4:1.5 d5:.5 g5:2 | g5:1 f#5:.5 e5:.5 b4:2 | c5:1.5 e5:.5 g5:1 e5:1 | d5:4 | e5:1 g5:1 c6:1 b5:1 | a5:2 f#5:2 | g5:4 | -:4', 64, .28, .2, .45); s.hit(frame, 'o...x..o', 0, .26, .1, stem=1, step=.5, repeat=32); s.hit(shaker, 'o.x.o.x.', 0, .18, .4, stem=1, step=.5, repeat=32); h.arp(marimba, '5...4...', .5, 60, .22, 0, .35, .3, 1)
    return s.done(-20.5)
def battle():
    s = Song(152, 192, 6, human=.003); A = 'Dm Dm Bb C Dm Dm Gm A'; B = 'Bb C F Dm Bb C A A7'; h = Harmony(s, ' '.join((A, A, B, A, B, B)), 4); U = 32
    h.arp(stacc, '01020103', .5, 50, .50, 0, -.25, .2, ring=1., vel=.7); h.low(bass, 'R:1.5 R:1.5 5:1', .52, 0, 1); h.low(cello, 'R:1.5 R:1.5 8:1', .26, 0, 2, .2, pan=.2)
    s.hit(taiko, 'X..x..x.', 0, .62, -.1, .22, step=.5, repeat=48); s.hit(kick, 'X.......X.......', 0, .5, 0, .05, step=.25, repeat=48); s.hit(hat, 'x.o.x.o.', 0, .22, .35, .05, step=.25, repeat=96); s.hit(snare, '........X.......', U, .40, .05, .15, step=.25, repeat=40); s.hit(frame, '..x...xx', 0, .28, .3, step=.5, repeat=48)
    M = 'd5:3! a4:1 | f5:2 e5:1 d5:1 | bb4:1 d5:1 f5:2 | e5:2 c5:2 | d5:3! a4:1 | a5:2 g5:1 f5:1 | g5:1 bb5:1 a5:1 g5:1 | a5:4!'; MB = 'c5:1 f5:1 g5:1 a5:1 | g5:2 e5:1 c5:1 | a5:1 c6:1 d6:1 c6:1 | a5:4 | d6:1.5 c6:.5 bb5:1 a5:1 | g5:1.5 a5:.5 bb5:1 c6:1 | c#6:2 a5:2 | e6:4!'
    for at in (0, U, 3 * U): s.play(brass, M, at, .50, -.05, .3, 1, up=-12); s.play(strings, M, at, .30, .15, .35, 1, a=.05)
    for at in (2 * U, 4 * U, 5 * U): s.play(strings, MB, at, .44, .05, .38, 1, a=.06); s.play(brass, MB, at, .30, -.2, .3, 1, up=-12); Harmony(s, B, 4).hold(choir, 60, .20, at, vel=.6, stem=1, vowel='a', spread=.7)
    for at in range(0, 192, 32): s.put(cymbal(1, s.rng), at, .55, .2, .3, 1); s.put(swell(2 * s.beat, s.rng), at + 30, .5, -.2, .3, 1)
    s.hit(taiko, '........' * 7 + 'x.xxxxXX', 0, .6, .1, .2, 1, step=.25 * 2, repeat=3, f0=88); return s.done(-15.5)
def boss():
    s = Song(168, 224, 7, room=Room(2.8, 3800, .02), human=.003); A = 'Cm Cm Ab G Cm Cm Fm G'; B = 'Ab Bb Eb Cm Fm Ab G G'; C = 'Cm Db Cm Db Ab Fm G G7'; h = Harmony(s, ' '.join((A, A, B, C, A, B, B)), 4); U = 32
    h.arp(stacc, '0010020010030201', .25, 43, .40, 0, -.3, .2, ring=1.4, vel=.8); h.low(bass, 'R:.75 R:.75 R:.5 R:.75 R:.75 5:.5', .54, 0, 1); h.low(brass, 'R:1.5 R:1.5 R:1', .28, 0, 2, .3, vel=.8, a=.02)
    s.hit(taiko, 'X..X..X.X..X..xx', 0, .60, -.15, .22, step=.25, repeat=56); s.hit(taiko, '....x.......x.x.', 0, .44, .25, .22, step=.25, repeat=56, f0=104); s.hit(kick, 'X...X...X...X...', 0, .46, 0, .05, step=.25, repeat=56); s.hit(snare, '........X......o', U, .42, .05, .18, step=.25, repeat=48); s.hit(hat, 'xoxoxoxo', 0, .20, .4, .05, step=.25, repeat=112)
    for i, t in enumerate(range(0, 224, 4)): s.put(timpani(36 + (0, 0, -4, -5, 0, 0, 5, -5)[i % 8], .9, s.rng), t, .42, 0, .3)
    M = 'c5:1.5 eb5:.5 g5:2! | f5:1 eb5:1 d5:1 c5:1 | ab4:1.5 c5:.5 eb5:2 | d5:2 g4:2 | c5:1.5 eb5:.5 g5:2! | bb5:1 ab5:1 g5:1 eb5:1 | f5:1 ab5:1 c6:1 ab5:1 | g5:4!'; MB = 'eb5:1 ab5:1 bb5:1 c6:1 | bb5:2 f5:2 | g5:1 bb5:1 eb6:1 d6:1 | c6:4 | ab5:1 c6:1 f6:1 eb6:1 | c6:2 ab5:2 | b5:2 d6:2 | g6:4!'; MC = 'g5:.5 -:.5 g5:.5 -:.5 g5:1 ab5:1 | f5:.5 -:.5 f5:.5 -:.5 f5:1 g5:1 | eb5:.5 -:.5 eb5:.5 -:.5 g5:1 c6:1 | db6:2 ab5:2 | c6:2 eb6:2 | c6:2 ab5:2 | b5:2 g5:2 | d6:4!'
    for at in (0, U, 4 * U): s.play(brass, M, at, .52, 0, .32, 1, up=-12); s.play(choir, M, at, .46, .1, .45, 1, vowel='a')
    for at in (2 * U, 5 * U, 6 * U): s.play(strings, MB, at, .44, .05, .4, 1, a=.05); s.play(brass, MB, at, .36, -.15, .32, 1, up=-12); Harmony(s, B, 4).hold(choir, 60, .26, at, vel=.7, stem=1, vowel='a', spread=.8)
    s.play(choir, MC, 3 * U, .60, 0, .45, 1, vowel='o'); s.play(brass, MC, 3 * U, .40, 0, .3, 1, up=-12)
    for at in range(0, 224, 32): s.put(cymbal(1, s.rng, 1.8), at, .6, -.2, .3, 1); s.put(swell(4 * s.beat, s.rng), at + 28, .6, .2, .3, 1)
    return s.done(-15.)
def meet():
    s = Song(76, 96, 8, room=Room(2.8, 3800, .024)); h = Harmony(s, 'C G/B Am F C/E Dm7x F G C G/B Am Em F C/E Dm G'.replace('Dm7x', 'Dm') + ' Am Em F C Dm Am F G', 4)
    h.arp(piano, '0234.432', .5, 52, .40, 0, -.12, .34, ring=2.6, vel=.42); h.hold(strings, 60, .13, 32, vel=.32, a=.7, spread=.6); s.play(cello, 'c3:4 b2:4 a2:4 f2:4 e2:4 d3:4 f2:4 g2:4 c3:4 b2:4 a2:4 e3:4 f3:4 e3:4 d3:4 g2:4 a2:4 e3:4 f3:4 c3:4 d3:4 a2:4 f2:4 g2:4', 0, .24, -.3, .4)
    s.play(piano, 'g4:1 c5:1 d5:2 | e5:3 d5:1 | c5:1 e5:1 g5:2 | a5:4 | g5:3 e5:1 | d5:1 e5:1 c5:2 | c5:1 d5:3 | -:4 | g4:1 c5:1 d5:2 | e5:3 d5:1 | c5:1 e5:1 g5:2 | b5:2 g5:2 | a5:1 g5:1 f5:2 | e5:1 g5:1 c5:2 | d5:3 e5:1 | d5:4', 0, .58, .10, .34); s.play(flute, 'e5:1.5 d5:.5 c5:2 | b4:3 g4:1 | a4:1.5 b4:.5 c5:2 | g4:4 | f5:1.5 e5:.5 d5:2 | c5:1 e5:1 a5:2 | g5:3 f5:1 | d5:4', 64, .44, .12, .45, dark=.3)
    s.play(strings, 'e4:4 d4:4 c4:4 c4:4 g4:4 f4:4 a4:4 g4:4 e4:4 g4:4 e4:4 g4:4 a4:4 g4:4 f4:4 g4:4 c5:4 b4:4 a4:4 g4:4 f4:4 e4:4 a4:4 b4:4', 0, .30, .25, .45, 1, a=.4); s.play(celesta, '-:3 g5:1 -:3 b5:1 -:3 e6:1 -:3 c6:1', 0, .20, .4, .5, 1, repeat=6); return s.done(-20.)
def truth():
    s = Song(68, 104, 9, room=Room(3.2, 3800, .028)); A = 'D A/C# Bm G D/F# Em G A'; B = 'Bm F#m G D Em Bm G A'; h = Harmony(s, A + ' ' + A + ' ' + B + ' D D', 4)
    h.arp(piano, '01243421', .5, 50, .44, 0, -.1, .36, ring=3., vel=.42); h.low(bass, 'R:4', .20, 32, 1); h.hold(strings, 60, .15, 32, vel=.38, a=.6, spread=.7); Harmony(s, B + ' D D', 4).hold(strings, 67, .13, 64, vel=.5, a=.5, spread=.8)
    T1 = 'a4:1 d5:1 e5:2 | f#5:3 e5:1 | d5:1 f#5:1 a5:2 | b5:4 | a5:3 f#5:1 | e5:1 f#5:1 d5:2 | d5:1 e5:3 | -:4'; s.play(piano, T1, 0, .56, .1, .36); s.play(cello, T1, 32, .56, -.05, .42, up=-12); s.play(piano, T1, 32, .30, .2, .36, up=12)
    s.play(strings, 'f#5:1.5 e5:.5 d5:2 | c#5:3 a4:1 | b4:1.5 c#5:.5 d5:2 | a4:4 | g5:1.5 f#5:.5 e5:2 | d5:1 f#5:1 b5:2 | a5:3 g5:1 | e5:4 | d5:8', 64, .50, .05, .45, a=.12); Harmony(s, B + ' D D', 4).hold(choir, 62, .20, 64, vel=.4, vowel='o', spread=.9, stem=1); s.play(flute, '-:32 -:1 a5:1 d6:2 | c#6:3 a5:1 | b5:1 d6:1 f#6:2 | g6:2 f#6:2 | f#6:3 d6:1 | b5:1 d6:1 e6:2 | b5:2 d6:2 | e6:4', 0, .30, .25, .55, 1); s.play(strings, 'f#4:4 e4:4 d4:4 d4:4 a4:4 g4:4 b4:4 a4:4', 0, .26, .3, .5, 1, a=.6)
    s.put(cymbal(.5, s.rng, 2.), 64, .28, .1, .5); s.put(swell(4 * s.beat, s.rng), 60, .35, 0, .5); s.play(musicbox, 'a5:1 d6:1 e6:2 | f#6:4', 96, .34, .2, .6, up=0); return s.done(-19.)
def play():
    s = Song(138, 128, 10, swing=.05); a = Harmony(s, 'C A7 Dm G7 C A7 Dm G7', 4); b = Harmony(s, 'F Fm C A7 Dm G7 C G7', 4); MA = 'g5:.5 e5:.5 c5:.5 e5:.5 g5:1 a5:1 | g5:.5 e5:.5 c#5:.5 e5:.5 g5:2 | f5:.5 a5:.5 d6:.5 a5:.5 f5:1 a5:1 | b5:.5 a5:.5 g5:.5 f5:.5 d5:2 | e5:.5 g5:.5 c6:.5 g5:.5 e6:1 d6:1 | c#6:.5 a5:.5 g5:.5 a5:.5 e5:2 | f5:.5 e5:.5 d5:.5 a5:.5 b5:1 d6:1 | c6:2 -:2'; MB = 'a5:1.5 c6:.5 f6:1 c6:1 | ab5:1.5 c6:.5 f6:2 | e6:1 g6:.5 e6:.5 c6:1 g5:1 | a5:3 -:1 | d6:1 c6:.5 a5:.5 f5:1 a5:1 | b5:1 a5:.5 g5:.5 f5:1 d5:1 | e5:.5 g5:.5 c6:1 b5:1 c6:1 | d6:2 g5:2'
    for at, h in ((0, a), (32, a), (64, b), (96, a)): h.low(pizz, 'R:1 -:1 5:1 -:1', .50, at); h.arp(pluck, '..3...3.', .5, 60, .34, at, -.35, .15, ring=.5, bright=.7); h.arp(accordion, '..3...3.', .5, 62, .20, at, .30, .15, ring=.45)
    s.play(clarinet, MA, 0, .40, .1, .22); s.play(marimba, MA, 32, .46, -.1, .22, up=0); s.play(clarinet, MA, 32, .22, .3, .22); s.play(whistle, MB, 64, .36, .1, .28); s.play(clarinet, MB, 64, .26, -.25, .25, up=-12); s.play(marimba, MA, 96, .42, -.2, .2); s.play(clarinet, MA, 96, .34, .15, .22)
    s.hit(shaker, 'x.xox.xo', 0, .26, .4, step=.5, repeat=32); s.hit(block, 'x.....x.', 0, .24, -.4, step=.5, repeat=32); s.hit(kick, 'X...x...', 0, .5, 0, stem=1, step=.5, repeat=32); s.hit(snare, '..x...x.', 0, .26, 0, stem=1, step=.5, repeat=32); s.hit(tamb, '..x...x.', 0, .3, .25, stem=1, step=.5, repeat=32); s.hit(triangle, 'x...............', 0, .3, -.3, .3, 1, step=.5, repeat=16)
    return s.done(-18.)
SONGS = dict(home=home, night=night, walk=walk, field=field, camp=camp, battle=battle, boss=boss, meet=meet, truth=truth, play=play)
if __name__ == '__main__':
    out = pathlib.Path(sys.argv[1]); out.mkdir(parents=True, exist_ok=True)
    for n in (sys.argv[2:] or SONGS):
        y = SONGS[n](); w = tempfile.mktemp('.wav'); wav.write(w, SR, (y.T * 32767).astype(np.int16)); subprocess.run(['ffmpeg', '-y', '-loglevel', 'error', '-i', w, '-af', 'pan=quad|c0=c0|c1=c1|c2=c2|c3=c3', '-c:a', 'libvorbis', '-q:a', '3.2', '-map_metadata', '-1', str(out / f'buddy_music_{n}.ogg')], check=True); subprocess.run(['ffmpeg', '-y', '-loglevel', 'error', '-i', w, '-af', 'pan=stereo|c0=c0+c2|c1=c1+c3', '-c:a', 'libmp3lame', '-b:a', '160k', str(out / f'{n}.mp3')], check=True)
        m = y[:2] + y[2:]; print(n, '%.1f s' % (y.shape[1] / SR), 'peak %.2f' % np.abs(m).max(), 'rms %.3f / %.3f' % tuple(np.sqrt((y[i:i + 2] ** 2).mean()) for i in (0, 2)), (out / f'buddy_music_{n}.ogg').stat().st_size // 1024, 'KB', 'seam %.3f' % np.abs(m[:, 0] - m[:, -1]).max(), flush=True); pathlib.Path(w).unlink()

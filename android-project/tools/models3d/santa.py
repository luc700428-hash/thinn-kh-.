"""Christmas Eve: a reindeer that runs, the sleigh, and Santa on it. Forward is +z."""
from kit import *
from things import torus
def tube(p, r0, r1=None, c='#e9b949', seg=8, sub=4, **k):
    r1 = r0 if r1 is None else r1; n = len(p); return loft([(*q, lerp(r0, r1, i / (n - 1)), lerp(r0, r1, i / (n - 1))) for i, q in enumerate(p)], seg, sub).color(c).kind(**k)

def deer():
    s = Shape('deer'); s.bone('root', None, (0, 0, 0)); s.bone('body', 'root', (0, 1.02, 0)); s.bone('neck', 'body', (0, 1.10, .40)); s.bone('head', 'neck', (0, 1.58, .62)); s.bone('tail', 'body', (0, 1.14, -.56))
    for x, n in ((1, 'L'), (-1, 'R')):
        s.bone('foreU' + n, 'body', (.14 * x, .92, .36)); s.bone('foreD' + n, 'foreU' + n, (.14 * x, .50, .38)); s.bone('hindU' + n, 'body', (.15 * x, .96, -.40)); s.bone('hindD' + n, 'hindU' + n, (.15 * x, .54, -.54))
    B, N, H = s.i('body'), s.i('neck'), s.i('head')
    P = [('s', (0, 1.03, .30), (.225, .270, .270), B), ('s', (0, 1.02, .0), (.205, .235, .34), B), ('s', (0, 1.06, -.36), (.225, .255, .270), B), ('c', (0, 1.12, .42), (0, 1.52, .60), .165, .105, N), ('s', (0, 1.00, .50), (.14, .19, .12), N), ('s', (0, 1.63, .645), (.118, .122, .135), H), ('c', (0, 1.60, .72), (0, 1.545, .915), .088, .066, H)]
    for x, n in ((1, 'L'), (-1, 'R')):
        P += [('c', (.13 * x, .96, .34), (.14 * x, .52, .38), .105, .052, s.i('foreU' + n)), ('c', (.14 * x, .50, .38), (.14 * x, .11, .36), .049, .036, s.i('foreD' + n)), ('s', (.14 * x, .97, -.38), (.12, .20, .17), s.i('hindU' + n)), ('c', (.15 * x, .90, -.42), (.15 * x, .55, -.53), .100, .050, s.i('hindU' + n)), ('c', (.15 * x, .54, -.54), (.15 * x, .11, -.46), .046, .035, s.i('hindD' + n))]
    def fur(p, c):
        k = lerp(hexc('#7a4a2a'), hexc('#b57a48'), sstep(.55, 1.15, p[:, 1])[:, None]); belly = sstep(.92, .78, p[:, 1]) * sstep(.62, .74, p[:, 1]) * (np.abs(p[:, 2]) < .5); chest = sstep(.42, .56, p[:, 2]) * sstep(1.34, 1.12, p[:, 1]) * sstep(.78, .92, p[:, 1]); muzzle = sstep(.80, .90, p[:, 2]) * (p[:, 1] > 1.4); rump = sstep(-.52, -.60, p[:, 2]) * sstep(.86, 1.0, p[:, 1]); w = np.clip(belly * .5 + chest * .95 + muzzle * .75 + rump * .8, 0, 1)[:, None]
        return lerp(k, hexc('#f3e2c8'), w) * (1 + (vnoise(p * 14, 3) - .5)[:, None] * .10)
    s.add(clay(P, .05, 96).paint(fur))
    for x, n in ((1, 'L'), (-1, 'R')):
        s.add([ball((.050, .055, .062), (.14 * x, .062, .372), 8).color('#2e2019').bone(s.i('foreD' + n)), ball((.050, .055, .062), (.15 * x, .062, -.448), 8).color('#2e2019').bone(s.i('hindD' + n))])
        s.add(loft([(.095 * x, 1.70, .60, .034, .022), (.165 * x, 1.745, .575, .044, .022), (.250 * x, 1.765, .555, .008, .006)], 10, 3).grade(0, .09 * x, .25 * x, '#a8703f', '#7a4a2a').bone(H))
        s.add(ball((.022, .030, .026), (.092 * x, 1.648, .735), 8).color('#17100e').kind(out=.3).bone(H)); s.add(ball(.008, (.107 * x, 1.660, .748), 5).color('#ffffff').kind(mat=7, glow=.9, out=0).bone(H))
        A = [(.055 * x, 1.735, .610), (.110 * x, 1.900, .545), (.215 * x, 2.060, .500), (.250 * x, 2.260, .545), (.205 * x, 2.410, .620)]; s.add(tube(A, .024, .008, '#d9b98a', 8, 4).grade(1, 1.75, 2.4, '#8a6340', '#ecd6ac').bone(H))
        for a, b, c in (((.120 * x, 1.905, .545), (.125 * x, 2.010, .640), (.110 * x, 2.090, .715)), ((.222 * x, 2.075, .505), (.330 * x, 2.165, .500), (.385 * x, 2.290, .520)), ((.250 * x, 2.225, .535), (.315 * x, 2.330, .585), (.325 * x, 2.430, .640))): s.add(tube([a, b, c], .017, .005, '#e3c796', 7, 3).bone(H))
    s.add(ball((.036, .032, .030), (0, 1.575, .978), 9).color('#241512').kind(mat=3).bone(H), 'black'); s.add(ball((.052, .050, .046), (0, 1.578, .985), 12).color('#ff2a1c').kind(mat=7, glow=1).bone(H), 'red')
    s.add(loft([(0, 1.16, -.56, .040, .036), (0, 1.20, -.65, .060, .045), (0, 1.14, -.75, .012, .012)], 10, 3).color('#f6e8d2').bone(s.i('tail')))
    # The harness: a red collar with bells, a strap round the middle, a small blanket with gold.
    s.add(torus((0, 1.12, .455), .178, .030, 10, 30, (62, 0, 0)).color('#d32f2f').bone(N)); s.add(torus((0, 1.02, .02), .218, .020, 8, 34, (90, 0, 0)).mapx(lambda q: q * V(1, 1.10, 1) - V(0, .10, 0)).color('#d32f2f').bone(B))
    for a in (-55, -20, 20, 55): r = np.radians(a); s.add(ball(.034, (np.sin(r) * .195, 1.13 - np.cos(r) * .165, .455 + np.cos(r) * .088), 8).color('#ffd25a').kind(mat=3).bone(N))
    s.add(sheet(lambda u, v: (np.sin((u - .5) * 2.7) * (.232), 1.035 + np.cos((u - .5) * 2.7) * .262, -.21 + v * .36), 22, 6, True, .012).paint(lambda p, c: np.where(((np.abs(p[:, 2] + .03) > .15) | (p[:, 1] < 1.135))[:, None], hexc('#f2c14e'), hexc('#c62828'))).bone(B))
    s.anchor('nose', 'head', (0, 1.578, .985)); s.anchor('back', 'body', (0, 1.28, 0)); return s.shade(.55, .30, 32)

def sleigh():
    s = Shape('sleigh'); s.bone('root', None, (0, 0, 0)); s.bone('santa', 'root', (0, 1.0, .10)); s.bone('head', 'santa', (0, 1.74, .13)); s.bone('hat', 'head', (0, 1.98, .10)); s.bone('armR', 'santa', (-.33, 1.58, .13)); s.bone('foreR', 'armR', (-.55, 1.42, .30)); s.bone('armL', 'santa', (.33, 1.58, .13)); s.bone('foreL', 'armL', (.46, 1.32, .36)); R0 = 0
    # The body: a deep curled shell, higher at the back, rolled over in front.
    top = [(-1.18, 1.52), (-1.02, 1.42), (-.70, 1.20), (-.20, 1.02), (.35, .98), (.80, 1.06), (1.12, 1.26), (1.28, 1.46)]; bot = [(-1.10, .66), (-.98, .50), (-.70, .42), (-.20, .40), (.35, .41), (.80, .48), (1.10, .68), (1.27, .96)]
    rings = [(0, (t[1] + b[1]) / 2, (t[0] + b[0]) / 2, w, (t[1] - b[1]) / 2) for t, b, w in zip(top, bot, (.46, .54, .60, .62, .61, .56, .47, .38))]
    s.add(loft(rings, 40, 5, exp=3.4, up=(0, 1, 0), caps=(1, 1), cap=.25).paint(lambda p, c: lerp(hexc('#8f1420'), hexc('#e23434'), sstep(.42, 1.25, p[:, 1])[:, None])).kind(mat=3).bone(R0))
    s.add(loft([(0, 1.42 + .10 * np.sin(a), 1.28 + .10 * np.cos(a), .39, .035) for a in np.linspace(-1.2, 3.4, 9)], 16, 3, exp=3).color('#c9252c').kind(mat=3).bone(R0))
    for x in (1, -1):
        s.add(tube([(.45 * x, t[1] + .005, t[0]) if i == 0 else (w * .97 * x, t[1] + .005, t[0]) for i, (t, w) in enumerate(zip(top, (.46, .54, .60, .62, .61, .56, .47, .38)))], .036, None, '#ffcf5a', 9, 5, mat=3).bone(R0))
        # A golden scroll on the side.
        c = V(.615 * x, .76, .05); q = [c + V(.012 * x * (1 - i / 26), .19 * (1 - i / 30) * np.sin(i * .36), (.36 - i * .011) * np.cos(i * .36) * (1 if i < 14 else .8)) for i in range(24)]; s.add(tube([tuple(k) for k in q], .017, .009, '#ffcf5a', 7, 2, mat=3).bone(R0))
        for z, r in ((-.62, .040), (.62, .040)): s.add(ball((.018, r, r), (.605 * x, .78, z), 8).color('#ffe08a').kind(mat=3).bone(R0))
        run = [(.50 * x, .34, -1.46), (.50 * x, .16, -1.34), (.50 * x, .075, -1.05), (.50 * x, .070, -.30), (.50 * x, .070, .60), (.50 * x, .085, 1.22), (.50 * x, .20, 1.62), (.50 * x, .46, 1.82), (.50 * x, .72, 1.76), (.50 * x, .80, 1.60), (.50 * x, .70, 1.50)]
        s.add(tube(run, .040, .026, '#ffcf5a', 10, 5, mat=3).bone(R0))
        for z in (-.78, .0, .74): s.add(tube([(.50 * x, .08, z), (.52 * x, .26, z + .05), (.44 * x, .44, z)], .026, .032, '#e8b03e', 8, 4, mat=3).bone(R0))
        s.add(tube([(.50 * x, .20, 1.62), (.42 * x, .50, 1.36), (.36 * x, .84, 1.22)], .022, .022, '#e8b03e', 8, 3, mat=3).bone(R0))
    for z in (-.78, .74): s.add(tube([(-.50, .10, z), (.50, .10, z)], .022, None, '#e8b03e', 8, 2, mat=3).bone(R0))
    for x in (1, -1):   # lanterns in front
        L = V(.42 * x, 1.30, 1.18); s.add(lathe([(.0, .09), (.045, .07), (.05, .055), (.0, .05)], 10, 1).color('#e8b03e').kind(mat=3).move(*L).bone(R0)); s.add(ball((.045, .060, .045), tuple(L), 9).color('#ffe7a0').kind(mat=7, glow=1).bone(R0))
    # The seat, and the sack with what is in it.
    s.add(ball((.50, .12, .20), (0, 1.03, .10), 14).color('#5a1018').bone(R0)); s.add(loft([(0, 1.02, -.12, .50, .07), (0, 1.32, -.16, .46, .07), (0, 1.52, -.20, .30, .05)], 18, 3, exp=3, up=(0, 0, 1)).color('#7a1620').bone(R0))
    s.add(clay([('s', (0, 1.28, -.66), (.47, .42, .40), 0), ('s', (.10, 1.62, -.62), (.36, .30, .31), 0), ('s', (-.14, 1.52, -.72), (.32, .30, .28), 0), ('s', (.04, 1.86, -.64), (.20, .13, .19), 0)], .06, 60, grain=lambda P: .010 * np.sin(np.arctan2(P[..., 0], P[..., 2] + .66) * 13 + P[..., 1] * 5)).grade(1, 1.0, 1.9, '#7a4a26', '#c98a4e'))
    s.add(torus((.05, 1.865, -.64), .165, .026, 8, 26).color('#ffcf5a').kind(mat=3).bone(R0))
    def gift(at, z, c, rb, turn): m = join([box(*z, (0, 0, 0), .02).color(c), box(z[0] * 1.03, z[1] * 1.03, z[2] * .20, (0, 0, 0), .004).color(rb), box(z[0] * .20, z[1] * 1.03, z[2] * 1.03, (0, 0, 0), .004).color(rb)] + [ball((.05, .032, .028), (.045 * k, z[1] / 2 + .03, 0), 7).rot(0, 0, 0).color(rb) for k in (1, -1)]); return m.rot(*turn).move(*at).bone(R0)
    s.add([gift((.04, 2.04, -.64), (.24, .24, .24), '#2fa36b', '#ffe08a', (12, 24, 8)), gift((-.13, 1.99, -.58), (.17, .20, .17), '#3d7be0', '#ffffff', (-14, 50, 16)), gift((.21, 1.97, -.56), (.17, .19, .16), '#f2f2f2', '#d62f36', (10, -20, -18)), gift((.30, 1.30, -1.0), (.26, .24, .24), '#8a4fd0', '#ffd25a', (0, 20, -8)), gift((-.30, 1.28, -.98), (.28, .26, .24), '#e8504a', '#ffffff', (0, -14, 6)), gift((-.40, 1.27, -.42), (.20, .26, .20), '#2fa36b', '#ffd25a', (0, 12, 10)), gift((.42, 1.25, -.40), (.20, .22, .20), '#f0a52e', '#ffffff', (4, -8, -8))])
    # Santa.
    S, H = s.i('santa'), s.i('head'); red = '#dc2b2f'
    s.add(clay([('s', (0, 1.22, .12), (.37, .32, .34), S), ('s', (0, 1.52, .10), (.31, .26, .25), S)], .08, 54).grade(1, 1.0, 1.7, '#b81f27', '#e8393c').bone(S)); s.add(torus((0, 1.20, .12), .352, .050, 9, 36).mapx(lambda q: q * V(1.03, 1, .97)).color('#1d1513').bone(S)); s.add(box(.16, .13, .05, (0, 1.20, .475), .015).color('#ffcf5a').kind(mat=3).bone(S))
    s.add(tube([(0, 1.66, .335), (0, 1.45, .400), (0, 1.30, .455)], .050, .055, '#ffffff', 10, 3).noise(.006, 30).bone(S)); s.add(torus((0, 1.68, .11), .205, .060, 10, 30).noise(.010, 26).color('#ffffff').bone(S))
    for x in (1, -1): s.add(clay([('c', (.16 * x, 1.08, .24), (.19 * x, 1.06, .56), .135, .105, S), ('c', (.19 * x, 1.05, .58), (.19 * x, .78, .66), .105, .090, S)], .05, 30).color(red).bone(S)); s.add(ball((.10, .09, .15), (.19 * x, .72, .72), 10).color('#1d1513').bone(S)); s.add(torus((.19 * x, .84, .645), .095, .040, 8, 20).noise(.006, 30).color('#ffffff').bone(S))
    for x, n in ((1, 'L'), (-1, 'R')):
        A, F = s.i('arm' + n), s.i('fore' + n); a = V(.31 * x, 1.58, .13); e = s.at('fore' + n); h = V(.30, 1.28, .66) if x > 0 else V(-.68, 1.66, .42)
        s.add(clay([('c', tuple(a), tuple(e), .125, .100, A), ('c', tuple(e), tuple(lerp(e, h, .72)), .098, .088, F)], .05, 34).color(red)); w = lerp(e, h, .80); s.add(ball((.098, .085, .098), tuple(w), 9).noise(.008, 30).color('#ffffff').bone(F)); s.add(ball((.078, .080, .085), tuple(h), 10).color('#2f7d4f').bone(F)); s.add(ball((.032, .048, .034), tuple(h + V(-.055 * x, .045, .02)), 6).color('#2f7d4f').bone(F)); s.anchor('hand' + n, 'fore' + n, tuple(h))
    s.add(ball((.175, .185, .172), (0, 1.88, .15), 18).grade(1, 1.74, 2.0, '#f2b08c', '#f9c9a6').kind(mat=1).bone(H)); s.add(ball((.042, .038, .040), (0, 1.865, .335), 9).color('#ee8a72').kind(mat=1).bone(H))
    for x in (1, -1):
        s.add(ball((.020, .028, .012), (.062 * x, 1.925, .306), 8).color('#20140f').kind(out=0).bone(H)); s.add(ball(.0075, (.068 * x, 1.936, .318), 5).color('#ffffff').kind(mat=7, glow=.8, out=0).bone(H)); s.add(ball((.036, .024, .012), (.105 * x, 1.862, .290), 7).color('#f58d7c').kind(mat=1, out=0).bone(H)); s.add(loft([(.030 * x, 1.970, .312, .014, .012), (.070 * x, 1.990, .304, .019, .014), (.115 * x, 1.970, .275, .006, .006)], 8, 3).color('#ffffff').kind(out=.4).bone(H)); s.add(loft([(.004 * x, 1.828, .335, .030, .026), (.070 * x, 1.812, .325, .034, .028), (.150 * x, 1.840, .268, .010, .010)], 10, 3).color('#ffffff').bone(H)); s.add(ball((.030, .045, .030), (.172 * x, 1.89, .14), 7).color('#f2b08c').kind(mat=1).bone(H))
    s.add(clay([('s', (0, 1.76, .215), (.165, .115, .105), H), ('s', (0, 1.64, .285), (.150, .135, .085), H), ('s', (0, 1.50, .345), (.090, .110, .060), H), ('s', (.13, 1.80, .13), (.055, .12, .10), H), ('s', (-.13, 1.80, .13), (.055, .12, .10), H)], .04, 60, grain=lambda P: .006 * np.sin(P[..., 0] * 85 + np.sin(P[..., 1] * 22) * 2)).color('#ffffff'))
    T = s.i('hat'); bend = lambda P: P + np.stack([0 * P[:, 0], -.16 * sstep(.14, .40, P[:, 1]), -.24 * sstep(.05, .40, P[:, 1]) ** 1.3], 1)
    s.add(lathe([(.182, -.02), (.168, .08), (.115, .22), (.050, .36), (.0, .41)], 28, 4).mapx(bend).color(red).move(0, 2.00, .13).bone(T)); s.add(torus((0, 1.985, .135), .180, .046, 11, 32).noise(.008, 34).color('#ffffff').bone(T)); s.add(ball(.062, (0, 2.225, -.125), 10).noise(.010, 34).color('#ffffff').bone(T))
    # Reins and traces to the team: four pairs and the one in front.
    for x in (1, -1):
        s.add(tube([(.28 * x if x > 0 else -.20, 1.28, .68), (.20 * x, 1.32, 1.5), (.20 * x, 1.30, 3.2), (.20 * x, 1.28, 5.4), (.19 * x, 1.26, 8.0), (.17 * x, 1.24, 10.3)], .010, None, '#e2b04a', 6, 4).kind(out=.4).bone(R0), 'reins')
        s.add(tube([(.36 * x, .52, 1.2), (.08 * x, .92, 2.2), (.03 * x, 1.00, 5.0), (.02 * x, 1.00, 9.4)], .014, None, '#a8232c', 6, 4).kind(out=.4).bone(R0), 'reins')
    for z in (2.95, 4.75, 6.55, 8.35): s.add(tube([(-.44, 1.00, z), (0, .98, z - .05), (.44, 1.00, z)], .013, None, '#a8232c', 6, 3).kind(out=.4).bone(R0), 'reins')
    s.anchor('sack', None, (0, 1.9, -.64)); return s.shade(.60, .30, 32, only=lambda m: m.part != 'reins')
def pole():
    """Home: a snowed-in workshop with light in its windows, firs, the striped pole and parcels waiting. A lane is left free along z."""
    s = Shape('pole'); s.bone('root', None, (0, 0, 0)); snow = '#f3f8ff'; R = RNG(8); A = lambda m, part=None: s.add([q.bone(0) for q in (m if isinstance(m, list) else [m])])
    A(ball((1, 1, 1), (0, 0, 0), 30).mapx(lambda P: np.stack([P[:, 0] * 13, np.maximum(P[:, 1], -.4) * .22 - .16 + (vnoise(P * 5, 3) - .5) * .16 * (np.abs(P[:, 0] * 13) > 2.0), P[:, 2] * 15 + 3], 1)).color(snow).kind(out=0))
    def fir(x, z, h):
        A(loft([(x, 0, z, .12 * h, .12 * h), (x, .5 * h, z, .09 * h, .09 * h)], 8, 2).color('#5b3a22'))
        for i in range(4): r = h * (.62 - .14 * i); y = h * (.36 + .42 * i); A(lathe([(r, 0), (r * .60, .22 * h), (r * .16, .56 * h), (.0, .64 * h)], 14, 2).mapx(lambda P, r=r: P + np.stack([0 * P[:, 0], -.10 * h * (np.hypot(P[:, 0], P[:, 2]) / r) ** 2 * (1 + .5 * np.sin(np.arctan2(P[:, 0], P[:, 2]) * 7)), 0 * P[:, 0]], 1)).move(x, y, z).paint(lambda P, c, y=y: lerp(hexc('#1f5a44'), hexc(snow), (sstep(.16, .40, (P[:, 1] - y) / h) * .55 + .45 * (vnoise(P * 7, 5) > .52))[:, None])))
        A(ball(.045 * h, (x, h * 2.28, z), 6).color('#ffe08a').kind(mat=7, glow=1))
        for i in range(9): a = i * 2.4; y = h * (.55 + .16 * i); q = h * max(.10, .60 - .075 * i); A(ball(.034 * h, (x + np.sin(a) * q, y, z + np.cos(a) * q), 5).color(('#ff5a4a', '#ffd34d', '#6fd0ff', '#8fe36b')[i % 4]).kind(mat=7, glow=1, out=0))
    for x, z, h in ((-7.6, 6.5, 1.25), (-8.4, 1.0, 1.05), (4.4, 7.5, 1.35), (6.2, 3.6, 1.15), (5.6, -2.8, 1.0), (-6.4, -4.4, 1.1), (3.6, 13.5, 1.3), (-4.2, 14.5, 1.4), (8.2, 9.8, 1.2)): fir(x, z, h)
    def hut(x, z, w, h, d, turn, wall, door=True):
        m = [box(w, h, d, (0, h / 2, 0), .06).paint(lambda P, c: hexc(wall) * (.86 + .14 * (np.sin(P[:, 1] * 22) > 0))[:, None])]; e = .34
        m.append(Mesh([(-w / 2 - e, h - .12, -d / 2 - e), (w / 2 + e, h - .12, -d / 2 - e), (0, h + w * .62, -d / 2 - e), (-w / 2 - e, h - .12, d / 2 + e), (w / 2 + e, h - .12, d / 2 + e), (0, h + w * .62, d / 2 + e)], [(0, 2, 1), (3, 4, 5), (0, 3, 5), (0, 5, 2), (1, 2, 5), (1, 5, 4), (0, 1, 4), (0, 4, 3)]).color('#8c3a2c').kind(crease=30))
        for k in (1, -1): m.append(loft([(k * (w / 2 + e + .02), h - .02, -d / 2 - e, .20, .14), (k * (w / 2 + e + .02), h - .02, d / 2 + e, .20, .14)], 10, 2, up=(0, 1, 0)).color(snow)); m.append(loft([(k * (w / 4 + e / 2), h + w * .31, -d / 2 - e, .16, w * .42), (k * (w / 4 + e / 2), h + w * .31, d / 2 + e, .16, w * .42)], 14, 2, exp=3, up=(k * .62, .5, 0)).color(snow))
        m.append(loft([(0, h + w * .64, -d / 2 - e - .05, .22, .18), (0, h + w * .64, d / 2 + e + .05, .22, .18)], 10, 2, up=(0, 1, 0)).color(snow)); m += [box(.36, 1.1, .36, (w * .24, h + w * .52, -d * .2), .03).color('#8d5a48'), ball((.26, .12, .26), (w * .24, h + w * .52 + .58, -d * .2), 8).color(snow)]
        f = d / 2 + .02
        if door: m += [box(.78, 1.25, .08, (0, .66, f), .03).color('#2f7d4f'), torus((0, .92, f + .09), .17, .05, 8, 18, (90, 0, 0)).color('#2fa36b'), ball(.05, (.27, .64, f + .07), 6).color('#ffd25a').kind(mat=3)]
        for q in ((-w * .33, .95), (w * .33, .95)): m += [box(.56, .56, .05, (q[0], q[1], f), .02).color('#ffdf8a').kind(mat=7, glow=.95, out=.3), box(.60, .06, .09, (q[0], q[1], f), .01).color('#f4efe6'), box(.06, .60, .09, (q[0], q[1], f), .01).color('#f4efe6'), box(.72, .10, .16, (q[0], q[1] - .34, f), .03).color(snow)]
        for q in (-.25, .25): m += [box(.05, .52, .52, (w / 2 + .01, .95, q * d), .02).color('#ffdf8a').kind(mat=7, glow=.9, out=.3), box(.05, .52, .52, (-w / 2 - .01, .95, q * d), .02).color('#ffdf8a').kind(mat=7, glow=.9, out=.3)]
        for i in range(9): u = i / 8 * 2 - 1; m.append(ball(.055, (u * (w / 2 + e * .9), h + w * .60 - abs(u) * w * .70 - .02, f + e), 5).color(('#ff5a4a', '#ffd34d', '#6fd0ff', '#8fe36b')[i % 4]).kind(mat=7, glow=1, out=0))
        A([q.rot(0, turn, 0).move(x, 0, z) for q in m])
    hut(-4.6, 4.2, 3.0, 1.75, 2.8, 62, '#b5673c'); hut(-4.0, 9.8, 2.2, 1.45, 2.2, 74, '#a04a3a', True); hut(4.9, 11.0, 2.4, 1.5, 2.4, -62, '#7a5a8c', True)
    pl = lathe([(.15, 0), (.15, 3.0)], 18, 60).paint(lambda P, c: np.where((np.sin(np.arctan2(P[:, 0], P[:, 2]) + P[:, 1] * 5.2) > 0)[:, None], hexc('#e2342f'), hexc('#ffffff'))); A([pl.move(2.2, 0, 1.4), ball(.32, (2.2, 3.25, 1.4), 12).color('#ffd25a').kind(mat=3), ball((.42, .20, .42), (2.2, .06, 1.4), 9).color(snow)])
    for x, z, c, q, k in ((1.9, -1.3, '#2fa36b', '#ffd25a', .5), (2.5, -.9, '#e8504a', '#ffffff', .42), (2.1, -.95, '#3d7be0', '#ffffff', .34), (-1.9, .4, '#8a4fd0', '#ffd25a', .46), (-2.3, -.2, '#f0a52e', '#c62828', .40)): A([box(k, k, k, (0, k / 2, 0), .02).color(c).rot(0, x * 40, 0).move(x, 0, z), box(k * 1.03, k * 1.03, k * .2, (0, k / 2, 0), .004).color(q).rot(0, x * 40, 0).move(x, 0, z), box(k * .2, k * 1.03, k * 1.03, (0, k / 2, 0), .004).color(q).rot(0, x * 40, 0).move(x, 0, z)])
    return s.shade(.55, .5, 24)
def build():
    import kit; kit.QUALITY = .55; d = deer(); kit.QUALITY = .66; q = sleigh(); kit.QUALITY = .5; return [d, q, pole()]
if __name__ == '__main__': import sys; pack(build(), sys.argv[1] if len(sys.argv) > 1 else '/tmp/santa.t3d')

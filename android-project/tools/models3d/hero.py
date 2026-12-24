"""旅人 (the traveller): an original young adventurer in a linen shirt, tunic, scarf and boots; fourteen fringes, eight sides and twenty-two backs of hair, a girl's tunic and a boy's coat, ears, horns and tails."""
from kit import *
SKIN, HAIR, CLOTH, TRIM, HIDE, SHIRT, SCARF, STEEL, PANTS, BOOTS, GEM = range(1, 12)
HC = V(0, 1.300, -.004)                       # middle of the head
def skeleton(s):
    s.bone('root', None, (0, 0, 0)); s.bone('hips', 'root', (0, .74, 0)); s.bone('spine', 'hips', (0, .83, 0)); s.bone('chest', 'spine', (0, .94, 0)); s.bone('neck', 'chest', (0, 1.095, -.006)); s.bone('head', 'neck', (0, 1.145, -.002))
    for n, x in (('L', 1), ('R', -1)): s.bone('arm' + n, 'chest', (.128 * x, 1.050, 0)); s.bone('fore' + n, 'arm' + n, (.128 * x, .885, 0)); s.bone('hand' + n, 'fore' + n, (.128 * x, .730, 0))
    for n, x in (('L', 1), ('R', -1)): s.bone('leg' + n, 'hips', (.060 * x, .720, 0)); s.bone('shin' + n, 'leg' + n, (.060 * x, .405, 0)); s.bone('foot' + n, 'shin' + n, (.060 * x, .085, -.006))
    s.bone('back1', 'head', (0, 1.300, -.150)); s.bone('back2', 'back1', (0, 1.130, -.175)); s.bone('back3', 'back2', (0, .950, -.185)); s.bone('sideL', 'head', (.135, 1.300, .02)); s.bone('sideR', 'head', (-.135, 1.300, .02)); s.bone('sideL2', 'sideL', (.150, 1.130, .01)); s.bone('sideR2', 'sideR', (-.150, 1.130, .01))
    s.bone('cape1', 'chest', (0, 1.045, -.075)); s.bone('cape2', 'cape1', (0, .880, -.110)); s.bone('cape3', 'cape2', (0, .700, -.135)); s.bone('cape4', 'cape3', (0, .540, -.150)); s.bone('tail1', 'chest', (.045, 1.060, -.085)); s.bone('tail2', 'tail1', (.055, .930, -.125)); s.bone('skirtF', 'hips', (0, .770, .055)); s.bone('skirtB', 'hips', (0, .770, -.055))

def head_shape(u):
    x, y, z = u.T; t = np.clip(-y, 0, 1); up = np.clip(y, 0, 1); w = 1 - .47 * t ** 1.9 + .035 * np.exp(-((y + .28) / .22) ** 2); front = np.clip(z, 0, 1)
    X = x * .1455 * w * (1 + .03 * up); Y = np.where(y > 0, y * .168, y * .166 * (1 - .05 * np.clip(-z, 0, 1) * t)); Z = z * .150 * (1 - .42 * t ** 1.6) * np.where(z > 0, .955, 1.03) + .058 * t ** 1.7
    Y += np.where(z < 0, .060 * t ** 1.2 * np.clip(-z, 0, 1), 0)                 # the back of the head rises to the neck
    Z += .0125 * np.exp(-((x / .085) ** 2 + ((y + .30) / .085) ** 2)) * (front > 0) + .006 * np.exp(-((x / .06) ** 2 + ((y + .16) / .14) ** 2)) * (front > 0)   # a small nose
    Z += -.0045 * np.exp(-(((np.abs(x) - .42) / .20) ** 2 + ((y + .10) / .20) ** 2)) * (front > 0) + .0035 * np.exp(-(((np.abs(x) - .46) / .22) ** 2 + ((y + .52) / .18) ** 2)) * (front > 0)
    return np.stack([X, Y, Z], 1)
def scalp(az, el, r=1.):
    a, e = np.radians(az), np.radians(el); return HC + V(np.sin(a) * np.cos(e) * .1555 * r, np.sin(e) * .1770 * r, np.cos(a) * np.cos(e) * .1600 * r)
def head(s):
    m = ball(1, n=22); u = m.p.copy(); m.p = head_shape(u) + HC; n = m.normals(); sm = norm(np.stack([u[:, 0] * 1.05, u[:, 1] * .75, u[:, 2]], 1)); N = norm(n * .28 + sm * .72); m.uv = np.stack([.5 + (m.p[:, 0]) / .306, 1 - (m.p[:, 1] - 1.135) / .330], 1); m.color((1, 1, 1), SKIN); m.nfix = N; m.sfix = n
    f = u[m.t].mean(1); a = m.copy(); a.t = m.t[f[:, 2] > .12]; a.kind(mat=5, part='body'); b = m.copy(); b.t = m.t[f[:, 2] <= .12]; b.kind(mat=1, part='body'); b.uv[:] = 0; h = s.i('head')
    for q in (a, b): q.ao = np.clip(1 - .40 * sstep(-.62, -.95, u[:, 1]) * (u[:, 2] < .75), .5, 1); s.add(q.bone(h))
    for x in (1, -1):
        e = ball((.012, .026, .018), n=8).rot(0, x * 18, x * -10).move(x * .1435, 1.283, -.008).color((1, 1, 1), SKIN).kind(mat=1); i = ball((.007, .015, .010), n=6).rot(0, x * 18, x * -10).move(x * .1505, 1.284, -.002).color((.93, .72, .68), SKIN).kind(mat=1, out=0); s.add([e.bone(h), i.bone(h)], 'ear0')
    s.add(loft([(0, 1.045, -.010, .042, .038), (0, 1.09, -.008, .034, .033), (0, 1.150, -.004, .035, .036), (0, 1.185, .0, .040, .040)], 14, 3).color((.97, .90, .88), SKIN).kind(mat=1).chain([(0, 1.0, 0), (0, 1.095, 0), (0, 1.145, 0), (0, 1.25, 0)], [s.i('chest'), s.i('neck'), s.i('head')], .02))
def torso_weights(s, m): return m.chain([(0, .60, 0), (0, .83, 0), (0, .94, 0), (0, 1.095, 0), (0, 1.2, 0)], [s.i('hips'), s.i('spine'), s.i('chest'), s.i('neck')], [.0, .04, .04, .012, 0])
def leg_weights(s, m, side, top=.10): return m.chain([(.060 * side, .86, 0), (.060 * side, .720, 0), (.060 * side, .405, 0), (.060 * side, .085, 0), (.060 * side, -.05, 0)], [s.i('hips'), s.i('leg' + 'LR'[side < 0]), s.i('shin' + 'LR'[side < 0]), s.i('foot' + 'LR'[side < 0])], [0, .05, .045, .02, 0])
def arm_weights(s, m, side): n = 'LR'[side < 0]; x = .128 * side; return m.chain([(x * .55, 1.06, 0), (x, 1.052, 0), (x, .885, 0), (x, .730, 0), (x, .60, 0)], [s.i('chest'), s.i('arm' + n), s.i('fore' + n), s.i('hand' + n)], [0, .022, .030, .014, 0])
def hem(m, f): return m.mapx(f)

def body(s):
    # Shirt under everything
    shirt = loft([(0, .70, 0, .082, .062), (0, .76, 0, .084, .063), (0, .84, 0, .066, .053), (0, .92, 0, .076, .058), (0, 1.00, .002, .094, .064), (0, 1.045, 0, .098, .060), (0, 1.078, -.002, .078, .050), (0, 1.100, -.004, .044, .042)], 26, 4).color((1, 1, 1), SHIRT); s.add(torso_weights(s, shirt))
    for x in (1, -1):
        X = .128 * x; n = 'LR'[x < 0]
        # full sleeves, gathered above the elbow and again at the wrist
        def crumple(P, X=X, x=x): a = np.arctan2(P[:, 2], P[:, 0] - X); k = np.exp(-((P[:, 1] - .955) / .075) ** 2); r = 1 + .055 * np.sin(a * 5 + P[:, 1] * 34 + x) * k; Q = P.copy(); Q[:, 0] = X + (P[:, 0] - X) * r; Q[:, 2] = P[:, 2] * r; return Q
        up = loft([(X * .74, 1.076, 0, .030, .038), (X * .92, 1.066, 0, .042, .043), (X * 1.00, 1.025, 0, .049, .049), (X * 1.03, .970, 0, .053, .053), (X * 1.01, .918, 0, .047, .047), (X, .892, 0, .034, .034)], 20, 4).mapx(crumple).color((1, 1, 1), SHIRT); s.add(arm_weights(s, up, x))
        low = loft([(X, .905, 0, .033, .033), (X, .870, 0, .036, .036), (X, .825, 0, .033, .033)], 16, 3).color((.97, .97, 1), SHIRT); s.add(arm_weights(s, low, x))
        br = loft([(X, .845, 0, .036, .036), (X, .838, 0, .038, .038), (X, .800, 0, .035, .035), (X, .757, 0, .029, .029), (X, .750, 0, .030, .030)], 16, 2).color((1, 1, 1), HIDE); s.add(arm_weights(s, br, x))
        for y in (.822, .782): s.add(arm_weights(s, loft([(X, y - .005, 0, .0375, .0375), (X, y + .005, 0, .0378, .0378)], 16, 1).color((.72, .66, .60), HIDE).kind(out=.4), x))
        hand(s, x)
    # tunic
    def cut(P): Q = P.copy(); return Q
    tun = loft([(0, .775, 0, .0815, .064), (0, .84, 0, .0735, .0595), (0, .92, 0, .083, .064), (0, 1.00, .003, .1005, .071), (0, 1.040, .001, .1030, .066), (0, 1.066, -.001, .0905, .057), (0, 1.080, -.002, .072, .052)], 30, 4, caps=(0, 0)).color((1, 1, 1), CLOTH).grade(1, .78, 1.05, (.88, .88, .94), (1.04, 1.04, 1.0)); s.add(torso_weights(s, tun), 'her')
    s.add(torso_weights(s, loft([(0, 1.071, -.001, .0885, .058), (0, 1.080, -.002, .0755, .0545), (0, 1.0845, -.002, .0690, .0520)], 30, 2, caps=(0, 0)).color((1, 1, 1), TRIM)), 'her')
    # front lacing and a stitched edge
    for i in range(4): y = .905 + i * .034; z = .0655 + .0062 * sstep(.90, 1.0, y); s.add(torso_weights(s, loft([(-.016, y, z - .001, .0026, .0026), (0, y + .007, z + .0025, .0026, .0026), (.016, y + .014, z - .001, .0026, .0026)], 6, 2).color((1, 1, 1), TRIM).kind(out=.25)), 'her'); s.add(torso_weights(s, loft([(.016, y, z - .001, .0026, .0026), (0, y + .007, z + .0035, .0026, .0026), (-.016, y + .014, z - .001, .0026, .0026)], 6, 2).color((1, 1, 1), TRIM).kind(out=.25)), 'her')
    # skirt of the tunic, in folds, open below
    def sk(u, v, r=1.):
        a = u * 2 * np.pi; k = v ** .8; rx = lerp(.0795, .148, k); rz = lerp(.0625, .126, k); f = 1 + (.075 * np.cos(a * 9) + .03 * np.cos(a * 4 + 1)) * v ** 1.3; slit = np.exp(-(((a + np.pi) % (2 * np.pi) - np.pi) / .22) ** 2) * v; return (np.sin(a) * rx * f * r, .800 - .235 * v + .05 * slit + .010 * np.cos(a * 9) * v, np.cos(a) * rz * f * r)
    m = sheet(sk, 72, 9, True, .005).color((1, 1, 1), CLOTH).grade(1, .56, .80, (.96, .96, 1.0), (.90, .90, .95)); band = sheet(lambda u, v: sk(u, .88 + v * .125, 1.014), 72, 2, True, .004).color((1, 1, 1), TRIM)
    for q in (m, band):
        x, y, z = q.p.T; d = np.clip((.80 - y) / .235, 0, 1); side = sstep(-.035, .035, x); fr = sstep(-.03, .03, z); W = np.stack([1 - d * .80, d * .80 * side * .62, d * .80 * (1 - side) * .62, d * .80 * .38 * fr, d * .80 * .38 * (1 - fr)], 1); s.add(q.weights(W, [s.i('hips'), s.i('legL'), s.i('legR'), s.i('skirtF'), s.i('skirtB')]), 'her')
    # belt, buckle, pouch
    s.add(torso_weights(s, loft([(0, .788, 0, .0850, .0675), (0, .790, 0, .0870, .0695), (0, .816, 0, .0830, .0670), (0, .818, 0, .0810, .0650)], 30, 1, caps=(0, 0)).color((.86, .80, .76), HIDE)))
    b = join([box(.034, .030, .007, bevel=.002), box(.020, .016, .009, bevel=.001).color((.35, .25, .2))]).move(0, .803, .0705).kind(mat=3, pal=STEEL); s.add(b.bone(s.i('hips'))); p = join([box(.046, .048, .026, bevel=.008), box(.050, .022, .030, (0, .015, .001), .006).color((.80, .74, .70)), ball(.005, (0, .006, .017), 5).kind(mat=3).color((1.2, 1.0, .5))]).kind(pal=HIDE).rot(0, 62, 0).move(.083, .770, .036); s.add(p.bone(s.i('hips')))
    # trousers and boots
    for x in (1, -1):
        X = .060 * x; n = 'LR'[x < 0]; t = loft([(X * .85, .780, 0, .056, .060), (X * .95, .725, 0, .060, .062), (X, .640, .002, .056, .058), (X, .540, .004, .050, .052), (X, .440, .006, .046, .047), (X, .365, .000, .042, .043), (X, .325, -.002, .038, .040)], 20, 4).color((1, 1, 1), PANTS); s.add(leg_weights(s, t, x))
        sh = loft([(X, .100, -.006, .035, .038), (X, .165, -.008, .037, .040), (X, .255, -.010, .044, .047), (X, .325, -.006, .047, .049), (X, .352, -.004, .049, .051)], 20, 4, caps=(0, 0)).color((1, 1, 1), BOOTS).grade(1, .08, .34, (.80, .78, .78), (1.05, 1.05, 1.05)); cu = loft([(X, .322, -.005, .0515, .0535), (X, .326, -.005, .0555, .0575), (X, .358, -.003, .0580, .0600), (X, .372, -.003, .0560, .0580), (X, .368, -.003, .0480, .0500)], 20, 3, caps=(0, 0)).color((1.12, 1.08, 1.02), BOOTS)
        ft = loft([(X, .040, -.052, .022, .026), (X, .052, -.035, .034, .044), (X, .052, .000, .036, .048), (X, .043, .040, .038, .038), (X, .036, .078, .037, .031), (X, .031, .106, .025, .023)], 18, 4, up=(0, 1, 0)).color((.92, .90, .90), BOOTS); so = loft([(X, .008, -.060, .024, .009), (X, .008, -.030, .037, .010), (X, .008, .040, .041, .010), (X, .008, .085, .038, .010), (X, .009, .114, .020, .009)], 14, 3, up=(0, 1, 0), exp=3).color((.45, .38, .36), BOOTS); st = loft([(X, .098, -.008, .0385, .0415), (X, .112, -.008, .0385, .0415)], 18, 1, caps=(0, 0)).color((.62, .55, .52), BOOTS)
        for q in (sh, cu, ft, so, st): s.add(leg_weights(s, q, x))
        s.add(box(.013, .016, .006, bevel=.002).move(X + x * .038, .105, -.004).rot(0, 0, 0).kind(mat=3, pal=STEEL).bone(s.i('shin' + n)))
def hand(s, x):
    n = 'LR'[x < 0]; X = .128 * x; h = s.i('hand' + n); Q = [loft([(0, .012, 0, .021, .017), (0, -.004, 0, .024, .018), (0, -.028, .001, .027, .018), (0, -.047, .002, .025, .017)], 14, 3)]
    # fingers half closed, as round a handle
    for i, z in enumerate((-.0185, -.0062, .0062, .0185)): l = (.86, 1., .98, .86)[i]; Q.append(loft([(-x * .006, -.044, z, .0074, .0072), (-x * .007, -.060 * l - .004, z, .0072, .0070), (-x * .018, -.071 * l - .003, z, .0068, .0066), (-x * .029, -.064 * l, z * .96, .0060, .0058)], 8, 3))
    Q.append(loft([(-x * .006, -.010, .018, .0085, .0085), (-x * .013, -.026, .027, .0080, .0080), (-x * .022, -.041, .023, .0068, .0068)], 8, 3)); m = join(Q).move(X, .730, 0).color((1, 1, 1), SKIN).kind(mat=1); s.add(m.bone(h)); s.anchor('grip' + n, 'hand' + n, (X - x * .017, .730 - .052, .002))
def his(s):
    """What a boy wears instead of the tunic: a straight coat to the hip, wider at the shoulders, a strap across the chest, a stronger neck."""
    s.add(loft([(0, 1.045, -.010, .050, .044), (0, 1.09, -.008, .0430, .0410), (0, 1.140, -.004, .0425, .0420), (0, 1.170, .0, .043, .041)], 16, 3).color((.97, .90, .88), SKIN).kind(mat=1).chain([(0, 1.0, 0), (0, 1.095, 0), (0, 1.145, 0), (0, 1.25, 0)], [s.i('chest'), s.i('neck'), s.i('head')], .02), 'his')
    C = [(0, .775, .000, .0900, .0690), (0, .84, .001, .0875, .0680), (0, .92, .003, .0965, .0730), (0, 1.00, .006, .1130, .0800), (0, 1.040, .003, .1165, .0745), (0, 1.066, -.001, .1010, .0625), (0, 1.082, -.002, .078, .055)]
    s.add(torso_weights(s, loft(C, 32, 4, caps=(0, 0)).color((1, 1, 1), CLOTH).grade(1, .78, 1.05, (.88, .88, .94), (1.04, 1.04, 1.0))), 'his')
    def front(x, y): i = max(0, min(len(C) - 2, sum(c[1] <= y for c in C) - 1)); p, q = C[i], C[i + 1]; k = (y - p[1]) / (q[1] - p[1]); rx = lerp(p[3], q[3], k); rz = lerp(p[4], q[4], k); return lerp(p[2], q[2], k) + rz * np.sqrt(max(0, 1 - (x / rx) ** 2))
    # the edge where it closes, a little to the side, and three toggles
    s.add(torso_weights(s, loft([(lerp(.030, .014, t), lerp(.785, 1.072, t), front(lerp(.030, .014, t), lerp(.785, 1.072, t)) + .0015, .0062, .0030) for t in np.linspace(0, 1, 12)], 8, 2).color((1, 1, 1), TRIM).kind(out=.3)), 'his')
    for y in (.868, .930, .992): z = front(.012, y) + .004; s.add(torso_weights(s, loft([(-.012, y, front(-.012, y) + .003, .0040, .0036), (.012, y, z + .002, .0052, .0046), (.034, y, front(.034, y) + .003, .0040, .0036)], 8, 2).color((1.1, 1.0, .8), STEEL).kind(mat=3, out=.4)), 'his')
    # a collar that stands, and the caps of the sleeves
    s.add(torso_weights(s, loft([(0, 1.071, -.001, .0985, .0640), (0, 1.082, -.002, .0840, .0600), (0, 1.0890, -.002, .0770, .0575)], 30, 2, caps=(0, 0)).color((1, 1, 1), TRIM)), 'his')
    for x in (1, -1):
        X = .128 * x; s.add(arm_weights(s, loft([(X * .70, 1.080, 0, .032, .044), (X * .90, 1.071, 0, .045, .050), (X * 1.00, 1.036, 0, .0535, .0540), (X * 1.03, 1.000, 0, .0560, .0565), (X * 1.03, .975, 0, .0555, .0560)], 22, 4, caps=(0, 0)).color((1, 1, 1), CLOTH).grade(1, .97, 1.06, (.90, .90, .95), (1.04, 1.04, 1.0)), x), 'his')
        s.add(arm_weights(s, loft([(X * 1.03, .981, 0, .0580, .0585), (X * 1.03, .970, 0, .0580, .0585)], 22, 1, caps=(0, 0)).color((1, 1, 1), TRIM), x), 'his')
    # the strap: over the right shoulder, down to the left hip, and round the back
    for sgn in (1, -1):
        P = []
        for t in np.linspace(0, 1, 14): x = lerp(-.074, .080, t); y = lerp(1.066, .815, t); P.append((x, y, (front(x, y) + .0035 if sgn > 0 else -front(x, y) + .004), .0130, .0032))
        s.add(torso_weights(s, loft(P, 8, 2, up=(1, 0, 0)).color((.90, .84, .80), HIDE).kind(out=.5)), 'his')
    s.add(box(.026, .030, .007, bevel=.002).rot(0, 0, 32).move(.004, .940, front(.004, .940) + .008).kind(mat=3, pal=STEEL).bone(s.i('chest')), 'his')
    # short tails, straight, open in front
    def sk(u, v, r=1.):
        a = u * 2 * np.pi; k = v ** .9; rx = lerp(.0885, .1120, k); rz = lerp(.0680, .0980, k); f = 1 + .022 * np.cos(a * 6) * v; slit = np.exp(-(((a + np.pi) % (2 * np.pi) - np.pi - .22) / .16) ** 2) * v; return (np.sin(a) * rx * f * r, .800 - .145 * v + .045 * slit, np.cos(a) * rz * f * r)
    m = sheet(sk, 64, 6, True, .006).color((1, 1, 1), CLOTH).grade(1, .64, .80, (.93, .93, .98), (.90, .90, .95)); band = sheet(lambda u, v: sk(u, .86 + v * .145, 1.014), 64, 2, True, .004).color((1, 1, 1), TRIM)
    for q in (m, band):
        x, y, z = q.p.T; d = np.clip((.80 - y) / .20, 0, 1); side = sstep(-.035, .035, x); fr = sstep(-.03, .03, z); W = np.stack([1 - d * .80, d * .80 * side * .66, d * .80 * (1 - side) * .66, d * .80 * .34 * fr, d * .80 * .34 * (1 - fr)], 1); s.add(q.weights(W, [s.i('hips'), s.i('legL'), s.i('legR'), s.i('skirtF'), s.i('skirtB')]), 'his')
def scarf(s):
    c = s.i('chest'); a = loft([(np.sin(t) * .066, 1.092 + .012 * np.cos(t) + .006 * np.sin(3 * t), -.004 + np.cos(t) * .063, .026 + .004 * np.sin(5 * t), .024) for t in np.linspace(0, 2 * np.pi, 15)], 12, 3, caps=(0, 0)).color((1, 1, 1), SCARF); a.p[:, 1] += .010 * np.sin(np.arctan2(a.p[:, 0], a.p[:, 2]) * 7) * .35; s.add(a.weights(np.stack([np.full(len(a.p), .75), np.full(len(a.p), .25)], 1), [c, s.i('neck')])); k = ball((.026, .024, .020), (.045, 1.078, -.070), 8).color((.94, .94, .94), SCARF).bone(c); s.add(k)
    for w, dx, l in ((.036, 0, .30), (.030, .035, .22)):
        t = sheet(lambda u, v: (.045 + dx * (.3 + v) + (u - .5) * w * (1 + .7 * v) + .012 * np.sin(v * 7), 1.075 - l * v, -.080 - .055 * v - .010 * np.sin(u * np.pi) + .014 * np.sin(v * 6 + dx * 20)), 5, 12, True, .007).color((1, 1, 1), SCARF); t.paint(lambda p, col: col * np.where((np.sin((1.075 - p[:, 1]) / l * 26) > .55)[:, None] & (p[:, 1] < 1.075 - l * .62)[:, None], V(1.25, 1.2, 1.1), 1.)); s.add(t.chain([(.045, 1.08, -.08), (.045, 1.05, -.085), (.055, .93, -.125), (.06, .70, -.15)], [c, s.i('tail1'), s.i('tail2')], .03))
def cape(s):
    def f(u, v): a = (u - .5) * lerp(2.0, 2.5, v); r = lerp(.088, .205, v ** .8); fold = 1 + .06 * np.sin(u * 34) * v; return (np.sin(a) * r * 1.12 * fold, 1.066 - .60 * v + .018 * np.cos(u * 34) * v, -np.cos(a) * r * .74 * fold - .012 - .05 * v)
    m = sheet(f, 44, 16, True, .006).color((1, 1, 1), CLOTH); n = len(m.p) // 2; m.c[n:] *= V(.62, .60, .72); e = sheet(lambda u, v: tuple(V(*f(u, .955 + v * .045)) * V(1.012, 1, 1.012)), 44, 1, True, .005).color((1, 1, 1), TRIM); cl = loft([(np.sin(a) * .094, 1.070, -np.cos(a) * .068 - .004, .013, .013) for a in np.linspace(-1.5, 1.5, 12)], 8, 2).color((1, 1, 1), TRIM); b = [ball(.014, (x * .092, 1.066, .008), 7).kind(mat=3, pal=STEEL) for x in (1, -1)]
    for q in [m, e, cl] + b: s.add(q.chain([(0, 1.10, -.06), (0, 1.045, -.075), (0, .880, -.110), (0, .700, -.135), (0, .540, -.150), (0, .3, -.17)], [s.i('chest'), s.i('cape1'), s.i('cape2'), s.i('cape3'), s.i('cape4')], [0, .03, .05, .05, .05, 0]), 'cape')
def plates(s):
    """Shoulder plates, a breast plate and knees: worn with the better armour."""
    for x in (1, -1):
        X = .128 * x; n = 'LR'[x < 0]
        for i, (r, y, o) in enumerate(((.066, 1.050, .012), (.058, 1.012, .020))):
            m = ball(1, n=12, f=lambda u: u); m.t = m.t[(m.p[m.t].mean(1)[:, 1] > -.25)]; m.p = m.p * V(r, r * .74, r * 1.02) + V(X + x * o, y, 0); m.color((1, 1, 1), STEEL).kind(mat=3); m.grade(1, y - .02, y + .04, (.72, .72, .80), (1.05, 1.05, 1.05)); s.add(arm_weights(s, m, x), 'plates'); s.add(arm_weights(s, loft([(X + x * o + np.sin(a) * r * 1.0, y - r * .18, np.cos(a) * r * 1.03, .0055, .0055) for a in np.linspace(0, 2 * np.pi, 20)], 6, 1, caps=(0, 0)).color((1, 1, 1), TRIM).kind(mat=3), x), 'plates')
        s.add(ball((.040, .040, .030), (.060 * x, .400, .030), 8).color((1, 1, 1), STEEL).kind(mat=3).bone(s.i('shin' + n)), 'plates')
    b = loft([(0, .872, .006, .078, .066), (0, .93, .008, .090, .074), (0, 1.00, .012, .103, .080), (0, 1.040, .006, .098, .070)], 26, 4, caps=(0, 0), start=.0).color((1, 1, 1), STEEL).kind(mat=3); b.t = b.t[b.p[b.t].mean(1)[:, 2] > .012]; s.add(torso_weights(s, b), 'plates'); s.add(ball((.016, .020, .010), (0, .985, .094), 8).color((1, 1, 1), GEM).kind(mat=6, glow=.35).bone(s.i('chest')), 'plates')

# ------------------------------------------------------------------ hair
def tress(s, part, path, w, t=.014, seg=6, sub=3, bones=None, shade=1., out=None):
    P = np.array(path); r = RNG(int(abs(P).sum() * 1e5) % 99991); w = w * r.uniform(.86, 1.10); jig = r.normal(size=P.shape) * .0032; jig[0] = 0; P = P + jig * np.linspace(0, 1.6, len(P))[:, None]; shade = shade * r.uniform(.95, 1.05); O = norm(P - (HC + V(0, -.03, 0))) if out is None else np.asarray(out, float); m = strand(P, w, t, O, seg, sub); k = m.uv[:, 1]; m.color((1, 1, 1), HAIR).kind(mat=2, part=part, out=.85, crease=75); m.c = m.c * (lerp(.80, 1.06, sstep(.0, .55, k)) * shade)[:, None]; m.uv[:, 0] = (m.uv[:, 0] + (hash(tuple(np.round(P[0], 3))) % 97) / 97) % 1
    if bones is None: m.bone(s.i('head'))
    else: J, B, bl = bones; m.chain(J, [s.i(b) for b in B], bl)
    s.parts.append(m)
BACK = ([(0, 1.36, -.12), (0, 1.300, -.150), (0, 1.130, -.175), (0, .950, -.185), (0, .5, -.19)], ['head', 'back1', 'back2', 'back3'], [0, .03, .05, .05, 0])
def SIDE(x): n = 'LR'[x < 0]; return ([(x * .12, 1.42, .02), (x * .135, 1.300, .02), (x * .150, 1.130, .01), (x * .15, .8, .0)], ['head', 'side' + n, 'side' + n + '2'], [0, .04, .05, 0])
def cap(s, part, low=-22, back=-40, puff=1.0):
    """The hair lying on the head, down to a line that runs higher over the forehead."""
    m = ball(1, n=18); u = m.p.copy(); az = np.degrees(np.arctan2(u[:, 0], u[:, 2])); el = np.degrees(np.arcsin(np.clip(u[:, 1], -1, 1))); line = np.interp(np.abs(az), [0, 35, 62, 95, 140, 180], [44, 38, 12, low, back, back]); d = el - line; keep = (d[m.t] > -9).all(1); m.t = m.t[keep]; r = (1.012 + .028 * sstep(0, 25, d)) * puff; r = r * (1 + .012 * np.sin(np.radians(az) * 22 + el * .05) * sstep(80, 40, el)); m.p = HC + u * V(.1555, .1770, .1600) * r[:, None]; m.color((1, 1, 1), HAIR).kind(mat=2, part=part, out=.9); m.c = m.c * lerp(.86, 1.02, sstep(10, 75, el))[:, None]; m.uv = np.stack([(az / 360 + .5) * 3 % 1, el / 180 + .5], 1); s.parts.append(m.bone(s.i('head')))
def bangs(s, part, kind, seed=1):
    r = RNG(seed)
    if kind == 'parted':
        for a0, a1, e, w in ((8, -8, 19, .024), (4, -22, 15, .026), (0, -37, 9, .026), (-4, -53, -10, .025), (-8, -66, -26, .023), (11, 12, 21, .021), (14, 27, 15, .025), (18, 41, 7, .025), (23, 55, -10, .025), (27, 67, -25, .022)): c = a1 * .55 + a0 * .45; tress(s, part, [scalp(a0, 74, 1.03), scalp(c, 52, 1.10), scalp(a1 * .92, 28, 1.125), scalp(a1, e, 1.09), scalp(a1 * 1.04, e - 11, 1.055)], w)
    elif kind == 'straight':
        for i, a in enumerate(np.linspace(-62, 62, 12)): e = 16 - abs(a) * .10 - 26 * float(abs(a) > 47) + r.uniform(-2.5, 2.5); tress(s, part, [scalp(a * .35, 76, 1.03), scalp(a * .75, 54, 1.09), scalp(a * .97, 30, 1.115), scalp(a, e + 9, 1.095), scalp(a, e, 1.075)], .023)
    elif kind == 'swept':
        for a0, a1, e, w in ((22, 0, 22, .025), (24, -16, 17, .028), (24, -32, 11, .028), (26, -48, -6, .026), (26, -63, -24, .023), (28, 16, 23, .022), (32, 34, 13, .024), (36, 52, -8, .024), (40, 65, -24, .021)): tress(s, part, [scalp(a0, 70, 1.03), scalp(a0 * .5 + a1 * .5, 50, 1.12), scalp(a1 * .9, 27, 1.135), scalp(a1, e, 1.09), scalp(a1 * 1.06, e - 10, 1.06)], w)
    elif kind == 'spiky':
        for a0, a1, e, w in ((4, -6, 24, .022), (0, -20, 19, .024), (-6, -36, 13, .025), (-9, -54, -4, .024), (8, 12, 23, .022), (12, 26, 17, .024), (16, 42, 11, .025), (20, 58, -6, .024)): tress(s, part, [scalp(a0, 72, 1.03), scalp((a0 + a1) / 2, 56, 1.16), scalp(a1 * .85, 34, 1.22), scalp(a1 * 1.05, e, 1.15)], w, .017)
def sides(s, part, drop=-34, wide=.024, free=False, curl=0.):
    for x in (1, -1):
        for i, a in enumerate((68, 82, 97)):
            d = drop - i * 4; P = [scalp(a * x * .6, 70, 1.03), scalp(a * x * .9, 42, 1.095), scalp(a * x, 10, 1.105), scalp(a * x, d * .55, 1.09), scalp((a + curl) * x, d, 1.05)]
            tress(s, part, P, wide, bones=SIDE(x) if free else None)
def back(s, part, low=-52, n=11, r1=1.13, wide=.031, seed=3, flick=.0):
    r = RNG(seed)
    for ring, (e0, k) in enumerate(((66, 1.0), (40, 1.035))):
        for i, a in enumerate(np.linspace(104, 256, n + ring)): l = low + r.uniform(-5, 5) + ring * 5; tress(s, part, [scalp(a, e0, 1.02 * k), scalp(a, e0 - 28, r1 * k), scalp(a, e0 * .3 - 14, (r1 + .01) * k), scalp(a, l + 12, 1.07 * k), scalp(a + r.uniform(-6, 6), l, (1.03 + flick) * k)], wide, .017)
def top(s, part, n=9, seed=5, lift=1.10, wide=.030):
    r = RNG(seed)
    for i in range(n): a = 360 / n * i + r.uniform(-9, 9); tress(s, part, [scalp(a * .6 + 60, 88, 1.0), scalp(a, 70, lift), scalp(a, 46, lift + .025), scalp(a + r.uniform(-5, 5), 24, lift - .02)], wide, .016)
def ahoge(s, part): tress(s, part, [scalp(10, 86, 1.0), scalp(20, 86, 1.14), HC + V(.035, .230, .030), HC + V(.075, .238, .070), HC + V(.092, .205, .088)], .011, .008, out=[(0, 0, 1)] * 5)
def free(s, part, start, way, length, w, t=.016, wave=.0, n=7, bones=BACK, sway=0., taper=True, seed=0):
    p = np.array(start, float); d = norm(np.array(way, float)); P = [p.copy()]; g = V(0, -1, 0)
    for i in range(1, n): d = norm(d * .62 + g * .50); q = np.cross(d, V(0, 0, 1)); P.append(P[-1] + d * length / (n - 1) + norm(q + 1e-6) * wave * np.sin(i * 1.9 + seed)); 
    O = norm(np.array([V(q[0], 0, q[2] + .02) for q in P]) + 1e-6); tress(s, part, P, w, t, bones=bones, out=O, sub=4)
def styles(s):
    """Hair is put together from a fringe (bang0–9), what falls beside the face (side0–5) and the back (rear0–15), over one cap."""
    cap(s, 'cap'); cap(s, 'capfull', -30, -52, 1.02)
    # ---- fringes
    bangs(s, 'bang0', 'parted'); bangs(s, 'bang1', 'straight', 4); bangs(s, 'bang2', 'swept'); bangs(s, 'bang3', 'spiky')
    p = 'bang4'                                                                                       # curtain: open in the middle, long at the temples
    for x in (1, -1):
        for a0, a1, e, w in ((3, 16, 24, .023), (5, 30, 12, .026), (7, 44, -2, .026), (9, 57, -18, .025), (11, 68, -34, .023)): tress(s, p, [scalp(a0 * x, 76, 1.03), scalp((a0 * .5 + a1 * .5) * x, 54, 1.14), scalp(a1 * .95 * x, 30, 1.15), scalp(a1 * 1.03 * x, e, 1.10), scalp(a1 * 1.08 * x, e - 13, 1.055)], w)
    p = 'bang5'                                                                                       # one eye hidden
    for a0, a1, e, w in ((26, 14, 22, .024), (24, -2, 8, .028), (24, -16, -8, .030), (24, -30, -22, .030), (26, -44, -32, .028), (28, -58, -38, .024), (32, 32, 14, .024), (36, 48, -4, .024), (40, 63, -24, .022)): tress(s, p, [scalp(a0, 72, 1.03), scalp(a0 * .5 + a1 * .5, 52, 1.13), scalp(a1 * .92, 26, 1.15), scalp(a1, e, 1.105), scalp(a1 * 1.03, e - 9, 1.07)], w)
    p = 'bang6'; r = RNG(31)                                                                          # short and choppy
    for a in np.linspace(-60, 60, 15): e = 34 - abs(a) * .28 + r.uniform(-5, 5); tress(s, p, [scalp(a * .4, 78, 1.03), scalp(a * .8, 60, 1.09), scalp(a, e + 11, 1.10), scalp(a + r.uniform(-4, 4), e, 1.085)], .017)
    p = 'bang7'                                                                                       # combed back
    for a in np.linspace(-66, 66, 11): tress(s, p, [scalp(a, 33 - abs(a) * .50, 1.01), scalp(a * .92, 52 - abs(a) * .18, 1.085), scalp(a * .7, 72, 1.10), scalp(a * .4, 88, 1.075)], .028, .015)
    p = 'bang8'; r = RNG(33)                                                                          # airy: thin strands one can see through
    for a, l in ((-52, -16), (-34, 6), (-24, 12), (-13, 8), (-4, 15), (7, 9), (17, 14), (28, 7), (38, 10), (54, -14)): tress(s, p, [scalp(a * .35, 76, 1.03), scalp(a * .75, 52, 1.10), scalp(a * .97, 28, 1.12), scalp(a + r.uniform(-3, 3), l, 1.085)], .013 if abs(a) < 45 else .021, .009)
    p = 'bang9'                                                                                       # one point between the eyes
    for a0, a1, e, w in ((0, 0, 4, .024), (-3, -13, 17, .023), (3, 13, 17, .023), (-6, -28, 20, .024), (6, 28, 20, .024), (-9, -43, 7, .025), (9, 43, 7, .025), (-12, -58, -14, .024), (12, 58, -14, .024)): tress(s, p, [scalp(a0, 75, 1.03), scalp(a0 * .4 + a1 * .6, 53, 1.11), scalp(a1, 30, 1.13), scalp(a1, e, 1.09), scalp(a1, e - 8, 1.06)], w)
    # ---- beside the face
    sides(s, 'side0', -36); sides(s, 'side1', -58, .022, True, 4); sides(s, 'side2', -46, .015, True)
    p = 'side3'                                                                                       # to the chest
    for x in (1, -1):
        for i, a in enumerate((70, 84)): q = scalp(a * x, -18, 1.10); tress(s, p, [scalp(a * x * .6, 70, 1.03), scalp(a * x * .92, 40, 1.10), scalp(a * x, 6, 1.115), q, q + V(x * .004, -.10, .012), q + V(x * -.004, -.20, .018), q + V(x * -.012, -.27 + .03 * i, .016)], .022, bones=SIDE(x))
    p = 'side4'                                                                                       # curls
    for x in (1, -1):
        for i, a in enumerate((72, 88)):
            q = scalp(a * x, 4, 1.10); P = [scalp(a * x * .7, 60, 1.05), scalp(a * x, 32, 1.10), q]
            for k in range(1, 9): t = k * 1.15 + i; P.append(q + V(np.cos(t) * .017 * x, -.026 * k, np.sin(t) * .017))
            tress(s, p, P, .016, .013, bones=SIDE(x))
    p = 'side5'                                                                                       # small plaits
    for x in (1, -1):
        q = scalp(76 * x, 2, 1.10); tress(s, p, [scalp(58 * x, 62, 1.04), scalp(72 * x, 32, 1.10), q], .017, bones=SIDE(x))
        for i in range(8):
            for e in (-1, 1): s.add(ball((.0105, .0145, .0105), n=6).rot(0, 0, e * 32).move(q[0] + e * .0065, q[1] - .012 - i * .0205, q[2] + .002 * e).color((lerp(.92, 1.05, i / 8),) * 3, HAIR).kind(mat=2, out=.7).chain(SIDE(x)[0], [s.i(b) for b in SIDE(x)[1]], SIDE(x)[2]), p)
        s.add(ball((.011, .009, .011), (q[0], q[1] - .185, q[2]), 6).color((1, 1, 1), SCARF).bone(s.i('side' + 'LR'[x < 0] + '2')), p); tress(s, p, [tuple(q + V(0, -.188, 0)), tuple(q + V(0, -.215, .002)), tuple(q + V(.002, -.240, 0))], .010, .009, bones=SIDE(x), out=[(0, 0, 1)] * 3)
    # ---- the back
    p = 'rear0'; back(s, p, -50, flick=.03); top(s, p); ahoge(s, p)
    p = 'rear1'
    for x in (1, -1):
        for a in np.linspace(66, 176, 9): tress(s, p, [scalp(a * x, 66, 1.03), scalp(a * x, 38, 1.12), scalp(a * x, 6, 1.17), HC + (scalp(a * x, -26, 1.24) - HC) * V(1, 1, 1), HC + (scalp(a * x, -50, 1.20) - HC) * V(.86, 1.04, .86)], .031, .018, bones=SIDE(x) if a < 95 else None)
    top(s, p, 8, 6, 1.075)
    p = 'rear2'; r = RNG(9); top(s, p, 8, 7, 1.075)
    for i, a in enumerate(np.linspace(100, 260, 13)): q = scalp(a, 22, 1.10); tress(s, p, [scalp(a, 66, 1.03), scalp(a, 44, 1.10), q, q + V(np.sin(np.radians(a)) * .012, -.14, -.012), q + V(np.sin(np.radians(a)) * .022, -.31, -.020), q + V(np.sin(np.radians(a)) * .030, -.47, -.016), q + V(np.sin(np.radians(a)) * .026 + r.uniform(-.01, .01), -.60 + abs(a - 180) * .0012, .0)], .034, .017, bones=BACK)
    def band(p, K, r0=.026, w=.010, tilt=.6): s.add(loft([tuple(K + V(np.sin(t) * r0, np.cos(t) * r0 * tilt + .004, np.cos(t) * -r0 * .85 - .006)) + (w, w) for t in np.linspace(0, 2 * np.pi, 12)], 8, 2, caps=(0, 0)).color((1, 1, 1), SCARF).bone(s.i('head')), p)
    p = 'rear3'; K = HC + V(0, .125, -.150)
    for a in np.linspace(60, 300, 17): tress(s, p, [scalp(a, -14 if 95 < a < 265 else 6, 1.035), scalp(a, 18, 1.07), scalp(a * .35 + 117, 40, 1.08), K], .027, .012)
    band(p, K); r = RNG(12)
    for i in range(12): a = r.uniform(-1, 1); free(s, p, K + V(a * .014, r.uniform(-.008, .012), -.008), (a * .55, .42 + r.uniform(-.2, .2), -.9), .56 + r.uniform(-.10, .06), .030, .018, .006, seed=i)
    p = 'rear4'; r = RNG(13)
    for x in (1, -1):
        K = HC + V(x * .150, .072, -.060)
        for a in np.linspace(80, 178, 9): tress(s, p, [scalp(a * x, -28 if a > 110 else -4, 1.03), scalp(a * x * .97, 4, 1.07), scalp((a * .45 + 58) * x, 24, 1.075), K], .026, .012)
        s.add(ball((.022, .024, .022), K, 8).color((1, 1, 1), SCARF).bone(s.i('head')), p)
        for e in (-1, 1): s.add(ball((.026, .016, .009), n=8).rot(0, 0, 24 * e).move(e * .024, 0, 0).rot(0, 60 * x, 0).move(*(K + V(x * .012, .012, .022))).color((1, 1, 1), SCARF).bone(s.i('head')), p)
        for i in range(8): free(s, p, K + V(x * .010, r.uniform(-.008, .008), r.uniform(-.01, .01)), (x * (1.0 + r.uniform(-.2, .3)), .10 + r.uniform(-.2, .3), r.uniform(-.6, .1)), .52 + r.uniform(-.08, .06), .028, .018, .008, bones=SIDE(x), seed=i)
    p = 'rear5'; back(s, p, -46, 10, 1.10); top(s, p, 8, 9, 1.08); K = HC + V(.105, -.115, -.075)
    def plait(p, K, n, w0, step, lean, bones):
        for i in range(n):
            for e in (-1, 1): y = K[1] - i * step; w = w0 * (1 - .045 * i); c = V(K[0] + .012 * np.sin(i * .5) + e * w * .55, y, K[2] + lean * sstep(0, 5, i) + .002 * e); s.add(ball((w, .026 * w0 / .023, w * .95), n=8).rot(0, 0, e * 34).move(*c).color((lerp(.92, 1.04, i / n),) * 3, HAIR).kind(mat=2, out=.8).chain(bones[0], [s.i(b) for b in bones[1]], bones[2]), p)
        y = K[1] - n * step; s.add(ball((.014, .012, .014), (K[0], y + .012, K[2] + lean), 7).color((1, 1, 1), SCARF).bone(s.i(bones[1][-1])), p); tress(s, p, [(K[0], y + .010, K[2] + lean), (K[0], y - .03, K[2] + lean + .003), (K[0] + .004, y - .07, K[2] + lean - .002)], .017, .014, bones=bones, out=[(0, 0, 1)] * 3)
    plait(p, K, 9, .023, .033, .085, SIDE(1))
    p = 'rear6'; r = RNG(21)
    for e, n, l, a0, a1 in ((-24, 7, .11, 92, 268), (-2, 8, .15, 84, 276), (24, 8, .17, 78, 282), (48, 7, .16, 70, 290), (68, 5, .13, 60, 300)):
        for i in range(n):
            a = lerp(a0, a1, (i + .5) / n) + r.uniform(-7, 7); q = scalp(a, e, 1.0); o = norm(q - HC); d = norm(o * .75 + V(0, .30 if e > 10 else -.05, -.55)); g = V(0, -.020 if e < 30 else -.004, -.012); tress(s, p, [q - d * .030, q + d * l * .30 + o * .012, q + d * l * .66 + o * .010 + g * .5, q + d * l * 1.05 + g * 1.6], .036, .024, out=[norm(o + V(0, .5, 0))] * 4)
    def bun(p, K, R=.058): b = ball(1, n=14); u = b.p.copy(); a = np.arctan2(u[:, 0], u[:, 2]); b.p = u * R * (1 + .05 * np.sin(a * 3 + u[:, 1] * 9))[:, None] + K; s.add(b.color((1, 1, 1), HAIR).kind(mat=2).bone(s.i('head')), p); s.add(loft([tuple(K + V(np.sin(t) * R * .69, -R * .69, np.cos(t) * R * .69)) + (.009, .009) for t in np.linspace(0, 2 * np.pi, 14)], 8, 2, caps=(0, 0)).color((1, 1, 1), SCARF).bone(s.i('head')), p)
    p = 'rear7'; back(s, p, -44, 10, 1.08, .030, 5)
    for x in (1, -1): bun(p, HC + V(x * .105, .165, -.045))
    p = 'rear8'; K = HC + V(0, -.085, -.160); r = RNG(41); top(s, p, 8, 14, 1.075)                     # tied low
    for a in np.linspace(76, 284, 15): tress(s, p, [scalp(a, 58, 1.04), scalp(a, 24, 1.075), scalp(a * .5 + 90, -8, 1.07), K], .028, .013)
    band(p, K, .022, .009, .9)
    for i in range(9): a = r.uniform(-1, 1); free(s, p, K + V(a * .012, r.uniform(-.006, .006), -.006), (a * .35, -.35, -.75), .46 + r.uniform(-.08, .05), .027, .017, .007, seed=i)
    p = 'rear9'; r = RNG(43); top(s, p, 9, 15, 1.10)                                                 # long waves
    for i, a in enumerate(np.linspace(94, 266, 14)):
        q = scalp(a, 18, 1.12); d = V(np.sin(np.radians(a)), 0, np.cos(np.radians(a))); P = [scalp(a, 66, 1.03), scalp(a, 44, 1.12), q]
        for k in range(1, 7): P.append(q + d * (.020 + .012 * k * .5) + V(np.cos(np.radians(a)), 0, -np.sin(np.radians(a))) * .026 * np.sin(k * 1.9 + i * .9) + V(0, -.088 * k, .004 * k))
        tress(s, p, P, .035, .020, bones=BACK, sub=4)
    p = 'rear10'; back(s, p, -30, 12, 1.055, .024, 45); top(s, p, 10, 16, 1.075, .026)                 # cropped close
    p = 'rear11'; top(s, p, 8, 17, 1.07)                                                             # cut to one line at the waist
    for i, a in enumerate(np.linspace(88, 272, 17)): q = scalp(a, 16, 1.10); d = V(np.sin(np.radians(a)), 0, np.cos(np.radians(a))); tress(s, p, [scalp(a, 66, 1.03), scalp(a, 42, 1.10), q, q + d * .012 + V(0, -.16, -.006), q + d * .020 + V(0, -.32, -.008), q + d * .022 + V(0, -.50, -.004), q + d * .021 + V(0, -.515, -.003)], .033, .016, bones=BACK)
    p = 'rear12'; r = RNG(47)                                                                        # a cloud of curls
    for i in range(74):
        e = np.degrees(np.arcsin(1 - 1.42 * (i + .5) / 74)); a = i * 137.508 % 360
        if e < 34 and (a < 76 or a > 284): continue
        R = .046 + .012 * r.uniform(); c = scalp(a, e, 1.13 + .06 * r.uniform()); b = ball(1, n=8); u = b.p.copy(); b.p = u * R * (1 + .07 * np.sin(u[:, 0] * 9 + i) * np.sin(u[:, 1] * 9))[:, None] + c; s.add(b.color((r.uniform(.90, 1.06),) * 3, HAIR).kind(mat=2, out=.8).bone(s.i('head')), p)
    p = 'rear13'; K = HC + V(.150, .040, -.070); r = RNG(49); top(s, p, 8, 18, 1.07)                   # to one side
    for a in np.linspace(66, 300, 17): tress(s, p, [scalp(a, -22 if 100 < a < 262 else 0, 1.035), scalp(a * .85 + 16, 14, 1.075), scalp(a * .4 + 68, 20, 1.08), K], .027, .012)
    s.add(ball((.022, .024, .022), K, 8).color((1, 1, 1), SCARF).bone(s.i('head')), p)
    for i in range(11): free(s, p, K + V(.010, r.uniform(-.008, .008), r.uniform(-.01, .01)), (1.0 + r.uniform(-.2, .2), .05 + r.uniform(-.2, .2), r.uniform(-.5, .3)), .50 + r.uniform(-.08, .06), .029, .018, .010, bones=SIDE(1), seed=i)
    p = 'rear14'; back(s, p, -40, 10, 1.08, .030, 51); top(s, p, 8, 19, 1.07)                         # two plaits
    for x in (1, -1): plait(p, HC + V(x * .118, -.095, -.055), 10, .020, .030, .050, SIDE(x))
    p = 'rear15'; r = RNG(53); K = HC + V(0, .060, -.170); top(s, p, 8, 20, 1.08)                     # half up, half down
    for i, a in enumerate(np.linspace(102, 258, 12)): q = scalp(a, 0, 1.08); tress(s, p, [scalp(a, 40, 1.03), scalp(a, 20, 1.07), q, q + V(np.sin(np.radians(a)) * .012, -.13, -.010), q + V(np.sin(np.radians(a)) * .020, -.28, -.016), q + V(np.sin(np.radians(a)) * .020 + r.uniform(-.01, .01), -.42, -.004)], .034, .016, bones=BACK)
    for x in (1, -1):
        for a, e in ((66, 34), (82, 26), (100, 22)): tress(s, p, [scalp(a * x, e, 1.04), scalp((a * .6 + 58) * x, e + 6, 1.10), scalp((a * .3 + 124) * x, 24, 1.10), K], .022, .013)
    for e in (-1, 1): s.add(ball((.040, .024, .012), n=8).rot(0, 0, 26 * e).move(*(K + V(e * .036, .006, -.010))).color((1, 1, 1), SCARF).bone(s.i('head')), p)
    s.add(ball((.014, .016, .012), K + V(0, 0, -.014), 7).color((.92, .92, .92), SCARF).bone(s.i('head')), p)
LINE = ([0, 30, 50, 60, 67, 72, 79, 84, 99, 105, 112, 140, 180], [45, 43, 34, 24, 8, -9, -10, 9, 10, 0, -16, -30, -32])      # where short hair begins, all round the head; the ears are free
def edge(a): return float(np.interp(abs((a + 180) % 360 - 180), *LINE))
def short(s):
    """Hair as many boys wear it: four fringes, two sides, six backs, all close to the head, over a cap with a clean edge."""
    def close(p, puff, rough=0., tint=1., turns=3, dip=0.):
        def f(u, v): a = (u - .5) * 360; e = lerp(edge(a), 90, v ** .9); r = 1.002 + (puff - 1.002) * sstep(0, .16, v) + rough * np.sin(np.radians(a) * 40) * np.sin(np.radians(e) * 36); A, E = np.radians(a), np.radians(e); return tuple(HC + V(np.sin(A) * np.cos(E) * .1555, np.sin(E) * .1770, np.cos(A) * np.cos(E) * .1600) * r)
        m = sheet(f, 156, 18, False, .0).color((1, 1, 1), HAIR).kind(mat=2, part=p, out=.7) ; m.c = m.c * tint; q = m.p - HC; az = np.degrees(np.arctan2(q[:, 0], q[:, 2])); m.uv = np.stack([(az / 360 + .5) * turns % 1, q[:, 1] / .36 + .5], 1); s.parts.append(m.bone(s.i('head')))
    close('capshort', 1.022)
    def over(p, azs, start, end, lift, front, wide, seed, tail=1.02, rows=1):
        """Strands that run from the forehead over the top to the back: [front] how high they stand over the brow."""
        r = RNG(seed)
        for a in azs:
            j = r.uniform(-4, 4); P = []; b = np.radians(a * .92); stop = end + r.uniform(-8, 8)
            for t in np.linspace(0, 1, 8):
                e = np.radians(lerp(start - abs(a) * .30, stop, t)); q = norm(V(np.sin(b) * (.80 + .20 * np.sin(e)), np.sin(e) * np.cos(b * .6), np.cos(e) * np.cos(b * .8))); h = 1.01 + lift * np.sin(np.pi * min(1, t * .95 + .05)) ** .8 + front * np.exp(-((t - .20) / .17) ** 2) * np.cos(b * .8); P.append(HC + q * V(.1555, .1770, .1600) * (h if t < 1 else tail))
            tress(s, p, P, wide, .017)
    p = 'bang10'; over(p, np.linspace(-44, 44, 10), 43, 96, .11, .22, .026, 61, 1.10); over(p, np.linspace(-34, 34, 7), 50, 92, .15, .27, .024, 62, 1.13)   # brushed up from the forehead
    p = 'bang11'                                                                                     # parted at the side, short
    for a0, a1, e, w in ((30, 10, 35, .024), (32, -6, 32, .027), (32, -22, 28, .027), (33, -38, 22, .026), (34, -52, 14, .023), (35, 24, 35, .021), (38, 40, 28, .022), (42, 54, 16, .020)): tress(s, p, [scalp(a0, 66, 1.03), scalp(a0 * .5 + a1 * .5, 56, 1.12), scalp(a1 * .9, 42, 1.135), scalp(a1, e, 1.075)], w, .016)
    p = 'bang12'; over(p, np.linspace(-56, 56, 15), 44, 84, .045, .02, .022, 64, 1.03)                # forehead free: a neat hairline
    p = 'bang13'; r = RNG(63)                                                                        # broken strands over the forehead
    for ring in (0, 1):
        for a in np.linspace(-54, 54, 10 + ring): e = 23 + ring * 10 - abs(a) * .10 + r.uniform(-6, 6); j = r.uniform(-7, 7); tress(s, p, [scalp(a * .4 + 8, 76, 1.03), scalp(a * .8, 58, 1.10 + .03 * ring), scalp(a, e + 13, 1.105 + .02 * ring), scalp(a + j, e, 1.07 + .025 * ring)], .020, .014)
    for x in (1, -1):
        for i, a in enumerate((69, 75, 92)): d = edge(a) + (0 if i < 2 else 3); tress(s, 'side6', [scalp(a * x * .8, 56, 1.03), scalp(a * x * .95, 36, 1.055), scalp(a * x, lerp(36, d, .55), 1.045), scalp(a * x, d, 1.008)], .016, .010)
        for i, a in enumerate((70, 82, 94)): tress(s, 'side7', [scalp(a * x, 44, 1.02), scalp(a * x, 34, 1.036), scalp(a * x, 22, 1.026), scalp(a * x, 14, 1.012)], .017, .007)
    def crown(p, n, seed, lift, wide, low=30):
        r = RNG(seed)
        for ring, e0 in enumerate((84, 66, 50)):
            for i in range(n - ring): a = 360 / (n - ring) * i + ring * 17 + r.uniform(-9, 9); tress(s, p, [scalp(a * .8 + 20, min(88, e0 + 8), 1.01), scalp(a, e0 - 6, lift), scalp(a + r.uniform(-8, 8), e0 - 20, lift + .010), scalp(a + r.uniform(-12, 12), max(low, e0 - 36), lift - .040)], wide, .016)
    def nape(p, seed, k=1.05, wide=.022):
        r = RNG(seed)
        for ring, e0 in enumerate((44, 22, 0)):
            for a in np.linspace(104, 256, 12 - ring): e = max(edge(a) + 1, e0 - 30); tress(s, p, [scalp(a, e0 + 10, 1.02), scalp(a, e0 - 2, k - ring * .008), scalp(a + r.uniform(-3, 3), lerp(e0, e, .6), k - .012 - ring * .008), scalp(a + r.uniform(-4, 4), e, 1.010)], wide, .011)
    p = 'rear16'; crown(p, 10, 65, 1.075, .025, 18); nape(p, 66)                                     # neat and short
    p = 'rear17'; over(p, np.linspace(-48, 48, 11), 74, 142, .125, .0, .028, 67, 1.045); over(p, np.linspace(-38, 38, 8), 84, 134, .155, .0, .026, 68, 1.07)   # shaved below, full on top
    p = 'rear18'; over(p, np.linspace(-60, 60, 15), 66, 196, .060, .0, .026, 71, 1.012); nape(p, 72, 1.04)   # combed back over the top
    p = 'rear19'; crown(p, 10, 69, 1.10, .026, 20); nape(p, 70, 1.065, .024); r = RNG(74)              # short above, long at the nape
    for a in np.linspace(136, 224, 9): q = scalp(a, -24, 1.03); d = V(np.sin(np.radians(a)), 0, np.cos(np.radians(a))); tress(s, p, [scalp(a, -2, 1.045), q, q + d * .010 + V(0, -.050, .004), q + d * .018 + V(0, -.095 + r.uniform(-.02, .02), .012), q + d * .036 + V(0, -.125 + r.uniform(-.02, .02), .012)], .019, .012, bones=BACK)
    close('rear20', 1.032, .0030, .90, 9)                                                            # cropped to the skin
    p = 'rear21'; r = RNG(73)                                                                        # short curls
    for i in range(66):
        e = np.degrees(np.arcsin(1 - .80 * (i + .5) / 66)); a = i * 137.508 % 360
        if e < edge(a) + 5: continue
        R = .029 + .009 * r.uniform(); b = ball(1, n=7); u = b.p.copy(); b.p = u * R * (1 + .08 * np.sin(u[:, 0] * 9 + i) * np.sin(u[:, 1] * 9))[:, None] + scalp(a, e, 1.065 + .05 * r.uniform()); s.add(b.color((r.uniform(.90, 1.06),) * 3, HAIR).kind(mat=2, out=.8).bone(s.i('head')), p)
    nape(p, 75, 1.04)
def ears(s):
    """What else can sit on a head."""
    h = s.i('head')
    def flat(pts, x, inner=True, pal=SKIN, mat=1, col=(1, 1, 1), part='ear1'):
        """An ear from its outline: broad at the head, thin at the tip."""
        m = loft([(p[0] * x, p[1], p[2], p[3], p[4]) for p in pts], 12, 3).color(col, pal).kind(mat=mat).bone(h); s.add(m, part)
    for x in (1, -1):
        for part, k in (('ear1', 1.0), ('ear2', 1.75)):                                                # pointed, and long
            flat([(.128, 1.268, -.006, .024, .012), (.146, 1.276, -.010, .031, .012), (.146 + .030 * k, 1.292 + .016 * k, -.016 - .008 * k, .027, .010), (.146 + .058 * k, 1.310 + .036 * k, -.026 - .016 * k, .016, .007), (.146 + .080 * k, 1.326 + .054 * k, -.034 - .022 * k, .002, .002)], x, part=part)
            flat([(.142, 1.276, .000, .017, .005), (.146 + .028 * k, 1.292 + .015 * k, -.008 - .008 * k, .017, .005), (.146 + .054 * k, 1.310 + .033 * k, -.020 - .015 * k, .007, .003)], x, col=(.95, .70, .66), part=part)
        def cone(c, lean, back_, tall, wide, deep, part, pal, col=(1, 1, 1), mat=2):
            c = V(c[0] * x, c[1], c[2]); T = c + V(lean * x, tall, back_); P = []
            for t in np.linspace(0, 1, 7): q = lerp(c, T, t); w = wide * (1 - t ** 1.5) + .0015; P.append((q[0] + lean * x * .35 * np.sin(t * np.pi), q[1], q[2], w, deep * (1 - t ** 1.3) + .0015))
            s.add(loft(P, 14, 2).color(col, pal).kind(mat=mat).bone(h), part); I = [(a + 0 * x, b, z + d * .62, w * .60, d * .55) for a, b, z, w, d in P[:-1]]; return I
        for part, a in (('ear3', dict(c=(.088, 1.425, -.010), lean=.034, back_=-.004, tall=.115, wide=.044, deep=.020)), ('ear4', dict(c=(.092, 1.415, -.012), lean=.052, back_=-.018, tall=.165, wide=.050, deep=.022))):  # cat, fox
            I = cone(part=part, pal=HAIR, **a); s.add(loft(I, 12, 2).color((1, .72, .70) if part == 'ear3' else (1.0, .96, .92), SKIN).kind(mat=1).bone(h), part)
        for t0, part in ((0, 'ear5'),):                                                               # rabbit
            P = [(.052 * x + .010 * x * np.sin(t * 2.2), 1.445 + .27 * t - .015 * t * t, -.018 - .060 * t * t, .026 * np.sin(np.pi * min(1, .16 + t * .80)) + .002, .013 * np.sin(np.pi * min(1, .20 + t * .76)) + .002) for t in np.linspace(0, 1, 9)]; s.add(loft(P, 14, 2).color((1, 1, 1), HAIR).kind(mat=2).bone(h), part); s.add(loft([(a, b, z + d * .62, w * .58, d * .52) for a, b, z, w, d in P[1:-1]], 12, 2).color((1, .74, .74), SKIN).kind(mat=1).bone(h), part)
        b = ball((.046, .046, .024), (.102 * x, 1.440, -.014), 10).color((1, 1, 1), HAIR).kind(mat=2).bone(h); s.add(b, 'ear6'); s.add(ball((.028, .028, .014), (.103 * x, 1.440, .004), 8).color((1, .74, .70), SKIN).kind(mat=1).bone(h), 'ear6')     # bear
        s.add(loft([(.080 * x + .040 * x * np.sin(t * 1.5), 1.425 + .125 * np.sin(t * 1.75), .010 - .070 * t, .019 * (1 - t) + .0015, .019 * (1 - t) + .0015) for t in np.linspace(0, 1, 8)], 10, 2).color((.98, .92, .82), STEEL).kind(mat=3).bone(h), 'ear7')                                                      # horns
        A = [(.062, 1.440, -.010), (.088, 1.505, -.020), (.128, 1.560, -.024), (.150, 1.630, -.020)]; s.add(loft([(a * x, b, z, .0095 - .0022 * i, .0095 - .0022 * i) for i, (a, b, z) in enumerate(A)], 9, 3).color((.72, .52, .36), STEEL).kind(mat=0).bone(h), 'ear8')                                                                                  # antlers
        for (a, b, z), d in (((.090, 1.510, -.020), (.010, .062, .016)), ((.128, 1.560, -.024), (.055, .034, .008)), ((.139, 1.595, -.022), (-.030, .052, .004))): s.add(loft([(a * x, b, z, .0062, .0062), ((a + d[0] * .5) * x, b + d[1] * .6, z + d[2] * .5, .0046, .0046), ((a + d[0]) * x, b + d[1], z + d[2], .0014, .0014)], 8, 2).color((.80, .60, .42), STEEL).kind(mat=0).bone(h), 'ear8')
    s.add(loft([(np.sin(t) * .105, 1.560 + .012 * np.cos(t), np.cos(t) * .105 - .020, .0085, .0085) for t in np.linspace(0, 2 * np.pi, 30)], 9, 1, caps=(0, 0)).color((1.0, .92, .55), STEEL).kind(mat=6, glow=.75, out=0).bone(h), 'ear9')                                     # a ring of light
    s.add(loft([(0, 1.455, -.010, .0052, .0052), (.004, 1.495, -.012, .0046, .0046), (0, 1.535, -.010, .0042, .0042)], 7, 2).color((.55, .85, .40), STEEL).kind(mat=0).bone(h), 'ear10')                                                                                 # a sprout
    for x in (1, -1): s.add(sheet(lambda u, v: (x * (.004 + .078 * v), 1.535 + .038 * np.sin(v * 2.6) , -.010 + (u - .5) * .046 * np.sin(np.pi * min(1, .06 + v * .94))), 5, 8, True, .004).color((.50, .88, .40), STEEL).kind(mat=0).bone(h), 'ear10')
    # tails
    q = [(0, .770, -.070), (0, .735, -.150), (.02, .745, -.235), (.05, .820, -.300), (.06, .900, -.310)]; s.add(loft([(a, b, z, w, w) for (a, b, z), w in zip(q, (.013, .014, .014, .013, .006))], 10, 4).color((1, 1, 1), HAIR).kind(mat=2).bone(s.i('skirtB')), 'tail1')
    q = [(0, .770, -.070), (0, .720, -.150), (.02, .700, -.250), (.05, .770, -.350), (.06, .880, -.390), (.055, .950, -.385)]; m = loft([(a, b, z, w, w * .92) for (a, b, z), w in zip(q, (.018, .040, .062, .066, .042, .006))], 14, 4).color((1, 1, 1), HAIR).kind(mat=2); m.paint(lambda p, col: np.where((p[:, 1] > .86)[:, None], V(1.6, 1.6, 1.6), col)); s.add(m.bone(s.i('skirtB')), 'tail2')
    s.add(ball((.042, .040, .040), (0, .765, -.100), 9).color((1.1, 1.1, 1.1), HAIR).kind(mat=2).bone(s.i('skirtB')), 'tail3')
def build():
    s = Shape('hero'); skeleton(s); head(s); body(s); his(s); scarf(s); cape(s); plates(s); styles(s); short(s); ears(s); s.anchor('eyes', 'head', (0, 1.275, .13)); s.anchor('mouth', 'head', (0, 1.215, .135)); s.anchor('top', 'head', (0, 1.478, 0)); s.anchor('chest', 'chest', (0, .98, .08))
    s.shade(.80, .15, 40, only=lambda m: m.part in ('body', 'her'), also=lambda m: m.part in ('body', 'her')); s.shade(.80, .15, 40, only=lambda m: m.part == 'his', also=lambda m: m.part == 'body'); s.shade(.7, .15, 32, only=lambda m: m.part in ('cape', 'plates'), also=lambda m: m.part == 'body')
    SHORT = ['rear%d' % i for i in range(16, 22)] + ['bang%d' % i for i in range(10, 14)] + ['side6', 'side7']
    HAIRY = ['cap', 'capfull', 'capshort'] + ['bang%d' % i for i in range(14)] + ['side%d' % i for i in range(8)] + ['rear%d' % i for i in range(22)]
    for i in HAIRY: s.shade(.80, .10, 24, only=lambda m: m.part == i, also=lambda m: m.part == 'body' or m.part == ('capshort' if i in SHORT else 'cap') and i not in ('cap', 'capfull', 'capshort'))
    s.shade(.85, .10, 20, only=lambda m: m.part.startswith(('ear', 'tail')))
    return s
if __name__ == '__main__': pack([build()], '/tmp/hero.t3d')

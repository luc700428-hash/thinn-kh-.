"""Detailed landmark drawings for the weather page and the city widget (r140).

Each landmark is drawn in a frame 100 units tall standing on the ground (y grows upward), centred
on x = 0, with light from the front left: front faces, shaded side faces to the right, lit tops,
glass, fine lines and windows that light up at night. The app colours every part from the sky it
stands in (LandmarkInk), so the drawing only says which part is which (its role).

These are original drawings made from shapes, not traced photos, plans or third-party models.
"""
from math import sin, cos, pi

ROLES = ['front', 'side', 'top', 'dark', 'line', 'glass', 'window', 'glow', 'water']
SX, SY = .55, .32          # how far a side face recedes to the right and up, per unit of depth


class Pen:
    def __init__(self):
        self.p = []

    def poly(self, role, *pts):
        self.p.append(('poly', role, [tuple(map(float, q)) for q in zip(pts[0::2], pts[1::2])]))

    def path(self, role, cmds):
        self.p.append(('path', role, cmds))

    def line(self, role, w, *pts):
        self.p.append(('line', role, [tuple(map(float, q)) for q in zip(pts[0::2], pts[1::2])], float(w)))

    def oval(self, role, cx, cy, rx, ry):
        self.p.append(('oval', role, float(cx), float(cy), float(rx), float(ry)))

    # ---------------------------------------------------------------- solids
    def block(self, l, b, r, t, d=4.0, front='front'):
        """A box seen from the front left: its front, its right side and its top."""
        dx, dy = d * SX, d * SY
        self.poly('side', r, b, r + dx, b + dy, r + dx, t + dy, r, t)
        self.poly('top', l, t, r, t, r + dx, t + dy, l + dx, t + dy)
        self.poly(front, l, b, r, b, r, t, l, t)

    def frustum(self, bl, br, b, tl, tr, t, d=4.0, front='front'):
        """A tapering (or flaring) block: front trapezoid, side and top."""
        dx, dy = d * SX, d * SY
        self.poly('side', br, b, br + dx, b + dy, tr + dx, t + dy, tr, t)
        self.poly('top', tl, t, tr, t, tr + dx, t + dy, tl + dx, t + dy)
        self.poly(front, bl, b, br, b, tr, t, tl, t)

    def cylinder(self, cx, b, t, r, ry=None, front='front'):
        """An upright cylinder: lit left half, shaded right half, an elliptical top."""
        ry = r * .32 if ry is None else ry
        self.poly(front, cx - r, b, cx, b - ry, cx, t - ry, cx - r, t)
        self.path(front, [('M', cx - r, b), ('Q', cx - r, b - ry, cx, b - ry), ('L', cx, t - ry), ('Q', cx - r, t - ry, cx - r, t), ('Z',)])
        self.path('side', [('M', cx, b - ry), ('Q', cx + r, b - ry, cx + r, b), ('L', cx + r, t), ('Q', cx + r, t - ry, cx, t - ry), ('Z',)])
        self.oval('top', cx, t, r, ry)

    def windows(self, l, b, r, t, cols, rows, mx=.25, my=.3):
        cw = (r - l) / cols; rh = (t - b) / rows
        for i in range(cols):
            for j in range(rows):
                x0 = l + i * cw + cw * mx; y0 = b + j * rh + rh * my
                self.poly('window', x0, y0, x0 + cw * (1 - 2 * mx), y0, x0 + cw * (1 - 2 * mx), y0 + rh * (1 - 2 * my), x0, y0 + rh * (1 - 2 * my))

    def hroof(self, cx, b, half, h, curl=2.4, d=3.0):
        """A Chinese roof seen from the front: curved slopes, upswept eave tips, a ridge with its tips."""
        dx, dy = d * SX, d * SY
        # the roof's far end shows as a thin shaded sliver on the right
        self.path('side', [('M', cx + half * .3, b + h), ('L', cx + half * .3 + dx, b + h + dy), ('L', cx + half * .6 + dx, b + h * .45 + dy),
                           ('Q', cx + half * .84 + dx * .6, b + h * .08 + dy * .6, cx + half + curl * .8, b + curl * .7), ('L', cx + half * .55, b + h * .45), ('Z',)])
        self.path('front', [('M', cx - half - curl, b + curl), ('Q', cx - half * .8, b + h * .04, cx - half * .55, b + h * .45),
                            ('L', cx - half * .3, b + h), ('L', cx + half * .3, b + h), ('L', cx + half * .55, b + h * .45),
                            ('Q', cx + half * .8, b + h * .04, cx + half + curl, b + curl),
                            ('Q', cx + half * .9, b - h * .02, cx + half * .82, b - h * .1), ('L', cx - half * .82, b - h * .1),
                            ('Q', cx - half * .9, b - h * .02, cx - half - curl, b + curl), ('Z',)])
        # tiles: thin lines down the slope; the eave line and the ridge
        for k in range(1, 10):
            u = k / 10; x = cx - half * .78 + 1.56 * half * u
            top = b + h - max(0.0, abs(u - .5) * 2 - .38) / .62 * h * .55
            self.line('dark', .22, x, top - .3, x + (u - .5) * half * .18, b + h * .02)
        self.line('line', .35, cx - half * .82, b - h * .1 + .25, cx + half * .82, b - h * .1 + .25)
        self.poly('top', cx - half * .32, b + h, cx + half * .32, b + h, cx + half * .32, b + h + .9, cx - half * .32, b + h + .9)
        for sgn in (-1, 1):
            x = cx + sgn * half * .32
            self.path('front', [('M', x, b + h), ('Q', x + sgn * 1.2, b + h + 1.2, x + sgn * 1.8, b + h + 2.4), ('L', x - sgn * .4, b + h + .9), ('Z',)])

    def xroof(self, cx, b, half, h, curl=2.6, d=4.0, ridge=.5, brk=.5, swallow=True, finial=True, gable=True, tiles=16):
        """A hip-and-gable roof seen on its long side: concave tiled slopes, upswept eave tips, hip ridges,
        a ridge with swallowtail ends and a finial, and the white gable triangle on the far (right) end."""
        dx, dy = d * SX, d * SY
        top = b + h; yb = b + h * brk
        rw = half * ridge; bw = half * .74
        tipl, tipr = cx - half - curl, cx + half + curl
        # the right end of the roof, receding in depth: the hip in shade, the gable triangle in light
        bx, by = cx + bw + dx * .45, yb + dy * .45
        self.path('side', [('M', cx + rw, top), ('L', cx + rw + dx * .32, top + dy * .32), ('L', bx, by),
                           ('Q', cx + half * .9 + dx * .4, b + h * .1 + dy * .4, tipr + dx * .3, b + curl + dy * .3 + .2),
                           ('L', tipr, b + curl), ('L', cx + bw, yb), ('Z',)])
        if gable:
            self.poly('line', cx + rw + dx * .3, top + dy * .3 - .2, cx + bw + .3, yb + .5, bx - .1, by + .5)
            gx = (cx + rw + dx * .3 + cx + bw + .3 + bx) / 3; gy = (top + dy * .3 + yb + by + 1) / 3
            self.oval('dark', gx, gy, .45, .55)
            self.line('dark', .12, cx + bw + .3, yb + .5, bx - .1, by + .5)
        # the long slope
        self.path('front', [('M', tipl, b + curl), ('Q', cx - half * .86, b + h * .12, cx - bw, yb), ('L', cx - rw, top), ('L', cx + rw, top),
                            ('L', cx + bw, yb), ('Q', cx + half * .86, b + h * .12, tipr, b + curl),
                            ('Q', cx + half * .9, b - .1, cx + half * .7, b - .6), ('L', cx - half * .7, b - .6),
                            ('Q', cx - half * .9, b - .1, tipl, b + curl), ('Z',)])
        for k in range(tiles + 1):
            u = k / tiles
            self.line('dark', .16, cx + (u - .5) * 2 * rw, top - .2, cx + (u - .5) * 2 * half * .8, b - .2)
        if brk < .98:
            self.line('dark', .22, cx - bw, yb, cx + bw, yb)
        # hip ridges, sweeping out to the tips
        for sgn in (-1, 1):
            self.line('line', .45, cx + sgn * bw, yb, cx + sgn * half * .9, b + h * .14, cx + sgn * (half + curl * .7), b + curl * .85)
        # the eave board along the bottom, with the round tile ends under it
        self.path('line', [('M', tipl, b + curl), ('Q', cx - half * .9, b - .1, cx - half * .7, b - .6), ('L', cx + half * .7, b - .6),
                           ('Q', cx + half * .9, b - .1, tipr, b + curl), ('L', tipr - .6, b + curl - .2),
                           ('Q', cx + half * .88, b + .5, cx + half * .7, b + .2), ('L', cx - half * .7, b + .2),
                           ('Q', cx - half * .88, b + .5, tipl + .6, b + curl - .2), ('Z',)])
        n = int(half * 1.4)
        for k in range(n):
            x = cx - half * .7 + 1.4 * half * (k + .5) / n
            self.oval('dark', x, b - .85, .18, .18)
        # the ridge, slightly sagging, with swallowtail ends and the finial
        if swallow:
            self.path('front', [('M', cx - rw, top), ('Q', cx, top - .5, cx + rw, top), ('L', cx + rw, top + 1.4),
                                ('Q', cx, top + .8, cx - rw, top + 1.4), ('Z',)])
            self.line('line', .3, cx - rw + .6, top + .7, cx, top + .35, cx + rw - .6, top + .7)
            for k in range(6):
                x = cx - rw * .8 + k * rw * .32; self.poly('dark', x - .35, top + .55, x + .35, top + .55, x + .35, top + .9, x - .35, top + .9)
            for sgn in (-1, 1):
                x0 = cx + sgn * rw
                self.path('front', [('M', x0 - sgn * .6, top), ('Q', x0 + sgn * 2.4, top + .2, x0 + sgn * 3.0, top + 3.6),
                                    ('L', x0 + sgn * 2.4, top + 3.2), ('Q', x0 + sgn * 1.6, top + 1.5, x0 - sgn * .6, top + 1.4), ('Z',)])
                self.path('front', [('M', x0 + sgn * 1.0, top + 1.1), ('Q', x0 + sgn * 2.0, top + 1.8, x0 + sgn * 1.8, top + 4.0),
                                    ('L', x0 + sgn * 1.4, top + 3.6), ('Q', x0 + sgn * 1.4, top + 2.2, x0 + sgn * .7, top + 1.4), ('Z',)])
        else:
            self.poly('top', cx - rw, top, cx + rw, top, cx + rw + dx * .9, top + dy * .9, cx - rw + dx * .9, top + dy * .9)
        if finial:
            self.poly('front', cx - 1.6, top + 1.2, cx + 1.6, top + 1.2, cx + .9, top + 2.0, cx - .9, top + 2.0)
            self.oval('front', cx, top + 2.8, 1.0, 1.0)
            self.oval('line', cx - .3, top + 3.0, .35, .35)
            self.poly('front', cx - .5, top + 3.6, cx + .5, top + 3.6, cx + .12, top + 6.0, cx - .12, top + 6.0)
            self.oval('front', cx, top + 4.6, .7, .45)

    def balustrade(self, l, r, b, h, n, role='line'):
        """A white stone balustrade: rails, posts with caps and pierced panels."""
        self.poly(role, l, b, r, b, r, b + .5, l, b + .5)
        self.poly(role, l, b + h - .55, r, b + h - .55, r, b + h, l, b + h)
        step = (r - l) / n
        for k in range(n + 1):
            x = l + k * step
            self.poly(role, x - .3, b, x + .3, b, x + .3, b + h + .45, x - .3, b + h + .45)
            if k < n:
                self.poly(role, x + .3, b + .5, x + step - .3, b + .5, x + step - .3, b + h - .55, x + .3, b + h - .55)
                self.poly('dark', x + step * .3, b + h * .3, x + step * .7, b + h * .3, x + step * .7, b + h * .62, x + step * .3, b + h * .62)

    def brackets(self, l, r, y, n, h=1.0):
        """The row of bracket sets (dougong) under an eave."""
        self.poly('dark', l, y - h, r, y - h, r, y, l, y)
        for k in range(n):
            x = l + (r - l) * (k + .5) / n
            self.poly('line', x - .45, y - h * .9, x + .45, y - h * .9, x + .7, y - h * .25, x - .7, y - h * .25)

    def bricks(self, l, b, r, t, course=1.2, brick=2.6, w=.12, role='dark'):
        j = 0; y = b + course
        while y < t - .05:
            self.line(role, w, l, y, r, y)
            off = brick / 2 if j % 2 else 0; x = l + off + brick
            while x < r - .1:
                self.line(role, w, x, y - course, x, y); x += brick
            y += course; j += 1

    def groof(self, cx, b, half, h, curl=3.0, d=6.0, gable=.46, brk=.4, tiles=22):
        """A hip-and-gable roof seen from its gable end: the hipped skirt with upswept eave tips, the white
        gable with its round ornament and curled bargeboard ends, the finial on top, and the long slope
        with its ridge receding to the right."""
        dx, dy = d * SX, d * SY
        top = b + h; yg = b + h * brk; hg = half * gable
        tipl, tipr = cx - half - curl, cx + half + curl
        # the right end of the skirt, receding in shade
        self.poly('side', cx + half * .8, b + h * .18, cx + half * .8 + dx, b + h * .18 + dy, tipr + dx * .8, b + curl + dy * .8, tipr, b + curl)
        # the hipped skirt in front
        self.path('front', [('M', tipl, b + curl), ('Q', cx - half * .86, b + h * .1, cx - hg - .6, yg), ('L', cx + hg + .6, yg),
                            ('Q', cx + half * .86, b + h * .1, tipr, b + curl),
                            ('Q', cx + half * .9, b - .1, cx + half * .7, b - .6), ('L', cx - half * .7, b - .6),
                            ('Q', cx - half * .9, b - .1, tipl, b + curl), ('Z',)])
        for k in range(tiles + 1):
            u = k / tiles
            self.line('dark', .14, cx + (u - .5) * 2 * (hg + .4), yg - .2, cx + (u - .5) * 2 * half * .8, b - .3)
        for sgn in (-1, 1):
            self.line('line', .45, cx + sgn * (hg + .6), yg, cx + sgn * half * .9, b + h * .12, cx + sgn * (half + curl * .7), b + curl * .85)
        self.path('line', [('M', tipl, b + curl), ('Q', cx - half * .9, b - .1, cx - half * .7, b - .6), ('L', cx + half * .7, b - .6),
                           ('Q', cx + half * .9, b - .1, tipr, b + curl), ('L', tipr - .7, b + curl - .3),
                           ('Q', cx + half * .88, b + .4, cx + half * .7, b + .1), ('L', cx - half * .7, b + .1),
                           ('Q', cx - half * .88, b + .4, tipl + .7, b + curl - .3), ('Z',)])
        n = int(half * 1.3)
        for k in range(n):
            self.oval('dark', cx - half * .7 + 1.4 * half * (k + .5) / n, b - .95, .2, .2)
        # the gable: a light pediment with slightly hollow sides, framed by dark bargeboards
        self.path('line', [('M', cx - hg, yg), ('Q', cx - hg * .45, yg + (top - yg) * .45, cx, top), ('Q', cx + hg * .45, yg + (top - yg) * .45, cx + hg, yg), ('Z',)])
        self.poly('front', cx - hg, yg, cx + hg, yg, cx + hg, yg + .7, cx - hg, yg + .7)
        self.oval('dark', cx, yg + (top - yg) * .36, hg * .2, hg * .2)
        self.oval('line', cx, yg + (top - yg) * .36, hg * .12, hg * .12)
        for sgn in (-1, 1):
            self.path('front', [('M', cx, top + .6), ('Q', cx + sgn * hg * .45, yg + (top - yg) * .45 + .6, cx + sgn * (hg + .7), yg + .2),
                                ('L', cx + sgn * hg, yg), ('Q', cx + sgn * hg * .45, yg + (top - yg) * .45, cx, top), ('Z',)])
            x0 = cx + sgn * hg
            self.path('front', [('M', x0, yg), ('Q', x0 + sgn * 1.8, yg + .2, x0 + sgn * 2.0, yg + 2.6), ('L', x0 + sgn * 1.5, yg + 2.2),
                                ('Q', x0 + sgn * 1.3, yg + 1.0, x0 - sgn * .2, yg + .8), ('Z',)])
            self.oval('front', x0 + sgn * 1.9, yg + 2.8, .45, .45)
        # the finial on the apex
        self.poly('front', cx - .9, top + .4, cx + .9, top + .4, cx + .5, top + 1.2, cx - .5, top + 1.2)
        self.oval('front', cx, top + 1.9, .75, .75)
        self.poly('front', cx - .35, top + 2.4, cx + .35, top + 2.4, cx + .08, top + 6.0, cx - .08, top + 6.0)
        self.poly('front', cx - .7, top + 3.6, cx + .7, top + 3.6, cx + .3, top + 4.0, cx - .3, top + 4.0)

    def place(self, fn, ox, oy, s):
        """Draw fn into this pen, scaled by s and moved by (ox, oy)."""
        q = Pen(); fn(q)
        X = lambda x: ox + x * s; Y = lambda y: oy + y * s
        for pr in q.p:
            if pr[0] == 'poly':
                self.p.append(('poly', pr[1], [(X(a), Y(b)) for a, b in pr[2]]))
            elif pr[0] == 'line':
                self.p.append(('line', pr[1], [(X(a), Y(b)) for a, b in pr[2]], pr[3] * s))
            elif pr[0] == 'oval':
                self.p.append(('oval', pr[1], X(pr[2]), Y(pr[3]), pr[4] * s, pr[5] * s))
            else:
                cm = []
                for c in pr[2]:
                    if c[0] == 'Z': cm.append(c)
                    else: cm.append((c[0],) + tuple(X(v) if i % 2 == 0 else Y(v) for i, v in enumerate(c[1:])))
                self.p.append(('path', pr[1], cm))

    def water(self, l, r):
        self.poly('water', l, 0, r, 0, r, -3, l, -3)
        for k in range(7):
            x = l + (r - l) * (k * .14 + .04); y = -.8 - (k % 3) * .7
            self.line('line', .3, x, y, x + (r - l) * .06, y)


LANDMARKS = {}   # id -> (name, width, function)


def landmark(id_, name, width):
    def wrap(fn):
        LANDMARKS[id_] = (name, width, fn); return fn
    return wrap


# ======================================================================== Taiwan
@landmark('taipei101', '臺北 101', 48)
def taipei101(p):
    """Taipei 101: the shopping mall at its foot, the tapering base with the big ruyi emblem and the coin,
    eight flaring eight-floor sections like stacked bamboo or a pagoda, with notched corners and dragon-head
    ornaments, the stepped top and the tall thin spire with its rings."""
    D = 2.8; dx, dy = D * SX, D * SY

    # the mall: a wide low block around the tower's foot, glass bands, entrance canopy
    p.block(-22, 0, 22, 8.4, 7)
    p.poly('line', -22, 8.0, 22, 8.0, 22, 8.4, -22, 8.4)
    for b0, t0 in ((.4, 2.6), (3.6, 5.0), (6.0, 7.4)):
        p.poly('glass', -21.2, b0, 21.2, b0, 21.2, t0, -21.2, t0)
        for k in range(1, 28):
            x = -21.2 + k * 42.4 / 28; p.line('dark', .08, x, b0, x, t0)
    for k in range(14):
        x = -20.4 + k * 3.0
        if abs(x) > 8: p.poly('window', x, 3.9, x + 1.8, 3.9, x + 1.8, 4.7, x, 4.7)
    p.poly('line', -6, 2.8, 6, 2.8, 6, 3.2, -6, 3.2)

    def ruyi(cx, y0, s, role):
        p.path(role, [('M', cx, y0), ('C', cx - 1.3 * s, y0 + 1.0 * s, cx - 2.3 * s, y0 + 1.2 * s, cx - 2.1 * s, y0 + 2.4 * s),
                      ('C', cx - 2.0 * s, y0 + 3.4 * s, cx - .9 * s, y0 + 3.6 * s, cx - .5 * s, y0 + 3.0 * s),
                      ('C', cx - .3 * s, y0 + 3.9 * s, cx + .3 * s, y0 + 3.9 * s, cx + .5 * s, y0 + 3.0 * s),
                      ('C', cx + .9 * s, y0 + 3.6 * s, cx + 2.0 * s, y0 + 3.4 * s, cx + 2.1 * s, y0 + 2.4 * s),
                      ('C', cx + 2.3 * s, y0 + 1.2 * s, cx + 1.3 * s, y0 + 1.0 * s, cx, y0), ('Z',)])

    # the base: tapering, light corner piers, glass with floor lines, the ruyi and the coin
    B0, B1 = 0.0, 22.0
    wb = lambda y: 6.8 - 1.6 * (y - B0) / (B1 - B0)
    p.frustum(-6.8, 6.8, B0, -5.2, 5.2, B1, D)
    p.path('glass', [('M', -6.0, B0 + 8.6), ('L', 6.0, B0 + 8.6), ('L', wb(B1 - .6) - .8, B1 - .6), ('L', -wb(B1 - .6) + .8, B1 - .6), ('Z',)])
    y = 9.6
    while y < B1 - .8:
        p.line('dark', .08, -wb(y) + .8, y, wb(y) - .8, y); y += 1.0
    for u in (-.66, -.33, 0, .33, .66):
        p.line('dark', .08, u * 6.0, 8.6, u * (wb(B1) - .8), B1 - .6)
    p.poly('line', -6.8, 0, -6.0, 0, -4.4, B1, -5.2, B1); p.poly('line', 6.0, 0, 6.8, 0, 5.2, B1, 4.4, B1)
    ruyi(0, 11.8, 1.3, 'line'); ruyi(0, 12.5, .78, 'glass')
    for sgn in (-1, 1):                                                           # the scroll curls of the ruyi head
        p.oval('line', sgn * 2.2, 14.3, .75, .75); p.oval('glass', sgn * 2.2, 14.3, .38, .38)
    p.oval('line', 0, 16.4, .7, .7); p.oval('glass', 0, 16.4, .34, .34)
    p.line('line', .3, 0, 11.8, 0, 9.4)
    p.oval('line', 0, 19.6, 1.6, 1.6); p.oval('glass', 0, 19.6, 1.15, 1.15); p.poly('line', -.45, 19.15, .45, 19.15, .45, 20.05, -.45, 20.05)
    p.poly('line', -5.2, B1 - .4, 5.2, B1 - .4, 5.2, B1, -5.2, B1)

    # eight flaring sections of eight floors
    b0, mh = 22.8, 6.6
    for k in range(8):
        b = b0 + k * mh; t = b + mh
        wl = lambda y, b=b: 4.6 + 1.4 * (y - b) / mh
        p.frustum(-4.6, 4.6, b, -6.0, 6.0, t, D)
        p.path('glass', [('M', -3.9, b + .2), ('L', 3.9, b + .2), ('L', wl(t - .5) - .7, t - .5), ('L', -wl(t - .5) + .7, t - .5), ('Z',)])
        for j in range(1, 8):
            yy = b + .2 + j * (mh - .7) / 8; w = wl(yy) - .7
            p.line('dark', .08, -w, yy, w, yy)
            if (j * 5 + k * 3) % 4 == 0:
                x = -w + .5 + ((j * 7 + k * 5) % 6) * (2 * w - 1.6) / 6
                p.poly('window', x, yy + .12, x + 1.0, yy + .12, x + 1.0, yy + .62, x, yy + .62)
        for u in (-.6, -.3, 0, .3, .6):
            p.line('dark', .08, u * 3.9, b + .2, u * (wl(t - .5) - .7), t - .5)
        # notched corners: two light steps down each edge
        for sgn in (-1, 1):
            p.path('line', [('M', sgn * 4.6, b), ('L', sgn * 3.9, b), ('L', sgn * (6.0 - .7), t), ('L', sgn * 6.0, t), ('Z',)])
            p.line('dark', .1, sgn * 4.25, b, sgn * 5.65, t)
        # the band at the top of each section and the dragon heads at its corners
        p.poly('line', -6.0, t - .4, 6.0, t - .4, 6.0, t, -6.0, t)
        for sgn in (-1, 1):
            x = sgn * 6.0
            p.path('front', [('M', x, t - .5), ('Q', x + sgn * 1.2, t - .3, x + sgn * 1.3, t + .7), ('L', x + sgn * .8, t + .4),
                             ('Q', x + sgn * .5, t, x - sgn * .2, t - .1), ('Z',)])
    # the stepped top: the observatory floors, then smaller and smaller blocks
    c = b0 + 8 * mh
    p.frustum(-4.4, 4.4, c, -4.0, 4.0, c + 3.8, 2.4)
    p.poly('glass', -3.9, c + .4, 3.9, c + .4, 3.6, c + 3.2, -3.6, c + 3.2)
    for k in range(1, 7):
        x = -3.9 + k * 7.8 / 7; p.line('dark', .08, x, c + .4, x * .93, c + 3.2)
    p.poly('window', -3.4, c + 1.4, 3.4, c + 1.4, 3.3, c + 2.0, -3.3, c + 2.0)
    p.poly('line', -4.0, c + 3.5, 4.0, c + 3.5, 4.0, c + 3.8, -4.0, c + 3.8)
    p.block(-3.1, c + 3.8, 3.1, c + 6.0, 2.0)
    p.block(-2.3, c + 6.0, 2.3, c + 7.8, 1.6)
    p.block(-1.5, c + 7.8, 1.5, c + 9.2, 1.2)
    p.block(-.9, c + 9.2, .9, c + 10.6, .8)
    # the spire with its rings and the warning light
    p.poly('front', -.48, c + 10.6, .48, c + 10.6, .13, 100, -.13, 100)
    p.line('line', .1, -.12, c + 10.8, -.05, 99.6)
    for k, y in enumerate((c + 12.6, c + 14.6, c + 16.4, c + 18.0)):
        w = .62 - k * .1; p.poly('line', -w, y, w, y, w, y + .3, -w, y + .3)
    p.oval('glow', 0, 99.5, .6, .6)


@landmark('tamkang_bridge', '淡江大橋', 140)
def tamkang_bridge(p):
    """Danjiang Bridge: a single slender tower standing on inverted-Y legs over the river mouth, one plane
    of fanned stay cables either side, a long thin deck on paired piers."""
    p.water(-70, 70)
    # foundation cap in the water, the two splayed legs, the deck passing between them
    p.block(-11, -1.2, 11, 1.4, 3.0)
    p.poly('side', 8.4, 1.4, 9.4, 1.9, 2.5, 25.3, 1.9, 25)
    for sgn in (-1, 1):
        p.poly('front', sgn * 8.4, 1.4, sgn * 5.8, 1.4, sgn * .9, 25, sgn * 1.9, 25)
    p.line('line', .3, -7.6, 1.6, -1.2, 24)
    # paired approach piers with caps, smaller toward the banks
    for x in (-68, -60, -52, -44, 44, 52, 60, 68):
        for o in (-.9, .9):
            p.poly('front', x + o - .45, 0, x + o + .45, 0, x + o + .35, 8.2, x + o - .35, 8.2)
        p.poly('side', x + .45, 0, x + .9, .3, x + .9, 8.2, x + .45, 8.2)
        p.block(x - 1.8, 7.6, x + 1.8, 8.4, 1.0)
    # the deck: a slim box girder with a lit edge, railings and street lamps
    p.poly('side', -70, 8.4, 70, 8.4, 70, 9.0, -70, 9.0)
    p.poly('front', -70, 9.0, 70, 9.0, 70, 11.0, -70, 11.0)
    p.poly('line', -70, 10.5, 70, 10.5, 70, 10.8, -70, 10.8)
    p.poly('window', -70, 9.4, 70, 9.4, 70, 9.7, -70, 9.7)
    p.poly('top', -70, 11.0, 70, 11.0, 70, 11.5, -70, 11.5)
    p.line('dark', .14, -70, 12.0, 70, 12.0)
    for k in range(47):
        x = -69 + k * 3
        p.line('dark', .1, x, 11.0, x, 12.0)
        if k % 2 == 0 and abs(x) > 4:
            p.line('front', .14, x, 11.0, x, 13.4); p.line('front', .14, x, 13.4, x + .6, 13.5); p.oval('glow', x + .6, 13.3, .3, .3)
    # the tower above the legs: one tapering shaft with a groove, the cable anchor zone, a sloped cap
    p.poly('side', 1.9, 25, 2.6, 25.4, 2.0, 60.4, 1.3, 60)
    p.poly('front', -1.9, 24, 1.9, 24, 1.3, 60, -1.3, 60)
    p.poly('dark', -1.9, 24, 1.9, 24, 1.6, 25.6, -1.6, 25.6)
    p.line('line', .22, -.25, 26, -.15, 58.6)
    p.line('dark', .14, .35, 26, .25, 58.6)
    p.path('front', [('M', -1.3, 60), ('L', 1.3, 60), ('L', 1.0, 63.2), ('Q', .2, 64.2, -.9, 64.6), ('Z',)])
    p.poly('line', -1.3, 59.6, 1.3, 59.6, 1.3, 60.2, -1.3, 60.2)
    p.oval('glow', -.1, 64.4, .55, .55)
    p.oval('glow', 0, 36, .3, .3)
    # one plane of stay cables, fanned: the highest anchor reaches farthest out
    n = 19
    for k in range(n):
        y = 38 + k * (58.6 - 38) / (n - 1)
        reach = 6 + k * (63 - 6) / (n - 1)
        for sgn in (-1, 1):
            p.line('front', .14, sgn * .8, y, sgn * reach, 11.5)
            p.oval('dark', sgn * reach, 11.5, .18, .14)


def _sample(cmds, n=16):
    """A path's outline as a list of points (for working out where lines fall inside it)."""
    pts = []; cur = None; start = None
    for c in cmds:
        if c[0] == 'M':
            cur = c[1:3]; start = cur; pts.append(cur)
        elif c[0] == 'L':
            cur = c[1:3]; pts.append(cur)
        elif c[0] == 'Q':
            for k in range(1, n + 1):
                u = k / n
                pts.append(((1 - u) ** 2 * cur[0] + 2 * (1 - u) * u * c[1] + u * u * c[3], (1 - u) ** 2 * cur[1] + 2 * (1 - u) * u * c[2] + u * u * c[4]))
            cur = c[3:5]
        elif c[0] == 'C':
            for k in range(1, n + 1):
                u = k / n; a = (1 - u) ** 3; b = 3 * (1 - u) ** 2 * u; d = 3 * (1 - u) * u * u; e = u ** 3
                pts.append((a * cur[0] + b * c[1] + d * c[3] + e * c[5], a * cur[1] + b * c[2] + d * c[4] + e * c[6]))
            cur = c[5:7]
    return pts


def _cross(pts, x=None, y=None):
    """Where a vertical (x) or horizontal (y) line crosses the closed outline, in pairs."""
    hits = []
    for (x0, y0), (x1, y1) in zip(pts, pts[1:] + pts[:1]):
        if x is not None and (x0 - x) * (x1 - x) < 0:
            hits.append(y0 + (y1 - y0) * (x - x0) / (x1 - x0))
        if y is not None and (y0 - y) * (y1 - y) < 0:
            hits.append(x0 + (x1 - x0) * (y - y0) / (y1 - y0))
    hits.sort()
    return list(zip(hits[0::2], hits[1::2]))


@landmark('taichung_opera', '臺中國家歌劇院', 92)
def taichung_opera(p):
    """National Taichung Theater: a white box whose walls flow in curves. Openings of glass are cut into
    them - bowls hanging from the roof edge, arches rising from the ground, and S-curved slots running the
    full height - each with a bright rim. On the roof: the garden, the white rings where the curved walls
    come up through it, and the two grey stage towers."""
    l, r, h, d = -42, 38, 28, 14
    dx, dy = d * SX, d * SY

    def bowl(cx, a, yb, skew=0.0, e=0.0):
        a += e; yb -= e
        return [('M', cx - a, h + .01), ('C', cx - a * .66 + skew, h - (h - yb) * .3, cx - a * .7 + skew, yb, cx + skew, yb),
                ('C', cx + a * .7 + skew, yb, cx + a * .66 + skew, h - (h - yb) * .3, cx + a, h + .01), ('Z',)]

    def arch(cx, a, yt, skew=0.0, e=0.0):
        a += e; yt += e
        return [('M', cx - a, 0), ('C', cx - a * .66 + skew, yt * .3, cx - a * .7 + skew, yt, cx + skew, yt),
                ('C', cx + a * .7 + skew, yt, cx + a * .66 + skew, yt * .3, cx + a, 0), ('Z',)]

    def slot(x0b, x1b, x0m, x1m, ym, x0t, x1t, e=0.0):
        x0b, x0m, x0t = x0b - e, x0m - e, x0t - e
        x1b, x1m, x1t = x1b + e, x1m + e, x1t + e
        return [('M', x0b, 0), ('L', x1b, 0), ('C', x1b + (x1m - x1b) * .1, ym * .6, x1m, ym * .7, x1m, ym),
                ('C', x1m, ym + (h - ym) * .35, x1t - (x1t - x1m) * .2, h - 3, x1t, h + .01), ('L', x0t, h + .01),
                ('C', x0t - (x0t - x0m) * .2, h - 3, x0m, ym + (h - ym) * .35, x0m, ym),
                ('C', x0m, ym * .7, x0b + (x0m - x0b) * .1, ym * .6, x0b, 0), ('Z',)]

    openings = [(slot, (-41.2, -35.0, -39.4, -33.2, 13, -41.2, -34.4)),
                (bowl, (-23.5, 6.2, 12.0, .8)), (arch, (-19.6, 5.4, 10.4, -.6)),
                (slot, (-10.6, -3.4, -7.6, -1.4, 15, -11.8, -2.6)),
                (bowl, (10.6, 6.6, 9.6, -.6)), (arch, (14.2, 5.0, 12.6, .8)),
                (slot, (24.4, 31.0, 26.2, 31.8, 13.6, 22.8, 30.6))]

    # the side face, with one tall opening
    p.poly('side', r, 0, r + dx, dy, r + dx, h + dy, r, h)
    for u0, u1, um0, um1 in ((.14, .34, .22, .42), (.58, .80, .52, .74)):
        q = [(u0, 0), (u1, 0), (um1, h * .5), (u1 - .03, h), (u0 + .03, h), (um0, h * .5)]
        p.poly('top', *[v for u, y in q for v in (r + dx * u - .25, y + dy * u)])
        p.poly('dark', *[v for u, y in q for v in (r + dx * u, y + dy * u)])
    # the roof: the garden deck, where the walls come up through it as white rings, and the stage towers
    p.poly('line', l, h, r, h, r + dx, h + dy, l + dx, h + dy)
    for x, y, rx in ((-30, .30, 3.6), (-18, .62, 4.4), (-4, .36, 3.4), (12, .70, 4.0), (26, .40, 3.2), (-36, .78, 2.6)):
        cx, cy = x + dx * y, h + dy * y
        p.oval('side', cx + .5, cy + .6, rx + .6, rx * .34 + .2)
        p.oval('top', cx, cy + .9, rx, rx * .32)
        p.oval('dark', cx, cy + 1.0, rx * .7, rx * .2)
    for x, y in ((-24, .2), (-10, .5), (4, .25), (18, .2), (30, .62), (-38, .45)):
        p.oval('side', x + dx * y, h + dy * y + .4, 2.4, .7)
    p.block(-26 + dx * .45, h + dy * .45, -10 + dx * .45, h + 6.4 + dy * .45, 4.4)
    p.block(2 + dx * .5, h + dy * .5, 20 + dx * .5, h + 8.2 + dy * .5, 4.4)
    for x0, x1, y0, y1, u in ((-26, -10, h, h + 6.4, .45), (2, 20, h, h + 8.2, .5)):
        for k in range(1, 4):
            yy = y0 + k * (y1 - y0) / 4 + dy * u
            p.line('dark', .1, x0 + dx * u, yy, x1 + dx * u, yy)
    # the white front wall
    p.poly('top', l, 0, r, 0, r, h, l, h)
    p.poly('line', l, h - .5, r, h - .5, r, h, l, h)
    # the openings: a bright rim, the glass with its mullions and floors, the lit rooms behind
    for fn, args in openings:
        p.path('line', fn(*args, e=.7))
        cmd = fn(*args)
        p.path('dark', cmd)
        pts = _sample(cmd)
        xs = [x for x, _ in pts]
        x = min(xs) + .9
        while x < max(xs):
            for y0, y1 in _cross(pts, x=x):
                p.line('glass', .12, x, y0, x, y1)
            x += 1.2
        for yy in (5.6, 11.2, 16.8, 22.4):
            for x0, x1 in _cross(pts, y=yy):
                p.line('glass', .26, x0, yy, x1, yy)
                if x1 - x0 > 2.2:
                    p.poly('window', x0 + .4, yy + .5, x1 - .4, yy + .5, x1 - .4, yy + 1.3, x0 + .4, yy + 1.3)
    # a few round lights set in the white wall, and the plaza edge
    for x, y in ((-30, 21), (-14, 6), (1, 23), (19, 20), (34, 8), (-27, 4)):
        p.oval('side', x, y, .35, .35)
    p.poly('water', l - 2, -.2, r + 6, -.2, r + 6, -1.6, l - 2, -1.6)


@landmark('chihkan_tower', '赤崁樓', 122)
def chihkan(p):
    """Chihkan Tower seen from the front lawn: the Haishen Temple hall on its grey stone terrace, with the
    Wenchang Pavilion rising behind it on the right. Each hall: a red brick ground floor behind red columns
    and a brick-patterned balustrade, a wide skirt roof, an upper floor of red columns and lattice windows
    behind a white balcony, and a hip-and-gable roof showing its white gable, curled bargeboards and finial.
    In front stand the nine stone tablets on their turtle bases."""

    def hall(q):
        # ground floor: brick wall, barred arch window, red columns, the dark veranda on the right
        q.block(-28.6, 18, 28.0, 27.6, 9)
        q.bricks(-28.6, 18, 28.0, 27.6, .9, 2.2, .1)
        q.poly('dark', 22.4, 18, 28.0, 18, 28.0, 27.6, 22.4, 27.6)
        q.path('line', [('M', -5.8, 18), ('L', -5.8, 22.4), ('Q', -5.8, 24.8, -.4, 24.8), ('Q', 5.0, 24.8, 5.0, 22.4), ('L', 5.0, 18), ('Z',)])
        q.path('glass', [('M', -5.0, 18.4), ('L', -5.0, 22.3), ('Q', -5.0, 24.0, -.4, 24.0), ('Q', 4.2, 24.0, 4.2, 22.3), ('L', 4.2, 18.4), ('Z',)])
        for k in range(1, 12):
            x = -5.0 + k * 9.2 / 12; q.line('dark', .16, x, 18.4, x, 23.9)
        q.poly('window', -4.2, 18.6, 3.4, 18.6, 3.4, 21.4, -4.2, 21.4)
        for x in (-28.8, -9.6, 9.6, 27.6):
            q.poly('dark', x - .7, 18, x + .7, 18, x + .7, 27.6, x - .7, 27.6)
            q.poly('line', x - .9, 18, x + .9, 18, x + .9, 18.5, x - .9, 18.5)
        for x in (-19.2, 18.6):
            q.poly('line', x - 1.6, 24.2, x + 1.6, 24.2, x + 1.6, 26.2, x - 1.6, 26.2)
            q.poly('glass', x - 1.1, 24.6, x + 1.1, 24.6, x + 1.1, 25.8, x - 1.1, 25.8)
        q.brackets(-29.6, 28.6, 27.8, 18, 1.0)
        # brick-panel balustrade along the terrace edge
        q.poly('line', -30.8, 13.8, 30.8, 13.8, 30.8, 14.4, -30.8, 14.4)
        q.poly('line', -30.8, 17.4, 30.8, 17.4, 30.8, 18.0, -30.8, 18.0)
        for k in range(9):
            x0 = -30.8 + k * 61.6 / 8
            q.poly('line', x0 - .5, 13.8, x0 + .5, 13.8, x0 + .5, 18.6, x0 - .5, 18.6)
            if k < 8:
                x1 = x0 + 61.6 / 8
                q.poly('front', x0 + .5, 14.4, x1 - .5, 14.4, x1 - .5, 17.4, x0 + .5, 17.4)
                for j in range(3):
                    for i in range(5):
                        cx_ = x0 + 1.3 + i * (x1 - x0 - 2.0) / 4; cy_ = 14.9 + j * 1.0
                        q.poly('dark', cx_ - .3, cy_, cx_ + .3, cy_, cx_ + .3, cy_ + .55, cx_ - .3, cy_ + .55)
        # the wide skirt roof
        q.xroof(0, 28.6, 33.6, 4.4, 3.6, 4, ridge=.68, brk=.99, swallow=False, finial=False, gable=False, tiles=32)
        # upper floor: white balcony, blue walls with red-framed windows, red columns, a dark doorway
        q.block(-20.6, 33.2, 20.6, 43.6, 6)
        q.poly('glass', -20.0, 35.8, 20.0, 35.8, 20.0, 41.8, -20.0, 41.8)
        for x0 in (-17.0, -12.4, -6.6, 6.2, 11.6):
            q.poly('front', x0, 36.6, x0 + 4.0, 36.6, x0 + 4.0, 41.2, x0, 41.2)
            q.poly('line', x0 + .5, 37.1, x0 + 3.5, 37.1, x0 + 3.5, 40.7, x0 + .5, 40.7)
            q.poly('window', x0 + .8, 37.4, x0 + 1.85, 37.4, x0 + 1.85, 40.4, x0 + .8, 40.4)
            q.poly('window', x0 + 2.15, 37.4, x0 + 3.2, 37.4, x0 + 3.2, 40.4, x0 + 2.15, 40.4)
        q.poly('dark', -1.8, 35.8, 2.6, 35.8, 2.6, 41.4, -1.8, 41.4)
        for x in (-18.6, -9.6, 0, 8.4, 16.8):
            if x == 0: continue
            q.poly('front', x - .6, 33.2, x + .6, 33.2, x + .6, 43.0, x - .6, 43.0)
        q.balustrade(-22.8, 21.6, 33.2, 2.8, 14)
        q.brackets(-21.4, 21.4, 44.0, 14, 1.4)
        # the hip-and-gable top roof, gable to the front
        q.groof(0, 44.6, 24.6, 9.6, 3.6, 3.5, gable=.46, brk=.36, tiles=26)

    # the Wenchang Pavilion behind on the right, then the Haishen Temple hall
    p.block(4, 0, 60, 17.4, 8, front='top')
    for k in range(1, 7):
        p.line('dark', .1, 33, k * 2.5, 60, k * 2.5)
    p.place(hall, 32, 5.5, .86)
    # the grey stone terrace the hall stands on, with its joints
    p.block(-33, 0, 33, 13.8, 10, front='top')
    for k in range(1, 6):
        p.line('dark', .1, -33, k * 2.3, 33, k * 2.3)
    for k in range(12):
        x = -31 + k * 5.6 + (1.4 if k % 2 else 0); p.line('dark', .1, x, 0, x, 13.8)
    p.place(hall, 0, 0, 1.0)
    # the low wall along the lawn either side of the terrace
    for a, b_ in ((-54, -33), (33, 54)):
        p.block(a, 0, b_, 6.2, 3, front='top')
        p.line('dark', .1, a, 3.1, b_, 3.1)
    # nine stone tablets on turtle bases, lined up in front
    for k in range(9):
        x = -48 + k * 12
        p.oval('dark', x, .9, 3.0, 1.1); p.oval('front', x - 2.6, 1.3, .9, .7)
        p.path('line', [('M', x - 2.9, 1.2), ('L', x + 2.9, 1.2), ('L', x + 2.9, 9.0), ('Q', x + 2.9, 10.6, x + 1.6, 10.6),
                        ('Q', x + .8, 11.2, x, 11.0), ('Q', x - .8, 11.2, x - 1.6, 10.6), ('Q', x - 2.9, 10.6, x - 2.9, 9.0), ('Z',)])
        p.poly('side', x + 2.9, 1.2, x + 3.6, 1.6, x + 3.6, 9.3, x + 2.9, 9.0)
        p.path('dark', [('M', x - 2.2, 8.6), ('Q', x - 2.2, 10.0, x, 10.1), ('Q', x + 2.2, 10.0, x + 2.2, 8.6), ('L', x + 1.7, 8.6),
                        ('Q', x + 1.7, 9.6, x, 9.6), ('Q', x - 1.7, 9.6, x - 1.7, 8.6), ('Z',)])
        p.poly('dark', x - 1.1, 2.6, x + 1.1, 2.6, x + 1.1, 7.8, x - 1.1, 7.8)
        p.poly('line', x - .8, 2.9, x + .8, 2.9, x + .8, 7.5, x - .8, 7.5)
        for j in range(4):
            p.line('dark', .12, x - .5, 3.5 + j * 1.1, x + .5, 3.5 + j * 1.1)


@landmark('kaohsiung85', '高雄 85 大樓', 44)
def kaohsiung85(p):
    """85 Sky Tower, shaped like the character 高: two legs about 35 floors high with an open void between
    them that the sky shows through, a bridging block across the top of the void, the wings with their
    upswept tops reaching the 39th floor, and the straight central tower to the 85th floor with notched
    shoulders, the green pyramid crown, the white antenna base and the antenna."""
    D = 7.0; dx, dy = D * SX, D * SY
    W, T, G = 17.0, 6.6, 4.4        # half widths: wings' outer walls, the tower, the void
    GT = 31.0                       # top of the void (underside of the bridging block)
    WT = 38.0                       # wing roof at the tower; the outer tips rise above it
    RF = 83.6                       # tower roof line

    def floors(l, r, b, t, step=1.0, w=.09, role='dark', every=None):
        k = 1; y = b + step
        while y < t - .05:
            ww = w * 1.8 if every and k % every == 0 else w
            p.line(role, ww, l, y, r, y); y += step; k += 1

    def mullions(l, r, b, t, n, w=.09, role='dark'):
        for k in range(1, n):
            x = l + (r - l) * k / n; p.line(role, w, x, b, x, t)

    def lit(l, r, b, t, n, seed):
        for k in range(n):
            u = ((seed * 37 + k * 53) % 97) / 97; v = ((seed * 11 + k * 29) % 89) / 89
            x = l + u * (r - l - 1.1); y = b + v * (t - b - .8)
            p.poly('window', x, y, x + 1.1, y, x + 1.1, y + .6, x, y + .6)

    # ------------------------------------------------ side faces (right), drawn first
    p.poly('side', W, 0, W + dx, dy, W + dx, WT + 3.4 + dy, W, WT + 3.2)
    floors(W, W + dx, 0, WT + 2, 1.0, .08)          # (drawn as horizontal ticks; fine at this size)
    p.poly('glass', W + dx * .25, 2 + dy * .25, W + dx * .75, 2 + dy * .75, W + dx * .75, WT - 1 + dy * .75, W + dx * .25, WT - 1 + dy * .25)
    p.poly('side', T, WT, T + dx, WT + dy, T + dx, RF + 2.2 + dy, T, RF + 2.2)
    p.poly('glass', T + dx * .3, WT + 1 + dy * .3, T + dx * .7, WT + 1 + dy * .7, T + dx * .7, RF - 1 + dy * .7, T + dx * .3, RF - 1 + dy * .3)

    # ------------------------------------------------ the two legs, each a wing plus the tower's edge running to the ground
    for sgn in (-1, 1):
        out, mid, inn = sgn * W, sgn * T, sgn * G
        # wing outline with its upswept, notched top: rises from the tower toward the outer edge
        a, b_ = min(out, mid), max(out, mid)
        if sgn < 0:
            wing = [('M', out, 0), ('L', mid, 0), ('L', mid, WT), ('C', mid - 4.0, WT + .2, out + 3.2, WT + 1.2, out + 1.6, WT + 5.6),
                    ('L', out + 1.0, WT + 3.9), ('L', out + .5, WT + 4.4), ('L', out, WT + 3.2), ('Z',)]
        else:
            wing = [('M', mid, 0), ('L', out, 0), ('L', out, WT + 3.2), ('L', out - .5, WT + 4.4), ('L', out - 1.0, WT + 3.9),
                    ('L', out - 1.6, WT + 5.6), ('C', out - 3.2, WT + 1.2, mid + 4.0, WT + .2, mid, WT), ('Z',)]
        p.path('front', wing)
        # light coping along the wing top
        p.line('line', .35, *(v for pt in ((mid, WT), (mid + sgn * 3.5, WT + .35), (out - sgn * 3.2, WT + 1.6), (out - sgn * 1.6, WT + 5.6)) for v in pt))
        # the wing's glass: two tall panels (below and above the bridge level) between light frames
        gl, gr = a + 1.1, b_ - 1.0
        for b0, t0 in ((1.6, GT - .6), (GT + 2.4, WT - 1.2)):
            p.poly('line', gl - .45, b0 - .45, gr + .45, b0 - .45, gr + .45, t0 + .45, gl - .45, t0 + .45)
            p.poly('glass', gl, b0, gr, b0, gr, t0, gl, t0)
            floors(gl, gr, b0, t0, 1.0, .08, every=5)
            mullions(gl, gr, b0, t0, 6, .08)
            lit(gl, gr, b0, t0, 10, 3 if sgn < 0 else 7)
        p.poly('dark', a + .5, GT - .4, b_ - .5, GT - .4, b_ - .5, GT + 2.0, a + .5, GT + 2.0)    # mechanical band at the bridge level
        # the leg: the tower's edge bay, from the ground up into the tower
        p.poly('front', min(mid, inn), 0, max(mid, inn), 0, max(mid, inn), GT + 3.4, min(mid, inn), GT + 3.4)
        ll, rr = min(mid, inn) + .7, max(mid, inn) - .7
        p.poly('glass', ll, 1.4, rr, 1.4, rr, GT, ll, GT)
        floors(ll, rr, 1.4, GT, 1.0, .08, every=5)
        mullions(ll, rr, 1.4, GT, 3, .08)
        p.poly('line', mid - .35, 0, mid + .35, 0, mid + .35, RF + 1.2, mid - .35, RF + 1.2)   # pier between wing and leg, up the tower
    # the void: open to the sky. Only the left leg's inner wall shows, receding into the shade.
    p.poly('side', -G, 0, -G + dx * .9, dy * .9, -G + dx * .9, GT, -G, GT)
    for k in range(1, 31):
        p.line('dark', .08, -G, k * 1.0, -G + dx * .9, k * 1.0 + dy * .9)
    p.line('line', .3, G, 0, G, GT)
    # the bridging block over the void, its light underside edge and rows of windows
    p.block(-G - .2, GT, G + .2, GT + 3.4, .6)
    p.poly('line', -G, GT, G, GT, G, GT + .45, -G, GT + .45)
    for k in range(7):
        x = -G + .4 + k * (2 * G - .8) / 7
        p.poly('window', x + .15, GT + 1.2, x + 1.05, GT + 1.2, x + 1.05, GT + 2.6, x + .15, GT + 2.6)

    # ------------------------------------------------ the central tower above the bridge
    tb = GT + 3.4
    p.poly('front', -T, tb, T, tb, T, RF, -T, RF)
    # three bays: glass to the sides, a lighter middle bay with window grid; light pink-tone frames
    for l, r in ((-T + .7, -2.2), (2.2, T - .7)):
        p.poly('glass', l, tb + .3, r, tb + .3, r, RF - .8, l, RF - .8)
        floors(l, r, tb + .3, RF - .8, 1.0, .08, every=5)
        mullions(l, r, tb + .3, RF - .8, 3, .08)
        lit(l, r, tb + .3, RF - .8, 12, 11 if l < 0 else 13)
    for x in (-2.2, 2.2):
        p.poly('line', x - .3, tb, x + .3, tb, x + .3, RF, x - .3, RF)
    y = tb + .6
    while y < RF - 1.4:
        for k in range(3):
            x = -1.6 + k * 1.15; p.poly('glass', x, y, x + .7, y, x + .7, y + .6, x, y + .6)
        y += 1.0
    # mechanical floors: dark bands with rows of slits (ballroom level, 57A, the observatory)
    for yb in (48.4, 61.6, 74.8):
        p.poly('dark', -T + .4, yb, T - .4, yb, T - .4, yb + 1.5, -T + .4, yb + 1.5)
        for k in range(9):
            x = -T + .9 + k * (2 * T - 1.8) / 9; p.poly('line', x, yb + .35, x + .55, yb + .35, x + .55, yb + 1.15, x, yb + 1.15)
    for x in (-T, T - .7):
        p.poly('line', x, tb, x + .7, tb, x + .7, RF + 1.6, x, RF + 1.6)
    # ------------------------------------------------ shoulders, the green pyramid crown, antenna
    for sgn in (-1, 1):
        x0 = sgn * T
        p.path('front', [('M', x0, RF), ('L', x0, RF + 2.4), ('L', x0 - sgn * .6, RF + 2.4), ('L', x0 - sgn * .6, RF + 1.6),
                         ('L', x0 - sgn * 1.2, RF + 1.6), ('L', x0 - sgn * 1.2, RF + 2.8), ('L', x0 - sgn * 1.8, RF + 2.8),
                         ('L', x0 - sgn * 1.8, RF + 1.2), ('L', x0 - sgn * 2.4, RF + 1.2), ('L', x0 - sgn * 2.4, RF), ('Z',)])
    p.poly('front', -T + 2.4, RF, T - 2.4, RF, T - 2.4, RF + 1.4, -T + 2.4, RF + 1.4)
    p.poly('front', -4.6, RF + 1.0, 4.6, RF + 1.0, 4.2, RF + 1.6, -4.2, RF + 1.6)
    p.poly('side', 4.2, RF + 1.4, 4.2 + dx * .6, RF + 1.4 + dy * .6, .3 + dx * .3, 92.6 + dy * .3, 0, 92.6)
    p.path('top', [('M', -4.2, RF + 1.4), ('L', 4.2, RF + 1.4), ('Q', 1.9, 88.6, 0, 92.6), ('Q', -1.9, 88.6, -4.2, RF + 1.4), ('Z',)])
    for k, y in enumerate((86.0, 87.6, 89.2, 90.8)):
        w = 3.4 - k * .8; p.line('line', .16, -w, y, w, y)
    p.line('dark', .14, 0, RF + 1.4, 0, 92.4)
    p.poly('line', -.9, 92.2, .9, 92.2, .7, 94.6, -.7, 94.6)
    for y in (92.9, 93.7):
        p.line('dark', .12, -.8, y, .8, y)
    p.poly('line', -.32, 94.6, .32, 94.6, .12, 99.4, -.12, 99.4)
    for k, y in enumerate((95.6, 96.8, 97.9)):
        w = .55 - k * .1; p.poly('line', -w, y, w, y, w, y + .3, -w, y + .3)
    p.oval('glow', 0, 99.6, .55, .55)
    p.oval('glow', -T + .4, RF + 2.4, .3, .3); p.oval('glow', T - .4, RF + 2.4, .3, .3)
    # street plinth on either side of the void
    for sgn in (-1, 1):
        a, b_ = sorted((sgn * (W + 1.6), sgn * G))
        p.poly('dark', a, 0, b_, 0, b_, 1.4, a, 1.4)
        for k in range(5):
            x = a + .6 + k * (b_ - a - 1.2) / 5; p.poly('window', x, .3, x + (b_ - a) / 7, .3, x + (b_ - a) / 7, 1.1, x, 1.1)


@landmark('hsinchu_gate', '新竹迎曦門', 54)
def hsinchu_gate(p):
    """Yingxi Gate, Hsinchu's East Gate: a battered stone gate with a round arched passage and a name
    plaque, a crenellated parapet, and a gate tower with double eaves and a decorated frieze."""
    p.water(-28, 28)
    # the stone gate, slightly battered, coursed blocks, the arch with its ring of voussoirs
    p.frustum(-20, 20, 0, -18.8, 18.8, 22, 9)
    p.poly('dark', -20, 0, 20, 0, 19.9, 1.2, -19.9, 1.2)
    j = 0; y = 1.2
    while y < 21.8:
        y2 = min(22, y + 2.0); wl = 20 - 1.2 * y2 / 22
        p.line('dark', .14, -wl, y2, wl, y2)
        off = 1.7 if j % 2 else 0; x = -wl + 3.4 + off
        while x < wl - .5:
            if abs(x) > 7.6 or y > 17.4:
                p.line('dark', .14, x, y, x, y2)
            x += 3.4
        y = y2; j += 1
    p.path('dark', [('M', -5.2, 0), ('L', -5.2, 10), ('Q', -5.2, 15.4, 0, 15.4), ('Q', 5.2, 15.4, 5.2, 10), ('L', 5.2, 0), ('Z',)])
    p.path('side', [('M', 2.6, 0), ('L', 5.2, 0), ('L', 5.2, 10), ('Q', 5.2, 15.4, 0, 15.4), ('Q', 3.0, 14.4, 3.2, 10), ('L', 3.2, 0), ('Z',)])
    p.path('glass', [('M', -2.8, 0), ('L', -2.8, 8.6), ('Q', -2.8, 11.6, -.4, 11.6), ('Q', 2.0, 11.6, 2.0, 8.6), ('L', 2.0, 0), ('Z',)])   # light through the passage
    p.path('line', [('M', -7, 10), ('Q', -7, 17.2, 0, 17.2), ('Q', 7, 17.2, 7, 10), ('L', 5.2, 10), ('Q', 5.2, 15.4, 0, 15.4), ('Q', -5.2, 15.4, -5.2, 10), ('Z',)])
    for k in range(13):
        a = pi * (k + .5) / 13; ca, sa = cos(a), sin(a)
        p.line('dark', .12, 5.2 * ca, 10 + 5.4 * sa, 7 * ca, 10 + 7.2 * sa)
    p.poly('line', -3.6, 17.8, 3.6, 17.8, 3.6, 20.4, -3.6, 20.4)
    p.poly('dark', -3.1, 18.2, 3.1, 18.2, 3.1, 20.0, -3.1, 20.0)
    for k in range(3):
        x = -2.1 + k * 2.1; p.poly('line', x - .55, 18.6, x + .55, 18.6, x + .55, 19.6, x - .55, 19.6)
    p.poly('line', -19, 21.4, 19, 21.4, 19, 22.2, -19, 22.2)
    # the gate tower: a hall of red columns and lattice walls, set back on the platform
    t0, t1 = 22.2, 31.8
    p.block(-12.5, t0, 12.5, t1, 6)
    for k in range(8):
        x = -12 + k * 24 / 7
        p.poly('dark', x - .5, t0, x + .5, t0, x + .5, t1, x - .5, t1)
    for k in range(7):
        x0 = -11.5 + k * 24 / 7 + .2; x1 = x0 + 2.4
        p.poly('glass', x0, t0 + 2.4, x1, t0 + 2.4, x1, t1 - 1.6, x0, t1 - 1.6)
        for jj in range(1, 3):
            p.line('dark', .12, x0 + jj * (x1 - x0) / 3, t0 + 2.4, x0 + jj * (x1 - x0) / 3, t1 - 1.6)
        if k in (2, 3, 4):
            p.poly('window', x0 + .4, t0 + 3, x1 - .4, t0 + 3, x1 - .4, t1 - 2.4, x0 + .4, t1 - 2.4)
    p.brackets(-12.5, 12.5, t1 + .2, 10, 1.1)
    # lower eave, the frieze between the eaves, the upper hall and the upper roof
    p.xroof(0, t1 + 1.0, 17.5, 5.0, 3.2, 5, ridge=.68, brk=.99, swallow=False, finial=False, gable=False, tiles=22)
    f0, f1 = t1 + 4.6, t1 + 8.4
    p.block(-10.6, f0, 10.6, f1, 4)
    p.poly('line', -10.6, f0 + .6, 10.6, f0 + .6, 10.6, f1 - .6, -10.6, f1 - .6)
    for k in range(8):
        x = -9.6 + k * 2.6
        p.poly('dark', x, f0 + 1.9, x + .9, f0 + 1.2, x + 1.8, f0 + 1.9, x + .9, f0 + 2.6)
    p.brackets(-10.6, 10.6, f1 + .2, 8, 1.0)
    p.xroof(0, f1 + .9, 15.6, 10.6, 3.6, 5, ridge=.5, brk=.5, tiles=20)
    # the crenellated parapet along the front edge of the platform, with loopholes
    for k in range(9):
        x = -18.6 + k * 4.4
        p.block(x, 22.2, x + 2.6, 24.6, 1.4)
        p.poly('dark', x + 1.0, 23.0, x + 1.6, 23.0, x + 1.6, 23.9, x + 1.0, 23.9)
    p.poly('front', -18.8, 22.2, 18.8, 22.2, 18.8, 22.8, -18.8, 22.8)


@landmark('grand_hotel', '圓山大飯店', 96)
def grand_hotel(p):
    """The Grand Hotel on its hill: a long fourteen-floor palace block of red columns and balconies under
    a huge double-eaved hip-and-gable roof, a lower wing either side with its own roof."""
    # the hill and its trees
    p.path('side', [('M', -48, 0), ('Q', -40, 9, -24, 12), ('L', 24, 12), ('Q', 40, 9, 48, 0), ('Z',)])
    for k in range(13):
        x = -44 + k * 7.3; y = 2 + 6 * (1 - abs(x) / 48)
        p.oval('dark', x, y + 1.6, 3.4, 2.2); p.oval('side', x - .8, y + 2.2, 1.8, 1.1)
    def block(l, r, b, t, floors, roof_h, d=8):
        p.block(l, b, r, t, d)
        fh = (t - b - 1.0) / floors
        for j in range(floors):
            y = b + .6 + j * fh
            p.poly('line', l + .4, y, r - .4, y, r - .4, y + .35, l + .4, y + .35)          # white balcony rail
            n = int((r - l) / 2.4)
            for i in range(n):
                x = l + .8 + i * (r - l - 1.6) / n
                p.poly('glass', x + .25, y + .55, x + (r - l - 1.6) / n - .25, y + .55, x + (r - l - 1.6) / n - .25, y + fh - .25, x + .25, y + fh - .25)
                if (i * 7 + j * 3) % 5 == 0:
                    p.poly('window', x + .5, y + .8, x + (r - l - 1.6) / n - .5, y + .8, x + (r - l - 1.6) / n - .5, y + fh - .5, x + .5, y + fh - .5)
        cols = int((r - l) / 4.8)
        for i in range(cols + 1):
            x = l + .3 + i * (r - l - .6) / cols
            p.poly('dark', x - .35, b, x + .35, b, x + .35, t, x - .35, t)
        p.brackets(l, r, t + .1, int((r - l) / 2.2), 1.0)
    # the wings
    block(-47, -28, 12, 26, 6, 0, 7)
    block(28, 47, 12, 26, 6, 0, 7)
    p.xroof(-37.5, 26.8, 10.5, 4.2, 2.4, 4, ridge=.62, brk=.5, tiles=14)
    p.xroof(37.5, 26.8, 10.5, 4.2, 2.4, 4, ridge=.62, brk=.5, tiles=14)
    # the main block, then its two eaves and the great roof
    block(-30, 30, 12, 50, 14, 0, 9)
    p.poly('line', -30, 12, 30, 12, 30, 13.4, -30, 13.4)
    p.path('dark', [('M', -3.4, 12), ('L', -3.4, 16), ('Q', -3.4, 18.4, 0, 18.4), ('Q', 3.4, 18.4, 3.4, 16), ('L', 3.4, 12), ('Z',)])
    p.xroof(0, 51.0, 35, 5.0, 3.4, 5, ridge=.84, brk=.99, swallow=False, finial=False, gable=False, tiles=40)
    p.block(-27, 55.4, 27, 58.4, 6)
    p.brackets(-27, 27, 58.5, 24, 1.0)
    p.xroof(0, 59.2, 33, 14.5, 4.0, 5, ridge=.6, brk=.48, tiles=36)


@landmark('cks_memorial', '中正紀念堂', 90)
def cks_memorial(p):
    """National Chiang Kai-shek Memorial Hall: a white hall on a three-tiered white base reached by a wide
    flight of steps, under a blue octagonal double-eaved roof rising to a golden point."""
    # the stepped white base
    p.block(-40, 0, 40, 5, 12, front='line')
    p.block(-33, 5, 33, 10, 10, front='line')
    p.block(-27, 10, 27, 14, 8, front='line')
    for y0, y1, l, r in ((0, 5, -40, 40), (5, 10, -33, 33), (10, 14, -27, 27)):
        p.line('dark', .14, l, y1 - .6, r, y1 - .6)
        for k in range(int((r - l) / 2.2)):
            x = l + 1 + k * 2.2; p.line('dark', .1, x, y0 + .4, x, y1 - .9)
    # the great flight of steps up the middle, with its carved ramp
    for k in range(18):
        y = k * .78; w = 9.5 - k * .12
        p.poly('top', -w, y, w, y, w, y + .3, -w, y + .3)
        p.line('dark', .1, -w, y + .3, w, y + .3)
    p.poly('front', -2.2, 0, 2.2, 0, 2.2, 14, -2.2, 14)
    for k in range(6):
        p.oval('dark', 0, 1.5 + k * 2.2, 1.2, .7)
    # the hall: white walls, the tall bronze door under its arch, the marble trim
    p.block(-20, 14, 20, 36, 10, front='line')
    p.poly('top', -20, 14, 20, 14, 20, 15.2, -20, 15.2)
    for x in (-20, -14, 14, 20):
        p.poly('top', x - .9, 14, x + .9, 14, x + .9, 36, x - .9, 36)
    p.path('dark', [('M', -5.2, 15.2), ('L', -5.2, 27), ('Q', -5.2, 31.6, 0, 31.6), ('Q', 5.2, 31.6, 5.2, 27), ('L', 5.2, 15.2), ('Z',)])
    p.path('glass', [('M', -4.2, 15.2), ('L', -4.2, 26.6), ('Q', -4.2, 30.4, 0, 30.4), ('Q', 4.2, 30.4, 4.2, 26.6), ('L', 4.2, 15.2), ('Z',)])
    for k in range(1, 5):
        p.line('dark', .14, -4.2 + k * 1.68, 15.2, -4.2 + k * 1.68, 29.8)
    p.poly('window', -3.6, 15.4, 3.6, 15.4, 3.6, 24, -3.6, 24)
    p.poly('line', -6.2, 33.4, 6.2, 33.4, 6.2, 35, -6.2, 35)
    p.poly('front', -2.6, 33.7, 2.6, 33.7, 2.6, 34.7, -2.6, 34.7)
    # the blue octagonal roof: a wide lower eave, a short drum, the upper eave and the golden top
    def eave(b, half, h, curl):
        p.path('front', [('M', -half - curl, b + curl), ('Q', -half * .82, b + h * .15, -half * .55, b + h), ('L', half * .55, b + h),
                         ('Q', half * .82, b + h * .15, half + curl, b + curl), ('Q', half * .9, b - .2, half * .7, b - .7),
                         ('L', -half * .7, b - .7), ('Q', -half * .9, b - .2, -half - curl, b + curl), ('Z',)])
        for k in range(1, 18):
            u = k / 18
            p.line('dark', .14, -half * .55 + 1.1 * half * u, b + h - .2, -half * .8 + 1.6 * half * u, b - .4)
        for sgn in (-.32, .32):
            p.line('line', .4, sgn * half * 1.71, b + h, sgn * half * 2.4, b + curl * .4)
        p.path('line', [('M', -half - curl, b + curl), ('Q', -half * .9, b - .2, -half * .7, b - .7), ('L', half * .7, b - .7),
                        ('Q', half * .9, b - .2, half + curl, b + curl), ('L', half + curl - .7, b + curl - .3),
                        ('Q', half * .88, b + .3, half * .7, b), ('L', -half * .7, b), ('Q', -half * .88, b + .3, -half - curl + .7, b + curl - .3), ('Z',)])
    p.brackets(-20, 20, 36.2, 16, 1.2)
    eave(37.0, 25, 6.0, 3.0)
    p.block(-13, 43, 13, 49, 6, front='line')
    for k in range(9):
        x = -12 + k * 3; p.poly('dark', x, 44, x + 1.4, 44, x + 1.4, 48, x, 48)
    p.brackets(-13, 13, 49.2, 11, 1.0)
    eave(50.0, 17.5, 9.5, 2.8)
    p.poly('front', -7, 59.4, 7, 59.4, 1.2, 64.2, -1.2, 64.2)
    p.poly('line', -1.6, 64.2, 1.6, 64.2, 1.0, 66.0, -1.0, 66.0)
    p.oval('line', 0, 67.2, 1.3, 1.3)
    p.poly('line', -.5, 68.2, .5, 68.2, .12, 72.6, -.12, 72.6)
    p.oval('glow', 0, 67.2, .9, .9)


@landmark('lovers_bridge', '淡水情人橋', 80)
def lovers_bridge(p):
    """Tamsui Lover's Bridge: a white footbridge across the fishermen's wharf, hung from one tall mast that
    leans back like a sail, its cables fanning down to the curving deck."""
    p.water(-40, 40)
    # the gently arched deck with railings and lamps
    deck = [('M', -40, 6.2), ('Q', 0, 11.6, 40, 6.2), ('L', 40, 4.6), ('Q', 0, 10.0, -40, 4.6), ('Z',)]
    p.path('front', deck)
    p.path('side', [('M', -40, 4.6), ('Q', 0, 10.0, 40, 4.6), ('L', 40, 4.0), ('Q', 0, 9.4, -40, 4.0), ('Z',)])
    y = lambda x: 6.2 + 5.4 * (1 - (x / 40) ** 2)
    for k in range(41):
        x = -40 + k * 2
        p.line('line', .12, x, y(x), x, y(x) + 1.4)
    p.path('line', [('M', -40, 7.4), ('Q', 0, 12.8, 40, 7.4), ('L', 40, 7.7), ('Q', 0, 13.1, -40, 7.7), ('Z',)])
    for x in (-34, -22, -10, 10, 22, 34):
        p.line('front', .2, x, y(x), x, y(x) + 3.4); p.oval('glow', x, y(x) + 3.6, .35, .35)
    for x in (-30, 30):
        p.block(x - 1.2, 0, x + 1.2, y(x) - 1.6, 1.6)
    # the leaning mast, a long white blade, and its cables
    mx, mb = 12, y(12)
    p.path('line', [('M', mx - 1.4, mb), ('L', mx + 1.0, mb), ('Q', mx + 5, 40, mx + 14, 78), ('L', mx + 12.6, 78.6), ('Q', mx + 2.4, 42, mx - 1.4, mb), ('Z',)])
    p.path('side', [('M', mx + 1.0, mb), ('Q', mx + 5, 40, mx + 14, 78), ('L', mx + 14.6, 77.2), ('Q', mx + 6, 40, mx + 1.8, mb), ('Z',)])
    p.oval('glow', mx + 13.4, 78.4, .5, .5)
    for k in range(16):
        u = .25 + k * .045
        ax = mx + 14 * u ** 1.6; ay = mb + (78 - mb) * u
        tx = mx - 6 - k * 3.1
        p.line('front', .12, ax, ay, tx, y(tx) + 1.4)
    for k in range(5):
        u = .3 + k * .07
        p.line('front', .12, mx + 14 * u ** 1.6, mb + (78 - mb) * u, mx + 6 + k * 4.4, y(mx + 6 + k * 4.4) + 1.4)
    # fishing boats at the wharf
    for x in (-30, -16, 26):
        p.path('dark', [('M', x - 4, .4), ('L', x + 4, .4), ('L', x + 3, -.8), ('L', x - 3.4, -.8), ('Z',)])
        p.poly('top', x - 1.4, .4, x + 1.2, .4, x + 1.2, 2.0, x - 1.4, 2.0)


@landmark('yehliu_queen', '野柳女王頭', 60)
def yehliu_queen(p):
    """The Queen's Head at Yehliu: a mushroom rock whose slender neck and swept-back head look like a
    queen's profile, standing on the sandstone shelf with the sea behind."""
    p.water(-30, 30)
    # the rock shelf with its honeycomb hollows
    p.path('side', [('M', -30, 0), ('Q', -20, 4.2, -6, 4.6), ('Q', 10, 5.2, 30, 2.0), ('L', 30, 0), ('Z',)])
    p.path('top', [('M', -26, 3.0), ('Q', -12, 5.6, 4, 5.4), ('Q', 16, 5.0, 26, 2.8), ('Q', 10, 4.2, -6, 4.4), ('Q', -18, 4.0, -26, 3.0), ('Z',)])
    for x, y0, r in ((-20, 2.4, .9), (-12, 3.2, 1.2), (-4, 3.4, .7), (8, 3.6, 1.0), (18, 2.8, .8), (24, 1.8, .6)):
        p.oval('dark', x, y0, r, r * .5)
    # the neck: thin, layered, flaring into the shelf
    p.path('front', [('M', -7, 4.6), ('Q', -3.4, 6.2, -2.6, 12), ('Q', -2.4, 17, -3.6, 21), ('L', 2.2, 21.6),
                     ('Q', 1.6, 16, 2.6, 11), ('Q', 3.6, 6.4, 7.4, 4.8), ('Z',)])
    for k in range(9):
        yy = 6 + k * 1.7; w = 2.6 + (1.4 if k < 2 else 0)
        p.line('dark', .14, -w, yy, w - .2, yy + .3)
    p.path('side', [('M', 1.4, 21.4), ('Q', 1.0, 16, 2.0, 11), ('Q', 3.0, 6.6, 7.4, 4.8), ('L', 5.4, 4.8), ('Q', 2.2, 7, 1.0, 11), ('Q', .2, 16, .4, 21.4), ('Z',)])
    # the head: chin, cheek and the long swept-back hair, in layers of sandstone
    head = [('M', -3.8, 21), ('Q', -6.4, 22.0, -6.8, 24.6), ('Q', -7.6, 26.0, -6.6, 27.4), ('Q', -7.2, 29.6, -5.4, 31.8),
            ('Q', -3.2, 35.4, 2.2, 35.2), ('Q', 9.4, 34.4, 14.6, 31.0), ('Q', 17.8, 28.6, 16.8, 27.2),
            ('Q', 12.6, 26.2, 8.4, 25.6), ('Q', 4.4, 24.4, 2.6, 21.4), ('Z',)]
    p.path('front', head)
    p.path('side', [('M', 2.6, 21.4), ('Q', 4.4, 24.4, 8.4, 25.6), ('Q', 12.6, 26.2, 16.8, 27.2), ('Q', 15.6, 25.4, 11.4, 24.6),
                    ('Q', 6.4, 23.4, 4.4, 21.2), ('Z',)])
    for k in range(7):
        yy = 23 + k * 1.75
        p.line('dark', .16, -6.6 + abs(k - 3) * .35, yy, 4 + k * 1.6 - (k > 4) * 3.2, yy + 1.2 + k * .2)
    p.line('line', .25, -5.4, 31.8, 2.2, 35.2, 9.4, 34.4, 14.6, 31.0)
    p.oval('dark', -5.0, 27.8, .45, .3)


@landmark('keelung_sign', '基隆 KEELUNG 地標', 90)
def keelung_sign(p):
    """Keelung from the harbour: the white KEELUNG letters on the green hill above the port, the harbour
    buildings and a ship at the quay."""
    p.water(-45, 45)
    # the hill and its trees
    p.path('water', [('M', -45, 6), ('Q', -32, 30, -8, 34), ('Q', 14, 36, 30, 26), ('Q', 40, 18, 45, 8), ('L', 45, 6), ('Z',)])
    for k in range(22):
        x = -40 + k * 3.9; yy = 8 + 22 * (1 - ((x - 2) / 44) ** 2)
        p.oval('glass', x, yy, 2.4, 1.6)
    # the letters, standing on the slope
    glyphs = {
        'K': [(0, 0, .9, 5), (.9, 2.2, 1.9, 3.0), (1.9, 3.0, 2.9, 5), (1.9, 0, 2.9, 2.2)],
        'E': [(0, 0, .9, 5), (.9, 0, 2.8, .9), (.9, 2.05, 2.4, 2.95), (.9, 4.1, 2.8, 5)],
        'L': [(0, 0, .9, 5), (.9, 0, 2.8, .9)],
        'U': [(0, 0, .9, 5), (2.0, 0, 2.9, 5), (.9, 0, 2.0, .9)],
        'N': [(0, 0, .9, 5), (2.0, 0, 2.9, 5)],
        'G': [(0, 0, .9, 5), (.9, 0, 2.9, .9), (.9, 4.1, 2.9, 5), (2.0, .9, 2.9, 2.6), (1.4, 1.9, 2.0, 2.6)],
    }
    x = -16
    for ch in 'KEELUNG':
        yb = 25.0 + (x + 16) * .03
        for l, b, r, t in glyphs[ch]:
            p.poly('line', x + l, yb + b, x + r, yb + b, x + r, yb + t, x + l, yb + t)
        if ch == 'N':
            p.poly('line', x + .9, yb + 5, x + .9, yb + 3.6, x + 2.0, yb, x + 2.0, yb + 1.4)
        p.line('dark', .25, x, yb - .3, x + 3, yb - .3)
        x += 4.0
    # the harbour front: buildings, the quay, a ship and a crane
    for i, (l, w, h) in enumerate(((-44, 8, 12), (-35, 6, 16), (-28, 9, 10), (-18, 7, 18), (-10, 10, 9), (2, 6, 14), (9, 8, 20), (18, 7, 12), (26, 9, 15))):
        p.block(l, 0, l + w, h, 3, front=('front', 'top', 'front')[i % 3])
        p.windows(l + .6, 1, l + w - .6, h - .8, max(2, int(w / 2)), max(3, int(h / 2.2)), .22, .28)
    p.poly('line', -45, 0, 45, 0, 45, .7, -45, .7)
    p.path('dark', [('M', 22, -.4), ('L', 44, -.4), ('L', 43, -2.4), ('L', 24, -2.4), ('Z',)])
    p.block(30, -.4, 40, 4.6, 3, front='line')
    p.windows(30.6, .4, 39.4, 4, 6, 2, .2, .3)
    p.poly('front', 38, 4.6, 39, 4.6, 39, 8, 38, 8)
    p.poly('front', 36.2, 0, 36.8, 0, 36.8, 24, 36.2, 24); p.poly('front', 28, 22, 44, 22, 44, 23, 28, 23)
    for k in range(6):
        p.line('front', .12, 36.5, 23, 30 + k * 2.6, 22)


@landmark('zhengbin_port', '正濱漁港彩色屋', 90)
def zhengbin_port(p):
    """Zhengbin fishing harbour in Keelung: a row of narrow houses painted each a different colour along
    the water, balconies and windows, fishing boats moored in front, all mirrored in the harbour."""
    p.poly('water', -45, 0, 45, 0, 45, -10, -45, -10)
    tones = ['top', 'front', 'line', 'glass', 'side', 'top', 'line', 'front', 'glass', 'top', 'line', 'front']
    x = -42
    houses = [(6.4, 16), (5.6, 19), (7.0, 14), (6.0, 21), (5.4, 17), (7.2, 15), (6.0, 20), (5.6, 16), (6.6, 18), (5.8, 14), (6.2, 19), (6.6, 16)]
    for i, (w, h) in enumerate(houses):
        tone = tones[i]
        p.poly(tone, x, 0, x + w, 0, x + w, h, x, h)
        p.poly('dark', x - .1, h, x + w + .1, h, x + w + .1, h + .7, x - .1, h + .7)
        floors = int(h / 4.4)
        for j in range(floors):
            yb = 1.4 + j * 4.4
            for k in range(2 if w < 6.2 else 3):
                n = 2 if w < 6.2 else 3; ww = (w - 1.4) / n
                xx = x + .7 + k * ww
                p.poly('dark', xx + .2, yb + 1.2, xx + ww - .2, yb + 1.2, xx + ww - .2, yb + 3.4, xx + .2, yb + 3.4)
                if (i + j + k) % 3 == 0:
                    p.poly('window', xx + .45, yb + 1.45, xx + ww - .45, yb + 1.45, xx + ww - .45, yb + 3.15, xx + .45, yb + 3.15)
            if j > 0:
                p.poly('line', x + .3, yb + .6, x + w - .3, yb + .6, x + w - .3, yb + .95, x + .3, yb + .95)
                for k in range(int(w / .8)):
                    p.line('line', .08, x + .4 + k * .8, yb + .95, x + .4 + k * .8, yb + 1.6)
        # its reflection, broken by ripples
        for j in range(6):
            yy = -.8 - j * 1.4
            p.poly(tone, x + .3 + (j % 2) * .4, yy, x + w - .5 + (j % 2) * .4, yy, x + w - .5 + (j % 2) * .4, yy - .55, x + .3 + (j % 2) * .4, yy - .55)
        x += w + .4
    # fishing boats with their cabins and masts
    for bx in (-36, -18, 4, 26):
        p.path('front', [('M', bx - 7, .8), ('L', bx + 7, .8), ('Q', bx + 6.4, -1.6, bx + 4.6, -1.8), ('L', bx - 5.6, -1.8), ('Z',)])
        p.poly('line', bx - 7, .5, bx + 7, .5, bx + 7, .9, bx - 7, .9)
        p.block(bx - 2.4, .8, bx + 2.6, 3.8, 2, front='top')
        p.poly('glass', bx - 1.8, 2.2, bx + 2.0, 2.2, bx + 2.0, 3.3, bx - 1.8, 3.3)
        p.line('front', .2, bx - 4, .8, bx - 4, 9); p.line('front', .12, bx - 4, 9, bx + 6, .9)
        for k in range(4):
            p.oval('glow', bx - 3.8 + k * 2.6, 6.4 - k * 1.3, .3, .3)


@landmark('daxi_bridge', '大溪橋', 96)
def daxi_bridge(p):
    """Daxi Bridge: a footbridge across the Dahan River, hung between two white bridgehead towers in the
    Baroque style of Daxi's old street fronts, arched gateways and ornamental tops."""
    p.water(-48, 48)
    for x in (-24, 0, 24):
        p.block(x - 1.4, -1, x + 1.4, 6.6, 2)
    p.poly('front', -48, 6.6, 48, 6.6, 48, 8.4, -48, 8.4)
    p.poly('side', -48, 6.0, 48, 6.0, 48, 6.6, -48, 6.6)
    p.line('dark', .14, -48, 9.8, 48, 9.8)
    for k in range(49):
        p.line('dark', .08, -48 + k * 2, 8.4, -48 + k * 2, 9.8)

    def tower(cx):
        p.block(cx - 6, 0, cx + 6, 26, 5, front='line')
        p.path('dark', [('M', cx - 3.2, 6.6), ('L', cx - 3.2, 14), ('Q', cx - 3.2, 17.4, cx, 17.4), ('Q', cx + 3.2, 17.4, cx + 3.2, 14), ('L', cx + 3.2, 6.6), ('Z',)])
        p.path('top', [('M', cx - 4.0, 6.6), ('L', cx - 4.0, 14.2), ('Q', cx - 4.0, 18.4, cx, 18.4), ('Q', cx + 4.0, 18.4, cx + 4.0, 14.2), ('L', cx + 4.0, 6.6),
                       ('L', cx + 3.2, 6.6), ('L', cx + 3.2, 14), ('Q', cx + 3.2, 17.4, cx, 17.4), ('Q', cx - 3.2, 17.4, cx - 3.2, 14), ('L', cx - 3.2, 6.6), ('Z',)])
        for x in (cx - 5.2, cx + 4.2):
            p.poly('top', x, 0, x + 1.0, 0, x + 1.0, 26, x, 26)
        for y in (5.6, 20.4, 25.0):
            p.poly('top', cx - 6.4, y, cx + 6.4, y, cx + 6.4, y + .7, cx - 6.4, y + .7)
        for x in (cx - 3.6, cx + 2.0):
            p.path('dark', [('M', x, 21.4), ('L', x, 23.4), ('Q', x + .8, 24.4, x + 1.6, 23.4), ('L', x + 1.6, 21.4), ('Z',)])
        # the curved Baroque crest with its scrolls and finials
        p.path('line', [('M', cx - 6.4, 25.7), ('Q', cx - 5.4, 28.4, cx - 3.2, 28.6), ('Q', cx - 1.6, 32.4, cx, 32.6), ('Q', cx + 1.6, 32.4, cx + 3.2, 28.6),
                        ('Q', cx + 5.4, 28.4, cx + 6.4, 25.7), ('Z',)])
        p.oval('dark', cx, 29.0, 1.2, 1.2); p.oval('line', cx, 29.0, .7, .7)
        for x in (cx - 6.2, cx + 6.2):
            p.poly('line', x - .6, 25.7, x + .6, 25.7, x + .4, 28.0, x - .4, 28.0); p.oval('line', x, 28.5, .6, .6)
        p.poly('line', cx - .3, 32.6, cx + .3, 32.6, cx + .1, 35, cx - .1, 35); p.oval('glow', cx, 35.2, .4, .4)

    # main cables sagging between the towers, with hangers down to the deck
    for sgn in (-1, 1):
        pass
    cab = lambda x: 25 - 14 * (1 - (x / 30) ** 2)
    pts = []
    for k in range(31):
        x = -30 + k * 2; pts += [x, cab(x)]
    p.line('front', .35, *pts)
    p.line('front', .35, -48, 18, -36, 25)
    p.line('front', .35, 36, 25, 48, 18)
    for k in range(1, 30):
        x = -30 + k * 2; p.line('front', .1, x, cab(x), x, 9.8)
    tower(-33)
    tower(33)
    for x in (-40, -26, 26, 40):
        p.line('front', .25, x, 9.8, x, 12.6); p.oval('glow', x, 12.9, .35, .35)


@landmark('airport_tower', '桃園機場塔台', 44)
def airport_tower(p):
    """Taoyuan Airport's control tower: a slim ribbed shaft that widens into the glass cab at the top,
    its roof and the radar and antennas above, the terminal low beside it."""
    # the terminal behind
    p.block(-22, 0, 22, 9, 8)
    p.path('top', [('M', -23, 9), ('Q', 0, 13.6, 23, 9), ('L', 23, 8.4), ('Q', 0, 12.8, -23, 8.4), ('Z',)])
    p.poly('glass', -21, 1, 21, 1, 21, 7.6, -21, 7.6)
    for k in range(1, 28):
        p.line('dark', .08, -21 + k * 1.5, 1, -21 + k * 1.5, 7.6)
    p.poly('window', -20, 3.4, 20, 3.4, 20, 4.4, -20, 4.4)
    # the shaft: a ribbed column, a little wider at its foot
    p.path('front', [('M', -4.6, 0), ('L', 4.6, 0), ('Q', 3.0, 30, 3.0, 62), ('L', -3.0, 62), ('Q', -3.0, 30, -4.6, 0), ('Z',)])
    p.path('side', [('M', 1.8, 0), ('L', 4.6, 0), ('Q', 3.0, 30, 3.0, 62), ('L', 1.4, 62), ('Q', 1.4, 30, 1.8, 0), ('Z',)])
    for x in (-1.6, 0, 1.0):
        p.line('line', .14, x * 1.4, 0, x, 62)
    for k in range(8):
        p.poly('window', -.4, 8 + k * 6.6, .4, 8 + k * 6.6, .4, 9.6 + k * 6.6, -.4, 9.6 + k * 6.6)
    # the cab: floors below, a flared skirt, the slanting glass, the roof
    p.block(-4.6, 62, 4.6, 66, 2.4)
    p.poly('dark', -4.6, 63.4, 4.6, 63.4, 4.6, 64, -4.6, 64)
    p.path('front', [('M', -4.6, 66), ('L', 4.6, 66), ('L', 7.6, 70), ('L', -7.6, 70), ('Z',)])
    p.path('glass', [('M', -7.6, 70), ('L', 7.6, 70), ('L', 8.8, 76.4), ('L', -8.8, 76.4), ('Z',)])
    for k in range(1, 10):
        x0 = -7.6 + k * 15.2 / 10; x1 = -8.8 + k * 17.6 / 10
        p.line('dark', .14, x0, 70, x1, 76.4)
    p.poly('window', -7.2, 71, 7.2, 71, 7.5, 72.4, -7.5, 72.4)
    p.path('top', [('M', -9.6, 76.4), ('L', 9.6, 76.4), ('L', 7, 78.2), ('L', -7, 78.2), ('Z',)])
    p.poly('side', 9.6, 76.4, 10.6, 77, 7.6, 78.6, 7, 78.2)
    # radar dome and masts
    p.block(-2.4, 78.2, 2.4, 80.4, 1.6)
    p.oval('line', -3.6, 81.6, 1.6, 1.6)
    p.poly('front', 1.6, 80.4, 2.0, 80.4, 1.9, 88, 1.7, 88)
    p.poly('front', -.2, 80.4, .2, 80.4, .1, 85, -.1, 85)
    p.oval('glow', 1.8, 88.2, .45, .45)


@landmark('hsinchu_station', '新竹火車站', 76)
def hsinchu_station(p):
    """Hsinchu Station: the oldest station building still in use in Taiwan, in grey stone, with its
    central clock tower under a steep roof, arched windows and the two lower wings."""
    def wing(l, r, h):
        p.block(l, 0, r, h, 9, front='top')
        p.poly('front', l, 0, r, 0, r, 2.2, l, 2.2)
        for y in (h - 1.4, 7.4):
            p.poly('line', l - .2, y, r + .2, y, r + .2, y + .6, l - .2, y + .6)
        n = int((r - l) / 4.2)
        for k in range(n):
            x = l + 1.2 + k * (r - l - 2.4) / n; ww = (r - l - 2.4) / n - 1.2
            p.path('dark', [('M', x, 2.8), ('L', x, 5.6), ('Q', x + ww / 2, 7.0, x + ww, 5.6), ('L', x + ww, 2.8), ('Z',)])
            p.path('glass', [('M', x + .3, 3.0), ('L', x + .3, 5.4), ('Q', x + ww / 2, 6.5, x + ww - .3, 5.4), ('L', x + ww - .3, 3.0), ('Z',)])
            p.path('dark', [('M', x, 8.6), ('L', x, 11.0), ('Q', x + ww / 2, 12.3, x + ww, 11.0), ('L', x + ww, 8.6), ('Z',)])
            if k % 2: p.poly('window', x + .4, 8.9, x + ww - .4, 8.9, x + ww - .4, 10.6, x + .4, 10.6)
        # the mansard roof with dormers
        p.path('front', [('M', l - 1, h), ('L', r + 1, h), ('L', r - 1.4, h + 4.4), ('L', l + 1.4, h + 4.4), ('Z',)])
        for k in range(int((r - l) / 1.2)):
            x = l + k * 1.2; p.line('dark', .1, x, h + .2, x + (1.4 if x < (l + r) / 2 else -1.4) * .3, h + 4.2)
        for k in range(max(1, n - 1)):
            x = l + 3 + k * (r - l - 6) / max(1, n - 2)
            p.poly('top', x - 1, h + 1.2, x + 1, h + 1.2, x + 1, h + 3.2, x - 1, h + 3.2)
            p.poly('front', x - 1.3, h + 3.2, x + 1.3, h + 3.2, x, h + 4.4)
    wing(-36, -9, 14)
    wing(9, 36, 14)
    # the central block and its clock tower
    p.block(-10, 0, 10, 19, 9, front='top')
    p.path('dark', [('M', -4.2, 0), ('L', -4.2, 7.4), ('Q', -4.2, 10.6, 0, 10.6), ('Q', 4.2, 10.6, 4.2, 7.4), ('L', 4.2, 0), ('Z',)])
    p.path('glass', [('M', -3.4, 1.0), ('L', -3.4, 7.2), ('Q', -3.4, 9.8, 0, 9.8), ('Q', 3.4, 9.8, 3.4, 7.2), ('L', 3.4, 1.0), ('Z',)])
    p.poly('window', -2.8, 1.2, 2.8, 1.2, 2.8, 6, -2.8, 6)
    for x in (-8.4, 5.2):
        p.path('dark', [('M', x, 12), ('L', x, 15.6), ('Q', x + 1.6, 17, x + 3.2, 15.6), ('L', x + 3.2, 12), ('Z',)])
    for x in (-10, 8.8):
        p.poly('line', x, 0, x + 1.2, 0, x + 1.2, 19, x, 19)
    p.poly('line', -10.6, 18.2, 10.6, 18.2, 10.6, 19.4, -10.6, 19.4)
    p.path('line', [('M', -8, 19.4), ('Q', -6, 22.8, 0, 23.2), ('Q', 6, 22.8, 8, 19.4), ('Z',)])
    p.block(-5, 19.4, 5, 32, 5, front='top')
    p.oval('line', 0, 27.4, 3.0, 3.0); p.oval('glass', 0, 27.4, 2.3, 2.3)
    p.line('dark', .25, 0, 27.4, 0, 29.1); p.line('dark', .25, 0, 27.4, 1.2, 27.4)
    p.oval('glow', 0, 27.4, .5, .5)
    for x in (-5, 3.9):
        p.poly('line', x, 19.4, x + 1.1, 19.4, x + 1.1, 32, x, 32)
    p.poly('line', -5.6, 31.4, 5.6, 31.4, 5.6, 32.4, -5.6, 32.4)
    p.path('front', [('M', -5.8, 32.4), ('L', 5.8, 32.4), ('Q', 3.0, 35, 1.2, 42.6), ('L', -1.2, 42.6), ('Q', -3.0, 35, -5.8, 32.4), ('Z',)])
    p.poly('side', 5.8, 32.4, 7.4, 33.2, 1.6, 42.8, 1.2, 42.6)
    for k in range(4):
        yy = 33.6 + k * 2.0; p.line('dark', .12, -4.6 + k * .9, yy, 4.6 - k * .9, yy)
    p.poly('front', -.3, 42.6, .3, 42.6, .1, 46, -.1, 46)


@landmark('neiwan_bridge', '內灣吊橋', 90)
def neiwan_bridge(p):
    """The Neiwan suspension bridge over the river below the old street, its two towers, the swooping main
    cables and hangers, the hills of Hengshan behind."""
    p.path('water', [('M', -45, 6), ('Q', -30, 34, -12, 30), ('Q', 0, 26, 12, 32), ('Q', 30, 40, 45, 14), ('L', 45, 6), ('Z',)])
    for k in range(20):
        x = -42 + k * 4.4; y = 10 + 16 * (1 - ((x) / 48) ** 2) + 3 * sin(k)
        p.oval('glass', x, y, 2.8, 1.8)
    p.water(-45, 45)
    for x in (-44, 34):
        p.block(x, 0, x + 10, 9, 6, front='top')
        p.line('dark', .12, x, 4.5, x + 10, 4.5)
    deck = lambda x: 9 + 1.2 * (1 - (x / 30) ** 2)
    p.path('front', [('M', -34, 9), ('Q', 0, 11.4, 34, 9), ('L', 34, 8.2), ('Q', 0, 10.6, -34, 8.2), ('Z',)])
    for k in range(35):
        x = -34 + k * 2; p.line('line', .08, x, deck(x), x, deck(x) + 1.4)
    p.path('line', [('M', -34, 10.4), ('Q', 0, 12.8, 34, 10.4), ('L', 34, 10.7), ('Q', 0, 13.1, -34, 10.7), ('Z',)])

    def tower(cx):
        for o in (-2.2, 2.2):
            p.poly('front', cx + o - .7, 9, cx + o + .7, 9, cx + o + .55, 26, cx + o - .55, 26)
        for y in (14, 20, 25):
            p.poly('front', cx - 2.8, y, cx + 2.8, y, cx + 2.8, y + .9, cx - 2.8, y + .9)
        p.path('top', [('M', cx - 3.4, 25.9), ('L', cx + 3.4, 25.9), ('Q', cx + 2, 28.6, cx, 29), ('Q', cx - 2, 28.6, cx - 3.4, 25.9), ('Z',)])
        p.oval('glow', cx, 29.4, .4, .4)
    tower(-30); tower(30)
    cab = lambda x: 26 - 14.6 * (1 - (x / 30) ** 2)
    pts = []
    for k in range(31):
        x = -30 + k * 2; pts += [x, cab(x)]
    p.line('dark', .3, *pts)
    p.line('dark', .3, -44, 9, -30, 26); p.line('dark', .3, 30, 26, 44, 9)
    for k in range(1, 30):
        x = -30 + k * 2; p.line('dark', .08, x, cab(x), x, deck(x) + 1.4)


@landmark('hexing_station', '合興車站', 72)
def hexing_station(p):
    """Hexing Station on the Neiwan line: a small wooden Japanese-era station house with its gabled roof,
    board walls and lattice windows, the platform, and an old train carriage waiting by it."""
    # the platform and the track
    p.poly('top', -36, 0, 36, 0, 36, 2.6, -36, 2.6)
    p.line('dark', .14, -36, 2.6, 36, 2.6)
    # the station house
    p.block(-18, 2.6, 8, 14, 8, front='front')
    for k in range(27):
        x = -18 + k; p.line('dark', .08, x, 2.6, x, 14)
    p.poly('line', -18.4, 13.6, 8.4, 13.6, 8.4, 14.2, -18.4, 14.2)
    for x0 in (-16, -10.4, -4.8):
        p.poly('line', x0, 6, x0 + 4, 6, x0 + 4, 11.4, x0, 11.4)
        p.poly('glass', x0 + .4, 6.4, x0 + 3.6, 6.4, x0 + 3.6, 11.0, x0 + .4, 11.0)
        for k in range(1, 4): p.line('dark', .1, x0 + .4 + k * .8, 6.4, x0 + .4 + k * .8, 11)
        for k in range(1, 4): p.line('dark', .1, x0 + .4, 6.4 + k * 1.15, x0 + 3.6, 6.4 + k * 1.15)
        p.poly('window', x0 + .8, 6.8, x0 + 3.2, 6.8, x0 + 3.2, 10.6, x0 + .8, 10.6)
    p.poly('dark', 1.2, 2.6, 5.6, 2.6, 5.6, 11.4, 1.2, 11.4)
    p.poly('line', 1.6, 3.0, 5.2, 3.0, 5.2, 11.0, 1.6, 11.0)
    p.poly('glass', 2.0, 7, 4.8, 7, 4.8, 10.6, 2.0, 10.6)
    # the gabled tile roof, gable end to the right, and the sign board
    p.path('front', [('M', -20.4, 14), ('L', 10.4, 14), ('L', 6.4, 20.4), ('L', -16.4, 20.4), ('Z',)])
    for k in range(32):
        x = -20 + k; p.line('dark', .1, x, 14.1, x + (4 if x < -5 else -4) * .2, 20.2)
    p.poly('side', 10.4, 14, 14.8, 16.6, 10.8, 23, 6.4, 20.4)
    p.poly('line', 8.2, 14.4, 13.2, 17.2, 10.4, 21.6)
    p.poly('line', -16.4, 20.4, 6.4, 20.4, 6.4, 21.0, -16.4, 21.0)
    p.poly('line', -10, 14.6, -2, 14.6, -2, 16.6, -10, 16.6)
    for k in range(4): p.poly('dark', -9.2 + k * 1.9, 15.0, -8.0 + k * 1.9, 15.0, -8.0 + k * 1.9, 16.2, -9.2 + k * 1.9, 16.2)
    # the old carriage beside the platform
    cx = 23
    p.block(cx - 11, 3.0, cx + 11, 11.4, 5, front='top')
    p.path('front', [('M', cx - 11.4, 11.4), ('L', cx + 11.4, 11.4), ('Q', cx, 14.2, cx - 11.4, 11.4), ('Z',)])
    p.poly('dark', cx - 11, 3.0, cx + 11, 3.0, cx + 11, 4.4, cx - 11, 4.4)
    for k in range(7):
        x = cx - 10 + k * 2.9
        p.poly('glass', x, 6.4, x + 2.1, 6.4, x + 2.1, 9.6, x, 9.6)
        if k % 2 == 0: p.poly('window', x + .3, 6.7, x + 1.8, 6.7, x + 1.8, 9.3, x + .3, 9.3)
    for x in (cx - 7, cx + 7):
        p.oval('dark', x, 2.4, 1.6, 1.6); p.oval('line', x, 2.4, .6, .6)
    # a lamp post and the station's tree
    p.line('front', .25, -26, 2.6, -26, 12); p.oval('glow', -26, 12.4, .5, .5)
    p.line('front', .5, -31, 2.6, -31, 10); p.oval('side', -31, 13.6, 4.6, 4.2); p.oval('dark', -30, 12.6, 3.2, 2.8)


def _tree(p, x, y, r, role='side', hi='top'):
    p.line('dark', r * .18, x, y - r * .2, x, y - r * 1.4)
    p.oval(role, x, y + r * .2, r, r * .8)
    p.oval(hi, x - r * .3, y + r * .45, r * .5, r * .38)


def _hills(p, l, r, peaks, role='water', base=0.0):
    """A ridge of soft hills behind a landmark: peaks is a list of (x, height)."""
    cmds = [('M', l, base)]
    prev = (l, base + peaks[0][1] * .5)
    cmds.append(('L',) + prev)
    for x, h in peaks:
        cmds.append(('Q', (prev[0] + x) / 2, base + h * 1.05, x, base + h)); prev = (x, base + h)
    cmds += [('Q', (prev[0] + r) / 2, base + prev[1] * .6, r, base + peaks[-1][1] * .4), ('L', r, base), ('Z',)]
    p.path(role, cmds)


@landmark('longteng_bridge', '龍騰斷橋', 90)
def longteng_bridge(p):
    """The Longteng Bridge ruins: the red-brick piers of the old railway viaduct, broken by the 1935
    earthquake, standing in a row on the valley floor among trees, a few arches still spanning."""
    _hills(p, -45, 45, [(-30, 30), (-6, 40), (20, 32), (40, 24)])
    xs = [-38, -26, -14, -2, 10, 22, 34]
    tops = [26, 30, 34, 27, 33, 22, 18]
    for i, (x, t) in enumerate(zip(xs, tops)):
        w0, w1 = 3.6, 2.6
        p.path('front', [('M', x - w0, 0), ('L', x + w0, 0), ('L', x + w1, t - 1.6), ('L', x + w1 * .7, t - .4), ('L', x + .6, t),
                         ('L', x - .8, t - .9), ('L', x - w1, t - 1.4), ('Z',)])
        p.poly('side', x + w0, 0, x + w0 + 2.2, 1.2, x + w1 + 2.2, t - .6, x + w1, t - 1.6)
        p.bricks(x - w1 - .4, 1, x + w1 + .2, t - 2.4, 1.1, 2.0, .09)
        p.poly('line', x - w0 - .2, 0, x + w0 + .2, 0, x + w0, 1.4, x - w0, 1.4)
        p.oval('dark', x + .4, t * .55, .5, 1.1)
        # vines and moss on the piers
        for k in range(3):
            p.oval('glass', x - w1 + .6 + k * 1.4, t - 2 - k * 4.2, 1.2, .7)
    # the surviving arches between some piers
    for a, b, y in ((0, 1, 20), (1, 2, 24), (3, 4, 21)):
        xa, xb = xs[a] + 2.6, xs[b] - 2.6
        m = (xa + xb) / 2; r = (xb - xa) / 2
        p.path('front', [('M', xa, y - r * .2), ('Q', xa, y + r * .9, m, y + r * .9), ('Q', xb, y + r * .9, xb, y - r * .2),
                         ('L', xb, y + r * 1.4), ('L', xa, y + r * 1.4), ('Z',)])
        p.path('line', [('M', xa, y - r * .2), ('Q', xa, y + r * .9, m, y + r * .9), ('Q', xb, y + r * .9, xb, y - r * .2),
                        ('L', xb - .5, y - r * .2), ('Q', xb - .5, y + r * .65, m, y + r * .65), ('Q', xa + .5, y + r * .65, xa + .5, y - r * .2), ('Z',)])
    for k in range(16):
        _tree(p, -44 + k * 5.8, 1.4 + (k % 3) * .8, 2.2 + (k % 2) * .8)


@landmark('shengxing_station', '勝興車站', 80)
def shengxing_station(p):
    """Shengxing Station on the old mountain line: the wooden station house with its tile roof and board
    walls, the name board over the door, the platform and rails curving into the tunnel in the hill."""
    _hills(p, -40, 40, [(-24, 22), (2, 30), (26, 34)])
    p.path('side', [('M', 14, 0), ('Q', 22, 22, 40, 26), ('L', 40, 0), ('Z',)])
    for k in range(6):
        _tree(p, 18 + k * 4, 10 + k * 2.6, 2.6, 'dark', 'side')
    # the tunnel portal
    p.poly('line', 22, 0, 36, 0, 36, 13, 22, 13)
    p.path('dark', [('M', 24.4, 0), ('L', 24.4, 6), ('Q', 24.4, 11.2, 29, 11.2), ('Q', 33.6, 11.2, 33.6, 6), ('L', 33.6, 0), ('Z',)])
    p.bricks(22, 0, 36, 13, 1.0, 2.0, .08)
    p.poly('front', 21.4, 12.6, 36.6, 12.6, 36.6, 13.8, 21.4, 13.8)
    # rails into it
    for o in (-.6, .6):
        p.line('line', .2, -40, 1.2 + o, 29 + o * 2, 1.0 + o * .4)
    for k in range(30):
        x = -38 + k * 2.2; p.line('dark', .3, x, .2, x + .3, 2.2)
    p.poly('top', -40, 2.4, 14, 2.4, 14, 4.0, -40, 4.0)
    # the station house, gable to the front
    cx = -12
    p.block(cx - 12, 4, cx + 12, 15, 9)
    for k in range(25):
        p.line('dark', .08, cx - 12 + k, 4, cx - 12 + k, 15)
    p.poly('line', cx - 12, 14.4, cx + 12, 14.4, cx + 12, 15, cx - 12, 15)
    p.poly('dark', cx - 3, 4, cx + 3, 4, cx + 3, 11.6, cx - 3, 11.6)
    p.poly('glass', cx - 2.4, 4.4, cx + 2.4, 4.4, cx + 2.4, 11, cx - 2.4, 11)
    p.poly('window', cx - 2, 4.6, cx + 2, 4.6, cx + 2, 8.6, cx - 2, 8.6)
    for x0 in (cx - 10.4, cx + 5.6):
        p.poly('line', x0, 6.6, x0 + 4.8, 6.6, x0 + 4.8, 11.6, x0, 11.6)
        p.poly('glass', x0 + .4, 7, x0 + 4.4, 7, x0 + 4.4, 11.2, x0 + .4, 11.2)
        for k in range(1, 5): p.line('dark', .1, x0 + .4 + k * .8, 7, x0 + .4 + k * .8, 11.2)
        p.line('dark', .1, x0 + .4, 9.1, x0 + 4.4, 9.1)
    # the front gable roof and the name board
    p.path('front', [('M', cx - 14, 15), ('L', cx + 14, 15), ('L', cx, 24), ('Z',)])
    p.poly('side', cx + 14, 15, cx + 18.6, 17.6, cx + 4.6, 26.6, cx, 24)
    for k in range(1, 12):
        u = k / 12; p.line('dark', .1, cx + 14 * u, 15, cx + 18.6 * u - 4.6 * u + 4.6 * (1 - u) * 0, 17.6 * u + 15 * (1 - u) + 0)
    p.path('line', [('M', cx - 9.4, 15.6), ('L', cx + 9.4, 15.6), ('L', cx, 21.4), ('Z',)])
    p.poly('front', cx - 5, 16.2, cx + 5, 16.2, cx + 5, 18.6, cx - 5, 18.6)
    for k in range(4):
        p.poly('line', cx - 4.2 + k * 2.2, 16.6, cx - 2.8 + k * 2.2, 16.6, cx - 2.8 + k * 2.2, 18.2, cx - 4.2 + k * 2.2, 18.2)
    p.line('front', .4, cx - 14.6, 14.6, cx, 24.3, cx + 14.6, 14.6)
    p.line('front', .25, cx - 18, 4, cx - 18, 12.6); p.oval('glow', cx - 18, 13, .5, .5)


@landmark('taichung_station', '臺中車站', 84)
def taichung_station(p):
    """The old Taichung Station: red brick banded with white stone, its tall central clock tower with the
    steep pointed roof, gabled ends with arched windows, a portico at the door."""
    def bay(l, r, h):
        p.block(l, 0, r, h, 9)
        for y in range(2, int(h), 3):
            p.poly('line', l, y, r, y, r, y + .5, l, y + .5)
        p.bricks(l, 0, r, h, .5, 1.6, .06)
        n = max(1, int((r - l) / 4.4))
        for k in range(n):
            x = l + 1.2 + k * (r - l - 2.4) / n; ww = (r - l - 2.4) / n - 1.2
            p.path('line', [('M', x - .4, 1.4), ('L', x - .4, 7.8), ('Q', x + ww / 2, 9.8, x + ww + .4, 7.8), ('L', x + ww + .4, 1.4), ('Z',)])
            p.path('glass', [('M', x, 1.6), ('L', x, 7.6), ('Q', x + ww / 2, 9.2, x + ww, 7.6), ('L', x + ww, 1.6), ('Z',)])
            p.line('dark', .1, x + ww / 2, 1.6, x + ww / 2, 8.6); p.line('dark', .1, x, 5, x + ww, 5)
            if k % 2: p.poly('window', x + .3, 1.9, x + ww - .3, 1.9, x + ww - .3, 4.7, x + .3, 4.7)
        p.poly('line', l - .3, h, r + .3, h, r + .3, h + .9, l - .3, h + .9)
    # long wings with their slate roofs
    bay(-42, -10, 11)
    bay(10, 42, 11)
    for l, r in ((-42, -10), (10, 42)):
        p.path('front', [('M', l - .6, 11.9), ('L', r + .6, 11.9), ('L', r - 2.2, 15.4), ('L', l + 2.2, 15.4), ('Z',)])
        for k in range(int((r - l) / 1.4)): p.line('dark', .08, l + k * 1.4, 12, l + k * 1.4 + .6, 15.2)
    # the gabled ends of the wings
    for cx in (-38, 38):
        p.block(cx - 4.6, 0, cx + 4.6, 15, 4)
        p.bricks(cx - 4.6, 0, cx + 4.6, 15, .5, 1.6, .06)
        p.poly('line', cx - 4.6, 15, cx + 4.6, 15, cx, 20.6)
        p.poly('front', cx - 3.4, 15.6, cx + 3.4, 15.6, cx, 19.6)
        p.oval('line', cx, 17.0, .9, .9)
        p.path('glass', [('M', cx - 1.6, 4), ('L', cx - 1.6, 10), ('Q', cx, 12, cx + 1.6, 10), ('L', cx + 1.6, 4), ('Z',)])
    # the central hall, the portico and the clock tower
    bay(-10, 10, 16)
    p.block(-6, 0, 6, 6.4, 4, front='line')
    for x in (-5.6, -1.6, 1.0, 5.0):
        p.poly('top', x, 0, x + .6, 0, x + .6, 6, x, 6)
    p.poly('dark', -4.2, 0, 4.2, 0, 4.2, 5.2, -4.2, 5.2); p.poly('window', -3.6, .2, 3.6, .2, 3.6, 4.6, -3.6, 4.6)
    p.block(-4.6, 16.9, 4.6, 33, 4)
    p.bricks(-4.6, 16.9, 4.6, 33, .5, 1.6, .06)
    for y in (20, 26.4):
        p.poly('line', -4.6, y, 4.6, y, 4.6, y + .5, -4.6, y + .5)
    p.oval('line', 0, 29.6, 2.4, 2.4); p.oval('glass', 0, 29.6, 1.9, 1.9)
    p.line('dark', .2, 0, 29.6, 0, 31.0); p.line('dark', .2, 0, 29.6, .9, 29.2); p.oval('glow', 0, 29.6, .4, .4)
    p.path('glass', [('M', -1.2, 21.4), ('L', -1.2, 24.6), ('Q', 0, 25.8, 1.2, 24.6), ('L', 1.2, 21.4), ('Z',)])
    p.poly('line', -5.2, 33, 5.2, 33, 5.2, 34, -5.2, 34)
    p.path('front', [('M', -5, 34), ('L', 5, 34), ('Q', 2.6, 38, .6, 46), ('L', -.6, 46), ('Q', -2.6, 38, -5, 34), ('Z',)])
    p.poly('side', 5, 34, 6.4, 34.8, 1.0, 46.2, .6, 46)
    for k in range(4):
        y = 35 + k * 2.2; p.line('dark', .1, -4 + k * .9, y, 4 - k * .9, y)
    for sgn in (-1, 1):
        p.poly('front', sgn * 3.2, 34, sgn * 4.6, 34, sgn * 3.9, 37.4)
    p.poly('front', -.2, 46, .2, 46, .06, 49, -.06, 49)


@landmark('gaomei_windmills', '高美濕地風車', 100)
def gaomei_windmills(p):
    """Gaomei Wetlands at sunset: the long boardwalk out over the mud flats, the row of tall wind
    turbines along the shore, the shallow water mirroring them."""
    p.poly('water', -50, 0, 50, 0, 50, -8, -50, -8)
    p.poly('glass', -50, 0, 50, 0, 50, 1.2, -50, 1.2)
    for k in range(18):
        x = -48 + k * 5.6; p.line('line', .2, x, -1 - (k % 4) * 1.6, x + 3.4, -1 - (k % 4) * 1.6)
    # the turbines, further ones smaller
    for i, (x, s) in enumerate(((-40, .62), (-24, .72), (-6, .84), (14, 1.0), (36, .9))):
        h = 66 * s
        p.poly('top', x - .9 * s, 1.2, x + .9 * s, 1.2, x + .45 * s, h, x - .45 * s, h)
        p.poly('side', x + .1 * s, 1.2, x + .9 * s, 1.2, x + .45 * s, h, x + .05 * s, h)
        p.block(x - 1.6 * s, h - .6 * s, x + 2.4 * s, h + 1.4 * s, 1.4 * s, front='top')
        p.oval('line', x - 1.8 * s, h + .4 * s, .8 * s, .9 * s)
        hub = (x - 2.2 * s, h + .4 * s)
        for k in range(3):
            a = (i * 37 + k * 120) * pi / 180
            ex, ey = hub[0] + cos(a) * 24 * s, hub[1] + sin(a) * 24 * s
            nx, ny = -sin(a), cos(a)
            p.poly('top', hub[0] + nx * .6 * s, hub[1] + ny * .6 * s, ex + nx * .15 * s, ey + ny * .15 * s, ex - nx * .1 * s, ey - ny * .1 * s, hub[0] - nx * .4 * s, hub[1] - ny * .4 * s)
        p.oval('glow', x + .4 * s, h + 1.6 * s, .35, .35)
        # the reflection
        p.poly('water', x - .9 * s, -.4, x + .9 * s, -.4, x + .5 * s, -h * .18, x - .5 * s, -h * .18)
    # the boardwalk on its posts, people walking out
    p.path('front', [('M', -50, 4.4), ('L', 50, 2.2), ('L', 50, 1.6), ('L', -50, 3.6), ('Z',)])
    for k in range(26):
        x = -50 + k * 4; y = 3.6 - (x + 50) * .022
        p.line('dark', .25, x, y, x, 0)
        p.line('line', .1, x, y + .8, x, y + 2.2)
    p.line('line', .2, -50, 6.2, 50, 4.0)
    for x in (-20, -17, 8, 26):
        y = 4.4 - (x + 50) * .022
        p.oval('dark', x, y + 2.6, .45, .5); p.poly('dark', x - .45, y, x + .45, y, x + .35, y + 2.1, x - .35, y + 2.1)


@landmark('bagua_buddha', '八卦山大佛', 60)
def bagua_buddha(p):
    """The Great Buddha of Baguashan: the huge seated Buddha in meditation on a lotus throne, with curled
    hair and the topknot, raised on its terrace with the two guardian lions before it."""
    # the terrace and steps
    p.block(-28, 0, 28, 6, 10, front='top')
    for k in range(6):
        p.poly('line', -8 + k * .6, k, 8 - k * .6, k, 8 - k * .6, k + .35, -8 + k * .6, k + .35)
    p.balustrade(-28, -9, 6, 2.2, 6); p.balustrade(9, 28, 6, 2.2, 6)
    # the lions
    for sgn in (-1, 1):
        x = sgn * 18
        p.block(x - 3, 8.2, x + 3, 11, 2.4, front='top')
        p.path('front', [('M', x - 2.6, 11), ('L', x + 2.6, 11), ('L', x + 2.2, 15), ('Q', x + 2.6, 18.6, x, 18.8), ('Q', x - 2.6, 18.6, x - 2.2, 15), ('Z',)])
        p.oval('front', x, 18.6, 2.0, 1.8); p.oval('dark', x - .7, 18.8, .35, .3); p.oval('dark', x + .7, 18.8, .35, .3)
        for k in range(5): p.oval('dark', x - 1.6 + k * .8, 20.1, .4, .4)
    # the lotus throne
    p.block(-15, 6, 15, 10, 6)
    for k in range(10):
        x = -14 + k * 3.1
        p.path('top', [('M', x - 1.5, 10), ('Q', x, 14.6, x + 1.5, 10), ('Z',)])
        p.path('line', [('M', x - .9, 10.2), ('Q', x, 13.4, x + .9, 10.2), ('Z',)])
    p.path('front', [('M', -16, 12.6), ('Q', 0, 11.4, 16, 12.6), ('L', 16, 14), ('Q', 0, 12.8, -16, 14), ('Z',)])
    # the seated body: crossed legs, robe folds, hands in the lap
    p.path('front', [('M', -15, 13.4), ('Q', -16.6, 16.6, -13.4, 18.4), ('Q', -9, 19.6, 0, 19.4), ('Q', 9, 19.6, 13.4, 18.4),
                     ('Q', 16.6, 16.6, 15, 13.4), ('Q', 0, 12.4, -15, 13.4), ('Z',)])
    p.path('front', [('M', -12.4, 18.4), ('Q', -13.6, 28, -10.4, 34.6), ('Q', -7.4, 38.6, -4.6, 39.4), ('L', 4.6, 39.4),
                     ('Q', 7.4, 38.6, 10.4, 34.6), ('Q', 13.6, 28, 12.4, 18.4), ('Z',)])
    p.path('side', [('M', 4.6, 39.4), ('Q', 7.4, 38.6, 10.4, 34.6), ('Q', 13.6, 28, 12.4, 18.4), ('L', 9.6, 18.6), ('Q', 10.2, 28, 7.2, 34.4), ('Q', 5.6, 37.6, 3.4, 39.4), ('Z',)])
    for k in range(6):
        p.line('dark', .2, -9 + k * .8, 20 + k * 3, -6 + k * .6, 21 + k * 3)
    p.line('dark', .2, -11, 18.6, -2, 22, 4, 24.6, 9, 33)
    p.path('top', [('M', -5.6, 21.4), ('Q', 0, 19.6, 5.6, 21.4), ('Q', 5.0, 24.4, 0, 24.6), ('Q', -5.0, 24.4, -5.6, 21.4), ('Z',)])
    p.line('dark', .15, -2.4, 23.2, 2.4, 23.2)
    for k in range(5):
        p.line('dark', .14, -11 + k * 1.2, 15.2, -2 + k * .6, 18.6)
    # the head: long ears, curled hair and the topknot
    p.path('front', [('M', -2.4, 39.2), ('L', 2.4, 39.2), ('L', 2.6, 41.4), ('L', -2.6, 41.4), ('Z',)])
    p.oval('front', 0, 45.2, 4.6, 5.0)
    p.path('side', [('M', 1.4, 40.4), ('Q', 4.6, 41.6, 4.6, 45.2), ('Q', 4.4, 48.4, 2.6, 49.6), ('Q', 3.6, 45.6, 1.4, 40.4), ('Z',)])
    for sgn in (-1, 1):
        p.path('front', [('M', sgn * 4.2, 46.6), ('Q', sgn * 5.8, 45.4, sgn * 5.2, 41.4), ('L', sgn * 4.4, 41.8), ('Q', sgn * 4.6, 44.4, sgn * 3.8, 45.6), ('Z',)])
    p.line('dark', .18, -2.4, 46.0, -.8, 45.8); p.line('dark', .18, .8, 45.8, 2.4, 46.0)
    p.line('dark', .14, -.8, 42.8, .8, 42.8)
    for k in range(18):
        a = pi * (.08 + k * .05); p.oval('dark', cos(a) * 4.0, 46.6 + sin(a) * 3.6, .45, .45)
    p.oval('front', 0, 51.2, 2.6, 1.8)
    for k in range(6): p.oval('dark', -1.8 + k * .72, 51.2 + (k % 2) * .5, .35, .35)
    p.oval('line', 0, 48.4, .4, .4)


@landmark('changhua_roundhouse', '彰化扇形車庫', 100)
def changhua_roundhouse(p):
    """The Changhua roundhouse: the fan-shaped engine shed with its numbered bays and arched doors, the
    turntable in front, and a steam locomotive standing on it."""
    # the fan: bays around an arc, the near ones larger
    bays = 12
    for i in range(bays):
        a0 = pi * (.12 + .76 * i / bays); a1 = pi * (.12 + .76 * (i + 1) / bays)
        x0, x1 = -cos(a0) * 46, -cos(a1) * 46
        y0, y1 = 8 + sin(a0) * 9, 8 + sin(a1) * 9
        h0, h1 = 10 + sin(a0) * 3, 10 + sin(a1) * 3
        p.poly('front' if i % 2 else 'top', x0, y0 - 6, x1, y1 - 6, x1, y1 + h1 - 6, x0, y0 + h0 - 6)
        p.poly('dark', x0, y0 + h0 - 6, x1, y1 + h1 - 6, x1, y1 + h1 - 5.2, x0, y0 + h0 - 5.2)
        # the sawtooth roof over the bay
        p.poly('side', x0, y0 + h0 - 5.2, x1, y1 + h1 - 5.2, (x0 + x1) / 2, (y0 + y1) / 2 + (h0 + h1) / 2 - 2.6)
        p.poly('glass', x0 + (x1 - x0) * .25, y0 + h0 - 5.0, x1 - (x1 - x0) * .25, y1 + h1 - 5.0, (x0 + x1) / 2, (y0 + y1) / 2 + (h0 + h1) / 2 - 3.6)
        # the arched door
        m = (x0 + x1) / 2; ym = (y0 + y1) / 2 - 6; w = (x1 - x0) * .36
        p.path('dark', [('M', m - w, ym), ('L', m - w, ym + 5.6), ('Q', m, ym + 8.6, m + w, ym + 5.6), ('L', m + w, ym), ('Z',)])
        if i % 3 == 1: p.poly('window', m - w * .7, ym + .3, m + w * .7, ym + .3, m + w * .7, ym + 4.6, m - w * .7, ym + 4.6)
        p.poly('line', m - .7, ym + h0 - 3.2, m + .7, ym + h0 - 3.2, m + .7, ym + h0 - 2.0, m - .7, ym + h0 - 2.0)
    # rails fanning out from the turntable to the doors
    for i in range(bays):
        a = pi * (.12 + .76 * (i + .5) / bays)
        p.line('line', .14, -cos(a) * 9, sin(a) * 1.6, -cos(a) * 44, 2 + sin(a) * 6)
    # the turntable and its bridge
    p.oval('dark', 0, 0, 16, 2.6); p.oval('front', 0, .2, 14.6, 2.1)
    p.poly('top', -15, -.4, 15, -.4, 15, .9, -15, .9)
    p.poly('line', -14, .9, 14, .9, 14, 1.3, -14, 1.3)
    # the steam locomotive on the turntable
    p.poly('dark', -10, 1.3, 10, 1.3, 10, 2.2, -10, 2.2)
    for x in (-6, -2.6, .8):
        p.oval('dark', x, 2.6, 1.6, 1.6); p.oval('line', x, 2.6, .5, .5)
    p.poly('front', -9, 3.0, 4, 3.0, 4, 7.6, -9, 7.6)
    p.path('front', [('M', -9, 7.6), ('Q', -10.4, 5.4, -9, 3.0), ('Z',)])
    p.oval('line', -9.2, 5.4, .8, .8)
    p.poly('front', -6, 7.6, -4.4, 7.6, -4.6, 10.4, -5.8, 10.4); p.poly('front', -6.4, 10.4, -4.0, 10.4, -4.0, 11, -6.4, 11)
    p.oval('front', -1.4, 8.2, 1.0, .9)
    p.block(4, 3.0, 9.6, 10.4, 2)
    p.poly('glass', 5, 7.6, 8.6, 7.6, 8.6, 9.6, 5, 9.6); p.poly('window', 5.3, 7.9, 8.3, 7.9, 8.3, 9.3, 5.3, 9.3)
    p.poly('front', 3.4, 10.4, 10.2, 10.4, 10.2, 11.2, 3.4, 11.2)
    p.oval('glow', -10, 6.6, .5, .5)
    for k in range(4):
        p.oval('glass', -5.2 + k * 1.4, 12 + k * 1.8, 1.2 + k * .5, .8 + k * .3)


@landmark('sun_moon_lake', '日月潭慈恩塔', 96)
def sun_moon_lake(p):
    """Sun Moon Lake: the still lake among layered mountains, and on the ridge the nine-storey Ci'en
    Pagoda, octagonal, each storey with its upturned eave; a boat on the water."""
    _hills(p, -48, 48, [(-34, 26), (-14, 20), (8, 30), (30, 22), (44, 16)], 'water')
    _hills(p, -48, 48, [(-40, 12), (-20, 18), (0, 26), (22, 15), (40, 10)], 'glass')
    p.poly('water', -48, 0, 48, 0, 48, -8, -48, -8)
    for k in range(12):
        x = -44 + k * 8; p.line('line', .2, x, -1.4 - (k % 3) * 1.8, x + 4.6, -1.4 - (k % 3) * 1.8)
    # the pagoda on the summit
    cx, base = 0, 25.6
    p.block(cx - 4.2, base - 1.4, cx + 4.2, base, 1.6, front='top')
    for i in range(9):
        b = base + i * 4.4; w = 3.4 - i * .2
        p.block(cx - w, b, cx + w, b + 3.0, 1.4, front='top')
        p.path('dark', [('M', cx - .6, b + .2), ('L', cx - .6, b + 1.8), ('Q', cx, b + 2.5, cx + .6, b + 1.8), ('L', cx + .6, b + .2), ('Z',)])
        if i % 2 == 0: p.oval('glow', cx, b + 1.2, .25, .25)
        for sgn in (-1, 1):
            p.poly('line', cx + sgn * (w - .3), b + .2, cx + sgn * (w - .1), b + .2, cx + sgn * (w - .1), b + 3.0, cx + sgn * (w - .3), b + 3.0)
        ew = w + 1.8
        p.path('front', [('M', cx - ew - .8, b + 3.9), ('Q', cx - ew * .8, b + 3.0, cx - ew * .6, b + 3.0), ('L', cx + ew * .6, b + 3.0),
                         ('Q', cx + ew * .8, b + 3.0, cx + ew + .8, b + 3.9), ('L', cx + ew * .7, b + 4.4), ('L', cx - ew * .7, b + 4.4), ('Z',)])
        p.line('line', .2, cx - ew - .6, b + 3.8, cx - ew * .6, b + 3.1, cx + ew * .6, b + 3.1, cx + ew + .6, b + 3.8)
    top = base + 9 * 4.4
    p.poly('front', cx - 1.2, top, cx + 1.2, top, cx + .3, top + 2.4, cx - .3, top + 2.4)
    p.oval('line', cx, top + 2.8, .6, .6); p.poly('line', cx - .15, top + 3.2, cx + .15, top + 3.2, cx, top + 5.4)
    # trees on the ridge around the pagoda
    for k in range(9):
        _tree(p, -16 + k * 4, 21 + 4 * (1 - abs(-16 + k * 4) / 20), 2.0, 'dark', 'side')
    # a boat crossing
    bx = -26
    p.path('front', [('M', bx - 5, -.4), ('L', bx + 5, -.4), ('L', bx + 4, -1.6), ('L', bx - 4, -1.6), ('Z',)])
    p.block(bx - 3, -.4, bx + 2.6, 1.8, 1.2, front='line')
    p.poly('glass', bx - 2.6, .3, bx + 2.2, .3, bx + 2.2, 1.4, bx - 2.6, 1.4)
    p.line('line', .15, bx + 5, -1.0, bx + 16, -1.6)


@landmark('chungtai_chan', '中台禪寺', 76)
def chungtai_chan(p):
    """Chung Tai Chan Monastery in Puli: the great grey stone temple with its sloping walls and wide
    halls, the central tower rising in tiers to the golden pagoda spire on top."""
    _hills(p, -38, 38, [(-28, 20), (-6, 26), (16, 22), (34, 18)])
    # the wide lower halls with their long roofs
    p.block(-36, 0, 36, 14, 10)
    for k in range(13):
        x = -34 + k * 5.6; p.poly('glass', x, 2, x + 3.4, 2, x + 3.4, 11, x, 11)
        if k % 3 == 1: p.poly('window', x + .4, 2.4, x + 3.0, 2.4, x + 3.0, 6.4, x + .4, 6.4)
        p.line('dark', .1, x + 1.7, 2, x + 1.7, 11)
    p.path('dark', [('M', -4.4, 0), ('L', -4.4, 8), ('Q', -4.4, 11.6, 0, 11.6), ('Q', 4.4, 11.6, 4.4, 8), ('L', 4.4, 0), ('Z',)])
    p.poly('window', -3.6, .2, 3.6, .2, 3.6, 7.6, -3.6, 7.6)
    p.xroof(0, 14.6, 38, 4.0, 2.6, 6, ridge=.86, brk=.99, swallow=False, finial=False, gable=False, tiles=40)
    # the sloping main mass, battered walls of stone
    p.frustum(-22, 22, 18.6, -15, 15, 46, 9)
    for k in range(1, 9):
        y = 18.6 + k * 3.4; w = 22 - 7 * (y - 18.6) / 27.4
        p.line('dark', .12, -w, y, w, y)
    for k in range(7):
        x = -10 + k * 3.3
        p.poly('glass', x, 22, x + 1.6, 22, x + 1.4, 42, x + .2, 42)
    p.poly('window', -1.4, 26, 1.6, 26, 1.5, 40, -1.3, 40)
    # the tiered tower top with its eaves
    for i, (b, w) in enumerate(((46, 15.6), (52.4, 11.6), (57.8, 8.4))):
        p.xroof(0, b, w, 3.6, 2.2, 5, ridge=.82, brk=.99, swallow=False, finial=False, gable=False, tiles=int(w * 1.4))
        p.block(-w * .66, b + 3.4, w * .66, b + 6.4 if i < 2 else b + 5.6, 5)
        for k in range(int(w)):
            x = -w * .6 + k * 1.2 * w * .66 / (w / 1.0) * 1.0
        p.windows(-w * .6, b + 3.8, w * .6, b + 6.0 if i < 2 else b + 5.2, max(3, int(w / 1.6)), 1, .2, .15)
    # the golden pagoda spire on the summit
    s = 63.4
    p.poly('top', -4, s, 4, s, 3, s + 1.6, -3, s + 1.6)
    for k in range(6):
        y = s + 1.6 + k * 2.2; w = 2.6 - k * .32
        p.oval('top', 0, y + 1.1, w, .6); p.poly('line', -w * .7, y, w * .7, y, w * .6, y + 1.6, -w * .6, y + 1.6)
    p.poly('line', -.4, s + 14.8, .4, s + 14.8, .1, s + 22, -.1, s + 22)
    p.oval('line', 0, s + 17, 1.0, 1.0)
    p.oval('glow', 0, s + 17, .6, .6)


@landmark('beigang_temple', '北港朝天宮', 80)
def beigang_temple(p):
    """Beigang Chaotian Temple, the great Mazu temple: the front hall with three tiers of swallowtail
    roofs crowded with ridge figures, three doorways with painted door gods, stone lions and lanterns."""
    p.block(-40, 0, 40, 3, 10, front='top')
    for k in range(5):
        p.poly('line', -9 + k * .5, k * .6, 9 - k * .5, k * .6, 9 - k * .5, k * .6 + .3, -9 + k * .5, k * .6 + .3)
    # the front hall: three bays of doors behind columns
    p.block(-30, 3, 30, 17, 10)
    p.poly('line', -30, 15.6, 30, 15.6, 30, 17, -30, 17)
    for cx, w in ((-18, 7), (0, 9), (18, 7)):
        p.poly('dark', cx - w / 2 - .6, 3, cx + w / 2 + .6, 3, cx + w / 2 + .6, 13.4, cx - w / 2 - .6, 13.4)
        for half in (-1, 1):
            x0 = cx + (0 if half > 0 else -w / 2); x1 = x0 + w / 2
            p.poly('glass', x0 + .2, 3.4, x1 - .2, 3.4, x1 - .2, 13, x0 + .2, 13)
            p.oval('line', (x0 + x1) / 2, 9.6, (x1 - x0) * .28, 2.0)
            p.oval('dark', (x0 + x1) / 2, 10.4, (x1 - x0) * .12, .7)
            p.poly('line', (x0 + x1) / 2 - .6, 5.2, (x0 + x1) / 2 + .6, 5.2, (x0 + x1) / 2 + .6, 7.4, (x0 + x1) / 2 - .6, 7.4)
        p.poly('line', cx - 2, 13.8, cx + 2, 13.8, cx + 2, 15.2, cx - 2, 15.2)
    for x in (-28, -10.8, -6.6, 6.6, 10.8, 28):
        p.poly('top', x - .7, 3, x + .7, 3, x + .7, 15.6, x - .7, 15.6)
        for k in range(3): p.line('dark', .14, x - .7, 6 + k * 3, x + .7, 7 + k * 3)
    # lanterns hanging under the eaves
    for x in (-24, -14, -4, 4, 14, 24):
        p.line('dark', .1, x, 17, x, 15.6); p.oval('front', x, 14.6, .9, 1.1); p.oval('glow', x, 14.6, .55, .7)
    # stone lions
    for x in (-34, 34):
        p.block(x - 2.4, 3, x + 2.4, 5, 2, front='top')
        p.path('front', [('M', x - 2, 5), ('L', x + 2, 5), ('Q', x + 2.2, 9, x, 9.6), ('Q', x - 2.2, 9, x - 2, 5), ('Z',)])
        p.oval('front', x, 9.8, 1.7, 1.5)
    # three tiers of swallowtail roofs: the wide lower roof, the middle, the high central roof
    p.brackets(-30, 30, 17.2, 26, 1.0)
    p.xroof(0, 18.0, 33, 4.2, 3.0, 6, ridge=.78, brk=.99, swallow=False, finial=False, gable=False, tiles=40)
    for sx in (-19, 19):
        p.block(sx - 9, 21.8, sx + 9, 24.2, 4)
        p.xroof(sx, 24.4, 11, 5.0, 3.0, 4, ridge=.6, brk=.6, finial=False, tiles=16)
    p.block(-10, 21.8, 10, 27.4, 5)
    p.poly('line', -9, 23, 9, 23, 9, 26.4, -9, 26.4)
    for k in range(6): p.poly('dark', -8.2 + k * 2.9, 23.6, -6.4 + k * 2.9, 23.6, -6.4 + k * 2.9, 25.8, -8.2 + k * 2.9, 25.8)
    p.xroof(0, 27.8, 14.4, 7.2, 3.6, 5, ridge=.56, brk=.55, tiles=22)
    # ridge figures: dragons and a pagoda on the main ridge
    for sgn in (-1, 1):
        x = sgn * 5.6
        p.path('front', [('M', x, 35.4), ('Q', x + sgn * 1.6, 37.4, x + sgn * 3.4, 36.6), ('Q', x + sgn * 2.4, 38.6, x + sgn * .8, 38.2),
                         ('Q', x + sgn * .2, 37.6, x, 35.4), ('Z',)])
        p.oval('line', x + sgn * 3.0, 37.0, .4, .4)
    p.poly('front', -1.2, 35.4, 1.2, 35.4, .8, 37.4, -.8, 37.4)
    p.oval('line', 0, 38.2, .8, .8); p.poly('line', -.2, 38.8, .2, 38.8, 0, 41.2)


@landmark('xiluo_bridge', '西螺大橋', 100)
def xiluo_bridge(p):
    """The Xiluo Bridge across the Zhuoshui River: a long steel truss bridge, span after span of red
    Warren trusses on slender piers over the wide river bed."""
    p.poly('water', -50, 0, 50, 0, 50, -3, -50, -3)
    p.path('top', [('M', -50, 0), ('Q', -30, -1.4, -10, 0), ('Q', 10, 1.2, 30, 0), ('L', 50, 0), ('L', 50, 1.2), ('L', -50, 1.2), ('Z',)])
    spans = 8; L = -50; S = 100 / spans
    for i in range(spans):
        x0 = L + i * S; x1 = x0 + S
        if i:
            p.block(x0 - .9, -1.2, x0 + .9, 8, 1.6, front='top')
            p.poly('front', x0 - 1.4, 7.4, x0 + 1.4, 7.4, x0 + 1.4, 8.2, x0 - 1.4, 8.2)
        # deck
        p.poly('front', x0, 8.2, x1, 8.2, x1, 9.4, x0, 9.4)
        top = 19.0
        # top chord and end posts
        p.poly('front', x0 + .4, 9.4, x0 + 1.6, 9.4, x0 + 3.0, top, x0 + 2.0, top)
        p.poly('front', x1 - .4, 9.4, x1 - 1.6, 9.4, x1 - 3.0, top, x1 - 2.0, top)
        p.poly('front', x0 + 2.0, top - .8, x1 - 2.0, top - .8, x1 - 2.0, top, x0 + 2.0, top)
        # Warren diagonals and verticals
        n = 5; step = (x1 - x0 - 5.0) / n
        for k in range(n):
            a = x0 + 2.5 + k * step
            p.line('front', .6, a, 9.4, a + step / 2, top - .8)
            p.line('front', .6, a + step / 2, top - .8, a + step, 9.4)
            p.line('front', .3, a + step / 2, 9.4, a + step / 2, top - .8)
            p.line('front', .3, a, 9.4, a, top - .8)
        p.line('dark', .14, x0 + 2.5, 11.8, x1 - 2.5, 11.8)
        p.line('front', .35, x0 + 1.2, 13.6, x1 - 1.2, 13.6)
        # far truss, seen through: lighter and shifted
        p.line('side', .2, x0 + 2.0 + 1.6, top + .9, x1 - 2.0 + 1.6, top + .9)
    p.line('line', .14, -50, 10, 50, 10)
    for k in range(10):
        x = -46 + k * 10.4; p.oval('glow', x, 10.6, .3, .3)


@landmark('chiayi_fountain', '嘉義中央噴水池', 50)
def chiayi_fountain(p):
    """Chiayi's central fountain roundabout: the tiered fountain basin with its jets of water, and on the
    column at its heart the statue of the KANO pitcher Wu Ming-chieh winding up to throw."""
    # the round basin, seen from the street, with low walls and flowers
    p.oval('dark', 0, 1.4, 24, 3.6)
    p.oval('top', 0, 2.2, 23, 3.2)
    p.oval('water', 0, 2.6, 20, 2.4)
    for k in range(14):
        x = -21 + k * 3.2; p.oval('glass', x, 1.2, 1.4, .8)
    # the tiers
    p.block(-9, 2.6, 9, 5.2, 4, front='line')
    p.oval('top', 0, 5.4, 9, 1.4)
    p.block(-5, 5.2, 5, 9.4, 3, front='line')
    p.oval('top', 0, 9.6, 5, 1.0)
    # water jets arching from the rim into the basin
    for k in range(10):
        a = pi * (k + .5) / 10
        sx, ex = cos(a) * 8.4, cos(a) * 14
        p.line('line', .22, sx, 5.6, (sx + ex) / 2, 10.4 - abs(cos(a)) * 1.6, ex, 3.2)
    for k in range(6):
        a = pi * (k + .5) / 6
        sx, ex = cos(a) * 4.6, cos(a) * 8.0
        p.line('line', .18, sx, 9.8, (sx + ex) / 2, 13.2, ex, 6.0)
    # the column and the statue: the pitcher at the top of his wind-up
    p.block(-1.8, 9.4, 1.8, 19, 1.4, front='line')
    p.poly('dark', -2.2, 18.6, 2.2, 18.6, 2.2, 19.4, -2.2, 19.4)
    p.poly('front', -2.0, 19.4, 2.0, 19.4, 1.8, 20.0, -1.8, 20.0)
    # legs: the pivot leg straight, the stride leg raised high
    p.poly('front', -1.2, 20, -.2, 20, .2, 26, -1.2, 26)
    p.path('front', [('M', 0, 26), ('Q', 2.4, 27.6, 3.4, 25.2), ('L', 4.0, 25.6), ('Q', 3.2, 29.2, .2, 28.0), ('Z',)])
    p.poly('front', 3.4, 25.2, 4.0, 25.6, 3.0, 22.6, 2.4, 22.8)
    # body leaning back, glove arm forward, ball hand back
    p.path('front', [('M', -1.4, 26), ('L', 1.0, 26), ('Q', 1.0, 30.6, -.8, 32.6), ('L', -2.6, 32.0), ('Q', -2.0, 29, -1.4, 26), ('Z',)])
    p.line('front', .7, -.6, 31.8, 2.4, 33.4, 4.2, 32.2)
    p.oval('front', 4.4, 32.2, .9, .8)
    p.line('front', .7, -2.2, 31.6, -4.8, 30.0, -6.4, 31.6)
    p.oval('line', -6.6, 31.9, .45, .45)
    p.oval('front', -1.0, 33.8, 1.1, 1.2)
    p.path('front', [('M', -2.2, 34.2), ('Q', -1.0, 35.8, .4, 34.6), ('L', 1.2, 34.4), ('L', .2, 34.0), ('Z',)])
    p.oval('glow', 0, 19.0, .4, .4)
    # street lamps and palms around the roundabout
    for x in (-20, 20):
        p.line('front', .3, x, 2, x, 12); p.oval('glow', x, 12.4, .5, .5)
    for x in (-15, 15):
        p.line('front', .5, x, 2.4, x + (1 if x > 0 else -1), 16)
        for k in range(5):
            a = pi * (.15 + k * .17); hx = x + (1 if x > 0 else -1)
            p.line('side', .4, hx, 16, hx + cos(a) * 4, 16 + sin(a) * 2.2 - 1.2)


@landmark('hinoki_village', '嘉義檜意森活村', 90)
def hinoki_village(p):
    """Hinoki Village in Chiayi: the old Japanese-era wooden houses of the forestry staff, with their
    grey tiled hip roofs, board walls, sliding windows and fences, among tall trees."""
    def house(cx, w, h, roof, d=6, gate=False):
        p.block(cx - w / 2, 1.4, cx + w / 2, h, d)
        for k in range(int(w / .9)):
            p.line('dark', .08, cx - w / 2 + k * .9, 1.4, cx - w / 2 + k * .9, h)
        p.poly('line', cx - w / 2, 1.4, cx + w / 2, 1.4, cx + w / 2, 2.4, cx - w / 2, 2.4)
        n = int(w / 5)
        for k in range(n):
            x0 = cx - w / 2 + 1.2 + k * (w - 2.4) / n; x1 = x0 + (w - 2.4) / n - 1.2
            p.poly('line', x0, 3.6, x1, 3.6, x1, h - 1.4, x0, h - 1.4)
            p.poly('glass', x0 + .3, 3.9, x1 - .3, 3.9, x1 - .3, h - 1.7, x0 + .3, h - 1.7)
            for j in range(1, 4): p.line('dark', .08, x0 + .3, 3.9 + j * (h - 5.6) / 4, x1 - .3, 3.9 + j * (h - 5.6) / 4)
            p.line('dark', .1, (x0 + x1) / 2, 3.9, (x0 + x1) / 2, h - 1.7)
            if (k + int(cx)) % 2 == 0: p.poly('window', x0 + .6, 4.2, x1 - .6, 4.2, x1 - .6, h - 2.0, x0 + .6, h - 2.0)
        p.xroof(cx, h + .4, w / 2 + 1.4, roof, 1.2, d, ridge=.5, brk=.99, swallow=False, finial=False, gable=False, tiles=int(w * 1.2))
        p.poly('top', cx - w * .25, h + .4 + roof, cx + w * .25, h + .4 + roof, cx + w * .25, h + 1.0 + roof, cx - w * .25, h + 1.0 + roof)
    # tall trees behind
    for k in range(9):
        x = -42 + k * 10.4; h = 22 + (k * 7) % 9
        p.line('dark', .7, x, 1, x, h - 6)
        p.path('side', [('M', x - 4, h - 8), ('Q', x - 5, h, x, h + 3), ('Q', x + 5, h, x + 4, h - 8), ('Q', x, h - 10, x - 4, h - 8), ('Z',)])
        p.oval('glass', x - 1.4, h - 1, 2, 1.4)
    p.poly('top', -45, 0, 45, 0, 45, 1.4, -45, 1.4)
    house(-30, 20, 10, 6.2)
    house(-4, 24, 12, 7.4, 7)
    house(24, 18, 9.4, 5.8)
    # the low wooden fence and the path
    for k in range(46):
        x = -45 + k * 2; p.poly('line', x, 1.4, x + .9, 1.4, x + .9, 3.6, x, 3.6)
    p.poly('dark', -45, 2.4, 45, 2.4, 45, 2.7, -45, 2.7)
    for x in (-17, 12):
        p.line('front', .25, x, 1.4, x, 6.4); p.oval('glow', x, 6.8, .45, .45)


@landmark('alishan_railway', '阿里山小火車與神木', 96)
def alishan_railway(p):
    """Alishan: the little red forest train climbing among the giant cypresses, the great sacred tree
    beside the line, and the sea of clouds over the mountains behind."""
    _hills(p, -48, 48, [(-36, 28), (-12, 38), (14, 30), (38, 36)], 'water')
    # the sea of clouds
    for k in range(9):
        p.oval('line', -44 + k * 11, 22 + (k % 3) * 2, 9, 2.6)
    _hills(p, -48, 48, [(-40, 14), (-20, 20), (6, 16), (30, 22)], 'glass')
    # the sacred tree: a vast, gnarled trunk with a thin crown
    tx = -30
    p.path('front', [('M', tx - 7, 0), ('Q', tx - 4.4, 10, tx - 3.6, 30), ('Q', tx - 3.0, 46, tx - 2.2, 62), ('L', tx + 2.4, 62),
                     ('Q', tx + 3.2, 44, tx + 3.8, 28), ('Q', tx + 4.6, 9, tx + 7.6, 0), ('Z',)])
    p.path('side', [('M', tx + 1, 0), ('Q', tx + 2.2, 20, tx + 1.2, 62), ('L', tx + 2.4, 62), ('Q', tx + 3.2, 44, tx + 3.8, 28), ('Q', tx + 4.6, 9, tx + 7.6, 0), ('Z',)])
    for k in range(10):
        p.line('dark', .16, tx - 2 + (k % 3), 4 + k * 5.6, tx - 1 + (k % 2), 8 + k * 5.6)
    for bx, by, ex, ey in ((tx - 1, 50, tx - 12, 58), (tx + 1, 54, tx + 11, 62), (tx, 60, tx - 7, 68), (tx + 1, 61, tx + 6, 70)):
        p.line('front', .9, bx, by, ex, ey)
    for cx_, cy_, rx_, ry_ in ((tx - 13, 59, 7, 4), (tx - 4, 63, 8, 4.6), (tx + 9, 63, 8, 4.4), (tx - 7, 69, 6.4, 3.6), (tx + 5, 70, 6, 3.4), (tx - 1, 73, 5, 2.8)):
        p.oval('side', cx_, cy_, rx_, ry_)
        p.oval('top', cx_ - rx_ * .25, cy_ + ry_ * .3, rx_ * .5, ry_ * .4)
        p.oval('dark', cx_ + rx_ * .3, cy_ - ry_ * .35, rx_ * .4, ry_ * .3)
    # cypresses along the line
    for k in range(8):
        x = -14 + k * 8.4; h = 24 + (k * 5) % 12
        p.line('dark', .5, x, 6, x, h - 8)
        for j in range(4):
            y = h - 2 - j * 3.6; w = 1.6 + j * .9
            p.poly('side', x - w, y - 2, x + w, y - 2, x, y + 1.6)
    # the track on its embankment
    p.poly('top', -48, 4, 48, 6.4, 48, 7.2, -48, 4.8)
    p.line('line', .2, -48, 5.2, 48, 7.6)
    for k in range(40):
        x = -46 + k * 2.4; y = 4.8 + (x + 48) * .025; p.line('dark', .3, x, y - .6, x + .2, y + .2)
    # the train: a locomotive and three carriages, windows lit at night
    def car(x0, x1, loco=False):
        y0 = 5.4 + (x0 + 48) * .025; y1 = 5.4 + (x1 + 48) * .025
        p.poly('front', x0, y0 + .8, x1, y1 + .8, x1, y1 + 6.6, x0, y0 + 6.6)
        p.poly('line', x0, y0 + 5.2, x1, y1 + 5.2, x1, y1 + 5.8, x0, y0 + 5.8)
        p.path('top', [('M', x0 - .3, y0 + 6.6), ('L', x1 + .3, y1 + 6.6), ('Q', (x0 + x1) / 2, (y0 + y1) / 2 + 8.2, x0 - .3, y0 + 6.6), ('Z',)])
        n = 3 if loco else 5
        for k in range(n):
            u0 = (k + .2) / n; u1 = (k + .8) / n
            a = x0 + (x1 - x0) * u0; b = x0 + (x1 - x0) * u1
            ya = y0 + (y1 - y0) * u0; yb = y0 + (y1 - y0) * u1
            p.poly('glass', a, ya + 2.8, b, yb + 2.8, b, yb + 4.8, a, ya + 4.8)
            p.poly('window', a + .2, ya + 3.0, b - .2, yb + 3.0, b - .2, yb + 4.6, a + .2, ya + 4.6)
        for u in (.2, .8):
            x = x0 + (x1 - x0) * u; y = y0 + (y1 - y0) * u
            p.oval('dark', x, y + .6, .9, .9)
    car(-12, -3, True); car(-2.4, 9); car(9.6, 21); car(21.6, 33)
    p.oval('glow', -12.4, 8.2, .5, .5)


@landmark('high_heel_church', '高跟鞋教堂', 56)
def high_heel_church(p):
    """The High-Heel Wedding Church in Budai: a giant high-heeled shoe built of steel ribs and blue glass
    panels, standing on its plaza by the sea."""
    p.water(-28, 28)
    p.block(-26, 0, 26, 2.2, 8, front='top')
    for k in range(14): p.line('dark', .1, -26 + k * 4, 0, -26 + k * 4, 2.2)
    # the shoe in profile: toe on the left, heel on the right
    sole = [('M', -21, 2.2), ('Q', -23.4, 2.6, -23, 5.6), ('Q', -22.4, 9.4, -16, 11.6), ('Q', -8, 14.2, -2, 18.6),
            ('Q', 4, 23.8, 10.4, 30.6), ('Q', 14.6, 34.6, 18.6, 34.2), ('Q', 21.4, 33.6, 20.6, 28.4),
            ('L', 19.4, 18.6), ('L', 17.4, 2.2), ('L', 15.2, 2.2), ('L', 16.4, 16.4), ('Q', 12, 16.0, 4, 8.6), ('Q', -4, 2.2, -21, 2.2), ('Z',)]
    p.path('glass', sole)
    # the opening of the shoe (its top line) and the inner side seen through it
    p.path('dark', [('M', -16, 11.6), ('Q', -8, 14.2, -2, 18.6), ('Q', 4, 23.8, 10.4, 30.6), ('Q', 14.6, 34.6, 18.6, 34.2),
                    ('Q', 13.6, 31.4, 9.2, 26.6), ('Q', 2, 18.6, -6, 13.4), ('Q', -11, 11.2, -16, 11.6), ('Z',)])
    # steel ribs: contours across the shoe and lines along it
    pts = _sample(sole, 10)
    for k in range(1, 14):
        x = -22 + k * 3.0
        for y0, y1 in _cross(pts, x=x):
            p.line('line', .22, x, y0, x - .6, y1)
    for k in range(1, 8):
        y = 2.2 + k * 4.2
        for x0, x1 in _cross(pts, y=y):
            p.line('line', .18, x0, y, x1, y)
    p.path('line', [('M', -21, 2.2), ('Q', -4, 2.2, 4, 8.6), ('Q', 12, 16.0, 16.4, 16.4), ('L', 15.2, 2.2), ('L', 15.8, 2.2), ('L', 17.0, 17.2),
                    ('Q', 11.8, 17.0, 3.6, 9.4), ('Q', -4, 3.0, -21, 3.0), ('Z',)])
    p.poly('line', 15.2, 2.2, 17.4, 2.2, 19.4, 18.6, 18.6, 18.6)
    for x, y in ((-12, 6), (0, 9), (8, 16)):
        p.oval('glow', x, y, .4, .4)
    # the little side chapel door and benches on the plaza
    p.path('dark', [('M', -6.6, 2.2), ('L', -6.6, 5.4), ('Q', -5.2, 6.6, -3.8, 5.4), ('L', -3.8, 2.2), ('Z',)])
    p.poly('window', -6.2, 2.4, -4.2, 2.4, -4.2, 5.0, -6.2, 5.0)


def _lighthouse(p, cx, base, h, r0, r1, bands=0):
    """A round lighthouse tower: tapering white shaft, gallery, lantern with its dome and the light."""
    p.path('line', [('M', cx - r0, base), ('L', cx + r0, base), ('L', cx + r1, base + h), ('L', cx - r1, base + h), ('Z',)])
    p.path('top', [('M', cx + r0 * .35, base), ('L', cx + r0, base), ('L', cx + r1, base + h), ('L', cx + r1 * .35, base + h), ('Z',)])
    for k in range(bands):
        y0 = base + h * (k * 2 + 1) / (bands * 2 + 1); y1 = base + h * (k * 2 + 2) / (bands * 2 + 1)
        w0 = r0 + (r1 - r0) * (y0 - base) / h; w1 = r0 + (r1 - r0) * (y1 - base) / h
        p.poly('dark', cx - w0, y0, cx + w0, y0, cx + w1, y1, cx - w1, y1)
    for k in range(3):
        y = base + h * (.25 + k * .25); w = r0 + (r1 - r0) * (y - base) / h
        p.path('dark', [('M', cx - .5, y), ('L', cx - .5, y + 1.4), ('Q', cx, y + 1.9, cx + .5, y + 1.4), ('L', cx + .5, y), ('Z',)])
    t = base + h
    p.poly('dark', cx - r1 - 1.2, t, cx + r1 + 1.2, t, cx + r1 + 1.2, t + .7, cx - r1 - 1.2, t + .7)
    for k in range(9):
        x = cx - r1 - 1 + k * (2 * r1 + 2) / 8; p.line('dark', .12, x, t + .7, x, t + 1.8)
    p.line('dark', .2, cx - r1 - 1.2, t + 1.8, cx + r1 + 1.2, t + 1.8)
    p.poly('dark', cx - r1 * .7, t + .7, cx + r1 * .7, t + .7, cx + r1 * .7, t + 4.2, cx - r1 * .7, t + 4.2)
    p.poly('glass', cx - r1 * .55, t + 1.2, cx + r1 * .55, t + 1.2, cx + r1 * .55, t + 3.8, cx - r1 * .55, t + 3.8)
    for k in range(1, 3): p.line('dark', .12, cx - r1 * .55 + k * r1 * .37, t + 1.2, cx - r1 * .55 + k * r1 * .37, t + 3.8)
    p.oval('glow', cx, t + 2.5, r1 * .45, 1.0)
    p.path('dark', [('M', cx - r1 * .85, t + 4.2), ('Q', cx - r1 * .6, t + 6.6, cx, t + 6.8), ('Q', cx + r1 * .6, t + 6.6, cx + r1 * .85, t + 4.2), ('Z',)])
    p.poly('dark', cx - .15, t + 6.8, cx + .15, t + 6.8, cx, t + 8.6)


def _sea_rock(p, cmds, layers=6, lit='top'):
    p.path('front', cmds)
    pts = _sample(cmds, 10)
    ys = [y for _, y in pts]; y0, y1 = min(ys), max(ys)
    for k in range(1, layers):
        y = y0 + (y1 - y0) * k / layers
        for a, b in _cross(pts, y=y):
            p.line('dark', .15, a + .3, y, b - .3, y + .4)
    xs = [x for x, _ in pts]
    return min(xs), max(xs), y1


@landmark('anping_fort', '安平古堡', 70)
def anping_fort(p):
    """Anping Old Fort, once Fort Zeelandia: the old red-brick wall of the Dutch fort, the brick terrace
    with its stairs, the white house on it and the white lookout tower with its round top and flagpole."""
    # the surviving Dutch brick wall, weathered, with banyan roots over it
    p.block(-34, 0, -8, 9, 4)
    p.bricks(-34, 0, -8, 9, .7, 1.6, .07)
    p.path('front', [('M', -34, 9), ('L', -30, 10.4), ('L', -26, 9.6), ('L', -22, 10.8), ('L', -17, 9.4), ('L', -12, 10.2), ('L', -8, 9), ('Z',)])
    for k in range(6):
        p.line('side', .3, -32 + k * 4, 9.6, -33 + k * 4.2, 2 + (k % 3))
    _tree(p, -29, 14, 5.6, 'side', 'glass')
    # the terrace and the stairs up to the fort
    p.block(-8, 0, 32, 10, 10)
    p.bricks(-8, 0, 32, 10, .7, 1.6, .07)
    for k in range(10):
        p.poly('top', 2 - k * .4 + 0, k, 10 + k * .4 - 0, k, 10 + k * .4, k + .3, 2 - k * .4, k + .3)
    p.balustrade(-8, 32, 10, 1.8, 14, 'line')
    # the white house with its red hip roof
    p.block(-2, 11.8, 22, 20, 8, front='line')
    for k in range(6):
        x = 0 + k * 3.6
        p.path('dark', [('M', x, 13), ('L', x, 16.6), ('Q', x + 1.1, 17.8, x + 2.2, 16.6), ('L', x + 2.2, 13), ('Z',)])
        if k % 2: p.poly('window', x + .3, 13.3, x + 1.9, 13.3, x + 1.9, 16.2, x + .3, 16.2)
    p.xroof(10, 20.4, 13.4, 3.8, 1.2, 6, ridge=.6, brk=.99, swallow=False, finial=False, gable=False, tiles=18)
    # the lookout tower: square base, round top, red roof, flag
    p.block(18, 11.8, 26, 30, 5, front='line')
    for y in (16, 21, 26):
        p.path('dark', [('M', 21, y), ('L', 21, y + 2.4), ('Q', 22, y + 3.2, 23, y + 2.4), ('L', 23, y), ('Z',)])
    p.poly('top', 17.4, 29.6, 26.6, 29.6, 26.6, 30.6, 17.4, 30.6)
    p.cylinder(22, 30.6, 35.6, 3.6, front='line')
    for k in range(4):
        p.poly('glass', 19.2 + k * 1.5, 31.6, 20.2 + k * 1.5, 31.6, 20.2 + k * 1.5, 34.2, 19.2 + k * 1.5, 34.2)
    p.path('front', [('M', 17.6, 35.6), ('L', 26.4, 35.6), ('Q', 24.2, 38.4, 22, 39.4), ('Q', 19.8, 38.4, 17.6, 35.6), ('Z',)])
    p.line('dark', .2, 22, 39.4, 22, 45); p.poly('top', 22, 45, 25.6, 44.2, 22, 43.4)
    p.oval('glow', 22, 33, .5, .5)


@landmark('hayashi_store', '林百貨', 70)
def hayashi_store(p):
    """Hayashi Department Store, Tainan's first: five floors of pale tiled walls with a rounded corner,
    tall piers, a band of arched windows at the top, the rooftop shrine and the old lift tower."""
    cx = 0
    p.block(-30, 0, 26, 30, 10)
    # the rounded corner on the left
    p.path('top', [('M', -30, 0), ('L', -30, 30), ('Q', -34, 30, -34.6, 26), ('L', -34.6, 0), ('Z',)])
    for k in range(5):
        y = k * 6
        p.poly('line', -34.6, y + 5.2, 26, y + 5.2, 26, y + 6.0, -34.6, y + 6.0)
        for i in range(12):
            x = -28.4 + i * 4.5
            if k == 4:
                p.path('dark', [('M', x, y + 1.0), ('L', x, y + 3.4), ('Q', x + 1.4, y + 5.0, x + 2.8, y + 3.4), ('L', x + 2.8, y + 1.0), ('Z',)])
                p.path('glass', [('M', x + .3, y + 1.2), ('L', x + .3, y + 3.3), ('Q', x + 1.4, y + 4.5, x + 2.5, y + 3.3), ('L', x + 2.5, y + 1.2), ('Z',)])
            elif k == 0:
                p.poly('glass', x - .2, .4, x + 3.0, .4, x + 3.0, 4.4, x - .2, 4.4)
                p.poly('window', x + .2, .6, x + 2.6, .6, x + 2.6, 3.6, x + .2, 3.6)
            else:
                p.poly('dark', x, y + 1.0, x + 2.8, y + 1.0, x + 2.8, y + 4.4, x, y + 4.4)
                p.poly('glass', x + .3, y + 1.3, x + 2.5, y + 1.3, x + 2.5, y + 4.1, x + .3, y + 4.1)
                p.line('dark', .1, x + 1.4, y + 1.3, x + 1.4, y + 4.1)
                if (i + k) % 4 == 0: p.poly('window', x + .4, y + 1.4, x + 2.4, y + 1.4, x + 2.4, y + 4.0, x + .4, y + 4.0)
        for x in (-33.2, -31.6):
            p.poly('glass', x, y + 1.2, x + 1.1, y + 1.2, x + 1.1, y + 4.2, x, y + 4.2)
    for i in range(13):
        x = -29.4 + i * 4.5 - .7
        p.poly('top', x, 0, x + .9, 0, x + .9, 30, x, 30)
    p.poly('line', -35, 29.4, 26.6, 29.4, 26.6, 31, -35, 31)
    p.poly('dark', -10, 31, 6, 31, 6, 32.2, -10, 32.2)
    # the name board over the corner entrance
    p.poly('front', -34.2, 5.6, -30.4, 5.6, -30.4, 11.6, -34.2, 11.6)
    for k in range(4): p.poly('line', -33.6, 6.2 + k * 1.4, -31.0, 6.2 + k * 1.4, -31.0, 7.2 + k * 1.4, -33.6, 7.2 + k * 1.4)
    # rooftop: the lift machine tower and the little shrine with its gate
    p.block(10, 31, 20, 38, 4, front='top')
    p.poly('dark', 12, 33, 18, 33, 18, 36, 12, 36)
    p.block(-20, 31, -12, 35, 3, front='line')
    p.path('front', [('M', -21.6, 35), ('L', -10.4, 35), ('L', -12.6, 37.8), ('L', -16, 38.8), ('L', -19.4, 37.8), ('Z',)])
    p.poly('front', -27, 31, -26.2, 31, -26.2, 35.4, -27, 35.4); p.poly('front', -23.8, 31, -23, 31, -23, 35.4, -23.8, 35.4)
    p.poly('front', -27.8, 35.2, -22.2, 35.2, -22.2, 36.0, -27.8, 36.0); p.poly('front', -27.4, 34.2, -22.6, 34.2, -22.6, 34.7, -27.4, 34.7)
    p.line('dark', .2, 15, 38, 15, 42); p.oval('glow', 15, 42.2, .4, .4)


@landmark('dragon_tiger_pagodas', '蓮池潭龍虎塔', 90)
def dragon_tiger_pagodas(p):
    """The Dragon and Tiger Pagodas on Lotus Pond: twin seven-storey pagodas with red pillars and
    upturned eaves, entered through the mouths of a dragon and a tiger, joined by a zigzag bridge."""
    p.poly('water', -45, 0, 45, 0, 45, -8, -45, -8)
    # the zigzag bridge
    zz = [(-45, 2.6), (-32, 2.6), (-26, 3.2), (-16, 3.2), (-8, 2.6), (8, 2.6), (16, 3.2), (26, 3.2), (32, 2.6), (45, 2.6)]
    for (x0, y0), (x1, y1) in zip(zz, zz[1:]):
        p.poly('top', x0, y0 - .9, x1, y1 - .9, x1, y1, x0, y0)
        p.line('line', .16, x0, y0 + 1.2, x1, y1 + 1.2)
        for k in range(int((x1 - x0) / 2)):
            x = x0 + k * 2; p.line('line', .1, x, y0 + (y1 - y0) * (x - x0) / (x1 - x0), x, y0 + 1.2)
    for k in range(10):
        x = -42 + k * 9.4; p.line('dark', .4, x, -1, x, 1.8)

    def pagoda(cx, creature):
        b = 4
        p.block(cx - 9, b - 1.2, cx + 9, b, 3, front='top')
        # the creature at the foot: an open mouth as the door
        p.path('front', [('M', cx - 7.6, b), ('Q', cx - 8.4, b + 5.6, cx - 4.4, b + 7.4), ('Q', cx, b + 8.6, cx + 4.4, b + 7.4),
                         ('Q', cx + 8.4, b + 5.6, cx + 7.6, b), ('Z',)])
        p.path('dark', [('M', cx - 3.2, b), ('Q', cx - 3.6, b + 4.2, cx, b + 4.8), ('Q', cx + 3.6, b + 4.2, cx + 3.2, b), ('Z',)])
        for k in range(5):
            p.poly('line', cx - 2.6 + k * 1.2, b + 4.6, cx - 2.0 + k * 1.2, b + 4.6, cx - 2.3 + k * 1.2, b + 3.8)
        p.oval('line', cx - 3.2, b + 6.2, .8, .6); p.oval('line', cx + 3.2, b + 6.2, .8, .6)
        p.oval('dark', cx - 3.2, b + 6.2, .35, .35); p.oval('dark', cx + 3.2, b + 6.2, .35, .35)
        if creature == 'dragon':
            for sgn in (-1, 1):
                p.line('front', .6, cx + sgn * 3, b + 7.6, cx + sgn * 5.6, b + 10.4)
                p.oval('front', cx + sgn * 5.8, b + 10.6, .6, .6)
        else:
            for sgn in (-1, 1):
                p.oval('front', cx + sgn * 4.6, b + 8.2, 1.4, 1.2)
            for k in range(3): p.line('dark', .25, cx - 2 + k * 2, b + 7.0, cx - 1.6 + k * 2, b + 8.2)
        # seven storeys
        y = b + 8.6
        for i in range(7):
            w = 6.0 - i * .45; h = 3.4 - i * .1
            p.block(cx - w, y, cx + w, y + h, 2, front='top')
            for x in (cx - w + .3, cx - w * .35, cx + w * .35 - .6, cx + w - .9):
                p.poly('front', x, y, x + .6, y, x + .6, y + h, x, y + h)
            p.poly('dark', cx - .9, y + .4, cx + .9, y + .4, cx + .9, y + h - .6, cx - .9, y + h - .6)
            if i % 2 == 0: p.poly('window', cx - .6, y + .7, cx + .6, y + .7, cx + .6, y + h - .9, cx - .6, y + h - .9)
            ew = w + 2.2; yt = y + h
            p.path('front', [('M', cx - ew - 1, yt + 1.2), ('Q', cx - ew * .8, yt, cx - ew * .6, yt), ('L', cx + ew * .6, yt),
                             ('Q', cx + ew * .8, yt, cx + ew + 1, yt + 1.2), ('L', cx + ew * .7, yt + 1.6), ('L', cx - ew * .7, yt + 1.6), ('Z',)])
            p.line('line', .2, cx - ew - .8, yt + 1.1, cx - ew * .6, yt + .1, cx + ew * .6, yt + .1, cx + ew + .8, yt + 1.1)
            y = yt + 1.6
        p.poly('front', cx - 1.6, y, cx + 1.6, y, cx + .5, y + 2.4, cx - .5, y + 2.4)
        p.oval('line', cx, y + 2.9, .7, .7); p.poly('line', cx - .15, y + 3.4, cx + .15, y + 3.4, cx, y + 6)
    pagoda(-20, 'dragon')
    pagoda(20, 'tiger')


@landmark('buddha_museum', '佛光山佛陀紀念館', 100)
def buddha_museum(p):
    """The Fo Guang Shan Buddha Museum: the great seated bronze Buddha behind the main hall, the hall
    crowned by its stupa dome, and the eight pagodas lining the way in front."""
    # the great Buddha behind
    bx = 0
    p.block(-20, 8, 20, 14, 8, front='top')
    p.path('front', [('M', -18, 14), ('Q', -20, 20, -14, 23), ('Q', 0, 24.6, 14, 23), ('Q', 20, 20, 18, 14), ('Z',)])
    p.path('front', [('M', -13, 22), ('Q', -14.6, 36, -10.6, 44), ('Q', -7, 49.4, -4, 50), ('L', 4, 50), ('Q', 7, 49.4, 10.6, 44), ('Q', 14.6, 36, 13, 22), ('Z',)])
    p.path('side', [('M', 4, 50), ('Q', 7, 49.4, 10.6, 44), ('Q', 14.6, 36, 13, 22), ('L', 10, 22.4), ('Q', 11, 34, 8, 43), ('Q', 6, 48, 3, 50), ('Z',)])
    for k in range(6): p.line('dark', .25, -10 + k, 25 + k * 3.6, -6 + k, 26 + k * 3.6)
    p.path('top', [('M', -6, 24.6), ('Q', 0, 22.6, 6, 24.6), ('Q', 5.4, 28.0, 0, 28.2), ('Q', -5.4, 28.0, -6, 24.6), ('Z',)])
    p.oval('front', bx, 55.4, 5.2, 5.6)
    p.path('side', [('M', 1.6, 50.6), ('Q', 5.2, 52, 5.2, 55.4), ('Q', 5, 59, 3, 60.4), ('Q', 4, 56, 1.6, 50.6), ('Z',)])
    for sgn in (-1, 1):
        p.path('front', [('M', sgn * 4.8, 57), ('Q', sgn * 6.6, 55.6, sgn * 5.8, 51), ('L', sgn * 5, 51.4), ('Q', sgn * 5.2, 54.4, sgn * 4.3, 55.8), ('Z',)])
    for k in range(20):
        a = pi * (.08 + k * .044); p.oval('dark', cos(a) * 4.6, 57 + sin(a) * 4.0, .5, .5)
    p.oval('front', 0, 61.8, 3, 2); p.line('dark', .2, -2.6, 56.2, -1, 56); p.line('dark', .2, 1, 56, 2.6, 56.2)
    p.oval('glow', 0, 58.6, .5, .5)
    # the main hall with its stupa dome and the four little stupas at its corners
    p.block(-26, 0, 26, 12, 10, front='top')
    for k in range(12):
        x = -24 + k * 4.2; p.poly('dark', x, 1, x + 2.4, 1, x + 2.4, 9.6, x, 9.6)
        if k % 3 == 1: p.poly('window', x + .3, 1.3, x + 2.1, 1.3, x + 2.1, 6, x + .3, 6)
    p.poly('line', -26.6, 11.4, 26.6, 11.4, 26.6, 12.6, -26.6, 12.6)
    p.path('front', [('M', -12, 12.6), ('Q', -12, 22, 0, 23.4), ('Q', 12, 22, 12, 12.6), ('Z',)])
    p.path('side', [('M', 3, 23), ('Q', 12, 22, 12, 12.6), ('L', 8, 12.6), ('Q', 8, 21, 2, 23.2), ('Z',)])
    p.poly('top', -1.6, 23.2, 1.6, 23.2, 1.2, 25.6, -1.2, 25.6)
    for k in range(4): p.oval('top', 0, 26.2 + k * 1.2, 1.4 - k * .25, .5)
    p.poly('line', -.2, 30.4, .2, 30.4, 0, 33.4)
    for x in (-22, 22):
        p.path('front', [('M', x - 3, 12.6), ('Q', x - 3, 16.4, x, 17), ('Q', x + 3, 16.4, x + 3, 12.6), ('Z',)])
        p.poly('top', x - .5, 17, x + .5, 17, x, 19.6)
    # the eight pagodas, four each side, nearer ones bigger
    for sgn in (-1, 1):
        for k in range(4):
            x = sgn * (31 + k * 5.4); s = 1.0 - k * .1
            p.block(x - 2.6 * s, 0, x + 2.6 * s, 1.4 * s, 1.4, front='top')
            y = 1.4 * s
            for j in range(7):
                w = (2.0 - j * .18) * s; h = 2.2 * s
                p.block(x - w, y, x + w, y + h, 1.0, front='top')
                p.poly('dark', x - .3 * s, y + .4 * s, x + .3 * s, y + .4 * s, x + .3 * s, y + h - .5 * s, x - .3 * s, y + h - .5 * s)
                p.path('front', [('M', x - w - 1.2 * s, y + h + .6 * s), ('L', x + w + 1.2 * s, y + h + .6 * s), ('L', x + w * .7, y + h + 1.1 * s),
                                 ('L', x - w * .7, y + h + 1.1 * s), ('Z',)])
                p.poly('front', x - w - .4 * s, y + h, x + w + .4 * s, y + h, x + w + 1.2 * s, y + h + .6 * s, x - w - 1.2 * s, y + h + .6 * s)
                y += h + 1.1 * s
            p.poly('line', x - .15, y, x + .15, y, x, y + 2.4 * s)


@landmark('eluanbi_lighthouse', '鵝鑾鼻燈塔', 70)
def eluanbi_lighthouse(p):
    """The Eluanbi Lighthouse at Taiwan's southern tip: the white tower with its black lantern, the
    fortified white wall with gun slits around its foot, palms and the sea below."""
    p.water(-35, 35)
    p.path('side', [('M', -35, 0), ('Q', -20, 5, 0, 5.6), ('Q', 22, 5.4, 35, 2), ('L', 35, 0), ('Z',)])
    p.path('top', [('M', -32, 3.4), ('Q', -10, 6.6, 30, 3.6), ('Q', 0, 5.0, -32, 3.4), ('Z',)])
    # the fortified wall
    p.block(-20, 5, 20, 10.6, 6, front='line')
    for k in range(8):
        x = -18 + k * 5; p.poly('dark', x, 7.2, x + .6, 7.2, x + .6, 9.4, x, 9.4)
    for k in range(10):
        x = -20 + k * 4.2; p.block(x, 10.6, x + 2.4, 11.8, 1.2, front='line')
    # the tower
    _lighthouse(p, 0, 10.6, 38, 4.6, 3.2)
    p.block(-11, 10.6, -4, 16, 3, front='line'); p.poly('dark', -9, 11, -7, 11, -7, 14, -9, 14)
    # palms
    for x, h in ((-28, 18), (-23, 22), (25, 20), (30, 16)):
        p.line('front', .5, x, 4, x + (1.2 if x > 0 else -1.2), h)
        hx = x + (1.2 if x > 0 else -1.2)
        for k in range(6):
            a = pi * (.05 + k * .18)
            p.path('side', [('M', hx, h), ('Q', hx + cos(a) * 3, h + sin(a) * 1.4 + .6, hx + cos(a) * 5, h + sin(a) * 2.4 - 2.2), ('Q', hx + cos(a) * 2.6, h + sin(a) * .8, hx, h), ('Z',)])


@landmark('sail_rock', '墾丁船帆石', 70)
def sail_rock(p):
    """Sail Rock off Kenting: the tall coral-limestone rock standing in the sea like a ship's sail (some
    see a famous profile in it), bushes on its top, the beach and the green headland behind."""
    _hills(p, -35, 35, [(-26, 14), (-4, 20), (22, 16)])
    p.poly('water', -35, 0, 35, 0, 35, -8, -35, -8)
    p.path('top', [('M', -35, 0), ('Q', -26, 2.2, -12, 1.4), ('L', -12, 0), ('Z',)])
    rock = [('M', -4, -1), ('Q', -6, 6, -9, 14), ('Q', -13, 24, -10, 31), ('Q', -6, 36, 1, 34.6), ('Q', 7.6, 33, 9.6, 26),
            ('Q', 10.6, 16, 9.0, 8), ('Q', 8.4, 2.2, 7, -1), ('Z',)]
    _sea_rock(p, rock, 9)
    p.path('side', [('M', 3.6, -1), ('Q', 6.4, 10, 6.6, 20), ('Q', 6.4, 30, 1, 34.6), ('Q', 7.6, 33, 9.6, 26), ('Q', 10.6, 16, 9.0, 8), ('Q', 8.4, 2.2, 7, -1), ('Z',)])
    for x, y, r in ((-6, 33.4, 2.0), (-1.4, 35.2, 2.2), (3.6, 34, 1.8), (-9.6, 30.4, 1.4)):
        p.oval('side', x, y, r, r * .7); p.oval('glass', x - r * .3, y + r * .2, r * .5, r * .35)
    for x, y in ((-4, 8), (-8, 20), (5, 12), (4, 24), (-3, 28)):
        p.oval('dark', x, y, .8, 1.2)
    for k in range(7):
        x = -30 + k * 9; p.line('line', .25, x, -2 - (k % 3) * 1.6, x + 5, -2 - (k % 3) * 1.6)
    p.path('line', [('M', -10, -1), ('Q', 0, .6, 11, -1), ('Q', 0, 0, -10, -1), ('Z',)])


@landmark('turtle_island', '龜山島', 96)
def turtle_island(p):
    """Guishan Island off Yilan: the volcanic island shaped like a swimming turtle, its high shell, the
    low head reaching east and the long tail, with surf at its foot and fishing boats."""
    p.poly('water', -48, 0, 48, 0, 48, -8, -48, -8)
    shell = [('M', -40, 0), ('Q', -36, 3.6, -30, 6), ('Q', -22, 12, -14, 26), ('Q', -8, 36, -2, 35.4), ('Q', 6, 34, 12, 24),
             ('Q', 17, 14, 22, 9), ('Q', 26, 6.4, 30, 6.6), ('Q', 34, 7.8, 36.4, 6.4), ('Q', 38, 4.6, 38, 2.6), ('Q', 40, 1.2, 42, 0), ('Z',)]
    p.path('front', shell)
    p.path('side', [('M', -2, 35.4), ('Q', 6, 34, 12, 24), ('Q', 17, 14, 22, 9), ('Q', 26, 6.4, 30, 6.6), ('L', 30, 4), ('Q', 20, 6, 12, 14), ('Q', 4, 26, -2, 35.4), ('Z',)])
    # the head on the right: a smooth dome
    p.path('top', [('M', 30, 6.6), ('Q', 34, 7.8, 36.4, 6.4), ('Q', 38, 4.6, 38, 2.6), ('Q', 34, 4.6, 30, 6.6), ('Z',)])
    # forest texture, gullies and the cliffs at its foot
    for k in range(14):
        x = -26 + k * 3.4; y = 6 + 26 * max(0, 1 - abs(x + 2) / 24) * .9
        p.oval('glass', x, y, 1.8, 1.0)
    for x0, y0, x1, y1 in ((-16, 26, -20, 8), (-6, 33, -10, 12), (4, 32, 2, 10), (12, 22, 14, 6)):
        p.line('dark', .25, x0, y0, (x0 + x1) / 2 - 1, (y0 + y1) / 2, x1, y1)
    p.path('line', [('M', -40, 0), ('Q', -36, 1.6, -30, 1.4), ('Q', -10, .6, 10, 1.4), ('Q', 30, 1.0, 42, 0), ('Q', 0, .4, -40, 0), ('Z',)])
    for k in range(9):
        x = -44 + k * 11; p.line('line', .25, x, -1.6 - (k % 3) * 1.8, x + 6, -1.6 - (k % 3) * 1.8)
    for bx in (-30, 18):
        p.path('dark', [('M', bx - 3, -1), ('L', bx + 3, -1), ('L', bx + 2.2, -2.2), ('L', bx - 2.4, -2.2), ('Z',)])
        p.poly('top', bx - 1, -1, bx + 1, -1, bx + 1, .6, bx - 1, .6)


@landmark('lanyang_museum', '蘭陽博物館', 80)
def lanyang_museum(p):
    """The Lanyang Museum in Toucheng: a great wedge rising out of the wetland pond like the tilted
    cuesta rocks of the coast, its face a patchwork of stone and glass panels, mirrored in the water."""
    p.poly('water', -40, 0, 40, 0, 40, -10, -40, -10)
    face = [(-34, 0), (30, 0), (30, 4), (-6, 34), (-30, 14)]
    p.poly('front', *[v for pt in face for v in pt])
    p.poly('side', 30, 0, 36, 3, 36, 6.4, 30, 4)
    p.poly('top', -6, 34, 30, 4, 36, 6.4, 0, 37.2)
    # the patchwork: rows of panels in four tones, following the slope
    tones = ['top', 'glass', 'front', 'line', 'dark', 'glass', 'top']
    pts = face[:]
    for j in range(12):
        y = .6 + j * 2.7
        for a, b in _cross(pts, y=y + 1.3):
            n = max(1, int((b - a) / 2.6))
            for i in range(n):
                x0 = a + i * (b - a) / n + .15; x1 = a + (i + 1) * (b - a) / n - .15
                t = tones[(i * 3 + j * 5 + i * j) % len(tones)]
                p.poly(t, x0, y, x1, y, x1, y + 2.4, x0, y + 2.4)
                if t == 'glass' and (i + j) % 3 == 0:
                    p.poly('window', x0 + .3, y + .4, x1 - .3, y + .4, x1 - .3, y + 2.0, x0 + .3, y + 2.0)
    p.line('line', .4, -34, 0, -30, 14, -6, 34, 30, 4)
    # its reflection in the pond
    for j in range(7):
        y = -.8 - j * 1.3
        w = 28 - j * 3
        p.poly('glass', -30 + j * .6, y, -30 + j * .6 + w * 1.8, y, -30 + j * .6 + w * 1.8, y - .6, -30 + j * .6, y - .6)
    # the low entrance and a footbridge across the pond
    p.poly('dark', -24, 0, -16, 0, -16, 3, -24, 3); p.poly('window', -23.4, .2, -16.6, .2, -16.6, 2.6, -23.4, 2.6)
    p.poly('top', -40, .2, -24, .2, -24, 1, -40, 1)


@landmark('qingshui_cliff', '清水斷崖', 96)
def qingshui_cliff(p):
    """The Qingshui Cliffs: sheer marble cliffs plunging into the blue Pacific, ridge behind ridge
    along the coast, the old highway cut into the face with its tunnel mouths, surf at the foot."""
    p.poly('water', -48, 0, 48, 0, 48, -8, -48, -8)
    # far headlands, lighter, and the near cliff, dark and tall
    p.path('water', [('M', 6, 0), ('Q', 12, 26, 22, 34), ('Q', 34, 40, 48, 30), ('L', 48, 0), ('Z',)])
    p.path('glass', [('M', -12, 0), ('Q', -6, 36, 6, 46), ('Q', 18, 52, 30, 40), ('Q', 26, 20, 20, 0), ('Z',)])
    cliff = [('M', -48, 0), ('L', -48, 72), ('L', -44, 70), ('L', -41, 73), ('L', -37, 67), ('L', -33, 68), ('L', -29, 60), ('Q', -24, 52, -22, 40), ('Q', -21, 22, -18, 10), ('Q', -16, 3, -12, 0), ('Z',)]
    p.path('front', cliff)
    p.path('side', [('M', -26, 0), ('Q', -24, 20, -24, 40), ('Q', -26, 56, -32, 64), ('Q', -24, 54, -22, 40), ('Q', -21, 22, -18, 10), ('Q', -16, 3, -12, 0), ('Z',)])
    for k in range(12):
        y = 4 + k * 5
        p.line('dark', .18, -46, y, -22 - (k % 3) * 2, y + 2)
    p.path('glass', [('M', -48, 72), ('L', -44, 70), ('L', -41, 73), ('L', -37, 67), ('L', -33, 68), ('L', -29, 60), ('L', -31, 58), ('L', -36, 63), ('L', -42, 66), ('L', -48, 66), ('Z',)])
    # the cliff road with its tunnel mouths, and a car's lights
    p.path('top', [('M', -48, 14), ('Q', -32, 15.4, -20, 16), ('L', -20, 17.2), ('Q', -32, 16.6, -48, 15.2), ('Z',)])
    for x in (-40, -27):
        p.path('dark', [('M', x - 1.6, 15.2), ('L', x - 1.6, 17.4), ('Q', x, 19, x + 1.6, 17.4), ('L', x + 1.6, 15.2), ('Z',)])
    p.oval('glow', -33, 15.8, .4, .3)
    # surf
    p.path('line', [('M', -48, 0), ('Q', -30, 1.2, -12, 0), ('Q', 0, 1, 20, 0), ('Q', 0, .3, -48, 0), ('Z',)])
    for k in range(10):
        x = -44 + k * 9.6; p.line('line', .25, x, -1.4 - (k % 3) * 1.8, x + 5, -1.4 - (k % 3) * 1.8)


@landmark('eternal_spring_shrine', '太魯閣長春祠', 80)
def eternal_spring_shrine(p):
    """The Eternal Spring Shrine in Taroko Gorge: the small red-pillared shrine with its green tile roof,
    perched on the cliff above the river, a waterfall pouring out from beneath it."""
    # the gorge walls
    p.path('glass', [('M', -40, 0), ('L', -40, 60), ('Q', -30, 58, -24, 46), ('Q', -20, 30, -18, 0), ('Z',)])
    p.path('front', [('M', -10, 0), ('Q', -8, 18, -6, 26), ('L', 30, 26), ('Q', 34, 40, 40, 56), ('L', 40, 0), ('Z',)])
    for k in range(8):
        p.line('dark', .16, -8 + k * 6, 4 + k * 2.6, 30, 6 + k * 2.8)
    # the river
    p.poly('water', -40, 0, 40, 0, 40, -6, -40, -6)
    for k in range(8): p.line('line', .3, -36 + k * 9, -1.4 - (k % 2) * 2, -31 + k * 9, -1.4 - (k % 2) * 2)
    # the waterfall from the spring under the shrine
    p.path('line', [('M', -2, 26), ('Q', -4.6, 14, -3.6, 0), ('L', 2.6, 0), ('Q', 2.0, 14, 3.4, 26), ('Z',)])
    for k in range(7):
        x = -2.6 + k * .9; p.line('glass', .14, x + .4, 25, x - .6 + (k % 2) * .3, .4)
    p.oval('line', -.6, .4, 6, 1.4)
    # the shrine on its stone ledge
    p.block(-8, 26, 12, 29, 4, front='top')
    p.block(-5, 29, 9, 37, 5)
    for x in (-4.6, -.6, 4.4, 8.2):
        p.poly('front', x, 29, x + .8, 29, x + .8, 37, x, 37)
    p.poly('dark', -3.4, 29, 3.8, 29, 3.8, 35, -3.4, 35)
    p.poly('window', -2.6, 29.4, 3.0, 29.4, 3.0, 34, -2.6, 34)
    p.brackets(-5, 9, 37.2, 8, .9)
    p.xroof(2, 37.8, 9.4, 5.6, 2.4, 4, ridge=.5, brk=.5, tiles=14)
    # trees clinging to the cliff and the bridge below
    for x, y in ((14, 30), (20, 28), (26, 30), (-14, 34), (-20, 42), (18, 40)):
        _tree(p, x, y, 2.4, 'side', 'glass')
    p.path('top', [('M', -30, 6), ('Q', 0, 9.4, 30, 6), ('L', 30, 5.2), ('Q', 0, 8.6, -30, 5.2), ('Z',)])
    for k in range(13): p.line('line', .1, -28 + k * 4.6, 6.4 + 1.4 * (1 - ((-28 + k * 4.6) / 30) ** 2), -28 + k * 4.6, 7.8 + 1.4 * (1 - ((-28 + k * 4.6) / 30) ** 2))


@landmark('sanxiantai', '三仙台八拱橋', 96)
def sanxiantai(p):
    """Sanxiantai off the Taitung coast: the eight-arched footbridge snaking over the sea like a dragon's
    back to the island of three great rocks."""
    p.poly('water', -48, 0, 48, 0, 48, -8, -48, -8)
    # the island with its three rocks on the right
    p.path('side', [('M', 18, 0), ('Q', 22, 6, 30, 7), ('Q', 40, 7.6, 48, 5), ('L', 48, 0), ('Z',)])
    for x, h, w in ((26, 18, 4.4), (33, 24, 5), (41, 16, 4)):
        _sea_rock(p, [('M', x - w, 5), ('Q', x - w * 1.1, h * .7, x - w * .3, h), ('Q', x + w * .5, h * 1.02, x + w * .9, h * .6), ('Q', x + w * 1.2, 8, x + w, 5), ('Z',)], 6)
        p.path('side', [('M', x + w * .2, 5), ('Q', x + w * .5, h * .6, x - w * .1, h * .98), ('Q', x + w * .5, h * 1.02, x + w * .9, h * .6), ('Q', x + w * 1.2, 8, x + w, 5), ('Z',)])
    # the eight arches, rising and falling
    x0 = -46; xe = 18
    n = 8; S = (xe - x0) / n
    for i in range(n):
        a = x0 + i * S; b = a + S; m = (a + b) / 2
        hgt = 7 + 3 * sin((i + .5) / n * pi)
        p.path('front', [('M', a, 1), ('Q', a + S * .22, hgt * 1.02, m, hgt + .4), ('Q', b - S * .22, hgt * 1.02, b, 1),
                         ('L', b - .9, 1), ('Q', b - S * .26, hgt - 1.6, m, hgt - 1.2), ('Q', a + S * .26, hgt - 1.6, a + .9, 1), ('Z',)])
        p.path('line', [('M', a + .3, 1.6), ('Q', a + S * .22, hgt * 1.02 + .2, m, hgt + .9), ('Q', b - S * .22, hgt * 1.02 + .2, b - .3, 1.6),
                        ('L', b, 1.6), ('Q', b - S * .2, hgt * 1.04 + .5, m, hgt + 1.3), ('Q', a + S * .2, hgt * 1.04 + .5, a, 1.6), ('Z',)])
        for k in range(1, 6):
            u = k / 6; xx = a + S * u
            yy = 1 + (hgt + .4 - 1) * (1 - (2 * u - 1) ** 2) * 1.0
            p.line('line', .1, xx, yy, xx, yy + 1.2)
        p.block(a - .7, -1, a + .7, 1.6, 1, front='top')
    p.oval('glow', -14, 11.6, .4, .4)
    for k in range(9): p.line('line', .25, -44 + k * 10, -1.6 - (k % 3) * 1.8, -39 + k * 10, -1.6 - (k % 3) * 1.8)


@landmark('luye_balloon', '鹿野高台熱氣球', 84)
def luye_balloon(p):
    """Luye Highland in Taitung: hot-air balloons of many colours rising over the green tableland and its
    rows of tea, the Central Range behind."""
    _hills(p, -42, 42, [(-30, 26), (-6, 32), (18, 28), (36, 22)], 'water')
    p.path('glass', [('M', -42, 0), ('L', -42, 8), ('Q', -20, 10.6, 0, 10), ('Q', 22, 9.4, 42, 7), ('L', 42, 0), ('Z',)])
    def balloon(x, y, r, tone, stripes):
        p.path(tone, [('M', x - r * .45, y - r * 1.05), ('Q', x - r * 1.05, y - r * .4, x - r, y + r * .1), ('Q', x - r * .9, y + r * 1.1, x, y + r * 1.12),
                      ('Q', x + r * .9, y + r * 1.1, x + r, y + r * .1), ('Q', x + r * 1.05, y - r * .4, x + r * .45, y - r * 1.05), ('Z',)])
        for k in range(1, stripes):
            u = -1 + 2 * k / stripes
            p.line('dark', .14 * r / 5, x + u * r * .45, y - r * 1.05, x + u * r * 1.02, y + r * .1, x + u * r * .5, y + r * 1.0)
        p.path('line', [('M', x - r * .9, y + r * .3), ('Q', x, y + r * .05, x + r * .9, y + r * .3), ('L', x + r * .95, y - r * .05), ('Q', x, y - r * .3, x - r * .95, y - r * .05), ('Z',)])
        p.line('dark', .1, x - r * .45, y - r * 1.05, x - r * .25, y - r * 1.5); p.line('dark', .1, x + r * .45, y - r * 1.05, x + r * .25, y - r * 1.5)
        p.poly('front', x - r * .25, y - r * 1.5, x + r * .25, y - r * 1.5, x + r * .22, y - r * 1.75, x - r * .22, y - r * 1.75)
        p.oval('glow', x, y - r * 1.12, r * .14, r * .1)
    balloon(-4, 44, 9, 'top', 8)
    balloon(-26, 30, 6, 'glass', 6)
    balloon(20, 34, 7, 'line', 7)
    balloon(34, 54, 4, 'front', 5)
    balloon(-36, 52, 3.4, 'line', 4)
    # tea bushes in rows on the slope, and the little observation deck
    for j in range(4):
        y = 1.2 + j * 1.8
        p.path('side', [('M', -40, y), ('Q', 0, y + .6, 40, y - .4), ('L', 40, y + .3), ('Q', 0, y + 1.3, -40, y + .7), ('Z',)])
    p.block(26, 8, 36, 10, 3, front='top'); p.balustrade(26, 36, 10, 1.4, 5)


@landmark('penghu_bridge', '澎湖跨海大橋', 100)
def penghu_bridge(p):
    """The Penghu Great Bridge between Baisha and Xiyu: a long low bridge over the strait on many piers,
    rising gently in the middle, its lamp posts in a row and the little memorial pavilion at its end."""
    p.poly('water', -50, 0, 50, 0, 50, -8, -50, -8)
    deck = lambda x: 5.4 + 3.2 * (1 - (x / 38) ** 2) if abs(x) < 38 else 5.4
    pts = [(-50 + k * 2, deck(-50 + k * 2)) for k in range(51)]
    p.poly('front', *[v for x, y in pts for v in (x, y)], *[v for x, y in reversed(pts) for v in (x, y - 1.6)])
    p.poly('line', *[v for x, y in pts for v in (x, y + .9)], *[v for x, y in reversed(pts) for v in (x, y + .5)])
    for x, y in pts[::1]:
        p.line('line', .1, x, y, x, y + .5)
    for k in range(25):
        x = -48 + k * 4; y = deck(x)
        p.block(x - .7, -1, x + .7, y - 1.6, 1.2, front='top')
    for k in range(13):
        x = -44 + k * 7.4; y = deck(x)
        p.line('front', .2, x, y, x, y + 4.4); p.line('front', .14, x, y + 4.4, x + .8, y + 4.6); p.oval('glow', x + .8, y + 4.4, .3, .3)
    # the pavilion at the near end, on the shore
    p.path('top', [('M', -50, 0), ('Q', -44, 4, -38, 4), ('L', -38, 0), ('Z',)])
    p.block(-48, 4, -40, 5, 3, front='top')
    for x in (-47.4, -41.4):
        p.poly('front', x, 5, x + .6, 5, x + .6, 9, x, 9)
    p.xroof(-44, 9.2, 5.6, 4.0, 1.8, 3, ridge=.4, brk=.6, tiles=8)
    for k in range(9): p.line('line', .25, -46 + k * 11, -1.6 - (k % 3) * 1.8, -40 + k * 11, -1.6 - (k % 3) * 1.8)


@landmark('twin_hearts', '七美雙心石滬', 90)
def twin_hearts(p):
    """The Twin Hearts Stone Weir on Qimei: two heart-shaped walls of piled basalt set into the shallows
    below the cliff, seen from the clifftop at low tide, the sea washing over the stones."""
    p.poly('water', -45, -8, 45, -8, 45, 22, -45, 22)
    p.poly('glass', -45, 22, 45, 22, 45, 24, -45, 24)
    # the green clifftop in the foreground on the right and the basalt cliff
    p.path('side', [('M', 18, -8), ('Q', 24, 6, 32, 14), ('Q', 40, 20, 45, 22), ('L', 45, -8), ('Z',)])
    for k in range(8):
        p.line('dark', .25, 22 + k * 2.6, -8, 24 + k * 2.6, 8 + k)
    p.path('top', [('M', 32, 14), ('Q', 40, 20, 45, 22), ('L', 45, 24.6), ('Q', 38, 22, 30, 15.6), ('Z',)])
    # the shallow reef flat
    p.path('top', [('M', -45, -2), ('Q', -20, 4, 0, 2), ('Q', 12, 1, 20, -8), ('L', -45, -8), ('Z',)])
    # two hearts, seen at a slant (squashed), each a wall of stones
    def heart(cx, cy, s):
        def pt(t):
            x = 16 * sin(t) ** 3
            y = 13 * cos(t) - 5 * cos(2 * t) - 2 * cos(3 * t) - cos(4 * t)
            return cx + x * s, cy + y * s * .42
        outer = [pt(2 * pi * k / 48) for k in range(48)]
        p.poly('front', *[v for q in outer for v in q])
        inner = [((x - cx) * .82 + cx, (y - cy) * .78 + cy + .2 * s) for x, y in outer]
        p.poly('water', *[v for q in inner for v in q])
        for k in range(0, 48, 2):
            x, y = outer[k]; p.oval('top', x, y, .55 * s * 1.4, .3 * s * 1.4)
    heart(-14, 8, 1.05)
    heart(6, 6, .9)
    # the wall that links them and runs to the shore
    p.line('front', .9, -2, 12, -4, 14, -20, 18)
    for k in range(10):
        p.line('line', .25, -40 + k * 8, 16 + (k % 3) * 2, -35 + k * 8, 16 + (k % 3) * 2)
    p.path('line', [('M', -45, -2), ('Q', -20, 4, 0, 2), ('Q', 12, 1, 20, -8), ('L', 19, -8), ('Q', 11, .4, 0, 1.4), ('Q', -20, 3.4, -45, -2.6), ('Z',)])


@landmark('juguang_tower', '金門莒光樓', 56)
def juguang_tower(p):
    """Juguang Tower in Kinmen: a three-storey palace-style tower on its terrace, red columns and white
    balustrades on every floor, each under curving eaves, the top crowned by a hip-and-gable roof."""
    p.block(-26, 0, 26, 5, 10, front='top')
    for k in range(6):
        p.poly('line', -7 + k * .5, k * .8, 7 - k * .5, k * .8, 7 - k * .5, k * .8 + .3, -7 + k * .5, k * .8 + .3)
    p.balustrade(-26, -7.4, 5, 2, 6); p.balustrade(7.4, 26, 5, 2, 6)
    def storey(b, w, h, eave_half, cols):
        p.block(-w, b, w, b + h, 6, front='line')
        for k in range(cols):
            x = -w + .6 + k * (2 * w - 1.2) / (cols - 1)
            p.poly('front', x - .55, b, x + .55, b, x + .55, b + h, x - .55, b + h)
        for k in range(cols - 1):
            x0 = -w + 1.4 + k * (2 * w - 1.2) / (cols - 1); x1 = x0 + (2 * w - 1.2) / (cols - 1) - 1.6
            p.poly('glass', x0, b + 1.2, x1, b + 1.2, x1, b + h - 1.4, x0, b + h - 1.4)
            for j in range(1, 3): p.line('dark', .1, x0 + j * (x1 - x0) / 3, b + 1.2, x0 + j * (x1 - x0) / 3, b + h - 1.4)
            if k % 2 == 0: p.poly('window', x0 + .3, b + 1.5, x1 - .3, b + 1.5, x1 - .3, b + h - 1.7, x0 + .3, b + h - 1.7)
        p.brackets(-w, w, b + h + .1, int(w * 1.2), 1.0)
    storey(5, 15, 8, 0, 6)
    p.xroof(0, 13.8, 20, 4.4, 3.0, 6, ridge=.72, brk=.99, swallow=False, finial=False, gable=False, tiles=28)
    p.balustrade(-14, 14, 17.6, 2.2, 10)
    storey(17.6, 12, 7.4, 0, 5)
    p.xroof(0, 25.8, 16.4, 4.0, 2.8, 5, ridge=.7, brk=.99, swallow=False, finial=False, gable=False, tiles=24)
    p.balustrade(-11, 11, 29.4, 2.0, 8)
    storey(29.4, 9, 6.4, 0, 4)
    p.xroof(0, 36.6, 13.6, 9.0, 3.4, 5, ridge=.5, brk=.5, tiles=20)
    p.poly('line', -2.6, 14.6, 2.6, 14.6, 2.6, 16.6, -2.6, 16.6)


@landmark('wind_lion', '金門風獅爺', 36)
def wind_lion(p):
    """A Kinmen Wind Lion God: the upright stone lion that guards the village from the wind, with its
    curly mane, round eyes and wide grin, a red cape over its shoulders, standing on a stone base."""
    p.block(-12, 0, 12, 4, 6, front='top')
    p.poly('line', -12, 3.4, 12, 3.4, 12, 4, -12, 4)
    p.block(-8, 4, 8, 11, 5, front='top')
    p.poly('dark', -5, 6, 5, 6, 5, 9.6, -5, 9.6)
    for k in range(4): p.poly('line', -4.2 + k * 2.2, 6.6, -3.0 + k * 2.2, 6.6, -3.0 + k * 2.2, 9.0, -4.2 + k * 2.2, 9.0)
    # legs and body
    p.poly('front', -5, 11, -1.4, 11, -1.6, 20, -5.2, 20); p.poly('front', 1.4, 11, 5, 11, 5.2, 20, 1.6, 20)
    for x in (-3.3, 3.3):
        for k in range(3): p.line('dark', .25, x - 1.2 + k * 1.2, 11, x - 1.2 + k * 1.2, 11.8)
    p.path('front', [('M', -6, 19), ('L', 6, 19), ('Q', 7, 28, 6, 34), ('L', -6, 34), ('Q', -7, 28, -6, 19), ('Z',)])
    p.path('side', [('M', 3, 19), ('L', 6, 19), ('Q', 7, 28, 6, 34), ('L', 3.4, 34), ('Z',)])
    # arms: one holding a brush, the other a seal
    p.path('front', [('M', -6, 32), ('Q', -9.6, 28, -8.4, 23.6), ('L', -6.6, 23.6), ('Q', -7.4, 27.6, -5.4, 30), ('Z',)])
    p.path('front', [('M', 6, 32), ('Q', 9.6, 28, 8.4, 23.6), ('L', 6.6, 23.6), ('Q', 7.4, 27.6, 5.4, 30), ('Z',)])
    p.poly('line', -9.2, 21.6, -6.8, 21.6, -6.8, 24.2, -9.2, 24.2); p.poly('line', 7.6, 22.4, 8.4, 22.4, 8.4, 27, 7.6, 27)
    # the red cape tied at the neck
    p.path('glass', [('M', -7, 34), ('Q', -8.6, 26, -7.4, 20.6), ('L', 7.4, 20.6), ('Q', 8.6, 26, 7, 34), ('Q', 0, 36, -7, 34), ('Z',)])
    p.path('front', [('M', -5.4, 33), ('L', 5.4, 33), ('Q', 4.6, 26, 0, 22), ('Q', -4.6, 26, -5.4, 33), ('Z',)])
    p.oval('line', 0, 33.6, 1.4, .9)
    # the head with curly mane, big round eyes, a broad grin
    p.oval('front', 0, 40.4, 7.4, 6.8)
    for k in range(18):
        a = 2 * pi * k / 18; p.oval('dark', cos(a) * 6.8, 40.4 + sin(a) * 6.2, 1.1, 1.0)
    p.oval('top', 0, 40.6, 5.4, 5.0)
    for sgn in (-1, 1):
        p.oval('line', sgn * 2.2, 42.4, 1.5, 1.4); p.oval('dark', sgn * 2.2, 42.2, .7, .7)
        p.path('dark', [('M', sgn * 3.6, 44.4), ('Q', sgn * 2.2, 45.6, sgn * .8, 44.6), ('Z',)])
    p.oval('front', 0, 40.2, 1.6, 1.2); p.oval('dark', -.6, 40, .35, .3); p.oval('dark', .6, 40, .35, .3)
    p.path('dark', [('M', -3.8, 38.2), ('Q', 0, 34.6, 3.8, 38.2), ('Q', 0, 36.8, -3.8, 38.2), ('Z',)])
    for k in range(5): p.poly('line', -2.4 + k * 1.2, 37.4, -1.6 + k * 1.2, 37.4, -2.0 + k * 1.2, 36.6)
    for sgn in (-1, 1):
        p.oval('front', sgn * 5.8, 45.8, 1.6, 1.4); p.oval('dark', sgn * 5.8, 45.8, .7, .6)


@landmark('qinbi_village', '馬祖芹壁聚落', 90)
def qinbi_village(p):
    """Qinbi village on Beigan, Matsu: granite stone houses in the Fujian style terraced up the hillside,
    their tile roofs held down by rows of stones, the bay below with Turtle Island out in the water."""
    p.poly('water', -45, 0, 45, 0, 45, -8, -45, -8)
    p.path('water', [('M', -45, 6), ('Q', -36, 40, -12, 44), ('Q', 14, 46, 30, 30), ('Q', 40, 20, 45, 10), ('L', 45, 6), ('Z',)])
    p.path('glass', [('M', -45, 0), ('Q', -40, 30, -20, 34), ('Q', 8, 36, 26, 24), ('Q', 38, 14, 45, 4), ('L', 45, 0), ('Z',)])
    for k in range(16):
        x = -42 + k * 5.6; y = 4 + 26 * (1 - abs(x + 6) / 40)
        p.oval('side', x, y + 3, 2.0, 1.0)
    # the little turtle island in the bay
    p.path('front', [('M', 26, -1), ('Q', 30, 4, 34, 4.2), ('Q', 38, 4, 40, 1.4), ('Q', 41.6, 1.6, 42.4, -1), ('Z',)])
    # terraces of houses
    rows = [(1.6, [(-36, 8), (-25, 9), (-14, 8), (-4, 9), (7, 8), (17, 8)]),
            (9.6, [(-32, 8), (-22, 9), (-11, 8), (0, 9), (11, 8)]),
            (17.4, [(-26, 9), (-15, 8), (-4, 9), (7, 8)]),
            (24.8, [(-20, 8), (-9, 9), (2, 8)])]
    for b, houses in reversed(rows):
        for x, w in houses:
            h = 5.2
            p.block(x, b, x + w, b + h, 3, front='top')
            for j in range(int(h / .9)):
                y = b + .9 * j + .45
                for i in range(int(w / 1.4)):
                    xx = x + (i + (j % 2) * .5) * 1.4
                    if xx < x + w - .4: p.line('dark', .08, xx, y - .45, xx, y + .45)
                p.line('dark', .08, x, y, x + w, y)
            p.poly('dark', x + w * .4, b, x + w * .6, b, x + w * .6, b + 3.2, x + w * .4, b + 3.2)
            for xx in (x + 1, x + w - 2.2):
                p.poly('dark', xx, b + 2.4, xx + 1.2, b + 2.4, xx + 1.2, b + 3.8, xx, b + 3.8)
                p.poly('window', xx + .2, b + 2.6, xx + 1.0, b + 2.6, xx + 1.0, b + 3.6, xx + .2, b + 3.6)
            # tile roof with the rows of holding stones
            p.path('front', [('M', x - .8, b + h), ('L', x + w + .8, b + h), ('L', x + w - 1.4, b + h + 2.4), ('L', x + 1.4, b + h + 2.4), ('Z',)])
            for k in range(int(w / 1.6)):
                p.oval('line', x + 1.4 + k * 1.6, b + h + 1.2, .32, .28)
            p.poly('dark', x - .3, b + h, x + w + .3, b + h, x + w + .3, b + h + .3, x - .3, b + h + .3)


@landmark('dongyin_lighthouse', '東引燈塔', 70)
def dongyin_lighthouse(p):
    """The Dongyong Lighthouse on Dongyin, Matsu: the white British-built tower beside its white keeper's
    house, standing on the granite cliff top above the sea, with the fog-signal building nearby."""
    p.water(-35, 35)
    cliff = [('M', -35, 0), ('Q', -32, 12, -24, 16), ('Q', -10, 20, 10, 19), ('Q', 24, 18, 30, 10), ('Q', 33, 4, 35, 0), ('Z',)]
    _sea_rock(p, cliff, 5)
    p.path('side', [('M', 20, 0), ('Q', 22, 12, 30, 10), ('Q', 33, 4, 35, 0), ('Z',)])
    p.path('glass', [('M', -26, 16), ('Q', -10, 20.4, 10, 19.4), ('Q', 22, 18.6, 28, 12.6), ('Q', 10, 18.2, -10, 18.8), ('Q', -18, 18.4, -26, 16), ('Z',)])
    # keeper's house: white, with a low parapet and arched windows
    p.block(-16, 18, 2, 25, 6, front='line')
    for k in range(4):
        x = -14.6 + k * 4.2
        p.path('dark', [('M', x, 19.2), ('L', x, 22.2), ('Q', x + 1, 23.2, x + 2, 22.2), ('L', x + 2, 19.2), ('Z',)])
        if k % 2: p.poly('window', x + .3, 19.5, x + 1.7, 19.5, x + 1.7, 21.8, x + .3, 21.8)
    p.poly('top', -16.4, 24.4, 2.4, 24.4, 2.4, 25.4, -16.4, 25.4)
    # the tower
    _lighthouse(p, 6, 18.6, 30, 3.6, 2.8)
    # fog-signal house and a path
    p.block(14, 18.6, 22, 22.6, 3, front='line'); p.poly('dark', 16, 19, 18, 19, 18, 21.4, 16, 21.4)
    p.line('line', .3, 2, 18.8, 14, 18.8)


def _lattice(p, half, y0, y1, leg, levels, band=lambda y: 'front', step=1.2):
    """A steel lattice tower seen from the front: two legs (outer edge half(y), leg width leg(y)),
    horizontal girders at the given levels and X-bracing between them, coloured in bands."""
    ys = []
    y = y0
    while y < y1: ys.append(y); y += step
    ys.append(y1)
    for a, b in zip(ys, ys[1:]):
        role = band((a + b) / 2)
        for sgn in (-1, 1):
            oa, ob = half(a), half(b); ia, ib = oa - leg(a), ob - leg(b)
            r = role if sgn < 0 else ('side' if role == 'front' else role)
            p.poly(r, sgn * oa, a, sgn * ob, b, sgn * ib, b, sgn * ia, a)
    for a, b in zip(levels, levels[1:]):
        ia, ib = half(a) - leg(a) * .6, half(b) - leg(b) * .6
        role = band((a + b) / 2)
        w = max(.08, leg((a + b) / 2) * .18)
        p.line(role, w, -ia, a, ib, b); p.line(role, w, ia, a, -ib, b)
        m = (a + b) / 2; im = half(m) - leg(m) * .6
        p.line(role, w * .7, -ia, a, -im * .0, m) if False else None
    for y in levels:
        h = half(y); role = band(y)
        p.poly(role, -h, y - .25, h, y - .25, h, y + .25, -h, y + .25)


@landmark('tokyo_tower', '東京鐵塔', 46)
def tokyo_tower(p):
    """Tokyo Tower: the lattice tower painted in bands of orange and white, its four legs spreading over
    the building at its foot, the main deck two-fifths of the way up, the top deck and the antenna."""
    def half(y):
        if y < 42: return 3.6 + 16.4 * ((42 - y) / 34) ** 1.7
        if y < 72: return 2.2 + 1.4 * (72 - y) / 30
        return 1.0 + 1.2 * max(0, 86 - y) / 14
    def leg(y):
        return max(.5, half(y) * (.22 if y < 42 else .45))
    bands = [(8, 20), (26, 34), (46, 54), (60, 66), (74, 80), (86, 92)]
    band = lambda y: 'glass' if any(a <= y < b for a, b in bands) else 'line'
    # the building at the foot
    p.block(-22, 0, 22, 8, 8, front='top')
    for k in range(10):
        x = -20 + k * 4.2; p.poly('glass', x, 1, x + 3, 1, x + 3, 6, x, 6)
        if k % 3 == 1: p.poly('window', x + .3, 1.3, x + 2.7, 1.3, x + 2.7, 4, x + .3, 4)
    _lattice(p, half, 8, 86, leg, [8, 14, 20, 26, 32, 38, 42, 50, 58, 66, 72, 79, 86], band)
    # the arch between the legs at the bottom
    p.path('glass', [('M', -16.8, 8), ('Q', -12, 17.6, 0, 18.8), ('Q', 12, 17.6, 16.8, 8), ('L', 15.4, 8), ('Q', 11, 16.4, 0, 17.4), ('Q', -11, 16.4, -15.4, 8), ('Z',)])
    # the main deck (two floors) and the top deck
    p.block(-6.6, 41, 6.6, 47, 5, front='line')
    for y in (42, 44.6):
        p.poly('glass', -6.2, y, 6.2, y, 6.2, y + 1.8, -6.2, y + 1.8)
        for k in range(8): p.line('dark', .1, -6.2 + k * 1.77, y, -6.2 + k * 1.77, y + 1.8)
    p.poly('window', -5.6, 42.3, 5.6, 42.3, 5.6, 43.4, -5.6, 43.4)
    p.block(-3.6, 71, 3.6, 74.6, 3, front='line'); p.poly('glass', -3.3, 71.6, 3.3, 71.6, 3.3, 73.8, -3.3, 73.8)
    p.poly('window', -2.8, 72, 2.8, 72, 2.8, 73.4, -2.8, 73.4)
    # the antenna mast in bands
    for k in range(7):
        y = 86 + k * 2; p.poly('glass' if k % 2 == 0 else 'line', -.7 + k * .06, y, .7 - k * .06, y, .62 - k * .06, y + 2, -.62 + k * .06, y + 2)
    p.line('line', .25, 0, 100, 0, 104); p.oval('glow', 0, 104, .4, .4)


@landmark('skytree', '東京晴空塔', 26)
def skytree(p):
    """Tokyo Skytree: the tallest tower in Japan, a white steel lattice that turns from a triangle at its
    foot into a circle as it rises, the two ringed observation decks and the long antenna at the top."""
    def half(y):
        if y < 56: return 2.4 + 5.6 * ((56 - y) / 56) ** 1.25
        if y < 74: return 2.4 - .5 * (y - 56) / 18
        return 1.6
    leg = lambda y: half(y) * .34
    _lattice(p, half, 0, 82, leg, [k * 3.2 for k in range(26)], lambda y: 'line', 1.0)
    p.poly('front', -1.2, 0, 1.2, 0, .9, 56, -.9, 56)
    for k in range(18):
        y = 2 + k * 3; h = half(y) * .7
        p.line('top', .14, -h, y, 0, y + 1.6, h, y)
    def ring(y, hw, h, rows):
        p.path('side', [('M', hw * .1, y), ('L', hw, y + h * .15), ('L', hw, y + h * .85), ('L', hw * .1, y + h), ('Z',)])
        p.path('line', [('M', -hw, y + h * .15), ('L', -hw * .1, y), ('L', hw * .1, y), ('L', hw * .1, y + h), ('L', -hw * .1, y + h), ('L', -hw, y + h * .85), ('Z',)])
        for k in range(rows):
            yy = y + h * (.22 + k * .6 / rows)
            p.poly('glass', -hw + .2, yy, hw - .2, yy, hw - .2, yy + h * .5 / rows, -hw + .2, yy + h * .5 / rows)
            p.poly('window', -hw + .5, yy + .1, hw - 1.2, yy + .1, hw - 1.2, yy + h * .35 / rows, -hw + .5, yy + h * .35 / rows)
    ring(54, 4.6, 6, 3)
    ring(70, 3.2, 3, 2)
    for k in range(6):
        y = 82 + k * 2.4; w = .9 - k * .1
        p.poly('line', -w, y, w, y, w - .05, y + 2.4, -w + .05, y + 2.4); p.line('dark', .08, -w, y, w, y + 2.4)
    p.poly('line', -.3, 96.4, .3, 96.4, .1, 104, -.1, 104); p.oval('glow', 0, 104, .4, .4)
    p.block(-11, 0, 11, 3.6, 5, front='top')
    for k in range(7): p.poly('glass', -10 + k * 3, .6, -8 + k * 3, .6, -8 + k * 3, 2.8, -10 + k * 3, 2.8)


def _shachi(p, x, y, s, sgn):
    """A golden shachihoko on a castle ridge end: a fish-tiger with its tail flipped up."""
    p.path('glow' if False else 'line', [('M', x, y), ('Q', x + sgn * 1.6 * s, y + .4 * s, x + sgn * 1.4 * s, y + 2.0 * s),
                                         ('Q', x + sgn * 2.4 * s, y + 3.0 * s, x + sgn * 2.0 * s, y + 3.4 * s), ('Q', x + sgn * .8 * s, y + 2.2 * s, x - sgn * .2 * s, y + 1.0 * s), ('Z',)])


def _jroof(p, cx, b, half, h, d=5, hafu=None, kara=False):
    """A Japanese castle roof seen from the front: a hipped roof with gently upswept corners and an
    optional triangular gable (chidori-hafu) or curved gable (kara-hafu) set in the middle of its slope."""
    p.xroof(cx, b, half, h, 1.4, d, ridge=.42, brk=.99, swallow=False, finial=False, gable=False, tiles=int(half * 1.3))
    if hafu:
        w = hafu
        p.path('line', [('M', cx - w, b + h * .2), ('L', cx, b + h * .95), ('L', cx + w, b + h * .2), ('Z',)])
        p.path('front', [('M', cx - w - .8, b + h * .1), ('L', cx, b + h * 1.05), ('L', cx + w + .8, b + h * .1), ('L', cx + w, b + h * .1), ('L', cx, b + h * .85), ('L', cx - w, b + h * .1), ('Z',)])
        p.oval('dark', cx, b + h * .5, w * .16, w * .16)
    if kara:
        w = kara
        p.path('front', [('M', cx - w - 1, b - .2), ('Q', cx - w * .6, b + .3, cx - w * .4, b + h * .6), ('Q', cx, b + h * 1.0, cx + w * .4, b + h * .6),
                         ('Q', cx + w * .6, b + .3, cx + w + 1, b - .2), ('L', cx + w, b + .5), ('Q', cx, b + h * .5, cx - w, b + .5), ('Z',)])
        p.path('line', [('M', cx - w + .4, b + .6), ('Q', cx, b + h * .52, cx + w - .4, b + .6), ('Z',)])


@landmark('osaka_castle', '大阪城', 62)
def osaka_castle(p):
    """Osaka Castle's main keep: the steep battered stone base above the moat, five white storeys under
    green tiled roofs with triangular and curved gables, the dark top storey with its gilded tigers and
    the golden fish on the ridge."""
    p.poly('water', -31, 0, 31, 0, 31, -6, -31, -6)
    # battered stone base
    p.frustum(-28, 28, 0, -21, 21, 16, 10, front='front')
    for j in range(8):
        y = 1 + j * 2; t = y / 16; l = -28 + 7 * t; r = 28 - 7 * t
        p.line('dark', .14, l + .3, y, r - .3, y)
        off = 1.6 if j % 2 else 0
        x = l + off + 3.2
        while x < r - .5:
            p.line('dark', .12, x, y, x + .4, y + 2); x += 3.2
    # storeys
    st = [(19, 6.4, 'w'), (16, 6.0, 'w'), (13.4, 5.6, 'w'), (11, 5.2, 'w'), (8.6, 5.6, 'd')]
    y = 16
    roofs = [(22.6, 3.8, 8, None), (19.4, 3.6, None, 6), (16.6, 3.4, 5.4, None), (14.0, 3.2, 4.6, None), (11.6, 4.4, None, None)]
    for (w, h, kind), (rh, rhh, hafu, kara) in zip(st, roofs):
        p.block(-w, y, w, y + h, 6, front='top' if kind == 'w' else 'dark')
        n = max(3, int(w / 3))
        for k in range(n):
            x = -w + 1.2 + k * (2 * w - 2.4) / n
            if kind == 'w':
                p.poly('dark', x + .3, y + 1.6, x + 1.6, y + 1.6, x + 1.6, y + h - 1.6, x + .3, y + h - 1.6)
                for j in range(3): p.line('top', .08, x + .3 + j * .43, y + 1.6, x + .3 + j * .43, y + h - 1.6)
                if k % 3 == 1: p.poly('window', x + .4, y + 1.8, x + 1.5, y + 1.8, x + 1.5, y + h - 1.8, x + .4, y + h - 1.8)
            else:
                p.poly('line', x + .2, y + .8, x + 2.2, y + .8, x + 2.2, y + h - 1.2, x + .2, y + h - 1.2)
                p.path('dark', [('M', x + .5, y + 1.6), ('Q', x + 1.2, y + 2.8, x + 1.9, y + 1.6), ('L', x + 1.9, y + 3.6), ('L', x + .5, y + 3.6), ('Z',)])
        p.poly('line', -w - .2, y + h - .6, w + .2, y + h - .6, w + .2, y + h - .3, -w - .2, y + h - .3)
        _jroof(p, 0, y + h, rh, rhh, 6, hafu=hafu, kara=kara)
        y += h + rhh * .55
    top = y - 4.4 * .55 + 4.4
    for sgn in (-1, 1):
        _shachi(p, sgn * 11.6 * .42, top + .9, 1.1, sgn)
    p.oval('glow', 0, 25, .6, .6)


@landmark('kyoto_pagoda', '京都五重塔', 40)
def kyoto_pagoda(p):
    """The five-storey pagoda of Toji in Kyoto: five wide wooden roofs stacked over small square storeys,
    each roof reaching far out on deep bracketing, and the bronze spire with its nine rings on top."""
    p.block(-15, 0, 15, 3, 8, front='top')
    y = 3
    for i in range(5):
        w = 7.6 - i * .55; h = 5.6 - i * .2; rw = 18.6 - i * 1.0
        p.block(-w, y, w, y + h, 4)
        for x in (-w + .3, -w * .33, w * .33 - .5, w - .8):
            p.poly('front', x, y, x + .5, y, x + .5, y + h, x, y + h)
        p.poly('dark', -1.6, y + .3, 1.6, y + .3, 1.6, y + h - 1.0, -1.6, y + h - 1.0)
        if i < 4: p.balustrade(-w - .6, w + .6, y, 1.0, 6)
        for k in range(6): p.poly('glass', -1.4 + k * .5, y + .5, -1.2 + k * .5, y + .5, -1.2 + k * .5, y + h - 1.2, -1.4 + k * .5, y + h - 1.2)
        p.brackets(-w - 1.2, w + 1.2, y + h + .2, 7, 1.2)
        rt = y + h + .2
        p.path('side', [('M', rw * .3, rt + 3), ('L', rw * .3 + 2.2, rt + 3.8), ('L', rw + 2.4, rt + 1.8), ('L', rw + 1.6, rt + .6), ('Z',)])
        p.path('front', [('M', -rw - 1, rt + 1.0), ('Q', -rw * .7, rt - .4, -rw * .4, rt - .2), ('L', rw * .4, rt - .2), ('Q', rw * .7, rt - .4, rw + 1, rt + 1.0),
                         ('L', rw * .32, rt + 3.4), ('L', -rw * .32, rt + 3.4), ('Z',)])
        p.line('line', .3, -rw - .9, rt + .9, -rw * .4, rt - .1, rw * .4, rt - .1, rw + .9, rt + .9)
        for k in range(14):
            u = k / 13; p.line('dark', .12, -rw * .3 + rw * .6 * u, rt + 3.3, -rw * .8 + rw * 1.6 * u, rt + .1)
        y = rt + 3.4
    # the spire: base, nine rings, water flame and jewel
    p.block(-2, y, 2, y + 1.4, 2, front='top')
    p.path('front', [('M', -2.2, y + 1.4), ('Q', -2.4, y + 3.4, 0, y + 3.6), ('Q', 2.4, y + 3.4, 2.2, y + 1.4), ('Z',)])
    p.line('line', .5, 0, y + 3.6, 0, y + 22)
    for k in range(9):
        yy = y + 4.4 + k * 1.5; p.oval('line', 0, yy, 1.6 - k * .05, .36); p.oval('dark', .3, yy - .05, 1.0 - k * .04, .16)
    p.path('line', [('M', -1.6, y + 18.6), ('Q', -2.4, y + 19.8, -.6, y + 21), ('L', 0, y + 19.6), ('L', .6, y + 21), ('Q', 2.4, y + 19.8, 1.6, y + 18.6), ('Z',)])
    p.oval('line', 0, y + 22.4, .7, .7)


@landmark('namsan_tower', '首爾 N 首爾塔', 56)
def namsan_tower(p):
    """N Seoul Tower on Namsan: the slender tower standing on the wooded top of the mountain in the
    middle of Seoul, with its round observation decks, the tall red-and-white antenna and the city below."""
    _hills(p, -28, 28, [(-18, 20), (0, 30), (16, 22)], 'water')
    for k in range(18):
        x = -24 + k * 2.8; y = max(1, 30 * (1 - (abs(x) / 26) ** 1.6) - 2)
        p.oval('glass', x, y, 1.4, .8)
    for k in range(11):
        x = -27 + k * 5; h = 2 + (k * 7) % 5
        p.block(x, 0, x + 3.6, h, 2, front='top'); p.poly('window', x + .6, .6, x + 1.4, .6, x + 1.4, h - .6, x + .6, h - .6)
    b = 30
    p.block(-5, b, 5, b + 3.4, 4, front='top')
    p.frustum(-2.6, 2.6, b + 3.4, -1.7, 1.7, b + 34, 3, front='top')
    for k in range(10): p.line('line', .1, -1.6, b + 5 + k * 3, 1.6, b + 5 + k * 3)
    def disc(y, r, h, role):
        p.path('side', [('M', 0, y), ('L', r, y + .4), ('L', r, y + h - .2), ('L', 0, y + h), ('Z',)])
        p.poly(role, -r, y + .4, 0, y, 0, y + h, -r, y + h - .2)
        p.oval('top', 0, y + h, r, r * .22)
    disc(b + 34, 4.6, 2.2, 'front')
    disc(b + 36.4, 5.2, 4.6, 'line')
    for k in range(10): p.poly('glass', -4.8 + k * 1, b + 37.4, -4.2 + k * 1, b + 37.4, -4.2 + k * 1, b + 40.2, -4.8 + k * 1, b + 40.2)
    p.poly('window', -4.6, b + 38, 3.6, b + 38, 3.6, b + 39.6, -4.6, b + 39.6)
    disc(b + 41.2, 4.4, 2.4, 'front')
    disc(b + 43.8, 3.0, 1.4, 'line')
    for k in range(10):
        y = b + 45.4 + k * 2.2; w = .9 - k * .06
        p.poly('glass' if k % 2 == 0 else 'line', -w, y, w, y, w - .06, y + 2.2, -w + .06, y + 2.2)
    p.oval('glow', 0, b + 67.6, .5, .5)


@landmark('hong_kong', '香港維港天際線', 96)
def hong_kong(p):
    """Victoria Harbour, Hong Kong: the Bank of China Tower with its triangular glass facets and X
    bracing, Two IFC with its ribbed crown, the towers around them, the Peak behind and a Star Ferry."""
    _hills(p, -48, 48, [(-34, 34), (-12, 46), (14, 40), (38, 30)])
    p.poly('water', -48, 0, 48, 0, 48, -8, -48, -8)
    def tower(l, r, h, d=4, role='top', rows=None, seed=0):
        p.block(l, 1, r, h, d, front=role)
        for k in range(int((h - 2) / 1.6)):
            y = 2 + k * 1.6; p.line('dark', .1, l, y, r, y)
            if (k * 7 + seed) % 5 == 0: p.poly('window', l + .4, y + .2, l + (r - l) * .6, y + .2, l + (r - l) * .6, y + 1.2, l + .4, y + 1.2)
    for l, r, h, s in ((-46, -40, 20, 1), (-41, -36, 28, 2), (-34, -28, 24, 3), (-20, -15, 30, 4), (-6, -1, 26, 5), (18, 24, 34, 6), (30, 35, 22, 7), (38, 44, 26, 8), (43, 47, 18, 9)):
        tower(l, r, h, 3, 'top', seed=s)
    # Two IFC: tapering in setbacks, the crown of ribs
    x0, x1 = -32, -22
    for k, (w, y0, y1) in enumerate(((5, 1, 46), (4.3, 46, 58), (3.6, 58, 66), (3.0, 66, 72))):
        c = (x0 + x1) / 2
        p.block(c - w, y0, c + w, y1, 4, front='glass' if k == 0 else 'top')
        for j in range(int((y1 - y0) / 1.4)): p.line('dark', .09, c - w, y0 + j * 1.4, c + w, y0 + j * 1.4)
        for j in range(4): p.line('line', .12, c - w + j * w * .66, y0, c - w + j * w * .66, y1)
    c = -27
    for k in range(7):
        x = c - 2.6 + k * .86; p.poly('line', x, 72, x + .4, 72, x + .2 + (x - c) * .12, 78 - abs(x - c) * .6, x + .1 + (x - c) * .12, 78 - abs(x - c) * .6)
    # Bank of China Tower: stacked triangular prisms, white X bracing, two masts
    cx = 6; w = 7
    p.block(cx - w, 1, cx + w, 8, 5, front='top')
    p.poly('glass', cx - w, 8, cx + w, 8, cx + w, 52, cx - w, 52)
    p.poly('glass', cx - w, 52, cx + w, 52, cx + w * .2, 68, cx - w * .2, 68)
    p.poly('side', cx + w, 8, cx + w + 2.6, 9.6, cx + w + 2.6, 44, cx + w, 52)
    p.poly('side', cx - w * .2, 68, cx + w * .2, 68, cx + w * .2 + 1.6, 69, cx + 1.6, 78)
    p.poly('glass', cx - w * .2, 68, cx + w * .2, 68, cx, 82)
    p.poly('side', cx, 82, cx + w * .2, 68, cx + w * .2 + 1.2, 69)
    for y0, y1 in ((8, 22), (22, 36), (36, 50)):
        p.line('line', .4, cx - w, y0, cx + w, y1); p.line('line', .4, cx + w, y0, cx - w, y1); p.line('line', .35, cx - w, y1, cx + w, y1)
    p.line('line', .4, cx - w, 8, cx - w, 52); p.line('line', .4, cx + w, 8, cx + w, 52); p.line('line', .4, cx, 8, cx, 82)
    p.line('line', .35, cx - w, 52, cx, 82); p.line('line', .35, cx + w, 52, cx, 82)
    for y0, y1 in ((52, 60), (60, 68)):
        a = w * (1 - (y0 - 52) / 30 * 1.6); b2 = w * (1 - (y1 - 52) / 30 * 1.6)
    p.line('line', .3, cx - 1.2, 72, cx - 1.2, 90); p.line('line', .3, cx + 1.4, 70, cx + 1.4, 86)
    p.oval('glow', cx - 1.2, 90, .4, .4); p.oval('glow', cx + 1.4, 86, .4, .4)
    # Star Ferry
    p.path('front', [('M', 20, -1), ('L', 34, -1), ('L', 33, -3), ('L', 21, -3), ('Z',)])
    p.block(22, -1, 32, 1.4, 2, front='top'); p.poly('glass', 22.6, -.6, 31.4, -.6, 31.4, .8, 22.6, .8)
    p.poly('line', 24, 1.4, 30, 1.4, 30, 2.4, 24, 2.4)
    for k in range(9): p.line('line', .3, -44 + k * 10, -2 - (k % 3) * 1.6, -38 + k * 10, -2 - (k % 3) * 1.6)


@landmark('oriental_pearl', '上海東方明珠', 44)
def oriental_pearl(p):
    """The Oriental Pearl Tower in Shanghai: three great columns and three slanting legs carrying the two
    big pink spheres, little spheres strung between, the space module and the antenna above."""
    def ball(cx, cy, r, role='glass'):
        p.oval(role, cx, cy, r, r)
        p.path('side', [('M', cx + r * .2, cy - r * .98), ('Q', cx + r * 1.02, cy - r * .9, cx + r, cy), ('Q', cx + r * 1.02, cy + r * .9, cx + r * .2, cy + r * .98),
                        ('Q', cx + r * .8, cy, cx + r * .2, cy - r * .98), ('Z',)])
        p.oval('top', cx - r * .38, cy + r * .4, r * .3, r * .22)
        for k in (-.5, 0, .5): p.line('dark', .12, cx - (r * r - (k * r) ** 2) ** .5, cy + k * r, cx + (r * r - (k * r) ** 2) ** .5, cy + k * r)
    p.block(-20, 0, 20, 4, 8, front='top')
    for sgn in (-1, 1):
        p.poly('front', sgn * 17, 4, sgn * 15, 4, sgn * 4.6, 22, sgn * 6.4, 22)
    for x in (-4.2, 0, 3.4):
        p.poly('front' if x < 2 else 'side', x - 1.0, 4, x + 1.0, 4, x + 1.0, 62, x - 1.0, 62)
    ball(0, 24, 8.4)
    p.poly('dark', -6, 24, 6, 24, 6, 25.4, -6, 25.4); p.poly('window', -5.6, 24.2, 5.6, 24.2, 5.6, 25.2, -5.6, 25.2)
    for k in range(5):
        y = 35 + k * 3.6; ball(0, y, 1.6)
    ball(0, 58, 6.0)
    p.poly('dark', -4.2, 58, 4.2, 58, 4.2, 59.2, -4.2, 59.2); p.poly('window', -3.8, 58.2, 3.8, 58.2, 3.8, 59.0, -3.8, 59.0)
    p.poly('front', -.8, 64, .8, 64, .8, 76, -.8, 76)
    ball(0, 78, 2.6)
    for k in range(8):
        y = 80.6 + k * 2.2; w = .7 - k * .07
        p.poly('line', -w, y, w, y, w - .07, y + 2.2, -w + .07, y + 2.2)
    p.oval('glow', 0, 98.4, .4, .4)
    for sgn in (-1, 1): ball(sgn * 11.6, 6.6, 2.0)


@landmark('marina_bay_sands', '新加坡濱海灣金沙', 92)
def marina_bay_sands(p):
    """Marina Bay Sands: three hotel towers, each two leaning blocks that meet as they rise, with the
    long boat-shaped SkyPark laid across their tops and reaching out past the last tower, the lotus of
    the ArtScience Museum and the bay in front."""
    p.poly('water', -46, 0, 46, 0, 46, -8, -46, -8)
    p.poly('top', -46, 0, 46, 0, 46, 1.2, -46, 1.2)
    for c in (-18, 2, 22):
        # each tower: the straight back leg and the leaning front leg that curves in to meet it
        p.block(c - 2, 1.2, c + 5, 54, 4, front='top')
        p.path('front', [('M', c - 8, 1.2), ('L', c - 2, 1.2), ('L', c - 2, 54), ('Q', c - 3.6, 32, c - 8, 1.2), ('Z',)])
        p.path('glass', [('M', c - 7, 2), ('L', c - 2.6, 2), ('L', c - 2.6, 50), ('Q', c - 4.2, 30, c - 7, 2), ('Z',)])
        for k in range(30):
            y = 3 + k * 1.7
            p.line('dark', .1, c - 2, y, c + 5, y)
            xl = c - 8 + 6 * (y - 1.2) / 52.8
            p.line('line', .08, max(xl, c - 7.6), y, c - 2.2, y)
            if k % 5 == 2: p.poly('window', c - 1.4, y + .3, c + 1.4, y + .3, c + 1.4, y + 1.3, c - 1.4, y + 1.3)
        p.poly('line', c - 2.2, 1.2, c - 1.8, 1.2, c - 1.8, 54, c - 2.2, 54)
    # the SkyPark
    p.path('front', [('M', -27, 54), ('L', 36, 54), ('Q', 40, 54.4, 42, 55.6), ('L', 42, 57.2), ('L', -27, 57.2), ('Z',)])
    p.poly('top', -27, 57.2, 42, 57.2, 43.6, 58.2, -25.4, 58.2)
    p.poly('dark', -27, 54, 42, 54, 42, 54.6, -27, 54.6)
    for k in range(18):
        x = -24 + k * 3.6; p.oval('glass', x, 58.6, 1.1, .6)
    p.poly('water', 30, 57.6, 41, 57.6, 41, 58, 30, 58)
    # the ArtScience Museum's lotus petals on the left
    cx = -36
    p.block(-40, 1.2, -32, 3, 3, front='top')
    for k in range(5):
        x = cx - 6 + k * 3
        p.path('top' if k % 2 else 'line', [('M', x, 3), ('Q', x - 1.6 + (k - 2) * .6, 9, x + (k - 2) * 2.2, 14 - abs(k - 2) * 1.4), ('Q', x + 2.2 + (k - 2) * .2, 9, x + 2.4, 3), ('Z',)])
    for k in range(9): p.line('line', .25, -44 + k * 10, -2 - (k % 3) * 1.6, -38 + k * 10, -2 - (k % 3) * 1.6)


@landmark('wat_arun', '曼谷鄭王廟', 74)
def wat_arun(p):
    """Wat Arun, the Temple of Dawn in Bangkok: the great central prang rising in tiers covered in
    porcelain flowers, its steep stairs, the four smaller prangs at its corners and the river in front."""
    p.poly('water', -37, 0, 37, 0, 37, -6, -37, -6)
    p.block(-34, 0, 34, 3, 8, front='top')
    p.balustrade(-34, 34, 3, 1.6, 20)
    def prang(cx, b, s):
        # stepped base terraces
        y = b
        for i, (w, h) in enumerate(((11, 3), (9.6, 3), (8.4, 3.4), (7.2, 3.2))):
            p.block(cx - w * s, y, cx + w * s, y + h * s, 3 * s, front='top' if i % 2 else 'line')
            for k in range(int(w * 1.6)):
                p.oval('dark', cx - w * s + (k + .5) * 2 * w * s / int(w * 1.6), y + h * s * .5, .25 * s, .25 * s)
            y += h * s
        # the corn-cob tower: tiers, swelling then narrowing to the trident
        tiers = 9
        for i in range(tiers):
            u = i / tiers
            w = (5.6 - 2.6 * u - 1.6 * u * u) * s; h = (3.4 - 1.2 * u) * s
            p.path('front' if i % 2 == 0 else 'line', [('M', cx - w, y), ('L', cx + w, y), ('Q', cx + w * 1.04, y + h * .6, cx + w * .9, y + h), ('L', cx - w * .9, y + h), ('Q', cx - w * 1.04, y + h * .6, cx - w, y), ('Z',)])
            p.path('side', [('M', cx + w * .5, y), ('L', cx + w, y), ('Q', cx + w * 1.04, y + h * .6, cx + w * .9, y + h), ('L', cx + w * .45, y + h), ('Z',)])
            for k in range(int(w * 1.4 / s) + 1):
                x = cx - w * .85 + k * 1.7 * w / max(1, int(w * 1.4 / s))
                p.oval('dark', x, y + h * .5, .3 * s, .4 * s)
            y += h
        p.poly('line', cx - .9 * s, y, cx + .9 * s, y, cx + .2 * s, y + 4 * s, cx - .2 * s, y + 4 * s)
        p.line('line', .2 * s, cx, y + 4 * s, cx, y + 9 * s)
        for sgn in (-1, 1): p.line('line', .14 * s, cx, y + 6 * s, cx + sgn * 1.2 * s, y + 7.4 * s)
        return y
    for x in (-25, 25):
        prang(x, 4.6, .42)
    top = prang(0, 4.6, 1.0)
    # the steep stairs up the middle
    for k in range(14):
        y = 4.6 + k * .9; p.line('line', .2, -1.4, y, 1.4, y)
    p.poly('dark', -1.6, 4.6, 1.6, 4.6, 1.2, 17, -1.2, 17)
    for k in range(14):
        y = 4.8 + k * .88; p.line('top', .18, -1.4 + k * .02, y, 1.4 - k * .02, y)
    # the little pavilions (mondop) at the cardinal points
    for x in (-13, 13):
        p.block(x - 2.4, 4.6, x + 2.4, 9, 2, front='top'); p.poly('dark', x - .8, 4.6, x + .8, 4.6, x + .8, 7.6, x - .8, 7.6)
        p.path('front', [('M', x - 3, 9), ('L', x + 3, 9), ('L', x + 1.6, 11), ('L', x + .4, 15), ('L', x - .4, 15), ('L', x - 1.6, 11), ('Z',)])


@landmark('eiffel', '巴黎艾菲爾鐵塔', 50)
def eiffel(p):
    """The Eiffel Tower: four lattice legs curving up from the great arches at the foot, the first and
    second platforms, the single shaft that rises to the top platform and the antenna."""
    def half(y):
        if y < 22: return 9.6 + 14.4 * ((22 - y) / 22) ** 1.3
        if y < 44: return 4.4 + 5.2 * ((44 - y) / 22) ** 1.2
        if y < 88: return 1.1 + 3.3 * ((88 - y) / 44) ** 1.6
        return 1.1
    def leg(y):
        return max(.5, half(y) * (.26 if y < 44 else .55))
    _lattice(p, half, 0, 88, leg, [0, 6, 12, 18, 22, 28, 34, 40, 44, 52, 60, 68, 76, 82, 88], lambda y: 'front', 1.0)
    # the great arch between the legs
    p.path('front', [('M', -17, 0), ('Q', -14, 15, 0, 16.4), ('Q', 14, 15, 17, 0), ('L', 15.6, 0), ('Q', 13, 13.8, 0, 15.2), ('Q', -13, 13.8, -15.6, 0), ('Z',)])
    for k in range(9):
        x = -12 + k * 3; y = 16 - .04 * x * x
        p.line('line', .12, x, y - .6, x, y + .4)
    # first platform with its arches, second platform
    p.block(-13.6, 21, 13.6, 25, 5, front='line')
    for k in range(12):
        x = -13 + k * 2.2; p.path('dark', [('M', x, 21.4), ('Q', x + 1, 23.6, x + 2, 21.4), ('Z',)])
        p.poly('window', x + .4, 23.6, x + 1.6, 23.6, x + 1.6, 24.6, x + .4, 24.6)
    p.balustrade(-13.6, 13.6, 25, 1, 12, 'front')
    p.block(-6.4, 43, 6.4, 46, 3, front='line'); p.poly('window', -5.8, 43.6, 5.8, 43.6, 5.8, 45.2, -5.8, 45.2)
    p.balustrade(-6.4, 6.4, 46, .8, 6, 'front')
    # top platform, lantern and antenna
    p.block(-2.4, 87, 2.4, 90, 2, front='line'); p.poly('window', -2, 87.6, 2, 87.6, 2, 89.4, -2, 89.4)
    p.poly('front', -1.4, 90, 1.4, 90, 1, 93, -1, 93)
    p.path('front', [('M', -1.2, 93), ('Q', 0, 95.6, 1.2, 93), ('Z',)])
    p.line('line', .3, 0, 95, 0, 103); p.oval('glow', 0, 103, .4, .4)


@landmark('big_ben', '倫敦大笨鐘', 40)
def big_ben(p):
    """The Elizabeth Tower, home of Big Ben: the tall Gothic tower of stone panels and pinnacles, the
    great clock faces near the top, the belfry above them and the tall spire, with Parliament at its foot."""
    p.block(-20, 0, 20, 14, 6, front='front')
    for k in range(16):
        x = -19 + k * 2.4; p.poly('dark', x, 2, x + 1, 2, x + 1, 11, x, 11); p.poly('line', x + .1, 11.4, x + .9, 11.4, x + .5, 13)
        if k % 4 == 1: p.poly('window', x + .15, 2.4, x + .85, 2.4, x + .85, 6, x + .15, 6)
    for x in (-20, -10, 10, 20):
        p.poly('front', x - .7, 14, x + .7, 14, x, 17)
    cx = 0; w = 5
    p.block(cx - w, 0, cx + w, 60, 4)
    for k in range(4):
        x = cx - w + .6 + k * 2.3
        p.poly('line', x, 2, x + .3, 2, x + .3, 58, x, 58)
    for j in range(14):
        y = 4 + j * 3.9
        p.line('line', .12, cx - w, y, cx + w, y)
        for k in range(3):
            x = cx - w + 1.1 + k * 2.6; p.poly('dark', x, y + .6, x + 1.4, y + .6, x + 1.4, y + 3, x, y + 3)
    # the clock stage, slightly wider
    p.block(cx - w - .8, 60, cx + w + .8, 72, 4)
    p.oval('line', cx, 66, 4.6, 4.6); p.oval('top', cx, 66, 3.9, 3.9)
    for k in range(12):
        a = 2 * pi * k / 12; p.line('dark', .14, cx + cos(a) * 3.3, 66 + sin(a) * 3.3, cx + cos(a) * 3.8, 66 + sin(a) * 3.8)
    p.line('dark', .3, cx, 66, cx + 1.6, 67.8); p.line('dark', .22, cx, 66, cx - .4, 69.2)
    p.oval('glow', cx, 66, 3.4, 3.4)
    for sgn in (-1, 1):
        p.poly('line', cx + sgn * (w + .8), 72, cx + sgn * (w - .4), 72, cx + sgn * (w + .2), 75)
    # belfry with arched openings and pinnacles
    p.block(cx - w, 72, cx + w, 79, 4, front='line')
    for k in range(3):
        x = cx - w + 1.1 + k * 2.9
        p.path('dark', [('M', x, 73), ('L', x, 76.4), ('Q', x + .9, 77.8, x + 1.8, 76.4), ('L', x + 1.8, 73), ('Z',)])
    for x in (cx - w, cx + w):
        p.poly('front', x - .6, 79, x + .6, 79, x, 83)
    # the spire
    p.frustum(cx - w + .2, cx + w - .2, 79, cx - 2.4, cx + 2.4, 88, 3, front='front')
    for k in range(4):
        x = cx - 3 + k * 2; p.poly('dark', x, 81, x + .8, 81, x + .8, 85, x, 85)
    p.frustum(cx - 2.4, cx + 2.4, 88, cx - .3, cx + .3, 97, 2, front='front')
    p.line('line', .2, cx, 97, cx, 101); p.oval('line', cx, 99, .4, .4)


@landmark('tower_bridge', '倫敦塔橋', 96)
def tower_bridge(p):
    """Tower Bridge over the Thames: two Gothic stone towers with corner turrets and pointed roofs, the
    high walkways between them, the raised bascules and the blue suspension chains to either bank."""
    p.poly('water', -48, 0, 48, 0, 48, -8, -48, -8)
    def tower(cx):
        p.block(cx - 6, -1, cx + 6, 4, 6, front='top')
        p.block(cx - 5, 4, cx + 5, 40, 5)
        for x in (cx - 5, cx + 3.4):
            p.block(x, 4, x + 1.6, 44, 1.4, front='line')
            p.poly('line', x - .2, 44, x + 1.8, 44, x + .8, 50)
        p.path('dark', [('M', cx - 3, 6), ('L', cx - 3, 13), ('Q', cx, 16.6, cx + 3, 13), ('L', cx + 3, 6), ('Z',)])
        for y in (20, 28):
            for x in (cx - 2.4, cx + .6):
                p.path('dark', [('M', x, y), ('L', x, y + 4), ('Q', x + .9, y + 5.4, x + 1.8, y + 4), ('L', x + 1.8, y), ('Z',)])
                p.poly('window', x + .3, y + .3, x + 1.5, y + .3, x + 1.5, y + 3.6, x + .3, y + 3.6)
        p.poly('line', cx - 5.4, 36, cx + 5.4, 36, cx + 5.4, 37, cx - 5.4, 37)
        p.frustum(cx - 5, cx + 5, 40, cx - 1, cx + 1, 50, 4, front='front')
        for k in range(3):
            x = cx - 3 + k * 2.4; p.poly('line', x, 41, x + .6, 41, x + .4, 44, x + .2, 44)
        p.line('line', .25, cx, 50, cx, 55); p.oval('line', cx, 53, .4, .4)
    for cx in (-16, 16):
        tower(cx)
    # high walkways
    for y in (32, 36.4):
        p.block(-11, y, 11, y + 3, 3, front='line')
        for k in range(10): p.line('dark', .12, -10 + k * 2.2, y + .4, -9 + k * 2.2, y + 2.6); p.line('dark', .12, -9 + k * 2.2, y + .4, -10 + k * 2.2, y + 2.6)
    # the bascules, lowered
    p.poly('front', -11, 5, 11, 5, 11, 7, -11, 7)
    p.poly('line', -11, 7, 11, 7, 11, 7.5, -11, 7.5)
    # the suspension spans to the banks: the chains dip and rise to the shore towers
    for sgn in (-1, 1):
        x0 = sgn * 22; x1 = sgn * 46
        p.poly('front', x0, 5, x1, 5, x1, 7, x0, 7)
        pts = [(x0 + (x1 - x0) * k / 20, 0) for k in range(21)]
        chain = [(x, 7 + 26 * ((x - (x0 + x1) / 2) / ((x1 - x0) / 2)) ** 2 * .5 + 2 if False else 0) for x, _ in pts]
        cpts = []
        for k in range(21):
            u = k / 20; x = x0 + (x1 - x0) * u
            y = 34 - 30 * sin(u * pi * .5) ** .8 if True else 0
            y = 34 * (1 - u) ** 1.6 + 9 * u
            cpts.append((x, y))
        p.line('glass', .7, *[v for q in cpts for v in q])
        for x, y in cpts[1:-1:2]:
            p.line('line', .14, x, y, x, 7)
        p.block(x1 - sgn * 2.2 - (2 if sgn > 0 else 0) + (0 if sgn > 0 else 0), 0, x1 - sgn * 2.2 + (2 if sgn < 0 else 0) + (0), 12, 2, front='top') if False else None
        bx = x1 - sgn * 3
        p.block(bx - 1.6, -1, bx + 1.6, 12, 2, front='top'); p.poly('line', bx - 2, 12, bx + 2, 12, bx, 15)
    for k in range(9): p.line('line', .25, -44 + k * 10, -2 - (k % 3) * 1.6, -38 + k * 10, -2 - (k % 3) * 1.6)


@landmark('liberty', '紐約自由女神', 36)
def liberty(p):
    """The Statue of Liberty: the copper-green figure in flowing robes on the tall granite pedestal above
    the star-shaped fort, the torch raised high, the tablet held to her side and the crown of rays."""
    # star fort and pedestal
    p.block(-17, 0, 17, 4, 8, front='top')
    p.frustum(-9, 9, 4, -7.6, 7.6, 22, 6, front='front')
    for y in (8, 14, 20):
        p.poly('line', -8.6 + (y - 4) * .08, y, 8.6 - (y - 4) * .08, y, 8.6 - (y - 4) * .08, y + .6, -8.6 + (y - 4) * .08, y + .6)
    for x in (-5.6, 3.2):
        p.path('dark', [('M', x, 10), ('L', x, 13), ('Q', x + 1.2, 14.4, x + 2.4, 13), ('L', x + 2.4, 10), ('Z',)])
    p.block(-7.6, 22, 7.6, 24, 4, front='line')
    for k in range(8): p.poly('dark', -7 + k * 1.8, 22.4, -6.2 + k * 1.8, 22.4, -6.2 + k * 1.8, 23.6, -7 + k * 1.8, 23.6)
    # the figure in robes
    p.path('glass', [('M', -5, 24), ('Q', -6, 34, -4.6, 44), ('Q', -4, 52, -2.6, 56), ('L', 2.6, 56), ('Q', 4.4, 50, 4.6, 42), ('Q', 5.6, 32, 5, 24), ('Z',)])
    p.path('side', [('M', 1.6, 24), ('Q', 3.0, 36, 2.6, 56), ('Q', 4.4, 50, 4.6, 42), ('Q', 5.6, 32, 5, 24), ('Z',)])
    for k in range(5):
        x = -3.6 + k * 1.6; p.line('dark', .16, x, 24.6, x + .5 + k * .1, 38 + k * 2)
    p.line('dark', .16, -4.4, 44, 3.6, 46); p.line('dark', .14, -4, 48, 3, 49.6)
    # tablet on the left arm
    p.poly('line', -6.6, 42, -3.6, 42.6, -3.2, 50, -6.2, 49.4); p.poly('dark', -6.4, 42.2, -5.8, 42.3, -5.4, 49.6, -6, 49.5)
    p.path('glass', [('M', -4.6, 50), ('Q', -6.6, 47, -5.4, 44), ('L', -4.2, 44.4), ('Q', -5, 47, -3.4, 49.4), ('Z',)])
    # raised right arm and torch
    p.path('glass', [('M', 2.2, 54.6), ('Q', 4.6, 62, 5.4, 70), ('L', 6.8, 70), ('Q', 6.6, 61, 3.4, 52.6), ('Z',)])
    p.path('side', [('M', 3.4, 52.6), ('Q', 6.6, 61, 6.8, 70), ('L', 6.0, 70), ('Q', 5.6, 61, 3.0, 54), ('Z',)])
    p.poly('line', 5.0, 70, 7.2, 70, 7.6, 72, 4.6, 72)
    p.path('line', [('M', 4.6, 72), ('Q', 5.0, 74.6, 6.1, 76.4), ('Q', 7.2, 74.6, 7.6, 72), ('Z',)])
    p.oval('glow', 6.1, 74, .9, 1.4)
    # head and crown of seven rays
    p.oval('glass', 0, 58.4, 2.4, 2.8)
    p.path('side', [('M', .8, 55.8), ('Q', 2.6, 56.6, 2.4, 58.4), ('Q', 2.4, 60.4, .8, 61.1), ('Q', 1.6, 58.4, .8, 55.8), ('Z',)])
    p.poly('glass', -2.6, 60.4, 2.6, 60.4, 2.4, 61.6, -2.4, 61.6)
    for k in range(7):
        a = pi * (.12 + k * .126)
        p.poly('glass', cos(a) * 2.2 - .25, 61 + sin(a) * 1.0, cos(a) * 2.2 + .25, 61 + sin(a) * 1.0, cos(a) * 5.4, 61 + sin(a) * 4.0)
    for k in range(5): p.oval('window', -1.6 + k * .8, 61.0, .22, .22)


@landmark('empire_state', '紐約帝國大廈', 34)
def empire_state(p):
    """The Empire State Building: the Art Deco limestone tower rising in setbacks, its vertical bands of
    windows, the stepped crown lit at night, the mooring mast and the antenna."""
    def tier(w, y0, y1, d=5):
        p.block(-w, y0, w, y1, d)
        n = int(w * 1.4)
        for k in range(n):
            x = -w + (k + .5) * 2 * w / n
            p.line('line' if k % 2 else 'dark', .22, x, y0 + .4, x, y1 - .4)
        for j in range(int((y1 - y0) / 2.2)):
            y = y0 + 1 + j * 2.2
            if (j * 3 + int(w)) % 4 == 0:
                for k in range(0, n, 3):
                    x = -w + (k + .5) * 2 * w / n; p.poly('window', x - .25, y, x + .25, y, x + .25, y + 1, x - .25, y + 1)
    tier(16, 0, 8, 8)
    tier(13, 8, 12, 7)
    tier(10, 12, 58, 6)
    p.poly('front', -12, 58, -10, 58, -10, 60, -12, 60)
    tier(8.6, 58, 62, 5)
    tier(7, 62, 66, 5)
    tier(5.6, 66, 70, 4)
    # stepped crown with its lit fins
    for k, (w, h) in enumerate(((4.8, 2.2), (4.0, 2.2), (3.2, 2.2), (2.4, 2.0))):
        y = 70 + k * 2.2
        p.block(-w, y, w, y + h, 3, front='top')
        for j in range(5): p.poly('glow', -w + .3 + j * (2 * w - .6) / 4.6, y + .3, -w + .6 + j * (2 * w - .6) / 4.6, y + .3, -w + .6 + j * (2 * w - .6) / 4.6, y + h - .3, -w + .3 + j * (2 * w - .6) / 4.6, y + h - .3)
    # the mast
    p.cylinder(0, 78.8, 84, 1.8, front='top')
    for k in range(5): p.line('line', .1, -1.6 + k * .8, 79, -1.6 + k * .8, 83.6)
    p.frustum(-1.6, 1.6, 84, -.9, .9, 88, 2, front='line')
    p.poly('front', -.5, 88, .5, 88, .2, 98, -.2, 98)
    p.oval('glow', 0, 98, .4, .4)


@landmark('golden_gate', '舊金山金門大橋', 110)
def golden_gate(p):
    """The Golden Gate Bridge: the two International Orange towers with their stepped, braced portals,
    the main cables sweeping down between them and up to the shores, the deck and the hills of Marin."""
    _hills(p, -55, 55, [(-46, 14), (-30, 22), (30, 26), (48, 18)])
    p.poly('water', -55, 0, 55, 0, 55, -8, -55, -8)
    deck = 12
    p.poly('front', -55, deck - 1.4, 55, deck - 1.4, 55, deck, -55, deck)
    p.poly('line', -55, deck, 55, deck, 55, deck + .4, -55, deck + .4)
    for k in range(56): p.line('dark', .1, -55 + k * 2, deck - 1.4, -54 + k * 2, deck)
    def gtower(cx):
        H = 62
        for sgn in (-1, 1):
            x = cx + sgn * 2.8
            p.poly('front' if sgn < 0 else 'side', x - .9, -1, x + .9, -1, x + .7, H, x - .7, H)
            for j in range(4):
                y = 18 + j * 11
                p.poly('dark', x - .5, y, x + .5, y, x + .5, y + 6, x - .5, y + 6)
        for j, y in enumerate((deck + 2, 30, 41, 52, 60)):
            h = 2.2 if j else 3
            p.poly('front', cx - 3.5, y, cx + 3.5, y, cx + 3.5, y + h, cx - 3.5, y + h)
            p.path('dark', [('M', cx - 2, y), ('Q', cx, y + h * .8, cx + 2, y), ('Z',)]) if j else None
        p.poly('front', cx - 4, -1, cx + 4, -1, cx + 4, 2, cx - 4, 2)
        p.oval('glow', cx - 2.8, H + .6, .4, .4); p.oval('glow', cx + 2.8, H + .6, .4, .4)
    T = 26
    gtower(-T); gtower(T)
    # the main cables: a sag between the towers, side spans down to the anchorages
    mid = [(-T + 2 * T * k / 24, 0) for k in range(25)]
    cpts = [(x, deck + 2 + (62 - deck - 2) * (x / T) ** 2) for x, _ in mid]
    p.line('front', .55, *[v for q in cpts for v in q])
    for x, y in cpts[1:-1]:
        p.line('line', .09, x, y, x, deck + .4)
    for sgn in (-1, 1):
        side = [(sgn * (T + 26 * k / 10), 62 - 50 * (k / 10) ** 1.3) for k in range(11)]
        p.line('front', .55, *[v for q in side for v in q])
        for x, y in side[1:-1]: p.line('line', .09, x, y, x, deck + .4)
        p.block(sgn * 52 - 2, 0, sgn * 52 + 2, deck + 1, 2, front='top')
    for k in range(10): p.line('line', .25, -50 + k * 11, -2 - (k % 3) * 1.6, -44 + k * 11, -2 - (k % 3) * 1.6)


@landmark('sydney_opera', '雪梨歌劇院', 90)
def sydney_opera(p):
    """Sydney Opera House: the white tiled shells rising in pairs like sails over the granite podium on
    Bennelong Point, the glass walls under their mouths, and the harbour around them."""
    p.poly('water', -45, 0, 45, 0, 45, -8, -45, -8)
    p.block(-42, 0, 40, 7, 10, front='front')
    for k in range(30):
        x = -40 + k * 2.7; p.line('dark', .12, x, 1, x, 6)
    for k in range(10): p.poly('line', -36 + k * .6, 7 + k * .0, -26 + k * .6, 7, -26 + k * .6, 7, -36 + k * .6, 7)
    def shell(x0, x1, h, lean, role='top'):
        # a shell: one long curved edge rising to the tip, a straighter back edge
        tip = (x0 + (x1 - x0) * lean, 7 + h)
        p.path(role, [('M', x0, 7), ('Q', x0 + (tip[0] - x0) * .15, 7 + h * .9, tip[0], tip[1]), ('Q', x1 - (x1 - tip[0]) * .2, 7 + h * .45, x1, 7), ('Z',)])
        p.path('line', [('M', x0, 7), ('Q', x0 + (tip[0] - x0) * .15, 7 + h * .9, tip[0], tip[1]), ('Q', x0 + (tip[0] - x0) * .3, 7 + h * .7, x0 + 1.2, 7), ('Z',)])
        for k in range(1, 6):
            u = k / 6
            p.line('side', .1, x0 + (tip[0] - x0) * u * .9, 7 + h * u * .92, x0 + (x1 - x0) * (.2 + u * .5), 7)
        return tip
    # the glass walls under the mouths of the front shells
    for x0, x1, h in ((-34, -18, 13), (2, 16, 11)):
        p.path('glass', [('M', x0 - 1, 7), ('Q', x0 + 1, 7 + h * .7, x0 + 3, 7 + h * .95), ('L', x0 + 4, 7), ('Z',)])
        for k in range(4): p.line('dark', .1, x0 - .4 + k * 1.1, 7, x0 + .2 + k * 1.1, 7 + h * (.3 + k * .18))
    shell(-28, -6, 28, .12, 'front')
    shell(-34, -16, 22, .08)
    shell(-22, -4, 16, .1, 'line')
    shell(8, 26, 23, .12, 'front')
    shell(2, 18, 18, .08)
    shell(14, 28, 13, .1, 'line')
    shell(30, 38, 10, .15)
    for k in range(9): p.line('line', .25, -44 + k * 10, -2 - (k % 3) * 1.6, -38 + k * 10, -2 - (k % 3) * 1.6)


@landmark('burj_khalifa', '杜拜哈里發塔', 30)
def burj_khalifa(p):
    """The Burj Khalifa: the world's tallest tower, its three wings stepping back in a spiral as it
    rises, silver glass and steel fins, ending in the slender spire."""
    steps = [(14, 0, 10), (12.6, 10, 20), (11, 20, 29), (9.4, 29, 38), (8, 38, 46), (6.6, 46, 53), (5.4, 53, 60), (4.2, 60, 66), (3.2, 66, 72), (2.4, 72, 77)]
    for i, (w, y0, y1) in enumerate(steps):
        # centre core, left wing (lit) and right wing (shade), each stepping at its own height
        l = -w if i % 3 != 1 else -w * .88
        r = w if i % 3 != 2 else w * .86
        p.poly('glass', l, y0, -w * .3, y0, -w * .3, y1, l, y1)
        p.poly('side', w * .3, y0, r, y0, r, y1, w * .3, y1)
        p.poly('top', -w * .3, y0, w * .3, y0, w * .3, y1, -w * .3, y1)
        for x in (l + .4, -w * .3, w * .3, r - .4):
            p.line('line', .14, x, y0, x, y1)
        p.line('line', .14, -w * .15, y0, -w * .15, y1); p.line('line', .14, w * .15, y0, w * .15, y1)
        for j in range(int((y1 - y0) / 1.8)):
            y = y0 + .9 + j * 1.8; p.line('dark', .07, l, y, r, y)
            if (i + j) % 4 == 0: p.poly('window', l + .4, y + .2, -w * .35, y + .2, -w * .35, y + .9, l + .4, y + .9)
        p.poly('line', l, y1 - .3, r, y1 - .3, r, y1, l, y1)
    p.poly('top', -1.8, 77, 1.8, 77, 1.2, 86, -1.2, 86)
    p.poly('line', -1.2, 86, 1.2, 86, .3, 104, -.3, 104)
    for k in range(6): p.line('dark', .08, -1.4 + k * .05, 78 + k * 1.5, 1.4 - k * .05, 78 + k * 1.5)
    p.oval('glow', 0, 104, .4, .4)
    p.block(-15, 0, 15, 1.2, 4, front='top')


@landmark('colosseum', '羅馬競技場', 90)
def colosseum(p):
    """The Colosseum in Rome: the great oval of travertine, three storeys of arches framed by half-columns
    and the solid attic above, its outer ring broken away on one side to show the tiers inside."""
    # the inner tiers, visible where the outer ring has fallen
    p.path('side', [('M', 10, 8), ('Q', 26, 30, 42, 26), ('L', 42, 6), ('Z',)])
    for k in range(6):
        y = 9 + k * 2.6; p.line('dark', .25, 12 + k * 2.4, y + 1, 42, y - 1)
    for j in range(3):
        for k in range(7):
            x = 16 + k * 3.8; y = 12 + j * 5
            if y < 6 + (x - 10) * .9:
                p.path('dark', [('M', x, y), ('L', x, y + 2.4), ('Q', x + .9, y + 3.4, x + 1.8, y + 2.4), ('L', x + 1.8, y), ('Z',)])
    # the outer wall: curved, so arches narrow toward the edges
    l, r = -44, 30
    top_y = lambda x: 40 if x < 4 else 40 - (x - 4) * 1.2 if x < 24 else 16
    p.path('front', [('M', l, 0), ('L', r + 12, 0), ('L', r + 12, 6), ('L', 24, 16), ('L', 4, 40), ('Q', l + 4, 40.6, l, 38), ('Z',)])
    p.poly('top', l, 38, 4, 40, 6, 41.4, l + 2, 39.8)
    levels = [(0, 9.4), (10.6, 19.6), (20.8, 29.8)]
    for li, (y0, y1) in enumerate(levels):
        xe = r + 12
        while xe > l and top_y(xe) < y1 + 1.2: xe -= .5
        p.poly('line', l, y1, xe, y1, xe, y1 + 1.2, l, y1 + 1.2)
        n = 15
        for k in range(n):
            u = (k + .5) / n
            x = l + (r - l) * (1 - cos(u * pi)) / 2
            w = 2.4 * sin(u * pi) ** .5 + .6
            if y1 > top_y(x + w): continue
            p.path('dark', [('M', x - w / 2, y0 + 1), ('L', x - w / 2, y1 - 3), ('Q', x, y1 - 1, x + w / 2, y1 - 3), ('L', x + w / 2, y0 + 1), ('Z',)])
            if (k + li) % 4 == 1: p.path('window', [('M', x - w / 2 + .3, y0 + 1.2), ('L', x - w / 2 + .3, y1 - 3.2), ('Q', x, y1 - 1.6, x + w / 2 - .3, y1 - 3.2), ('L', x + w / 2 - .3, y0 + 1.2), ('Z',)])
            xc = x + w / 2 + (r - l) / n * sin(u * pi) * .18
            if top_y(xc) < y1: continue
            p.poly('top', xc - .3, y0, xc + .3, y0, xc + .3, y1, xc - .3, y1)
    # the attic storey with its small windows
    p.poly('line', l, 31, 4, 31, 4, 32, l, 32)
    for k in range(10):
        x = l + 2 + k * 4.6; p.poly('dark', x, 34, x + 1.2, 34, x + 1.2, 36, x, 36)
        p.poly('top', x + 2.4, 31, x + 2.9, 31, x + 2.9, 39.6, x + 2.4, 39.6)
    p.poly('front', 4, 0, 9, 0, 9, 34, 4, 40)
    for k in range(9): p.line('dark', .15, 4.6, 2 + k * 4, 8.6, 1 + k * 4)


def drawing(id_):
    pen = Pen(); LANDMARKS[id_][2](pen); return pen.p


# ---------------------------------------------------------------- export for the app
import struct

OPS = {'M': 0, 'L': 1, 'Q': 2, 'C': 3, 'Z': 4, 'O': 5}
MAGIC = b'BXL1'


def _ccw(pts):
    area = sum(x0 * y1 - x1 * y0 for (x0, y0), (x1, y1) in zip(pts, pts[1:] + pts[:1]))
    return pts if area >= 0 else pts[::-1]


def runs(id_):
    """The drawing as runs the app paints in order: (role, stroke width or 0 for a fill, commands).
    Neighbouring polygons of one role share a run (all turned the same way, so they add up instead of
    cutting holes in each other); lines of one role and width share a run."""
    out = []
    for pr in drawing(id_):
        kind, role = pr[0], pr[1]
        if kind == 'poly':
            pts = _ccw(list(pr[2]))
            cmds = [('M',) + pts[0]] + [('L',) + q for q in pts[1:]] + [('Z',)]
            if out and out[-1][0] == role and out[-1][1] == 0 and out[-1][3]:
                out[-1][2].extend(cmds)
            else:
                out.append([role, 0.0, cmds, True])
        elif kind == 'line':
            pts = pr[2]; w = round(pr[3], 3)
            cmds = [('M',) + pts[0]] + [('L',) + q for q in pts[1:]]
            if out and out[-1][0] == role and out[-1][1] == w:
                out[-1][2].extend(cmds)
            else:
                out.append([role, w, cmds, False])
        elif kind == 'oval':
            out.append([role, 0.0, [('O', pr[2], pr[3], pr[4], pr[5])], False])
        else:
            out.append([role, 0.0, list(pr[2]), False])
    return [(r, w, c) for r, w, c, _ in out]


def _q(v):
    return max(-32768, min(32767, int(round(v * 100))))


def export_bytes(ids=None):
    ids = list(LANDMARKS) if ids is None else ids
    b = bytearray(MAGIC)
    b += struct.pack('>H', len(ids))
    for id_ in ids:
        name, width, _ = LANDMARKS[id_]
        idb, nb = id_.encode(), name.encode()
        b += struct.pack('>B', len(idb)) + idb + struct.pack('>H', len(nb)) + nb + struct.pack('>f', width)
        rs = runs(id_)
        b += struct.pack('>I', len(rs))
        for role, w, cmds in rs:
            b += struct.pack('>BfI', ROLES.index(role), w, len(cmds))
            for c in cmds:
                b += struct.pack('>B', OPS[c[0]])
                b += b''.join(struct.pack('>h', _q(v)) for v in c[1:])
    return bytes(b)

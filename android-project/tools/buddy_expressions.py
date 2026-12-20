"""The Q buddy's moving faces (r138 started them, r139 made the set much larger).

One source for both places the buddy shows a face:
- the widgets get each face as 24 vector frames (tools/generate_buddy_vectors.py writes them), and
- the app gets each face sampled 48 times per loop (app/src/main/assets/buddy/faces.bin); it blends
  between samples at every display frame, so it moves at the screen's top refresh rate.

Every face is a loop of LOOP_MS, built only from shapes that come back to where they started (a face
never jumps at the loop). A face is drawn for one of two eye layouts: the wide one (sun, clouds,
rain and every other body) and the narrow one of the moon. Coordinates are the 100-unit body box;
a face stays inside the expression box around the eyes (BOX), which is what the widgets show.
"""
from math import sin, cos, pi

LOOP_MS = 1920
WIDGET_FRAMES = 24
APP_KEYS = 48

INK = 0xFF283E5C; SHINE = 0xFFF8FCFF; PINK = 0xFFFF7A93; TEAR = 0xFF7EC8FF; HEART = 0xFFFF4D6D
BLUSH = 0x99FF8FA3; GOLD = 0xFFFF9F1C; ZZZ = 0xFF7B7BE8; NOTE = 0xFF3A8FB7; MIST = 0xCC9FB4C8
SNOT = 0xCCBFE9FF; SNOW = 0xFFE9F6FF; SNOW_EDGE = 0xFF8FC3E6; STEAM = 0xAAFF9A7A; CLOUD = 0xFFE7EFF7
CLOUD_EDGE = 0xFF9FB4C8; SPIRAL = 0xFF5B6FA0; LEAF = 0xFF6CC28B; FOOD = 0xFFFFE3B0; FOOD_EDGE = 0xFFD39A4A


class Layout:
    """Eye height and the two eye centres (same as the blinking eyes of the widgets)."""
    def __init__(self, y, l, r):
        self.y, self.l, self.r, self.m = y, l, r, (l + r) / 2


WIDE = Layout(44, 40, 62)    # sun; clouds and the other bodies are the same face 8 units lower
MOON = Layout(46, 37, 52)
LAYOUTS = (('wide', WIDE), ('moon', MOON))


def box(lay):
    """The expression box: (left, top, width, height) in body units."""
    return (16, lay.y - 20, 68, 40)


def alpha(color, a):
    a = max(0.0, min(1.0, a))
    return (int(round(((color >> 24) & 255) * a)) << 24) | (color & 0xFFFFFF)


def bump(t, a, b):
    """0 outside [a, b], a smooth hill inside."""
    if t <= a or t >= b:
        return 0.0
    return sin(pi * (t - a) / (b - a)) ** 2


def ramp(t, a, b):
    return max(0.0, min(1.0, (t - a) / (b - a)))


def blink(t, c, w=.06):
    return min(1.0, abs(t - c) / w)


class Pen:
    """Collects one frame's shapes: filled ovals, outlined ovals, filled paths and lines."""
    def __init__(self, lay):
        self.L = lay; self.p = []

    # -- primitives
    def oval(self, x, y, rx, ry, color, a=1.0):
        self.p.append(('o', x, y, rx, ry, alpha(color, a)))

    def ring(self, x, y, rx, ry, color, w=1.2, a=1.0):
        self.p.append(('os', x, y, rx, ry, alpha(color, a), w))

    def fill(self, cmds, color, a=1.0):
        self.p.append(('f', cmds, alpha(color, a)))

    def line(self, cmds, w=1.5, color=INK, a=1.0):
        self.p.append(('s', cmds, alpha(color, a), w))

    # -- parts
    def eye(self, x, o=1.0, gx=0.0, gy=0.0, s=1.0):
        """An open eye that can blink: closed below .23 (a line), otherwise an oval with a shine."""
        y = self.L.y
        if o < .23:
            self.line([('M', x - 2.2 * s + gx, y + gy), ('L', x + 2.2 * s + gx, y + gy)], 2.3)
        else:
            self.oval(x + gx, y + gy, 2.6 * s, 3.8 * o * s, INK)
            self.oval(x - .5 * s + gx, y - 1.6 * o * s + gy, .85 * o * s, .85 * o * s, SHINE)

    def soft_eye(self, x, o=1.0, gx=0.0, gy=0.0, s=1.0):
        """An eye that never changes shape kind, so the app can blend every step of a blink."""
        y = self.L.y; o = max(.08, o)
        self.oval(x + gx, y + gy, 2.6 * s, 3.8 * o * s, INK)
        self.oval(x - .5 * s + gx, y - 1.6 * o * s + gy, .85 * s, .85 * s, SHINE, ramp(o, .25, .5))

    def big_eye(self, x, gx=0.0, gy=0.0, shine=1.0, s=1.0):
        y = self.L.y
        self.oval(x + gx * .3, y, 3.4 * s, 4.4 * s, INK)
        self.oval(x - 1 * s + gx, y - 1.6 * s + gy, 1.3 * s * shine, 1.3 * s * shine, SHINE)
        self.oval(x + 1.2 * s + gx, y + 1.5 * s + gy, .6 * s, .6 * s, SHINE)

    def arc_eye(self, x, b=0.0, w=2.2, down=False, s=1.0):
        """^ (laughing) or, with down, ∪ (contented closed eyes)."""
        y = self.L.y + b
        if down:
            self.line([('M', x - 3 * s, y - 1), ('Q', x, y + 3 * s, x + 3 * s, y - 1)], w)
        else:
            self.line([('M', x - 3 * s, y + 1), ('Q', x, y - 3.5 * s, x + 3 * s, y + 1)], w)

    def squeeze(self, x, right, j=0.0):
        """> or < eyes squeezed shut."""
        y = self.L.y; d = -1 if right else 1
        self.line([('M', x - 2.6 * d + j, y - 2.6), ('L', x + 2 * d + j, y), ('L', x - 2.6 * d + j, y + 2.6)], 2.0)

    def lid(self, x, o, gx=0.0):
        """A heavy upper lid over an eye (sleepy, unimpressed)."""
        y = self.L.y
        self.oval(x + gx, y + 1, 2.6, 3.8 * o, INK)
        self.line([('M', x - 3.1 + gx, y + 1 - 3.8 * o), ('L', x + 3.1 + gx, y + 1 - 3.8 * o)], 1.6)

    def heart(self, x, y, h, color=HEART, a=1.0):
        self.fill([('M', x, y + .9 * h), ('C', x - 1.3 * h, y + .1 * h, x - 1.1 * h, y - .9 * h, x, y - .35 * h),
                   ('C', x + 1.1 * h, y - .9 * h, x + 1.3 * h, y + .1 * h, x, y + .9 * h), ('Z',)], color, a)

    def star(self, x, y, R, rot, color=INK, a=1.0):
        cmds = []
        for i in range(10):
            ang = rot - pi / 2 + i * pi / 5; rr = R if i % 2 == 0 else R * .45
            cmds.append(('M' if i == 0 else 'L', x + rr * cos(ang), y + rr * sin(ang)))
        self.fill(cmds + [('Z',)], color, a)

    def sparkle(self, x, y, s, color=GOLD, a=1.0):
        self.fill([('M', x, y - s), ('Q', x, y, x + s, y), ('Q', x, y, x, y + s), ('Q', x, y, x - s, y),
                   ('Q', x, y, x, y - s), ('Z',)], color, a)

    def drop(self, x, y, s, color=TEAR, a=1.0):
        self.fill([('M', x, y - 1.8 * s), ('C', x + 1.2 * s, y - .2 * s, x + 1.1 * s, y + 1.1 * s, x, y + 1.1 * s),
                   ('C', x - 1.1 * s, y + 1.1 * s, x - 1.2 * s, y - .2 * s, x, y - 1.8 * s), ('Z',)], color, a)

    def note(self, x, y, a=1.0):
        self.oval(x, y + 2, 1.3, 1, NOTE, a)
        self.line([('M', x + 1.2, y + 2), ('L', x + 1.2, y - 2.6), ('Q', x + 2.6, y - 2, x + 3, y - .6)], .9, NOTE, a)

    def zed(self, x, y, s, a=1.0):
        self.line([('M', x - s, y - s), ('L', x + s, y - s), ('L', x - s, y + s), ('L', x + s, y + s)], .9 + .25 * s, ZZZ, a)

    def puff(self, x, y, s, color=MIST, a=1.0):
        self.oval(x, y, 1.6 * s, 1.1 * s, color, a); self.oval(x + 1.4 * s, y - .5 * s, 1.2 * s, .9 * s, color, a)

    def spiral(self, x, y, rot, color=SPIRAL, r=3.4):
        cmds = []
        for i in range(19):
            u = i / 18; ang = rot + u * 4 * pi; rr = .3 + u * r
            cmds.append(('M' if i == 0 else 'L', x + rr * cos(ang), y + rr * sin(ang)))
        self.line(cmds, 1.1, color)

    def flake(self, x, y, s, rot, a=1.0):
        cmds = []
        for i in range(3):
            ang = rot + i * pi / 3
            cmds += [('M', x - s * cos(ang), y - s * sin(ang)), ('L', x + s * cos(ang), y + s * sin(ang))]
        self.line(cmds, .8, SNOW_EDGE, a)

    def cloudlet(self, x, y, s, a=1.0, color=CLOUD):
        self.fill([('M', x - 3 * s, y + 1.2 * s), ('C', x - 4.4 * s, y + 1.2 * s, x - 4.2 * s, y - 1.2 * s, x - 2.4 * s, y - .9 * s),
                   ('C', x - 2 * s, y - 2.8 * s, x + 1 * s, y - 3 * s, x + 1.6 * s, y - 1.2 * s),
                   ('C', x + 3.6 * s, y - 1.6 * s, x + 4.6 * s, y + 1.2 * s, x + 2.8 * s, y + 1.2 * s), ('Z',)], color, a)

    # -- mouths
    def smile(self, w=6, d=5, oy=6, w_=1.5):
        L = self.L
        self.line([('M', L.l + w, L.y + oy), ('Q', L.m, L.y + oy + d, L.r - w, L.y + oy)], w_)

    def open_mouth(self, w=4.5, d=9.0, oy=5, tongue=True, tw=2.4):
        L = self.L
        self.fill([('M', L.l + w, L.y + oy), ('Q', L.m, L.y + oy + d, L.r - w, L.y + oy), ('Z',)], INK)
        if tongue:
            self.oval(L.m, L.y + oy + .52 * d, tw, 1.2, PINK)

    def o_mouth(self, rx, ry, oy=9, gx=0.0):
        self.oval(self.L.m + gx, self.L.y + oy, rx, ry, INK)

    def cat_mouth(self, oy=7, s=1.0):
        L = self.L; m = L.m; y = L.y + oy
        self.line([('M', m - 3.4 * s, y), ('Q', m - 1.7 * s, y + 2.2 * s, m, y), ('Q', m + 1.7 * s, y + 2.2 * s, m + 3.4 * s, y)], 1.4)

    def wavy(self, oy=8, amp=1.0, ph=0.0, w=7):
        L = self.L; y = L.y + oy; a0 = L.l + w; a1 = L.r - w; n = 4; cmds = [('M', a0, y + amp * sin(ph))]
        for i in range(1, n + 1):
            x0 = a0 + (a1 - a0) * (i - .5) / n; x1 = a0 + (a1 - a0) * i / n
            cmds.append(('Q', x0, y + (amp * 2.2 if i % 2 else -amp * 2.2) * cos(ph), x1, y + amp * sin(ph + i)))
        self.line(cmds, 1.3)

    def blush(self, a=1.0, s=1.0):
        L = self.L
        for x in (L.l - 4.5, L.r + 4.5):
            self.oval(x, L.y + 5, 3.2 * s, 1.7 * s, BLUSH, a)


FACES = {}      # key -> (label, function(pen, t))
ORDER = []


def face(key, label):
    def wrap(fn):
        FACES[key] = (label, fn); ORDER.append(key); return fn
    return wrap


# ---------------------------------------------------------------- r138's nine (same formulas)
@face('love', '愛心眼')
def _(p, t):
    L = p.L; h = 3.6 * (1 + .16 * max(0.0, sin(4 * pi * t)))
    for x in (L.l, L.r):
        p.heart(x, L.y, h); p.oval(x - .55 * h, L.y - .45 * h, .6, .6, 0xCCFFFFFF)
    p.line([('M', L.l + 6, L.y + 6), ('Q', L.m, L.y + 11, L.r - 6, L.y + 6)])


@face('happy', '開心大笑')
def _(p, t):
    L = p.L; b = sin(2 * pi * t) * .8
    for x in (L.l, L.r):
        p.arc_eye(x, b)
    o = .5 + .5 * sin(4 * pi * t)
    p.fill([('M', L.l + 4.5, L.y + 5), ('Q', L.m, L.y + 14 + 1.5 * o, L.r - 4.5, L.y + 5), ('Z',)], INK)
    p.oval(L.m, L.y + 9.6 + 1.1 * o, 2.4, 1.2, PINK)


@face('excited', '星星眼')
def _(p, t):
    L = p.L; R = 3.7 * (1 + .12 * sin(4 * pi * t)); rot = sin(2 * pi * t) * .35
    for i, x in enumerate((L.l, L.r)):
        p.star(x, L.y, R, rot if i == 0 else -rot); p.oval(x, L.y, .7, .7, SHINE)
    p.fill([('M', L.l + 3.5, L.y + 5), ('Q', L.m, L.y + 15 + 1.5 * sin(4 * pi * t), L.r - 3.5, L.y + 5), ('Z',)], INK)
    p.oval(L.m, L.y + 10.4, 2.6, 1.3, PINK)


@face('sleepy', '打哈欠')
def _(p, t):
    L = p.L; o = .12 + .28 * (.5 + .5 * cos(2 * pi * t))
    for x in (L.l, L.r):
        p.lid(x, o)
    yawn = max(0.0, sin(2 * pi * t)) ** 3
    p.oval(L.m, L.y + 9, 1.6 + 1.4 * yawn, 1.2 + 2.2 * yawn, INK)


@face('lonely', '往下看')
def _(p, t):
    L = p.L; o = blink(t, .6)
    for x in (L.l, L.r):
        p.eye(x, o, -1.2, 1.2)
    p.line([('M', L.l + 7, L.y + 8), ('Q', L.m, L.y + 6.5 + .8 * sin(4 * pi * t), L.r - 7, L.y + 8)])


@face('sad', '掉眼淚')
def _(p, t):
    L = p.L; y = L.y
    p.line([('M', L.l - 3.4, y - 3.4), ('L', L.l + 3, y - 5.4)], 1.4)
    p.line([('M', L.r - 3, y - 5.4), ('L', L.r + 3.4, y - 3.4)], 1.4)
    for x in (L.l, L.r):
        p.oval(x, y + .6, 2.5, 3.2, INK); p.oval(x - .5, y - .8, .8, .8, SHINE)
    p.oval(L.l - 1.5, y + 3.5 + 8 * t, 1.1, 1.6, TEAR, min(1, t / .12) * (1 - t))
    p.line([('M', L.l + 6, y + 10), ('Q', L.m, y + 6.5, L.r - 6, y + 10)])


@face('hot', '熱到喘')
def _(p, t):
    L = p.L; y = L.y
    for x in (L.l, L.r):
        p.oval(x, y + .8, 2.6, 2.1, INK); p.line([('M', x - 3.1, y - 1.3), ('L', x + 3.1, y - 1.3)], 1.6)
    pant = .5 + .5 * sin(4 * pi * t)
    p.oval(L.m, y + 9, 2.6, 1.6 + 1.3 * pant, INK); p.oval(L.m, y + 10.6 + .6 * sin(2 * pi * t), 1.6, 1.2, PINK)
    p.oval(L.r + 6, y - 6 + 8 * t, 1.2, 1.7, TEAR, min(1, t / .12) * (1 - t))


@face('cold', '冷到發抖')
def _(p, t):
    L = p.L; y = L.y; j = sin(12 * pi * t) * .6
    p.squeeze(L.l, False, j); p.squeeze(L.r, True, j)
    p.line([('M', L.l + 5 + j, y + 8), ('L', L.l + 7.5 + j, y + 6.5), ('L', L.m - 1.2 + j, y + 8), ('L', L.m + 1.2 + j, y + 6.5),
            ('L', L.r - 7.5 + j, y + 8), ('L', L.r - 5 + j, y + 6.5)], 1.4)


@face('scared', '嚇到發抖')
def _(p, t):
    L = p.L; y = L.y; j = sin(10 * pi * t) * .5
    for x in (L.l, L.r):
        p.oval(x, y, 3.2, 4.4, SHINE); p.ring(x, y, 3.2, 4.4, INK); p.oval(x + j, y + .4, 1.1, 1.1, INK)
    p.oval(L.m + j * .5, y + 9.5, 1.8, 2.4, INK)


# ---------------------------------------------------------------- 好幸福
@face('blush', '害羞臉紅')
def _(p, t):
    L = p.L
    for x in (L.l, L.r):
        p.arc_eye(x, .3 * sin(2 * pi * t), down=True)
    p.blush(.55 + .45 * (.5 + .5 * sin(2 * pi * t)), 1 + .08 * sin(2 * pi * t))
    p.smile(6.5, 3.5, 7)
    k = ramp(t, .05, .95); p.heart(L.r + 10 + 1.5 * sin(4 * pi * t), L.y - 4 - 12 * k, 1.8 + .6 * k, HEART, bump(t, .05, .95))


@face('kiss', '飛吻')
def _(p, t):
    L = p.L; y = L.y; w = bump(t, .1, .7)
    p.arc_eye(L.l, 0, down=True) if w > .3 else p.eye(L.l)
    p.eye(L.r)
    mx = L.m + 1.5; my = y + 8
    p.line([('M', mx - 1.2, my - 2.2), ('Q', mx + 1.6, my - 1.4, mx - .6, my), ('Q', mx + 1.6, my + 1.4, mx - 1.2, my + 2.2)], 1.4)
    k = ramp(t, .3, .95); p.heart(mx + 4 + 14 * k, my - 2 - 8 * k + 2 * sin(6 * pi * k), 1.6 + .8 * k, HEART, bump(t, .3, .95))
    p.blush(.7)


@face('dreamy', '陶醉')
def _(p, t):
    L = p.L; g = sin(2 * pi * t)
    for x in (L.l, L.r):
        p.lid(x, .55, 1 + .8 * g)
    p.smile(6, 4, 7)
    for i, (dx, dy) in enumerate(((-12, -12), (14, -14), (20, -2))):
        p.sparkle(L.m + dx, L.y + dy, 1.2 + 1.2 * bump((t + i / 3) % 1, 0, 1), GOLD, .9)


@face('heart_pop', '冒愛心')
def _(p, t):
    L = p.L
    for x in (L.l, L.r):
        p.eye(x, blink(t, .5))
    p.smile(6, 4.5, 6.5)
    for i, x in enumerate((L.m - 9, L.m, L.m + 9)):
        u = (t + i / 3) % 1; p.heart(x + 1.2 * sin(2 * pi * u), L.y - 6 - 11 * u, 1.2 + 1.2 * u, HEART, bump(u, 0, 1))


@face('nuzzle', '蹭蹭')
def _(p, t):
    L = p.L; g = 1.4 * sin(2 * pi * t)
    for x in (L.l, L.r):
        p.line([('M', x - 3 + g, L.y - 1), ('Q', x + g, L.y + 3, x + 3 + g, L.y - 1)], 2.2)
    m0 = L.m + g; y = L.y + 7
    p.line([('M', m0 - 3.4, y), ('Q', m0 - 1.7, y + 2.2, m0, y), ('Q', m0 + 1.7, y + 2.2, m0 + 3.4, y)], 1.4)
    p.blush(.8)


@face('hug', '抱抱')
def _(p, t):
    L = p.L; s = 1 + .1 * sin(2 * pi * t)
    for x in (L.l, L.r):
        p.arc_eye(x, 0, 2.4, down=True)
    p.blush(1.0, s)
    p.open_mouth(6, 5 + 1.2 * sin(2 * pi * t), 6, True, 1.8)
    for i, (x, y) in enumerate(((L.l - 9, L.y - 9), (L.r + 9, L.y - 11))):
        p.heart(x, y + 1.5 * sin(2 * pi * t + i * pi), 1.8 + .5 * bump((t + i / 2) % 1, 0, 1), HEART, .9)


# ---------------------------------------------------------------- 開心
@face('grin', '咧嘴笑')
def _(p, t):
    L = p.L; b = -abs(sin(2 * pi * t)) * 1.2
    for x in (L.l, L.r):
        p.eye(x, 1, 0, b)
    y = L.y + 5
    p.fill([('M', L.l + 3, y), ('Q', L.m, y + 10 + .8 * sin(4 * pi * t), L.r - 3, y), ('Z',)], INK)
    p.line([('M', L.l + 4.5, y + 1.2), ('L', L.r - 4.5, y + 1.2)], 1.4, SHINE)


@face('wink', '眨眼')
def _(p, t):
    L = p.L; w = bump(t, .25, .75)
    p.eye(L.l)
    if w > .35:
        p.arc_eye(L.r, 0)
    else:
        p.eye(L.r, 1 - w * 2)
    p.smile(6, 4, 6)
    p.oval(L.m + 1.6, L.y + 9.2 + 1.2 * w, 1.4, .8 + 1.2 * w, PINK)
    p.sparkle(L.r + 8, L.y - 7, .5 + 2 * w, GOLD, w)


@face('giggle', '咯咯笑')
def _(p, t):
    L = p.L; j = sin(8 * pi * t) * .7
    p.squeeze(L.l, False, j * .4); p.squeeze(L.r, True, j * .4)
    p.open_mouth(5.5, 7 + 1.5 * sin(8 * pi * t), 5 + .4 * j)
    p.blush(.6)


@face('hum', '哼歌')
def _(p, t):
    L = p.L; s = sin(2 * pi * t)
    for x in (L.l, L.r):
        p.arc_eye(x, .4 * s, 2.0, down=True)
    p.o_mouth(1.4 + .5 * (.5 + .5 * sin(4 * pi * t)), 1.2 + .9 * (.5 + .5 * sin(4 * pi * t)), 8.5, .6 * s)
    for i in range(2):
        u = (t + i / 2) % 1; p.note(L.r + 8 + 4 * u + 1.2 * sin(2 * pi * u), L.y + 2 - 15 * u, bump(u, 0, 1))


@face('sparkle_eyes', '閃亮眼')
def _(p, t):
    L = p.L
    for i, x in enumerate((L.l, L.r)):
        p.big_eye(x, 0, 0, .8 + .35 * sin(4 * pi * t + i))
    p.smile(6.5, 4.5, 7)
    for i, (dx, dy) in enumerate(((-15, -6), (16, -8))):
        p.sparkle(L.m + dx, L.y + dy, .6 + 1.8 * bump((t + i * .5) % 1, 0, 1), GOLD)


@face('tongue', '吐舌頭')
def _(p, t):
    L = p.L; w = bump(t, .2, .8)
    for x in (L.l, L.r):
        p.eye(x, blink(t, .9))
    y = L.y + 7
    p.line([('M', L.l + 6, y), ('Q', L.m, y + 2.5, L.r - 6, y)], 1.5)
    p.fill([('M', L.m - 2, y + 1.1), ('Q', L.m - 2.2, y + 1.6 + 4 * w, L.m, y + 1.6 + 4 * w), ('Q', L.m + 2.2, y + 1.6 + 4 * w, L.m + 2, y + 1.1), ('Z',)], PINK)


@face('surprised_happy', '驚喜')
def _(p, t):
    L = p.L; s = bump(t, 0, .45); h = bump(t, .4, 1)
    for x in (L.l, L.r):
        if t < .42 or t > .94:
            p.oval(x, L.y, 2.6 + .8 * s, 3.8 + .8 * s, INK); p.oval(x - .6, L.y - 1.6, 1, 1, SHINE)
        else:
            p.arc_eye(x, 0)
    p.o_mouth(1.8 + 1.4 * s + 1.2 * h, 1.4 + 2 * s + .8 * h, 9)
    for dx in (-15, 15):
        p.sparkle(L.m + dx, L.y - 8, .5 + 2 * s, GOLD, s)


# ---------------------------------------------------------------- 好興奮
@face('wow', '哇！')
def _(p, t):
    L = p.L; k = .5 + .5 * sin(2 * pi * t)
    for x in (L.l, L.r):
        p.big_eye(x, 0, -.5, 1 + .2 * k)
    p.o_mouth(2.2 + 1.2 * k, 2.4 + 1.8 * k, 10)
    for i, ang in enumerate((-2.4, -1.57, -.75)):
        r0 = 13 + 2 * k; x0 = L.m + r0 * cos(ang) * 1.4; y0 = L.y + 2 + r0 * sin(ang)
        p.line([('M', x0, y0), ('L', x0 + 2.4 * cos(ang), y0 + 2.4 * sin(ang))], 1.2, GOLD, .6 + .4 * k)


@face('cheer', '歡呼')
def _(p, t):
    L = p.L; up = -abs(sin(2 * pi * t)) * 3
    for x in (L.l, L.r):
        p.arc_eye(x, up, 2.4)
    p.open_mouth(4, 11 + 2 * abs(sin(2 * pi * t)), 5 + up * .5)
    for i, (dx, c) in enumerate(((-17, GOLD), (17, PINK), (-11, NOTE), (12, LEAF))):
        u = (t + i / 4) % 1; p.oval(L.m + dx + 1.5 * sin(2 * pi * u * 2), L.y - 16 + 26 * u, .9, .9, c, bump(u, 0, 1))


@face('drool', '流口水')
def _(p, t):
    L = p.L
    for i, x in enumerate((L.l, L.r)):
        p.big_eye(x, .8, -1.2, .9 + .3 * sin(4 * pi * t + i))
    p.open_mouth(5, 7, 6, True, 2)
    u = ramp(t, .1, .9); p.drop(L.r - 6, L.y + 10 + 6 * u, .9 + .3 * u, TEAR, bump(t, .1, .95))
    p.heart(L.m, L.y - 13, 1.8 + .4 * sin(4 * pi * t), GOLD, .9)


@face('hyper', '超興奮')
def _(p, t):
    L = p.L; j = sin(8 * pi * t) * 1.3
    for i, x in enumerate((L.l, L.r)):
        p.star(x + j, L.y, 3.4, 2 * pi * t * (1 if i else -1), 0xFFFF5A5F); p.oval(x + j, L.y, .8, .8, SHINE)
    y = L.y + 5
    p.fill([('M', L.l + 3, y), ('Q', L.m, y + 12, L.r - 3, y), ('Z',)], INK)
    p.oval(L.m, y + 6.8, 2.8, 1.4, PINK)


# ---------------------------------------------------------------- 悠閒 (idle moments)
@face('whistle', '吹口哨')
def _(p, t):
    L = p.L; g = 1.6
    for x in (L.l, L.r):
        p.lid(x, .5, g)
    p.ring(L.m + 2.5, L.y + 8.5, 1.3, 1.5, INK, 1.4)
    u = t; p.note(L.m + 5 + (L.r + 12 - L.m - 5) * u ** .5, L.y + 7 - 16 * u + 1.2 * sin(4 * pi * u), bump(u, 0, 1))


@face('look_around', '東張西望')
def _(p, t):
    L = p.L
    gx = 2.0 * sin(2 * pi * t); gy = -1.0 * bump(t, .35, .65)
    for x in (L.l, L.r):
        p.soft_eye(x, min(blink(t, .2, .05), blink(t, .7, .05)), gx, gy)
    p.o_mouth(1.3, .9 + .3 * bump(t, .35, .65), 8.5, gx * .3)


@face('smile_breathe', '微笑呼吸')
def _(p, t):
    L = p.L; b = .5 + .5 * sin(2 * pi * t)
    for x in (L.l, L.r):
        p.arc_eye(x, .5 * b, 2.0, down=True)
    p.smile(6 - 1.2 * b, 3.2 + 1.2 * b, 6.5)
    p.blush(.35 + .3 * b)


@face('daydream', '發呆')
def _(p, t):
    L = p.L
    for x in (L.l, L.r):
        p.soft_eye(x, .9 * blink(t, .95, .04), 1.2, -1.2)
    p.o_mouth(1.6, .9, 9)
    for i, (dx, dy, r) in enumerate(((11, -9, .8), (14, -13, 1.1), (19, -16, 1.6))):
        p.oval(L.m + dx, L.y + dy, r, r, MIST, ramp(t, .1 + i * .2, .2 + i * .2) * (1 - ramp(t, .85, .97)))


@face('puff', '鼓臉頰')
def _(p, t):
    L = p.L; k = bump(t, .05, .75); rel = bump(t, .72, .98)
    for x in (L.l, L.r):
        p.soft_eye(x, 1 - .65 * k)
    for x in (L.l - 4.5, L.r + 4.5):
        p.oval(x, L.y + 6, 3.2 + 1.6 * k, 2 + 1.4 * k, BLUSH, .5 + .5 * k)
    p.o_mouth(1.1 + .2 * k, .7, 8.5)
    p.puff(L.m + 4 + 6 * rel, L.y + 9, .7 + .5 * rel, MIST, rel)


@face('curious', '好奇')
def _(p, t):
    L = p.L; k = .5 + .5 * sin(2 * pi * t)
    p.eye(L.l, 1, .6, 0); p.eye(L.r, 1.1, .6, 0)
    p.line([('M', L.r - 3, L.y - 6 - 1.2 * k), ('Q', L.r, L.y - 7.5 - 1.2 * k, L.r + 3, L.y - 6 - .6 * k)], 1.3)
    p.o_mouth(1.4, 1.2, 9, 1)
    x = L.r + 10; y = L.y - 12 + .8 * sin(2 * pi * t)
    p.line([('M', x - 1.6, y - 1), ('Q', x - 1.6, y - 3.2, x, y - 3.2), ('Q', x + 1.8, y - 3.2, x + 1.8, y - 1.4),
            ('Q', x + 1.8, y, x, y + .6), ('L', x, y + 1.6)], 1.1, NOTE, .6 + .4 * k)
    p.oval(x, y + 3.2, .55, .55, NOTE, .6 + .4 * k)


@face('slow_blink', '慢慢眨眼')
def _(p, t):
    L = p.L; o = 1 - .92 * bump(t, .2, .8)
    for x in (L.l, L.r):
        p.soft_eye(x, o)
    p.cat_mouth(7)


@face('sneeze', '打噴嚏')
def _(p, t):
    L = p.L; build = ramp(t, .05, .6) * (1 - ramp(t, .6, .64)); burst = bump(t, .6, .9)
    if burst > .2:
        p.squeeze(L.l, False); p.squeeze(L.r, True)
        p.open_mouth(5, 8 * burst + 2, 6, False)
        for i in range(5):
            ang = -.6 + i * .3; d = 9 + 8 * ramp(t, .6, .9)
            p.oval(L.m + d * cos(ang), L.y + 8 + d * sin(ang) * .6, .6, .6, TEAR, burst)
    else:
        for x in (L.l, L.r):
            p.soft_eye(x, 1 - .6 * build, 0, -1.2 * build)
        p.o_mouth(1.2 + 1.2 * build, 1 + 1.4 * build, 8.5)


@face('evening', '黃昏放鬆')
def _(p, t):
    L = p.L; s = sin(2 * pi * t)
    for x in (L.l, L.r):
        p.lid(x, .45 + .05 * s, .6)
    p.smile(6.5, 3 + .5 * s, 7)
    p.sparkle(L.r + 12, L.y - 10, 1.2 + .8 * (.5 + .5 * s), 0xFFFFA45C, .85)


# ---------------------------------------------------------------- 想睡覺
@face('doze', '打瞌睡')
def _(p, t):
    L = p.L
    for x in (L.l, L.r):
        p.arc_eye(x, .3 * sin(2 * pi * t), 1.8, down=True)
    p.o_mouth(1 + .4 * (.5 + .5 * sin(2 * pi * t)), .7 + .4 * (.5 + .5 * sin(2 * pi * t)), 8.5)
    for i in range(2):
        u = (t + i / 2) % 1; p.zed(L.r + 7 + 7 * u, L.y - 3 - 13 * u, .8 + .9 * u, bump(u, 0, 1))


@face('nod', '點頭打盹')
def _(p, t):
    L = p.L; snap = bump(t, .72, .98)
    if t < .72:
        o = 1 - .92 * ramp(t, .05, .7); down = ramp(t, .05, .7)
    else:
        o = .08 + .92 * ramp(t, .72, .78); down = 1 - ramp(t, .72, .78)
    for x in (L.l, L.r):
        p.soft_eye(x, o, 0, 2.2 * down)
    p.o_mouth(1.2 + .6 * snap, .8 + .8 * snap, 9 + 1.5 * down)
    p.sparkle(L.r + 9, L.y - 8, .4 + 1.6 * snap, GOLD, snap)


@face('bubble', '鼻涕泡泡')
def _(p, t):
    L = p.L
    for x in (L.l, L.r):
        p.arc_eye(x, 0, 1.8, down=True)
    p.o_mouth(1, .7, 8.5)
    grow = ramp(t, .05, .8); popped = ramp(t, .8, .95)
    r = .6 + 3.6 * grow * (1 - popped)
    show = (1 - popped) * ramp(t, .02, .12)
    p.oval(L.m + 3 + r * .8, L.y + 4 - r * .3, r, r * .9, SNOT, show)
    p.oval(L.m + 2.4 + r * .6, L.y + 3 - r * .6, r * .25, r * .2, SHINE, show * .8)
    for i in range(4):
        ang = i * pi / 2 + .4; d = 2 + 4 * popped
        p.oval(L.m + 6 + d * cos(ang), L.y + 2 + d * sin(ang), .4, .4, SNOT, bump(t, .8, .99))


@face('rub_eyes', '揉眼睛')
def _(p, t):
    L = p.L; w = sin(6 * pi * t) * .8
    p.line([('M', L.l - 3, L.y + w), ('Q', L.l - 1.5, L.y - 1.6 - w, L.l, L.y + w), ('Q', L.l + 1.5, L.y + 1.6 - w, L.l + 3, L.y + w)], 1.6)
    p.lid(L.r, .35 + .1 * sin(2 * pi * t))
    p.o_mouth(1.6 + .8 * bump(t, .4, .9), 1 + 1.4 * bump(t, .4, .9), 9)
    p.drop(L.l - 4.5, L.y + 2 + 3 * ramp(t, .1, .9), .6, TEAR, bump(t, .1, .9))


# ---------------------------------------------------------------- 有點寂寞
@face('sigh', '嘆氣')
def _(p, t):
    L = p.L
    for x in (L.l, L.r):
        p.lid(x, .45, -.8)
    k = bump(t, .3, .9)
    p.o_mouth(1.2 + .5 * k, .8 + .6 * k, 9)
    u = ramp(t, .35, .95); p.puff(L.m + 5 + 9 * u, L.y + 9 + 2 * u, .8 + .6 * u, MIST, bump(t, .35, .98))


@face('search', '找你在哪')
def _(p, t):
    L = p.L; gx = 2.4 * sin(2 * pi * t)
    for x in (L.l, L.r):
        p.soft_eye(x, blink(t, .5, .05), gx, -.4)
    p.line([('M', L.l + 7, L.y + 8), ('L', L.r - 7, L.y + 8)], 1.4)
    p.oval(L.m + 15, L.y - 12, 1.2, 1.2, MIST, .3 + .7 * (.5 + .5 * sin(2 * pi * t)))


@face('pout', '嘟嘴')
def _(p, t):
    L = p.L; g = 1.4 * sin(2 * pi * t)
    p.line([('M', L.l - 3.2, L.y - 5.6), ('L', L.l + 3, L.y - 4.2)], 1.3)
    p.line([('M', L.r - 3, L.y - 4.2), ('L', L.r + 3.2, L.y - 5.6)], 1.3)
    for x in (L.l, L.r):
        p.soft_eye(x, .85, g, .3)
    p.fill([('M', L.m - 2.2, L.y + 9), ('Q', L.m, L.y + 6.4 - .4 * sin(4 * pi * t), L.m + 2.2, L.y + 9), ('Q', L.m, L.y + 10, L.m - 2.2, L.y + 9), ('Z',)], INK)
    p.blush(.45)


@face('teary', '淚汪汪')
def _(p, t):
    L = p.L
    for i, x in enumerate((L.l, L.r)):
        p.oval(x, L.y, 3.3, 4.2, INK)
        p.oval(x - .9 + .3 * sin(6 * pi * t + i), L.y - 1.4, 1.3, 1.3, SHINE)
        p.oval(x + 1.1, L.y + 1.6 + .2 * sin(6 * pi * t), .7, .7, SHINE)
        p.oval(x, L.y + 3.6, 3.0, .9, TEAR, .6 + .3 * sin(2 * pi * t))
    p.wavy(8.5, .5, 2 * pi * t)


# ---------------------------------------------------------------- 悶悶的
@face('sob', '大哭')
def _(p, t):
    L = p.L
    p.squeeze(L.l, False); p.squeeze(L.r, True)
    for x in (L.l - 2.5, L.r + 2.5):
        for i in range(2):
            u = (t + i / 2) % 1; p.drop(x, L.y + 3 + 13 * u, .8, TEAR, min(1, u / .1) * (1 - u))
    k = .5 + .5 * sin(6 * pi * t)
    p.fill([('M', L.l + 4.5, L.y + 12), ('Q', L.m, L.y + 3.5 - 1.5 * k, L.r - 4.5, L.y + 12), ('Z',)], INK)


@face('sniff', '吸鼻子')
def _(p, t):
    L = p.L; s = bump(t, .3, .45) + bump(t, .55, .7)
    for x in (L.l, L.r):
        p.lid(x, .5 - .15 * s, -.4)
    p.wavy(9, .6 + .4 * s, 2 * pi * t)
    p.drop(L.m + 2, L.y + 4 + 2 * ramp(t, .1, .8), .6, SNOT, bump(t, .05, .95))


@face('gloomy', '心情下雨')
def _(p, t):
    L = p.L
    for x in (L.l, L.r):
        p.lid(x, .4, -.6)
    p.line([('M', L.l + 7, L.y + 9), ('Q', L.m, L.y + 6.8, L.r - 7, L.y + 9)], 1.4)
    cx = L.m + 1.5 * sin(2 * pi * t)
    p.cloudlet(cx, L.y - 14, 1.5, 1, 0xFFB9C8E3)
    for i in range(3):
        u = (t + i / 3) % 1; p.line([('M', cx - 3 + 3 * i, L.y - 11 + 6 * u), ('L', cx - 3.4 + 3 * i, L.y - 9.6 + 6 * u)], .9, TEAR, bump(u, 0, 1))


# ---------------------------------------------------------------- 好熱
@face('melt', '熱到融化')
def _(p, t):
    L = p.L; m = .5 + .5 * sin(2 * pi * t)
    for x in (L.l, L.r):
        p.fill([('M', x - 2.6, L.y - 1), ('Q', x, L.y - 3, x + 2.6, L.y - 1), ('Q', x + 2.2, L.y + 3 + 2 * m, x, L.y + 3.5 + 2.5 * m),
                ('Q', x - 2.2, L.y + 3 + 2 * m, x - 2.6, L.y - 1), ('Z',)], INK)
    p.wavy(10, .5 + .3 * m, 2 * pi * t)
    for i, x in enumerate((L.l - 6, L.r + 6)):
        u = (t + i / 2) % 1; p.drop(x, L.y - 5 + 12 * u, .8, TEAR, min(1, u / .1) * (1 - u))


@face('dizzy_heat', '熱昏頭')
def _(p, t):
    L = p.L
    for i, x in enumerate((L.l, L.r)):
        p.spiral(x, L.y, 2 * pi * t * (1 if i else -1), 0xFFFF6B4A, 3.2)
    p.wavy(9, .7, 2 * pi * t)
    for i in range(3):
        u = (t + i / 3) % 1; x = L.m - 8 + 8 * i
        p.line([('M', x, L.y - 8 - 7 * u), ('Q', x + 1.5, L.y - 9.5 - 7 * u, x, L.y - 11 - 7 * u)], 1.1, STEAM, bump(u, 0, 1))


@face('fan', '吐舌散熱')
def _(p, t):
    L = p.L; pant = .5 + .5 * sin(8 * pi * t)
    p.squeeze(L.l, False); p.squeeze(L.r, True)
    p.open_mouth(6, 5 + 2 * pant, 6, False)
    p.fill([('M', L.m - 2.2, L.y + 8), ('Q', L.m - 2.4, L.y + 12 + 1.6 * pant, L.m, L.y + 12 + 1.6 * pant),
            ('Q', L.m + 2.4, L.y + 12 + 1.6 * pant, L.m + 2.2, L.y + 8), ('Z',)], PINK)
    for i, dx in enumerate((-16, 16)):
        p.line([('M', L.m + dx, L.y - 4), ('Q', L.m + dx + 1.6 * sin(2 * pi * t + i), L.y - 7, L.m + dx, L.y - 10)], 1.1, STEAM)


# ---------------------------------------------------------------- 好冷
@face('frozen', '凍僵')
def _(p, t):
    L = p.L; j = .5 * sin(16 * pi * t) * bump(t, .6, .9)
    for x in (L.l, L.r):
        p.oval(x + j, L.y, 1.3, 1.6, INK)
    p.line([('M', L.l + 6 + j, L.y + 8), ('L', L.r - 6 + j, L.y + 8)], 1.4)
    p.fill([('M', L.m - 1 + j, L.y + 8.6), ('L', L.m + j, L.y + 12 + .6 * sin(2 * pi * t)), ('L', L.m + 1 + j, L.y + 8.6), ('Z',)], SNOW_EDGE)
    p.flake(L.l - 9, L.y - 9, 2.2, 2 * pi * t)
    p.flake(L.r + 10, L.y - 5, 1.6, -2 * pi * t)


@face('breath_fog', '呵白氣')
def _(p, t):
    L = p.L
    for x in (L.l, L.r):
        p.arc_eye(x, 0, 2.0, down=True)
    k = bump(t, .1, .6)
    p.o_mouth(1.3 + .5 * k, 1.3 + .7 * k, 9)
    u = ramp(t, .2, .95); p.puff(L.m + 4 + 10 * u, L.y + 8 - 4 * u, .8 + .8 * u, MIST, bump(t, .2, .98))
    p.blush(.5, .8)


@face('chatter', '牙齒打顫')
def _(p, t):
    L = p.L; j = sin(16 * pi * t) * .7
    for x in (L.l, L.r):
        p.oval(x, L.y, 3, 4, SHINE); p.ring(x, L.y, 3, 4, INK, 1.1); p.oval(x + j * .6, L.y + .5, 1.2, 1.2, INK)
    y = L.y + 7
    p.fill([('M', L.l + 5, y), ('L', L.r - 5, y), ('L', L.r - 5, y + 3.2), ('L', L.l + 5, y + 3.2), ('Z',)], SHINE)
    p.line([('M', L.l + 5 + j, y + 1.6), ('L', L.m - 2 + j, y + .6), ('L', L.m + j, y + 2.6), ('L', L.m + 2 + j, y + .6), ('L', L.r - 5 + j, y + 1.6)], 1.2)
    p.ring(L.m, y + 1.6, (L.r - L.l) / 2 - 5, 1.6, INK, 1.2)


# ---------------------------------------------------------------- 好害怕
@face('shock', '嚇一跳')
def _(p, t):
    L = p.L; s = bump(t, 0, .35) * 1.0; j = sin(14 * pi * t) * .6 * (1 - ramp(t, .4, .9))
    for x in (L.l, L.r):
        p.oval(x + j, L.y, 3.4 + .4 * s, 4.6 + .4 * s, SHINE); p.ring(x + j, L.y, 3.4 + .4 * s, 4.6 + .4 * s, INK, 1.2)
        p.oval(x + j, L.y, .8, .8, INK)
    y = L.y + 9
    p.line([('M', L.l + 5, y), ('L', L.l + 8, y - 1.6), ('L', L.m - 1.5, y + .6), ('L', L.m + 1.5, y - 1.6), ('L', L.r - 8, y + .6), ('L', L.r - 5, y - 1)], 1.3)
    p.drop(L.r + 6.5, L.y - 6 + 5 * ramp(t, .2, .9), 1.0, TEAR, bump(t, .15, .95))


@face('peek', '偷偷看')
def _(p, t):
    L = p.L; o = .1 + .55 * bump(t, .3, .7); j = .4 * sin(10 * pi * t)
    p.squeeze(L.l, False, j)
    p.soft_eye(L.r, o, j + .8, 0)
    p.wavy(9, .5, 4 * pi * t)
    p.drop(L.r + 6, L.y - 5 + 4 * ramp(t, .1, .9), .9, TEAR, bump(t, .1, .95))


@face('tremble_tears', '怕到想哭')
def _(p, t):
    L = p.L; j = sin(12 * pi * t) * .5
    for x in (L.l, L.r):
        p.oval(x + j, L.y, 3, 4, INK); p.oval(x - .8 + j, L.y - 1.3, 1.1, 1.1, SHINE)
        p.oval(x + j, L.y + 3.4, 2.8, .9, TEAR, .7 + .2 * sin(2 * pi * t))
    p.wavy(9, .8, 6 * pi * t)
    p.line([('M', L.l - 3.4, L.y - 5), ('L', L.l + 2.6, L.y - 6.4)], 1.2)
    p.line([('M', L.r - 2.6, L.y - 6.4), ('L', L.r + 3.4, L.y - 5)], 1.2)


# ---------------------------------------------------------------- the weather outside
@face('rain_look', '看下雨')
def _(p, t):
    L = p.L; u = ramp(t, .05, .65); hit = bump(t, .62, .8); back = ramp(t, .82, 1)
    gy = (-2.2 + 3.4 * u) * (1 - back) - 2.2 * back
    for x in (L.l, L.r):
        p.soft_eye(x, 1 - .85 * hit, 1.2, gy * (1 - hit))
    p.o_mouth(1.3, 1.1 + .4 * hit, 9)
    dx = L.r + 9
    p.drop(dx, L.y - 16 + 22 * u, 1.0, TEAR, bump(t, .03, .66))
    for i in range(3):
        ang = -2.6 + i * .8; d = 1.5 + 3 * ramp(t, .62, .85)
        p.oval(dx + d * cos(ang), L.y + 6 + d * sin(ang), .45, .45, TEAR, bump(t, .62, .9))


@face('thunder_startle', '被雷嚇到')
def _(p, t):
    L = p.L; f = bump(t, .18, .5); calm = 1 - f
    for x in (L.l, L.r):
        if f > .25:
            p.oval(x, L.y, 3.4, 4.6, SHINE); p.ring(x, L.y, 3.4, 4.6, INK, 1.2); p.oval(x, L.y, .9, .9, INK)
        else:
            p.eye(x, blink(t, .8, .05))
    if f > .25:
        p.o_mouth(2, 2.6, 9.5)
    else:
        p.line([('M', L.l + 7, L.y + 8.5), ('L', L.r - 7, L.y + 8.5)], 1.4)
    x = L.r + 11; y = L.y - 13
    p.fill([('M', x + 1, y - 5), ('L', x - 2.2, y + .8), ('L', x + .2, y + .6), ('L', x - 1, y + 5.4), ('L', x + 2.8, y - .6), ('L', x + .4, y - .4), ('Z',)], GOLD, f)
    p.sparkle(L.l - 10, L.y - 10, 1 + 1.5 * f, GOLD, f * .8)
    p.drop(L.l - 6, L.y - 6 + 4 * ramp(t, .3, .9), .9, TEAR, bump(t, .3, .95) * (1 - calm * 0))


@face('snow_catch', '接雪花')
def _(p, t):
    L = p.L; u = ramp(t, .05, .8)
    for x in (L.l, L.r):
        p.soft_eye(x, 1 - .9 * bump(t, .78, .95), .3, -2 + 2 * u * (1 - ramp(t, .9, 1)))
    open_ = .4 + .6 * (1 - bump(t, .78, .95))
    p.o_mouth(2 * open_ + .6, 2.4 * open_ + .5, 9.5)
    p.oval(L.m, L.y + 10.8, 1.3 * open_, .8 * open_, PINK)
    fx = L.m + 10 * (1 - u) + 1.5 * sin(4 * pi * u); fy = L.y - 17 + 26 * u
    p.flake(fx, fy, 1.6, 2 * pi * t, bump(t, .02, .82))
    p.sparkle(L.r + 9, L.y - 6, .4 + 1.4 * bump(t, .8, .98), SNOW_EDGE, bump(t, .8, .98))


@face('sunny_squint', '陽光瞇眼')
def _(p, t):
    L = p.L; s = .5 + .5 * sin(2 * pi * t)
    for x in (L.l, L.r):
        p.line([('M', x - 3, L.y + .4), ('Q', x, L.y - 1.6 - .6 * s, x + 3, L.y + .4)], 2.2)
    p.smile(5.5, 5, 6.5)
    p.oval(L.m, L.y + 10.4, 1.8, .8, PINK)
    for i, (dx, dy) in enumerate(((-15, -12), (16, -13))):
        p.sparkle(L.m + dx, L.y + dy, .6 + 1.6 * bump((t + i / 2) % 1, 0, 1), GOLD)


@face('stargaze', '看星星')
def _(p, t):
    L = p.L
    for i, x in enumerate((L.l, L.r)):
        p.oval(x + .5, L.y - .6, 2.8, 3.9, INK)
        p.star(x - .2, L.y - 1.6, 1.2 + .3 * sin(4 * pi * t + i * pi), 0, 0xFFFFF2B0)
    p.smile(7, 3, 7.5)
    for i, (dx, dy) in enumerate(((-14, -15), (-2, -18), (13, -16), (19, -9))):
        p.star(L.m + dx, L.y + dy, .7 + .9 * bump((t + i / 4) % 1, 0, 1), 0, GOLD, .5 + .5 * bump((t + i / 4) % 1, 0, 1))


@face('fog_squint', '霧裡找路')
def _(p, t):
    L = p.L; gx = 2.2 * sin(2 * pi * t)
    for x in (L.l, L.r):
        p.line([('M', x - 2.8 + gx, L.y), ('L', x + 2.8 + gx, L.y)], 2.2)
        p.line([('M', x - 2.6, L.y - 3.6), ('L', x + 2.6, L.y - 3.2)], 1.1)
    p.line([('M', L.l + 7, L.y + 8.6), ('Q', L.m, L.y + 7.6, L.r - 7, L.y + 8.6)], 1.3)
    for i in range(2):
        u = (t + i / 2) % 1
        p.line([('M', L.m - 22 + 12 * u, L.y - 15 + 31 * i), ('Q', L.m - 15 + 12 * u, L.y - 17 + 31 * i, L.m - 8 + 12 * u, L.y - 15 + 31 * i)], 1.2, MIST, bump(u, 0, 1))


@face('windy', '被風吹')
def _(p, t):
    L = p.L; w = .6 * sin(6 * pi * t)
    p.squeeze(L.l, False, w); p.squeeze(L.r, True, w)
    p.wavy(9, .8, 4 * pi * t, 6.5)
    for i in range(3):
        u = (t + i / 3) % 1; y = (L.y - 16, L.y - 11, L.y + 16)[i]
        p.line([('M', L.m - 20 + 30 * u, y), ('Q', L.m - 14 + 30 * u, y - 1.6, L.m - 9 + 30 * u, y)], 1.1, MIST, bump(u, 0, 1))
    u = t; p.fill([('M', L.m - 18 + 34 * u, L.y - 13 + 2 * sin(4 * pi * u)), ('Q', L.m - 15 + 34 * u, L.y - 16 + 2 * sin(4 * pi * u), L.m - 13 + 34 * u, L.y - 13 + 2 * sin(4 * pi * u)),
                   ('Q', L.m - 15 + 34 * u, L.y - 11 + 2 * sin(4 * pi * u), L.m - 18 + 34 * u, L.y - 13 + 2 * sin(4 * pi * u)), ('Z',)], LEAF, bump(u, 0, 1))


@face('cloud_watch', '看雲飄')
def _(p, t):
    L = p.L; u = t; gx = -2 + 4 * (.5 - .5 * cos(2 * pi * u))
    for x in (L.l, L.r):
        p.soft_eye(x, blink(t, .55, .05), gx * .8, -1.6)
    p.smile(7, 2.5, 8)
    cx = L.m - 14 + 28 * (.5 - .5 * cos(2 * pi * u))
    p.cloudlet(cx, L.y - 15, 1.2, .95, CLOUD); p.cloudlet(cx, L.y - 15, 1.2, .5, CLOUD_EDGE)
    p.cloudlet(cx, L.y - 15.4, 1.05, 1, CLOUD)


# ---------------------------------------------------------------- the time of day and the things you do
@face('morning', '早安伸懶腰')
def _(p, t):
    L = p.L; wake = ramp(t, .1, .45); yawn = bump(t, .05, .4); glad = ramp(t, .5, .65) * (1 - ramp(t, .9, .99))
    if glad > .3:
        for x in (L.l, L.r):
            p.arc_eye(x, 0)
        p.smile(6, 4.5, 6.5)
        p.sparkle(L.r + 10, L.y - 9, .5 + 2 * glad, GOLD, glad)
    else:
        for x in (L.l, L.r):
            p.soft_eye(x, .1 + .9 * wake * (1 - ramp(t, .85, .99)))
        p.o_mouth(1.3 + 1.6 * yawn, 1 + 2.6 * yawn, 9)


@face('hungry', '肚子餓')
def _(p, t):
    L = p.L
    for x in (L.l, L.r):
        p.soft_eye(x, 1, 1.2, -1.4)
    p.smile(7, 2.5, 7.5)
    lick = bump(t, .3, .7)
    p.oval(L.r - 6.5 + 1.2 * lick, L.y + 9 - .4 * lick, 1.1 * lick + .1, .8 * lick + .1, PINK, ramp(lick, .05, .2))
    x = L.r + 10; y = L.y - 13 + .8 * sin(2 * pi * t)
    p.fill([('M', x, y - 3.6), ('Q', x + 4.2, y + 2.6, x, y + 2.6), ('Q', x - 4.2, y + 2.6, x, y - 3.6), ('Z',)], FOOD)
    p.fill([('M', x - 2.6, y + .4), ('L', x + 2.6, y + .4), ('L', x + 2.4, y + 2.6), ('L', x - 2.4, y + 2.6), ('Z',)], INK)
    p.oval(L.m + 10, L.y - 6, .8, .8, MIST, .8); p.oval(L.m + 7, L.y - 3, .5, .5, MIST, .8)


@face('munch', '吃東西')
def _(p, t):
    L = p.L; c = .5 + .5 * sin(8 * pi * t)
    for x in (L.l, L.r):
        p.arc_eye(x, -.4 * c)
    p.fill([('M', L.m - 3.4, L.y + 7.5), ('Q', L.m, L.y + 7.5 + 4 * c, L.m + 3.4, L.y + 7.5), ('Q', L.m, L.y + 6.5, L.m - 3.4, L.y + 7.5), ('Z',)], INK)
    for x in (L.l - 4, L.r + 4):
        p.oval(x, L.y + 6.5, 2.8 + .6 * c, 2 + .5 * c, BLUSH, .7)
    for i in range(3):
        u = (t * 2 + i / 3) % 1; p.oval(L.m - 5 + 5 * i, L.y + 11 + 6 * u, .5, .5, FOOD_EDGE, bump(u, 0, 1))


@face('tickle', '好癢')
def _(p, t):
    L = p.L; j = sin(12 * pi * t) * 1.1
    p.squeeze(L.l, False, j * .5); p.squeeze(L.r, True, j * .5)
    p.open_mouth(4.5 + j * .3, 9 + 1.5 * sin(12 * pi * t), 5)
    p.blush(.8)
    for i, dx in enumerate((-17, 17)):
        p.drop(L.m + dx, L.y - 4 + 2 * sin(2 * pi * t + i), .8, TEAR, .8)


@face('dizzy', '轉到頭暈')
def _(p, t):
    L = p.L
    for i, x in enumerate((L.l, L.r)):
        p.spiral(x, L.y, 4 * pi * t * (1 if i else -1))
    p.wavy(9, .7, 2 * pi * t)
    for i in range(3):
        ang = 2 * pi * (t + i / 3); p.star(L.m + 14 * cos(ang), L.y - 14 + 3 * sin(ang), 1.3, 0, GOLD)


@face('play_ball', '玩球')
def _(p, t):
    L = p.L; bx = L.m + 14 * sin(2 * pi * t); by = L.y - 10 - 6 * abs(sin(2 * pi * t))
    gx = 1.6 * sin(2 * pi * t); gy = -1.2 - .6 * abs(sin(2 * pi * t))
    for x in (L.l, L.r):
        p.soft_eye(x, 1, gx, gy)
    p.open_mouth(6, 7, 6, True, 2)
    p.oval(bx, by, 2.6, 2.6, 0xFFFF8A65); p.line([('M', bx - 2.6, by), ('Q', bx, by + 1.6, bx + 2.6, by)], .9, SHINE)


def frame(key, lay, t):
    """The shapes of face [key] at loop position [t] for layout [lay]."""
    p = Pen(lay); FACES[key][1](p, t % 1.0); return p.p


def bounds(prims):
    xs, ys = [], []
    for pr in prims:
        kind = pr[0]
        if kind in ('o', 'os'):
            _, x, y, rx, ry = pr[:5]; w = pr[6] / 2 if kind == 'os' else 0
            if (pr[5] >> 24) == 0:
                continue
            xs += [x - rx - w, x + rx + w]; ys += [y - ry - w, y + ry + w]
        else:
            if (pr[2] >> 24) == 0:
                continue
            w = pr[3] / 2 if kind == 's' else 0
            for c in pr[1]:
                v = c[1:]
                for i in range(0, len(v), 2):
                    xs += [v[i] - w, v[i] + w]; ys += [v[i + 1] - w, v[i + 1] + w]
    return (min(xs), min(ys), max(xs), max(ys)) if xs else None

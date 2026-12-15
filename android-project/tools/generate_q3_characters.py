#!/usr/bin/env python3
"""thinn-khì Q characters, third generation (r89).

Soft, glossy little weather friends with big shiny eyes, rosy cheeks and stubby arms, dressed for
the weather (an umbrella in the rain, a scarf when it is cold, sunglasses when it is hot, a
nightcap at night, a mask when the air is bad). Every character idles forever and has several
tap reactions (hop, spin, hearts, laugh, wave, shy) that the widget plays when it is touched.

The drawings themselves live in tools/q3_art/<kind>_<palette>.svg (the approved design, 2026-12-15).
This script names their moving parts, adds the animations and writes them three ways:
  res/drawable/q3_<kind>_<palette>.xml              – still VectorDrawable (pictures, tiny sizes)
  res/drawable/q3_<kind>_<palette>_anim.xml         – idle AnimatedVectorDrawable, loops forever
  res/drawable/q3_<kind>_<palette>_<reaction>.xml   – one tap reaction, plays once (under 2 s)
  res/layout/q3_<kind>_<palette>_<anim|reaction>.xml – widget hosts (a ProgressBar runs the animation)
  app/.../widgets/Q3Resources.kt                    – lookup table for the widget code
  --preview DIR                                     – SVGs, for design reviews

Run: python3 tools/generate_q3_characters.py [--preview OUT_DIR]
"""
import math
import os
import re
import sys
from xml.etree import ElementTree as ET

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
DRAWABLE = os.path.join(ROOT, 'app', 'src', 'main', 'res', 'drawable')
KINDS = ['sun', 'sun_hot', 'moon', 'cloud', 'cloud_cold', 'partly_day', 'partly_night', 'rain', 'storm', 'snow', 'fog',
         'sun_mask', 'cloud_mask']
REACTIONS = ['hop', 'spin', 'hearts', 'laugh', 'wave', 'shy']
PALETTES = {
    'light': dict(cloud=('#FFFFFF', '#D3DFEE'), cloud_line='#AFC0D6', storm=('#B5BFCE', '#77849A'), face='#263043', ground='#1D2A3D', flake='#8EC3F3'),
    'dark': dict(cloud=('#FFFFFF', '#DCE5F0'), cloud_line='#C3CFDD', storm=('#C9D1DC', '#8B97AA'), face='#263043', ground='#000000', flake='#FFFFFF'),
}
SUN = ('#FFE57A', '#FFB020')
MOON = ('#FFF0B8', '#FFC94A')
BLUSH = '#FF7E9A'
RAIN = ('#8BD0FF', '#2F8CF0')
CORAL = ('#FF8A80', '#F0506E')


# ── scene graph ──────────────────────────────────────────────────────────────

class Grad:
    def __init__(self, kind, coords, stops):
        self.kind, self.coords, self.stops = kind, coords, stops


def lin(x1, y1, x2, y2, *stops):
    return Grad('linear', (x1, y1, x2, y2), [(i / (len(stops) - 1), c) for i, c in enumerate(stops)])


def rad(cx, cy, r, *stops):
    return Grad('radial', (cx, cy, r), [(i / (len(stops) - 1), c) for i, c in enumerate(stops)])


class Path:
    def __init__(self, d, fill=None, stroke=None, width=0, alpha=1.0, name=None):
        self.d, self.fill, self.stroke, self.width, self.alpha, self.name = d, fill, stroke, width, alpha, name


class Group:
    def __init__(self, children, name=None, px=50, py=50, tx=0, ty=0, rot=0, sx=1, sy=1):
        self.children, self.name = children, name
        self.px, self.py, self.tx, self.ty, self.rot, self.sx, self.sy = px, py, tx, ty, rot, sx, sy


class Anim:
    def __init__(self, target, prop, frames, ms, offset=0, linear=False, repeat=True):
        self.target, self.prop, self.frames, self.ms, self.offset, self.linear, self.repeat = target, prop, frames, ms, offset, linear, repeat


def circle(cx, cy, r):
    return f'M{cx - r:.2f},{cy:.2f}a{r:.2f},{r:.2f} 0 1,0 {2 * r:.2f},0a{r:.2f},{r:.2f} 0 1,0 {-2 * r:.2f},0Z'


def ellipse(cx, cy, rx, ry):
    return f'M{cx - rx:.2f},{cy:.2f}a{rx:.2f},{ry:.2f} 0 1,0 {2 * rx:.2f},0a{rx:.2f},{ry:.2f} 0 1,0 {-2 * rx:.2f},0Z'


def rrect(x, y, w, h, r):
    return (f'M{x + r:.2f},{y:.2f}H{x + w - r:.2f}A{r:.2f},{r:.2f} 0 0,1 {x + w:.2f},{y + r:.2f}V{y + h - r:.2f}'
            f'A{r:.2f},{r:.2f} 0 0,1 {x + w - r:.2f},{y + h:.2f}H{x + r:.2f}A{r:.2f},{r:.2f} 0 0,1 {x:.2f},{y + h - r:.2f}'
            f'V{y + r:.2f}A{r:.2f},{r:.2f} 0 0,1 {x + r:.2f},{y:.2f}Z')


def heart(cx, cy, s):
    return (f'M{cx:.2f},{cy + 3.2 * s:.2f}C{cx - 4.6 * s:.2f},{cy:.2f} {cx - 4.4 * s:.2f},{cy - 3.8 * s:.2f} {cx - 1.8 * s:.2f},{cy - 3.6 * s:.2f}'
            f'C{cx - .7 * s:.2f},{cy - 3.5 * s:.2f} {cx:.2f},{cy - 2.6 * s:.2f} {cx:.2f},{cy - 1.9 * s:.2f}'
            f'C{cx:.2f},{cy - 2.6 * s:.2f} {cx + .7 * s:.2f},{cy - 3.5 * s:.2f} {cx + 1.8 * s:.2f},{cy - 3.6 * s:.2f}'
            f'C{cx + 4.4 * s:.2f},{cy - 3.8 * s:.2f} {cx + 4.6 * s:.2f},{cy:.2f} {cx:.2f},{cy + 3.2 * s:.2f}Z')


def sparkle(cx, cy, r):
    k = .22
    return (f'M{cx:.2f},{cy - r:.2f}Q{cx + r * k:.2f},{cy - r * k:.2f} {cx + r:.2f},{cy:.2f}Q{cx + r * k:.2f},{cy + r * k:.2f} {cx:.2f},{cy + r:.2f}'
            f'Q{cx - r * k:.2f},{cy + r * k:.2f} {cx - r:.2f},{cy:.2f}Q{cx - r * k:.2f},{cy - r * k:.2f} {cx:.2f},{cy - r:.2f}Z')



# ── the approved drawings, read back from SVG ────────────────────────────────

ART = os.path.join(os.path.dirname(os.path.abspath(__file__)), 'q3_art')
_NS = '{http://www.w3.org/2000/svg}'
_TF = re.compile(r'translate\(([-\d.e]+),([-\d.e]+)\) translate\(([-\d.e]+),([-\d.e]+)\) rotate\(([-\d.e]+)\) scale\(([-\d.e]+),([-\d.e]+)\)')


def _num(v):
    f = float(v)
    return round(f, 3)


def load_art(kind, pal):
    tree = ET.parse(os.path.join(ART, f'{kind}_{pal}.svg')).getroot()
    grads = {}
    for g in tree.iter():
        if g.tag in (_NS + 'linearGradient', _NS + 'radialGradient'):
            stops = []
            for s in g:
                c, o = s.get('stop-color'), s.get('stop-opacity')
                stops.append((float(s.get('offset')), c if o is None or float(o) >= .999 else f'#{round(float(o) * 255):02X}{c[1:]}'))
            if 'linear' in g.tag:
                grads[g.get('id')] = Grad('linear', tuple(_num(g.get(k)) for k in ('x1', 'y1', 'x2', 'y2')), stops)
            else:
                grads[g.get('id')] = Grad('radial', tuple(_num(g.get(k)) for k in ('cx', 'cy', 'r')), stops)

    def node(e):
        if e.tag == _NS + 'g':
            tx, ty, px, py, rot, sx, sy = (float(x) for x in _TF.search(e.get('transform')).groups())
            return Group([node(c) for c in e], px=_num(px), py=_num(py), tx=tx, ty=ty, rot=_num(rot), sx=_num(sx), sy=_num(sy))
        fill = e.get('fill')
        fill = None if fill == 'none' else grads[fill[5:-1]] if fill.startswith('url(') else fill
        stroke = e.get('stroke')
        alpha = float(e.get('stroke-opacity') if stroke else e.get('fill-opacity') or 1)
        return Path(e.get('d'), fill=fill, stroke=stroke, width=_num(e.get('stroke-width') or 0), alpha=round(alpha, 3))

    return node([c for c in tree if c.tag == _NS + 'g'][0])


def _is_cheek(n):
    return isinstance(n, Path) and isinstance(n.fill, Grad) and n.fill.kind == 'radial' and n.fill.stops[0][1].upper().endswith('FF7E9A')


def _name_body(body, prefix):
    """Names the parts every character shares: arms, eyes (+ the hidden ^ ^ laugh eyes), cheeks, glow, rays."""
    body.name = prefix
    kids = body.children
    arms = [c for c in kids if isinstance(c, Group) and c.rot != 0]
    for arm, nm in zip(arms, ('armL', 'armR')):
        arm.name = nm
    cheeks = [c for c in kids if _is_cheek(c)]
    for c, nm in zip(cheeks, ('cheekL', 'cheekR')):
        c.name = nm
    for i, c in enumerate(kids):
        nxt = kids[i + 1:i + 3]
        if (isinstance(c, Group) and len(nxt) == 2 and all(isinstance(x, Path) and x.stroke and x.alpha == 0 for x in nxt)):
            c.name = 'eyes'
            nxt[0].name, nxt[1].name = 'happyL', 'happyR'
        elif isinstance(c, Group) and len(c.children) == 12 and c.rot == 0:
            c.name = prefix + 'Rays'
        elif isinstance(c, Group) and len(c.children) == 1 and isinstance(c.children[0], Path) and c.children[0].fill == '#FFFFFF':
            c.name = prefix + 'Pompom'
        elif isinstance(c, Group) and c.children and isinstance(c.children[0].fill if isinstance(c.children[0], Path) else None, Grad) \
                and c.children[0].fill.stops[0][1].upper().startswith('#FF6B'):
            c.name = 'scarfTail'
    if isinstance(kids[0], Path) and isinstance(kids[0].fill, Grad) and kids[0].fill.kind == 'radial' and len(kids[0].fill.stops[0][1]) == 9:
        kids[0].name = prefix + 'Glow'


def blink(ms=4200, offset=0):
    return Anim('eyes', 'scaleY', [(0, 1), (.9, 1), (.94, .1), (.98, 1), (1, 1)], ms, offset)


def falling(i, ms, offset, dy=(-4, 10)):
    fade = [(0, 0), (.15, 1), (.7, 1), (1, 0)]
    return [Anim(f'fall{i}', 'translateY', [(0, dy[0]), (1, dy[1])], ms, offset, linear=True), Anim(f'drop{i}', 'fillAlpha', fade, ms, offset)]


def build(kind, pal, reaction=None):
    """(root, idle animations, reaction animations)."""
    root = load_art(kind, pal)
    root.name = 'root'
    shadow, actor = root.children
    shadow.name, actor.name = 'shadow', 'actor'
    turn = actor.children[0]
    turn.name = 'turn'
    body, extra = turn.children[0], turn.children[1:]
    _name_body(body, 'body')
    anims = []
    if kind in ('sun', 'sun_hot', 'sun_mask'):
        hot = kind == 'sun_hot'
        anims += [Anim('bodyRays', 'rotation', [(0, 0), (1, 360)], 7000 if hot else 16000, linear=True),
                  Anim('bodyGlow', 'fillAlpha', [(0, 1), (.5, .55), (1, 1)], 2600),
                  Anim('body', 'translateY', [(0, 0), (.5, -2), (1, 0)], 2600)]
        if hot:
            extra[0].name, extra[0].children[0].name = 'sweatG', 'sweat'
            anims += [Anim('sweatG', 'translateY', [(0, -2), (1, 8)], 1800, linear=True), Anim('sweat', 'fillAlpha', [(0, 0), (.2, 1), (.8, 1), (1, 0)], 1800)]
        else:
            anims.append(blink())
    elif kind == 'moon':
        stars = [n for n in extra if isinstance(n, Path)]
        for i, s in enumerate(stars):
            s.name = f'star{i}'
            anims.append(Anim(f'star{i}', 'fillAlpha', [(0, 1), (.5, .2), (1, 1)], 2200 + 400 * i, 700 * i))
        zz = [n for n in extra if isinstance(n, Group)][0]
        zz.name, zz.children[0].name = 'zzG', 'zz'
        anims += [Anim('body', 'translateY', [(0, 0), (.5, -1.6), (1, 0)], 3600), Anim('body', 'rotation', [(0, -2), (.5, 2), (1, -2)], 5200),
                  Anim('bodyGlow', 'fillAlpha', [(0, 1), (.5, .5), (1, 1)], 3600),
                  Anim('zzG', 'translateY', [(0, 2), (1, -9)], 2600, linear=True), Anim('zz', 'strokeAlpha', [(0, 0), (.25, 1), (.75, 1), (1, 0)], 2600),
                  Anim('bodyPompom', 'rotation', [(0, -10), (.5, 10), (1, -10)], 3600)]
    elif kind in ('cloud', 'cloud_cold', 'cloud_mask'):
        if kind == 'cloud_cold':
            anims += [Anim('body', 'translateX', [(0, 0), (.25, -.7), (.5, .7), (.75, -.7), (1, 0)], 420), Anim('scarfTail', 'rotation', [(0, -6), (.5, 8), (1, -6)], 1400)]
        else:
            anims += [Anim('body', 'translateX', [(0, -1.4), (.5, 1.4), (1, -1.4)], 6000)]
        anims += [Anim('body', 'translateY', [(0, 0), (.5, -2), (1, 0)], 3000), blink(),
                  Anim('armR', 'rotation', [(0, -20), (.5, -34), (1, -20)], 3000), Anim('armL', 'rotation', [(0, 200), (.5, 214), (1, 200)], 3000)]
    elif kind in ('partly_day', 'partly_night'):
        day = kind == 'partly_day'
        _name_body(extra[0], 'back')
        if day:
            anims += [Anim('backRays', 'rotation', [(0, 0), (1, 360)], 16000, linear=True), Anim('backGlow', 'fillAlpha', [(0, 1), (.5, .55), (1, 1)], 3400)]
        else:
            anims += [Anim('backPompom', 'rotation', [(0, -10), (.5, 10), (1, -10)], 3600), Anim('backGlow', 'fillAlpha', [(0, 1), (.5, .5), (1, 1)], 3600)]
        anims += [Anim('back', 'translateY', [(0, 0), (.5, -2.4), (1, 0)], 3400), Anim('body', 'translateX', [(0, 0), (.5, -2), (1, 0)], 5200),
                  Anim('armR', 'rotation', [(0, -20), (.5, -36), (1, -20)], 2600)]
        if day:
            anims.append(blink(4600, 800))
    elif kind == 'rain':
        extra[0].name = 'umbrella'
        for i, g in enumerate(extra[1:]):
            g.name, g.children[0].name = f'fall{i}', f'drop{i}'
            anims += falling(i, 950, i * 320)
        anims += [Anim('umbrella', 'rotation', [(0, 8), (.5, 16), (1, 8)], 2400), Anim('body', 'translateY', [(0, 0), (.5, -1.5), (1, 0)], 2400), blink(3800),
                  Anim('armR', 'rotation', [(0, -60), (.5, -66), (1, -60)], 2400)]
    elif kind == 'storm':
        extra[0].name = 'bolt'
        for i, g in enumerate(extra[1:]):
            g.name, g.children[0].name = f'fall{i}', f'drop{i}'
            anims += falling(i, 800, i * 400, (-3, 11))
        anims += [Anim('bolt', 'fillAlpha', [(0, 1), (.6, 1), (.64, .1), (.68, 1), (.72, .2), (.76, 1), (1, 1)], 2600),
                  Anim('body', 'translateX', [(0, 0), (.6, 0), (.63, -1.5), (.66, 1.5), (.69, -1.5), (.72, 0), (1, 0)], 2600), blink(3000),
                  Anim('armR', 'rotation', [(0, -55), (.5, -67), (1, -55)], 900), Anim('armL', 'rotation', [(0, 235), (.5, 247), (1, 235)], 900)]
    elif kind == 'snow':
        for i, (g, ms) in enumerate(zip(extra, (2600, 3000, 2400))):
            g.name = f'fall{i}'
            g.children = [Group(g.children, name=f'flake{i}', px=g.px, py=g.py)]
            anims += [Anim(f'fall{i}', 'translateY', [(0, -6), (1, 6)], ms, i * 700, linear=True), Anim(f'flake{i}', 'rotation', [(0, 0), (1, 180)], ms, i * 700, linear=True)]
        anims += [Anim('body', 'translateY', [(0, 0), (.5, -2), (1, 0)], 2800), Anim('scarfTail', 'rotation', [(0, -6), (.5, 10), (1, -6)], 2200), blink(),
                  Anim('armR', 'rotation', [(0, -20), (.5, -34), (1, -20)], 2800)]
    elif kind == 'fog':
        for i, g in enumerate(extra):
            g.name = f'mist{i}'
            anims.append(Anim(f'mist{i}', 'translateX', [(0, 0), (.5, 5 if i % 2 == 0 else -5), (1, 0)], 4200 + i * 700))
        anims += [Anim('body', 'translateY', [(0, 0), (.5, -1.4), (1, 0)], 3800)]
    else:
        raise ValueError(kind)
    names = {n.name for n in walk_nodes(root) if n.name}
    missing = {a.target for a in anims} - names
    assert not missing, (kind, pal, missing)
    react = []
    if reaction:
        turn.children += reaction_parts(reaction)
        react = reaction_anims(reaction, root)
        missing = {a.target for a in react} - {n.name for n in walk_nodes(root) if n.name}
        assert not missing, (kind, pal, reaction, missing)
    return root, anims, react


def reaction_parts(reaction):
    if reaction == 'hearts':
        return [Group([Path(heart(x, y, s), fill=lin(x, y - 4, x, y + 4, '#FF9AB0', '#FF4D7A'), alpha=0, name=f'heart{i}')], name=f'heartG{i}', px=x, py=y)
                for i, (x, y, s) in enumerate(((28, 30, 1.6), (72, 22, 2.1), (52, 14, 1.3)))]
    if reaction in ('wave', 'spin'):
        return [Path(sparkle(84, 28, 5), fill='#FFD24D', alpha=0, name='hi1'), Path(sparkle(16, 36, 3.6), fill='#FFD24D', alpha=0, name='hi2')]
    if reaction == 'shy':
        return [Path(heart(80, 26, 1.2), fill='#FF6F91', alpha=0, name='hi1')]
    return []


def has(root, name):
    return any(getattr(n, 'name', None) == name for n in walk_nodes(root))


def reaction_anims(reaction, root):
    once = dict(repeat=False)
    if reaction == 'hop':
        return [Anim('actor', 'translateY', [(0, 0), (.15, 2), (.4, -11), (.65, 0), (.75, 1.5), (.85, -3), (1, 0)], 1400, **once),
                Anim('actor', 'scaleY', [(0, 1), (.15, .85), (.3, 1.1), (.65, .9), (.78, 1.04), (1, 1)], 1400, **once),
                Anim('actor', 'scaleX', [(0, 1), (.15, 1.12), (.3, .92), (.65, 1.1), (.78, .97), (1, 1)], 1400, **once),
                Anim('shadow', 'scaleX', [(0, 1), (.4, .6), (.65, 1), (.85, .85), (1, 1)], 1400, **once)]
    if reaction == 'spin':
        return [Anim('turn', 'rotation', [(0, 0), (.2, -10), (.75, 360), (1, 360)], 1500, **once),
                Anim('actor', 'translateY', [(0, 0), (.2, 2), (.5, -12), (.8, 0), (1, 0)], 1500, **once),
                Anim('hi1', 'fillAlpha', [(0, 0), (.6, 0), (.75, 1), (1, 0)], 1500, **once),
                Anim('hi2', 'fillAlpha', [(0, 0), (.65, 0), (.8, 1), (1, 0)], 1500, **once)]
    if reaction == 'hearts':
        out = [Anim('actor', 'scaleX', [(0, 1), (.15, 1.08), (.3, 1), (1, 1)], 1800, **once),
               Anim('actor', 'scaleY', [(0, 1), (.15, 1.08), (.3, 1), (1, 1)], 1800, **once)]
        if has(root, 'cheekL'):
            out += [Anim(c, 'fillAlpha', [(0, .75), (.2, 1), (.8, 1), (1, .75)], 1800, **once) for c in ('cheekL', 'cheekR')]
        for i in range(3):
            out += [Anim(f'heartG{i}', 'translateY', [(0, 6), (1, -16)], 1600, i * 180, **once),
                    Anim(f'heart{i}', 'fillAlpha', [(0, 0), (.2, 1), (.7, 1), (1, 0)], 1600, i * 180, **once),
                    Anim(f'heartG{i}', 'scaleX', [(0, .4), (.3, 1.15), (.5, 1), (1, 1)], 1600, i * 180, **once),
                    Anim(f'heartG{i}', 'scaleY', [(0, .4), (.3, 1.15), (.5, 1), (1, 1)], 1600, i * 180, **once)]
        return out
    if reaction == 'laugh':
        out = [Anim('turn', 'rotation', [(0, 0), (.1, -6), (.2, 6), (.3, -6), (.4, 6), (.5, -5), (.6, 5), (.75, 0), (1, 0)], 1600, **once),
               Anim('actor', 'translateY', [(0, 0), (.15, -3), (.3, 0), (.45, -3), (.6, 0), (1, 0)], 1600, **once)]
        if has(root, 'happyL'):
            out += [Anim('eyes', 'scaleY', [(0, 1), (.08, 0), (.85, 0), (1, 1)], 1600, **once)]
            out += [Anim(h, 'strokeAlpha', [(0, 0), (.08, 1), (.85, 1), (1, 0)], 1600, **once) for h in ('happyL', 'happyR')]
        return out
    if reaction == 'wave':
        out = [Anim('hi1', 'fillAlpha', [(0, 0), (.2, 1), (.8, 1), (1, 0)], 1600, **once),
               Anim('hi2', 'fillAlpha', [(0, 0), (.35, 1), (.85, 1), (1, 0)], 1600, **once),
               Anim('turn', 'rotation', [(0, 0), (.2, -5), (.8, -5), (1, 0)], 1600, **once)]
        arm = next((n for n in walk_nodes(root) if getattr(n, 'name', None) == 'armR'), None)
        if arm:
            r0 = arm.rot
            out.append(Anim('armR', 'rotation', [(0, r0), (.1, r0 - 55), (.25, r0 - 20), (.4, r0 - 58), (.55, r0 - 20), (.7, r0 - 55), (.85, r0 - 20), (1, r0)], 1600, **once))
        return out
    if reaction == 'shy':
        out = [Anim('turn', 'rotation', [(0, 0), (.2, 8), (.8, 8), (1, 0)], 1600, **once),
               Anim('actor', 'scaleX', [(0, 1), (.2, .94), (.8, .94), (1, 1)], 1600, **once),
               Anim('hi1', 'fillAlpha', [(0, 0), (.25, 1), (.8, 1), (1, 0)], 1600, **once)]
        if has(root, 'cheekL'):
            out += [Anim(c, 'fillAlpha', [(0, .75), (.2, 1), (.85, 1), (1, .75)], 1600, **once) for c in ('cheekL', 'cheekR')]
            out.append(Anim('eyes', 'scaleY', [(0, 1), (.15, .35), (.8, .35), (1, 1)], 1600, **once))
        return out
    raise ValueError(reaction)


def walk_nodes(n):
    yield n
    if isinstance(n, Group):
        for c in n.children:
            yield from walk_nodes(c)


# ── writers: Android ─────────────────────────────────────────────────────────

def gradient_xml(g):
    if g.kind == 'linear':
        x1, y1, x2, y2 = g.coords
        head = f'<gradient android:type="linear" android:startX="{x1:.2f}" android:startY="{y1:.2f}" android:endX="{x2:.2f}" android:endY="{y2:.2f}">'
    else:
        cx, cy, r = g.coords
        head = f'<gradient android:type="radial" android:centerX="{cx:.2f}" android:centerY="{cy:.2f}" android:gradientRadius="{r:.2f}">'
    return head + ''.join(f'<item android:offset="{o:.3f}" android:color="{c}"/>' for o, c in g.stops) + '</gradient>'


def android_vector(root, ind='', names=True, header=True):
    out = []

    def walk(n, ind):
        if isinstance(n, Group):
            attrs = [f'android:name="{n.name}"'] if names and n.name else []
            attrs += [f'android:pivotX="{n.px:.2f}"', f'android:pivotY="{n.py:.2f}"']
            for k, v, dflt in (('translateX', n.tx, 0), ('translateY', n.ty, 0), ('rotation', n.rot, 0), ('scaleX', n.sx, 1), ('scaleY', n.sy, 1)):
                if v != dflt: attrs.append(f'android:{k}="{v}"')
            out.append(f'{ind}<group {" ".join(attrs)}>')
            for c in n.children: walk(c, ind + ' ')
            out.append(f'{ind}</group>')
            return
        a = ([f'android:name="{n.name}"'] if names and n.name else []) + [f'android:pathData="{n.d}"']
        inner = ''
        if isinstance(n.fill, Grad):
            inner = f'<aapt:attr name="android:fillColor">{gradient_xml(n.fill)}</aapt:attr>'
        elif n.fill:
            a.append(f'android:fillColor="{n.fill}"')
        if n.fill and n.alpha < 1: a.append(f'android:fillAlpha="{n.alpha:.2f}"')
        if n.stroke:
            a += [f'android:strokeColor="{n.stroke}"', f'android:strokeWidth="{n.width:.2f}"', 'android:strokeLineCap="round"', 'android:strokeLineJoin="round"']
            if n.alpha < 1: a.append(f'android:strokeAlpha="{n.alpha:.2f}"')
        out.append(f'{ind}<path {" ".join(a)}>{inner}</path>' if inner else f'{ind}<path {" ".join(a)}/>')
    walk(root, ind + ' ')
    ns = ' xmlns:android="http://schemas.android.com/apk/res/android" xmlns:aapt="http://schemas.android.com/aapt"' if header else ''
    return (f'{ind}<vector{ns} android:width="100dp" android:height="100dp" android:viewportWidth="100" android:viewportHeight="100">\n'
            + '\n'.join(out) + f'\n{ind}</vector>')


def android_avd(root, anims):
    body = android_vector(root, '  ', header=False)
    by_target = {}
    for a in anims: by_target.setdefault(a.target, []).append(a)
    targets = []
    for t, items in by_target.items():
        objs = []
        for a in items:
            kfs = ''.join(f'<keyframe android:fraction="{f}" android:value="{v}"/>' for f, v in a.frames)
            interp = '@android:anim/linear_interpolator' if a.linear else '@android:interpolator/fast_out_slow_in'
            rep = ' android:repeatCount="infinite"' if a.repeat else ''
            objs.append(f'    <objectAnimator android:duration="{a.ms}" android:startOffset="{a.offset}"{rep} android:interpolator="{interp}">'
                        f'<propertyValuesHolder android:propertyName="{a.prop}" android:valueType="floatType">{kfs}</propertyValuesHolder></objectAnimator>')
        targets.append(f' <target android:name="{t}">\n  <aapt:attr name="android:animation">\n   <set android:ordering="together">\n'
                       + '\n'.join(objs) + '\n   </set>\n  </aapt:attr>\n </target>')
    return ('<?xml version="1.0" encoding="utf-8"?>\n<!-- Generated by tools/generate_q3_characters.py; do not edit. -->\n'
            '<animated-vector xmlns:android="http://schemas.android.com/apk/res/android" xmlns:aapt="http://schemas.android.com/aapt">\n'
            ' <aapt:attr name="android:drawable">\n' + body + '\n </aapt:attr>\n' + '\n'.join(targets) + '\n</animated-vector>\n')


# ── writers: SVG previews, animations evaluated at a moment ─────────────────

def value_at(a, t_ms):
    t = t_ms - a.offset
    if t < 0:
        return a.frames[0][1]
    f = (t % a.ms) / a.ms if a.repeat else min(1.0, t / a.ms)
    for (f0, v0), (f1, v1) in zip(a.frames, a.frames[1:]):
        if f0 <= f <= f1:
            k = 0 if f1 == f0 else (f - f0) / (f1 - f0)
            if not a.linear: k = .5 - .5 * math.cos(math.pi * k)
            return v0 + (v1 - v0) * k
    return a.frames[-1][1]


def svg(root, anims=(), t_ms=0):
    state = {}
    for a in anims:
        state.setdefault(a.target, {})[a.prop] = value_at(a, t_ms)
    defs, out = [], []

    def paint(g):
        gid = f'g{len(defs)}'
        if g.kind == 'linear':
            x1, y1, x2, y2 = g.coords
            head, tail = f'<linearGradient id="{gid}" gradientUnits="userSpaceOnUse" x1="{x1}" y1="{y1}" x2="{x2}" y2="{y2}">', '</linearGradient>'
        else:
            cx, cy, r = g.coords
            head, tail = f'<radialGradient id="{gid}" gradientUnits="userSpaceOnUse" cx="{cx}" cy="{cy}" r="{r}">', '</radialGradient>'
        stops = ''.join(f'<stop offset="{o}" stop-color="#{c[3:]}" stop-opacity="{int(c[1:3], 16) / 255:.3f}"/>' if len(c) == 9
                        else f'<stop offset="{o}" stop-color="{c}"/>' for o, c in g.stops)
        defs.append(head + stops + tail)
        return f'url(#{gid})'

    def walk(n):
        st = state.get(n.name, {}) if n.name else {}
        if isinstance(n, Group):
            tx, ty = st.get('translateX', n.tx), st.get('translateY', n.ty)
            rot, sx, sy = st.get('rotation', n.rot), st.get('scaleX', n.sx), st.get('scaleY', n.sy)
            out.append(f'<g transform="translate({tx},{ty}) translate({n.px},{n.py}) rotate({rot}) scale({sx},{sy}) translate({-n.px},{-n.py})">')
            for c in n.children: walk(c)
            out.append('</g>')
            return
        fa, sa = st.get('fillAlpha', n.alpha), st.get('strokeAlpha', n.alpha)
        a = f'd="{n.d}" '
        a += (f'fill="{paint(n.fill) if isinstance(n.fill, Grad) else n.fill}" fill-opacity="{fa:.3f}" ' if n.fill else 'fill="none" ')
        if n.stroke:
            a += f'stroke="{n.stroke}" stroke-opacity="{sa:.3f}" stroke-width="{n.width}" stroke-linecap="round" stroke-linejoin="round"'
        out.append(f'<path {a}/>')
    walk(root)
    return ('<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 100 100" width="100" height="100"><defs>' + ''.join(defs) + '</defs>'
            + ''.join(out) + '</svg>')


LAYOUT = os.path.join(ROOT, 'app', 'src', 'main', 'res', 'layout')
KOTLIN = os.path.join(ROOT, 'app', 'src', 'main', 'java', 'io', 'atmos', 'weather', 'widgets', 'Q3Resources.kt')


def layout_xml(drawable, bubble):
    """A ProgressBar whose indeterminate drawable is the animation: the launcher starts it and keeps it
    running by itself, so the character moves even while the app sleeps. A reaction adds a reply bubble."""
    say = ('\n <TextView android:id="@+id/q3_say" android:layout_width="wrap_content" android:layout_height="wrap_content" '
           'android:layout_gravity="top|center_horizontal" android:background="@drawable/widget_buddy_bubble" android:paddingStart="8dp" '
           'android:paddingEnd="8dp" android:paddingTop="2dp" android:paddingBottom="2dp" android:maxLines="1" android:ellipsize="end" '
           'android:textColor="#FF2B2F38" android:textSize="11sp" android:textStyle="bold" android:visibility="gone"/>') if bubble else ''
    return ('<?xml version="1.0" encoding="utf-8"?>\n<!-- Generated by tools/generate_q3_characters.py; do not edit. -->\n'
            '<FrameLayout xmlns:android="http://schemas.android.com/apk/res/android" android:id="@+id/q3_root" android:layout_width="match_parent" '
            'android:layout_height="match_parent" android:clipChildren="false" android:clipToPadding="false">\n'
            f' <ProgressBar android:id="@+id/q3_actor" android:layout_width="match_parent" android:layout_height="match_parent" '
            f'android:indeterminate="true" android:indeterminateOnly="true" android:indeterminateDrawable="@drawable/{drawable}" '
            f'android:minWidth="0dp" android:minHeight="0dp" android:maxWidth="4000dp" android:maxHeight="4000dp" '
            f'android:importantForAccessibility="no"/>{say}\n</FrameLayout>\n')


def write_kotlin():
    rows = []
    for pal in PALETTES:
        for k in KINDS:
            rx = ', '.join(f'R.layout.q3_{k}_{pal}_{r}' for r in REACTIONS)
            rd = ', '.join(f'R.drawable.q3_{k}_{pal}_{r}' for r in REACTIONS)
            rows.append(f'        Entry(R.drawable.q3_{k}_{pal}, R.drawable.q3_{k}_{pal}_anim, R.layout.q3_{k}_{pal}_anim, intArrayOf({rx}), intArrayOf({rd})),')
    with open(KOTLIN, 'w') as f:
        f.write(f"""package io.atmos.weather.widgets

import io.atmos.weather.R

// Generated by tools/generate_q3_characters.py; do not edit.
/** The Q characters: still picture, idle animation host and tap-reaction hosts, per kind and card palette. */
internal object Q3Resources {{
    enum class Kind {{ {', '.join(k.upper() for k in KINDS)} }}
    enum class Reaction {{ {', '.join(r.upper() for r in REACTIONS)} }}
    enum class Palette {{ {', '.join(p.upper() for p in PALETTES)} }}

    /** [idle] and [reactions] are widget layouts hosting the animations; [moving] and [reactionDrawables] the animations themselves (in-app previews). */
    class Entry(val still: Int, val moving: Int, val idle: Int, val reactions: IntArray, val reactionDrawables: IntArray)

    private val table = arrayOf(
{chr(10).join(rows)}
    )

    fun of(kind: Kind, palette: Palette): Entry = table[palette.ordinal * Kind.entries.size + kind.ordinal]
}}
""")


def main():
    preview = sys.argv[sys.argv.index('--preview') + 1] if '--preview' in sys.argv else None
    for d in (DRAWABLE, LAYOUT):
        for f in os.listdir(d):
            if f.startswith(('q2_', 'q3_')):
                os.remove(os.path.join(d, f))
    write_kotlin()
    count = 0
    for pal in PALETTES:
        for kind in KINDS:
            root, anims, _ = build(kind, pal)
            with open(os.path.join(DRAWABLE, f'q3_{kind}_{pal}.xml'), 'w') as f:
                f.write('<?xml version="1.0" encoding="utf-8"?>\n<!-- Generated by tools/generate_q3_characters.py; do not edit. -->\n'
                        + android_vector(root, '', names=False) + '\n')
            with open(os.path.join(DRAWABLE, f'q3_{kind}_{pal}_anim.xml'), 'w') as f:
                f.write(android_avd(root, anims))
            with open(os.path.join(LAYOUT, f'q3_{kind}_{pal}_anim.xml'), 'w') as f:
                f.write(layout_xml(f'q3_{kind}_{pal}_anim', False))
            count += 2
            for r in REACTIONS:
                rroot, _, react = build(kind, pal, r)
                with open(os.path.join(DRAWABLE, f'q3_{kind}_{pal}_{r}.xml'), 'w') as f:
                    f.write(android_avd(rroot, react))
                with open(os.path.join(LAYOUT, f'q3_{kind}_{pal}_{r}.xml'), 'w') as f:
                    f.write(layout_xml(f'q3_{kind}_{pal}_{r}', True))
                count += 1
                if preview:
                    os.makedirs(preview, exist_ok=True)
                    with open(os.path.join(preview, f'q3_{kind}_{pal}_{r}.json'), 'w') as f:
                        import json
                        json.dump({'ms': max(a.ms + a.offset for a in react)}, f)
            if preview:
                os.makedirs(preview, exist_ok=True)
                with open(os.path.join(preview, f'q3_{kind}_{pal}.svg'), 'w') as f:
                    f.write(svg(root))
    print('wrote', count, 'drawables')


if __name__ == '__main__':
    main()

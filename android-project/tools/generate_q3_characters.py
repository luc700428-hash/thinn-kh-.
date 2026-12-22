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
REACTIONS = ['hop', 'spin', 'hearts', 'laugh', 'wave', 'shy',
             # r148: the trendy acts, each with its own catchphrase (see BuddyActs.kt)
             'kick', 'six_seven', 'hat_trick', 'ybsg', 'liu_you_kan', 'yawn',
             # 26.1: more acts
             'aura', 'chill', 'sneaky', 'open_mind',
             'study', 'hot', 'cool', 'home_run', 'lift', 'popcorn', 'coins']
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
        for where, part in reaction_parts(reaction, root, kind):
            if where == 'back':
                turn.children.insert(0, part)
            elif where == 'root':
                root.children.append(part)
            else:
                turn.children.append(part)
        react = reaction_anims(reaction, root)
        missing = {a.target for a in react} - {n.name for n in walk_nodes(root) if n.name}
        assert not missing, (kind, pal, reaction, missing)
    return root, anims, react


def reaction_parts(reaction, root=None, kind=None):
    if reaction in ACTS:
        return act_parts(reaction, root, kind)
    return [('turn', p) for p in old_reaction_parts(reaction)]


def old_reaction_parts(reaction):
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
    if reaction in ACTS:
        return act_anims(reaction, root)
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


# ── r148: the trendy acts ────────────────────────────────────────────────────
#
# Each act is a little piece of physical comedy that matches its catchphrase (BuddyActs.kt):
#   kick        「看我浪子踢球！」 a sneaker appears, winds up and boots a football off the card
#   six_seven   「67～67～」      both hands go up and down like scales, the 6 and the 7 pop out
#   hat_trick   「帽子戲法！」    three headers in a row, then a top hat drops on (and stays)
#   ybsg        「YBSG！太扯了吧」 star eyes, arms flung up, a jump and two exclamation marks
#   liu_you_kan 「留友看～」      a phone comes up, thumbs type, a comment bubble and a like pop up
#   yawn        「哈～好睏」      a big stretch, eyes shut, a wide yawn and a drifting Z
# Characters without arms (sun, moon) get two little mitts for the act.

ACTS = ('kick', 'six_seven', 'hat_trick', 'ybsg', 'liu_you_kan', 'yawn', 'aura', 'chill', 'sneaky', 'open_mind',
        'study', 'hot', 'cool', 'home_run', 'lift', 'popcorn', 'coins')
# 26.1:
#   aura        「Aura 拉滿！」    sunglasses drop on, a golden aura pulses behind, sparkles
#   chill       「好 Chill～」     sips a bubble tea, eyes half shut, music notes drift up
#   sneaky      「偷感很重…」      crouches and tiptoes left and right, eyes darting, a sweat drop
#   open_mind   「格局打開！」     arms flung wide, a burst of rays and a ring opening out
#   study       「嚴肅學習」       round glasses drop on, a book opens, pages turn, an idea lights up
#   hot         「熱甲扣八！」     fans itself, wilts a little, sweat drops and heat rising
#   cool        「真冰涼！」       a sip of iced tea, a shiver, frost sparkles
#   home_run    「全壘打！」       a pitch comes in, the bat swings, the ball leaves the card
#   lift        「練起來！」       three clean reps with a barbell
#   popcorn     「坐等後續」       popcorn hops from the tub into its mouth
#   coins       「發財啦！」       spinning gold coins rain down
INK = '#263043'
GOLD = ('#FFE27A', '#FFB020')


def _nums(d):
    return [float(x) for x in re.findall(r'-?\d+(?:\.\d+)?', d)]


def geometry(root):
    """Eye centres, eye spacing scale, the body's foot point and whether the character has arms."""
    eyes = next(n for n in walk_nodes(root) if getattr(n, 'name', None) == 'eyes')
    paths = [c for c in walk_nodes(eyes) if isinstance(c, Path)][:2]
    centres = []
    for e in paths:
        v = _nums(e.d)
        centres.append((v[0] + v[2], v[1]) if 'a' in e.d else (v[2], v[1]))
    (lx, ly), (rx, ry) = sorted(centres)
    body = next(n for n in walk_nodes(root) if getattr(n, 'name', None) == 'body')
    arms = {n.name: n for n in walk_nodes(root) if getattr(n, 'name', None) in ('armL', 'armR')}
    return dict(l=(lx, ly), r=(rx, ry), m=((lx + rx) / 2, (ly + ry) / 2), s=(rx - lx) / 15, foot=(body.px, body.py), arms=arms)


MITTS = {'sun': ((30.5, 60.5), (69.5, 60.5), '#FFC23A'), 'sun_hot': ((30.5, 60.5), (69.5, 60.5), '#FFB02A'),
         'sun_mask': ((30.5, 60.5), (69.5, 60.5), '#FFC23A'), 'moon': ((27.0, 70.0), (73.0, 64.0), '#FFD86A')}


def glove(x, y, nm, k=1.3):
    """A white cartoon glove at the end of an arm whose pivot is (x, y) (the user's sketch, 2026-12-22):
    a cuff, a round mitten and a thumb, outlined softly so it reads on white cards too."""
    fill = rad(x + 6.2 * k, y - 1.2 * k, 5.6 * k, '#FFFFFF', '#E3EBF5')
    edge = '#A7B6CB'
    return [Path(rrect(x + 1.2 * k, y - 2.7 * k, 3.2 * k, 5.4 * k, 1.4 * k), fill='#F3F7FC', stroke=edge, width=.6, alpha=0, name=nm + 'Cuff'),
            Path(ellipse(x + 7.4 * k, y + .2 * k, 4.1 * k, 3.7 * k), fill=fill, stroke=edge, width=.6, alpha=0, name=nm + 'Palm'),
            Path(ellipse(x + 6.4 * k, y - 3.3 * k, 1.7 * k, 1.4 * k), fill='#FFFFFF', stroke=edge, width=.6, alpha=0, name=nm + 'Thumb'),
            Path(f'M{x + 8.6 * k:.2f},{y - 1.6 * k:.2f}Q{x + 9.6 * k:.2f},{y + .2 * k:.2f} {x + 8.6 * k:.2f},{y + 2 * k:.2f}', stroke='#C3CFDE', width=.5, alpha=0, name=nm + 'Crease')]


def mitts(kind, arms):
    """Gloves for the act: on the character's own arms, or on two little arms for a character drawn
    without them (sun, moon); they fade in for the act and out after it."""
    if arms:
        for nm, arm in arms.items():
            arm.children += glove(arm.px, arm.py, nm + 'Glove')
        return []
    (lx, ly), (rx, ry), colour = MITTS.get(kind, ((30.5, 60.5), (69.5, 60.5), '#FFC23A'))
    out = []
    for nm, (x, y), rot in (('armL', (lx, ly), 200), ('armR', (rx, ry), -20)):
        out.append(('back', Group([Path(rrect(x - 1.2, y - 2.2, 4.4, 4.4, 2.2), fill=colour, alpha=0, name=nm + 'Mitt')] + glove(x, y, nm + 'Glove'),
                                  name=nm, px=x, py=y, rot=rot)))
    return out


def digit6(x, y, k=1.0):
    return (f'M{x + 4 * k:.2f},{y:.2f}Q{x:.2f},{y + 2 * k:.2f} {x:.2f},{y + 5.6 * k:.2f}'
            f'A{2.6 * k:.2f},{2.6 * k:.2f} 0 1,0 {x + 5.2 * k:.2f},{y + 5.6 * k:.2f}A{2.6 * k:.2f},{2.6 * k:.2f} 0 1,0 {x:.2f},{y + 5.6 * k:.2f}')


def digit7(x, y, k=1.0):
    return f'M{x:.2f},{y:.2f}H{x + 5.4 * k:.2f}L{x + 1.8 * k:.2f},{y + 8.2 * k:.2f}'


def glyph(d, name, colour, w=2.0):
    """A stroked figure with a white rim so it reads on any card."""
    return [Path(d, stroke='#FFFFFF', width=w + 1.6, alpha=0, name=name + 'Rim'), Path(d, stroke=colour, width=w, alpha=0, name=name)]


def football(cx, cy, r, name):
    pent = ' '.join(f'{"M" if i == 0 else "L"}{cx + r * .42 * math.cos(math.radians(-90 + 72 * i)):.2f},{cy + r * .42 * math.sin(math.radians(-90 + 72 * i)):.2f}' for i in range(5)) + 'Z'
    seams = ''.join(f'M{cx + r * .42 * math.cos(math.radians(-90 + 72 * i)):.2f},{cy + r * .42 * math.sin(math.radians(-90 + 72 * i)):.2f}'
                    f'L{cx + r * .92 * math.cos(math.radians(-90 + 72 * i)):.2f},{cy + r * .92 * math.sin(math.radians(-90 + 72 * i)):.2f}' for i in range(5))
    spin = Group([Path(circle(cx, cy, r), fill=rad(cx - r * .3, cy - r * .3, r * 1.3, '#FFFFFF', '#DDE3EC'), stroke=INK, width=.7, alpha=0, name=name + 'Skin'),
                  Path(pent, fill=INK, alpha=0, name=name + 'Patch'), Path(seams, stroke=INK, width=.55, alpha=0, name=name + 'Seam')],
                 name=name + 'Spin', px=cx, py=cy)
    return Group([spin], name=name + 'G', px=cx, py=cy)


def act_parts(act, root, kind):
    g = geometry(root)
    (mx, my), s = g['m'], g['s']
    fx, fy = g['foot']
    out = mitts(kind, g['arms'])
    if act == 'kick':
        # A leg under the body (the body covers its top), a red sneaker and a football on the ground.
        hx, hy, gy = fx + 3.6, fy - 4, fy + 8
        shoe = (f'M{hx - 2.4:.2f},{gy - 5:.2f}L{hx - 2.4:.2f},{gy - 1:.2f}Q{hx - 2.6:.2f},{gy + 2.2:.2f} {hx + 1.4:.2f},{gy + 2.2:.2f}'
                f'H{hx + 7.8:.2f}Q{hx + 10:.2f},{gy + 2.2:.2f} {hx + 9.8:.2f},{gy - .2:.2f}Q{hx + 9.2:.2f},{gy - 2.4:.2f} {hx + 5.2:.2f},{gy - 2.6:.2f}'
                f'L{hx + 2.4:.2f},{gy - 5:.2f}Z')
        stick = f'M{hx:.2f},{hy:.2f}L{hx:.2f},{gy - 4:.2f}'
        leg = Group([Path(stick, stroke='#A7B6CB', width=3.6, alpha=0, name='shinEdge'), Path(stick, stroke='#FFFFFF', width=2.4, alpha=0, name='shin'),
                     Path(shoe, fill=lin(hx, gy - 5, hx, gy + 2, '#FF7A7A', '#E8445A'), alpha=0, name='shoe'),
                     Path(f'M{hx - 1.6:.2f},{gy + .9:.2f}H{hx + 8.4:.2f}', stroke='#FFFFFF', width=1.1, alpha=0, name='lace'),
                     Path(f'M{hx + 1.6:.2f},{gy - 3.6:.2f}L{hx + 3.2:.2f},{gy - 2.6:.2f}', stroke='#FFFFFF', width=.8, alpha=.0, name='lace2')],
                    name='leg', px=hx, py=hy)
        out += [('back', leg), ('root', football(hx + 15.5, gy - 3.4, 5.6, 'ball')),
                ('root', Group([Path(sparkle(hx + 10.6, gy - 4, 6), fill='#FFD24D', alpha=0, name='pow')], name='powG', px=hx + 10.6, py=gy - 4))]
    elif act == 'six_seven':
        al = g['arms'].get('armL') if g['arms'] else None
        ar = g['arms'].get('armR') if g['arms'] else None
        lx, ly = (al.px, al.py) if al else MITTS.get(kind, MITTS['sun'])[0]
        rx, ry = (ar.px, ar.py) if ar else MITTS.get(kind, MITTS['sun'])[1]
        lx, rx = lx - 9, rx + 7
        top = min(ly, ry) - 17
        out += [('turn', Group(glyph(digit6(lx - 2, top), 'six', '#FF9F0A', 2.1), name='sixG', px=lx + .6, py=top + 4)),
                ('turn', Group(glyph(digit7(rx - 2, top), 'seven', '#FF4D6D', 2.1), name='sevenG', px=rx + .7, py=top + 4))]
    elif act == 'hat_trick':
        top = my - 21 * s
        out += [('turn', football(mx, top - 5.4, 5.2, 'ball'))]
        hat = [Path(f'M{mx - 9:.2f},{top + .6:.2f}Q{mx:.2f},{top + 3.4:.2f} {mx + 9:.2f},{top + .6:.2f}Q{mx:.2f},{top - 1.4:.2f} {mx - 9:.2f},{top + .6:.2f}Z',
                    fill='#2B2F3A', alpha=0, name='brim'),
               Path(rrect(mx - 5.6, top - 10.5, 11.2, 11, 2), fill=lin(mx - 6, top - 10, mx + 6, top, '#4A5060', '#22252E'), alpha=0, name='crown'),
               Path(rrect(mx - 5.6, top - 3.6, 11.2, 2.6, .8), fill='#FF4D6D', alpha=0, name='band')]
        out += [('turn', Group(hat, name='hatG', px=mx, py=top)),
                ('turn', Path(sparkle(mx + 12, top - 8, 3.4), fill='#FFD24D', alpha=0, name='hi1')),
                ('turn', Path(sparkle(mx - 12, top - 3, 2.6), fill='#FFD24D', alpha=0, name='hi2'))]
        for i, (x, y) in enumerate(((mx - 14, top - 14), (mx, top - 19), (mx + 14, top - 14))):
            out.append(('turn', Path(circle(x, y, 1.5), fill='#FF9F0A', alpha=0, name=f'count{i}')))
    elif act == 'ybsg':
        for side, (x, y) in (('L', g['l']), ('R', g['r'])):
            # White on the sun, where gold on gold cannot be seen.
            out.append(('turn', Group([Path(sparkle(x, y, 4.6 * s + 1.2), fill='#FFFFFF' if 'sun' in str(kind) else lin(x, y - 5, x, y + 5, *GOLD), stroke='#D97400', width=.7, alpha=0, name='star' + side)],
                                      name='starG' + side, px=x, py=y)))
        bx = g['r'][0] + 13 * s
        by = my - 20 * s
        bang = []
        for i, dx in enumerate((0, 4.2)):
            bang += glyph(f'M{bx + dx:.2f},{by:.2f}L{bx + dx - .5:.2f},{by + 6:.2f}', f'bang{i}', '#FF3B5C', 2.0)
            bang.append(Path(circle(bx + dx - .7, by + 8.6, 1.2), fill='#FF3B5C', alpha=0, name=f'dot{i}'))
        out.append(('turn', Group(bang, name='bangG', px=bx + 2, py=by + 9)))
    elif act == 'liu_you_kan':
        px, py = mx + 1, my + 13 * s + 2
        phone = [Path(rrect(px - 4.6, py - 7, 9.2, 14, 2.2), fill='#2B2F3A', alpha=0, name='phone'),
                 Path(rrect(px - 3.6, py - 5.8, 7.2, 10.6, 1.2), fill=lin(px, py - 6, px, py + 5, '#9FDBFF', '#5EA8FF'), alpha=0, name='screen')]
        for i in range(3):
            phone.append(Path(rrect(px - 2.6, py - 4.4 + i * 3, 5.2 - (i == 2) * 2, 1.3, .6), fill='#FFFFFF', alpha=0, name=f'line{i}'))
        out.append(('turn', Group(phone, name='phoneG', px=px, py=py + 7)))
        bx, by = g['r'][0] + 12 * s, my - 21 * s
        bubble = [Path(f'M{bx - 8:.2f},{by - 4.6:.2f}H{bx + 8:.2f}Q{bx + 10.6:.2f},{by - 4.6:.2f} {bx + 10.6:.2f},{by - 2:.2f}V{by + 2:.2f}'
                       f'Q{bx + 10.6:.2f},{by + 4.6:.2f} {bx + 8:.2f},{by + 4.6:.2f}H{bx - 3:.2f}L{bx - 7:.2f},{by + 8:.2f}L{bx - 6:.2f},{by + 4.6:.2f}'
                       f'H{bx - 8:.2f}Q{bx - 10.6:.2f},{by + 4.6:.2f} {bx - 10.6:.2f},{by + 2:.2f}V{by - 2:.2f}Q{bx - 10.6:.2f},{by - 4.6:.2f} {bx - 8:.2f},{by - 4.6:.2f}Z',
                       fill='#FFFFFF', stroke='#C9D3E0', width=.6, alpha=0, name='bubble')]
        for i in range(3):
            bubble.append(Path(circle(bx - 4.6 + i * 4.6, by, 1.25), fill='#8A95A8', alpha=0, name=f'dot{i}'))
        out.append(('turn', Group(bubble, name='bubbleG', px=bx - 7, py=by + 8)))
        out.append(('turn', Group([Path(heart(bx + 11, by - 7, 1.2), fill=lin(bx, by - 11, bx, by - 3, '#FF9AB0', '#FF4D7A'), alpha=0, name='like')],
                                  name='likeG', px=bx + 11, py=by - 7)))
    elif act == 'yawn':
        out.append(('turn', Group([Path(ellipse(mx, my + 7.4 * s, 2.8 * s, 3.4 * s), fill=lin(mx, my + 4, mx, my + 11, '#7A3346', '#4A1F2E'), alpha=0, name='yawnMouth'),
                                   Path(ellipse(mx, my + 9.4 * s, 1.6 * s, 1.1 * s), fill='#FF8FA6', alpha=0, name='tongue')],
                                  name='yawnG', px=mx, py=my + 7.4 * s)))
        zx, zy = g['r'][0] + 10 * s, my - 14 * s
        out.append(('turn', Group(glyph(f'M{zx:.2f},{zy:.2f}H{zx + 4.6:.2f}L{zx:.2f},{zy + 4.6:.2f}H{zx + 4.6:.2f}', 'zed', '#7B7BE8', 1.5),
                                  name='zedG', px=zx + 2.3, py=zy + 2.3)))
        out.append(('turn', Path(ellipse(g['r'][0] + 4.4 * s, g['r'][1] + 1, .9, 1.2), fill='#8BD0FF', alpha=0, name='tear')))
    elif act == 'aura':
        cx, cy = mx, my + 4 * s
        for i, (r, col) in enumerate(((30 * s, '#FFD24D'), (36 * s, '#FFB0E0'))):
            out.append(('back', Group([Path(circle(cx, cy, r), stroke=col, width=2.2 - i * .6, alpha=0, name=f'ring{i}')], name=f'ringG{i}', px=cx, py=cy)))
        out.append(('back', Group([Path(circle(cx, cy, 27 * s), fill=rad(cx, cy, 27 * s, '#00FFE27A', '#55FFE27A', '#00FFE27A'), alpha=0, name='glow')], name='glowG', px=cx, py=cy)))
        (lx, ly), (rx, ry) = g['l'], g['r']
        lens = 4.6 * s + .8
        shades = [Path(rrect(lx - lens * 1.15, ly - lens * .75, lens * 2.3, lens * 1.6, lens * .6), fill=lin(lx, ly - lens, lx, ly + lens, '#3A4256', '#11141B'), alpha=0, name='lensL'),
                  Path(rrect(rx - lens * 1.15, ry - lens * .75, lens * 2.3, lens * 1.6, lens * .6), fill=lin(rx, ry - lens, rx, ry + lens, '#3A4256', '#11141B'), alpha=0, name='lensR'),
                  Path(f'M{lx + lens * 1.1:.2f},{ly - lens * .3:.2f}Q{mx:.2f},{ly - lens * .75:.2f} {rx - lens * 1.1:.2f},{ry - lens * .3:.2f}', stroke='#11141B', width=1.1, alpha=0, name='bridge'),
                  Path(f'M{lx - lens * .7:.2f},{ly - lens * .25:.2f}L{lx - lens * .1:.2f},{ly - lens * .55:.2f}M{rx - lens * .7:.2f},{ry - lens * .25:.2f}L{rx - lens * .1:.2f},{ry - lens * .55:.2f}',
                       stroke='#FFFFFF', width=.8, alpha=0, name='glint')]
        out.append(('turn', Group(shades, name='shadesG', px=mx, py=my)))
        for i, (x, y, r) in enumerate(((mx - 24 * s, my - 14 * s, 3), (mx + 25 * s, my - 18 * s, 3.6), (mx + 20 * s, my + 16 * s, 2.4))):
            out.append(('turn', Group([Path(sparkle(x, y, r), fill='#FFD24D', alpha=0, name=f'tw{i}')], name=f'twG{i}', px=x, py=y)))
    elif act == 'chill':
        ar = g['arms'].get('armR') if g['arms'] else None
        hx, hy = (ar.px, ar.py) if ar else MITTS.get(kind, MITTS['sun'])[1]
        cx, cy = hx + 7, hy - 6
        cup = [Path(f'M{cx - 4.4:.2f},{cy - 5:.2f}H{cx + 4.4:.2f}L{cx + 3.4:.2f},{cy + 6:.2f}Q{cx + 3.2:.2f},{cy + 7.2:.2f} {cx + 2:.2f},{cy + 7.2:.2f}H{cx - 2:.2f}Q{cx - 3.2:.2f},{cy + 7.2:.2f} {cx - 3.4:.2f},{cy + 6:.2f}Z',
                    fill=lin(cx, cy - 5, cx, cy + 7, '#F6E3C8', '#D9AE7A'), stroke='#B98B55', width=.5, alpha=0, name='cup'),
               Path(rrect(cx - 4.9, cy - 6.4, 9.8, 1.8, .8), fill='#FFFFFF', stroke='#C9B39A', width=.4, alpha=0, name='lid'),
               Path(f'M{cx + 1:.2f},{cy - 6.2:.2f}L{cx - 2.6:.2f},{cy - 13:.2f}', stroke='#FF6B8A', width=1.3, alpha=0, name='straw')]
        for i, (x, y) in enumerate(((cx - 1.8, cy + 4.6), (cx + .6, cy + 5.4), (cx + 2.2, cy + 3.8), (cx - .6, cy + 3))):
            cup.append(Path(circle(x, y, .85), fill='#4A2E22', alpha=0, name=f'pearl{i}'))
        out.append(('turn', Group(cup, name='cupG', px=cx, py=cy + 7, sx=1.35, sy=1.35)))
        out.append(('turn', Group([Path(circle(cx - 2.2, cy - 11.6, .7), fill='#4A2E22', alpha=0, name='sip')], name='sipG', px=cx - 2.2, py=cy - 11.6)))
        for i, (x, y) in enumerate(((mx - 20 * s, my - 12 * s), (mx - 12 * s, my - 18 * s))):
            note = [Path(ellipse(x, y + 4, 1.7, 1.25), fill='#7B7BE8', alpha=0, name=f'noteHead{i}'),
                    Path(f'M{x + 1.5:.2f},{y + 4:.2f}V{y - 2:.2f}Q{x + 3.6:.2f},{y - 1:.2f} {x + 4:.2f},{y + 1:.2f}', stroke='#7B7BE8', width=.9, alpha=0, name=f'noteStem{i}')]
            out.append(('turn', Group(note, name=f'noteG{i}', px=x, py=y)))
    elif act == 'sneaky':
        out.append(('turn', Path(ellipse(g['r'][0] + 9 * s, my - 9 * s, 1.5, 2.1), fill=lin(0, my - 12, 0, my - 6, '#C8ECFF', '#6EC1FF'), alpha=0, name='sweat')))
        out.append(('turn', Group(glyph(f'M{mx - 18 * s:.2f},{my - 16 * s:.2f}h.01M{mx - 14.5 * s:.2f},{my - 17 * s:.2f}h.01M{mx - 11 * s:.2f},{my - 18 * s:.2f}h.01', 'dots', '#8A95A8', 2.0),
                                  name='dotsG', px=mx - 14 * s, py=my - 17 * s)))
    elif act == 'open_mind':
        cx, cy = mx, my + 2 * s
        rays = ''.join(f'M{cx + 26 * s * math.cos(math.radians(a)):.2f},{cy + 26 * s * math.sin(math.radians(a)):.2f}'
                       f'L{cx + 33 * s * math.cos(math.radians(a)):.2f},{cy + 33 * s * math.sin(math.radians(a)):.2f}' for a in range(0, 360, 30))
        out.append(('back', Group([Path(rays, stroke='#FFC94A', width=2.2, alpha=0, name='rays')], name='raysG', px=cx, py=cy)))
        out.append(('back', Group([Path(circle(cx, cy, 24 * s), stroke='#8BD0FF', width=1.6, alpha=0, name='wave')], name='waveG', px=cx, py=cy)))
        for i, (x, y, r) in enumerate(((cx - 30 * s, cy - 16 * s, 2.8), (cx + 31 * s, cy - 12 * s, 3.4))):
            out.append(('turn', Group([Path(sparkle(x, y, r), fill='#FFD24D', alpha=0, name=f'tw{i}')], name=f'twG{i}', px=x, py=y)))
    elif act == 'study':
        (lx, ly), (rx, ry) = g['l'], g['r']
        r = 5.4 * s + .6
        frame = [Path(circle(lx, ly, r), fill=lin(lx, ly - r, lx, ly + r, '#55FFFFFF', '#22CFE8FF'), stroke='#3B4358', width=1.2, alpha=0, name='rimL'),
                 Path(circle(rx, ry, r), fill=lin(rx, ry - r, rx, ry + r, '#55FFFFFF', '#22CFE8FF'), stroke='#3B4358', width=1.2, alpha=0, name='rimR'),
                 Path(f'M{lx + r:.2f},{ly:.2f}Q{mx:.2f},{ly - 1.8:.2f} {rx - r:.2f},{ry:.2f}', stroke='#3B4358', width=1.2, alpha=0, name='rimBridge')]
        out.append(('turn', Group(frame, name='glassesG', px=mx, py=my)))
        bx, by = mx, my + 17 * s
        book = [Path(f'M{bx:.2f},{by + 5:.2f}L{bx - 12:.2f},{by + 3:.2f}V{by - 6:.2f}L{bx:.2f},{by - 4:.2f}L{bx + 12:.2f},{by - 6:.2f}V{by + 3:.2f}Z', fill='#3E7BFA', alpha=0, name='cover'),
                Path(f'M{bx:.2f},{by + 3.6:.2f}Q{bx - 6:.2f},{by + .6:.2f} {bx - 11:.2f},{by + 1.8:.2f}V{by - 6.8:.2f}Q{bx - 6:.2f},{by - 8:.2f} {bx:.2f},{by - 4.8:.2f}Z', fill='#FFFFFF', stroke='#C9D3E0', width=.4, alpha=0, name='pageL'),
                Path(f'M{bx:.2f},{by + 3.6:.2f}Q{bx + 6:.2f},{by + .6:.2f} {bx + 11:.2f},{by + 1.8:.2f}V{by - 6.8:.2f}Q{bx + 6:.2f},{by - 8:.2f} {bx:.2f},{by - 4.8:.2f}Z', fill='#F4F7FB', stroke='#C9D3E0', width=.4, alpha=0, name='pageR'),
                Path(''.join(f'M{bx - 9:.2f},{by - 4.4 + i * 2.2:.2f}L{bx - 2.4:.2f},{by - 3.2 + i * 2.2:.2f}M{bx + 2.4:.2f},{by - 3.2 + i * 2.2:.2f}L{bx + 9:.2f},{by - 4.4 + i * 2.2:.2f}' for i in range(3)),
                     stroke='#B4C0D0', width=.6, alpha=0, name='textLines')]
        flip = Group([Path(f'M{bx:.2f},{by + 3.4:.2f}Q{bx + 6:.2f},{by - .6:.2f} {bx + 10.6:.2f},{by + .6:.2f}V{by - 7.6:.2f}Q{bx + 6:.2f},{by - 9:.2f} {bx:.2f},{by - 4.8:.2f}Z', fill='#FFFFFF', stroke='#B9C6D6', width=.5, alpha=0, name='leaf')], name='leafG', px=bx, py=by)
        out.append(('turn', Group(book + [flip], name='bookG', px=bx, py=by + 5)))
        tx, ty = rx + 13 * s, my - 19 * s
        out.append(('turn', Group([Path(circle(tx, ty, 3.6), fill=rad(tx - 1, ty - 1, 4.6, '#FFF6C9', '#FFC52E'), stroke='#E59A00', width=.5, alpha=0, name='bulb'),
                                   Path(rrect(tx - 1.6, ty + 3.3, 3.2, 2.4, .8), fill='#8A95A8', alpha=0, name='bulbBase'),
                                   Path(''.join(f'M{tx + 5.4 * math.cos(math.radians(a)):.2f},{ty + 5.4 * math.sin(math.radians(a)):.2f}L{tx + 7.4 * math.cos(math.radians(a)):.2f},{ty + 7.4 * math.sin(math.radians(a)):.2f}' for a in (180, 225, 270, 315, 360)),
                                        stroke='#FFB020', width=1.1, alpha=0, name='bulbRays')], name='bulbG', px=tx, py=ty + 5)))
    elif act == 'hot':
        armR = hold(out, g, 'armR')
        hx, hy = armR.px + 5, armR.py - 1
        fan = [Path(f'M{hx:.2f},{hy + 2:.2f}V{hy - 7:.2f}', stroke='#B98B55', width=1.8, alpha=0, name='fanStick'),
               Path(circle(hx, hy - 13.5, 7.6), fill=rad(hx - 2, hy - 16, 10, '#FFFFFF', '#FFD9D2'), stroke='#FF6B6B', width=1, alpha=0, name='fanLeaf'),
               Path(f'M{hx - 4.4:.2f},{hy - 11.6:.2f}Q{hx - 2.2:.2f},{hy - 15:.2f} {hx:.2f},{hy - 11.8:.2f}Q{hx + 2.2:.2f},{hy - 15:.2f} {hx + 4.4:.2f},{hy - 11.6:.2f}', stroke='#4FA8FF', width=1.1, alpha=0, name='fanWave')]
        out.append(('turn', Group(fan, name='fanG', px=hx, py=hy)))
        for i, (x, y, k) in enumerate(((g['l'][0] - 8 * s, my - 8 * s, 1.25), (g['r'][0] + 7 * s, my - 11 * s, 1), (mx - 1, my - 14 * s, .9))):
            out.append(('turn', Group([Path(f'M{x:.2f},{y - 3 * k:.2f}Q{x + 2.6 * k:.2f},{y + .6 * k:.2f} {x + 1.9 * k:.2f},{y + 1.6 * k:.2f}A{2 * k:.2f},{2 * k:.2f} 0 0,1 {x - 1.9 * k:.2f},{y + 1.6 * k:.2f}Q{x - 2.6 * k:.2f},{y + .6 * k:.2f} {x:.2f},{y - 3 * k:.2f}Z',
                                            fill=lin(x, y - 3, x, y + 3, '#CDEEFF', '#5DB8FF'), alpha=0, name=f'bead{i}')], name=f'beadG{i}', px=x, py=y)))
        for i, dx in enumerate((-11, 0, 11)):
            x, y = mx + dx * s, my - 25 * s
            out.append(('back', Group([Path(f'M{x:.2f},{y + 6:.2f}q-2.4,-2.4 0,-4.8q2.4,-2.4 0,-4.8', stroke='#FF8A5C', width=1.5, alpha=0, name=f'heat{i}')], name=f'heatG{i}', px=x, py=y)))
    elif act == 'cool':
        armR = hold(out, g, 'armR')
        cx, cy = armR.px + 9, armR.py - 6
        glass = [Path(f'M{cx - 4.6:.2f},{cy - 7:.2f}H{cx + 4.6:.2f}L{cx + 3.7:.2f},{cy + 6:.2f}Q{cx + 3.5:.2f},{cy + 7:.2f} {cx + 2.4:.2f},{cy + 7:.2f}H{cx - 2.4:.2f}Q{cx - 3.5:.2f},{cy + 7:.2f} {cx - 3.7:.2f},{cy + 6:.2f}Z', fill=lin(cx, cy - 7, cx, cy + 7, '#99FFFFFF', '#66D6ECFF'), stroke='#9CC9EC', width=.7, alpha=0, name='tumbler'),
                 Path(f'M{cx - 4.2:.2f},{cy - 3.6:.2f}H{cx + 4.2:.2f}L{cx + 3.5:.2f},{cy + 5.6:.2f}Q{cx + 3.3:.2f},{cy + 6.3:.2f} {cx + 2.4:.2f},{cy + 6.3:.2f}H{cx - 2.4:.2f}Q{cx - 3.3:.2f},{cy + 6.3:.2f} {cx - 3.5:.2f},{cy + 5.6:.2f}Z', fill=lin(cx, cy - 4, cx, cy + 6, '#F0A94B', '#C46A1C'), alpha=0, name='tea'),
                 Path(rrect(cx - 3.2, cy - 5, 3.2, 3.2, .7), fill='#D9F1FF', stroke='#FFFFFF', width=.4, alpha=0, name='ice0'),
                 Path(rrect(cx + .2, cy - 4.2, 3, 3, .7), fill='#C6E9FF', stroke='#FFFFFF', width=.4, alpha=0, name='ice1'),
                 Path(f'M{cx + 1.2:.2f},{cy + 3:.2f}L{cx - 2.4:.2f},{cy - 13:.2f}', stroke='#35C2A8', width=1.2, alpha=0, name='straw')]
        out.append(('turn', Group(glass, name='tumblerG', px=cx, py=cy + 7, sx=1.25, sy=1.25)))
        for i, (a, d) in enumerate(((200, 31), (235, 29), (270, 27), (305, 29), (160, 30))):
            x, y = mx + d * s * math.cos(math.radians(a)), my + 3 * s + d * s * math.sin(math.radians(a))
            arms6 = ''.join(f'M{x - 2.6 * math.cos(math.radians(b)):.2f},{y - 2.6 * math.sin(math.radians(b)):.2f}L{x + 2.6 * math.cos(math.radians(b)):.2f},{y + 2.6 * math.sin(math.radians(b)):.2f}' for b in (90, 30, 150))
            out.append(('turn', Group([Path(arms6, stroke='#6EC1FF', width=1.1, alpha=0, name=f'frost{i}')], name=f'frostG{i}', px=x, py=y)))
        out.append(('turn', Group([Path(ellipse(mx - 6, my + 11 * s, 3.2, 2), fill='#DDF1FF', alpha=0, name='breath0'), Path(ellipse(mx - 10, my + 9.6 * s, 2.2, 1.5), fill='#EDF8FF', alpha=0, name='breath1')], name='breathG', px=mx - 3, py=my + 10 * s)))
    elif act == 'home_run':
        armR = hold(out, g, 'armR')
        hx, hy = armR.px + 10, armR.py
        armR.children += [Path(f'M{hx - .9:.2f},{hy + 4:.2f}L{hx - 1:.2f},{hy - 6:.2f}Q{hx - 2.6:.2f},{hy - 14:.2f} {hx - 2.3:.2f},{hy - 20:.2f}Q{hx:.2f},{hy - 23:.2f} {hx + 2.3:.2f},{hy - 20:.2f}Q{hx + 2.6:.2f},{hy - 14:.2f} {hx + 1:.2f},{hy - 6:.2f}L{hx + .9:.2f},{hy + 4:.2f}Z',
                               fill=lin(hx - 2, hy, hx + 2, hy - 20, '#C98A4B', '#F2C48A'), stroke='#8A5A2B', width=.5, alpha=0, name='bat'),
                          Path(rrect(hx - 1.7, hy + 3.4, 3.4, 1.7, .8), fill='#8A5A2B', alpha=0, name='batKnob')]
        bx, by = armR.px + 11, armR.py - 6
        ball = [Path(circle(bx, by, 3.7), fill=rad(bx - 1, by - 1, 4.6, '#FFFFFF', '#E4E9F0'), stroke='#B7C2D0', width=.5, alpha=0, name='ballSkin'),
                Path(f'M{bx - 2.6:.2f},{by - 2.4:.2f}Q{bx - .8:.2f},{by:.2f} {bx - 2.6:.2f},{by + 2.4:.2f}M{bx + 2.6:.2f},{by - 2.4:.2f}Q{bx + .8:.2f},{by:.2f} {bx + 2.6:.2f},{by + 2.4:.2f}', stroke='#E8445A', width=.7, alpha=0, name='ballSeam')]
        out += [('root', Group([Group(ball, name='ballSpin', px=bx, py=by)], name='ballG', px=bx, py=by)),
                ('root', Group([Path(sparkle(bx, by, 8), fill='#FFD24D', alpha=0, name='pow')], name='powG', px=bx, py=by))]
        cy = my - 13 * s
        cap = [Path(f'M{mx - 9 * s:.2f},{cy:.2f}Q{mx - 9 * s:.2f},{cy - 9 * s:.2f} {mx:.2f},{cy - 9 * s:.2f}Q{mx + 9 * s:.2f},{cy - 9 * s:.2f} {mx + 9 * s:.2f},{cy:.2f}Z', fill=lin(mx, cy - 9, mx, cy, '#4C8DFF', '#1F5FD8'), alpha=0, name='cap'),
               Path(f'M{mx + 2 * s:.2f},{cy - .4:.2f}H{mx + 15 * s:.2f}Q{mx + 14 * s:.2f},{cy + 2.4:.2f} {mx + 9 * s:.2f},{cy + 1.8:.2f}H{mx + 2 * s:.2f}Z', fill='#1A4FB8', alpha=0, name='visor')]
        out.append(('turn', Group(cap, name='capG', px=mx, py=cy)))
    elif act == 'lift':
        lx = hold(out, g, 'armL').px - 7
        rx = hold(out, g, 'armR').px + 7
        ly = my + 6 * s
        bell = [Path(f'M{lx - 3:.2f},{ly:.2f}H{rx + 3:.2f}', stroke='#8D99AB', width=1.8, alpha=0, name='bar')]
        for i, (x, w, h, c) in enumerate(((lx - 1.5, 3, 15, '#E8445A'), (lx - 4.6, 2.6, 11, '#3E7BFA'), (rx - 1.5, 3, 15, '#E8445A'), (rx + 2, 2.6, 11, '#3E7BFA'))):
            bell.append(Path(rrect(x, ly - h / 2, w, h, 1.2), fill=c, stroke='#22252E', width=.4, alpha=0, name=f'plate{i}'))
        out.append(('back', Group(bell, name='bellG', px=mx, py=ly)))
        out.append(('turn', Path(ellipse(g['r'][0] + 8 * s, my - 8 * s, 1.5, 2.1), fill=lin(0, my - 12, 0, my - 6, '#C8ECFF', '#6EC1FF'), alpha=0, name='sweat')))
        for i, side in enumerate((-1, 1)):
            x, y = mx + side * 17 * s, my - 13 * s
            out.append(('turn', Group([Path(f'M{x:.2f},{y:.2f}l{side * 3.4:.2f},-3.4M{x + side * 1.6:.2f},{y + 3.4:.2f}l{side * 4.4:.2f},-1.4', stroke='#FF9F0A', width=1.3, alpha=0, name=f'puff{i}')], name=f'puffG{i}', px=x, py=y)))
    elif act == 'popcorn':
        tx, ty = mx, my + 16 * s
        tub = [Path(f'M{tx - 8:.2f},{ty - 5:.2f}H{tx + 8:.2f}L{tx + 6:.2f},{ty + 8:.2f}H{tx - 6:.2f}Z', fill='#FFFFFF', stroke='#E0A0A8', width=.5, alpha=0, name='tub')]
        for i in range(3):
            a = tx - 6.4 + i * 5.2
            tub.append(Path(f'M{a:.2f},{ty - 5:.2f}H{a + 2.6:.2f}L{a + 2.4 - (i - 1) * .7:.2f},{ty + 8:.2f}H{a + .6 - (i - 1) * .7:.2f}Z', fill='#F0506E', alpha=0, name=f'tubStripe{i}'))
        heap = [Path(circle(tx + dx, ty - 6 + dy, 2.5), fill='#FFF3CF', stroke='#E9C877', width=.4, alpha=0, name=f'heap{i}') for i, (dx, dy) in enumerate(((-6, .2), (-2.4, -1), (1.6, -1.1), (5.6, .1), (-.4, .4)))]
        out.append(('turn', Group(heap + tub, name='tubG', px=tx, py=ty + 8)))
        for i, dx in enumerate((-5, 4, -1)):
            x, y = tx + dx, ty - 6
            pop = [Path(circle(x - 1.1, y, 1.6), fill='#FFF6DC', stroke='#E9C877', width=.35, alpha=0, name=f'corn{i}a'), Path(circle(x + 1.1, y - .5, 1.7), fill='#FFFDF2', stroke='#E9C877', width=.35, alpha=0, name=f'corn{i}b')]
            out.append(('turn', Group(pop, name=f'cornG{i}', px=x, py=y)))
        out.append(('turn', Group([Path(ellipse(mx, my + 7 * s, 2.6 * s, 2.4 * s), fill='#5A2433', alpha=0, name='chew')], name='chewG', px=mx, py=my + 7 * s)))
    elif act == 'coins':
        for i, (dx, r) in enumerate(((-26, 4.2), (-13, 3.4), (2, 4.6), (15, 3.6), (27, 4.2), (-20, 3), (21, 3))):
            x, y = mx + dx * s, 6
            coin = [Path(circle(x, y, r), fill=lin(x, y - r, x, y + r, '#FFE98A', '#F5A623'), stroke='#C97F0A', width=.6, alpha=0, name=f'coin{i}'),
                    Path(circle(x, y, r * .62), stroke='#D98E12', width=.6, alpha=0, name=f'mint{i}'),
                    Path(f'M{x:.2f},{y - r * .34:.2f}V{y + r * .34:.2f}M{x - r * .26:.2f},{y:.2f}H{x + r * .26:.2f}', stroke='#B8720A', width=.8, alpha=0, name=f'mark{i}')]
            out.append(('root', Group([Group(coin, name=f'coinSpin{i}', px=x, py=y)], name=f'coinG{i}', px=x, py=y)))
        for i, (x, y, r) in enumerate(((mx - 22 * s, my - 14 * s, 3), (mx + 23 * s, my - 17 * s, 3.6))):
            out.append(('turn', Group([Path(sparkle(x, y, r), fill='#FFD24D', alpha=0, name=f'tw{i}')], name=f'twG{i}', px=x, py=y)))
    return out


def hold(out, g, name):
    """The arm group [name], whether the character's own or a mitt added for the act: a prop put
    into it moves with the hand."""
    if g['arms']:
        return g['arms'][name]
    return next(p for _, p in out if isinstance(p, Group) and p.name == name)


def _fade(name, prop, ms, a, b, c=None, d=None, peak=1.0, **kw):
    """Invisible, fades up between fractions a and b, stays, and (if c, d) fades out between c and d."""
    frames = [(0, 0), (a, 0), (b, peak)] if a > 0 else [(0, 0), (b, peak)]
    if c is not None:
        frames += [(c, peak), (d, 0)]
        # Always a last keyframe: without one Android fills in a value of its own at the end.
        if d < 1:
            frames.append((1, 0))
    else:
        frames += [(1, peak)]
    return Anim(name, prop, frames, ms, repeat=False, **kw)


def _show_all(root, prefix, ms, a, b, c=None, d=None):
    """Fades every part whose name starts with [prefix] (fills and strokes alike)."""
    out = []
    for n in walk_nodes(root):
        nm = getattr(n, 'name', None)
        if isinstance(n, Path) and nm and nm.startswith(prefix):
            out.append(_fade(nm, 'strokeAlpha' if n.stroke and not n.fill else 'fillAlpha', ms, a, b, c, d))
            if n.stroke and n.fill:
                out.append(_fade(nm, 'strokeAlpha', ms, a, b, c, d))
    return out


def _arm_rest(root):
    arms = {n.name: n.rot for n in walk_nodes(root) if isinstance(n, Group) and n.name in ('armL', 'armR')}
    return arms.get('armL', 200), arms.get('armR', -20)


def act_anims(act, root):
    once = dict(repeat=False)
    l0, r0 = _arm_rest(root)
    mitt = has(root, 'armLMitt')
    out = []
    if act == 'kick':
        ms = 2000
        out += sum((_show_all(root, n, ms, .02, .1, .86, .98) for n in ('shin', 'shoe', 'lace')), [])
        out += _show_all(root, 'ball', ms, 0, .06, .62, .74)
        out += [Anim('leg', 'rotation', [(0, 0), (.12, 0), (.32, 34), (.38, -58), (.46, -66), (.58, -30), (.72, 4), (.8, 0), (1, 0)], ms, **once),
                Anim('turn', 'rotation', [(0, 0), (.3, -6), (.38, 7), (.55, 2), (.75, 0), (1, 0)], ms, **once),
                Anim('actor', 'translateY', [(0, 0), (.3, 1.5), (.4, -4), (.6, 0), (.8, -1.2), (1, 0)], ms, **once),
                Anim('ballG', 'translateX', [(0, 0), (.37, 0), (.5, 14), (.62, 27), (.74, 38), (1, 38)], ms, **once),
                Anim('ballG', 'translateY', [(0, 0), (.37, 0), (.5, -28), (.62, -40), (.74, -38), (1, -38)], ms, **once),
                Anim('ballSpin', 'rotation', [(0, 0), (.37, 0), (.74, 760), (1, 760)], ms, **once),
                Anim('pow', 'fillAlpha', [(0, 0), (.37, 0), (.4, 1), (.55, 0), (1, 0)], ms, **once),
                Anim('powG', 'scaleX', [(0, .3), (.37, .3), (.45, 1.3), (.55, 1), (1, 1)], ms, **once),
                Anim('powG', 'scaleY', [(0, .3), (.37, .3), (.45, 1.3), (.55, 1), (1, 1)], ms, **once),
                Anim('armR', 'rotation', [(0, r0), (.3, r0 + 18), (.4, r0 - 40), (.75, r0 - 30), (1, r0)], ms, **once),
                Anim('armL', 'rotation', [(0, l0), (.3, l0 - 18), (.4, l0 + 40), (.75, l0 + 30), (1, l0)], ms, **once)]
        if has(root, 'happyL'):
            out += [Anim('eyes', 'scaleY', [(0, 1), (.42, 1), (.46, 0), (.9, 0), (.96, 1), (1, 1)], ms, **once)]
            out += [Anim(h, 'strokeAlpha', [(0, 0), (.42, 0), (.46, 1), (.9, 1), (.96, 0), (1, 0)], ms, **once) for h in ('happyL', 'happyR')]
    elif act == 'six_seven':
        ms = 2200
        beats = [i / 8 for i in range(9)]
        lift = 7.5
        # Palms up, the two hands go up and down in turn like a pair of scales (the 67 move).
        def wave(first, amp, rest=0.0):
            return [(0, rest)] + [(b, rest - amp if (i % 2) == first else rest + amp) for i, b in enumerate(beats[1:-1], 1)] + [(1, rest)]
        out += [Anim('armR', 'translateY', wave(1, lift), ms, **once), Anim('armL', 'translateY', wave(0, lift), ms, **once),
                Anim('armR', 'rotation', wave(1, 22, r0 - 12), ms, **once), Anim('armL', 'rotation', wave(0, -22, l0 + 12), ms, **once),
                Anim('turn', 'rotation', wave(1, 4), ms, **once),
                Anim('actor', 'translateY', [(0, 0)] + [(b + .0625, -2) for b in beats[:-1]] + [(1, 0)], ms, **once),
                Anim('actor', 'scaleY', [(0, 1)] + [(b, .96) for b in beats[1:-1]] + [(1, 1)], ms, **once)]
        # The 6 rides the left hand, the 7 the right.
        for nm, first in (('six', 0), ('seven', 1)):
            out += [Anim(nm + 'G', 'translateY', wave(first, lift, 0), ms, **once),
                    Anim(nm + 'G', 'scaleX', [(0, .2), (.1, 1.25), (.18, 1), (1, 1)], ms, **once),
                    Anim(nm + 'G', 'scaleY', [(0, .2), (.1, 1.25), (.18, 1), (1, 1)], ms, **once),
                    Anim(nm + 'G', 'rotation', wave(first, 8, 0), ms, **once)]
            out += [_fade(nm, 'strokeAlpha', ms, 0, .08, .88, .98), _fade(nm + 'Rim', 'strokeAlpha', ms, 0, .08, .88, .98, peak=.9)]
    elif act == 'hat_trick':
        ms = 2400
        out += _show_all(root, 'ball', ms, 0, .05, .62, .7)
        hops = [(0, 0), (.06, -13), (.14, 0), (.22, -15), (.3, 0), (.38, -17), (.46, 0), (.56, -30), (.7, -46), (1, -46)]
        out += [Anim('ballG', 'translateY', hops, ms, **once),
                Anim('ballG', 'translateX', [(0, 0), (.46, 0), (.7, 26), (1, 26)], ms, **once),
                Anim('ballSpin', 'rotation', [(0, 0), (.46, 540), (.7, 900), (1, 900)], ms, **once),
                Anim('actor', 'translateY', [(0, 0), (.13, 1.6), (.16, -1), (.29, 1.6), (.32, -1), (.45, 1.6), (.5, -2.5), (.58, 0),
                                             (.78, 0), (.84, 1.8), (.92, -.6), (1, 0)], ms, **once),
                Anim('hatG', 'translateY', [(0, -26), (.7, -26), (.82, 0), (.88, -2.6), (.94, 0), (1, 0)], ms, **once),
                Anim('hatG', 'scaleY', [(0, 1), (.82, 1), (.86, .8), (.92, 1.06), (1, 1)], ms, **once),
                Anim('hi1', 'fillAlpha', [(0, 0), (.84, 0), (.9, 1), (1, 1)], ms, **once),
                Anim('hi2', 'fillAlpha', [(0, 0), (.88, 0), (.94, 1), (1, 1)], ms, **once)]
        for part in ('brim', 'crown', 'band'):
            out.append(_fade(part, 'fillAlpha', ms, .68, .74))
        for i, at in enumerate((.14, .3, .46)):
            out.append(Anim(f'count{i}', 'fillAlpha', [(0, 0), (at, 0), (at + .03, 1), (.66, 1), (.72, 0), (1, 0)], ms, **once))
        if has(root, 'happyL'):
            out += [Anim('eyes', 'scaleY', [(0, 1), (.8, 1), (.84, 0), (1, 0)], ms, **once)]
            out += [Anim(h, 'strokeAlpha', [(0, 0), (.8, 0), (.84, 1), (1, 1)], ms, **once) for h in ('happyL', 'happyR')]
    elif act == 'ybsg':
        ms = 2000
        out += [Anim('eyes', 'scaleY', [(0, 1), (.08, 0), (.88, 0), (.96, 1), (1, 1)], ms, **once),
                Anim('actor', 'translateY', [(0, 0), (.08, 2), (.22, -10), (.38, 0), (.46, 1.4), (.54, 0), (1, 0)], ms, **once),
                Anim('actor', 'scaleY', [(0, 1), (.08, .86), (.18, 1.12), (.38, .92), (.5, 1), (1, 1)], ms, **once),
                Anim('turn', 'rotation', [(0, 0), (.5, 0), (.56, -4), (.62, 4), (.68, -4), (.74, 4), (.8, 0), (1, 0)], ms, **once),
                Anim('armR', 'rotation', [(0, r0), (.14, r0 - 78), (.5, r0 - 70), (.56, r0 - 84), (.62, r0 - 70), (.68, r0 - 84), (.88, r0 - 70), (1, r0)], ms, **once),
                Anim('armL', 'rotation', [(0, l0), (.14, l0 + 78), (.5, l0 + 70), (.56, l0 + 84), (.62, l0 + 70), (.68, l0 + 84), (.88, l0 + 70), (1, l0)], ms, **once),
                Anim('bangG', 'scaleX', [(0, .2), (.2, .2), (.28, 1.25), (.36, 1), (1, 1)], ms, **once),
                Anim('bangG', 'scaleY', [(0, .2), (.2, .2), (.28, 1.25), (.36, 1), (1, 1)], ms, **once),
                Anim('bangG', 'rotation', [(0, 0), (.36, 0), (.42, 10), (.48, -6), (.54, 0), (1, 0)], ms, **once)]
        for side in ('L', 'R'):
            out += [_fade('star' + side, 'fillAlpha', ms, .02, .1, .88, .96), _fade('star' + side, 'strokeAlpha', ms, .02, .1, .88, .96),
                    Anim('starG' + side, 'scaleX', [(0, .2), (.1, 1.35), (.2, 1), (.6, 1), (.7, 1.2), (.8, 1), (1, 1)], ms, **once),
                    Anim('starG' + side, 'scaleY', [(0, .2), (.1, 1.35), (.2, 1), (.6, 1), (.7, 1.2), (.8, 1), (1, 1)], ms, **once),
                    Anim('starG' + side, 'rotation', [(0, 0), (1, 180 if side == 'L' else -180)], ms, linear=True, **once)]
        out += _show_all(root, 'bang', ms, .2, .26, .9, .98) + _show_all(root, 'dot', ms, .2, .26, .9, .98)
    elif act == 'liu_you_kan':
        ms = 2200
        out += _show_all(root, 'phone', ms, .02, .12, .88, .98) + _show_all(root, 'screen', ms, .02, .12, .88, .98)
        out += [Anim('phoneG', 'translateY', [(0, 10), (.14, 0), (.86, 0), (1, 8)], ms, **once),
                Anim('phoneG', 'rotation', [(0, 0), (.3, -4), (.4, 3), (.5, -4), (.6, 3), (.7, 0), (1, 0)], ms, **once),
                Anim('eyes', 'translateY', [(0, 0), (.12, 1.6), (.7, 1.6), (.78, -.6), (.9, 0), (1, 0)], ms, **once),
                Anim('armR', 'rotation', [(0, r0), (.14, r0 + 52), (.3, r0 + 44), (.4, r0 + 54), (.5, r0 + 44), (.6, r0 + 54), (.86, r0 + 50), (1, r0)], ms, **once),
                Anim('armL', 'rotation', [(0, l0), (.14, l0 - 52), (.35, l0 - 44), (.45, l0 - 54), (.55, l0 - 44), (.65, l0 - 54), (.86, l0 - 50), (1, l0)], ms, **once),
                Anim('bubbleG', 'scaleX', [(0, .2), (.5, .2), (.6, 1.12), (.68, 1), (1, 1)], ms, **once),
                Anim('bubbleG', 'scaleY', [(0, .2), (.5, .2), (.6, 1.12), (.68, 1), (1, 1)], ms, **once),
                Anim('likeG', 'scaleX', [(0, .2), (.74, .2), (.82, 1.45), (.9, 1), (1, 1)], ms, **once),
                Anim('likeG', 'scaleY', [(0, .2), (.74, .2), (.82, 1.45), (.9, 1), (1, 1)], ms, **once),
                Anim('likeG', 'translateY', [(0, 0), (.74, 0), (1, -3)], ms, **once),
                _fade('like', 'fillAlpha', ms, .74, .8, .94, 1)]
        for i in range(3):
            out.append(Anim(f'line{i}', 'fillAlpha', [(0, 0), (.16 + i * .1, 0), (.2 + i * .1, 1), (.88, 1), (.98, 0), (1, 0)], ms, **once))
        out += [_fade('bubble', 'fillAlpha', ms, .5, .56, .92, 1), _fade('bubble', 'strokeAlpha', ms, .5, .56, .92, 1)]
        for i in range(3):
            out.append(Anim(f'dot{i}', 'fillAlpha', [(0, 0), (.56, 0), (.6 + i * .04, 1), (.7 + i * .04, .35), (.8 + i * .04, 1), (.92, 1), (1, 0)], ms, **once))
    elif act == 'yawn':
        ms = 2400
        out += [Anim('eyes', 'scaleY', [(0, 1), (.12, .12), (.8, .12), (.9, 1), (1, 1)], ms, **once),
                Anim('yawnG', 'scaleX', [(0, .2), (.12, .5), (.36, 1.1), (.62, 1), (.76, .2), (1, .2)], ms, **once),
                Anim('yawnG', 'scaleY', [(0, .2), (.12, .5), (.36, 1.2), (.62, 1.05), (.76, .2), (1, .2)], ms, **once),
                _fade('yawnMouth', 'fillAlpha', ms, .04, .12, .7, .78), _fade('tongue', 'fillAlpha', ms, .2, .3, .64, .72),
                Anim('actor', 'scaleY', [(0, 1), (.36, 1.08), (.62, 1.06), (.8, .96), (.9, 1), (1, 1)], ms, **once),
                Anim('actor', 'scaleX', [(0, 1), (.36, .95), (.62, .96), (.8, 1.03), (.9, 1), (1, 1)], ms, **once),
                Anim('turn', 'rotation', [(0, 0), (.4, -3), (.62, 3), (.8, 0), (1, 0)], ms, **once),
                Anim('armR', 'rotation', [(0, r0), (.34, r0 - 82), (.62, r0 - 76), (.8, r0), (1, r0)], ms, **once),
                Anim('armL', 'rotation', [(0, l0), (.34, l0 + 82), (.62, l0 + 76), (.8, l0), (1, l0)], ms, **once),
                Anim('zedG', 'translateY', [(0, 2), (.5, 2), (1, -9)], ms, linear=True, **once),
                Anim('zedG', 'translateX', [(0, 0), (.5, 0), (.75, 2), (1, -1)], ms, **once),
                _fade('zed', 'strokeAlpha', ms, .5, .6, .9, 1), _fade('zedRim', 'strokeAlpha', ms, .5, .6, .9, 1, peak=.9),
                _fade('tear', 'fillAlpha', ms, .5, .6, .82, .9)]
    elif act == 'aura':
        ms = 2400
        out += [Anim('shadesG', 'translateY', [(0, -22), (.16, -22), (.3, 1.2), (.36, -.6), (.42, 0), (1, 0)], ms, **once),
                Anim('shadesG', 'rotation', [(0, -14), (.16, -14), (.3, 3), (.42, 0), (1, 0)], ms, **once),
                Anim('turn', 'rotation', [(0, 0), (.3, 0), (.4, -5), (.85, -4), (1, 0)], ms, **once),
                Anim('actor', 'translateY', [(0, 0), (.3, 0), (.36, 1.6), (.46, -2.2), (.56, 0), (1, 0)], ms, **once),
                Anim('armR', 'rotation', [(0, r0), (.34, r0), (.46, r0 + 34), (.88, r0 + 30), (1, r0)], ms, **once),
                Anim('armL', 'rotation', [(0, l0), (.34, l0), (.46, l0 - 34), (.88, l0 - 30), (1, l0)], ms, **once),
                Anim('glint', 'strokeAlpha', [(0, 0), (.5, 0), (.56, 1), (.66, 0), (.78, 1), (.86, 0), (1, 0)], ms, **once),
                Anim('glowG', 'scaleX', [(0, .6), (.4, .6), (.6, 1.1), (.8, .96), (1, 1.04)], ms, **once),
                Anim('glowG', 'scaleY', [(0, .6), (.4, .6), (.6, 1.1), (.8, .96), (1, 1.04)], ms, **once),
                _fade('glow', 'fillAlpha', ms, .38, .5, .9, 1)]
        for part in ('lensL', 'lensR'):
            out.append(_fade(part, 'fillAlpha', ms, .14, .2, .92, 1))
        out.append(_fade('bridge', 'strokeAlpha', ms, .14, .2, .92, 1))
        for i in range(2):
            at = .4 + i * .14
            out += [Anim(f'ringG{i}', 'scaleX', [(0, .7), (at, .7), (at + .3, 1.18), (1, 1.18)], ms, **once),
                    Anim(f'ringG{i}', 'scaleY', [(0, .7), (at, .7), (at + .3, 1.18), (1, 1.18)], ms, **once),
                    Anim(f'ring{i}', 'strokeAlpha', [(0, 0), (at, 0), (at + .06, .9), (at + .3, 0), (1, 0)], ms, **once)]
        for i in range(3):
            at = .42 + i * .1
            out += [Anim(f'tw{i}', 'fillAlpha', [(0, 0), (at, 0), (at + .06, 1), (at + .16, .2), (at + .24, 1), (min(.98, at + .4), 0), (1, 0)], ms, **once),
                    Anim(f'twG{i}', 'rotation', [(0, 0), (1, 90)], ms, linear=True, **once)]
    elif act == 'chill':
        ms = 2600
        out += [Anim('eyes', 'scaleY', [(0, 1), (.1, .42), (.9, .42), (1, 1)], ms, **once),
                Anim('turn', 'rotation', [(0, 0), (.25, -4), (.5, 3), (.75, -3), (1, 0)], ms, **once),
                Anim('actor', 'translateY', [(0, 0), (.25, -1.2), (.5, 0), (.75, -1.2), (1, 0)], ms, **once),
                Anim('cupG', 'translateY', [(0, 9), (.12, 0), (.88, 0), (1, 6)], ms, **once),
                Anim('cupG', 'rotation', [(0, 0), (.3, -6), (.55, -10), (.7, -6), (1, 0)], ms, **once),
                Anim('armR', 'rotation', [(0, r0), (.12, r0 - 26), (.55, r0 - 34), (.88, r0 - 26), (1, r0)], ms, **once),
                Anim('sipG', 'translateX', [(0, 0), (.3, 0), (.5, 1.2), (.7, 2.4), (1, 2.4)], ms, **once),
                Anim('sipG', 'translateY', [(0, 6), (.3, 6), (.5, 3), (.7, 0), (1, 0)], ms, **once),
                Anim('sip', 'fillAlpha', [(0, 0), (.3, 0), (.36, 1), (.66, 1), (.72, 0), (1, 0)], ms, **once)]
        for part in ('cup', 'lid'):
            out += [_fade(part, 'fillAlpha', ms, .02, .12, .88, .98), _fade(part, 'strokeAlpha', ms, .02, .12, .88, .98)]
        out.append(_fade('straw', 'strokeAlpha', ms, .02, .12, .88, .98))
        out += [_fade(f'pearl{i}', 'fillAlpha', ms, .02, .12, .88, .98) for i in range(4)]
        for i in range(2):
            at = .2 + i * .25
            out += [Anim(f'noteG{i}', 'translateY', [(0, 3), (at, 3), (min(1, at + .55), -9), (1, -9)], ms, **once),
                    Anim(f'noteG{i}', 'rotation', [(0, -10), (at, -10), (at + .2, 10), (at + .4, -8), (1, 0)], ms, **once),
                    _fade(f'noteHead{i}', 'fillAlpha', ms, at, at + .08, at + .4, min(1, at + .55)),
                    _fade(f'noteStem{i}', 'strokeAlpha', ms, at, at + .08, at + .4, min(1, at + .55))]
    elif act == 'sneaky':
        ms = 2400
        xs = [(0, 0), (.08, 0), (.2, -6), (.3, -6), (.45, 6), (.55, 6), (.7, -3), (.8, -3), (.92, 0), (1, 0)]
        hops = [(0, 0), (.08, 0)] + [(f, -1.6 if i % 2 == 0 else 0) for i, f in enumerate((.12, .16, .2, .26, .33, .39, .45, .5, .58, .64, .7, .8, .86, .92))] + [(1, 0)]
        out += [Anim('actor', 'translateX', xs, ms, **once), Anim('actor', 'translateY', hops, ms, **once),
                Anim('actor', 'scaleY', [(0, 1), (.08, .88), (.92, .88), (1, 1)], ms, **once),
                Anim('actor', 'scaleX', [(0, 1), (.08, 1.06), (.92, 1.06), (1, 1)], ms, **once),
                Anim('shadow', 'translateX', xs, ms, **once),
                Anim('eyes', 'translateX', [(0, 0), (.1, -2.6), (.26, -2.6), (.32, 2.6), (.52, 2.6), (.58, -2.6), (.78, -2.6), (.86, 0), (1, 0)], ms, **once),
                Anim('eyes', 'scaleY', [(0, 1), (.08, .7), (.92, .7), (1, 1)], ms, **once),
                Anim('turn', 'rotation', [(0, 0), (.2, -5), (.45, 5), (.7, -3), (.92, 0), (1, 0)], ms, **once),
                Anim('armR', 'rotation', [(0, r0), (.1, r0 + 40), (.9, r0 + 40), (1, r0)], ms, **once),
                Anim('armL', 'rotation', [(0, l0), (.1, l0 - 40), (.9, l0 - 40), (1, l0)], ms, **once),
                _fade('sweat', 'fillAlpha', ms, .3, .38, .86, .96),
                _fade('dots', 'strokeAlpha', ms, .12, .2, .86, .96), _fade('dotsRim', 'strokeAlpha', ms, .12, .2, .86, .96, peak=.9)]
    elif act == 'open_mind':
        ms = 2000
        out += [Anim('armR', 'rotation', [(0, r0), (.14, r0 + 16), (.3, r0 - 52), (.85, r0 - 46), (1, r0)], ms, **once),
                Anim('armL', 'rotation', [(0, l0), (.14, l0 - 16), (.3, l0 + 52), (.85, l0 + 46), (1, l0)], ms, **once),
                Anim('armR', 'translateX', [(0, 0), (.3, 3.4), (.85, 3), (1, 0)], ms, **once),
                Anim('armL', 'translateX', [(0, 0), (.3, -3.4), (.85, -3), (1, 0)], ms, **once),
                Anim('actor', 'scaleX', [(0, 1), (.14, .94), (.32, 1.1), (.46, .98), (.6, 1.02), (1, 1)], ms, **once),
                Anim('actor', 'scaleY', [(0, 1), (.14, .92), (.32, 1.08), (.46, .99), (.6, 1.01), (1, 1)], ms, **once),
                Anim('actor', 'translateY', [(0, 0), (.14, 1.4), (.32, -6), (.5, 0), (1, 0)], ms, **once),
                Anim('raysG', 'scaleX', [(0, .5), (.28, .5), (.6, 1.25), (1, 1.3)], ms, **once),
                Anim('raysG', 'scaleY', [(0, .5), (.28, .5), (.6, 1.25), (1, 1.3)], ms, **once),
                Anim('raysG', 'rotation', [(0, 0), (1, 30)], ms, linear=True, **once),
                Anim('rays', 'strokeAlpha', [(0, 0), (.28, 0), (.36, 1), (.7, .8), (.95, 0), (1, 0)], ms, **once),
                Anim('waveG', 'scaleX', [(0, .8), (.3, .8), (.75, 1.5), (1, 1.5)], ms, **once),
                Anim('waveG', 'scaleY', [(0, .8), (.3, .8), (.75, 1.5), (1, 1.5)], ms, **once),
                Anim('wave', 'strokeAlpha', [(0, 0), (.3, 0), (.36, .9), (.75, 0), (1, 0)], ms, **once)]
        for i in range(2):
            at = .34 + i * .1
            out.append(Anim(f'tw{i}', 'fillAlpha', [(0, 0), (at, 0), (at + .06, 1), (at + .3, .3), (min(.98, at + .5), 0), (1, 0)], ms, **once))
        if has(root, 'happyL'):
            out += [Anim('eyes', 'scaleY', [(0, 1), (.28, 1), (.32, 0), (.86, 0), (.92, 1), (1, 1)], ms, **once)]
            out += [Anim(h, 'strokeAlpha', [(0, 0), (.28, 0), (.32, 1), (.86, 1), (.92, 0), (1, 0)], ms, **once) for h in ('happyL', 'happyR')]
    elif act == 'study':
        ms = 2600
        for n in ('rimL', 'rimR', 'rimBridge', 'cover', 'page', 'textLines'):
            out += _show_all(root, n, ms, .02, .1, .9, 1) if n in ('cover', 'page', 'textLines') else _show_all(root, n, ms, .1, .15, .9, 1)
        out = list({(a.target, a.prop): a for a in out}.values())
        out += [Anim('glassesG', 'translateY', [(0, -20), (.1, -20), (.22, 1), (.27, -.6), (.32, 0), (1, 0)], ms, **once),
                Anim('bookG', 'translateY', [(0, 12), (.02, 12), (.14, -1), (.2, 0), (.9, 0), (1, 10)], ms, **once),
                Anim('eyes', 'translateY', [(0, 0), (.3, 1.6), (.74, 1.6), (.8, -.8), (.92, 0), (1, 0)], ms, **once),
                Anim('eyes', 'translateX', [(0, 0), (.3, -1.4), (.42, 1.4), (.46, -1.4), (.58, 1.4), (.62, -1.4), (.74, 1.2), (.8, 0), (1, 0)], ms, **once),
                Anim('turn', 'rotation', [(0, 0), (.34, 2.5), (.5, -2.5), (.66, 2.5), (.78, 0), (1, 0)], ms, **once),
                Anim('actor', 'translateY', [(0, 0), (.4, 1), (.56, 0), (.7, 1), (.78, -5), (.88, 0), (1, 0)], ms, **once),
                Anim('leafG', 'scaleX', [(0, 1), (.38, 1), (.48, -1), (.5, 1), (.6, 1), (.7, -1), (1, -1)], ms, **once),
                Anim('leaf', 'fillAlpha', [(0, 0), (.36, 0), (.38, 1), (.47, 1), (.485, 0), (.58, 0), (.6, 1), (.69, 1), (.71, 0), (1, 0)], ms, **once),
                Anim('leaf', 'strokeAlpha', [(0, 0), (.36, 0), (.38, 1), (.47, 1), (.485, 0), (.58, 0), (.6, 1), (.69, 1), (.71, 0), (1, 0)], ms, **once),
                Anim('bulbG', 'scaleX', [(0, .2), (.74, .2), (.82, 1.3), (.88, 1), (1, 1)], ms, **once),
                Anim('bulbG', 'scaleY', [(0, .2), (.74, .2), (.82, 1.3), (.88, 1), (1, 1)], ms, **once),
                Anim('armR', 'rotation', [(0, r0), (.12, r0 + 48), (.88, r0 + 48), (1, r0)], ms, **once),
                Anim('armL', 'rotation', [(0, l0), (.12, l0 - 48), (.88, l0 - 48), (1, l0)], ms, **once)]
        out += _show_all(root, 'bulb', ms, .74, .78, .94, 1)
    elif act == 'hot':
        ms = 2600
        wag = [(0, r0), (.08, r0 - 8)] + [(.08 + .07 * i, r0 - (22 if i % 2 else 2)) for i in range(1, 12)] + [(.92, r0 - 8), (1, r0)]
        swish = [(0, 6), (.08, 6)] + [(.08 + .07 * i, -26 if i % 2 else 20) for i in range(1, 12)] + [(.92, 6), (1, 6)]
        out.append(Anim('fanG', 'rotation', swish, ms, **once))
        out += [Anim('armR', 'rotation', wag, ms, **once), Anim('armL', 'rotation', [(0, l0), (.2, l0 - 26), (.85, l0 - 30), (1, l0)], ms, **once),
                Anim('actor', 'scaleY', [(0, 1), (.2, .93), (.5, .9), (.8, .93), (1, 1)], ms, **once),
                Anim('actor', 'scaleX', [(0, 1), (.2, 1.04), (.5, 1.07), (.8, 1.04), (1, 1)], ms, **once),
                Anim('turn', 'rotation', [(0, 0), (.25, 4), (.5, -3), (.75, 4), (1, 0)], ms, **once),
                Anim('eyes', 'scaleY', [(0, 1), (.12, .45), (.88, .45), (1, 1)], ms, **once)]
        out += _show_all(root, 'fan', ms, 0, .07, .9, 1)
        for i in range(3):
            at = .1 + .16 * i
            out += [Anim(f'beadG{i}', 'translateY', [(0, -2), (at, -2), (min(1, at + .4), 15), (1, 15)], ms, **once),
                    _fade(f'bead{i}', 'fillAlpha', ms, at, at + .06, at + .28, at + .4),
                    Anim(f'heatG{i}', 'translateY', [(0, 5), (at * .8, 5), (min(1, at * .8 + .55), -6), (1, -6)], ms, linear=True, **once),
                    _fade(f'heat{i}', 'strokeAlpha', ms, at * .8, at * .8 + .12, at * .8 + .38, at * .8 + .55)]
        if has(root, 'cheekL'):
            out += [Anim(c, 'fillAlpha', [(0, .75), (.15, 1), (.85, 1), (1, .75)], ms, **once) for c in ('cheekL', 'cheekR')]
    elif act == 'cool':
        ms = 2600
        for n in ('tumbler', 'tea', 'ice', 'straw'):
            out += _show_all(root, n, ms, .02, .1, .9, 1)
        shake = [(0, 0), (.5, 0)] + [(.5 + .025 * i, 1.5 * (1 if i % 2 else -1) * (1 - i / 11)) for i in range(1, 10)] + [(.75, 0), (1, 0)]
        out += [Anim('tumblerG', 'translateY', [(0, 9), (.1, 0), (.9, 0), (1, 7)], ms, **once),
                Anim('tumblerG', 'rotation', [(0, 0), (.16, 0), (.26, -16), (.42, -20), (.52, 0), (1, 0)], ms, **once),
                Anim('tumblerG', 'translateX', [(0, 0), (.16, 0), (.26, -5), (.42, -6), (.52, 0), (1, 0)], ms, **once),
                Anim('armR', 'rotation', [(0, r0), (.1, r0 - 18), (.26, r0 - 34), (.42, r0 - 36), (.52, r0 - 18), (.9, r0 - 18), (1, r0)], ms, **once),
                Anim('armL', 'rotation', [(0, l0), (.5, l0), (.58, l0 + 48), (.86, l0 + 42), (1, l0)], ms, **once),
                Anim('actor', 'translateX', shake, ms, **once),
                Anim('actor', 'scaleY', [(0, 1), (.42, .97), (.56, 1.08), (.7, 1), (1, 1)], ms, **once),
                Anim('turn', 'rotation', [(0, 0), (.26, 4), (.42, 5), (.54, -3), (.7, 0), (1, 0)], ms, **once),
                Anim('breathG', 'translateX', [(0, 0), (.6, 0), (.9, -9), (1, -9)], ms, **once),
                Anim('breathG', 'scaleX', [(0, .5), (.6, .5), (.9, 1.5), (1, 1.5)], ms, **once),
                Anim('breathG', 'scaleY', [(0, .5), (.6, .5), (.9, 1.5), (1, 1.5)], ms, **once),
                _fade('breath0', 'fillAlpha', ms, .6, .66, .78, .92), _fade('breath1', 'fillAlpha', ms, .62, .7, .78, .92)]
        for i in range(5):
            at = .52 + .02 * i
            out += [_fade(f'frost{i}', 'strokeAlpha', ms, at, at + .05, .84, .96),
                    Anim(f'frostG{i}', 'scaleX', [(0, .1), (at, .1), (at + .1, 1.35), (at + .18, 1), (1, .8)], ms, **once),
                    Anim(f'frostG{i}', 'scaleY', [(0, .1), (at, .1), (at + .1, 1.35), (at + .18, 1), (1, .8)], ms, **once),
                    Anim(f'frostG{i}', 'rotation', [(0, 0), (at, 0), (1, 120 if i % 2 else -120)], ms, **once)]
        if has(root, 'happyL'):
            out += [Anim('eyes', 'scaleY', [(0, 1), (.18, .4), (.44, .4), (.52, 0), (.88, 0), (.95, 1), (1, 1)], ms, **once)]
            out += [Anim(h, 'strokeAlpha', [(0, 0), (.5, 0), (.54, 1), (.88, 1), (.93, 0), (1, 0)], ms, **once) for h in ('happyL', 'happyR')]
    elif act == 'home_run':
        ms = 2400
        out += _show_all(root, 'bat', ms, 0, .06, .9, 1) + _show_all(root, 'cap', ms, .02, .06, .92, 1) + _show_all(root, 'visor', ms, .02, .06, .92, 1)
        out += _show_all(root, 'ball', ms, .2, .24, .66, .74)
        out += [Anim('capG', 'translateY', [(0, -14), (.02, -14), (.12, .8), (.16, 0), (1, 0)], ms, **once),
                Anim('armR', 'rotation', [(0, r0), (.12, r0 - 40), (.2, r0 - 62), (.26, r0 - 54), (.33, r0 - 70), (.4, r0 + 34), (.46, r0 + 52), (.62, r0 + 40), (.8, r0 - 30), (.92, r0 - 20), (1, r0)], ms, **once),
                Anim('turn', 'rotation', [(0, 0), (.2, -6), (.33, -9), (.42, 10), (.56, 6), (.7, 0), (1, 0)], ms, **once),
                Anim('actor', 'translateY', [(0, 0), (.33, 1.6), (.42, -1), (.6, 0), (.68, 1.2), (.76, -7), (.86, 0), (1, 0)], ms, **once),
                Anim('ballG', 'translateX', [(0, 34), (.2, 34), (.38, 0), (.52, 14), (.66, 26), (.74, 32), (1, 32)], ms, linear=True, **once),
                Anim('ballG', 'translateY', [(0, -10), (.2, -10), (.38, 0), (.52, -30), (.66, -50), (.74, -58), (1, -58)], ms, linear=True, **once),
                Anim('ballG', 'scaleX', [(0, .8), (.38, 1.05), (.74, .5), (1, .5)], ms, **once), Anim('ballG', 'scaleY', [(0, .8), (.38, 1.05), (.74, .5), (1, .5)], ms, **once),
                Anim('ballSpin', 'rotation', [(0, 0), (.38, -360), (.74, 900), (1, 900)], ms, linear=True, **once),
                Anim('pow', 'fillAlpha', [(0, 0), (.375, 0), (.4, 1), (.52, 0), (1, 0)], ms, **once),
                Anim('powG', 'scaleX', [(0, .2), (.375, .2), (.45, 1.35), (1, 1.35)], ms, **once), Anim('powG', 'scaleY', [(0, .2), (.375, .2), (.45, 1.35), (1, 1.35)], ms, **once),
                Anim('powG', 'rotation', [(0, 0), (1, 60)], ms, linear=True, **once),
                Anim('eyes', 'translateX', [(0, 0), (.2, 2), (.38, 1.6), (.6, 2), (.7, 0), (1, 0)], ms, **once)]
        if has(root, 'happyL'):
            out += [Anim('eyes', 'scaleY', [(0, 1), (.64, 1), (.68, 0), (.9, 0), (.95, 1), (1, 1)], ms, **once)]
            out += [Anim(h, 'strokeAlpha', [(0, 0), (.64, 0), (.68, 1), (.9, 1), (.94, 0), (1, 0)], ms, **once) for h in ('happyL', 'happyR')]
    elif act == 'lift':
        ms = 2800
        reps = lambda lo, hi: [(0, lo), (.12, lo), (.24, hi), (.32, hi), (.4, lo), (.5, hi), (.57, hi), (.65, lo), (.76, hi), (.88, hi), (.96, lo), (1, lo)]
        out += _show_all(root, 'bar', ms, 0, .06, .94, 1) + _show_all(root, 'plate', ms, 0, .06, .94, 1)
        out += [Anim('bellG', 'translateY', reps(4, -27), ms, **once), Anim('bellG', 'rotation', [(0, 0), (.24, 1.5), (.4, -1), (.5, 1.5), (.76, -2), (.82, 2), (.88, 0), (1, 0)], ms, **once),
                Anim('armR', 'rotation', reps(r0, r0 - 66), ms, **once), Anim('armL', 'rotation', reps(l0, l0 + 66), ms, **once),
                Anim('actor', 'scaleY', reps(.93, 1.06), ms, **once), Anim('actor', 'scaleX', reps(1.05, .97), ms, **once),
                _fade('sweat', 'fillAlpha', ms, .4, .46, .86, .94)]
        for i in range(2):
            out += [Anim(f'puff{i}', 'strokeAlpha', [(0, 0), (.22, 0), (.26, 1), (.36, 0), (.48, 0), (.52, 1), (.61, 0), (.74, 0), (.78, 1), (.9, 0), (1, 0)], ms, **once)]
        out += [Anim('eyes', 'scaleY', [(0, 1), (.14, .3), (.24, 1), (.42, .3), (.5, 1), (.67, .3), (.76, 1), (1, 1)], ms, **once)]
    elif act == 'popcorn':
        ms = 2600
        out += _show_all(root, 'tub', ms, .02, .1, .9, 1) + _show_all(root, 'heap', ms, .02, .1, .9, 1)
        out += [Anim('tubG', 'translateY', [(0, 12), (.1, -1), (.15, 0), (.9, 0), (1, 10)], ms, **once),
                Anim('tubG', 'rotation', [(0, 0), (.24, -4), (.34, 3), (.48, -4), (.58, 3), (.72, -3), (.82, 0), (1, 0)], ms, **once),
                Anim('eyes', 'translateX', [(0, 0), (.16, -2.2), (.34, -2.2), (.42, 2.2), (.62, 2.2), (.7, -2), (.84, 0), (1, 0)], ms, **once),
                Anim('armR', 'rotation', [(0, r0), (.12, r0 + 46), (.9, r0 + 46), (1, r0)], ms, **once), Anim('armL', 'rotation', [(0, l0), (.12, l0 - 46), (.9, l0 - 46), (1, l0)], ms, **once),
                Anim('turn', 'rotation', [(0, 0), (.3, -2.5), (.55, 2.5), (.8, 0), (1, 0)], ms, **once)]
        chew = [(0, .1)]
        op = [(0, 0)]
        for i in range(3):
            at = .18 + .23 * i
            tox = (5, -4, 1)[i]
            out += [Anim(f'cornG{i}', 'translateY', [(0, 0), (at, 0), (at + .07, -17 * 1.0), (at + .13, -10), (1, -10)], ms, **once),
                    Anim(f'cornG{i}', 'translateX', [(0, 0), (at, 0), (at + .13, tox), (1, tox)], ms, linear=True, **once),
                    Anim(f'cornG{i}', 'rotation', [(0, 0), (at, 0), (at + .13, 200), (1, 200)], ms, linear=True, **once)]
            for part in ('a', 'b'):
                out += [Anim(f'corn{i}{part}', pr, [(0, 0), (at, 0), (at + .02, 1), (at + .12, 1), (at + .14, 0), (1, 0)], ms, **once) for pr in ('fillAlpha', 'strokeAlpha')]
            chew += [(at + .08, .1), (at + .12, 1.2), (at + .15, .3), (at + .18, .8), (at + .21, .1)]
            op += [(at + .06, 0), (at + .09, 1), (at + .2, 1), (at + .22, 0)]
        out += [Anim('chewG', 'scaleY', chew + [(1, .1)], ms, **once), Anim('chew', 'fillAlpha', op + [(1, 0)], ms, **once)]
    elif act == 'coins':
        ms = 2600
        for i in range(7):
            at = (.02, .12, .06, .18, .1, .3, .34)[i]
            end = at + .5
            out += [Anim(f'coinG{i}', 'translateY', [(0, -14), (at, -14), (at + .38, 80), (at + .45, 73), (end, 80), (1, 80)], ms, **once),
                    Anim(f'coinSpin{i}', 'scaleX', [(0, 1), (at, 1)] + [(at + .055 * j, 1 if j % 2 == 0 else .12) for j in range(1, 8)] + [(end, 1), (1, 1)], ms, **once)]
            for nm, props in ((f'coin{i}', ('fillAlpha', 'strokeAlpha')), (f'mint{i}', ('strokeAlpha',)), (f'mark{i}', ('strokeAlpha',))):
                out += [_fade(nm, pr, ms, at, at + .04, min(.88, end + .06), min(.97, end + .16)) for pr in props]
        out += [Anim('armR', 'rotation', [(0, r0), (.1, r0 - 62), (.3, r0 - 78), (.5, r0 - 62), (.7, r0 - 78), (.88, r0 - 60), (1, r0)], ms, **once),
                Anim('armL', 'rotation', [(0, l0), (.1, l0 + 62), (.3, l0 + 78), (.5, l0 + 62), (.7, l0 + 78), (.88, l0 + 60), (1, l0)], ms, **once),
                Anim('actor', 'translateY', [(0, 0), (.08, 1.4), (.2, -6), (.32, 0), (.44, -5), (.56, 0), (.68, -4), (.8, 0), (1, 0)], ms, **once),
                Anim('tw0', 'fillAlpha', [(0, 0), (.3, 0), (.36, 1), (.5, 0), (.6, 1), (.8, 0), (1, 0)], ms, **once), Anim('tw1', 'fillAlpha', [(0, 0), (.4, 0), (.46, 1), (.6, 0), (.7, 1), (.9, 0), (1, 0)], ms, **once)]
        if has(root, 'happyL'):
            out += [Anim('eyes', 'scaleY', [(0, 1), (.1, 1), (.14, 0), (.88, 0), (.94, 1), (1, 1)], ms, **once)]
            out += [Anim(h, 'strokeAlpha', [(0, 0), (.1, 0), (.14, 1), (.88, 1), (.93, 0), (1, 0)], ms, **once) for h in ('happyL', 'happyR')]
    if mitt:
        out += [_fade('armLMitt', 'fillAlpha', ms, 0, .06, .9, 1), _fade('armRMitt', 'fillAlpha', ms, 0, .06, .9, 1)]
    out += _show_all(root, 'armLGlove', ms, 0, .06, .9, 1) + _show_all(root, 'armRGlove', ms, 0, .06, .9, 1)
    return out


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
           'android:paddingEnd="8dp" android:paddingTop="2dp" android:paddingBottom="2dp" android:maxLines="2" android:gravity="center" android:ellipsize="end" '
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

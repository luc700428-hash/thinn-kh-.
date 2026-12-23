"""The workshop's clay: shapes made from curves, with colour, bones and soft edges for the app's 3D world.
Everything the game shows is modelled here by code; nothing is taken from anywhere else."""
import numpy as np, struct
V = lambda *a: np.array(a, float)
# How finely everything is built; the app's files are made with QUALITY=.74, pictures for looking at the shapes with 1.
import os
QUALITY = float(os.environ.get('QUALITY', '.74'))
def fine(n, least=6): return n if QUALITY >= 1 or n <= least else max(least, int(round(n * QUALITY)))
def lerp(a, b, k): return a + (b - a) * k
def sstep(a, b, x): t = np.clip((x - a) / (b - a), 0, 1); return t * t * (3 - 2 * t)
def norm(v): return v / np.maximum(np.linalg.norm(v, axis=-1, keepdims=True), 1e-9)
def hexc(h):
    if not isinstance(h, str): return np.asarray(h, float)
    h = h.lstrip('#'); return np.array([int(h[i:i + 2], 16) / 255 for i in (0, 2, 4)])
class RNG(np.random.RandomState): pass

def spline(p, sub):
    """Catmull–Rom through rows of p, sub steps between each."""
    p = np.asarray(p, float); n = len(p)
    if sub <= 1 or n < 3: return p
    e = np.vstack([2 * p[0] - p[1], p, 2 * p[-1] - p[-2]]); out = []
    for i in range(n - 1):
        a, b, c, d = e[i], e[i + 1], e[i + 2], e[i + 3]
        for k in range(sub): t = k / sub; out.append(.5 * (2 * b + (c - a) * t + (2 * a - 5 * b + 4 * c - d) * t * t + (3 * b - a - 3 * c + d) * t ** 3))
    out.append(p[-1]); return np.array(out)

class Mesh:
    """Points and triangles; every array has one row per point."""
    def __init__(s, pos, tri, col=(1, 1, 1), uv=None, pal=0, mat=0):
        s.p = np.asarray(pos, float).reshape(-1, 3); n = len(s.p); s.t = np.asarray(tri, int).reshape(-1, 3); c = np.asarray(col, float); s.c = np.tile(c, (n, 1)) if c.ndim == 1 else c.copy(); s.uv = np.zeros((n, 2)) if uv is None else np.asarray(uv, float).copy()
        s.pal = np.full(n, pal); s.mat = np.full(n, mat); s.glow = np.zeros(n); s.sway = np.zeros(n); s.ao = np.ones(n); s.out = np.ones(n); s.b = np.zeros((n, 4), int); s.w = np.zeros((n, 4)); s.w[:, 0] = 1; s.crease = 50.; s.nfix = None; s.part = 'body'; s.keepn = None
    def copy(s): import copy; return copy.deepcopy(s)
    # ---- moving it about
    def move(s, x=0, y=0, z=0): s.p = s.p + V(x, y, z); return s
    def scale(s, x, y=None, z=None): s.p = s.p * V(x, x if y is None else y, x if z is None else z); s._flat(); (x * (x if y is None else y) * (x if z is None else z) < 0) and s.flip(); return s
    def _flat(s): s.nfix = None; s.sfix = None
    def flip(s):
        s.t = s.t[:, ::-1]
        if s.nfix is not None: s.nfix = -s.nfix; s.sfix = -s.sfix
        return s
    def rot(s, x=0, y=0, z=0, at=(0, 0, 0)):
        R = rotm(x, y, z); s.p = (s.p - V(*at)) @ R.T + V(*at)
        if s.nfix is not None: s.nfix = s.nfix @ R.T; s.sfix = s.sfix @ R.T
        return s
    def warp(s, f): s._flat(); s.p = np.array([f(q) for q in s.p]); return s
    def mapx(s, f): s._flat(); s.p = f(s.p); return s
    # ---- how it looks
    def color(s, c, pal=None): s.c[:] = hexc(c) if isinstance(c, str) else c; s.pal[:] = s.pal if pal is None else pal; return s
    def paint(s, f): s.c = np.clip(f(s.p, s.c), 0, 2); return s
    def grade(s, axis, a, b, ca, cb): k = sstep(a, b, s.p[:, axis])[:, None]; ca = hexc(ca) if isinstance(ca, str) else np.array(ca); cb = hexc(cb) if isinstance(cb, str) else np.array(cb); s.c = s.c * (ca + (cb - ca) * k); return s
    def kind(s, mat=None, pal=None, glow=None, out=None, crease=None, part=None, sway=None):
        if mat is not None: s.mat[:] = mat
        if pal is not None: s.pal[:] = pal
        if glow is not None: s.glow[:] = glow
        if out is not None: s.out[:] = out
        if crease is not None: s.crease = crease
        if part is not None: s.part = part
        if sway is not None: s.sway[:] = sway(s.p) if callable(sway) else sway
        return s
    def noise(s, amp, freq=3., seed=1): n = vnoise(s.p * freq, seed) - .5; s.p = s.p + s.normals() * (n * 2 * amp)[:, None]; return s
    # ---- bones
    def bone(s, i): s.b[:] = 0; s.w[:] = 0; s.b[:, 0] = i; s.w[:, 0] = 1; return s
    def chain(s, joints, bones, blend=.05):
        """Along a line of joints: every point goes with the piece it is nearest to, softly over [blend] at each joint."""
        J = np.asarray(joints, float); L = np.linalg.norm(np.diff(J, axis=0), axis=1); at = np.concatenate([[0], np.cumsum(L)]); best = np.full(len(s.p), 1e9); u = np.zeros(len(s.p))
        for i in range(len(J) - 1): d = (J[i + 1] - J[i]) / max(L[i], 1e-9); k = (s.p - J[i]) @ d; k = np.clip(k, -9 if i == 0 else 0, 9 if i == len(J) - 2 else L[i]); q = np.linalg.norm(s.p - (J[i] + k[:, None] * d), axis=1); m = q < best - 1e-9; best[m] = q[m]; u[m] = at[i] + k[m]
        W = np.zeros((len(s.p), len(bones))); bl = blend if np.ndim(blend) else [blend] * (len(bones) + 1)
        for i in range(len(bones)): lo = sstep(at[i] - bl[i], at[i] + bl[i], u) if i > 0 else np.ones(len(u)); hi = 1 - sstep(at[i + 1] - bl[i + 1], at[i + 1] + bl[i + 1], u) if i < len(bones) - 1 else np.ones(len(u)); W[:, i] = lo * hi
        return s.weights(W, bones)
    def weights(s, W, bones):
        W = np.asarray(W, float); B = np.asarray(bones); o = np.argsort(-W, axis=1)[:, :4]; k = min(4, W.shape[1]); s.b[:] = 0; s.w[:] = 0; s.b[:, :k] = B[o[:, :k]]; s.w[:, :k] = np.take_along_axis(W, o[:, :k], 1); s.w /= np.maximum(s.w.sum(1, keepdims=True), 1e-9); return s
    def normals(s):
        q = np.round(s.p * 20000).astype(np.int64); _, inv = np.unique(q, axis=0, return_inverse=True); inv = inv.ravel(); f = np.cross(s.p[s.t[:, 1]] - s.p[s.t[:, 0]], s.p[s.t[:, 2]] - s.p[s.t[:, 0]]); N = np.zeros((inv.max() + 1, 3))
        for k in range(3): np.add.at(N, inv[s.t[:, k]], f)
        return norm(N)[inv]
def rotm(x=0, y=0, z=0):
    x, y, z = np.radians([x, y, z]); cx, sx, cy, sy, cz, sz = np.cos(x), np.sin(x), np.cos(y), np.sin(y), np.cos(z), np.sin(z)
    return np.array([[cy, 0, sy], [0, 1, 0], [-sy, 0, cy]]) @ np.array([[1, 0, 0], [0, cx, -sx], [0, sx, cx]]) @ np.array([[cz, -sz, 0], [sz, cz, 0], [0, 0, 1]])
def _h(i, seed): i = i.astype(np.int64); n = (i[..., 0] * 374761393 + i[..., 1] * 668265263 + i[..., 2] * 1274126177 + seed * 69069) & 0xFFFFFFFF; n = ((n ^ (n >> 13)) * 1274126177) & 0xFFFFFFFF; return ((n ^ (n >> 16)) & 0xFFFF) / 65535.
def vnoise(p, seed=1):
    i = np.floor(p); f = p - i; f = f * f * (3 - 2 * f); r = 0
    for a in (0, 1):
        for b in (0, 1):
            for c in (0, 1): r = r + _h(i + V(a, b, c), seed) * (f[..., 0] if a else 1 - f[..., 0]) * (f[..., 1] if b else 1 - f[..., 1]) * (f[..., 2] if c else 1 - f[..., 2])
    return r
def fbm(p, seed=1, o=4): return sum(vnoise(p * 2 ** i, seed + i) * .5 ** (i + 1) for i in range(o)) / (1 - .5 ** o)

# ---------------------------------------------------------------- shapes
def loft(rings, seg=16, sub=3, caps=(1, 1), exp=2., up=(0, 0, 1), start=0., arc=1., cap=.5):
    """A skin over rings (x, y, z, half width, half depth) one after another; [exp] 2 round, 4 boxy. Ends are rounded."""
    R = np.asarray([list(r) + [0] * (6 - len(r)) for r in rings], float); seg = fine(seg) if arc >= 1 else seg; sub = fine(sub, 2); R = spline(R, sub); R[:, 3:5] = np.maximum(R[:, 3:5], 1e-4); C = R[:, :3]; d = np.gradient(C, axis=0); d = norm(d); n = len(R); th = (np.arange(seg + 1) / seg * arc + start) * 2 * np.pi; P = []; UV = []
    side = np.cross(V(*up), d[0]); side = side / max(np.linalg.norm(side), 1e-9) if np.linalg.norm(side) > 1e-6 else V(1, 0, 0)
    for i in range(n):
        side = side - d[i] * (side @ d[i]); side /= max(np.linalg.norm(side), 1e-9); fr = np.cross(d[i], side); a = np.radians(R[i, 5]); sx = side * np.cos(a) + fr * np.sin(a); fx = -side * np.sin(a) + fr * np.cos(a); c, q = np.cos(th), np.sin(th); m = (np.abs(c) ** exp + np.abs(q) ** exp) ** (-1 / exp); P.append(C[i] + (c * m)[:, None] * sx * R[i, 3] + (q * m)[:, None] * fx * R[i, 4]); UV.append(np.stack([np.linspace(0, 1, seg + 1), np.full(seg + 1, i / (n - 1))], 1))
    P = [np.array(x) for x in P]
    def end(i, way):
        r = max(min(R[i, 3], R[i, 4]) * cap, 1e-5); extra = []
        for k in (1, 2, 3): a = k / 3 * np.pi / 2; extra.append((C[i] + (P[i] - C[i]) * max(np.cos(a), 1e-3) + d[i] * way * r * np.sin(a), UV[i]))
        return extra
    rows = list(zip(P, UV))
    if caps[0]: rows = end(0, -1)[::-1] + rows
    if caps[1]: rows = rows + end(n - 1, 1)
    m = seg + 1; T = []
    for i in range(len(rows) - 1):
        for j in range(seg): a, b, c, e = i * m + j, i * m + j + 1, (i + 1) * m + j + 1, (i + 1) * m + j; T += [(a, b, c), (a, c, e)]
    M = Mesh(np.vstack([r[0] for r in rows]), T, uv=np.vstack([r[1] for r in rows])); return M if _outward(M) else M.flip()
def _outward(m): c = m.p.mean(0); f = np.cross(m.p[m.t[:, 1]] - m.p[m.t[:, 0]], m.p[m.t[:, 2]] - m.p[m.t[:, 0]]); return (f * (m.p[m.t].mean(1) - c)).sum() > 0
def ball(r=(1, 1, 1), at=(0, 0, 0), n=16, f=None):
    """A ball of six even faces; [f] shapes the unit ball."""
    n = fine(n, 4); g = np.linspace(-1, 1, n + 1); g = np.tan(g * np.pi / 4); P = []; T = []; k = 0
    for ax in range(3):
        for s in (-1, 1):
            u, v = np.meshgrid(g, g); q = np.zeros((n + 1, n + 1, 3)); q[..., ax] = s; q[..., (ax + 1) % 3] = u * s; q[..., (ax + 2) % 3] = v; P.append(q.reshape(-1, 3))
            for i in range(n):
                for j in range(n): a = k + i * (n + 1) + j; T += [(a, a + 1, a + n + 2), (a, a + n + 2, a + n + 1)]
            k += (n + 1) ** 2
    p = norm(np.vstack(P)); u = p.copy(); p = f(p) if f else p; r = (r, r, r) if np.isscalar(r) else r; m = Mesh(p * V(*r) + V(*at), T, uv=np.stack([u[:, 0] * .5 + .5, u[:, 1] * .5 + .5], 1)); return m if _outward(m) else m.flip()
def lathe(prof, seg=20, sub=3, sx=1., sz=1.):
    """(radius, height) turned round the y axis."""
    seg = fine(seg, 8); q = spline(np.asarray(prof, float), sub); th = np.linspace(0, 2 * np.pi, seg + 1); P = np.stack([np.outer(np.maximum(q[:, 0], 1e-4), np.sin(th)) * sx, np.repeat(q[:, 1:2], seg + 1, 1), np.outer(np.maximum(q[:, 0], 1e-4), np.cos(th)) * sz], -1); T = []; m = seg + 1
    for i in range(len(q) - 1):
        for j in range(seg): a = i * m + j; T += [(a, a + 1, a + m + 1), (a, a + m + 1, a + m)]
    uv = np.stack(np.meshgrid(np.linspace(0, 1, seg + 1), np.linspace(0, 1, len(q))), -1).reshape(-1, 2); M = Mesh(P.reshape(-1, 3), T, uv=uv); return M if _outward(M) else M.flip()
def box(sx, sy, sz, at=(0, 0, 0), bevel=.0, jit=0., seed=0):
    """A block standing on its middle; [bevel] takes the edges off, [jit] makes it hand-cut."""
    b = min(bevel, min(sx, sy, sz) * .45); h = V(sx, sy, sz) / 2; F = []
    if b <= 0:
        P = []; T = []
        for ax in range(3):
            for s in (-1, 1): u, v = (ax + 1) % 3, (ax + 2) % 3; q = np.zeros((4, 3)); q[:, ax] = s; q[:, u] = V(-1, 1, 1, -1) * s; q[:, v] = V(-1, -1, 1, 1); k = len(P) * 4; P.append(q * h); T += [(k, k + 1, k + 2), (k, k + 2, k + 3)]
        m = Mesh(np.vstack(P), T)
    else:
        g = [-1, 1]; pts = []; idx = {}
        for a in g:
            for c in g:
                for d in g:
                    for ax in range(3): q = V(a, c, d) * (h - b); q[ax] = V(a, c, d)[ax] * h[ax]; idx[(a, c, d, ax)] = len(pts); pts.append(q)
        T = []
        def quad(i): T.extend([(i[0], i[1], i[2]), (i[0], i[2], i[3])])
        def cor(s, ax, u, v, a, c): t = [0, 0, 0]; t[ax] = s; t[u] = a; t[v] = c; return tuple(t)
        for ax in range(3):
            u, v = (ax + 1) % 3, (ax + 2) % 3
            for s in g: quad([idx[cor(s, ax, u, v, a, c) + (ax,)] for a, c in ((-1, -1), (1, -1), (1, 1), (-1, 1))][::s])
        for ax in range(3):
            u, v = (ax + 1) % 3, (ax + 2) % 3
            for a in g:
                for c in g: q = [idx[cor(-1, ax, u, v, a, c) + (u,)], idx[cor(1, ax, u, v, a, c) + (u,)], idx[cor(1, ax, u, v, a, c) + (v,)], idx[cor(-1, ax, u, v, a, c) + (v,)]]; quad(q[::a * c])
        for a in g:
            for c in g:
                for d in g: q = [idx[(a, c, d, k)] for k in range(3)]; T.append(tuple(q[::a * c * d]))
        pts = np.array(pts); P = pts[np.array(T).ravel()]; m = Mesh(P, np.arange(len(P)).reshape(-1, 3))
        f = np.cross(m.p[m.t[:, 1]] - m.p[m.t[:, 0]], m.p[m.t[:, 2]] - m.p[m.t[:, 0]]); bad = (f * m.p[m.t].mean(1)).sum(1) < 0; m.t[bad] = m.t[bad][:, ::-1]
    if jit: q = np.sign(m.p); m.p = m.p + (np.stack([_h(q * 3 + V(k, 7, 1), seed + k) for k in range(3)], 1) - .5) * jit * V(sx, sy, sz)
    a = np.argmax(np.abs(m.p / h), 1); m.uv = np.stack([m.p[:, 0] + m.p[:, 2], m.p[:, 1]], 1) % 1.; m.crease = 25; return m.move(*at)
def lock(pts, wide, thick, seg=8, sub=5, tw=0., hang=None):
    """A lock of hair: flat, full in the middle, pointed at the end."""
    pts = np.asarray(pts, float); n = len(pts); w = np.asarray(wide, float) if np.ndim(wide) else wide * np.interp(np.linspace(0, 1, n), [0, .35, .75, 1], [.72, 1, .72, .06]); t = np.asarray(thick, float) if np.ndim(thick) else thick * np.interp(np.linspace(0, 1, n), [0, .35, .8, 1], [.8, 1, .7, .06])
    return pts, w, t, seg, sub, tw
def strand(pts, wide, thick, out, seg=8, sub=5):
    """Builds a lock whose flat side faces [out] (a direction for each point, or one)."""
    sub = fine(sub, 3); n = len(pts); s = np.linspace(0, 1, n); W = wide * np.interp(s, [0, .3, .7, .9, 1], [.70, 1, .80, .42, .02]); T = thick * np.interp(s, [0, .3, .8, 1], [.8, 1, .7, .05]); O = np.tile(V(*out), (n, 1)) if np.ndim(out) == 1 else np.asarray(out, float); D = spline(np.hstack([np.asarray(pts, float), W[:, None], T[:, None], O]), sub); C = D[:, :3]; d = norm(np.gradient(C, axis=0)); P = []; UV = []; th = np.linspace(0, 2 * np.pi, seg + 1)
    for i in range(len(D)):
        o = D[i, 5:8] - d[i] * (D[i, 5:8] @ d[i]); o /= max(np.linalg.norm(o), 1e-9); x = np.cross(o, d[i]); c, q = np.cos(th), np.sin(th); lift = np.where(q > 0, 1., .55); P.append(C[i] + np.outer(np.sign(c) * np.abs(c) ** .9 * D[i, 3], x) + np.outer(q * lift * D[i, 4], o)); UV.append(np.stack([th / (2 * np.pi), np.full(seg + 1, i / (len(D) - 1))], 1))
    m = seg + 1; T2 = []
    for i in range(len(P) - 1):
        for j in range(seg): a = i * m + j; T2 += [(a, a + 1, a + m + 1), (a, a + m + 1, a + m)]
    M = Mesh(np.vstack(P), T2, uv=np.vstack(UV)); M = M if _outward(M) else M.flip(); return M
def sheet(f, nu, nv, two=True, thick=.0):
    """f(u, v) → point; both sides when [two]."""
    u, v = np.meshgrid(np.linspace(0, 1, nu + 1), np.linspace(0, 1, nv + 1)); P = np.array([f(a, b) for a, b in zip(u.ravel(), v.ravel())], float); T = []; m = nu + 1
    for i in range(nv):
        for j in range(nu): a = i * m + j; T += [(a, a + 1, a + m + 1), (a, a + m + 1, a + m)]
    M = Mesh(P, T, uv=np.stack([u.ravel(), v.ravel()], 1))
    if two: B = M.copy(); n = M.normals(); B.p = B.p - n * max(thick, .004); B.flip(); return join([M, B])
    return M
def join(ms, part=None):
    ms = [m for m in ms if m is not None and len(m.p)]; ns = [shade_normals(m) for m in ms]; o = Mesh(np.vstack([m.p for m in ms]), np.vstack([m.t + k for m, k in zip(ms, np.cumsum([0] + [len(m.p) for m in ms[:-1]]))]))
    for a in ('c', 'uv', 'pal', 'mat', 'glow', 'sway', 'ao', 'out', 'b', 'w'): setattr(o, a, np.concatenate([getattr(m, a) for m in ms]))
    o.nfix = np.vstack([x[0] for x in ns]); o.sfix = np.vstack([x[1] for x in ns]); o.part = part or ms[0].part; return o
def split(m):
    """Points are shared only inside a smooth surface: where faces meet sharper than the crease, they are doubled."""
    return m
def shade_normals(m):
    """(normals for light, smooth normals for the outline), points apart where the surface has an edge."""
    if m.nfix is not None: return m.nfix, m.sfix
    if m.crease >= 179: n = m.normals(); return n, n
    P = m.p; f = np.cross(P[m.t[:, 1]] - P[m.t[:, 0]], P[m.t[:, 2]] - P[m.t[:, 0]]); fn = norm(f); q = np.round(P * 20000).astype(np.int64); _, inv = np.unique(q, axis=0, return_inverse=True); inv = inv.ravel(); corner = m.t.ravel(); face = np.repeat(np.arange(len(m.t)), 3); order = np.argsort(inv[corner]); groups = np.split(order, np.flatnonzero(np.diff(inv[corner][order])) + 1); cos = np.cos(np.radians(m.crease)); N = np.zeros((len(corner), 3))
    for g in groups: a = fn[face[g]]; w = f[face[g]]; near = (a @ a.T) > cos; N[g] = near @ w
    N = norm(N); smooth = m.normals()[corner]
    # one row per corner, then the same ones are put together again
    key = np.hstack([corner[:, None], np.round(N * 500)]).astype(np.int64); _, first, back = np.unique(key, axis=0, return_index=True, return_inverse=True); back = back.ravel(); src = corner[first]
    for a in ('p', 'c', 'uv', 'pal', 'mat', 'glow', 'sway', 'ao', 'out', 'b', 'w'): setattr(m, a, getattr(m, a)[src])
    m.t = back.reshape(-1, 3); m.nfix = N[first]; m.sfix = smooth[first]; return m.nfix, m.sfix

class Shape:
    """A finished thing: parts, bones (name, parent, joint) and named places on it."""
    def __init__(s, name): s.name = name; s.parts = []; s.bones = []; s.anchors = {}
    def bone(s, name, parent, at): s.bones.append((name, -1 if parent is None else s.i(parent), V(*at))); return len(s.bones) - 1
    def i(s, name): return next(k for k, b in enumerate(s.bones) if b[0] == name)
    def at(s, name): return s.bones[s.i(name)][2]
    def add(s, m, part=None):
        for q in (m if isinstance(m, (list, tuple)) else [m]):
            if part: q.part = part
            s.parts.append(q)
        return s
    def anchor(s, name, bone, at): s.anchors[name] = (s.i(bone) if bone else 0, V(*at)); return s
    def shade(s, amount=.8, reach=.5, rays=40, ground=False, only=None, also=None):
        """Corners and folds get darker: how much of the sky each point sees past the shape itself."""
        import occlude
        if only is not None or also is not None:
            own = [m for m in s.parts if only(m)]; rest = [m for m in s.parts if also and also(m) and not only(m)]; q = Shape(s.name); q.parts = own + [m.copy() for m in rest]; q.shade(amount, reach, rays, ground); return s
        for m in s.parts: shade_normals(m)
        P = np.vstack([m.p for m in s.parts]); T = np.vstack([m.t + k for m, k in zip(s.parts, np.cumsum([0] + [len(m.p) for m in s.parts[:-1]]))]); N = np.vstack([m.nfix for m in s.parts]); a = occlude.ao(P, N, T, reach, rays, ground); a = 1 - (1 - a) * amount; k = 0
        for m in s.parts: m.ao = np.clip(m.ao * a[k:k + len(m.p)], 0, 1); k += len(m.p)
        return s
def _columns(A, I):
    """Points column by column, each byte as the step from the one before: the package then squeezes it to a quarter."""
    p = A['p'].astype(np.float64); lo = p.min(0); size = np.maximum(p.max(0) - lo, 1e-6); q = np.round((p - lo) / size * 65535).astype(np.int64); d = np.diff(q, axis=0, prepend=0) & 0xFFFF; raw = np.frombuffer(A.tobytes(), np.uint8).reshape(len(A), 40)[:, 12:]
    cols = [(d[:, a] >> 8).astype(np.uint8) for a in range(3)] + [(d[:, a] & 255).astype(np.uint8) for a in range(3)] + [np.diff(raw[:, k].astype(np.int64), prepend=0).astype(np.uint8) for k in range(28)]
    e = np.diff(I.astype(np.int64), prepend=0); z = np.where(e >= 0, e * 2, -e * 2 - 1); assert z.max() < 1 << 24; return struct.pack('>6f', *lo, *size) + b''.join(c.tobytes() for c in cols) + b''.join(((z >> (8 * k)) & 255).astype(np.uint8).tobytes() for k in range(3))
def pack(shapes, path):
    out = [struct.pack('>IH', 0x54334433, len(shapes))]; info = []
    def u(t): b = t.encode(); return struct.pack('>H', len(b)) + b
    for s in shapes:
        bones = s.bones or [('root', -1, V(0, 0, 0))]; o = u(s.name) + struct.pack('>H', len(bones)) + b''.join(u(n) + struct.pack('>hfff', p, *at) for n, p, at in bones); o += struct.pack('>H', len(s.anchors)) + b''.join(u(n) + struct.pack('>hfff', b, *at) for n, (b, at) in s.anchors.items()); names = []
        for m in s.parts:
            shade_normals(m)
            if m.part not in names: names.append(m.part)
        V0 = []; T0 = []; parts = []; k = 0; first = 0
        for n in names:
            c = 0
            for m in (q for q in s.parts if q.part == n):
                a = np.zeros(len(m.p), dtype=[('p', '<f4', 3), ('n', 'i1', 4), ('s', 'i1', 4), ('c', 'u1', 4), ('uv', '<u2', 2), ('b', 'u1', 4), ('w', 'u1', 4), ('k', 'u1', 4)]); a['p'] = m.p; a['n'][:, :3] = np.round(norm(m.nfix) * 127); a['s'][:, :3] = np.round(norm(m.sfix) * 127); a['s'][:, 3] = np.round(np.clip(m.out, 0, 1) * 127); a['c'][:, :3] = np.round(np.clip(m.c, 0, 1) * 255); a['c'][:, 3] = np.round(np.clip(m.ao, 0, 1) * 255); a['uv'] = np.round(np.clip(m.uv, 0, 1) * 65535); a['b'] = m.b; w = np.round(m.w * 255).astype(int); w[:, 0] += 255 - w.sum(1); a['w'] = np.clip(w, 0, 255); a['k'][:, 0] = m.pal; a['k'][:, 1] = m.mat; a['k'][:, 2] = np.round(np.clip(m.glow, 0, 1) * 255); a['k'][:, 3] = np.round(np.clip(m.sway, 0, 1) * 255); V0.append(a); T0.append(m.t + k); k += len(m.p); c += len(m.t) * 3
            parts.append((n, first, c)); first += c
        o += struct.pack('>H', len(parts)) + b''.join(u(n) + struct.pack('>II', a, c) for n, a, c in parts); A = np.concatenate(V0); I = np.vstack(T0).ravel(); assert A.itemsize == 40 and len(bones) <= 64; o += struct.pack('>II', len(A), len(I)) + _columns(A, I); out.append(o); info.append(f'{s.name}: {len(A)} points, {len(I) // 3} triangles, {len(bones)} bones')
    open(path, 'wb').write(b''.join(out)); print('\n'.join(info)); print(path, sum(map(len, out)) // 1024, 'KB')

# ---------------------------------------------------------------- clay: soft shapes that melt into each other
def clay(prims, k=.05, n=44, carve=(), grain=None):
    """prims: ('s', centre, radius or 3 radii, bone) or ('c', a, b, ra, rb, bone). They flow together over [k]; every point goes with the bones of what it is made of."""
    lo = np.full(3, 1e9); hi = -lo; n = fine(n, 12)
    for q in prims:
        if q[0] == 's': r = np.max(q[2]); lo = np.minimum(lo, V(*q[1]) - r); hi = np.maximum(hi, V(*q[1]) + r)
        else: r = max(q[3], q[4]); lo = np.minimum(lo, np.minimum(q[1], q[2]) - r); hi = np.maximum(hi, np.maximum(q[1], q[2]) + r)
    lo -= k + .02; hi += k + .02; h = (hi - lo).max() / n; dim = np.ceil((hi - lo) / h).astype(int) + 1
    def one(q, P):
        if q[0] == 's':
            r = np.asarray(q[2], float); d = P - V(*q[1])
            if r.ndim == 0: return np.linalg.norm(d, axis=-1) - r
            a = np.linalg.norm(d / r, axis=-1); b = np.linalg.norm(d / (r * r), axis=-1); return a * (a - 1) / np.maximum(b, 1e-6)
        a, b = V(*q[1]), V(*q[2]); ab = b - a; t = np.clip(((P - a) @ ab) / (ab @ ab), 0, 1); return np.linalg.norm(P - a - t[..., None] * ab, axis=-1) - lerp(q[3], q[4], t)
    def field(P):
        D = np.stack([one(q, P) for q in prims], -1); m = D.min(-1); f = m - k * .5 * np.log(np.exp(-(D - m[..., None]) * 2 / k).sum(-1)) if k > 0 else m
        for q in carve: d = one(q, P); f = np.maximum(f, -d)
        if grain: f = f + grain(P)
        return f, D
    G = np.stack(np.meshgrid(*[lo[i] + np.arange(dim[i]) * h for i in range(3)], indexing='ij'), -1); F, _ = field(G); from skimage import measure
    v, t, nr, _ = measure.marching_cubes(F.astype(np.float32), 0); p = v * h + lo; f, D = field(p); e = h * .5
    N = np.stack([field(p + V(*[e if i == a else 0 for i in range(3)]))[0] - field(p - V(*[e if i == a else 0 for i in range(3)]))[0] for a in range(3)], -1); N = norm(N); p = p - N * f[:, None]
    m = Mesh(p, t); fn = np.cross(p[t[:, 1]] - p[t[:, 0]], p[t[:, 2]] - p[t[:, 0]])
    if (fn * N[t].mean(1)).sum() < 0: m.t = m.t[:, ::-1]
    m.nfix = N; m.sfix = N; bones = sorted({q[-1] for q in prims}); W = np.stack([np.exp(-np.min([D[:, i] for i, q in enumerate(prims) if q[-1] == b], axis=0) / max(k * .45, .008)) for b in bones], 1); m.weights(W / W.sum(1, keepdims=True), bones); m.near = D; return m
def cone(a, b, ra, rb=.002, seg=10, sub=2, bend=(0, 0, 0)):
    a, b = V(*a), V(*b); mid = (a + b) / 2 + V(*bend); return loft([(*a, ra, ra), (*mid, (ra + rb) / 2 * 1.08, (ra + rb) / 2 * 1.08), (*b, rb, rb)], seg, sub + 1)
def gem(at, r, tall=1.6, n=6, tilt=(0, 0, 0), seed=0):
    """A crystal: straight sides, a point, hard edges."""
    q = RNG(seed); th = np.linspace(0, 2 * np.pi, n, endpoint=False) + q.uniform(-.2, .2, n); b = np.stack([np.sin(th) * r, np.full(n, -r * .4), np.cos(th) * r], 1); t = b * V(1.08, 0, 1.08) + V(0, r * tall * .9, 0); P = []; T = []
    def tri(*v): k = len(P); P.extend(v); T.append((k, k + 1, k + 2))
    for i in range(n): j = (i + 1) % n; tri(b[i], b[j], t[j]); tri(b[i], t[j], t[i]); tri(t[i], t[j], V(q.uniform(-.2, .2) * r, r * tall * 1.6, q.uniform(-.2, .2) * r)); tri(V(0, -r * .7, 0), b[j], b[i])
    m = Mesh(P, T); m = m if _outward(m) else m.flip(); m.crease = 10; return m.rot(*tilt).move(*at)
def swirl(at, r0, r1, turns, wide, thick, y0=0., y1=0., seg=8, n=26):
    """A curl, as painters draw wind."""
    t = np.linspace(0, 1, n); a = t * turns * 2 * np.pi; r = lerp(r0, r1, t); return loft([(at[0] + np.cos(x) * q, at[1] + lerp(y0, y1, u) + np.sin(x) * q, at[2], wide * np.interp(u, [0, .3, 1], [.3, 1, .15]), thick * np.interp(u, [0, .3, 1], [.3, 1, .15])) for x, q, u in zip(a, r, t)], seg, 2)

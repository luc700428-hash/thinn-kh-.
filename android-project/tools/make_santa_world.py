"""The world for the Christmas Eve globe: land as triangles that follow the ball, its colours in December, the coasts, and the lights of its towns.
Land: Natural Earth 1:50m (public domain), from app/src/main/assets/maps/world_land_50m.txt. Towns: GeoNames (CC BY 4.0) through the geonamescache package.
Writes app/src/main/assets/maps/santa_world.bin (gzip): counts, then points (lon, lat as 16 bits; r, g, b), triangles (zigzag steps, 24 bits in three columns), coasts, towns."""
import gzip, math, struct, sys
from pathlib import Path
import numpy as np, mapbox_earcut as earcut
ROOT = Path(__file__).resolve().parents[1]; A = ROOT / 'app/src/main/assets/maps'
def noise(p, seed):
    def h(i): n = (i[..., 0] * 374761393 + i[..., 1] * 668265263 + i[..., 2] * 1274126177 + seed * 69069) & 0xFFFFFFFF; n = ((n ^ (n >> 13)) * 1274126177) & 0xFFFFFFFF; return ((n ^ (n >> 16)) & 0xFFFF) / 65535.
    i = np.floor(p).astype(np.int64); f = p - i; f = f * f * (3 - 2 * f); r = 0
    for x in (0, 1):
        for y in (0, 1):
            for z in (0, 1): w = (f[:, 0] if x else 1 - f[:, 0]) * (f[:, 1] if y else 1 - f[:, 1]) * (f[:, 2] if z else 1 - f[:, 2]); r = r + w * h(i + np.array([x, y, z]))
    return r
def fbm(p, seed): return sum(noise(p * 2 ** k, seed + k) * .5 ** (k + 1) for k in range(5)) / .97
def ball(lon, lat): lo, la = np.radians(lon), np.radians(lat); return np.stack([np.cos(la) * np.sin(lo), np.sin(la), np.cos(la) * np.cos(lo)], -1)
def step(a, b, x): t = np.clip((x - a) / (b - a), 0, 1); return t * t * (3 - 2 * t)
rings = [np.array([[float(v) for v in q.split(',')] for q in l.split()]) for l in (A / 'world_land_50m.txt').read_text().splitlines() if l.strip()]
P = []; T = []; key = {}
def pt(lon, lat):
    k = (round(lon * 100), round(lat * 100))
    if k not in key: key[k] = len(P); P.append(k)
    return key[k]
def split(a, b, c, lim=2.4, deep=0):
    A_, B_, C_ = [np.array(P[i]) / 100. for i in (a, b, c)]
    def le(p, q): m = math.cos(math.radians((p[1] + q[1]) / 2)); return math.hypot((p[0] - q[0]) * max(m, .12), p[1] - q[1])
    e = [le(A_, B_), le(B_, C_), le(C_, A_)]; k = int(np.argmax(e))
    if e[k] < lim or deep > 14: T.append((a, b, c)); return
    a, b, c = [(a, b, c), (b, c, a), (c, a, b)][k]; p, q = np.array(P[a]) / 100., np.array(P[b]) / 100.; lo, hi = (p, q) if tuple(p) < tuple(q) else (q, p); m = pt(*np.round((lo + hi) / 2, 2)); split(a, m, c, lim, deep + 1); split(m, b, c, lim, deep + 1)
for r in rings:
    q = r[:-1] if (r[0] == r[-1]).all() else r
    if len(q) < 3: continue
    ids = [pt(*v) for v in q]; t = earcut.triangulate_float64(q.astype(np.float64), np.array([len(q)], np.uint32)).reshape(-1, 3)
    for a, b, c in t: split(ids[a], ids[b], ids[c])
# The ice round the North Pole, with an edge of its own every year.
LAND = len(P); ice = []
for j in range(9):
    row = []
    for i in range(60): a = i * 6 - 180.; edge = 79.2 + 2.6 * math.sin(math.radians(a) * 3 + 1) + 1.4 * math.sin(math.radians(a) * 7) + .8 * math.sin(math.radians(a) * 17 + 2); P.append((round(a * 100), round((edge + (90 - edge) * j / 8) * 100))); row.append(len(P) - 1)
    ice.append(row)
for j in range(8):
    for i in range(60): a, b, c, d = ice[j][i], ice[j][(i + 1) % 60], ice[j + 1][(i + 1) % 60], ice[j + 1][i]; T += [(a, b, c), (a, c, d)]
P = np.array(P) / 100.; T = np.array(T); T = T[(T[:, 0] != T[:, 1]) & (T[:, 1] != T[:, 2]) & (T[:, 0] != T[:, 2])]; X = ball(P[:, 0], P[:, 1]); n = np.cross(X[T[:, 1]] - X[T[:, 0]], X[T[:, 2]] - X[T[:, 0]]); out = (n * X[T].mean(1)).sum(1) < 0; T[out] = T[out][:, ::-1]
lon, lat = P[:, 0], P[:, 1]; N = fbm(X * 9, 3); M = fbm(X * 26, 11)
def blob(la, lo, h, w): return np.exp(-((lat - la) / h) ** 2 - (((lon - lo + 180) % 360 - 180) / w) ** 2)
dry = np.clip(sum(k * blob(*b) for k, b in ((1.2, (23, 8, 9, 27)), (1.2, (24, 46, 9, 13)), (.9, (31, 62, 7, 13)), (1., (41, 88, 6, 20)), (1.1, (-25, 132, 9, 15)), (.9, (-23, 20, 8, 8)), (.9, (-22, -69, 9, 4)), (.8, (33, -111, 7, 8)), (.6, (-45, -69, 7, 4)))) + (N - .5) * .5, 0, 1)
cold = step(38, 56, lat + (N - .5) * 24 + 4 * blob(47, 100, 12, 40) - 9 * blob(50, 0, 12, 18)); high = np.clip(blob(33, 88, 5, 14) + .8 * blob(46, 10, 2, 5) + .7 * blob(43, -110, 8, 6) + .6 * blob(-35, -70, 14, 2.5) + .5 * blob(39, 73, 4, 6), 0, 1); snow = np.clip(np.maximum(np.maximum(cold, step(.35, .75, high + (N - .5) * .6)), step(-60, -66, lat)), 0, 1)
g = lambda h: np.array([int(h[i:i + 2], 16) / 255 for i in (1, 3, 5)]); mix = lambda a, b, k: a + (b - a) * k[:, None]
c = mix(np.tile(g('#2f7d46'), (len(P), 1)), g('#7fae52'), step(.35, .7, N)); c = mix(c, g('#1f6a45'), step(14, 4, np.abs(lat)) * .8); c = mix(c, g('#e6c27c'), step(.35, .75, dry)); c = mix(c, g('#f4f8ff'), snow); c = np.clip(c * (.90 + .22 * M)[:, None], 0, 1); c[LAND:] = np.array([.88, .94, 1.0]) * (.86 + .14 * M[LAND:, None])
# The points in the order the triangles use them: small steps, a small file.
order = np.full(len(P), -1); k = 0
for i in T.ravel():
    if order[i] < 0: order[i] = k; k += 1
back = np.argsort(np.where(order < 0, 1 << 30, order))[:k]; T = order[T]; P, c = P[back], c[back]
def col16(a): a = np.asarray(a, np.int64); d = np.diff(a, prepend=0) & 0xFFFF; return (d >> 8).astype(np.uint8).tobytes() + (d & 255).astype(np.uint8).tobytes()
def col8(a): a = np.asarray(a, np.int64); return (np.diff(a, prepend=0) & 255).astype(np.uint8).tobytes()
def col24(a): d = np.diff(np.asarray(a, np.int64), prepend=0); z = np.where(d >= 0, d * 2, -d * 2 - 1); return b''.join(((z >> s) & 255).astype(np.uint8).tobytes() for s in (0, 8, 16))
o = [struct.pack('>4sIIII', b'SNTA', len(P), T.size, 0, 0)]; o += [col16(np.round((P[:, 0] + 180) * 100)), col16(np.round((P[:, 1] + 90) * 100))] + [col8(np.round(c[:, i] * 255)) for i in range(3)] + [col24(T.ravel())]
# Coasts: every ring, without the seams the map was cut along.
L = []; cut = []
for r in rings:
    run = []
    for a, b in zip(r[:-1], r[1:]):
        seam = (abs(abs(a[0]) - 180) < .02 and abs(abs(b[0]) - 180) < .02) or (a[1] < -89.5 or b[1] < -89.5)
        if seam: L += [run] if len(run) > 1 else []; run = []
        else: run = run or [a]; run.append(b)
    if len(run) > 1: L.append(run)
flat = np.array([q for r in L for q in r]); cnt = np.array([len(r) for r in L]); o += [struct.pack('>II', len(cnt), len(flat)), cnt.astype('>u2').tobytes(), col16(np.round((flat[:, 0] + 180) * 100)), col16(np.round((flat[:, 1] + 90) * 100))]
import geonamescache
C = sorted(geonamescache.GeonamesCache(min_city_population=15000).get_cities().values(), key=lambda q: -q['population'])[:12000]; C.sort(key=lambda q: (round(q['longitude'] / 4), q['latitude']))
o += [struct.pack('>I', len(C)), col16([round((q['longitude'] + 180) * 100) for q in C]), col16([round((q['latitude'] + 90) * 100) for q in C]), bytes(int(np.clip(18 * math.log2(max(q['population'], 15000) / 15000) + 40, 40, 255)) for q in C)]
raw = b''.join(o); (A / 'santa_world.bin').write_bytes(gzip.compress(raw, 9, mtime=0)); print(len(P), 'points', len(T), 'triangles', len(L), 'coasts', len(flat), len(C), 'towns', len(raw), (A / 'santa_world.bin').stat().st_size)

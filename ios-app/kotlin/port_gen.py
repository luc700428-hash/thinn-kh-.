"""What Android's build makes by itself: the table of resources, the build's own numbers, and the list of classes the system starts by name."""
import re, json
from pathlib import Path
def api(src, dtos):
    """retrofit2 interfaces + gson classes -> plain functions"""
    out = []; have = {}
    for t in dtos:
        for m in re.finditer(r'data class (\w+)\(((?:[^()]|\([^()]*\))*)\)', t):
            ps = re.findall(r'(?:@SerializedName\("(\w+)"\)\s*)?val (\w+)\s*:\s*([^,=()]+(?:<[^>]*>+)?\??)', m[2]); have[m[1]] = [(a or b, b, c.strip()) for a, b, c in ps]
    def conv(k, t):
        t = t.replace(' ', ''); n = t.endswith('?'); t = t.rstrip('?'); w = '' if n else '!!'
        if t == 'String': return f's("{k}"){w}'
        if t == 'Double': return f'd("{k}"){w}'
        if t == 'Int': return f'i("{k}"){w}'
        if t == 'Long': return f'getLong("{k}")'
        if t == 'List<String>': return f'ss("{k}"){w}'
        if t == 'List<Double?>': return f'ds("{k}"){w}'
        if t == 'List<Int?>': return f'ints("{k}"){w}'
        if t.startswith('Map'): return f'map("{k}")'
        if t.startswith('List<'): c = t[5:-1]; return f'l("{k}") {{ a, n -> a.getJSONObject(n).to{c}() }}{w}'
        return f'optJSONObject("{k}")?.to{t}(){w}'
    need = [r for t in src for r in re.findall(r'\)\s*:\s*(\w+Response)', t)]; seen = set()
    while need:
        c = need.pop()
        if c in seen or c not in have: continue
        seen.add(c); out.append(f'internal fun JSONObject.to{c}() = {c}(' + ', '.join(f'{b} = {conv(a, t)}' for a, b, t in have[c]) + ')')
        for _, _, t in have[c]: need += re.findall(r'[A-Z]\w+', t)
    for t in src:
        i = re.search(r'interface (\w+Api)', t)[1]; g = re.search(r'@GET\("([^"]+)"\)\s*suspend fun (\w+)\((.*?)\)\s*:\s*(\w+)', t, re.S)
        ps = re.findall(r'@Query\("(\w+)"\)\s*(\w+)\s*:\s*(\w+\??)', g[3])
        out.append(f'class {i}ByHand(private val http: okhttp3.OkHttpClient, private val base: String) : {i} {{ override suspend fun {g[2]}(' + ', '.join(f'{b}: {c}' for _, b, c in ps) + f') = ask(http, base + "{g[1]}", ' + ', '.join(f'"{a}" to {b}' for a, b, _ in ps) + f').to{g[4]}() }}')
    return '\n'.join(out)
def resources(res, used):
    """R.kt with the names the code uses, and index.txt with every file"""
    ids = {}; lines = []; n = 0x7f010000
    best = {}
    order = {'drawable-nodpi': 1, 'drawable': 0, 'mipmap-xxxhdpi': 3, 'mipmap-xxhdpi': 2, 'mipmap-anydpi-v26': -1}
    for d in res.iterdir():
        t = d.name.split('-')[0]
        if t == 'values' or not d.is_dir(): continue
        if d.name not in order and '-' in d.name and t != 'drawable': continue
        for f in d.iterdir():
            k = (t, f.name.split('.')[0]); r = order.get(d.name, 0)
            if k not in best or best[k][0] < r: best[k] = (r, f'{d.name}/{f.name}')
    vals = {}
    for f in (res / 'values').glob('*.xml'):
        x = f.read_text(encoding='utf-8')
        for a, b, c in re.findall(r'<(string|color|dimen|bool|integer) name="([\w.]+)"[^>]*>(.*?)</\1>', x, re.S): vals[(a, b)] = c.strip().replace("\\'", "'").replace('\\n', ' ').replace('&amp;', '&')
        for b in re.findall(r'<style name="([\w.]+)"', x): vals[('style', b.replace('.', '_'))] = ''
        for b in re.findall(r'<item[^>]*type="id"[^>]*name="(\w+)"|<item[^>]*name="(\w+)"[^>]*type="id"', x): vals[('id', b[0] or b[1])] = ''
    for f in list((res / 'layout').glob('*.xml')):
        for b in re.findall(r'@\+id/(\w+)', f.read_text(encoding='utf-8')): vals[('id', b)] = ''
    allr = {k: v[1] for k, v in best.items()}; allr.update(vals); by = {}
    for (t, name), p in sorted(allr.items()): n += 1; lines.append(f'{n}\t{t}\t{name}\t{p}'); by.setdefault(t, []).append((name, n))
    o = ['@file:Suppress("ALL")', 'package io.atmos.weather', 'object R {']
    for t, l in sorted(by.items()):
        l = [(a, b) for a, b in l if (t, a) in used]
        if l: o.append(f'    object {t} {{ ' + '; '.join(f'const val {a} = {b}' for a, b in l) + ' }')
    return '\n'.join(o + ['}']) + '\n', '\n'.join(lines) + '\n'
def registry(files):
    """classes Android starts by name"""
    cls = {}
    for rel, t in files.items():
        pk = re.search(r'^package (\S+)', t, re.M)
        if not pk: continue
        for m in re.finditer(r'^(\s*)((?:@\S+(?:\([^)]*\))? +)*)((?:internal |open |abstract |private |final |data )*)class (\w+)\s*(?:internal constructor|private constructor|constructor)?\s*(\([^{]*?\))?\s*:\s*([^{\n]+)', t, re.M):
            if len(m[1].replace('\n', '')) > 0: continue
            base = re.match(r'\s*([\w.]+)', m[6])[1].split('.')[-1]; cls[m[4]] = (pk[1], base, m[3], m[5] or '')
    def root(n, seen=()):
        while n in cls and n not in seen: seen += (n,); n = cls[n][1]
        return n
    kinds = {'Activity': [], 'Service': [], 'Receiver': [], 'Worker': [], 'Widget': []}
    for n, (p, b, mod, ps) in cls.items():
        r = root(n)
        if 'abstract' in mod: continue
        k = 'Activity' if r in ('ComponentActivity', 'Activity') else 'Service' if r in ('Service', 'FirebaseMessagingService') else 'Widget' if r in ('GlanceAppWidgetReceiver',) else 'Receiver' if r in ('BroadcastReceiver', 'AppWidgetProvider') else 'Worker' if r in ('CoroutineWorker', 'Worker') else None
        if k: kinds[k].append((p + '.' + n, ps))
    o = ['@file:Suppress("ALL")', 'package android.compat', 'object Registry {', '    fun make(n: String): Any? = when (n) {']
    for k in ('Activity', 'Service', 'Receiver', 'Widget'): o += [f'        "{n}" -> {n}()' for n, _ in sorted(kinds[k])]
    o += ['        else -> null }', '    fun worker(n: String, c: android.content.Context, p: androidx.work.WorkerParameters): androidx.work.ListenableWorker? = when (n) {'] + [f'        "{n}" -> {n}(c, p)' for n, _ in sorted(kinds['Worker'])] + ['        else -> null }', '    val widgets = listOf(' + ', '.join(f'"{n}"' for n, _ in sorted(kinds['Widget'])) + ')', '}']
    return '\n'.join(o) + '\n', kinds

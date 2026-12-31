#!/usr/bin/env python3
"""Drafts Kotlin declarations for the system classes the app names, out of the class files' own signatures.
A class that shim/ already declares by hand is left out. usage: stubgen.py OUTDIR PREFIX,PREFIX JAR... """
import struct, sys, re, pickle, zipfile, pathlib, collections
HERE = pathlib.Path(__file__).resolve().parent
out = pathlib.Path(sys.argv[1]); PRE = tuple(sys.argv[2].split(',')); jars = [zipfile.ZipFile(j) for j in sys.argv[3:]]
names = {n: z for z in reversed(jars) for n in z.namelist() if n.endswith('.class')}
appdir = pathlib.Path('/home/claude/main/android-project/app/build/intermediates/built_in_kotlinc/release/compileReleaseKotlin/classes')
used = pickle.load(open('/tmp/refs.pkl', 'rb'))
KW = {'in', 'is', 'as', 'object', 'val', 'var', 'fun', 'when', 'typealias', 'interface', 'class', 'null', 'true', 'false', 'package', 'return', 'this', 'super', 'try', 'typeof', 'while', 'do', 'for', 'if', 'else', 'break', 'continue', 'throw'}
class C: pass
def parse(b):
    c = C(); p = 8; n = struct.unpack('>H', b[8:10])[0]; p = 10; cp = [None] * n; i = 1
    while i < n:
        t = b[p]
        if t == 1: l = struct.unpack('>H', b[p+1:p+3])[0]; cp[i] = b[p+3:p+3+l].decode('utf8', 'replace'); p += 3 + l
        elif t == 3: cp[i] = struct.unpack('>i', b[p+1:p+5])[0]; p += 5
        elif t == 4: cp[i] = struct.unpack('>f', b[p+1:p+5])[0]; p += 5
        elif t == 5: cp[i] = ('L', struct.unpack('>q', b[p+1:p+9])[0]); p += 9; i += 1
        elif t == 6: cp[i] = struct.unpack('>d', b[p+1:p+9])[0]; p += 9; i += 1
        elif t in (7, 8, 16, 19, 20): cp[i] = (t, struct.unpack('>H', b[p+1:p+3])[0]); p += 3
        elif t in (9, 10, 11, 12, 17, 18): p += 5
        elif t == 15: p += 4
        i += 1
    u2 = lambda: struct.unpack('>H', b[p:p+2])[0]
    cl = lambda k: cp[cp[k][1]] if k else None
    c.acc = u2(); p += 2; c.name = cl(u2()); p += 2; c.sup = cl(u2()); p += 2; k = u2(); p += 2; c.ifs = []
    for _ in range(k): c.ifs.append(cl(u2())); p += 2
    def attrs():
        nonlocal p
        k = u2(); p += 2; a = {}
        for _ in range(k):
            nm = cp[u2()]; l = struct.unpack('>I', b[p+2:p+6])[0]; a.setdefault(nm, b''); a[nm] += b[p+6:p+6+l]; p += 6 + l
        return a
    def member():
        nonlocal p
        r = []; k = u2(); p += 2
        for _ in range(k):
            m = C(); m.acc, x, y = struct.unpack('>HHH', b[p:p+6]); m.name = cp[x]; m.desc = cp[y]; p += 6; a = attrs()
            m.sig = cp[struct.unpack('>H', a['Signature'])[0]] if 'Signature' in a else m.desc
            m.const = None
            if 'ConstantValue' in a:
                v = cp[struct.unpack('>H', a['ConstantValue'])[0]]
                m.const = ('L', cp[v[1]]) if isinstance(v, tuple) and v[0] == 8 else (('J', v[1]) if isinstance(v, tuple) else ('N', v))
                if isinstance(v, tuple) and v[0] == 8: m.const = ('S', cp[v[1]])
            ann = a.get('RuntimeInvisibleAnnotations', b'') + a.get('RuntimeVisibleAnnotations', b'')
            m.nullable = any(ann[2+0:4] and cp[struct.unpack('>H', ann[q:q+2])[0]].__str__().endswith('Nullable;') for q in range(2, max(2, len(ann) - 1), 4) if 0 < struct.unpack('>H', ann[q:q+2])[0] < n and isinstance(cp[struct.unpack('>H', ann[q:q+2])[0]], str))
            r.append(m)
        return r
    c.fields = member(); c.methods = member(); a = attrs()
    c.sig = cp[struct.unpack('>H', a['Signature'])[0]] if 'Signature' in a else None
    return c
cache = {}
def load(n):
    if n not in cache: cache[n] = parse(names[n + '.class'].read(n + '.class')) if n + '.class' in names else None
    return cache[n]
def supers(n):
    c = load(n); r = []
    while c:
        r.append(c.name); [r.extend(supers(i)) for i in c.ifs]; c = load(c.sup) if c.sup else None
    return list(dict.fromkeys(r))
hand = set()
for d in ('app/shim', 'libj/src'):
    for f in (HERE / d).rglob('*.kt'):
        if 'auto' in f.parts: continue
        t = f.read_text(); m = re.search(r'^package (\S+)', t, re.M)
        if m:
            for x in re.findall(r'^(?:@\S+ )*(?:public |actual |expect |open |abstract |final |sealed |data |fun |enum |value |inline |annotation )*(?:class|interface|object|typealias) (\w+)', t, re.M): hand.add(m[1].replace('.', '/') + '/' + x)
src = {f: f.read_text(encoding='utf-8') for f in (HERE / 'app/gen').rglob('*.kt') if f.name != 'R.kt'}
alltext = '\n'.join(src.values())
want = collections.defaultdict(set)   # class -> members (name, desc)
over = collections.defaultdict(set)
def top(n): return n.split('$')[0]
def ok(n): return n.startswith(PRE) and top(n) not in hand and n + '.class' in names
def owner(n, name, desc):
    for s in supers(n):
        c = load(s)
        if c and any(m.name == name and m.desc == desc for m in (c.fields if not desc.startswith('(') else c.methods)): return s
    return n
for k, v in used.items():
    if not ok(k):
        if not (k + '.class' in names): continue
    if ok(k): want[k]
    for e in v:
        nm, _, d = e.partition(' ')
        if nm:
            o = owner(k, nm, d)
            if ok(o): want[o].add((nm, d))
for f in appdir.rglob('*.class'):
    c = parse(f.read_bytes()); ss = [s for x in [c.sup] + c.ifs for s in supers(x) if s and s.startswith(PRE)]
    for s in ss:
        if ok(s):
            want[s]; sc = load(s)
            for m in c.methods:
                if any(x.name == m.name and x.desc == m.desc for x in sc.methods) and m.name != '<init>': want[s].add((m.name, m.desc)); over[s].add((m.name, m.desc))
# Constants are folded away in class files; the source says which.
simple = collections.defaultdict(set)
for m in re.finditer(r'^import ([\w.]+)$', alltext, re.M):
    parts = m[1].split('.'); 
    for i in range(len(parts), 1, -1):
        n = '/'.join(parts[:i-0]) 
        q = '/'.join(parts[:next((j for j, x in enumerate(parts) if x[:1].isupper()), len(parts)) + 1]) + ''.join('$' + x for x in parts[next((j for j, x in enumerate(parts) if x[:1].isupper()), len(parts)) + 1:])
        if q.startswith(PRE) and q + '.class' in names: simple[parts[-1]].add(q)
        break
for m in re.finditer(r'\b((?:android|androidx|com|org)(?:\.[a-z]\w*)+)((?:\.[A-Z]\w*)+)', alltext):
    q = m[1].replace('.', '/') + '/' + m[2][1:].replace('.', '$')
    while q and q + '.class' not in names and '$' in q: q = q.rsplit('$', 1)[0]
    if q.startswith(PRE) and q + '.class' in names: simple[m[1] + m[2]].add(q); ok(q) and want[q]
def consts(expr, q):
    for m in re.finditer(r'(?<![\w.])' + re.escape(expr) + r'((?:\.[A-Z]\w*)+)', alltext):
        cur = q
        for part in m[1][1:].split('.'):
            if cur + '$' + part + '.class' in names: cur += '$' + part; ok(cur) and want[cur]; continue
            for s in supers(cur):
                for x in load(s).fields:
                    if x.name == part and x.acc & 8 and ok(s): want[s].add((x.name, x.desc)); 
            break
for e, qs in simple.items():
    for q in qs: ok(q) and want[q]; consts(e, q)
missing = set()
def ty(sig, i=0, nn=True):
    """one type of a JVM signature -> (kotlin, next)"""
    ch = sig[i]
    prim = {'I': 'Int', 'J': 'Long', 'Z': 'Boolean', 'F': 'Float', 'D': 'Double', 'B': 'Byte', 'S': 'Short', 'C': 'Char', 'V': 'Unit'}
    if ch in prim: return prim[ch], i + 1
    if ch == '[':
        if sig[i+1] in prim: return prim[sig[i+1]] + 'Array', i + 2
        t, j = ty(sig, i + 1); return 'Array<' + t + '>', j
    if ch == 'T': j = sig.index(';', i); return sig[i+1:j], j + 1
    j = i + 1; nm = ''
    while sig[j] not in ';<': nm += sig[j]; j += 1
    args = []
    while sig[j] != ';':
        if sig[j] == '<':
            j += 1; args = []
            while sig[j] != '>':
                if sig[j] == '*': args.append('*'); j += 1
                elif sig[j] in '+-': w = {'+': 'out ', '-': 'in '}[sig[j]]; t, j = ty(sig, j + 1); args.append(w + t)
                else: t, j = ty(sig, j); args.append(t)
            j += 1
        elif sig[j] == '.':
            j += 1; nm += '$'; args = []
            while sig[j] not in ';<.': nm += sig[j]; j += 1
    return kt(nm, args), j + 1
MAP = {'java/lang/String': 'String', 'java/lang/Object': 'Any', 'java/lang/CharSequence': 'CharSequence', 'java/lang/Integer': 'Int', 'java/lang/Long': 'Long', 'java/lang/Boolean': 'Boolean', 'java/lang/Float': 'Float', 'java/lang/Double': 'Double', 'java/lang/Number': 'Number', 'java/lang/Throwable': 'Throwable', 'java/lang/Void': 'Unit', 'java/lang/Comparable': 'Comparable', 'java/lang/Iterable': 'Iterable', 'java/lang/Character': 'Char', 'java/lang/Exception': 'Exception',
       'java/util/List': 'MutableList', 'java/util/Map': 'MutableMap', 'java/util/Set': 'MutableSet', 'java/util/Collection': 'MutableCollection', 'java/util/ArrayList': 'ArrayList', 'java/util/Iterator': 'MutableIterator', 'java/lang/Class': 'java.lang.Class', 'java/lang/Runnable': 'java.lang.Runnable'}
AR = {'List': 1, 'MutableList': 1, 'MutableMap': 2, 'MutableSet': 1, 'MutableCollection': 1, 'ArrayList': 1, 'java.lang.Class': 1, 'MutableIterator': 1, 'Comparable': 1, 'Iterable': 1}
def kt(nm, args):
    r = MAP.get(nm)
    if r is None:
        if nm.startswith(PRE) and top(nm) not in hand and nm not in want and nm + '.class' in names: missing.add(nm)
        r = nm.replace('/', '.').replace('$', '.')
    if r in AR and not args: args = ['Any'] * AR[r] if AR[r] else []
    if nm in MAP and r not in AR: args = []
    return r + ('<' + ', '.join(args) + '>' if args else '')
def psig(sig):
    tp = ''
    if sig[0] == '<':
        d = 0
        for i, ch in enumerate(sig):
            d += ch == '<'; d -= ch == '>'
            if d == 0: break
        tp = sig[1:i]; sig = sig[i+1:]
    ps = []; i = 1
    while sig[i] != ')': t, i = ty(sig, i); ps.append(t)
    r, _ = ty(sig, i + 1); tps = re.findall(r'(\w+):(?::)?', re.sub(r'<[^<>]*>', '', re.sub(r'<[^<>]*>', '', tp))) if tp else []
    return [t for t in tps if len(t) < 3], ps, r
def default(t):
    if t.endswith('?'): return 'null'
    b = t.split('<')[0]
    return {'Int': '0', 'Long': '0L', 'Boolean': 'false', 'Float': '0f', 'Double': '0.0', 'String': '""', 'CharSequence': '""', 'Byte': '0', 'Short': '0', 'Char': "' '", 'Unit': 'Unit', 'MutableList': 'mutableListOf()', 'MutableMap': 'mutableMapOf()', 'MutableSet': 'mutableSetOf()', 'MutableCollection': 'mutableListOf()', 'IntArray': 'IntArray(0)', 'FloatArray': 'FloatArray(0)', 'ByteArray': 'ByteArray(0)', 'LongArray': 'LongArray(0)', 'BooleanArray': 'BooleanArray(0)', 'Array': 'emptyArray()'}.get(b)
def mk(t):
    n = next((k for k in want if k.replace('/', '.').replace('$', '.') == t.split('<')[0]), None); c = n and load(n)
    if not c or c.acc & 0x600 or c.sup == 'java/lang/Enum': return None
    ct = [m for m in c.methods if m.name == '<init>' and (m.name, m.desc) in want[n]]
    if ct and not any(m.desc == '()V' for m in ct) and not any(load(o) and load(o).sup == n for o in want): return None
    return t + '()'
def lit(f):
    k, v = f.const
    if k == 'S': return '"' + v.replace('\\', '\\\\').replace('"', '\\"').replace('$', '\\$') + '"'
    if k == 'J': return f'{v}L' if v != -2**63 else 'Long.MIN_VALUE'
    if f.desc == 'Z': return 'true' if v else 'false'
    if f.desc == 'F': return f'{v}f'
    if f.desc == 'C': return f'{v}.toChar()'
    if f.desc == 'I' and v == -2**31: return 'Int.MIN_VALUE'
    return str(v)
q = lambda n: f'`{n}`' if n in KW else n
def emit(n, ind):
    c = load(n); w = want[n]; s = '    ' * ind; L = []; simple = re.split(r'[/$]', n)[-1]
    iface = c.acc & 0x200; abst = c.acc & 0x400 and not iface; isenum = c.sup == 'java/lang/Enum'
    ms = {(m.name, m.desc): m for m in c.methods}; fs = {(f.name, f.desc): f for f in c.fields}
    tps = [t for t in re.findall(r'(\w+)::?', re.sub(r'<[^<>]*>', '', c.sig[1:c.sig.index('>')]))] if c.sig and c.sig[0] == '<' else []
    par = []; sp = c.sup; anc = []
    while sp and sp != 'java/lang/Object':
        if ok(sp) and sp in want or top(sp) in hand or sp.startswith('java/') and sp.endswith(('Exception', 'Error')): par.append(kt(sp, []) + ('()' if not iface else '')); break
        if not ok(sp): break
        sp = load(sp).sup
    if isenum: par = []
    for i in c.ifs:
        if ok(i) and i in want or top(i) in hand or i in ('java/lang/AutoCloseable', 'java/io/Closeable'): par.append(kt(i, ['*'] * 0) if i != 'java/lang/AutoCloseable' else 'AutoCloseable')
    abstr = [m for m in c.methods if m.acc & 0x400]
    head = f"enum class {simple}" if isenum else f"{'fun ' if len(abstr) == 1 and iface else ''}interface {simple}" if iface else f"{'abstract' if abst and any((m.name, m.desc) in over[n] for m in abstr) else 'open'} class {simple}"
    if tps: head += '<' + ', '.join(tps) + '>'
    ctors = [m for m in c.methods if m.name == '<init>' and (m.name, m.desc) in w]
    if not iface and not isenum:
        subs = any(load(o) and load(o).sup == n for o in want)
        if not ctors or subs or any(m.desc == '()V' for m in ctors): head += '()'; ctors = [m for m in ctors if m.desc != '()V']
        else:
            t, ps, _ = psig(ctors[0].sig if ctors[0].sig.count(';') == ctors[0].desc.count(';') else ctors[0].desc); head += '(' + ', '.join(f'a{i}: {p}' + ('?' if p[0].isupper() and default(p) is None or '.' in p else '') for i, p in enumerate(ps)) + ')'; ctors = ctors[1:]
            prim0 = ', '.join('a%d' % i for i in range(len(ps)))
            first = ps
    if par: head += ' : ' + ', '.join(dict.fromkeys(par))
    L.append(s + head + ' {'); I = s + '    '; st = []
    if isenum: L.append(I + ', '.join(f.name for f in c.fields if f.acc & 0x4000) + ';')
    for m in ctors if not iface and not isenum else []:
        t, ps, _ = psig(m.sig if m.sig.count('L') >= m.desc.count('L') else m.desc)
        L.append(I + 'constructor(' + ', '.join(f'a{i}: {p}' + ('?' if default(p) is None or p == 'String' else '') for i, p in enumerate(ps)) + ') : this(' + (', '.join((default(x) or 'null') for x in first) if 'first' in dir() and not head.count('()') else '') + ')')
    done = set(); props = set(); allm = {m.name: m for s2 in supers(n) if load(s2) for m in load(s2).methods}
    for (nm, d) in sorted(w):
        f = fs.get((nm, d))
        if f:
            if isenum and f.acc & 0x4000: continue
            t, _ = ty(f.sig); 
            if f.const is not None: st.append(f"const val {nm}: {t} = {lit(f)}")
            elif f.acc & 8: st.append(f"val {nm}: {t} by lazy {{ {default(t) or ('object : ' + t + ' {}' if load(d[1:-1]) and load(d[1:-1]).acc & 0x200 else t + '()')} }}" if not default(t) else f"{'val' if f.acc & 16 else 'var'} {nm}: {t} = {default(t)}")
            else:
                dv = default(t); L.append(f"{I}var {q(nm)}: {t}{'' if dv else '?'} = {dv or 'null'}")
            continue
        m = ms.get((nm, d))
        if not m or nm in ('<init>', '<clinit>') or isenum and nm in ('values', 'valueOf', 'ordinal', 'name'): continue
        t, ps, r = psig(m.sig); ab = m.acc & 0x400; isover = (nm, d) in over[n]; static = m.acc & 8
        inherited = any((m.name, m.desc) in want.get(s2, ()) for s2 in supers(n)[1:])
        rn = r + ('?' if r != 'Unit' and (m.nullable or default(r) is None and not mk(r)) else '')
        bean = re.match(r'(get|is)([A-Z].*)', nm) if not ps and not static else None
        sb = re.match(r'set([A-Z].*)', nm) if len(ps) == 1 and r == 'Unit' and not static else None
        def prop(base): return base[0].lower() + base[1:] if not base[:2].isupper() else re.sub(r'^[A-Z]+(?=[A-Z][a-z]|$)', lambda k: k[0].lower(), base)
        if bean and not isover and r != 'Unit':
            pn = nm if bean[1] == 'is' else prop(bean[2]); explicit = re.search(r'\.' + nm + r'\(\)', alltext)
            if pn not in props:
                props.add(pn); isf = iface or ab and abst and 0
                L.append(f"{I}{'open ' if not iface else ''}var {q(pn)}: {rn}" + ('' if iface else f" = {default(rn) or mk(rn) or 'null'}") + ("\n" + I + f"    get() = {default(rn) or mk(rn) or 'null'}; set(v) {{}}" if iface else ''))
            if explicit: L.append(f"{I}@JvmName(\"{nm}_\") fun {nm}(): {rn} = {q(pn)}")
            continue
        if sb and not isover and ('get' + sb[1] in allm or 'is' + sb[1] in allm):
            pn = ('is' + sb[1]) if 'is' + sb[1] in allm else prop(sb[1]); t0 = ps[0]
            if pn not in props and ('get' + sb[1] in allm or 1): props.add(pn); dv = default(t0); L.append(f"{I}open var {q(pn)}: {t0}{'' if dv else '?'} = {dv or 'null'}" if not iface else f"{I}var {q(pn)}: {t0}{'' if dv else '?'}\n{I}    get() = {dv or 'null'}; set(v) {{}}")
            if re.search(r'\.' + nm + r'\(', alltext): L.append(f"{I}@JvmName(\"{nm}_\") fun {nm}(v: {t0}{'' if default(t0) else '?'}) {{ {q(pn)} = v }}")
            continue
        g = '<' + ', '.join(t) + '> ' if t else ''; va = m.acc & 0x80
        args = ', '.join((('vararg ' + f'a{i}: ' + (p[6:-1] if p.startswith('Array<') else p[:-5])) if va and i == len(ps) - 1 else f"a{i}: {p}" + ('?' if not isover and p not in ('Int', 'Long', 'Boolean', 'Float', 'Double', 'Byte', 'Short', 'Char') else '')) for i, p in enumerate(ps))
        body = '' if (ab and iface and len(abstr) == 1) or (ab and isover and not iface) else ' {}' if r == 'Unit' else ' = this' if r == kt(n, []) and not static else f" = {default(rn) or mk(rn) or 'null'}"
        line = f"fun {g}{q(nm)}({args})" + (': ' + rn if r != 'Unit' else '')
        if re.sub(r'a\d: ', '', line) in done: continue
        done.add(re.sub(r'a\d: ', '', line))
        if static: st.append(line + (' {}' if r == 'Unit' else f" = {default(rn) or mk(rn) or 'null'}"))
        else: L.append(I + ('abstract ' if ab and isover and not iface else '' if iface else 'open ') + line + body)
    if st: L.append(I + 'companion object {'); L += [I + '    ' + x for x in sorted(st)]; L.append(I + '}')
    for k in sorted(want):
        if k.startswith(n + '$') and '$' not in k[len(n) + 1:]: L += emit(k, ind + 1)
    L.append(s + '}'); return L
pk = collections.defaultdict(list)
def run():
    for n in list(want):
        while '$' in n: n = n.rsplit('$', 1)[0]; want[n]
    pk.clear()
    for n in sorted(want):
        if '$' not in n: pk[n.rsplit('/', 1)[0]].append((n, emit(n, 0)))
while True:
    missing.clear(); run()
    if not missing: break
    for m in missing: want[m]
import shutil; shutil.rmtree(out, ignore_errors=True)
cnt = 0
for p, cs in pk.items():
    o = out / 'auto' / (p.replace('/', '_') + '.kt'); o.parent.mkdir(parents=True, exist_ok=True); cnt += len(cs)
    o.write_text('@file:Suppress("ALL")\npackage ' + p.replace('/', '.') + '\nimport kotlin.jvm.JvmName\n\n' + '\n\n'.join('\n'.join(l) for _, l in cs) + '\n')
print('classes', cnt, 'hand', len(hand))

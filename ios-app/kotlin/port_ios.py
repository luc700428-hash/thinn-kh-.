#!/usr/bin/env python3
"""The last step for Apple's compiler: names Java brings by itself become imports, and what only Java machines read goes."""
import re, sys
from pathlib import Path
H = Path(__file__).resolve().parent; OUT = H / 'app/gen_ios'
LANG = ['System', 'Math', 'Thread', 'Runnable', 'Class', 'Integer', 'Character', 'Runtime', 'StackTraceElement', 'InterruptedException', 'SecurityException', 'ThreadLocal', 'ClassNotFoundException']
def close(t, i):
    """index just past the bracket that matches the one at i, skipping strings"""
    d = 0; n = len(t)
    while i < n:
        c = t[i]
        if t.startswith('"""', i): i = t.index('"""', i + 3) + 3; continue
        if c == '"':
            i += 1
            while t[i] != '"':
                if t[i] == '\\': i += 1
                elif t.startswith('${', i): i = close(t, i + 1) - 1
                i += 1
        elif c == "'" and (t[i+2:i+3] == "'" or t[i+1:i+2] == '\\'): i = t.index("'", i + 2)
        elif t.startswith('//', i): i = t.index('\n', i)
        elif t.startswith('/*', i): i = t.index('*/', i) + 1
        elif c in '{([': d += 1
        elif c in '})]':
            d -= 1
            if d == 0: return i + 1
        i += 1
    raise ValueError
def sync(t):
    while True:
        m = re.search(r'@Synchronized\s+', t)
        if not m: return t
        t = t[:m.start()] + t[m.end():]; f = re.compile(r'fun\s+(?:<[^>]*>\s*)?[\w.]+\s*\(').search(t, m.start()); i = close(t, f.end() - 1)
        k = re.compile(r'[={]').search(t, i)
        if k[0] == '{': e = close(t, k.start()); t = t[:k.start()] + '{ synchronized(this) ' + t[k.start():e] + ' }' + t[e:]
        else:
            j = k.end(); 
            while True:
                nl = t.index('\n', j); seg = t[k.end():nl]
                if seg.count('{') == seg.count('}') and seg.count('(') == seg.count(')') and not re.match(r'\s*(\.|\?\.|\?:|&&|\|\|)', t[nl+1:nl+200]): break
                j = nl + 1
            t = t[:k.end()] + ' synchronized(this) { ' + t[k.end():nl].strip() + ' }' + t[nl:]
def one(t):
    t = re.sub(r'@(get:|set:|file:)?Jvm(Name|Static|Field|Inline|Overloads|Suppress\w*)\b(\([^)]*\))? ?', '', t); t = re.sub(r'import kotlin\.jvm\.\w+\n', '', t); t = re.sub(r'import kotlinx\.coroutines\.IO\n', '', t); t = sync(t)
    t = re.sub(r'object\s*:\s*(?:java\.util\.)?LinkedHashMap<((?:[^<>]|<[^<>]*>)*)>\((\w+), *([\w.]+), *true\)', r'object : java.util.Recent_<\1>(\2, \3, true)', t)
    t = re.sub(r'(override fun removeEldestEntry\(\w+:\s*(?:MutableMap\.)?MutableEntry<(?:[^<>]|<[^<>]*>)*>)\?', r'\1', t)
    pk = re.search(r'^package (\S+)', t, re.M); body = t[pk.end():] if pk else t; code = re.sub(r'"(?:[^"\\\n]|\\.)*"', '""', body); add = []
    for n in LANG:
        if re.search(r'(?<![\w.])' + n + r'\b(?!\s*=[^=])', code + ' '.join(re.findall(r'\$\{([^}]*)\}', body))) and not re.search(r'^import .*\b' + n + r'$', body, re.M) and not re.search(r'\b(class|object|interface|typealias) ' + n + r'\b', code) and pk and pk[1] != 'java.lang': add.append('import java.lang.' + n)
    for n, use in (('String', r'(?<![\w.])String\('), ('codePointAt', r'\.codePointAt\('), ('appendCodePoint', r'\bappendCodePoint\(')):
        if pk and re.search(use, body): add.append('import java.lang.str.' + n)
    if add: t = t[:pk.end()] + '\n' + '\n'.join(add) + body
    return t
def main():
    want = {}
    for d in ('gen', 'shim/android/g', 'shim/stub/auto', 'shim/more', 'shim/ios'):
        for f in (H / 'app' / d).rglob('*.kt'): want[d.replace('/', '_') + '/' + str(f.relative_to(H / 'app' / d))] = f
    for f in (H.parent.parent / 'android-project/core/src/androidMain/kotlin').rglob('*.kt'): want['core/' + f.name] = f
    n = 0
    for old in OUT.rglob('*.kt'):
        if str(old.relative_to(OUT)) not in want: old.unlink()
    for r, f in want.items():
        t = one(f.read_text(encoding='utf-8')); o = OUT / r
        if not o.exists() or o.read_text(encoding='utf-8') != t: o.parent.mkdir(parents=True, exist_ok=True); o.write_text(t, encoding='utf-8'); n += 1
    print('ios files', len(want), 'changed', n)
main()

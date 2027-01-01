#!/usr/bin/env python3
"""Everything the Xcode project needs that comes from the Android project: the ported Kotlin sources, the files the app
reads (Build/thinn), its notice sounds, and the texts iOS itself shows, in every language of the app."""
import json, re, shutil, subprocess, sys
from pathlib import Path
from xml.sax.saxutils import unescape
H = Path(__file__).resolve().parent; RES = H.parent / 'android-project/app/src/main/res'; OUT = H / 'Generated'
LANGS = {'zh-Hant': 'values', 'zh-HK': 'values-zh-rHK', 'zh-Hans': 'values-zh-rCN', 'en': 'values-en', 'ja': 'values-ja', 'ko': 'values-ko', 'vi': 'values-vi', 'ms': 'values-ms', 'id': 'values-in', 'th': 'values-th', 'de': 'values-de', 'es': 'values-es', 'fr': 'values-fr', 'pt': 'values-pt'}
def run(*a): subprocess.run([sys.executable, *map(str, a)], check=True, cwd=H / 'kotlin')
def quote(s): return '"' + s.replace('\\', '\\\\').replace('"', '\\"').replace('\n', '\\n') + '"'
def strings(d):
    f = RES / d / 'strings.xml'
    if not f.exists(): return {}
    return {k: unescape(re.sub(r"\\(['\"])", r'\1', v)).strip('"') for k, v in re.findall(r'<string name="(\w+)"[^>]*>(.*?)</string>', f.read_text(encoding='utf-8'), re.S)}
def main():
    run('port.py'); run('port_ios.py'); run('bundle.py', H / 'Build/thinn')
    shutil.rmtree(OUT, ignore_errors=True); base = strings('values'); usage = json.loads((H / 'usage.json').read_text(encoding='utf-8')); siri = json.loads((H / 'siri.json').read_text(encoding='utf-8'))
    keys = [k for k in base if k.startswith('widget_') and (k.endswith('_name') or k.endswith('_description') or k == 'widget_waiting_sync')]
    for tag, d in LANGS.items():
        own = strings(d); w = OUT / 'Widget' / f'{tag}.lproj'; a = OUT / 'App' / f'{tag}.lproj'; w.mkdir(parents=True); a.mkdir(parents=True)
        (w / 'Localizable.strings').write_text(''.join(f'{quote(k)} = {quote(own.get(k, base[k]))};\n' for k in keys), encoding='utf-8')
        (a / 'AppShortcuts.strings').write_text(''.join(f'{quote(k)} = {quote(v[tag])};\n' for k, v in siri['phrases'].items()), encoding='utf-8')
        (a / 'Localizable.strings').write_text(''.join(f'{quote(k)} = {quote(v[tag])};\n' for k, v in siri['words'].items()), encoding='utf-8')
        (a / 'InfoPlist.strings').write_text(''.join(f'{k} = {quote(v[tag])};\n' for k, v in usage.items()), encoding='utf-8')
    sounds()
def sounds():
    """Notices can only play short uncompressed files: every sound of the app itself as .caf. Needs a Mac (afconvert)."""
    to = OUT / 'Sounds'; to.mkdir(parents=True); tool = OUT.parent / 'Build/ogg2wav'
    if shutil.which('afconvert') is None: print('no afconvert here: sounds left out'); return
    subprocess.run(['clang', '-O2', '-w', '-o', tool, H / 'C/ogg2wav.c', H / 'C/stb_vorbis.c'], check=True); n = 0
    for f in sorted((RES / 'raw').glob('thinn_*.ogg')):
        wav = OUT.parent / 'Build/sound.wav'; subprocess.run([tool, f, wav, '29'], check=True)
        subprocess.run(['afconvert', '-f', 'caff', '-d', 'ima4', '-c', '1', wav, to / (f.stem + '.caf')], check=True); n += 1
    print(n, 'sounds')
main()

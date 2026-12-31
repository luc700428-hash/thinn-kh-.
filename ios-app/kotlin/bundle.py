#!/usr/bin/env python3
"""What the app reads at run time, laid out as the iPhone's bundle holds it: assets/, res/ with its index, and java/ (class path files).
usage: bundle.py DIR [--link]   --link: links to the Android project's own files, for running on a desktop."""
import shutil, sys
from pathlib import Path
H = Path(__file__).resolve().parent; MAIN = H.parent.parent / 'android-project/app/src/main'
out = Path(sys.argv[1]).resolve(); link = '--link' in sys.argv
shutil.rmtree(out, ignore_errors=True); out.mkdir(parents=True)
index = (H / 'res_index.txt').read_text(encoding='utf-8')
def put(src, dst):
    dst.parent.mkdir(parents=True, exist_ok=True)
    if link: dst.symlink_to(src)
    else: shutil.copyfile(src, dst)
n = 0
for f in sorted((MAIN / 'assets').rglob('*')):
    if f.is_file(): put(f, out / 'assets' / f.relative_to(MAIN / 'assets')); n += 1
# Only what something asks for by its number or its name.
for line in index.split('\n'):
    p = line.split('\t')
    if len(p) == 4 and (MAIN / 'res' / p[3]).is_file() and not (out / 'res' / p[3]).exists(): put(MAIN / 'res' / p[3], out / 'res' / p[3]); n += 1
(out / 'res').mkdir(exist_ok=True); (out / 'res/index.txt').write_text(index, encoding='utf-8')
if (MAIN / 'resources').is_dir():
    for f in (MAIN / 'resources').rglob('*'):
        if f.is_file(): put(f, out / 'java' / f.relative_to(MAIN / 'resources')); n += 1
print(n, 'files,', sum(f.stat().st_size for f in out.rglob('*') if f.is_file()) // 1000000, 'MB')

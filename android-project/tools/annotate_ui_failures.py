#!/usr/bin/env python3
"""Print GitHub annotations for failed Android UI tests and app crashes (public without sign-in)."""
from pathlib import Path
import re
import sys
import xml.etree.ElementTree as ET


def clean(text, limit=900):
    text = re.sub(r'\s+', ' ', text or '').strip()
    return text[:limit].replace('%', '%25').replace('\r', '').replace('\n', ' ')


def failures(results):
    out = []
    for report in sorted(Path(results).rglob('TEST-*.xml')) if Path(results).is_dir() else []:
        try:
            tree = ET.parse(report)
        except ET.ParseError:
            continue
        for case in tree.iter('testcase'):
            for kind in ('failure', 'error'):
                node = case.find(kind)
                if node is None:
                    continue
                detail = (node.get('message') or '') + ' ' + (node.text or '')
                frames = [l.strip() for l in (node.text or '').splitlines() if 'io.atmos.weather' in l][:3]
                out.append((case.get('name'), clean(detail or 'device disappeared (no message)', 600) + ' | ' + clean(' / '.join(frames), 300)))
    return out


def crashes(logcat):
    path = Path(logcat)
    if not path.is_file():
        return []
    lines = path.read_text(errors='replace').splitlines()
    found = []
    for i, line in enumerate(lines):
        if 'FATAL EXCEPTION' in line or 'ANR in io.atmos.weather' in line:
            block = [re.sub(r'^.*?: ', '', l) for l in lines[i:i + 14]]
            found.append(clean(' / '.join(block)))
    return found[:3]


def main(results, logcat, attempt):
    for name, detail in failures(results):
        print(f'::error title=UI test failed (attempt {attempt}): {name}::{detail}')
    for crash in crashes(logcat):
        print(f'::error title=App crash during UI tests (attempt {attempt})::{crash}')


if __name__ == '__main__':
    main(*sys.argv[1:4])

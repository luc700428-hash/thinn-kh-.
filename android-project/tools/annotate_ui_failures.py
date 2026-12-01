#!/usr/bin/env python3
"""Print GitHub annotations for failed tests, release lint errors and app crashes (public without sign-in).

Usage: annotate_ui_failures.py RESULTS_DIR LOGCAT_OR_- LABEL [LINT_XML]
"""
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
                detail = ((node.get('message') or '') + ' ' + (node.text or '')).strip()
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
        if ('FATAL EXCEPTION' in line or 'ANR in io.atmos.weather' in line or 'Fatal signal' in line
                or ('io.atmos.weather' in line and ('has died' in line or 'Process crashed' in line or 'Instrumentation run failed' in line))):
            block = [re.sub(r'^.*?: ', '', l) for l in lines[i:i + 14]]
            found.append(clean(' / '.join(block)))
    return found[:3]


def lint_errors(lint_xml):
    path = Path(lint_xml) if lint_xml else None
    if path is None or not path.is_file():
        return []
    out = []
    try:
        tree = ET.parse(path)
    except ET.ParseError:
        return []
    for issue in tree.iter('issue'):
        if issue.get('severity') not in ('Error', 'Fatal'):
            continue
        loc = issue.find('location')
        where = f"{loc.get('file', '').split('/app/')[-1]}:{loc.get('line', '')}" if loc is not None else ''
        out.append(clean(f"{issue.get('id')}: {issue.get('message')} {where}", 600))
    return out[:10]


def main(results, logcat, attempt, lint_xml=None):
    shown = 0
    for name, detail in failures(results):
        if shown < 20:
            print(f'::error title=Test failed ({attempt}): {name}::{detail}')
        shown += 1
    if shown > 20:
        print(f'::error title=Tests failed ({attempt})::{shown} failing tests in total')
    for crash in crashes(logcat):
        print(f'::error title=App crash during UI tests ({attempt})::{crash}')
    issues = lint_errors(lint_xml)
    for issue in issues:
        print(f'::error title=Release lint error::{issue}')
    if shown == 0 and not issues and logcat == '-':
        reports = list(Path(results).rglob('TEST-*.xml')) if Path(results).is_dir() else []
        cases = 0
        for report in reports:
            try:
                cases += sum(1 for _ in ET.parse(report).iter('testcase'))
            except ET.ParseError:
                pass
        print(f'::error title=No failing test recorded ({attempt})::{len(reports)} reports, {cases} tests, none failed. '
              'The test JVM probably crashed (out of memory) or the step timed out before writing results.')


if __name__ == '__main__':
    main(*sys.argv[1:5])

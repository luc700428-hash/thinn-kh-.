#!/usr/bin/env python3
"""Print the failed JVM tests as the last lines of the CI log, so the failure screen shows them.

Usage: list_failed_tests.py RESULTS_DIR
Each failed test: its class, its name and the first line of why it failed.
"""
from pathlib import Path
import os
import re
import sys
import xml.etree.ElementTree as ET


def failed(results):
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
                text = (node.get('message') or node.text or '').strip()
                why = re.sub(r'\s+', ' ', text.splitlines()[0] if text else 'no message')[:240]
                cls = (case.get('classname') or '').rsplit('.', 1)[-1]
                out.append('%s > %s FAILED: %s' % (cls, case.get('name'), why))
    return out


def main(argv):
    lines = failed(argv[1] if len(argv) > 1 else '.')
    print('')
    print('==== 失敗的測試 Failed tests (%d) ====' % len(lines))
    for line in lines[:40]:
        print(line)
    if len(lines) > 40:
        print('…and %d more' % (len(lines) - 40))
    print('==== 請把上面這幾行傳給 Claude ====')
    # The same list on the run's summary page, the first page GitHub shows (no log to open).
    summary = os.environ.get('GITHUB_STEP_SUMMARY')
    if summary:
        with open(summary, 'a', encoding='utf-8') as f:
            f.write('### 失敗的測試 Failed tests (%d)\n\n' % len(lines))
            f.write(''.join('- `%s`\n' % line.replace('`', "'") for line in lines[:40]) or '- （找不到測試結果檔）\n')
            f.write('\n')


if __name__ == '__main__':
    main(sys.argv)

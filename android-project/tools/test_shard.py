#!/usr/bin/env python3
"""Split the app's JVM test classes into N groups so CI runs them on N machines at once.

Usage: test_shard.py SHARD COUNT  -> prints Gradle --tests arguments for that group.
Whole source files go to one group, so every class declared in a file runs on the same machine;
the groups together cover every file exactly once. Files are dealt longest first to the group with
the least work so far, using the seconds each file took on a full run (others count as a few
seconds: starting their test process). The last group also runs release lint, so it starts loaded.
"""
from pathlib import Path
import re
import sys

TESTS = Path(__file__).resolve().parents[1] / 'app/src/test/java'
# Seconds per file on a full local run (2026-12); files not listed take about DEFAULT.
SECONDS = {
    'io/atmos/weather/ui/AdaptiveSettingsRenderingTest.kt': 754,
    'io/atmos/weather/earthquake/SeismicReportPagesRenderingTest.kt': 395,
    'io/atmos/weather/ui/UiLayoutAuditTest.kt': 326,
    'io/atmos/weather/ui/UntranslatedTextAuditTest.kt': 188,
    'io/atmos/weather/ui/LiquidGlassMorphRenderingTest.kt': 132,
    'io/atmos/weather/ui/TabletAdaptiveRenderingTest.kt': 78,
    'io/atmos/weather/ui/ThemeColorRenderingTest.kt': 75,
    'io/atmos/weather/ui/SeismicTabletRenderingTest.kt': 41,
    'io/atmos/weather/ui/WeatherInformationRenderingTest.kt': 41,
    'io/atmos/weather/ui/TabletDockRenderingTest.kt': 35,
    'io/atmos/weather/ui/LanguageLayoutAuditTest.kt': 32,
    'io/atmos/weather/ui/IPadWorkspaceRenderingTest.kt': 31,
}
DEFAULT = 12
LINT = 480
CLASS = re.compile(r'^(?:(?:abstract|open|internal|private|data)\s+)*class\s+(\w+)', re.M)


def files():
    return sorted(p for p in TESTS.rglob('*.kt'))


def classes(path):
    text = path.read_text(encoding='utf-8')
    package = re.search(r'^package\s+([\w.]+)', text, re.M)
    prefix = package.group(1) + '.' if package else ''
    return [prefix + name for name in CLASS.findall(text)]


def groups(count):
    out = [[] for _ in range(count)]
    load = [0] * count
    load[-1] += LINT if count > 1 else 0
    weight = lambda p: SECONDS.get(p.relative_to(TESTS).as_posix(), DEFAULT)
    for path in sorted(files(), key=lambda p: (-weight(p), p.as_posix())):
        i = min(range(count), key=lambda k: (load[k], k))
        out[i].extend(classes(path)); load[i] += weight(path)
    return out


def shard_of(classname, count):
    for i, names in enumerate(groups(count)):
        if classname in names:
            return i
    raise KeyError(classname)


if __name__ == '__main__':
    shard, count = int(sys.argv[1]), int(sys.argv[2])
    if not 0 <= shard < count:
        raise SystemExit('shard out of range')
    print(' '.join(f'--tests {name}' for name in groups(count)[shard]))

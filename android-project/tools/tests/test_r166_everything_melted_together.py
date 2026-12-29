"""Nothing that could be opened before may be lost on the way: neither by 26.1.017, which made a strip of five pages of twenty-six tools, nor by r173, which took the strip away again."""
import re
import unittest
import zlib
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
SRC = ROOT / 'app/src/main/java/io/atmos/weather'
I18N = ROOT / 'app/src/main/assets/i18n'


def read(path):
    return (SRC / path).read_text(encoding='utf-8')


HOME = read('presentation/home/WeatherHomeScreen.kt')
INDEX = read('melt/MeltIndex.kt')
MELT = {p.name: p.read_text(encoding='utf-8') for p in sorted((SRC / 'melt').glob('*.kt'))}
# title, where it is now, how it opens, other words
FEATURES = re.findall(r'Feature\("([^"]+)", "([^"]+)", [\w.]+, C\.\w+, "([^"]+)"', INDEX)
OPEN = HOME[HOME.index('fun openWorkspaceDetail('):HOME.index('SideEffect { io.atmos.weather.alerts.LiveNotices.openHazard')]


def section(name, end):
    s = INDEX[INDEX.index(name):]
    return s[:s.index(end)]


class NothingIsLost(unittest.TestCase):
    def test_every_old_tool_is_listed(self):
        page = read('ui/GlassNavigation.kt')
        page = page[page.index('fun AppGlassToolsPage('):page.index('internal object SettingsJump')]
        old = re.findall(r'Entry\("([^"]+)"', page)
        self.assertEqual(25, len(old))
        self.assertEqual([], [t for t in old if t not in {f[0] for f in FEATURES}])

    def test_every_feature_and_every_setting(self):
        groups = section('val groups', 'val features')
        self.assertGreaterEqual(len(re.findall(r'Feature\("', groups)), 34)
        titles = {f[0] for f in FEATURES}
        settings = re.findall(r'SettingsEntry\("([^"]+)"', read('ui/GlassNavigation.kt'))
        # The place of the tab bar is a setting tablets alone have.
        self.assertEqual([], [t for t in settings if t not in titles and t != '平板 Dock 位置'])

    def test_every_way_in_leads_somewhere(self):
        names = set(re.findall(r'"([\w:-]+)"(?=(?:,"[\w:-]+")*->)', OPEN))
        life = set(re.findall(r'"([\w-]+)" to "', read('life/LifePages.kt').split('object LifeFeatures')[1].split('fun title')[0]))
        tools = set(re.findall(r'"([^"]+)" -> \{', read('ui/EverydayToolsSheet.kt')))
        settings = set(re.findall(r'"(\w+)"->', read('ui/GlassNavigation.kt').split('when(detail){')[1].split('else->')[0])) | {'accessibility'}
        advanced = set(re.findall(r'"(\S+?)" -> "', HOME.split('fun advancedSettingsTitle')[1].split('\n}')[0])) | {'聲音'}
        self.assertTrue(FEATURES)
        for title, _, way in FEATURES:
            for step in way.split('+'):
                kind, _, rest = step.partition(':')
                if kind == 'life':
                    self.assertTrue(rest in life or f'"life:{rest}"' in OPEN, title)
                elif kind == 'util':
                    self.assertIn(rest, tools, title)
                elif kind == 'settings':
                    self.assertIn(rest, settings, title)
                elif kind == 'advanced':
                    self.assertIn(rest, advanced, title)
                else:
                    self.assertIn(step, names, title)

    def test_the_old_names_still_open_something(self):
        # What widgets, notifications and links of 26.1.016 ask for.
        for name in ('marine', 'sky', 'stars', 'alerts', 'insights', 'typhoon', 'tasks', 'briefing', 'diagnostics',
                     'push', 'lifestyle', 'alarm', 'update', 'radar', 'advanced'):
            self.assertRegex(OPEN, rf'"{name}"(?:,"\w+")*->', name)
        self.assertIn('"radar"->openRadar(null)', OPEN)
        self.assertIn('"life:isle","life:isle-TEMP"->openWorkspaceDetail("radar:TEMP")', OPEN)
        self.assertIn('"life:isle-snow"->openWorkspaceDetail("radar:SNOW")', OPEN)
        self.assertIn('getBooleanExtra("open_radar",false)', HOME)


class SavedThingsSurvive(unittest.TestCase):
    def test_the_old_order_of_the_home_page_is_kept_aside(self):
        s = read('presentation/home/HomeCardLayout.kt')
        for key in ('home_melted_r166', 'home_card_before_r166', 'home_card_hidden_before_r166'):
            self.assertIn(key, s)
        for word in ('恢復預設', '用原本的排法', '用新的排法'):
            self.assertIn(word, s)

    def test_no_card_of_the_home_page_is_gone(self):
        for card in ('"outing" ->', '"daily" ->', '"forecast" ->', '"radar" ->', '"details" ->', '"commute" ->', '"key" ->'):
            self.assertIn(card, HOME)


class EveryLanguage(unittest.TestCase):
    def test_what_the_pages_say_is_translated(self):
        have = {l.split('\t')[0] for l in (I18N / 'en.tsv').read_text(encoding='utf-8').splitlines() if l}
        # Words for the search alone, ways in, and letters put together with others.
        skip = {f for t in FEATURES for f in t} | {'週', '一二三四五六日'}
        missing = []
        for name, s in MELT.items():
            s = re.sub(r'/\*.*?\*/', '', s, flags=re.S)
            s = '\n'.join(re.sub(r'(?<!:)//.*', '', l) for l in s.split('\n'))
            if name == 'MeltIndex.kt':
                s = s[:s.index('internal object MeltIndex')] + s[s.index('internal object MeltPlaces'):]
            for t in re.findall(r'"((?:[^"\\\n]|\\.)*[一-鿿](?:[^"\\\n]|\\.)*)"', s):
                t = t.replace('\\n', '\n').replace('\\"', '"')
                if '$' in t or t in skip or t.startswith('util:'):
                    continue
                if '%08x' % zlib.crc32(t.encode()) not in have:
                    missing.append((name, t))
        for title, now, _ in FEATURES:
            for t in (title, now):
                if '%08x' % zlib.crc32(t.encode()) not in have:
                    missing.append(('MeltIndex.kt', t))
        self.assertEqual([], missing)

    def test_the_places_for_numbers_are_the_same_everywhere(self):
        import glob
        key = '%08x' % zlib.crc32('最熱：{a} {x}°　最冷：{b} {y}°'.encode())
        for f in glob.glob(str(I18N / '*.tsv')):
            if Path(f).stem in ('templates', 'zh-HK-words'):
                continue
            row = [l for l in Path(f).read_text(encoding='utf-8').splitlines() if l.startswith(key)]
            self.assertEqual(1, len(row), f)
            self.assertEqual(['{a}', '{b}', '{x}', '{y}'], sorted(re.findall(r'\{\w\}', row[0])), f)


if __name__ == '__main__':
    unittest.main()

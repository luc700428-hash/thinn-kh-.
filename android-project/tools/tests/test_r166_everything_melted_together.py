"""26.1.017: five pages in place of twenty-six tools; nothing that could be opened before may be lost on the way."""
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
OPEN = HOME[HOME.index('fun openWorkspaceDetail('):HOME.index('SideEffect { io.atmos.weather.alerts.LiveNotices.reportRain')]


def section(name, end):
    s = INDEX[INDEX.index(name):]
    return s[:s.index(end)]


class NothingIsLost(unittest.TestCase):
    def test_every_old_tool_is_listed(self):
        page = read('ui/GlassNavigation.kt')
        page = page[page.index('fun AppGlassToolsPage('):page.index('internal object SettingsJump')]
        old = re.findall(r'Entry\("([^"]+)"', page)
        self.assertEqual(26, len(old))
        self.assertEqual([], [t for t in old if t not in {f[0] for f in FEATURES}])

    def test_forty_three_features_and_every_setting(self):
        groups = section('val groups', 'val features')
        self.assertEqual(43, len(re.findall(r'Feature\("', groups)))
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
        subjects = {'DAY', 'RAIN', 'ISLE', 'SAFE', 'SKY'}
        cards = set(re.findall(r'MeltCard\("([\w-]+)"', ''.join(MELT.values())))
        # The reminders at the foot of a page are named after it.
        self.assertIn('MeltCard("${s.name.lowercase()}-tell")', MELT['MeltTells.kt'])
        cards |= {s.lower() + '-tell' for s in subjects}
        self.assertTrue(FEATURES)
        for title, _, way in FEATURES:
            for step in way.split('+'):
                kind, _, rest = step.partition(':')
                if kind == 'melt':
                    page, seg, card = (rest.split(':') + ['', ''])[:3]
                    self.assertIn(page, subjects, title)
                    if seg:
                        self.assertRegex(''.join(MELT.values()), rf'"{seg}"', title)
                    if card:
                        self.assertIn(card, cards, title)
                elif kind == 'life':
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
        self.assertIn('"radar"->melt.go(io.atmos.weather.melt.Subject.RAIN,"isle")', OPEN)
        self.assertIn('"life:isle"->melt.go(io.atmos.weather.melt.Subject.ISLE,"temp")', OPEN)
        self.assertIn('getBooleanExtra("open_radar", false)) melt.go(io.atmos.weather.melt.Subject.RAIN', HOME)


class SavedThingsSurvive(unittest.TestCase):
    def test_the_old_order_of_the_home_page_is_kept_aside(self):
        s = read('presentation/home/HomeCardLayout.kt')
        for key in ('home_melted_r166', 'home_card_before_r166', 'home_card_hidden_before_r166'):
            self.assertIn(key, s)
        for word in ('恢復預設', '用原本的排法', '用新的排法'):
            self.assertIn(word, s)

    def test_no_card_of_the_home_page_is_gone(self):
        for card in ('"outing" ->', '"daily" ->', '"isle" ->', '"forecast" ->', '"radar" ->', '"details" ->', '"commute" ->', '"key" ->'):
            self.assertIn(card, HOME)


class TheCanvas(unittest.TestCase):
    def test_nothing_is_composed_again_for_a_picture(self):
        strip = MELT['MeltStrip.kt']
        words = strip[strip.index('private fun MeltWords'):]
        self.assertIn('drawBehind { ui.beat', words)
        self.assertNotRegex(strip, r'rememberInfiniteTransition|infiniteRepeatable')

    def test_it_paints_with_the_display_and_rests_when_covered(self):
        stage = MELT['MeltStage.kt']
        self.assertIn('postFrameCallback', stage)
        self.assertIn('DecorFrames.atRest', stage)
        self.assertIn('if ((!running || DecorFrames.atRest) && shown > 2)', stage)
        # Points go first, then the size of the picture; the rate never does.
        self.assertIn('never less often', stage)
        self.assertNotIn('odd = !odd', stage)

    def test_a_page_opens_with_its_picture(self):
        self.assertIn('fun warm()', MELT['MeltStage.kt'])
        self.assertIn('canvas.stage.warm()', HOME)

    def test_the_first_picture_of_a_page_is_light(self):
        strip = MELT['MeltStrip.kt']
        # Only the page that is asked for is made at once, and of it one card a picture; its neighbours when all lies still.
        self.assertIn('if (near || made[i] == true)', strip)
        self.assertIn('beyondViewportPageCount = 1', strip)
        self.assertIn('MeltTurn(still || scroll.value > 0)', strip)
        self.assertIn('derivedStateOf { turn.shown > mine }', MELT['MeltKit.kt'])
        # The painted picture is read where it is drawn, never where the page is made.
        self.assertNotIn('picture?.let { Image(', strip)
        # The weather under the strip is not made anew when the strip closes.
        self.assertIn('if(!tabletWindow&&!(stripOver&&target==0&&mainPager.currentPage==0))tabResetEpochs[target]', HOME)

    def test_an_emulator_never_gets_the_canvas_of_a_graphics_chip(self):
        self.assertIn('mutableStateOf(Engine3.broken || io.atmos.weather.ui.LiquidGlassKit.softwareRenderedDevice)', MELT['MeltStrip.kt'])

    def test_a_phone_whose_chip_cannot_still_sees_all_of_it(self):
        flat = MELT['MeltFlat.kt']
        for kind in ('ISLE', 'SHEET', 'STORM', 'SKY', 'GLOBE'):
            self.assertIn(f'Pose.{kind}', flat)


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
        key = '%08x' % zlib.crc32('{a} 最涼 {x}，{b} 最熱 {y}'.encode())
        for f in glob.glob(str(I18N / '*.tsv')):
            if Path(f).stem in ('templates', 'zh-HK-words'):
                continue
            row = [l for l in Path(f).read_text(encoding='utf-8').splitlines() if l.startswith(key)]
            self.assertEqual(1, len(row), f)
            self.assertEqual(['{a}', '{b}', '{x}', '{y}'], sorted(re.findall(r'\{\w\}', row[0])), f)


if __name__ == '__main__':
    unittest.main()

import re, unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
SRC = ROOT / 'app/src/main/java/io/atmos/weather'
RES = ROOT / 'app/src/main/res'
ASSETS = ROOT / 'app/src/main/assets/i18n'
HAN = re.compile(r'[一-鿿]')


class TranslationCoverageTests(unittest.TestCase):
    def test_spoken_labels_go_through_the_translator(self):
        """A Chinese content/state description must be wrapped in trd(), or TalkBack reads Chinese in every language."""
        bad = []
        for p in SRC.rglob('*.kt'):
            for n, line in enumerate(p.read_text().splitlines(), 1):
                for m in re.finditer(r'(contentDescription|stateDescription)\s*=\s*"([^"]*)"', line):
                    if HAN.search(m.group(2)): bad.append(f'{p.relative_to(SRC)}:{n}')
                for m in re.finditer(r'\b(?:Icon|Image)\((?:[^,()"]|\([^()]*\))+,\s*"([^"]*)"', line):
                    if HAN.search(m.group(1)): bad.append(f'{p.relative_to(SRC)}:{n}')
        self.assertEqual([], bad)

    def test_only_translating_text_is_drawn(self):
        """Material's own Text skips translation; screens draw with AppText."""
        plain = [str(p.relative_to(SRC)) for p in SRC.rglob('*.kt')
                 if re.search(r'^import androidx\.compose\.material3\.Text$', p.read_text(), re.M)]
        self.assertEqual([], plain)

    def test_widget_layouts_have_no_chinese_literals(self):
        bad = [str(p.relative_to(RES)) for p in (RES / 'layout').glob('*.xml')
               if re.search(r'android:(text|contentDescription|format12Hour|format24Hour)="[^"@]*[一-鿿]', p.read_text())]
        self.assertEqual([], bad)

    def test_every_language_has_every_widget_string(self):
        base = set(re.findall(r'<string name="([^"]+)"(?! translatable="false")', (RES / 'values/strings.xml').read_text()))
        for d in sorted(RES.glob('values-*')):
            f = d / 'strings.xml'
            if not f.exists(): continue
            have = set(re.findall(r'<string name="([^"]+)"', f.read_text()))
            self.assertEqual(set(), base - have, d.name)
        self.assertTrue((RES / 'values-zh-rHK/strings.xml').exists())

    def test_hong_kong_language_is_offered_and_complete(self):
        # The translation engine is shared with the iPhone app (core module).
        i18n = (SRC.parents[6] / 'core/src/commonMain/kotlin/io/atmos/weather/ui/I18n.kt').read_text()
        self.assertIn('ZH_HK("zh-HK", "繁體中文（香港）"', i18n)
        self.assertTrue((ASSETS / 'zh-HK.tsv').stat().st_size > 1000)
        self.assertTrue((ASSETS / 'zh-HK-words.tsv').exists())
        words = dict(l.split('\t') for l in (ASSETS / 'zh-HK-words.tsv').read_text().splitlines())
        self.assertEqual('軟件', words['軟體'])
        self.assertEqual('網絡', words['網路'])

    def test_no_contested_titles_in_any_language(self):
        for f in ASSETS.glob('*.tsv'):
            text = f.read_text()
            for bad in ('中國香港', '中国香港', 'Hong Kong, China', '中國台灣', '中国台湾', '中華台北', '中华台北'):
                self.assertNotIn(bad, text, f.name)

    def test_all_languages_share_one_set_of_keys(self):
        keys = lambda name: {l.split('\t')[0] for l in (ASSETS / name).read_text().splitlines() if l}
        en = keys('en.tsv')
        for name in ('ko.tsv', 'vi.tsv', 'ms.tsv', 'id.tsv', 'th.tsv', 'fr.tsv', 'de.tsv', 'es.tsv', 'pt.tsv'):
            self.assertEqual(set(), en ^ keys(name), name)


if __name__ == '__main__':
    unittest.main()


class ReleaseNotesWordingTests(unittest.TestCase):
    def test_release_notes_never_mention_ios(self):
        import sys
        sys.path.insert(0, str(ROOT / 'tools'))
        import create_ota_manifest as m
        notes = (ROOT / 'tools/stable_maintenance_notes.md').read_text()
        m.validate_concise_notes(notes)
        self.assertNotRegex(notes, r'(?i)\bi\s*os\b|iphone|apple|蘋果')
        with self.assertRaises(ValueError):
            m.validate_concise_notes(notes.replace('全新地點頁面', '媲美 iOS 的全新地點頁面'))


class PlayConsoleWarningsTests(unittest.TestCase):
    def test_retired_window_bar_colour_setters_are_not_used_on_android_15(self):
        """Google Play flags Window.setStatusBarColor / setNavigationBarColor (retired in Android 15)."""
        bad = []
        for p in SRC.rglob('*.kt'):
            text = p.read_text()
            for n, line in enumerate(text.splitlines(), 1):
                if re.search(r'\bstatusBarColor\s*=|setStatusBarColor\(', line): bad.append(f'{p.name}:{n}')
                if re.search(r'\bnavigationBarColor\s*=|setNavigationBarColor\(', line):
                    # Allowed only behind a check for versions before Android 15.
                    window = '\n'.join(text.splitlines()[max(0, n - 4):n])
                    if 'SDK_INT<35' not in window.replace(' ', ''): bad.append(f'{p.name}:{n}')
        self.assertEqual([], bad)
        self.assertIn('enableEdgeToEdge()', (SRC / 'MainActivity.kt').read_text())

    def test_fragment_library_is_current(self):
        gradle = (ROOT / 'app/build.gradle.kts').read_text()
        self.assertRegex(gradle, r'androidx\.fragment:fragment(-ktx)?:1\.(8|9|1\d)\.')

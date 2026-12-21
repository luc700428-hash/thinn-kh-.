"""r146: the rain radar loads (LUC's recording on 26.0.455 stayed on 「載入全部後開始播放 1/13」), and
place names stay Traditional Chinese (合歡山 showed as 合欤山)."""
import json
import re
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
JAVA = ROOT / 'app/src/main/java/io/atmos/weather'
CORE = ROOT / 'core/src/commonMain/kotlin/io/atmos/weather/core'
TABLE = ROOT / 'app/src/main/assets/i18n/s2t-chars.txt'


def kotlin_pairs(text):
    """The pairs exactly as HanChars.load reads them (UTF-16 units, as the r145 reading did)."""
    units = text.encode('utf-16-le')
    chars = [units[i:i + 2].decode('utf-16-le', 'surrogatepass') for i in range(0, len(units), 2)]
    return {chars[i]: chars[i + 1] for i in range(0, len(chars) - 1, 2)}


class RadarLoads(unittest.TestCase):
    def setUp(self):
        self.c = (JAVA / 'radar/CwaHighDefinitionRadar.kt').read_text(encoding='utf-8')
        self.v = (JAVA / 'radar/NativeRadarViewer.kt').read_text(encoding='utf-8')

    def test_downloads_outlive_the_page_loader_and_are_shared(self):
        self.assertIn('private val background=CoroutineScope(SupervisorJob()+Dispatchers.IO)', self.c)
        self.assertIn('val created=background.async(start=CoroutineStart.LAZY){download(frame,target)}', self.c)
        self.assertIn('if(running!=null&&!running.isCompleted)return running.await()', self.c)
        self.assertIn('created.invokeOnCompletion{inflight.remove(target.name,created)}', self.c)
        self.assertNotIn('fileLocks', self.c)

    def test_progress_and_reason_are_shown(self):
        self.assertIn('progress?.set(0,out.size().toLong())', self.c)
        self.assertIn('if(code!=200)throw HttpStatus(code)', self.c)
        self.assertIn('fun recentProblem(', self.c)
        self.assertIn('CwaHighDefinitionRadar.downloaded(context,f)', self.v)
        self.assertIn('" · $loadPercent%"', self.v)
        self.assertIn('氣象署雷達圖下載失敗', self.v)
        self.assertIn('可先切到全球雷達', self.v)

    def test_all_missing_times_are_asked_for_at_once(self):
        self.assertNotIn('batchSize', self.v)
        self.assertIn('pending.map{next->launch {', self.v)
        self.assertIn('CwaHighDefinitionRadar.fetch(context,next);cutGate.withPermit{CwaHighDefinitionRadar.tiles(context,next,missing)}', self.v)
        self.assertIn('}}.joinAll()', self.v)

    def test_wifi_prefetches_the_whole_two_hours(self):
        home = (JAVA / 'presentation/home/WeatherHomeScreen.kt').read_text(encoding='utf-8')
        self.assertIn('CwaHighDefinitionRadar.prefetchTimeline(context)', home)
        self.assertIn('if(cm?.isActiveNetworkMetered!=false) return@LaunchedEffect', home)

    def test_kotlin_tests_cover_it(self):
        t = (ROOT / 'app/src/test/java/io/atmos/weather/radar/CwaHighDefinitionRadarTest.kt').read_text(encoding='utf-8')
        self.assertIn('fun aFailedDownloadIsDescribedInWords()', t)
        self.assertIn('fun downloadProgressReadsTheCache()', t)


class PlaceNamesStayTraditional(unittest.TestCase):
    def setUp(self):
        self.text = TABLE.read_text(encoding='utf-8')

    def test_table_has_only_single_unit_characters(self):
        self.assertTrue(all(ord(c) <= 0xFFFF for c in self.text))
        self.assertEqual(len(self.text) % 2, 0)
        self.assertEqual(kotlin_pairs(self.text), {self.text[i]: self.text[i + 1] for i in range(0, len(self.text), 2)})

    def test_traditional_characters_stay_and_simplified_convert(self):
        m = kotlin_pairs(self.text)
        t = lambda s: ''.join(m.get(c, c) for c in s)
        for name in ['合歡山', '台北101大樓', '樹林區', '桃園機場', '來義鄉', '楊梅區', '橋頭區', '梧棲區', '南庄鄉', '苧麻']:
            self.assertEqual(name, t(name))
        self.assertEqual('合歡山東峰', t('合欢山东峰'))
        self.assertEqual('楊梅區', t('杨梅区'))
        values = set(m.values())
        self.assertFalse([k for k, v in m.items() if k != v and k in values])

    def test_every_taiwan_township_name_is_unchanged(self):
        m = kotlin_pairs(self.text)
        places = json.loads((ROOT / 'app/src/main/assets/locations/taiwan_townships.json').read_text(encoding='utf-8'))['places']
        for p in places:
            self.assertEqual(p['name'], ''.join(m.get(c, c) for c in p['name']), p['name'])

    def test_reading_pairs_by_character(self):
        k = (CORE / 'Translations.kt').read_text(encoding='utf-8')
        self.assertIn('val wide = c.isHighSurrogate() && i + 1 < pairs.length && pairs[i + 1].isLowSurrogate()', k)
        self.assertIn('if (a.length == 1 && b.length == 1) put(a[0], b[0])', k)

    def test_saved_names_are_repaired(self):
        p = (CORE / 'PlaceNames.kt').read_text(encoding='utf-8')
        pairs = re.search(r'private const val MISREAD = "([^"]+)"', p).group(1)
        fix = {pairs[i]: pairs[i + 1] for i in range(0, len(pairs), 2)}
        self.assertEqual('合歡山', ''.join(fix.get(c, c) for c in '合欤山'))
        self.assertEqual('樹林區', ''.join(fix.get(c, c) for c in '栖林區'))
        self.assertIn('regions(traditional(repair(raw)))', p)
        m = kotlin_pairs(self.text)
        # Every wrong character is a simplified one, so a Taiwan name never holds it.
        self.assertTrue(all(bad in m and m[bad] != bad for bad in fix))
        tests = (ROOT / 'core/src/commonTest/kotlin/io/atmos/weather/core/CoreTest.kt').read_text(encoding='utf-8')
        self.assertIn('fun pairsAfterAWideCharacterStayAligned()', tests)
        self.assertIn('fun namesSavedWithMisreadCharactersArePutRight()', tests)

    def test_one_entry_per_place_in_search(self):
        s = (JAVA / 'location/CitySearch.kt').read_text(encoding='utf-8')
        self.assertIn("(tail.length>=2&&tail!=\"台灣\"&&own(it.name)==tail&&near(it,c,.05))", s)


if __name__ == '__main__':
    unittest.main()


class ChiayiLandmarksRedrawn(unittest.TestCase):
    """r146: LUC asked for every Chiayi landmark to be redrawn at the 85 Sky Tower's level of detail."""
    def test_the_four_are_detailed(self):
        import sys
        sys.path.insert(0, str(ROOT / 'tools'))
        import landmark_art as LA
        for id_, width, least in (('chiayi_fountain', 62, 600), ('hinoki_village', 92, 800), ('alishan_railway', 100, 900), ('high_heel_church', 70, 300)):
            self.assertEqual(width, LA.LANDMARKS[id_][1], id_)
            self.assertGreaterEqual(len(LA.drawing(id_)), least, id_)
        art = (JAVA / 'visual/LandmarkArt.kt').read_text(encoding='utf-8')
        for line in ('detailed("hinoki_village", "嘉義檜意森活村", 92f)', 'detailed("high_heel_church", "高跟鞋教堂", 70f)',
                     'spec("chiayi_fountain", "嘉義中央噴水池", 62f)', 'spec("alishan_railway", "阿里山小火車與神木", 100f)'):
            self.assertIn(line, art)


class LandmarksInColour(unittest.TestCase):
    """r146: LUC wants the landmarks in full colour; the four Chiayi ones come first as the sample."""
    def test_chiayi_is_fully_painted_and_the_app_reads_colours(self):
        import sys
        sys.path.insert(0, str(ROOT / 'tools'))
        import landmark_art as LA
        self.assertEqual(67, len(LA.LANDMARKS))
        for id_ in LA.LANDMARKS:                          # LUC: every landmark in the library in colour
            paints = [c for _, c in LA.painted(id_)]
            self.assertTrue(paints and all(c is not None for c in paints), id_)
        self.assertIsNone(LA.colour((LA.SHADED, 0x808080), 'glow', (0, 0, 0), (255, 213, 138), False))
        self.assertEqual((255, 213, 138), LA.colour((LA.EXACT, 0x123456), 'window', (0, 0, 0), (255, 213, 138), True))
        kt = (JAVA / 'visual/LandmarkDrawings.kt').read_text(encoding='utf-8')
        self.assertIn('kind == "BXL1" || kind == "BXL2"', kt)
        self.assertIn('fun colour(mode: Int, rgb: Int, role: Int, ink: LandmarkInk): Color?', kt)
        self.assertIn('if (r.mode == 0) colors.getOrNull(r.role) else colour(r.mode, r.rgb, r.role, ink)', kt)

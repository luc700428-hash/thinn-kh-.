"""r140: detailed landmark drawings for every county and city in Taiwan and the cities abroad."""
import os
import re
import struct
import sys
import unittest

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), '..', '..'))
sys.path.insert(0, os.path.join(ROOT, 'tools'))
import landmark_art as LA  # noqa: E402

ASSET = os.path.join(ROOT, 'app/src/main/assets/landmarks/landmarks.bin')
VIS = os.path.join(ROOT, 'app/src/main/java/io/atmos/weather/visual')
ARGS = {0: 2, 1: 2, 2: 4, 3: 6, 4: 0, 5: 4}


def read(rel):
    with open(os.path.join(ROOT, rel), encoding='utf-8') as f:
        return f.read()


def decode(data):
    """Reads landmarks.bin the way LandmarkDrawings.parse does."""
    assert data[:4] == b'BXL2'
    i = 4
    (count,) = struct.unpack_from('>H', data, i); i += 2
    out = {}
    for _ in range(count):
        n = data[i]; i += 1
        id_ = data[i:i + n].decode(); i += n
        (n,) = struct.unpack_from('>H', data, i); i += 2
        name = data[i:i + n].decode('utf-8'); i += n
        (width,) = struct.unpack_from('>f', data, i); i += 4
        (nruns,) = struct.unpack_from('>I', data, i); i += 4
        runs = []
        for _ in range(nruns):
            role, mode, red, green, blue, stroke, ncmd = struct.unpack_from('>BBBBBfI', data, i); i += 13
            assert mode in (0, 1, 2)
            cmds = []
            for _ in range(ncmd):
                op = data[i]; i += 1
                k = ARGS[op]
                vals = struct.unpack_from('>%dh' % k, data, i); i += 2 * k
                cmds.append((op, [v / 100 for v in vals]))
            runs.append((role, stroke, cmds))
        out[id_] = (name, width, runs)
    assert i == len(data), 'trailing bytes'
    return out


class LandmarkDrawingsTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        with open(ASSET, 'rb') as f:
            cls.data = f.read()
        cls.drawings = decode(cls.data)
        cls.scene = read('app/src/main/java/io/atmos/weather/visual/LandmarkScene.kt')
        cls.art = read('app/src/main/java/io/atmos/weather/visual/LandmarkArt.kt')

    def test_asset_matches_the_drawings(self):
        self.assertEqual(LA.export_bytes(), self.data, 'run tools/generate_landmark_art.py after changing a drawing')

    def test_every_county_has_two_or_three(self):
        tw = re.findall(r'tw\("([^"]+)",[^,]+,[^,]+,([^)]*)\)', self.scene)
        self.assertEqual(22, len(tw))
        for name, specs in tw:
            n = len([s for s in specs.split(',') if s.strip()])
            self.assertIn(n, (2, 3), name)

    def test_every_named_landmark_has_a_drawing(self):
        vals = dict(re.findall(r'val (\w+) = (?:spec|detailed)\("([a-z0-9_]+)"', self.art))
        used = set(re.findall(r'A\.(\w+)', self.scene))
        self.assertTrue(used)
        for v in used:
            self.assertIn(vals[v], self.drawings, v)
        self.assertEqual(set(vals.values()), set(self.drawings))
        self.assertGreaterEqual(len(self.drawings), 67)

    def test_drawings_are_well_formed(self):
        for id_, (name, width, runs) in self.drawings.items():
            self.assertTrue(name and width > 0 and len(runs) > 8, id_)
            ys = []
            for role, stroke, cmds in runs:
                self.assertLess(role, len(LA.ROLES))
                self.assertGreaterEqual(stroke, 0)
                self.assertTrue(cmds)
                for op, vals in cmds:
                    self.assertTrue(all(abs(v) < 160 for v in vals), id_)
                    ys += vals[1::2]
            self.assertLess(max(ys), 110, id_)
            self.assertGreater(max(ys), 15, id_)

    def test_app_uses_the_drawings(self):
        self.assertIn('LandmarkDrawings.get(spec.id)', self.scene)
        # 26.1.004: a still picture, painted away from the main thread and only laid down per frame.
        self.assertIn('paintLandmarks(picks', self.scene)
        self.assertIn('Dispatchers.Default', self.scene)
        self.assertIn('LandmarkDrawings.preload()', read('app/src/main/java/io/atmos/weather/ThinnApplication.kt'))
        kt = read('app/src/main/java/io/atmos/weather/visual/LandmarkDrawings.kt')
        self.assertIn('"BXL2"', kt)
        self.assertIn('saveLayer', kt)

    def test_drawings_are_original(self):
        doc = LA.__doc__
        self.assertIn('original drawings', doc)
        self.assertIn('not traced', doc)

    def test_every_landmark_name_is_translated(self):
        """r141: the home screen reads the landmark names aloud, so an untranslated name fails the
        English screen audit (UntranslatedTextAuditTest) on the days that landmark is shown."""
        import zlib
        names = re.findall(r'(?:spec|detailed)\("[a-z0-9_]+", "([^"]+)"', self.art)
        self.assertGreaterEqual(len(names), 67)
        for lang in ['en', 'de', 'es', 'fr', 'id', 'ja', 'ko', 'ms', 'pt', 'th', 'vi', 'zh-CN']:
            keys = set()
            for line in read('app/src/main/assets/i18n/%s.tsv' % lang).splitlines():
                keys.add(line.split('\t', 1)[0])
            new = ['中正紀念堂', '野柳女王頭', '正濱漁港彩色屋', '新竹火車站', '合興車站', '勝興車站', '高美濕地風車', '彰化扇形車庫',
                   '中台禪寺', '嘉義檜意森活村', '高跟鞋教堂', '林百貨', '佛光山佛陀紀念館', '墾丁船帆石', '太魯閣長春祠', '鹿野高台熱氣球']
            for n in (names if lang not in ('ja', 'zh-CN') else new):
                self.assertIn(format(zlib.crc32(n.encode()), '08x'), keys, '%s: %s' % (lang, n))


if __name__ == '__main__':
    unittest.main()

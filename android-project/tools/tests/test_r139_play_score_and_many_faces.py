"""r139: Google Play's DEX code optimization (LUC 2026-12-20: 80 points, wants 100) and many more
moving faces for the Q buddy (「動態表情我要超多」)."""
import importlib.util
import re
import struct
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
JAVA = ROOT / 'app/src/main/java/io/atmos/weather/widgets'
DRAW = ROOT / 'app/src/main/res/drawable'


def active(text):
    return [l.strip() for l in text.splitlines() if l.strip() and not l.strip().startswith('#')]


def expressions():
    spec = importlib.util.spec_from_file_location('bx', ROOT / 'tools/buddy_expressions.py')
    m = importlib.util.module_from_spec(spec); spec.loader.exec_module(m); return m


class PlayOptimization(unittest.TestCase):
    def test_no_whole_library_package_is_kept(self):
        rules = active((ROOT / 'app/proguard-rules.pro').read_text())
        for line in rules:
            if line.startswith('-keep'):
                self.assertNotRegex(line, r'\.\*\*\s*\{\s*\*;\s*\}', line)
        self.assertNotIn('-keep class com.google.android.filament.** { *; }', rules)

    def test_filament_keeps_only_what_its_own_rules_miss(self):
        text = (ROOT / 'app/proguard-rules.pro').read_text()
        self.assertIn('-keepclassmembers class com.google.android.filament.Renderer$FrameInfo { <fields>; <init>(); }', text)
        self.assertIn('@UsedByNative', text)

    def test_release_is_full_r8(self):
        app = (ROOT / 'app/build.gradle.kts').read_text()
        for needed in ('isMinifyEnabled = true', 'isShrinkResources = true', 'proguard-android-optimize.txt'):
            self.assertIn(needed, app)
        self.assertNotIn('kept whole', app)
        props = (ROOT / 'gradle.properties').read_text()
        self.assertNotIn('android.enableR8.fullMode=false', props)


class ManyFaces(unittest.TestCase):
    def test_there_are_dozens_of_faces(self):
        bx = expressions()
        self.assertGreaterEqual(len(bx.ORDER), 60)
        kt = (JAVA / 'BuddyFaces.kt').read_text()
        names = re.findall(r'^    ([A-Z_]+)\("', kt, re.M)
        self.assertEqual(names, [k.upper() for k in bx.ORDER])

    def test_every_face_loops_and_stays_in_its_box(self):
        bx = expressions()
        def visible(prims):
            out = []
            for q in prims:
                if ((q[5] if q[0] in ('o', 'os') else q[2]) >> 24) <= 8:
                    continue
                out.append(tuple(round(v, 2) for v in (q[1:5] if q[0] in ('o', 'os') else [x for c in q[1] for x in c[1:]])))
            return out
        for key in bx.ORDER:
            for name, lay in bx.LAYOUTS:
                a = visible(bx.frame(key, lay, 0)); b = visible(bx.frame(key, lay, 1 - 1e-7))
                self.assertEqual(len(a), len(b), (key, name))
                for x, y in zip(a, b):
                    self.assertTrue(all(abs(p - q) < .06 for p, q in zip(x, y)), (key, name))
                x0, y0, w, h = bx.box(lay)
                for f in range(48):
                    bb = bx.bounds(bx.frame(key, lay, f / 48))
                    self.assertTrue(bb[0] >= x0 and bb[1] >= y0 and bb[2] <= x0 + w and bb[3] <= y0 + h, (key, name, f, bb))

    def test_widget_frames_and_app_samples_are_committed(self):
        bx = expressions()
        for key in bx.ORDER:
            for name, _ in bx.LAYOUTS:
                for f in range(24):
                    self.assertTrue((DRAW / f'buddy_vector_face_{key}_{name}_{f:02}.xml').is_file(), (key, name, f))
        self.assertFalse(list(DRAW.glob('buddy_vector_expr_*.xml')))
        data = (ROOT / 'app/src/main/assets/buddy/faces.bin').read_bytes()
        self.assertEqual(data[:4], b'BXF1')
        keys, count = struct.unpack('>hh', data[4:8])
        self.assertEqual((keys, count), (bx.APP_KEYS, len(bx.ORDER)))
        spec = importlib.util.spec_from_file_location('gen', ROOT / 'tools/generate_buddy_vectors.py')
        g = importlib.util.module_from_spec(spec); spec.loader.exec_module(g)
        self.assertEqual(g.faces_bin(), data)

    def test_app_changes_faces_with_mood_weather_hour_and_what_you_do(self):
        kt = (JAVA / 'BuddyExpression.kt').read_text()
        for needed in ('fun pool(mood: BuddyMood.Face, weather: BuddyMood.Weather, hour: Int', 'fun reactions(doing: Doing',
                       'context.assets.open("buddy/faces.bin")', 'blendsWithNext', 'const val HOLD_LOOPS = 3'):
            self.assertIn(needed, kt)
        page = (JAVA / 'BuddyPage.kt').read_text()
        for needed in ('BuddyExpression.pool(face, weather, hour, day)', 'BuddyExpression.Doing.FEED', 'BuddyExpression.Doing.PET_A_LOT',
                       'BuddyExpression.BLEND_MS', 'BuddyExpression.load(ctx)'):
            self.assertIn(needed, page)
        widget = (JAVA / 'WeatherBuddyWidget.kt').read_text()
        self.assertIn('BuddyExpression.pool(face,weather,hour,d.day)', widget)
        self.assertIn('BuddyExpression.reactions(BuddyExpression.Doing.PET', widget)
        self.assertIn('rect(R.id.buddy_eyes,.16f,eyeTop-.10f,.68f,.40f)', widget)


if __name__ == '__main__':
    unittest.main()

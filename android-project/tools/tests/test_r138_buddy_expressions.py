"""r138: the Q buddy has lively moving faces for every mood (LUC asked 2026-12-20).
r139 made the set much larger and moved the faces to tools/buddy_expressions.py; r138's nine faces
are still there, under the same names."""
import importlib.util
import re
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
JAVA = ROOT / 'app/src/main/java/io/atmos/weather/widgets'
DRAW = ROOT / 'app/src/main/res/drawable'
MOODS = ['love', 'happy', 'excited', 'sleepy', 'lonely', 'sad', 'hot', 'cold', 'scared']


def gen():
    spec = importlib.util.spec_from_file_location('gen', ROOT / 'tools/generate_buddy_vectors.py')
    g = importlib.util.module_from_spec(spec); spec.loader.exec_module(g); return g


class BuddyExpressions(unittest.TestCase):
    def test_every_mood_face_has_24_widget_frames_for_each_eye_layout(self):
        for layout in ('wide', 'moon'):
            for mood in MOODS:
                for f in range(24):
                    self.assertTrue((DRAW / f'buddy_vector_face_{mood}_{layout}_{f:02}.xml').is_file(), (layout, mood, f))

    def test_generator_reproduces_the_committed_frames(self):
        g = gen()
        for layout, mood, f in (('wide', 'love', 0), ('wide', 'sad', 13), ('moon', 'cold', 23)):
            self.assertIn(g.expression(layout, mood, f), (DRAW / f'buddy_vector_face_{mood}_{layout}_{f:02}.xml').read_text())

    def test_frames_loop_without_a_seam(self):
        g = gen()
        visible = lambda body: re.sub(r'<path [^>]*android:fillColor="#00[0-9A-F]{6}"/>', '', body)
        for mood in MOODS:
            self.assertEqual(visible(g.expression('wide', mood, 0)), visible(g.expression('wide', mood, g.EXPR_FRAMES)), mood)

    def test_app_draws_every_frame_and_widgets_flip_the_loop(self):
        # 26.1: the page became a game of its own (widgets/game); the faces are painted for the figures there.
        self.assertIn('BuddyExpression.draw(c, WeatherBuddyArt.Kind.SUN, moving, t * 1000f / BuddyExpression.LOOP_MS', (JAVA / 'game/three/FaceArt.kt').read_text())
        self.assertIn('BuddyExpression.draw(pen.c, kind, f, t', (JAVA / 'game/Puppet.kt').read_text())
        widget = (JAVA / 'WeatherBuddyWidget.kt').read_text()
        self.assertIn('(BuddyExpression.LOOP_MS/expression.size).toInt()', widget)

    def test_the_nine_faces_keep_their_formulas(self):
        py = (ROOT / 'tools/buddy_expressions.py').read_text()
        for snippet in ('h = 3.6 * (1 + .16 * max(0.0, sin(4 * pi * t)))', 'j = sin(12 * pi * t) * .6',
                        'p.oval(L.l - 1.5, y + 3.5 + 8 * t, 1.1, 1.6, TEAR, min(1, t / .12) * (1 - t))', 'o = .12 + .28 * (.5 + .5 * cos(2 * pi * t))'):
            self.assertIn(snippet, py)


if __name__ == '__main__':
    unittest.main()

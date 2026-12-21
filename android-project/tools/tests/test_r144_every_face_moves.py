"""r144 CI: "SUN GIGGLE does not move". Every face must visibly move at the moments the checks sample."""
import sys
import unittest
from pathlib import Path
ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT / 'tools'))
import buddy_expressions as B  # noqa: E402


def flat(prims):
    out = []
    def add(v):
        if isinstance(v, (int, float)):
            out.append(float(v))
        elif isinstance(v, (list, tuple)):
            for q in v:
                add(q)
    for p in prims:
        add(p[1:])
    return out


def still(key, lay, n):
    frames = [B.frame(key, lay, k / n) for k in range(n)]
    first = flat(frames[0])
    for f in frames[1:]:
        now = flat(f)
        if len(now) != len(first) or max(abs(a - b) for a, b in zip(first, now)) >= .3:
            return False
    return True


class EveryFaceMoves(unittest.TestCase):
    def test_every_face_moves_at_the_sampled_moments(self):
        # 9: the app test; 24: the widget frames; 48: the app's steps.
        for n in (9, 24, 48):
            bad = [(k, name) for k in B.ORDER for name, lay in B.LAYOUTS if still(k, lay, n)]
            self.assertEqual([], bad, n)

    def test_the_app_test_samples_nine_moments(self):
        t = (ROOT / 'app/src/test/java/io/atmos/weather/widgets/BuddyExpressionTest.kt').read_text(encoding='utf-8')
        self.assertIn('val frames = (0 until 9).map { render(kind, face, it / 9f) }', t)


if __name__ == '__main__':
    unittest.main()

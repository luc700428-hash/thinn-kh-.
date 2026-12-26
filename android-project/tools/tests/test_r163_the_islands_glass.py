"""26.1.014: 光點臺灣 has the Dock's own glass, keeps the display's rate, and goes the way the finger goes."""
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
JAVA = ROOT / 'app/src/main/java/io/atmos/weather'


def read(p):
    return (JAVA / p).read_text(encoding='utf-8')


class TheIslandsGlass(unittest.TestCase):
    def test_it_is_the_dock_itself(self):
        page = read('isle/IslePage.kt')
        self.assertIn('NextReorderableToolDock(items', page)
        self.assertIn('ThinnBackdropCapture(behind', page)
        self.assertNotIn('private val Dark', page)

    def test_the_drag_is_not_the_wrong_way_round_again(self):
        self.assertIn('spin -= dx * TURNS', read('isle/Island.kt'))
        self.assertIn('spin -= vx * TURNS', read('isle/Island.kt'))

    def test_the_displays_rate_is_asked_for_and_kept(self):
        self.assertIn('HighRefreshWindow.vote(', read('isle/IslePage.kt'))
        self.assertIn('HighRateMotion(true, always = true)', read('isle/IslePage.kt'))
        self.assertIn('reportActualWorkDuration', read('isle/IsleStage.kt'))


if __name__ == '__main__':
    unittest.main()

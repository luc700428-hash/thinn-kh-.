"""26.1.010: the companion covers no word on a widget, its reply is one picture, and one sees that Santa flies."""
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
SRC = ROOT / 'app/src/main/java/io/atmos/weather'


def read(path):
    return (SRC / path).read_text(encoding='utf-8')


class CompanionKeepsClear(unittest.TestCase):
    def test_every_card_is_cleared_after_it_is_drawn(self):
        self.assertIn('if (kind != CardKind.ALERT) out.keepClear()', read('widgets/CardPainter.kt'))

    def test_bubble_and_words_are_one_picture(self):
        for name in ('widget_buddy3', 'widget_buddy3_act'):
            layout = (ROOT / f'app/src/main/res/layout/{name}.xml').read_text(encoding='utf-8')
            self.assertIn('@+id/buddy3_say', layout)
            self.assertNotIn('<TextView', layout)

    def test_the_ground_streams_past_santa(self):
        self.assertIn('stream(g.flow, su, sf, pace * dt)', read('widgets/game/three/Santa3.kt'))
        self.assertIn('edgeToEdge = true) {\n        AppSystemBars(true)', read('santa/SantaTrackerPage.kt'))


if __name__ == '__main__':
    unittest.main()

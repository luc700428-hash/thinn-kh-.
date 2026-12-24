"""26.1.012: the companion can always be the cloud of before, in the game and on the widgets, in colours of one's own."""
import unittest
from pathlib import Path

SRC = Path(__file__).resolve().parents[2] / 'app/src/main/java/io/atmos/weather'


def read(path):
    return (SRC / path).read_text(encoding='utf-8')


class TheCloudIsBack(unittest.TestCase):
    def test_the_shape_counts_everywhere(self):
        worlds = read('widgets/game/Worlds.kt')
        self.assertIn('s.look.form.body(', worlds)
        self.assertIn('l.form.body(', worlds)
        self.assertIn('look.form.drawn(pic.buddyKind)', read('widgets/CardWidgets.kt'))

    def test_one_tap_brings_it_back_and_it_can_be_changed(self):
        studio = read('widgets/game/FaceStudio.kt')
        self.assertIn('Act("變回以前的雲"', studio)
        self.assertIn('Look.tints', studio)

    def test_nobody_is_changed_by_the_update(self):
        self.assertIn('var form = Shape.WEATHER', read('widgets/game/Looks.kt'))


if __name__ == '__main__':
    unittest.main()

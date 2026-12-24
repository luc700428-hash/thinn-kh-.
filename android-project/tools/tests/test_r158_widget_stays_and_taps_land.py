"""26.1.009: a widget is never too heavy for the phone (it vanished whole), and every choice of the face editor takes its tap."""
import re
import unittest
from pathlib import Path

SRC = Path(__file__).resolve().parents[2] / 'app/src/main/java/io/atmos/weather'


def read(path):
    return (SRC / path).read_text(encoding='utf-8')


class WidgetStaysAndTapsLand(unittest.TestCase):
    def test_a_pat_in_place_adds_no_pictures(self):
        instant = read('widgets/WeatherBuddyWidget.kt').split('fun show(context', 1)[1].split('partiallyUpdateAppWidget', 1)[0]
        self.assertNotIn('buddyRemote(', instant)

    def test_a_refused_widget_is_sent_again_lighter(self):
        sync = read('widgets/WidgetSync.kt')
        self.assertIn('for(light in 0..2)', sync)
        self.assertIn('synchronizedLight(light)', sync)

    def test_no_name_in_the_studio_hides_a_piece(self):
        studio = read('widgets/game/FaceStudio.kt').split('internal fun FaceStudio(', 1)[1].split('/** Pieces to choose from', 1)[0]
        self.assertIn('wear { this.side = x }', studio)
        self.assertIn('this.look.ownHair = false', studio)
        pieces = 'bang side rear ears tail hairColor skin outfit cape tall hat glasses dye'.split()
        for name in re.findall(r'\bva[lr] (\w+)\b', studio):
            self.assertNotIn(name, pieces, 'a variable of this name takes the tap meant for the piece')

    def test_the_story_begins_with_movement_and_looks(self):
        cards = re.findall(r'\bCard\("([^"]+)"', read('update/ReleaseStory.kt'))
        self.assertEqual('動效與外觀', cards[0])


if __name__ == '__main__':
    unittest.main()

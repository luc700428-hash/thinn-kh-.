"""26.1.008: nobody loses a game again, pages travel as themselves, memory is given back, the widgets show the game's own companion."""
import json
import re
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
SRC = ROOT / 'app/src/main/java/io/atmos/weather'


def read(path):
    return (SRC / path).read_text(encoding='utf-8')


class BoysGardenAndOneTake(unittest.TestCase):
    def test_the_game_is_never_wiped_again(self):
        """The owner, 2026-12-24: after this update no game data is deleted any more. This number must not be raised."""
        self.assertEqual(['3'], re.findall(r'const val SEASON = (\d+)', read('widgets/game/BuddyGame.kt')))
        self.assertIn('這是最後一次重新開始，往後的更新都會保留你的進度。', read('update/ReleaseStory.kt'))

    def test_a_page_makes_its_whole_way_as_itself(self):
        motion, page = read('ui/FluidMotion.kt'), read('ui/FluidPage.kt')
        for t in (motion, page, read('ui/MainDetailLayer.kt')):
            self.assertNotIn('.paper(', t)
        self.assertIn('fun arc(', motion)
        self.assertNotIn('Outline.Generic', motion)
        self.assertIn('if(shot.photo==null)camera.take(shot)', page)

    def test_shapes_nobody_draws_are_given_back(self):
        t = read('widgets/game/three/Painter.kt')
        self.assertIn('private fun tidy()', t)
        self.assertIn('if (++beat % 60 == 0) tidy()', t)

    def test_a_turned_phone_paints_every_stage_anew(self):
        t = read('widgets/game/three/Stage3.kt')
        self.assertIn('stages.firstOrNull { it.surface != null && it.shown < 2 && it.w > 1 && it.h > 1 }', t)

    def test_the_widgets_show_the_companion_of_the_game(self):
        self.assertIn('BuddyFrames.remote(context, kind, act, motion, side, down, other, reaction != null, place, said?.second) ?: return q3Remote(', read('widgets/CardWidgets.kt'))
        for name in ('widget_buddy3', 'widget_buddy3_act', 'widget_buddy3_frame'):
            self.assertTrue((ROOT / f'app/src/main/res/layout/{name}.xml').is_file())

    def test_every_piece_and_picture_is_there(self):
        pic = ROOT / 'app/src/main/assets/buddy3d/pic'
        for name in [f'part_bang_{i}' for i in range(10, 14)] + ['part_side_6', 'part_side_7'] + [f'part_rear_{i}' for i in range(16, 22)] + ['who_girl', 'who_boy']:
            self.assertTrue((pic / f'{name}.webp').is_file(), name)
        for name in re.findall(r'\), "([a-z]+)"\)', read('update/ReleaseStory.kt')):
            self.assertTrue((ROOT / f'app/src/main/assets/story/{name}.webp').is_file(), name)

    def test_the_globe_says_taiwan(self):
        self.assertNotIn('"你家"', read('santa/SantaTrackerPage.kt'))


if __name__ == '__main__':
    unittest.main()

"""26.1.007: a fresh and fair start, a road instead of a ring, and pages that close in their own picture."""
import re
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
SRC = ROOT / 'app/src/main/java/io/atmos/weather'


def read(name):
    return (SRC / name).read_text(encoding='utf-8')


class FreshStart(unittest.TestCase):
    def test_everybody_begins_anew_once_and_the_old_game_is_kept_aside(self):
        t = read('widgets/game/BuddyGame.kt')
        self.assertIn('const val SEASON = 3', t)
        self.assertIn('if (s.season < SEASON)', t)
        self.assertIn('"save_before_3"', t)

    def test_the_traveller_is_made_and_named_before_the_game_opens(self):
        t = read('widgets/game/HomePage.kt')
        self.assertIn('if (!house.save.born)', t)
        self.assertIn('BirthPage', t)

    def test_nothing_that_only_takes_a_tap_pays_for_ever(self):
        t = read('widgets/game/BuddyGame.kt')
        for name in ('hug', 'ball', 'sleep', 'bath'):
            self.assertRegex(t, r'fun %s\(s: BuddySave\): Reward \{[^\n]*first\(s, "%s"' % (name, name))
        self.assertNotRegex(re.search(r'fun pet\(s: BuddySave\)[^\n]*', t).group(0), r'coins')
        self.assertIn('Care.WAKE -> s\n', read('widgets/BuddyMood.kt'))

    def test_every_star_says_what_it_is_for(self):
        self.assertEqual(3, len(re.findall(r'"[^"]+"', re.search(r'val GOALS = listOf\(([^\n]*)\)', read('widgets/game/Journey.kt')).group(1))))
        self.assertIn('Journey.GOALS[i]', read('widgets/game/AdventurePage.kt'))

    def test_a_page_comes_home_as_a_photo_and_scrolling_never_waits_for_it(self):
        t = read('ui/FluidPage.kt')
        self.assertIn('PixelCopy.request', t)
        self.assertIn('withTimeoutOrNull(PageCamera.STILL)', t)
        self.assertIn('if(moved==true)return@awaitEachGesture', t)

    def test_the_scene_starts_as_finely_as_this_phone_managed_before(self):
        t = read('widgets/game/three/Stage3.kt')
        self.assertIn('if (fine == 0f) recall()', t)
        self.assertNotIn('if (fine == 0f) fine = 1f', t)


    def test_a_form_sheet_opens_in_one_movement(self):
        t = read('ui/IOSFormSheet.kt')
        self.assertIn('.fluidFrame().graphicsLayer{translationY=y}', t)
        self.assertNotIn('LaunchedEffect(Unit){shown=true}', t)
        self.assertIn('graphicsLayer{val d=i+offset;', read('ui/IOSDrumPicker.kt'))

    def test_quiet_hours_can_be_turned_off_where_they_are_set(self):
        self.assertIn('QuietOffButton(off)', read('alerts/LiveNoticeSettings.kt'))
        for name in ('comfort/ComfortServices.kt', 'life/LifeServices.kt'):
            self.assertIn('ComfortStore.quietNow(ctx,', read(name))
        self.assertIn('ComfortStore.claimRainNow(ctx)', read('comfort/ComfortServices.kt'))

    def test_the_santa_flight_is_painted_by_the_chip(self):
        t = read('santa/SantaTrackerPage.kt')
        self.assertIn('SkyCard(fix, home, homeName, zone)', t)
        for f in ('maps/santa_world.bin', 'buddy3d/santa.t3d'):
            self.assertIn(f, t)
            self.assertTrue((ROOT / 'app/src/main/assets' / f).is_file())


if __name__ == '__main__':
    unittest.main()

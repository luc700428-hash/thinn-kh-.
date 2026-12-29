"""r172: the dock and the home page as the user had them, and the pages of the strip readable on a real phone."""
import re
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
JAVA = ROOT / 'app/src/main/java/io/atmos/weather'


def read(p):
    return (JAVA / p).read_text(encoding='utf-8')


class TheDockIsTheUsersOwn(unittest.TestCase):
    """然後我原本Dock 欄位的選項全部都被改掉了？"""

    def test_its_four_words(self):
        s = read('ui/GlassNavigation.kt')
        self.assertEqual(['天氣', '地震', '工具', '設定'], re.findall(r'NavTab\("([^"]+)"', s))
        self.assertEqual(['天氣', '地震', '工具', '設定'], re.findall(r'NextToolAction\("\w+","([^"]+)"', s)[:4])

    def test_each_opens_its_own_page(self):
        s = read('presentation/home/WeatherHomeScreen.kt')
        self.assertIn('pageCount = { 4 }', s)
        self.assertIn('1 -> io.atmos.weather.earthquake.SeismicRegion.resolve(', s)
        self.assertIn('2 -> AppGlassToolsPage(', s)
        self.assertIn('3 -> AppGlassSettingsPage(', s)
        self.assertIn('val target=index.coerceIn(0,3)', s)


class TheHomePageIsTheUsersOwn(unittest.TestCase):
    def test_no_card_is_switched_off_for_him(self):
        s = read('presentation/home/HomeCardLayout.kt')
        self.assertIn('val defaultHidden: Set<String> = setOf("key")', s)
        self.assertIn('home_cards_back_r172', s)

    def test_nobody_says_let_us_go_out_on_it(self):
        self.assertNotIn('HomeBuddy', read('presentation/home/WeatherHomeScreen.kt') + read('melt/MeltHome.kt'))


class TheStripOnARealPhone(unittest.TestCase):
    def test_the_points_cover_the_page_instead_of_adding_to_it(self):
        """而且整個是空白的是怎樣: what is seen through has to say how much of it is covered, or a light page turns it white."""
        gl = read('widgets/game/three/AndroidGl.kt')
        self.assertIn('4 -> GLES30.glBlendFunc(GLES30.GL_ONE, GLES30.GL_ONE_MINUS_SRC_ALPHA)', gl)
        for p in JAVA.rglob('*.kt'):
            s = p.read_text(encoding='utf-8')
            if 'gl.clear(0f, 0f, 0f, 0f); gl.faces(0)' in s:
                self.assertIn('gl.blend(4)', s, p.name)

    def test_the_camera_hole_is_kept_clear_of_once(self):
        s = read('melt/MeltStrip.kt')
        self.assertNotIn('.displayCutoutPadding()', s)
        self.assertIn('WindowInsets.statusBars.union(WindowInsets.displayCutout)', s)

    def test_the_time_is_now_unless_one_was_chosen(self):
        for p in ('MeltDay', 'MeltRain', 'MeltIsle', 'MeltSky'):
            self.assertIn('was.kept()', read(f'melt/{p}.kt'), p)


if __name__ == '__main__':
    unittest.main()

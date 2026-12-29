"""r169: the melted pages say one thing about one rain, and the tests that open the home page have an end."""
import pathlib
import re
import unittest

ROOT = next(p for p in pathlib.Path(__file__).resolve().parents if (p / "app/src/main/java/io/atmos/weather").is_dir())
MAIN = ROOT / "app/src/main/java/io/atmos/weather"
TEST = ROOT / "app/src/test/java/io/atmos/weather"


class MeltedPagesDetails(unittest.TestCase):
    def test_a_rain_has_one_name_everywhere(self):
        """小雨 below 4 mm/h, 大雨 from 15 mm/h: the strength of echo in the heading stands for the same steps."""
        import math
        text = (MAIN / "melt/MeltRain.kt").read_text("utf-8")
        light, middle = (float(x) for x in re.search(r'dbz < ([\d.]+)f -> "小雨"; dbz < ([\d.]+)f -> "中雨"', text).groups())
        self.assertAlmostEqual(light, 23 + 16 * math.log10(4), delta=.1)
        self.assertAlmostEqual(middle, 23 + 16 * math.log10(15), delta=.1)

    def test_the_still_pictures_ask_which_way_round_colours_lie(self):
        self.assertIn("blueFirst", (MAIN / "melt/MeltFlat.kt").read_text("utf-8"))

    def test_what_opens_the_whole_home_page_paints_at_a_steady_beat(self):
        """The strip's canvas asks for every frame of the display; without the beat the test clock never comes to rest."""
        for name in ("ui/WeatherInformationRenderingTest.kt", "ui/LiquidGlassMorphRenderingTest.kt"):
            self.assertIn("steadyFrames()", (TEST / name).read_text("utf-8"), name)


if __name__ == "__main__":
    unittest.main()

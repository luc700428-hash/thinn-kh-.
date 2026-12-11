import re, unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
W = ROOT / 'app/src/main/java/io/atmos/weather/widgets'

# Glance composes widgets on the app's main thread. Field stall logs (26.0.410) showed the
# warnings widget drawing its county map there for 1.4–1.8 s, freezing the open app each time.
SLOW = ('PictureWidgets.alert(', 'HourlyPicture.render(', 'PictureWidgets.city(', 'cityPicture(')


def blocks(text, opener):
    """Bodies of every `opener { ... }` block (brace-matched)."""
    out, i = [], 0
    while (i := text.find(opener, i)) != -1:
        j = text.index('{', i); depth = 0
        for k in range(j, len(text)):
            depth += {'{': 1, '}': -1}.get(text[k], 0)
            if depth == 0:
                out.append(text[j:k]); break
        i = k
    return out


class WidgetPicturesOffMainTests(unittest.TestCase):
    def test_picture_widgets_never_draw_inside_the_composition(self):
        for name in ('PictureWidgets.kt', 'HourlyPictureWidget.kt'):
            text = (W / name).read_text()
            bodies = blocks(text, 'provideContent {') + blocks(text, '@Composable private fun CityContent(')
            self.assertTrue(bodies, name)
            for body in bodies:
                # Only the Job lambdas (defined outside the composition) may draw.
                for slow in SLOW:
                    self.assertNotIn(slow, body, f'{name}: {slow} runs on the main thread')
                self.assertTrue('rememberWidgetPicture(' in body or 'CityContent(' in body, name)

    def test_pictures_are_prepared_and_redrawn_in_the_background(self):
        helper = (W / 'WidgetPictures.kt').read_text()
        self.assertIn('withContext(Dispatchers.Default)', helper)
        self.assertEqual(2, helper.count('withContext(Dispatchers.Default)'))
        for name in ('PictureWidgets.kt', 'HourlyPictureWidget.kt'):
            text = (W / name).read_text()
            self.assertGreaterEqual(text.count('WidgetPictures.prepare(context, id)'), 1, name)
        self.assertEqual(2, (W / 'PictureWidgets.kt').read_text().count('WidgetPictures.prepare(context, id)'))

    def test_widget_map_skips_sub_pixel_detail(self):
        text = (W / 'PictureWidgets.kt').read_text()
        self.assertRegex(text, r'val onePixel = \(\.8 / view\.scale\)')
        self.assertIn('>= onePixel', text)


if __name__ == '__main__':
    unittest.main()

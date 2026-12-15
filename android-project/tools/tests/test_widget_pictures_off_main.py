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
        # r89: every widget is a card (CardWidgets.kt); its picture is drawn only by the Job.
        text = (W / 'CardWidgets.kt').read_text()
        bodies = blocks(text, 'provideContent {') + blocks(text, '@Composable internal fun CardWidgetContent(')
        self.assertTrue(bodies)
        for body in bodies:
            for slow in SLOW + ('cardPicture(', 'CardPainter.paint('):
                self.assertNotIn(slow, body, f'{slow} runs on the main thread')
        content = blocks(text, '@Composable internal fun CardWidgetContent(')[0]
        self.assertIn('rememberWidgetPicture(', content)
        # The old widgets' classes are now cards and no longer draw in a composition of their own.
        for name in ('PictureWidgets.kt', 'HourlyPictureWidget.kt'):
            self.assertFalse(blocks((W / name).read_text(), 'provideContent {'), name)

    def test_pictures_are_prepared_and_redrawn_in_the_background(self):
        helper = (W / 'WidgetPictures.kt').read_text()
        self.assertIn('withContext(Dispatchers.Default)', helper)
        self.assertEqual(2, helper.count('withContext(Dispatchers.Default)'))
        self.assertEqual(1, (W / 'CardWidgets.kt').read_text().count('WidgetPictures.prepare(context, id)'))

    def test_widget_map_skips_sub_pixel_detail(self):
        text = (W / 'PictureWidgets.kt').read_text()
        self.assertRegex(text, r'val onePixel = \(\.8 / view\.scale\)')
        self.assertIn('>= onePixel', text)


if __name__ == '__main__':
    unittest.main()

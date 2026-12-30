"""2026-12-30: a drill without seconds, a position thrown away after a quarter of an hour, a buddy without words."""
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2] / 'app/src/main/java/io/atmos/weather'


def read(name):
    return (ROOT / name).read_text(encoding='utf-8')


class SecondsAndWords(unittest.TestCase):
    def test_every_surface_of_a_warning_works_the_arrival_out(self):
        for name in ('SeismicAlertNotifier.kt', 'SeismicPopup.kt', 'SeismicSpeech.kt', 'SeismicWarningOverlay.kt', 'SeismicAlertDelivery.kt'):
            self.assertIn('SeismicLocalPrediction.resolve(', read('earthquake/' + name), name)
        self.assertNotIn('arrivalAtMsByCounty.entries', read('earthquake/SeismicAlertNotifier.kt') + read('earthquake/SeismicPopup.kt'))

    def test_an_old_position_counts_down_but_never_keeps_a_warning_quiet(self):
        self.assertIn('SeismicUserLocation.fresh(ctx)', read('earthquake/SeismicAlertThreshold.kt'))
        self.assertIn('0..SeismicUserLocation.KEPT_MS', read('earthquake/SeismicLocalPrediction.kt'))
        self.assertIn('SeismicUserLocation.age(place)', read('earthquake/SeismicWarningOverlay.kt'))

    def test_a_pat_draws_the_tapped_widget_whole(self):
        buddy = read('widgets/WeatherBuddyWidget.kt')
        self.assertLess(buddy.index('WidgetSync.draw(app,tapped)'), buddy.index('BuddyPatInstant.show(app,intent'))
        self.assertEqual(2, buddy.count('WidgetSync.answer(app)'))
        self.assertIn('bubbleOf(words, s,', read('widgets/CardWidgets.kt'))


if __name__ == '__main__':
    unittest.main()

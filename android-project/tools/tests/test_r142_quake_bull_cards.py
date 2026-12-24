"""r142: the quake bull (地牛) is back on the widgets, and a new earthquake report reaches them without report notifications."""
import unittest
from pathlib import Path
SRC = Path(__file__).resolve().parents[2] / 'app/src/main/java/io/atmos/weather'


class QuakeBullOnCards(unittest.TestCase):
    def test_cards_show_the_bull_during_a_quake_event(self):
        cards = (SRC / 'widgets/CardWidgets.kt').read_text(encoding='utf-8')
        block = cards.split('pic.buddy?.let { spot ->', 1)[1].split('setContentDescription(R.id.card_buddy, tr("天氣夥伴，輕點摸摸頭"))', 1)[0]
        self.assertIn('if (quakeBull(d)) {', block)
        self.assertIn('addView(R.id.card_buddy, bullRemote(context, d, motion))', block)
        self.assertLess(block.index('quakeBull(d)'), block.index('buddyRemote('))
        self.assertIn('it.kind == WidgetEvent.Kind.EEW || it.kind == WidgetEvent.Kind.QUAKE', cards)
        # Every widget on a home screen is a card.
        for name, cls in (('WeatherBuddyWidget.kt', 'class WeatherBuddyWidget:CardWidget'), ('PictureWidgets.kt', 'class ThinnCityWidget : CardWidget'),
                          ('HourlyPictureWidget.kt', 'class ThinnHourlyWidget : CardWidget')):
            self.assertIn(cls, (SRC / 'widgets' / name).read_text(encoding='utf-8'))

    def test_a_new_report_reaches_the_widgets_without_notifications(self):
        w = (SRC / 'earthquake/EarthquakeReportWorker.kt').read_text(encoding='utf-8')
        body = w.split('override suspend fun doWork', 1)[1]
        self.assertNotIn('if (!prefs.getBoolean("earthquake_report_notify",false)', body)
        quake = body.index('io.atmos.weather.widgets.WidgetEvent.quake(')
        self.assertLess(quake, body.index('if (!notify || !PermissionGuide.canNotify(ctx)) return Result.success()'))
        self.assertLess(quake, body.index('if (latest.magnitude < minMagnitude) return Result.success()'))
        self.assertIn('official || magnitude >= 4.0', w)
        # The first run still never replays an old report.
        self.assertLess(body.index('if (saved == null) {'), quake)


if __name__ == '__main__':
    unittest.main()

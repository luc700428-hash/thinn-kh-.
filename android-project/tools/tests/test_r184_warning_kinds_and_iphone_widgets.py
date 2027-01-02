"""2027-01-02: each kind of warning can be quiet; the iPhone's widgets know every way a card is laid out."""
import re
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
J = ROOT / 'app/src/main/java/io/atmos/weather'
SHIM = ROOT.parent / 'ios-app/kotlin/app/shim/android/g'


class WarningKinds(unittest.TestCase):
    def test_every_way_a_warning_reaches_someone_asks(self):
        worker = (J / 'alerts/CwaAlertWorker.kt').read_text(encoding='utf-8')
        self.assertIn('alerts.filter { WarningChoice.tells(context, it.title) }', worker)
        self.assertIn('WarningChoice.tells(ctx, it.first)', (J / 'notifications/LiveStatus.kt').read_text(encoding='utf-8'))
        self.assertIn('WarningChoice.shown(ctx, LiveNotices.all(', (J / 'alerts/LiveNoticesPage.kt').read_text(encoding='utf-8'))
        self.assertEqual(3, (J / 'widgets/WidgetEvent.kt').read_text(encoding='utf-8').count('wanted(ctx'))

    def test_typhoon_earthquake_and_tsunami_cannot_be_silenced(self):
        code = (J / 'alerts/WarningChoice.kt').read_text(encoding='utf-8')
        self.assertIn('private val always = listOf("颱風", "海嘯", "地震")', code)
        # The typhoon is told before the kinds are even asked.
        worker = (J / 'alerts/CwaAlertWorker.kt').read_text(encoding='utf-8')
        self.assertLess(worker.index('TyphoonWarningStore.markNotified'), worker.index('WarningChoice.tells'))


class IphoneWidgets(unittest.TestCase):
    """r182 laid the cards out in shares; the iPhone's reader of the same files did not know how, and on every redraw
    companion, clock and date were gone: a tap on the companion made it vanish."""

    def test_the_reader_knows_what_the_cards_use(self):
        if not SHIM.is_dir():
            self.skipTest('no iPhone sources here')
        card = (ROOT / 'app/src/main/res/layout/widget_card.xml').read_text(encoding='utf-8')
        reader = (SHIM / 'Widgets.kt').read_text(encoding='utf-8')
        for name in ('weightSum', 'autoSizeTextType', 'adjustViewBounds', 'layout_alignLeft'):
            self.assertIn('android:' + name, card)
            self.assertIn(f'a("{name}")', reader)
        for view in set(re.findall(r'<([A-Z]\w+)', card)):
            self.assertIn(f'"{view}"', reader)
        for step in re.findall(r'setFloat\([\w.]+, "(\w+)"', (J / 'widgets/CardShare.kt').read_text(encoding='utf-8')):
            self.assertIn(f'"{step}" ->', reader)


if __name__ == '__main__':
    unittest.main()

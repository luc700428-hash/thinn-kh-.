"""2026-12-30, Pixel 8 Pro: the picture for the phone lying down was pressed into the upright widget."""
import re
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
W = ROOT / 'app/src/main/java/io/atmos/weather/widgets'


class WidgetsKeepTheirShape(unittest.TestCase):
    def test_every_way_to_the_launcher_offers_the_steps(self):
        sync = (W / 'WidgetSync.kt').read_text(encoding='utf-8')
        self.assertIn('val options=WidgetRoom.options(context,appId)', sync)
        self.assertIn('widget.compose(context,id,options=options,state=state)', sync)
        life = (W / 'WidgetLifecycle.kt').read_text(encoding='utf-8')
        # Glance's own session knows only the announced sizes: it is given no widget to draw.
        self.assertIn('super.onUpdate(context,manager,IntArray(0))', life)
        self.assertNotIn('super.onAppWidgetOptionsChanged', life)
        self.assertEqual(2, life.count('WidgetSync.place('))
        for name in re.findall(r'\.widgets\.(\w+WidgetReceiver)"', (ROOT / 'app/src/main/AndroidManifest.xml').read_text(encoding='utf-8')):
            self.assertIn(f'{name}::class.java to ::', sync)

    def test_only_the_background_is_stretched(self):
        card = (ROOT / 'app/src/main/res/layout/widget_card.xml').read_text(encoding='utf-8')
        stage = card.index('@+id/card_stage')
        self.assertLess(card.index('@+id/card_back'), stage)
        for view in ('card_bg', 'card_time', 'card_date', 'card_countdown', 'card_badge', 'card_buddy'):
            self.assertGreater(card.index(f'@+id/{view}"'), stage, view)
        code = (W / 'CardWidgets.kt').read_text(encoding='utf-8')
        # 2027-01-01: what stands on the card is a share of it, never a length (a tablet's launcher shows it larger than it says).
        self.assertNotIn('setViewLayoutWidth', code)
        self.assertNotIn('setViewLayoutMargin(id', code)
        self.assertIn('CardShare.boundless(pic.bitmap, context)', code)
        self.assertIn('android:adjustViewBounds="true"', card)
        for slot in ('TIME', 'DATE', 'COUNTDOWN', 'BADGE', 'BUDDY'):
            self.assertIn(f'at(CardShare.{slot}, ', code)


if __name__ == '__main__':
    unittest.main()

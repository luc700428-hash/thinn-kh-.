"""r175: 「有嚴重的Bug為什麼會有重疊的部分？」 A z-index on the header of the earthquakes lifted it over the pages that open above it."""
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
PAGE = (ROOT / 'app/src/main/java/io/atmos/weather/earthquake/SeismicLiveMapPage.kt').read_text(encoding='utf-8')


class Order(unittest.TestCase):
    def test_what_lies_over_what_is_the_order_it_is_written_in(self):
        self.assertNotIn('zIndex', PAGE)
        at = [PAGE.index(x) for x in ('isle.IsleLive(null, deepFrom', '// ---------- Header ----------', 'MonitorSheet(sheetModifier', 'SeismicWarningOverlay(event', 'SeismicReportDetailPage(r, devicePlace')]
        self.assertEqual(sorted(at), at)

    def test_the_ground_has_no_map_under_it(self):
        self.assertIn('if (!ground) MonitorSheet(', PAGE)
        self.assertIn('if (!ground) MapRoundButton(', PAGE)


if __name__ == '__main__':
    unittest.main()

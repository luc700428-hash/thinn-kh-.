"""r174: 「這個測站的部分應該要顯示 哪一個測站檢測到多少震度的晃動 字要注意」"""
import re
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
JAVA = ROOT / 'app/src/main/java/io/atmos/weather'


class WhichStation(unittest.TestCase):
    def test_the_reminder_names_the_place_and_the_intensity(self):
        s = (JAVA / 'earthquake/ExpTechSeismicService.kt').read_text(encoding='utf-8')
        self.assertIn('StationNotice.of(trigger,StationAreas.name(', s)
        self.assertNotIn('第三方測站檢知', s)
        self.assertNotIn('trigger.threshold.label', s)

    def test_every_township_has_its_number_once(self):
        rows = [l.split('\t') for l in (ROOT / 'app/src/main/assets/locations/station_areas.tsv').read_text(encoding='utf-8').splitlines()]
        self.assertEqual(368, len(rows))
        self.assertEqual(368, len({r[0] for r in rows}))
        self.assertTrue(all(len(r) == 5 and re.fullmatch(r'\d{3}', r[0]) and all(r) for r in rows))
        self.assertIn(['710', '臺南市', '永康區', 'Yongkang', '台南市永康区'], rows)


if __name__ == '__main__':
    unittest.main()

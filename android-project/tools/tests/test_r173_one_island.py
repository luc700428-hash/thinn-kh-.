"""r173: 「光點台灣 怎麼會有兩種形式呢」 There is one island. It is the radar, and what lies under it is on the page of earthquakes."""
import re
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
JAVA = ROOT / 'app/src/main/java/io/atmos/weather'
ALL = {str(p.relative_to(JAVA)): p.read_text(encoding='utf-8') for p in JAVA.rglob('*.kt')}
ISLE = ALL['isle/IslePage.kt']


class OneIsland(unittest.TestCase):
    def test_the_page_of_its_own_and_the_strip_are_gone(self):
        self.assertEqual([], [p for p in ALL if re.search(r'melt/Melt(Strip|Host|Isle|Sky|Safe|Day|Stage|Shader|Control)\.kt', p)])
        for path, s in ALL.items():
            self.assertNotRegex(s, r'"光點臺灣"|"melt:', path)

    def test_the_radar_keeps_the_street_map_and_the_satellite(self):
        s = ALL['ui/RadarHistoryDialog.kt']
        for word in ('NativeRadarViewer(', 'SatelliteViewer(', '立體臺灣', '街道雷達', '衛星雲圖'):
            self.assertIn(word, s)
        radar = ALL['radar/NativeRadarViewer.kt']
        for word in ('回波透明度', '全球雷達'):
            self.assertIn(word, radar)
        sat = ''.join(s for p, s in ALL.items() if p.startswith('satellite/'))
        for word in ('等壓線', '等溫線', '風標', '海岸線', '經緯網', '可見光', '氣團'):
            self.assertIn(word, sat)

    def test_the_rain_of_two_days_moved_to_the_radar_card(self):
        self.assertIn('PastRain(lat,lon', ALL['ui/RadarThreeHourCard.kt'])

    def test_the_ground_is_a_part_of_the_page_of_earthquakes(self):
        s = ALL['earthquake/SeismicLiveMapPage.kt']
        self.assertIn('地底', s)
        self.assertIn('IsleJump.wanted', s)


class UsefulWords(unittest.TestCase):
    """「腳底下也一直在動那個可以移除，顯示對於使用者有用的資訊比較重要」"""

    def test_no_mottoes(self):
        for words in ('也一直在動', '兩個季節', '看得見', '一眼就懂'):
            self.assertNotIn(words, ISLE)

    def test_what_is_said_instead(self):
        for words in ('離你最近的斷層', '離你 50 公里內', '你這裡現在 {t}°', '最可能下雪', '你這裡吹{dir}風'):
            self.assertIn(words, ISLE)

    def test_the_drawing_is_explained(self):
        for words in ('板塊移動的方向', '過去一年的地震', '地函'):
            self.assertIn(words, ISLE)


if __name__ == '__main__':
    unittest.main()

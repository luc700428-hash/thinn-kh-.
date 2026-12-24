import unittest
from pathlib import Path
SRC=Path(__file__).resolve().parents[2]/'app/src/main/java/io/atmos/weather/widgets/CardPainter.kt'

class HourlyWidgetBiggerIconsAndBuddy(unittest.TestCase):
 def setUp(self):
  self.s=SRC.read_text()
  self.h=self.s.split('fun hourly() {',1)[1].split('// ── 空氣品質',1)[0]
 def test_icons_are_larger_but_kept_in_their_room(self):
  h=self.h
  self.assertIn('min(s(if (large) 44f else 34f), min(col * .8f, curveFloor - s(10f) - rowTop - s(16f) - s(20f)))',h)
  self.assertIn('.coerceAtLeast(min(s(if (large) 34f else 24f), col * .8f))',h)
  self.assertIn('val curveTop = rowTop + s(16f) + icon + s(20f)',h)
  self.assertNotIn('val icon = s(if (large) 34f else 24f)',h)
  self.assertIn('hours(s(8f), w - s(8f), h - s(76f), s(68f), 3, iconShare = .58f)',h)
  self.assertIn('val icon = min(rowH * iconShare.coerceAtMost(.58f), col * .8f)',self.s)
 def test_buddy_is_larger_in_the_corner_and_clear_of_words(self):
  h=self.h
  self.assertNotIn('character(w -',h)
  self.assertIn('cornerCharacter(s(6f), s(82f), wordsRight + s(6f), floor = lowest - s(1f))',h)
  self.assertIn('cornerCharacter(s(6f), s(62f), wordsRight + s(6f))',h)
  self.assertEqual(h.count('wordsRight = max(wordsRight'),4)
  self.assertIn('width = w - pad - tw - s(8f) - s(60f)',h)
if __name__=='__main__':unittest.main()

import unittest
from pathlib import Path
SRC=Path(__file__).resolve().parents[2]/'app/src/main/java/io/atmos/weather/widgets/CardPainter.kt'

class CityWidgetBuddyInCorner(unittest.TestCase):
 def setUp(self):
  s=SRC.read_text()
  self.s=s
  self.city=s.split('fun city() {',1)[1].split('// ── 天氣警報',1)[0]
 def test_character_no_longer_stands_in_the_skyline(self):
  self.assertNotIn('scene.width() * .45f',self.city)
  self.assertNotIn('character(',self.city.replace('cornerCharacter(',''))
 def test_character_is_top_right_and_larger(self):
  self.assertIn('cornerCharacter(s(8f), s(88f), wordsRight + s(8f))',self.city)
  self.assertIn('val buddyTop = s(38f); val side = s(58f)',self.city)
  corner=self.s.split('fun cornerCharacter(',1)[1].split('\n        }\n',1)[0]
  self.assertIn('val right = w - s(10f)',corner)
  self.assertIn('buddy = CardSpot(right - sized, top, sized, sized)',corner)
 def test_character_never_reaches_the_words(self):
  corner=self.s.split('fun cornerCharacter(',1)[1].split('\n        }\n',1)[0]
  self.assertIn('min(side * o.buddyScale, min(right - minLeft, floor - top))',corner)
  self.assertIn('if (sized < 22f) return',corner)
  hero=self.s.split('fun hero(',1)[1].split('fun hours(',1)[0]
  self.assertEqual(hero.count('wordsRight = max(wordsRight'),2)
  place=self.s.split('fun place(',1)[1].split('fun fitPlace(',1)[0]
  self.assertEqual(place.count('wordsRight = max(wordsRight'),2)
 def test_on_a_wide_card_it_stands_on_the_ground_beside_the_landmarks(self):
  # 2027-01-02, a tablet: it hung in the air before the tower, and the ground ended above the card's edge.
  self.assertIn('val edge = if (side > 0f) w - s(10f) - side else w - s(8f)',self.city)
  self.assertIn('buddy = CardSpot(w - s(10f) - side, floor + s(3f) - side, side, side)',self.city)
  scene=(SRC.parents[1]/'visual/LandmarkScene.kt').read_text()
  self.assertIn('val foot = if (stand != null) size.height else ground',scene)
 def test_condition_line_is_not_cut_short(self):
  self.assertIn("val infoSize = if (ink.measure(info, s(13f), 1) <= w * .4f) s(13f) else s(11.5f)",self.city)
  self.assertIn("else w - s(18f) - pad)",self.city)
if __name__=='__main__':unittest.main()

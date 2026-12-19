import unittest
from pathlib import Path
SRC=Path(__file__).resolve().parents[2]/'app/src/main/java/io/atmos/weather'

class RainNoticeCompiles(unittest.TestCase):
 def test_forecast_slots_may_be_missing_when_the_rain_notice_is_built(self):
  # CI (r121): "Argument type mismatch: actual type is 'List<RainSoon.Slot>?'" at ComfortServices.kt:235
  c=(SRC/'comfort/ComfortServices.kt').read_text()
  self.assertIn('val outlook = slots?.let { RainSoon.outlook(it, now) }',c)
  self.assertNotIn('val outlook = slots.let {',c)
if __name__=='__main__':unittest.main()

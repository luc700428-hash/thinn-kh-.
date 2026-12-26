import unittest, zlib
from pathlib import Path
APP=Path(__file__).resolve().parents[2]/'app/src'
SRC=APP/'main/java/io/atmos/weather'

class EveryTimeOnTheNoticePageUsesTheWheel(unittest.TestCase):
 def test_lengths_of_time_are_one_to_sixty_minutes_on_one_wheel(self):
  s=(SRC/'alerts/LiveNoticeSettings.kt').read_text()
  self.assertIn('val minutes = (1..60).toList()',s)
  self.assertIn('val gaps = (1..60).toList() + (2..12).map { it * 60 }',s)
  for tag in ['live-setting-lead','live-setting-gap','live-setting-stop-minutes','live-setting-quiet-from','live-setting-quiet-to']:
   self.assertIn('"%s"'%tag,s)
  self.assertIn('io.atmos.weather.ui.IOSDrumColumn(index, values.size',s)
  # no chip rows left for times
  self.assertNotIn('ChoiceRow("提前多久"',s); self.assertNotIn('ChoiceRow("開始"',s); self.assertNotIn('ChoiceRow("兩次通知至少相隔"',s)
 def test_clock_times_use_the_alarms_hour_minute_wheel(self):
  s=(SRC/'alerts/LiveNoticeSettings.kt').read_text()
  self.assertIn('io.atmos.weather.ui.IOSClockDrums(hour, minute,',s)
  a=(SRC/'alarm/R10AlarmDesign.kt').read_text()
  self.assertIn('io.atmos.weather.ui.IOSClockDrums(',a)
 def test_settings_are_stored_to_the_minute(self):
  c=(SRC/'comfort/ComfortServices.kt').read_text()
  for k in ['"quiet_from_m"','"quiet_to_m"','"rain_gap_min"','"rain_stop_min"']: self.assertIn(k,c)
  self.assertIn('it.getInt("rain_gap_min", it.getInt("rain_gap_h", 1) * 60)',c)
  self.assertIn('RainSoon.stopping(it, now, prefs.stopMinutes)',c)
  self.assertIn('now - last < gap * 60_000L',c)
 def test_new_words_are_translated(self):
  for s in ['雨停前多久提醒','勿擾開始','勿擾結束','正在下雨、{0} 分鐘內會停時提醒。']:
   k='%08x'%zlib.crc32(s.encode())
   self.assertIn('\n'+k+'\t',(APP/'main/assets/i18n/en.tsv').read_text(),s)
if __name__=='__main__':unittest.main()

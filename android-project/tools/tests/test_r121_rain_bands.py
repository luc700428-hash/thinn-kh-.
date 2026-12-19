import unittest, zlib
from pathlib import Path
APP=Path(__file__).resolve().parents[2]/'app/src'
SRC=APP/'main/java/io/atmos/weather'
I18N=APP/'main/assets/i18n'

class RainBandsAreToldAheadAndNumbered(unittest.TestCase):
 def test_bands_are_followed_between_two_gauge_readings(self):
  g=(SRC/'comfort/RainGauges.kt').read_text()
  for s in ['fun motion(before: Field','fun approach(now: List<Gauge>','WAVE_GAP_MIN = 15','rain_gauge_fields.json','fun recentlyWetNear(']:
   self.assertIn(s,g)
  # only rain at this place counts as "here"; bands overhead are not "coming"
  self.assertIn('.filter { observed?.raining != true || it.minutes >= WAVE_GAP_MIN }',g)
 def test_each_band_is_told_at_the_persons_lead_time(self):
  c=(SRC/'comfort/ComfortServices.kt').read_text()
  self.assertIn('waves.firstOrNull { it.minutes <= prefs.leadMinutes && it.mmPerHour >= prefs.minMmPerHour }',c)
  self.assertIn('ComfortStore.claimRainWave(ctx,',c)
  self.assertIn('fun claimRainWave(',c)
  self.assertIn('val measured = reading.observed?.raining == true',c)
 def test_cards_and_sentences_number_the_bands(self):
  s=(SRC/'comfort/RainSoon.kt').read_text()
  self.assertIn('fun waveName(n: Int)',s)
  self.assertIn('fun bandText(wave: String?)',s)
  n=(SRC/'alerts/LiveNotices.kt').read_text()
  self.assertIn('fun waves(outlook: RainSoon.Outlook?',n)
  p=(SRC/'alerts/LiveNoticesPage.kt').read_text()
  self.assertIn('LiveNotices.all(rain.first, rain.second +',p)
  t=(APP/'test/java/io/atmos/weather/comfort/RainNowTest.kt').read_text()
  self.assertIn('twoBandsMovingEastAreTheFirstAndSecondWave',t)
 def test_new_sentences_are_translated(self):
  srcs=['第一波','第二波','第三波','第四波','第五波','雨帶正朝你這裡移動','附近雨量站測到雨帶正朝你這裡移動',
        '雨帶正朝你這裡移動，約 {0} 分鐘後開始下{1}','第一波雨帶約 {0} 分鐘後到，下{1}','第二波雨帶約 {0} 分鐘後到','{0} 雨帶會移到你這裡，可能開始下{1}']
  for s in srcs:
   k='%08x'%zlib.crc32(s.encode())
   for lang in ['en','ja','ko','zh-CN','de','fr','es','pt','id','ms','th','vi']:
    self.assertIn('\n'+k+'\t',(I18N/(lang+'.tsv')).read_text(),(lang,s))
if __name__=='__main__':unittest.main()

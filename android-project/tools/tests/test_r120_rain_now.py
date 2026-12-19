import unittest, zlib
from pathlib import Path
APP=Path(__file__).resolve().parents[2]/'app/src'
SRC=APP/'main/java/io/atmos/weather'
I18N=APP/'main/assets/i18n'

class RainNowIsOneAnswerEverywhere(unittest.TestCase):
 def test_open_meteo_amounts_belong_to_the_quarter_hour_before_their_stamp(self):
  s=(SRC/'comfort/RainSoon.kt').read_text()
  self.assertIn('val at = end.minusSeconds(15 * 60)',s)
  t=(APP/'test/java/io/atmos/weather/comfort/RainSoonTest.kt').read_text()
  self.assertIn('rainStampedAtTheEndOfThisQuarterHourIsRainNow',t)
 def test_rain_gauges_prove_rain_but_never_its_absence(self):
  g=(SRC/'comfort/RainGauges.kt').read_text()
  self.assertIn('O-A0002-001',g)
  self.assertIn('MIRROR_HOST = "cwaopendata.s3.ap-northeast-1.amazonaws.com"',g)
  self.assertIn('next.host != MIRROR_HOST',g)
  s=(SRC/'comfort/RainSoon.kt').read_text()
  blend=s.split('fun blend(',1)[1].split('fun outlook(',1)[0]
  self.assertIn('if (!observed.raining || forecast?.rainingNow == true) return forecast?.copy(observed = observed)',blend)
 def test_every_screen_reads_the_same_blend(self):
  for f in ['alerts/LiveNoticesPage.kt','presentation/home/HomeInsightCards.kt']:
   self.assertIn('io.atmos.weather.comfort.RainNow.outlook(',(SRC/f).read_text(),f)
  vm=(SRC/'presentation/home/WeatherViewModel.kt').read_text()
  self.assertIn('if (report == null) checkRainNow(city, shown)',vm)
  self.assertIn('private val liveRain: Boolean = false',vm)
  self.assertIn('private val liveRain: Boolean = liveWarnings',vm)
  self.assertIn('state.report != null) return@launch',vm)
  c=(SRC/'comfort/ComfortServices.kt').read_text()
  self.assertIn('val alert = if (measured) null else',c)
 def test_new_sentences_are_translated(self):
  for s in ['附近雨量站測到雨，之後依每 15 分鐘降雨預報','預報還看不出什麼時候停','正在下{0}，預報還看不出什麼時候停']:
   k='%08x'%zlib.crc32(s.encode())
   for lang in ['en','ja','ko','zh-CN','de','fr','es','pt','id','ms','th','vi']:
    self.assertIn('\n'+k+'\t',(I18N/(lang+'.tsv')).read_text(),(lang,s))
  self.assertIn('\t正在下{0}，預報還看不出什麼時候停',(I18N/'templates.tsv').read_text())
if __name__=='__main__':unittest.main()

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
  self.assertIn('if (report == null) checkRainNow(city, result.value)',vm)
  self.assertIn('private val liveRain: Boolean = false',vm)
  self.assertIn('private val liveRain: Boolean = liveWarnings',vm)
  self.assertIn('state.report != null) return@launch',vm)
  c=(SRC/'comfort/ComfortServices.kt').read_text()
  self.assertIn('val alert = if (measured || seen?.guess == true) null',c)
  self.assertIn('RainNow.outlook(lat, lon, now, gauges = true, thrifty = RainWatch.paid(ctx))',c)
 def test_new_sentences_are_translated(self):
  for s in ['附近雨量站測到雨，之後依每 15 分鐘降雨預報','預報還看不出什麼時候停','正在下{0}，預報還看不出什麼時候停']:
   k='%08x'%zlib.crc32(s.encode())
   for lang in ['en','ja','ko','zh-CN','de','fr','es','pt','id','ms','th','vi']:
    self.assertIn('\n'+k+'\t',(I18N/(lang+'.tsv')).read_text(),(lang,s))
  self.assertIn('\t正在下{0}，預報還看不出什麼時候停',(I18N/'templates.tsv').read_text())
class RainIsMeasuredNotGuessed(unittest.TestCase):
 """26.1.006: the app said it was raining under a blue sky, on the word of a worldwide model."""
 def test_radar_and_gauges_answer_first(self):
  s=(SRC/'comfort/RainNow.kt').read_text()
  outlook=s.split('suspend fun outlook(',1)[1].split('private var context',1)[0]
  self.assertLess(outlook.index('measured(lat, lon, now, slots, thrifty)'),outlook.index('RainSoon.blend('))
  self.assertIn('rainingNow = false, guess = true',outlook)
  self.assertIn('o.guess || w.condition in wet',s)
  r=(SRC/'comfort/rain/RainRadar.kt').read_text()
  self.assertIn('https://www.cwa.gov.tw/Data/radar/CV1_TW_1000_',r)
  self.assertNotIn('Authorization',r)
 def test_the_measuring_program_is_kept(self):
  tools=APP.parents[1]/'tools/rain'
  for f in ['README.md','now.c','data.py','final.py','compare.py']:self.assertTrue((tools/f).is_file(),f)
 def test_the_new_sentences_are_translated(self):
  for s in ['附近有雨','可能有雨','你那裡現在有下雨嗎？','機率 {0}%','約 {0} 分鐘後可能開始下{1}，機率 {2}%','氣象署雷達 {0} 與全台雨量站即時推算']:
   k='%08x'%zlib.crc32(s.encode())
   for lang in ['en','ja','ko','de','fr','es','pt','id','ms','th','vi']:
    self.assertIn('\n'+k+'\t',(I18N/(lang+'.tsv')).read_text(),(lang,s))
if __name__=='__main__':unittest.main()

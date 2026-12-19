import unittest, zlib
from pathlib import Path
APP=Path(__file__).resolve().parents[2]/'app/src'
SRC=APP/'main/java/io/atmos/weather'

class SoundPickerRadarAndUpdates(unittest.TestCase):
 def test_sound_picker_uses_the_current_glass_components(self):
  p=(SRC/'ui/NotificationTonePicker.kt').read_text()
  for s in ['IOSSegmentedControl(','AppleGlassCard(','Icons.Rounded.Check','Icons.Rounded.GraphicEq','GlassButton(','ThinnNotificationChannels.playPreview(context, tone.id)','ThinnNotificationChannels.select(context, tone.id)','ThinnNotificationChannels.sendTest(context)']:
   self.assertIn(s,p)
  h=(SRC/'presentation/home/WeatherHomeScreen.kt').read_text()
  self.assertIn('io.atmos.weather.ui.NotificationTonePicker(White,TextSoft)',h)
  self.assertNotIn('Text("▶"',h)
  en=(APP/'main/assets/i18n/en.tsv').read_text()
  for s in ['雨滴','星點']: self.assertIn('\n%08x\t'%zlib.crc32(s.encode()),en)
 def test_radar_plays_without_waiting_for_every_picture(self):
  r=(SRC/'radar/NativeRadarViewer.kt').read_text()
  self.assertIn('io.atmos.weather.ui.MapTimelineCard(playing,frames.size>1&&!reduce,',r)
  self.assertIn('val loaded=frames.indices.filter{complete(frames[it].path)}',r)
  self.assertIn('if(radarFailure&&!radarFetching){delay(6_000);seekRetry++}',r)
 def test_the_still_picture_is_drawn_sharp(self):
  r=(SRC/'radar/NativeRadarViewer.kt').read_text()
  self.assertIn('CwaHighDefinitionRadar.detailTiles(',r)
  self.assertIn('drawRadarLayers(camera,density,emptyMap(),crisp,opacity,dark,smooth=true)',r)
  c=(SRC/'radar/CwaHighDefinitionRadar.kt').read_text()
  self.assertIn('const val MAX_DETAIL_TILES=30',c)
  self.assertIn('fun detailTiles(camera:RadarCamera',c)
  m=(SRC/'radar/RadarMapRendering.kt').read_text()
  self.assertIn('RadarTilePolicy.RADAR_MAX_ZOOM&&!smooth)FilterQuality.None',m)
 def test_a_new_version_pops_up_and_is_checked_hourly(self):
  n=(SRC/'notifications/ThinnNotificationChannels.kt').read_text()
  self.assertIn('if (type == Type.UPDATES) return "thinn_updates_high_v4_$id"',n)
  self.assertIn('Triple(Type.UPDATES, "版本更新", NotificationManager.IMPORTANCE_HIGH)',n)
  u=(SRC/'update/UpdateCheckWorker.kt').read_text()
  self.assertIn('PeriodicWorkRequestBuilder<UpdateCheckWorker>(1,TimeUnit.HOURS)',u)
  self.assertIn('.setPriority(NotificationCompat.PRIORITY_HIGH)',u)
if __name__=='__main__':unittest.main()

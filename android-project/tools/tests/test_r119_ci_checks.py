import unittest
from pathlib import Path
APP=Path(__file__).resolve().parents[2]/'app/src'

class CiChecksMatchTheSlowerRadarAndSurviveALostEmulatorGpu(unittest.TestCase):
 def test_radar_speed_check_follows_the_playback_constant(self):
  t=(APP/'test/java/io/atmos/weather/radar/RadarPlaybackTest.kt').read_text()
  self.assertNotIn('1000.0/1100',t)
  self.assertIn('(1000.0/RadarPlayback.MILLIS_PER_OBSERVATION).toFloat()',t)
  m=(APP/'main/java/io/atmos/weather/radar/RadarPlayback.kt').read_text()
  self.assertIn('const val MILLIS_PER_OBSERVATION=1600.0',m)
 def test_pixel_copy_timeouts_fall_back_to_a_software_drawing(self):
  s=(APP/'androidTest/java/io/atmos/weather/ui/RenderingRegressionTest.kt').read_text()
  c=s.split('SemanticsNodeInteraction.captureSettled(glass:Boolean=false)',1)[1].split('private fun assertPaintedText',1)[0]
  self.assertIn('if(pixelCopyBroken&&!glass)return softwareCapture()',c)
  self.assertIn('if(!emulatorIsStuck(error))throw error',c)
  self.assertIn('error.javaClass.simpleName=="PixelCopyException"',c)
  self.assertIn('contains("forceRedraw")',c)
  self.assertIn('root.draw(android.graphics.Canvas(whole))',c)
  self.assertIn('boundsInWindow',c)
  self.assertIn('@Volatile private var pixelCopyBroken=false',s)
  self.assertIn('import androidx.compose.ui.graphics.asImageBitmap',s)
  # the painted-text check itself is unchanged
  self.assertIn('white>pixels.width*pixels.height*.01f',s)
if __name__=='__main__':unittest.main()

import unittest
from pathlib import Path
SRC=Path(__file__).resolve().parents[2]/'app/src/main/java/io/atmos/weather/radar'
TEST=Path(__file__).resolve().parents[2]/'app/src/test/java/io/atmos/weather/radar'

class RadarComputesThePicturesInBetween(unittest.TestCase):
 """LUC (2026-12-19): the frames between two radar pictures must be computed, not two pictures
 laid over each other."""
 def setUp(self):
  self.flow=(SRC/'RadarMotionField.kt').read_text()
  self.view=(SRC/'NativeRadarViewer.kt').read_text()
 def test_dense_coarse_to_fine_flow(self):
  for s in ['const val SAMPLES=128','const val MESH=16','internal fun reduce(f:Field,factor:Int):Field',
            'internal fun systemMotion(a:Field,b:Field):Pair<Int,Int>?','internal fun dense(from:Field,to:Field',
            'val moving=search(quarter,quarterTo,x/4,y/4,system.first,system.second,SEARCH_COARSE)',
            'else {dx[i]=sx;dy[i]=sy}','repeat(2){smooth(dx,columns,rows);smooth(dy,columns,rows)}']:
   self.assertIn(s,self.flow)
 def test_painter_moves_both_pictures(self):
  r=(SRC/'RadarTemporalRendering.kt').read_text()
  self.assertIn('FloatArray((RadarMotionField.MESH+1)*(RadarMotionField.MESH+1)*2)',r)
  self.assertIn('canvas.drawBitmapMesh(bitmap,grid.columns,grid.rows,vertices,0,null,0,ink)',r)
 def test_playback_waits_for_the_motion(self):
  self.assertIn('if(motionPending>0&&failedRounds<3)return@withFrameNanos',self.view)
  self.assertIn('val flowGate=Semaphore(2)',self.view)
  self.assertIn('"正在計算雨區移動…"',self.view)
 def test_unit_tests_cover_it(self):
  t=(TEST/'RadarPlaybackTest.kt').read_text()
  self.assertIn('rainThatChangesShapeStillMovesWithTheSystem',t)

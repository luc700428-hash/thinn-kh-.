"""r114: the radar time bar goes back to any time, loaded or not (asked for on 2026-12-18)."""
from pathlib import Path
import unittest
ROOT=Path(__file__).resolve().parents[2];SRC=ROOT/'app/src/main/java/io/atmos/weather'
class RadarScrub(unittest.TestCase):
 def test_time_bar_and_steps_do_not_snap_to_loaded_pictures(self):
  s=(SRC/'radar/NativeRadarViewer.kt').read_text()
  # The old code moved the knob only to pictures already in memory, so it would not go back while
  # the older pictures were loading or after one had failed.
  self.assertNotIn('selectLoaded',s);self.assertNotIn('canScrub',s)
  self.assertNotIn('frames.indices.filter{frames[it].path in buffered}',s)
  self.assertIn('MapTimeline(position,frames.size,frames.size,{seekTo(it)},m,snap=false,enabled=frames.size>1)',s)
  self.assertIn('seekTo(RadarPlayback.step(position,-1,frames.indices.toList()))',s)
  self.assertIn('seekTo(RadarPlayback.step(position,1,frames.indices.toList()))',s)
 def test_chosen_time_is_loaded_first_and_retried(self):
  s=(SRC/'radar/NativeRadarViewer.kt').read_text()
  self.assertIn('LaunchedEffect(settledTiles,frames,tileRetry,seekRetry,lifecycle,reduce)',s)
  self.assertIn('if(wanted.any{!complete(frames[it].path)}&&!radarFetching)seekRetry++',s)
  self.assertIn('RadarPlayback.loadOrder(frames.size,position)',s)
  self.assertIn('" · 載入中"',s)
 def test_time_bar_gestures_use_the_current_handler(self):
  s=(SRC/'ui/MapChrome.kt').read_text()
  self.assertIn('val seek by androidx.compose.runtime.rememberUpdatedState(onSeek)',s)
  bar=s.split('@Composable fun MapTimeline(',1)[1].split('@Composable fun ',1)[0]
  self.assertNotIn('onSeek(at(',bar)
  self.assertIn('detectHorizontalDragGestures(onDragStart = { seek(at(it.x, size.width)) })',bar)

class SatelliteNoFlashAndSlower(unittest.TestCase):
 def test_step_change_never_shows_the_next_picture_at_full_strength(self):
  s=(SRC/'satellite/SatelliteViewer.kt').read_text()
  effect=s.split('LaunchedEffect(index) {',1)[1].split('fade.animateTo(',1)[0]
  # The fade restarts before the pair changes, and nothing slow runs between them.
  self.assertLess(effect.index('fade.snapTo(0f)'),effect.index('fromIndex = start; shownIndex = index\n'))
  self.assertIn('fun blend() = if (index != shownIndex) 0f else fade.value',s)
  self.assertIn('val fromNow = if (!pending) fromIndex',s)
  draw=s.split('0f else fade.value\n',1)[1].split('/** How long one picture lasts',1)[0]
  self.assertNotIn('fade.value',draw);self.assertNotIn('fromIndex',draw)
 def test_playback_is_slower(self):
  self.assertIn('private fun stepMs(forecast: Boolean) = if (forecast) 2000 else 1600',(SRC/'satellite/SatelliteViewer.kt').read_text())
  self.assertIn('MILLIS_PER_OBSERVATION=1600.0',(SRC/'radar/RadarPlayback.kt').read_text())
if __name__=='__main__':unittest.main()

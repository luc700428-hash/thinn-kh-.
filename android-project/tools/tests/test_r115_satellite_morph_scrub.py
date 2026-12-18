import unittest
from pathlib import Path
SRC=Path(__file__).resolve().parents[2]/'app/src/main/java/io/atmos/weather'

class SatelliteLinkedTransition(unittest.TestCase):
 def setUp(self):
  self.s=(SRC/'satellite/SatelliteViewer.kt').read_text()
  self.effect=self.s.split('LaunchedEffect(index) {',1)[1].split('fade.animateTo(',1)[0]
 def test_scrub_waits_briefly_for_the_morph_off_the_main_thread(self):
  e=self.effect
  self.assertIn('withTimeoutOrNull(600)',e)
  self.assertIn('morphScope.launch { buildMorph(a, b) }',e)
  self.assertIn('val morphScope = rememberCoroutineScope()',self.s)
  # the old picture stays (fade at 0) while it waits
  self.assertLess(e.index('fade.snapTo(0f)'),e.index('withTimeoutOrNull(600)'))
 def test_mode_is_locked_for_the_whole_change(self):
  e=self.effect
  self.assertLess(e.index('useMorph = false'),e.index('fade.snapTo(0f)'))
  self.assertLess(e.index('withTimeoutOrNull(600)'),e.index('useMorph = key in morphs'))
  self.assertIn('val morph = if (fromNow != index && (pending || useMorph)) morphs[',self.s)
 def test_scrub_change_is_eased_and_long_enough_to_see(self):
  self.assertIn('else androidx.compose.animation.core.tween(700, easing = androidx.compose.animation.core.FastOutSlowInEasing)',self.s)
 def test_steps_back_are_prebuilt_too(self):
  self.assertIn('if (!playing && index > 0) buildMorph(index, index - 1)',self.s)
if __name__=='__main__':unittest.main()

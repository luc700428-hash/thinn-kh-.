"""r134: the search bubble beside the condensed tab bar is squeezed, sinks and fades as the bar
expands, and springs back from below as it condenses (LUC chose the second option, 2026-12-19)."""
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
SRC = ROOT / 'app/src/main/java/io/atmos/weather/next/NextReorderableToolDock.kt'
TEST = ROOT / 'app/src/test/java/io/atmos/weather/next/DockAccessoryMotionTest.kt'


class SearchBubbleMotion(unittest.TestCase):
    def setUp(self):
        self.s = SRC.read_text()

    def test_bubble_follows_the_bars_own_animation(self):
        self.assertIn('DockAccessoryMotion.at(minimized,compact,rise.value,w,compactWidthPx,bubble,spacing)', self.s)
        self.assertIn('activeInk,reduceTransparency,darkBackdrop,minimized,reduceMotion,onAccessory)', self.s)

    def test_squeeze_then_sink_and_fade(self):
        self.assertIn('val squeeze=if(gap>=spacing)0f else (1f-gap/spacing).coerceIn(0f,1f)', self.s)
        self.assertIn('val sink=if(gap>=0f)0f else ((-gap)/(bubble*.8f)).coerceIn(0f,1f)', self.s)
        self.assertIn('return Pose((1f-.16f*squeeze)*shrink,(1f+.05f*squeeze)*shrink,.7f*e,1f-e)', self.s)

    def test_springs_back_from_below_with_overshoot(self):
        self.assertIn('rise.animateTo(1f,androidx.compose.animation.core.spring(dampingRatio=.52f,stiffness=340f))', self.s)
        self.assertIn('return Pose(s,s,(1f-r)*.7f,r.coerceIn(0f,1f))', self.s)

    def test_old_liquid_neck_is_gone_and_kotlin_tests_exist(self):
        self.assertNotIn('The liquid neck', self.s)
        self.assertIn('comingBackItRisesFromBelowAndOvershootsSlightly', TEST.read_text())


if __name__ == '__main__':
    unittest.main()

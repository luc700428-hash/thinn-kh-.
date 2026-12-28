"""r132: everything at the display's highest refresh rate; satellite observations moved by optical flow."""
import re
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
JAVA = ROOT / 'app/src/main/java/io/atmos/weather'
TEST = ROOT / 'app/src/test/java/io/atmos/weather'


def src(path):
    return (JAVA / path).read_text()


def code(text):
    text = re.sub(r'/\*.*?\*/', '', text, flags=re.S)
    return re.sub(r'//[^\n]*', '', text)


class TopRefreshRate(unittest.TestCase):
    def test_policy_takes_the_highest_mode_at_the_current_resolution(self):
        p = code(src('ui/RefreshRatePolicy.kt'))
        self.assertIn('it.width==width && it.height==height', p)
        self.assertIn('.maxByOrNull {it.hz}', p)
        self.assertNotIn('166', p)

    def test_high_refresh_is_on_by_default_under_a_new_key(self):
        h = code(src('ui/HighRefreshWindow.kt'))
        self.assertIn('getBoolean(PREF,true)', h)
        self.assertIn('const val PREF="high_refresh_rate_v2"', h)
        self.assertIn('requestViews(view,chosen?.hz?:topHz(view))', h)
        self.assertNotIn('TARGET_HZ', h)

    def test_all_animation_runs_at_the_top_rate(self):
        f = code(src('ui/DecorFrames.kt'))
        # 26.1.016: every picture of the display, also of one that is quicker than it was thought to be.
        self.assertIn('private const val EVERY = 1000', f)
        self.assertIn('HIGH_RATE -> EVERY', f)
        self.assertIn('if (HIGH_RATE) EVERY else minOf(30, topHz)', f)
        self.assertIn('val HIGH_RATE: Boolean get() = preferTop && topHz > 60', f)
        self.assertIn('@Volatile private var preferTop = true', f)
        self.assertNotIn('lowRam', f)

    def test_map_pages_always_ask_for_the_top_rate(self):
        self.assertIn('HighRateMotion(always=true)', src('radar/NativeRadarViewer.kt'))
        self.assertIn('HighRateMotion(always = true)', src('satellite/SatelliteViewer.kt'))
        self.assertIn('if (!active || (!always && !DecorFrames.HIGH_RATE))', src('ui/DecorFrames.kt'))


class RadarLoopIsComputedToo(unittest.TestCase):
    def test_last_to_first_uses_measured_motion(self):
        v = code(src('radar/NativeRadarViewer.kt'))
        self.assertIn('listOf(frames.last() to frames.first())', v)
        self.assertIn('(wraps||RadarPlayback.canInterpolate(a,b))', v)
        self.assertIn('la,lb,motions[a.path to b.path])', v)
        self.assertIn('const val WRAP_MILLIS=MILLIS_PER_OBSERVATION', code(src('radar/RadarPlayback.kt')))

    def test_still_parts_are_not_dragged_with_the_system(self):
        m = code(src('radar/RadarMotionField.kt'))
        self.assertIn('search(quarter,quarterTo,x/4,y/4,0,0,SEARCH_COARSE)', m)


class SatelliteOpticalFlow(unittest.TestCase):
    def setUp(self):
        self.v = code(src('satellite/SatelliteViewer.kt'))
        self.m = code(src('satellite/SatelliteMotion.kt'))

    def test_motion_uses_the_dense_flow_and_a_mesh_warp(self):
        self.assertIn('RadarMotionField.dense(fa, fb, checkActive)', self.m)
        # 26.1: the way back is worked out from the way forward, so both pictures share one path.
        self.assertIn('RadarMotionField.inverse(fx, fy, sw / step + 1, sh / step + 1, step)', self.m)
        self.assertIn('canvas.drawBitmapMesh(bitmap, grid.columns, grid.rows, vertices, 0, null, 0, ink)', self.m)
        self.assertIn('paint(canvas, flow.a, flow.forward, f, 1f - blend, false)', self.m)
        self.assertIn('paint(canvas, flow.b, flow.backward, 1f - f, blend, true)', self.m)
        self.assertIn('RadarPlayback.blend(f, true)', self.m)

    def test_observations_are_drawn_with_the_flow_and_built_off_the_main_thread(self):
        self.assertIn('else if (observed(fromNow, index) && (pending || useFlow)', self.v)
        self.assertIn('satPainter.draw(this,', self.v)
        self.assertIn('withContext(Dispatchers.Default)', self.v)
        self.assertIn('SatelliteMotion.estimate(ia.asAndroidBitmap(), ib.asAndroidBitmap())', self.v)
        self.assertIn('bakeSatellite(v, w, h, channel, frames, a,', self.v)

    def test_playback_waits_for_the_flow(self):
        self.assertIn('(observed(index, next) && pair !in satFlows)', self.v)
        self.assertIn('if (play) add(at + 1 to at + 2)', self.v)

    def test_flow_memory_is_bounded(self):
        self.assertIn('.take((satFlows.size - 4).coerceAtLeast(0))', self.v)

    def test_kotlin_tests_exist(self):
        t = (TEST / 'satellite/SatelliteMotionTest.kt').read_text()
        self.assertIn('theCloudMotionBetweenTwoObservationsIsMeasured', t)
        self.assertIn('halfwayTheCloudIsOneSolidPictureHalfwayAcrossNotTwoFadedOnes', t)


if __name__ == '__main__':
    unittest.main()

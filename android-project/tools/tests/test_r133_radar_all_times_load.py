"""r133: 「部分時段無法載入，播放時略過」 — every radar time loads again."""
import re
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
JAVA = ROOT / 'app/src/main/java/io/atmos/weather'


def code(path):
    text = (JAVA / path).read_text()
    text = re.sub(r'/\*.*?\*/', '', text, flags=re.S)
    return re.sub(r'//[^\n]*', '', text)


class CwaCacheKeepsTheTimeLine(unittest.TestCase):
    def setUp(self):
        self.c = code('radar/CwaHighDefinitionRadar.kt')

    def test_trim_never_removes_a_picture_of_the_time_line(self):
        self.assertIn('val keep=latest?.frames?.map{it.path.removePrefix("cwa:")}?.toSet().orEmpty()+file.name', self.c)
        self.assertIn('if(it.name in keep)return@forEach', self.c)

    def test_large_rainy_day_pictures_are_accepted(self):
        self.assertIn('const val MAX_PNG_BYTES=24_000_000L', self.c)
        self.assertNotIn('8_000_000', self.c)

    def test_downloads_and_reads_are_retried(self):
        self.assertIn('for(attempt in 0 until 3)', self.c)
        self.assertIn('throw java.io.FileNotFoundException(url)', self.c)
        self.assertIn('repeat(2){attempt->', self.c)
        self.assertEqual(self.c.count('decodeWithRetry(context,frame,tiles)'), 2)
        self.assertIn('readTimeout=20_000', self.c)


class GlobalRadarRetries(unittest.TestCase):
    def test_tiles_are_retried(self):
        r = code('radar/RadarRepository.kt')
        self.assertIn('for(attempt in 0 until 3)', r)
        self.assertIn('readTimeout=15_000', r)


class GlobalRadarExpiredTimes(unittest.TestCase):
    def test_expired_rainviewer_times_leave_the_time_line(self):
        r = code('radar/RadarRepository.kt')
        v = code('radar/NativeRadarViewer.kt')
        self.assertIn('catch(_:java.io.FileNotFoundException){if(frame!=null)synchronized(gone){gone+=frame.path};null}', r)
        self.assertIn('RadarRepository.isGone(next.path))gone+=next.path', v)
        self.assertIn('frames=timeline.frames.filterNot{it.path in gone}.ifEmpty{timeline.frames}', v)
        self.assertIn('attempt++', v)
        # RainViewer free API since 2026-01-01: zoom 7, Universal Blue (2) only, 100 requests/min.
        p = (JAVA / 'radar/RadarProjection.kt').read_text()
        self.assertIn('const val RADAR_MAX_ZOOM=7', p)
        self.assertIn('/2/0_1.png', p)


class ViewerKeepsWhatArrived(unittest.TestCase):
    def setUp(self):
        self.v = code('radar/NativeRadarViewer.kt')

    def test_partial_times_keep_their_tiles(self):
        self.assertIn('if(images.isNotEmpty())buffered[next.path]=', self.v)
        self.assertIn('if(images.size<missing.size)radarFailure=true', self.v)
        self.assertNotIn('if(images.size==missing.size)', self.v)

    def test_missing_pictures_leave_the_time_line(self):
        self.assertIn('catch(_:java.io.FileNotFoundException){gone+=next.path;emptyMap()}', self.v)
        self.assertIn('val kept=frames.filterNot{it.path in gone}', self.v)


if __name__ == '__main__':
    unittest.main()

"""r107: the whole app is smooth again — decoration back to 60/30 frames a second, top rate only by choice."""
import re
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
JAVA = ROOT / 'app/src/main/java/io/atmos/weather'


def src(path):
    return (JAVA / path).read_text()


class FrameBudget(unittest.TestCase):
    def test_particles_and_ambient_default_to_60_and_30(self):
        frames = src('ui/DecorFrames.kt')
        # r132: with 高更新率 (default on) everything runs at the top rate; off, 60 and 30 as r107.
        self.assertIn('else -> minOf(60, topHz)', frames)
        self.assertIn('if (HIGH_RATE) topHz.coerceIn(30, 240) else minOf(30, topHz)', frames)
        self.assertIn('saver -> minOf(30, topHz)', frames)

    def test_top_rate_follows_the_appearance_setting(self):
        frames = src('ui/DecorFrames.kt')
        self.assertIn('preferTop = HighRefreshWindow.highRefresh(activity)', frames)
        self.assertIn('DecorFrames.preferTopRate(on)', src('ui/HighRefreshWindow.kt'))

    def test_home_sky_drifts_at_the_ambient_rate(self):
        home = src('presentation/home/WeatherHomeScreen.kt')
        self.assertIn('rememberDecorPhase((18000 - appearance.liquidMotion * 13000).toInt())', home)
        self.assertNotIn('liquidMotion * 13000).toInt(), fps = io.atmos.weather.ui.DecorFrames.PARTICLES)', home)


class CoveredLayers(unittest.TestCase):
    def test_covered_festival_layers_do_not_wake_every_frame(self):
        overlay = src('festival/FestivalOverlay.kt')
        self.assertIn('LaunchedEffect(reduce, light, top)', overlay)
        self.assertIn('if (reduce || !top) { delay(500); step() }', overlay)
        # top must be known before the loop starts.
        self.assertLess(overlay.index('val top by remember'), overlay.index('LaunchedEffect(reduce, light, top)'))

    def test_home_fireworks_pause_under_pages(self):
        self.assertIn('if(weatherSceneActive)io.atmos.weather.festival.FestivalBackdrop()', src('presentation/home/WeatherHomeScreen.kt'))


class MainThread(unittest.TestCase):
    def test_firebase_first_use_is_off_the_main_thread(self):
        gateway = src('earthquake/CwaOfficialGateway.kt')
        self.assertRegex(gateway, r'fun readProxy\(context:Context,dataset:String\):JSONObject = kotlinx\.coroutines\.withContext\(kotlinx\.coroutines\.Dispatchers\.IO\)')


if __name__ == '__main__':
    unittest.main()

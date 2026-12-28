"""r165 / 26.1.016: 全部請支援全局高刷. Nothing that moves is held below the display's rate; what costs too much is made cheaper, not drawn less often."""
import re
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
JAVA = ROOT / 'app/src/main/java/io/atmos/weather'
TEST = ROOT / 'app/src/test/java/io/atmos/weather'


def read(p):
    return (JAVA / p).read_text(encoding='utf-8')


def code(s):
    """Without comments, so that a sentence about the past is not taken for code."""
    return re.sub(r'(?<!:)//[^\n]*', '', re.sub(r'/\*.*?\*/', '', s, flags=re.S))


SOURCES = {str(p.relative_to(JAVA)): code(p.read_text(encoding='utf-8')) for p in sorted(JAVA.rglob('*.kt'))}


class NoNewCap(unittest.TestCase):
    """These fail as soon as something new steps slower than the display."""

    def test_decoration_goes_by_the_display_and_never_by_a_number(self):
        allowed = r'(io\.atmos\.weather\.ui\.)?DecorFrames\.(PARTICLES|AMBIENT|PICTURES)'
        seen = 0
        for path, s in SOURCES.items():
            for call in re.finditer(r'await(?:Decor|Clock)Frame\(([^()]*(?:\([^()]*\))?[^()]*)\)', s):
                args = [a.strip() for a in call.group(1).split(',')]
                if args[0].startswith('last: Long'):
                    continue  # where they are defined
                seen += 1
                if len(args) > 1:
                    self.assertTrue(re.fullmatch(allowed + r'|fps\(\)', args[1]), f'{path}: {call.group(0)}')
            for call in re.finditer(r'rememberDecorPhase\([^\n]*?fps *= *([^\n)]*)', s):
                if path != 'ui/DecorFrames.kt':
                    self.assertRegex(call.group(1), r'^\{ *' + allowed, f'{path}: {call.group(0)}')
        self.assertGreater(seen, 9)

    def test_only_the_switch_and_the_battery_hold_anything_back(self):
        frames = SOURCES['ui/DecorFrames.kt']
        self.assertEqual(['saver -> minOf(30, topHz)', 'else -> minOf(60, topHz)', 'if (HIGH_RATE) EVERY else minOf(30, topHz)', 'if (preferTop) EVERY else minOf(30, topHz)'],
                         [m.group(0).strip() for m in re.finditer(r'(?:saver ->|else ->|if \(\w+\) EVERY else) minOf\(\d+, topHz\)', frames)])
        for path, s in SOURCES.items():
            if path == 'ui/DecorFrames.kt':
                continue
            self.assertNotRegex(s, r'minOf\((?:30|60|90), *[\w.]*(?:hz|Hz|fps|DecorFrames)', path)
            self.assertNotRegex(s, r'minOf\([\w.]*(?:hz|Hz|fps|DecorFrames)[\w.]*, *(?:30|60|90)\)', path)
            self.assertNotIn('cost.heavy', s, path)

    def test_no_loop_moves_a_picture_by_a_short_sleep(self):
        # Every wait of less than a tenth of a second, and why it moves nothing one sees.
        known = {
            'visual/LandmarkScene.kt': 'waits once before a drawing is swapped',
            'audio/WeatherAudio.kt': 'the volume of a sound',
            'next/NextPcmAudio.kt': 'the volume of a sound',
            'widgets/game/AdventurePage.kt': 'the ticks one feels while the dice roll, and the letters of a story one by one',
            'life/LifeCamera.kt': 'waits for the finger to rest on a slider',
            'isle/IslePage.kt': 'the island painted by the processor on a phone whose graphics chip cannot',
        }
        for path, s in SOURCES.items():
            for m in re.finditer(r'\bdelay\((?:if \([^()\n]*\) *)?\d{1,2}L?(?![\d_L]| *\*)', s):
                self.assertIn(path, known, f'{path}: {m.group(0)} moves in steps; use withFrameNanos or awaitDecorFrame')
        self.assertNotIn('delay(16)', SOURCES['satellite/SatelliteViewer.kt'])
        self.assertIn('withFrameNanos { beats = ', SOURCES['life/AudioRecorderPanel.kt'])

    def test_a_painter_with_a_thread_of_its_own_takes_every_beat(self):
        painters = [p for p, s in SOURCES.items() if 'postFrameCallback' in s]
        self.assertEqual(['isle/IsleStage.kt', 'melt/MeltStage.kt', 'visual/FilamentLandmark.kt', 'widgets/game/three/Stage3.kt'], painters)
        for path in painters:
            for skip in re.findall(r'if \([^\n;{]*\) \{ *odd = !odd', SOURCES[path]):
                self.assertIn('pace.half', skip, path)
            self.assertNotIn('FluidMotion.busy', SOURCES[path], path)

    def test_what_follows_the_phone_is_read_faster_than_it_is_shown(self):
        slow = {'earthquake/SeismicExperience.kt': 'withFrameNanos { now = it }', 'life/AstroStack.kt': 'calmSince'}  # slides by itself; only asks whether the phone lies still
        for path, s in SOURCES.items():
            if 'SENSOR_DELAY_' in s:
                self.assertIn(path, slow, f'{path}: a picture moved by a sensor steps with the sensor; use SensorPace')
                self.assertIn(slow[path], s, path)
        for path in ('sky/StarMapPage.kt', 'life/ProCamera.kt'):
            self.assertIn('SensorPace.MICROS', SOURCES[path])
            self.assertIn('SensorPace.share(', SOURCES[path])

    def test_every_window_and_every_surface_asks_for_the_top_rate(self):
        for path, s in SOURCES.items():
            if re.search(r'(?<!\.)\bTextureView\((?:it|context|ctx)\)', s):
                self.assertIn('HighRefreshWindow.vote(', s, path)
            if re.search(r'(?<![\w.])SurfaceView\((?:it|context|ctx)\)', s) and path != 'ui/AppIntro.kt':  # the film has a rate of its own, 60
                self.assertIn('HighRefreshWindow.bindSurface(', s, path)
            if re.search(r'^import androidx\.compose\.ui\.window\.(?:Dialog|Popup)$', s, re.M):
                self.assertIn('HighRefreshHost()', s, path)


class TheDisplay(unittest.TestCase):
    def test_it_is_known_to_every_page_and_followed(self):
        app, host = read('ThinnApplication.kt'), read('ui/HighRefreshWindow.kt')
        resumed = app.split('override fun onActivityResumed', 1)[1].split('override fun', 1)[0]
        self.assertIn('DecorFrames.updateFor(activity)', resumed)
        self.assertIn('fun request(){DecorFrames.on(view.display);HighRefreshWindow.apply(window,view)}', host)
        self.assertRegex(host, r'onDisplayChanged\(displayId:Int\)\{if\(view\.isAttachedToWindow&&view\.display\?\.displayId==displayId\)request\(\)\}')
        self.assertIn('HighRefreshWindow.joined(view)', host)

    def test_the_rate_is_asked_for_before_every_frame(self):
        frames = read('ui/DecorFrames.kt')
        self.assertIn('fps: () -> Int = { DecorFrames.AMBIENT }', frames)
        self.assertIn('awaitDecorFrame(last, fps())', frames)

    def test_a_countdown_is_not_slowed_down_by_a_page_on_its_way(self):
        self.assertNotIn('FluidMotion.busy', code(read('ui/DecorFrames.kt')))


class Cheaper(unittest.TestCase):
    def test_points_of_light_stand_further_apart_and_never_move_less_often(self):
        stage = read('ui/PointStage.kt')
        self.assertIn('awaitDecorFrame(last, DecorFrames.PICTURES)', stage)
        self.assertIn('cell.toPx() * pace.spread', stage)

    def test_the_games_world_is_painted_lighter_first(self):
        stage, painter = read('widgets/game/three/Stage3.kt'), read('widgets/game/three/Painter.kt')
        self.assertIn('reportActualWorkDuration', stage)
        self.assertIn('DecorFrames.atRest', stage)
        self.assertIn('s.world.scene.lean = pace.lean', stage)
        self.assertNotIn('supportedModes', stage)
        for part in ('s.lean < 1', 's.lean < 2 || shadowOf !== s', 's.lean < 3'):
            self.assertIn(part, painter)

    def test_the_milky_way_lies_on_the_sky(self):
        page = read('sky/StarMapPage.kt')
        self.assertIn('drawBitmapMesh(', page)
        self.assertIn('withFrameNanos', page)
        self.assertIn('sky.turned(', page)
        self.assertNotIn('.toInt(); frame++', page)

    def test_maps_and_the_island_rest_while_a_page_travels(self):
        for path in ('radar/NativeRadarViewer.kt', 'satellite/SatelliteViewer.kt', 'isle/IsleStage.kt', 'isle/IslePage.kt', 'santa/SantaTrackerPage.kt'):
            self.assertIn('DecorFrames.atRest', read(path), path)

    def test_the_home_page_background_is_drawn_as_before(self):
        home = read('presentation/home/WeatherHomeScreen.kt')
        for line in ('rememberDecorPhase((18000 - appearance.liquidMotion * 13000).toInt())', 'val sun=Offset(w*.80f + sin(phase*6.283f)*w*.025f,h*.12f)', 'val count=if (heavy) 230 else 120'):
            self.assertIn(line, home)


class Tested(unittest.TestCase):
    def test_by_tests_that_run(self):
        for path in ('ui/EveryFrameTest.kt', 'ui/FieldPaceTest.kt', 'ui/SensorPaceTest.kt', 'widgets/game/StagePaceTest.kt', 'sky/MilkyBandTest.kt', 'sky/SkyTurnedTest.kt'):
            self.assertGreaterEqual((TEST / path).read_text(encoding='utf-8').count('@Test'), 1, path)


if __name__ == '__main__':
    unittest.main()

"""r106: remade alarm and notification sounds, full R8 optimisation on AGP 9, high-refresh weather motion."""
import hashlib, json, re, struct, unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
RAW = ROOT / 'app/src/main/res/raw'
JAVA = ROOT / 'app/src/main/java/io/atmos/weather'


def flac_info(data):
    assert data[:4] == b'fLaC'
    info = data[8:8 + 34]
    rate = (info[10] << 12) | (info[11] << 4) | (info[12] >> 4)
    channels = ((info[12] >> 1) & 7) + 1
    bits = (((info[12] & 1) << 4) | (info[13] >> 4)) + 1
    return rate, channels, bits


class SoundLibrary(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.lib = json.loads((ROOT / 'tools/audio_sources/R22_SOFT_SOUND_LIBRARY.json').read_text())
        cls.channels = (JAVA / 'notifications/ThinnNotificationChannels.kt').read_text()

    def test_every_notification_tone_is_lossless_stereo(self):
        names = re.findall(r'Tone\("[a-z_0-9]+", "[^"]+", "[^"]+", "(thinn_[a-z_0-9]+)"', self.channels)
        self.assertEqual(20, len(names))
        for name in names:
            self.assertEqual([], list(RAW.glob(name + '.ogg')), name)
            data = (RAW / f'{name}.flac').read_bytes()
            self.assertEqual((48000, 2, 16), flac_info(data), name)
            group = 'tones' if name.startswith('thinn_tone_') else 'classic'
            self.assertEqual(self.lib[group][name]['sha256'], hashlib.sha256(data).hexdigest(), name)
        # Channels play the tone by resource name, so existing channels pick up the new sound.
        self.assertIn('android.resource://${context.packageName}/raw/$resource', self.channels)

    def test_alarms_and_rings_are_stereo_vorbis_from_the_new_generator(self):
        groups = [('alarms', n) for n in self.lib['alarms']] + [('rings', n) for n in self.lib['rings']]
        self.assertEqual(74 + 12, len(groups))
        for group, name in groups:
            data = (RAW / f'{name}.ogg').read_bytes()
            entry = self.lib[group][name]
            self.assertEqual(entry['sha256'], hashlib.sha256(data).hexdigest(), name)
            self.assertIn('make_tones.py', entry['source'], name)
            ident = data.index(b'\x01vorbis')
            self.assertEqual(2, data[ident + 11], name)
            self.assertEqual(44100, struct.unpack_from('<I', data, ident + 12)[0], name)

    def test_sounds_are_synthesised_not_sampled(self):
        synth = (ROOT / 'tools/synth_tones.c').read_text()
        maker = (ROOT / 'tools/make_tones.py').read_text()
        for model in ('Karplus-Strong', 'FM tine', 'modal', 'feedback delay network'):
            self.assertIn(model, synth)
        self.assertIn('seed', synth)                 # loop cycles are identical: no seam
        self.assertIn('a whole number of samples', maker)
        self.assertNotRegex(maker, r'\.(wav|mp3|m4a)[\'"]')


class Build(unittest.TestCase):
    def test_agp9_and_full_r8(self):
        root = (ROOT / 'build.gradle.kts').read_text()
        self.assertRegex(root, r'com\.android\.application"\) version "9\.')
        self.assertIn('gradle-9.', (ROOT / 'gradle/wrapper/gradle-wrapper.properties').read_text())
        rules = (ROOT / 'app/proguard-rules.pro').read_text()
        # r129: the app's own code is renamed and trimmed by R8 (see test_r108_release_keeps_app_code.py).
        self.assertNotIn('-keep class io.atmos.weather.** { *; }', rules)
        self.assertIn('androidx.work.ListenableWorker', rules)
        # WorkManager's Room database is created through its no-argument constructor: without this
        # rule the release build crashes at launch inside androidx.startup's InitializationProvider.
        self.assertIn('-keep class * extends androidx.room.RoomDatabase { <init>(); }', rules)
        self.assertIn('ActionCallback', rules)
        app = (ROOT / 'app/build.gradle.kts').read_text()
        self.assertIn('isMinifyEnabled = true', app)
        self.assertIn('isShrinkResources = true', app)
        # Notification sounds are addressed by name at run time: the shrinker must keep them.
        self.assertIn('tools:keep="@raw/*"', (ROOT / 'app/src/main/res/raw/keep.xml').read_text())
        ci = (ROOT.parent / '.github/workflows/build-apk.yml').read_text()
        self.assertIn('mappingFile:', ci)
        self.assertNotIn("gradle-version: '8.", ci)


class MainThread(unittest.TestCase):
    def test_firebase_first_use_is_off_the_main_thread(self):
        # FirebaseAuth.getInstance() took about a second on first use and froze the radar screen.
        gateway = (JAVA / 'earthquake/CwaOfficialGateway.kt').read_text()
        self.assertRegex(gateway, r'fun readProxy\(context:Context,dataset:String\):JSONObject = kotlinx\.coroutines\.withContext\(kotlinx\.coroutines\.Dispatchers\.IO\)')


class HighRefresh(unittest.TestCase):
    def test_weather_motion_reaches_the_panel_rate_only_by_choice(self):
        # r107: the top rate for weather motion made the whole app lose frames; it is opt-in now.
        frames = (JAVA / 'ui/DecorFrames.kt').read_text()
        self.assertIn('fun HighRateMotion', frames)
        self.assertIn('preferTop && !saver && !lowRam && topHz > 60', frames)
        for path in ('ui/RainCollisionScene.kt', 'presentation/home/WeatherHomeScreen.kt', 'alerts/LiveNoticesPage.kt',
                     'presentation/home/WeatherSurface.kt', 'festival/FestivalOverlay.kt'):
            self.assertIn('HighRateMotion(', (JAVA / path).read_text(), path)

if __name__ == '__main__':
    unittest.main()

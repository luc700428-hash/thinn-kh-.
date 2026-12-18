"""r109: notification tones play again. Every sound the app plays from res/raw is opened through a file
descriptor (notification channels by android.resource:// name, MediaPlayer, openRawResourceFd), which
Android can only do for files stored uncompressed in the APK."""
import re, unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
RAW = ROOT / 'app/src/main/res/raw'
# Extensions aapt2 and the Android Gradle plugin never compress (frameworks/base tools/aapt2 Link.cpp).
DEFAULT_STORED = {'jpg', 'jpeg', 'png', 'gif', 'wav', 'mp2', 'mp3', 'ogg', 'aac', 'mpg', 'mpeg', 'mid', 'midi',
                  'smf', 'jet', 'rtttl', 'imy', 'xmf', 'mp4', 'm4a', 'm4v', '3gp', '3gpp', '3g2', '3gpp2', 'amr',
                  'awb', 'wma', 'wmv', 'webm', 'mkv'}


class NotificationSound(unittest.TestCase):
    def test_every_raw_sound_is_stored_uncompressed(self):
        app = (ROOT / 'app/build.gradle.kts').read_text()
        extra = set(re.findall(r'noCompress\.add\("\.?([a-z0-9]+)"\)', app))
        self.assertIn('flac', extra)
        kinds = {p.suffix[1:].lower() for p in RAW.iterdir() if p.is_file() and p.name != 'keep.xml'}
        self.assertTrue({'flac', 'ogg'} <= kinds)
        self.assertEqual(set(), kinds - DEFAULT_STORED - extra)

    def test_channels_still_address_tones_by_name(self):
        channels = (ROOT / 'app/src/main/java/io/atmos/weather/notifications/ThinnNotificationChannels.kt').read_text()
        # By name, so channels created by r106 (or earlier) play the tone without new channel IDs.
        self.assertIn('android.resource://${context.packageName}/raw/$resource', channels)
        self.assertIn('setSound(soundUri(context, chosen.resource), attributes)', channels)
        for name in re.findall(r'"(thinn_(?:tone|notify)_[a-z_0-9]+)"', channels):
            self.assertEqual(1, len(list(RAW.glob(name + '.*'))), name)


if __name__ == '__main__':
    unittest.main()

"""r108: the release build keeps the app's own code whole again.

r106 let R8 optimise and rename the app's own classes. Only the release build goes through R8, so
the debug build and the emulator tests kept passing while the released app broke: the add buttons
of 天氣鬧鐘, 我的事項 and 家人天氣關懷 did nothing and the rain radar would not play (after a launch
crash that needed its own hotfix). Every release up to r105 kept the app's code whole.
"""
import re
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
RULES = ROOT / 'app/proguard-rules.pro'


class ReleaseKeepsAppCode(unittest.TestCase):
    def setUp(self):
        self.rules = RULES.read_text()
        self.active = [l.strip() for l in self.rules.splitlines() if l.strip() and not l.strip().startswith('#')]

    def test_app_classes_are_kept_whole(self):
        self.assertIn('-keep class io.atmos.weather.** { *; }', self.active)

    def test_no_rule_loosens_the_app_keep(self):
        # A later "allowoptimization" or "allowobfuscation" keep on the app package would bring
        # back exactly what broke r106.
        for line in self.active:
            if 'io.atmos.weather.**' in line and line.startswith('-keep'):
                self.assertNotRegex(line, r'allow(optimization|obfuscation)', line)
        self.assertFalse(any(l.startswith(('-assumenosideeffects', '-assumevalues')) for l in self.active))

    def test_library_rules_still_present(self):
        for needed in ('-keep class * extends androidx.room.RoomDatabase { <init>(); }',
                       'androidx.work.ListenableWorker', 'ActionCallback', 'com.google.android.filament'):
            self.assertIn(needed, self.rules)

    def test_release_still_minified(self):
        app = (ROOT / 'app/build.gradle.kts').read_text()
        self.assertIn('isMinifyEnabled = true', app)
        self.assertRegex(app, r'proguardFiles\(getDefaultProguardFile\("proguard-android-optimize\.txt"\), "proguard-rules\.pro"\)')


if __name__ == '__main__':
    unittest.main()

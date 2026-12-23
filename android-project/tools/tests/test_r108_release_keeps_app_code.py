"""Release R8 policy (r108, changed in r130).

r106 let R8 optimise and rename all of the app's own classes; only the release build goes through
R8, and the released app broke where debug builds and tests did not. r108 kept the whole app, and
Google Play then rated DEX optimisation low with 0% obfuscation.

r130 (asked by the owner): R8 shrinks, renames and optimises the whole app, with no package-wide
keep and no package exempt. What is found by name, reflection or saved data has its own rule, and
the code is checked for lookups by name (below).
"""
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
RULES = ROOT / 'app/proguard-rules.pro'


class ReleaseR8Policy(unittest.TestCase):
    def setUp(self):
        self.rules = RULES.read_text()
        self.active = [l.strip() for l in self.rules.splitlines() if l.strip() and not l.strip().startswith('#')]

    def test_whole_app_goes_through_r8(self):
        for line in self.active:
            if line.startswith('-keep ') or line.startswith('-keep,'):
                # Only named classes or library supertypes, never a whole app package.
                self.assertNotRegex(line, r'io\.atmos\.weather\.(\w+\.)*\*\*', line)
        for off in ('-dontobfuscate', '-dontshrink', '-dontoptimize'):
            self.assertNotIn(off, self.active)

    def test_rules_for_what_is_found_by_name(self):
        for needed in ('-keepclassmembers enum io.atmos.weather.** {',
                       '@com.google.gson.annotations.SerializedName <fields>;',
                       '-keep class * extends androidx.room.RoomDatabase { <init>(); }',
                       'androidx.work.ListenableWorker', 'ActionCallback',
                       '-keepnames class * extends androidx.glance.appwidget.GlanceAppWidget',
                       'com.google.android.filament', '-renamesourcefileattribute SourceFile'):
            self.assertIn(needed, self.rules)

    def test_no_side_effect_assumptions(self):
        self.assertFalse(any(l.startswith(('-assumenosideeffects', '-assumevalues')) for l in self.active))

    def test_release_still_minified(self):
        app = (ROOT / 'app/build.gradle.kts').read_text()
        self.assertIn('isMinifyEnabled = true', app)
        self.assertIn('isShrinkResources = true', app)
        self.assertRegex(app, r'proguardFiles\(getDefaultProguardFile\("proguard-android-optimize\.txt"\), "proguard-rules\.pro"\)')
        keep = (ROOT / 'app/src/main/res/raw/keep.xml').read_text()
        self.assertIn('tools:keep="@raw/*"', keep)


class NothingLooksUpAppClassesByName(unittest.TestCase):
    """With renaming on, code must not compare or look up the app's own classes by name."""
    def test_no_class_name_lookups(self):
        src = ROOT / 'app/src/main/java'
        bad = []
        for f in src.rglob('*.kt'):
            # The system's own resources (the corners of the screen) are not the app's and cannot be shrunk away.
            text = f.read_text().replace('Resources.getSystem();val id=r.getIdentifier(name,"dimen","android")', '')
            for pattern in ('.receiver.simpleName', '::class.simpleName', '::class.qualifiedName',
                            '::class.java.name', 'javaClass.name', 'getDeclaredField(', 'getDeclaredMethod(',
                            'JavascriptInterface', 'getIdentifier(', 'kotlin.reflect', 'java.io.Serializable',
                            'Parcelable {', ': Parcelable', '@Parcelize', 'ObjectInputStream', 'Gson()',
                            'ServiceLoader'):
                if pattern in text:
                    bad.append('%s: %s' % (f.name, pattern))
            if 'Class.forName("io.atmos' in text:
                bad.append(f.name + ': Class.forName on an app class')
        self.assertEqual([], bad)

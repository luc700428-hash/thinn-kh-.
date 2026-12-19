import unittest
from pathlib import Path
ROOT=Path(__file__).resolve().parents[2]

def code(text):
 return '\n'.join(l for l in text.splitlines() if not l.strip().startswith(('#','//')))

class CoreBuildsWithoutTheOldComposeGradlePlugin(unittest.TestCase):
 """r127 CI: 'KotlinMultiplatformAndroidComponentsExtension.onVariant(Function1)' not found.
 The org.jetbrains.compose 1.8.2 Gradle plugin was built against the older Android-KMP API."""
 def test_no_org_jetbrains_compose_plugin_anywhere(self):
  for f in ['build.gradle.kts','core/build.gradle.kts','app/build.gradle.kts','settings.gradle.kts']:
   self.assertNotIn('id("org.jetbrains.compose")',code((ROOT/f).read_text()),f)
 def test_same_compose_libraries_listed_directly(self):
  c=code((ROOT/'core/build.gradle.kts').read_text())
  self.assertIn('val composeMultiplatform = "1.8.2"',c)
  for lib in ['org.jetbrains.compose.runtime:runtime:','org.jetbrains.compose.foundation:foundation:','org.jetbrains.compose.ui:ui:']:
   self.assertIn('implementation("%s$composeMultiplatform")'%lib,c)
  self.assertNotIn('compose.runtime)',c)
  self.assertIn('id("org.jetbrains.kotlin.plugin.compose")',c)
 def test_still_agp9_kmp_library(self):
  c=code((ROOT/'core/build.gradle.kts').read_text())
  self.assertIn('id("com.android.kotlin.multiplatform.library")',c)
  self.assertIn('androidLibrary {',c)

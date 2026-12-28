"""V25 version and UX regression test; not an actual device acceptance certificate."""
import importlib.util
import json
from pathlib import Path
import unittest
R=Path(__file__).resolve().parents[2]
A=R/'app/src/main/java/io/atmos/weather'
class V25Release(unittest.TestCase):
    def test_version_25_and_safety(self):
        y=(R.parent/'.github/workflows/build-apk.yml').read_text()
        for text in ('$THINN_NAME','major * 1000000 + minor * 1000 + patch',
                     'Publish the Google Play App Bundle as a GitHub Release',
                     'jarsigner -verify thinn-khi-play.aab','sha256sum thinn-khi-play.aab'):
            self.assertIn(text,y)
        self.assertIn('?: "26.1.000"',(R/'app/build.gradle.kts').read_text())
        self.assertEqual('26.1',(R/'VERSION').read_text().strip())
    def test_not_verified_without_device_proof(self):
        s=importlib.util.spec_from_file_location('v25_gate',R/'tools/verify_v25_release_evidence.py')
        g=importlib.util.module_from_spec(s);s.loader.exec_module(g)
        manifest=json.loads((R/'tools/next_release_gate.json').read_text())
        self.assertEqual(len(manifest['requirements']),22)
        self.assertTrue(g.missing_proof(manifest))
        self.assertTrue(all(item['status']!='verified' for item in manifest['requirements']))
    def test_typhoon_readability_and_no_auto_dialog(self):
        h=(A/'presentation/home/WeatherHomeScreen.kt').read_text()
        self.assertNotIn('nextOfficialStormPrompt',h)
        self.assertIn('TyphoonDirection.zh(',(A/'typhoon/StormTimelineOverlay.kt').read_text())
        self.assertIn('it.summary.ifBlank',h)
        self.assertIn('LaunchedEffect(query)',(A/'ui/CitySearchSheet.kt').read_text())
    def test_multiple_city_lookup_variants(self):
        s=(A/'presentation/home/WeatherViewModel.kt').read_text()
        self.assertIn('OfflineCitySearch.search(context,q)',s)
        self.assertIn('CitySearchRules.distinct(',s)
if __name__=='__main__':unittest.main()

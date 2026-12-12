import re, unittest
from pathlib import Path

SRC = Path(__file__).resolve().parents[1].parent / 'app/src/main/java/io/atmos/weather'
# Files whose bare degrees are angles (bearings, sun and moon, latitude, wave direction) or fixed samples.
ANGLES = {'sky/SkyPlannerPage.kt', 'sky/StarMapPage.kt', 'ocean/MarinePage.kt', 'satellite/SatelliteViewer.kt',
          'ui/SettingsVisuals.kt', 'ui/SettingsArts.kt', 'ui/WidgetSettingsPage.kt', 'ui/FontLibrary.kt'}


class TemperatureUnitTests(unittest.TestCase):
    def test_no_temperature_is_written_without_the_unit_choice(self):
        """A rounded number followed by ° must go through Temp (°C/°F); "°C" text is converted where shown."""
        bad = []
        for p in SRC.rglob('*.kt'):
            rel = str(p.relative_to(SRC))
            if rel in ANGLES: continue
            for n, line in enumerate(p.read_text().splitlines(), 1):
                if re.search(r'\$\{[^{}]*\.(?:roundToInt|toInt)\(\)\}[–～]?(?:\$\{[^{}]*\})?°(?![CF])', line) and 'Temp.' not in line:
                    bad.append(f'{rel}:{n}')
        self.assertEqual([], bad)

    def test_text_hooks_convert_celsius(self):
        # The translation engine is shared with the iPhone app (core module).
        i18n = (SRC.parents[6] / 'core/src/commonMain/kotlin/io/atmos/weather/ui/Tr.kt').read_text()
        self.assertIn('fun tr(s: String): String = Temp.text(I18n.t(s))', i18n)
        self.assertIn('Temp.text(', (SRC / 'ui/AppTypography.kt').read_text())
        self.assertIn('Temp.text(', (SRC / 'notifications/NotificationText.kt').read_text())
        self.assertIn('華氏', (SRC / 'voice/V25TaiwanVoice.kt').read_text())
        self.assertIn('"溫度單位"', (SRC / 'ui/GlassNavigation.kt').read_text())


if __name__ == '__main__':
    unittest.main()

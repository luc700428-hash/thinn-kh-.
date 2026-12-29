"""26.1.013: the owner's island from his website, since r173 the radar of the app and the ground under the earthquakes, and with what is measured now."""
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
SRC = ROOT / 'app/src/main/java/io/atmos/weather'


def read(path):
    return (SRC / path).read_text(encoding='utf-8')


class TheIsland(unittest.TestCase):
    def test_every_way_leads_there(self):
        home = read('presentation/home/WeatherHomeScreen.kt')
        self.assertIn('IsleRadarPicture(weather,open=open)', read('ui/RadarThreeHourCard.kt'))
        self.assertIn('"tab:deep"->{io.atmos.weather.isle.IsleJump.wanted=io.atmos.weather.isle.Layer.DEEP', home)
        self.assertIn('Layer.WAVE)', read('earthquake/SeismicToolViews.kt'))

    def test_it_shows_measurements_and_says_where_they_come_from(self):
        data = read('isle/IsleData.kt')
        self.assertIn('RainGauges.readAll', data)
        self.assertIn('CwaSurfaceObservations', data)
        page = read('isle/IslePage.kt')
        self.assertIn('情境示意，不是真的警報', page)
        self.assertIn('COPERNICUS by the European Union and ESA', page)

    def test_a_phone_without_the_chip_still_sees_it(self):
        self.assertIn('IsleFlat.paint', read('isle/IslePage.kt'))


class RainIsNeverMissed(unittest.TestCase):
    def test_rain_is_looked_for_without_the_weather_source(self):
        code = read('comfort/ComfortServices.kt')
        self.assertIn('private suspend fun rain(', code)
        self.assertIn('RainWatch.echoNear(', code)
        self.assertIn('RainWatch.arm(', code)

    def test_the_clock_goes_while_the_phone_sleeps(self):
        self.assertIn('setAndAllowWhileIdle', read('comfort/RainWatch.kt'))
        self.assertIn('RainWatchReceiver', (ROOT / 'app/src/main/AndroidManifest.xml').read_text(encoding='utf-8'))

    def test_a_second_rain_is_heard_too(self):
        island = read('notifications/IslandEventPublisher.kt')
        body = island[island.index('fun publishRainSoon('):][:1800]
        self.assertNotIn('setOnlyAlertOnce(true)', body)


class SnowChance(unittest.TestCase):
    def test_taiwan_gets_a_number_and_it_is_called_an_estimate(self):
        self.assertIn('snow.SnowChance.of(', read('data/remote/OpenMeteoProvider.kt'))
        self.assertIn('推估', read('presentation/home/WeatherGauges.kt'))
        self.assertIn('elevation=', read('snow/SnowPeaks.kt'))
        self.assertIn('推估，非氣象署預報', read('isle/IslePage.kt'))


class TheUnderground(unittest.TestCase):
    def test_the_earthquake_report_leads_there(self):
        self.assertIn('isle.Layer.DEEP', read('earthquake/SeismicReportViews.kt'))
        self.assertIn('isle.Layer.WAVE', read('earthquake/SeismicToolViews.kt'))

    def test_the_makers_of_the_data_are_named_and_guesses_called_guesses(self):
        page = read('isle/IslePage.kt')
        for words in ('Slab2（Hayes', 'CC BY-SA 4.0', '推估，非官方判定', '速報推估，以官方公布為準'):
            self.assertIn(words, page)

    def test_a_fresh_warning_only(self):
        self.assertIn('ExpTechRealtimeParser.isFresh(i, now)', read('isle/IslePage.kt'))


if __name__ == '__main__':
    unittest.main()

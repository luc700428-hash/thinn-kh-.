"""r165 / 26.1.016: 資料都依照10分鐘更新一次為主，有些即時的可以縮短到3分鐘或5分鐘更新一次."""
import re
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
JAVA = ROOT / 'app/src/main/java/io/atmos/weather'
TEST = ROOT / 'app/src/test/java/io/atmos/weather'


def read(p):
    return (JAVA / p).read_text(encoding='utf-8')


class WithTheAppOpen(unittest.TestCase):
    def test_ten_minutes_is_the_rule_and_three_and_five_what_is_live(self):
        pace = read('data/DataPace.kt')
        for line in ('const val WEATHER = 10', 'const val RAIN = 3', 'const val OFFICIAL = 5'):
            self.assertIn(line, pace)

    def test_nobody_has_a_pace_of_thirty_minutes_left(self):
        for p in JAVA.rglob('*.kt'):
            s = p.read_text(encoding='utf-8')
            for m in re.finditer(r'"refresh_minutes" *, *([\w.]+)', s):
                self.assertIn(m.group(1), ('io.atmos.weather.data.DataPace.WEATHER', 'refreshMinutes'), p.name)
        self.assertIn('Duration.ofMinutes(io.atmos.weather.data.DataPace.WEATHER.toLong())', read('data/repository/DefaultWeatherDataRepository.kt'))
        self.assertIn('DataPace.newer(cached.fetchedAt.toEpochMilli(),clock.millis())', read('data/repository/DefaultWeatherDataRepository.kt'))
        self.assertNotIn('20*60_000L', read('presentation/home/WeatherHomeScreen.kt'))
        self.assertIn('in 0..590_000L', read('snow/SnowPeaks.kt'))
        self.assertIn('CACHE_MS=9L*60_000L', read('typhoon/CwaWindProbability.kt'))

    def test_the_home_page_is_never_older_than_that_when_the_app_comes_back(self):
        home = read('presentation/home/WeatherHomeScreen.kt')
        self.assertIn('if (viewModel.nextLoad(refreshMinutes) == 0L) viewModel.keepFresh()', home)
        self.assertIn('if(left>0L)delay(left) else viewModel.refreshWarnings()', home)
        self.assertIn('LaunchedEffect(rainBeat) {if(rainBeat>0)viewModel.checkRain()}', home)
        vm = read('presentation/home/WeatherViewModel.kt')
        self.assertIn('fun keepFresh() { load(true, quiet = true) }', vm)

    def test_the_sky_follows_the_rain_both_ways_and_does_not_flicker(self):
        vm = read('presentation/home/WeatherViewModel.kt')
        self.assertIn('RainNow.applyTo(result.value, seen)', vm)
        self.assertIn('if (now == state.weather) return@launch', vm)

    def test_what_is_live_is_quicker(self):
        page = read('alerts/LiveNoticesPage.kt')
        self.assertIn('now - last !in 0 until (if (about) DataPace.RAIN else DataPace.OFFICIAL) * DataPace.MINUTE', page)
        self.assertIn('delay(DataPace.OFFICIAL * DataPace.MINUTE); beat++', page)
        self.assertIn('DataPace.OFFICIAL*60_000L', read('earthquake/SeismicPrimaryTab.kt'))
        self.assertIn('delay(300000);attempt++', read('radar/NativeRadarViewer.kt'))

    def test_the_time_that_is_shown_is_that_of_the_measurement(self):
        self.assertIn('更新於 ${hm.format(weather.observedAt)}', read('insights/WeatherInsightsPage.kt'))
        self.assertIn('.format(w.observedAt.atZone(zone))', read('life/DisasterModeScreen.kt'))


class WithTheAppClosed(unittest.TestCase):
    def test_one_look_serves_rain_warnings_reports_and_widgets(self):
        watch = read('comfort/RainWatch.kt')
        for part in ('CwaAlertWorker.check(c)', 'EarthquakeReportWorker.check(c)', 'WeatherWidgetWorker.look(c, asked = false)', 'setAndAllowWhileIdle', 'DataPace.next('):
            self.assertIn(part, watch)
        self.assertIn('finally { RainWatch.rest(ctx) }', read('comfort/ComfortServices.kt'))

    def test_the_jobs_every_fifteen_minutes_only_fill_in(self):
        for path, what in (('alerts/CwaAlertWorker.kt', '"warnings", 8'), ('earthquake/EarthquakeReportWorker.kt', '"reports", 8'), ('widgets/WidgetSync.kt', '"widgets",WidgetSync.rest(')):
            self.assertIn(what, read(path), path)
        self.assertIn('RainNow.seen(', read('widgets/WidgetSync.kt'))


class Thrift(unittest.TestCase):
    """Three times as often, and yet less mobile data and fewer questions to the services."""

    def test_only_what_changes_is_loaded(self):
        cwa = read('data/remote/CwaForecastProvider.kt')
        self.assertIn('fetch(town.dataset,town.name,authorization,keep=HOUR)', cwa)
        self.assertIn('keep=3*HOUR)', cwa)
        self.assertIn('kept=kept', read('AppContainer.kt'))
        self.assertIn('stations.read(p)', read('data/remote/CwaSurfaceObservations.kt'))
        self.assertIn('thrifty = RainWatch.paid(ctx)', read('comfort/ComfortServices.kt'))
        self.assertIn('3_600_000L }?.third', read('life/LifeServices.kt'))

    def test_the_key_is_never_written_down(self):
        kept = read('data/remote/KeptAnswers.kt')
        self.assertIn('MessageDigest.getInstance("SHA-1")', kept)
        self.assertIn('kept.text("cwa $dataset $town"', read('data/remote/CwaForecastProvider.kt'))

    def test_where_the_phone_is_is_not_asked_three_times_as_often(self):
        self.assertIn('WidgetSync.minutes(ctx).coerceAtLeast(30)', read('widgets/WidgetLocation.kt'))

    def test_by_tests_that_run(self):
        for path in ('data/DataPaceTest.kt', 'data/remote/CwaFileTest.kt', 'data/remote/KeptAnswersTest.kt'):
            self.assertGreaterEqual((TEST / path).read_text(encoding='utf-8').count('@Test'), 2, path)


if __name__ == '__main__':
    unittest.main()

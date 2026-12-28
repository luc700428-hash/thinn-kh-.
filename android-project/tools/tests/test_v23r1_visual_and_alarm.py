"""Structural regression tests. Compiled Android & device tests are separate gates."""
from pathlib import Path
import unittest

ROOT=Path(__file__).resolve().parents[2]
JAVA=ROOT/'app/src/main/java/io/atmos/weather'

class VisualAlarmTyphoonV23R1(unittest.TestCase):
    def test_alarm_ringtone_selection_persists_and_plays(self):
        editor=(JAVA/'alarm/WeatherAlarmPage.kt').read_text()
        alarm=(JAVA/'alarm/WeatherAlarm.kt').read_text()
        ring=(JAVA/'alarm/WeatherAlarmRingActivity.kt').read_text()
        audio=(JAVA/'alarm/WeatherAlarmAudioService.kt').read_text()
        design=(JAVA/'alarm/R10AlarmDesign.kt').read_text()
        for token in ('R10RingtonePicker','R10AlarmTones.resource','R10AlarmEditor','onChoose'):
            self.assertIn(token,design)
        self.assertIn('R10AlarmEditor(initial=editing',editor)
        self.assertIn('put("ringtoneUri"',alarm)
        self.assertIn('alarm.ringtoneUri',audio)
        self.assertIn('detectHorizontalDragGestures',ring)
        self.assertIn('滑動來停止',ring)
        self.assertIn('無法滑動？輕觸這裡停止鬧鐘',ring)
    def test_warning_advice_checks_temperature(self):
        advice=(JAVA/'domain/model/WeatherAdviceEngine.kt').read_text()
        self.assertIn('weather.temperatureC <= 6.0',advice)
        self.assertIn('it.temperatureC <= 3.0',advice)
    def test_projection_is_isotropic_and_islands_included(self):
        geo=(JAVA/'earthquake/SeismicGeo.kt').read_text()
        screen=(JAVA/'earthquake/SeismicLiveMapPage.kt').read_text()
        for token in ('kmPerPixel','screenX','screenY','smallerIslands'):
            self.assertIn(token,geo)
        self.assertIn('SeismicGeo.screenX(',screen)
        self.assertIn('SeismicGeo.screenY(',screen)
        self.assertIn('SeismicGeo.kmPerPixel(',screen)
        self.assertNotIn('SeismicGeo.x(',screen)
        self.assertNotIn('SeismicGeo.y(',screen)
        summary=(JAVA/'earthquake/SeismicObservationSummary.kt').read_text()
        self.assertNotIn('TextOverflow.Ellipsis',summary)
    def test_weather_metric_tiles_share_adaptive_height(self):
        ui=(JAVA/'presentation/home/WeatherGauges.kt').read_text()
        tiles=(JAVA/'presentation/home/HomeTiles.kt').read_text()
        self.assertIn('HomeTileRow {',ui)
        self.assertIn('height(IntrinsicSize.Min)',tiles)
    def test_typhoon_discoverable_from_weather(self):
        home=(JAVA/'presentation/home/WeatherHomeScreen.kt').read_text()
        self.assertIn('"typhoon"->typhoonPageOpen=true',home)
        self.assertIn('"颱風動向"',(JAVA/'melt/MeltHome.kt').read_text())
        self.assertIn('state.cwaWarnings.filter',home)

if __name__=='__main__':unittest.main()

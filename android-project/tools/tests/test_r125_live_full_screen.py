import unittest
from pathlib import Path
SRC=Path(__file__).resolve().parents[2]/'app/src/main/java/io/atmos/weather'

class LiveNoticesFullScreenOverTheWeatherSky(unittest.TestCase):
 def test_page_draws_behind_the_status_bar(self):
  p=(SRC/'alerts/LiveNoticesPage.kt').read_text()
  self.assertIn('decorFitsSystemWindows = false),\n        edgeToEdge = true)',p)
  w=(SRC/'ui/WorkspacePagePresentation.kt').read_text()
  self.assertIn('if(LocalWorkspaceLayout.current.tablet||edgeToEdge)Modifier else Modifier.statusBarsPadding()',w)
 def test_page_uses_the_weather_pages_own_scene(self):
  p=(SRC/'alerts/LiveNoticesPage.kt').read_text()
  self.assertIn('io.atmos.weather.presentation.home.WeatherSceneBackground(scene',p)
  self.assertIn('scene = snapshot, onClose = onClose',p)
  h=(SRC/'presentation/home/WeatherHomeScreen.kt').read_text()
  body=h.split('internal fun WeatherSceneBackground(',1)[1].split('/** Only the isolated sky layer',1)[0]
  for s in ['WeatherSkyPalette.create(','WeatherPhysicsStyle.forScene(scene)','io.atmos.weather.ui.RainCollisionScene(','SkyEffects(snapshot.condition']:
   self.assertIn(s,body)
 def test_rain_that_is_falling_reads_as_raining(self):
  n=(SRC/'alerts/LiveNotices.kt').read_text()
  self.assertIn('val start = if (o.rainingNow) now.minusSeconds(15 * 60) else',n)
if __name__=='__main__':unittest.main()

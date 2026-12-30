"""r175: nothing about an earthquake is made up; the rings, the countdown and the grades come from tested calculations."""
import pathlib, unittest
APP = pathlib.Path(__file__).resolve().parents[2] / 'app/src/main'
QUAKE = APP / 'java/io/atmos/weather/earthquake'
def src(n): return (QUAKE / n).read_text()

class RealNumbers(unittest.TestCase):
    def test_rings_and_countdown_ask_one_table(self):
        self.assertIn('TaiwanWaves.reach(', src('SeismicWavePhysics.kt')); self.assertNotIn('surface(6.0)', src('SeismicWavePhysics.kt'))
        self.assertIn('TaiwanWaves.s(depth,distance', src('SeismicLocalPrediction.kt')); self.assertIn('TaiwanWaves.reach(', src('SeismicWarningOverlay.kt'))
        for f in ('SeismicEewBanner.kt', 'SeismicLiveEewDetails.kt'): self.assertIn('TaiwanWaves.s(', src(f))
    def test_every_warning_is_timed_by_the_right_clock(self):
        for f in ('ExpTechSeismicService.kt', 'SeismicAlertDelivery.kt', 'SeismicWarningOverlay.kt', 'SeismicLocalPrediction.kt', 'ExpTechRealtimeModels.kt', 'SeismicAlertNotifier.kt', 'SeismicPopup.kt', 'SeismicSpeech.kt'):
            self.assertNotIn('System.currentTimeMillis()', src(f), f)
        self.assertIn('SeismicClock.keep()', src('ExpTechSeismicService.kt'))
    def test_drills_use_the_calculation_of_a_warning(self):
        s = src('SeismicSimulation.kt'); self.assertNotIn('to "4", "宜蘭縣"', s); self.assertIn('ShakingModel.Quake.of(m,depthKm,lat,lon)', s)
    def test_the_past_is_part_of_the_app(self):
        self.assertGreater((APP / 'resources/seismic/past.bin').stat().st_size, 60000); self.assertIn('getResourceAsStream("/seismic/past.bin")', src('ShakingModel.kt'))
    def test_calculated_and_measured_are_told_apart(self):
        o = src('SeismicWarningOverlay.kt')
        for w in ('"推算震度" else "預估震度"', '"推算最大"', '縣市震度推算', '測站實測'): self.assertIn(w, o)
    def test_the_family_gets_a_picture(self):
        s = src('SafeCard.kt'); self.assertIn('image/png', s); self.assertIn('EXTRA_STREAM', s); self.assertIn('SafeCard.intent(ctx, SafeCard.of(incident))', src('SeismicCare.kt'))
        self.assertIn('android:name=".earthquake.SafeCardActivity" android:exported="false"', (APP / 'AndroidManifest.xml').read_text())
if __name__ == '__main__': unittest.main()

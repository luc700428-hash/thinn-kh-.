"""R6 source-level invariants. NOT Android/JVM/physical-device validation."""
from pathlib import Path
import unittest
ROOT=Path(__file__).resolve().parents[2]
APP=ROOT/'app/src/main/java/io/atmos/weather'
def src(path):return (APP/path).read_text()

class SeismicR6Tests(unittest.TestCase):
    def test_urgent_ui_no_old_verbose_disclaimers(self):
        ui=src('earthquake/SeismicWarningOverlay.kt')
        self.assertNotIn('僅在前景收到有效來源資料時顯示',ui)
        self.assertNotIn('震波到達倒數：缺少可驗證資料',ui)
        self.assertIn('if(replay)"歷史地震演練" else "緊急地震速報"',ui)
        self.assertIn('${incident.source} · 第 ${incident.serial} 報',ui)
    def test_only_real_source_intensities(self):
        source=src('earthquake/SeismicWarningCounties.kt')
        self.assertIn('SeismicWavePhysics.intensityLabel(values[county])',source)
        self.assertIn('allFromProvider',source)
        self.assertNotIn('epicentralKm(',source)
        ui=src('earthquake/SeismicWarningOverlay.kt')
        self.assertIn('prediction.intensityReason',ui)
        self.assertIn('待來源提供',src('earthquake/SeismicLocalPrediction.kt'))
    def test_map_p_s_is_not_a_fake_countdown(self):
        ui=src('earthquake/SeismicWarningOverlay.kt')
        map_ui=src('earthquake/SeismicWarningMap.kt')
        self.assertIn('SeismicWavePhysics.wavefront(',map_ui)
        self.assertIn('main.scale/111.2',map_ui)
        self.assertIn('arrivalAtMsByCounty',ui)
        self.assertIn('rememberDisplayWallClock',ui)
        self.assertIn('withFrameNanos',src('ui/DisplayFrameClock.kt'))
        self.assertIn('非到達預測',map_ui)
    def test_alarm_bounded_stops_on_dismiss(self):
        service=src('earthquake/SeismicContinuousWarning.kt')
        self.assertIn('postDelayed(timeout,35_000L)',service)
        self.assertIn('SeismicAlertPolicy.soundEnabled',service)
        self.assertIn('SeismicCriticalMode.route(ctx,scenario)',service)
        self.assertIn('ExpTechRealtimeParser.isFresh(incident)',service)
        bridge=src('earthquake/SeismicCriticalMode.kt')
        for term in ('ringerMode','getStreamVolume(AudioManager.STREAM_NOTIFICATION)',
                     'currentInterruptionFilter','AudioAttributes.USAGE_NOTIFICATION_EVENT','AudioAttributes.USAGE_ALARM'):
            self.assertIn(term,bridge)
        policy=src('earthquake/SeismicCriticalAudioPolicy.kt')
        for term in ('SeismicInterruption.NONE','notificationVolume>0','alarmVolume>0','filter==SeismicInterruption.PRIORITY'):
            self.assertIn(term,policy)
        ui=src('earthquake/SeismicWarningOverlay.kt')
        self.assertIn('if(!replay && !simulation && SeismicAlertDelivery.active.value==null) SeismicContinuousWarning.stop()',ui)
        self.assertIn('SeismicContinuousWarning.stop()',src('earthquake/SeismicAlertDelivery.kt'))
        self.assertIn('if(!replay && !simulation) SeismicContinuousWarning.start(context,incident)',ui)
    def test_notification_triggers_tone(self):
        self.assertIn('SeismicAlertNotifier.deliver(this,quake,scenario)',src('earthquake/ExpTechSeismicService.kt'))
        self.assertIn('SeismicContinuousWarning.start(ctx,e,scenario)',src('earthquake/SeismicAlertNotifier.kt'))
    def test_earthquake_report_banner_sources(self):
        home=src('presentation/home/WeatherHomeScreen.kt')
        self.assertIn('if (quake.sourceOfficial) "中央氣象署震後報告" else "震後報告"',src('melt/MeltHome.kt'))
        self.assertIn('RecentEarthquakeNoticeStore.current(context)',home)
        self.assertIn('RecentEarthquakeNoticeStore.dismiss(context,r.id)',home)
    def test_report_persists_only_verified_new_event(self):
        worker=src('earthquake/EarthquakeReportWorker.kt')
        self.assertIn('RecentEarthquakeNoticeStore.save(ctx,latest,isOfficial)',worker)
        cache=src('earthquake/RecentEarthquakeNotice.kt')
        self.assertIn('MAX_AGE_MS=30*60*1000L',cache)
        self.assertIn('report.origin.toEpochMilli()',cache)
    def test_no_copied_dpip_sources(self):
        src_java=str(APP)
        self.assertTrue((APP/'earthquake/SeismicWarningOverlay.kt').is_file())
        self.assertNotIn('com.expt.eew',src_java)
    def test_replay_is_not_current_quake(self):
        warning=src('earthquake/SeismicWarningOverlay.kt')
        self.assertIn('過去事件回放 · 非即時警報',warning)
        self.assertIn('if(!replay && !simulation)',warning)
    def test_native_eew_title(self):
        self.assertIn('收到地震預警 · 第三方來源',src('earthquake/SeismicLiveEewDetails.kt'))
if __name__=='__main__':unittest.main()

"""Regression safety for NEXT integrated source; not a device certification."""
import json
from pathlib import Path
import unittest

ROOT=Path(__file__).resolve().parents[2]
HOME=ROOT/'app/src/main/java/io/atmos/weather/presentation/home/WeatherHomeScreen.kt'
GATE=ROOT/'tools/next_release_gate.json'

class NextIntegratedSafety(unittest.TestCase):
    def test_neutral_typhoon_entry_and_verified_only_alert(self):
        s=HOME.read_text(encoding='utf-8')
        # r19: the typhoon card appears only while a storm is relevant; no permanent neutral entry.
        self.assertNotIn('NEXT_INTEGRATED_TYPOON_NEUTRAL_ENTRY',s)
        self.assertNotIn('目前未顯示臺灣相關有效颱風警報',s)
        # r166: one card for everything that warns; the storm is on it only while it is relevant.
        self.assertIn('melt.Alarms.gather(verifiedTyphoonWarning,',s)
        self.assertIn('approachingStorm.takeIf{officialStormActive}',s)
        self.assertIn('TaiwanStormRelevance.isMovingTowardTaiwan',s)

    def test_forecast_never_opens_a_modal_automatically(self):
        s=HOME.read_text(encoding='utf-8')
        self.assertIn('OfficialStormTimeline.parse(data)',s)
        self.assertNotIn('nextOfficialStormPrompt',s)
        self.assertNotIn('thinn_next_official_typhoon_sheet',s)
        self.assertIn('MainDetailLayer(typhoonPageOpen',s)
        self.assertIn('TyphoonDirection.zh(',(HOME.parents[2]/'typhoon/StormTimelineOverlay.kt').read_text(encoding='utf-8'))

    def test_rss_readability_and_no_technical_copy(self):
        s=HOME.read_text(encoding='utf-8')
        self.assertIn('it.summary.ifBlank',s)
        self.assertIn('WeatherCardPalettes.alert.brush',(HOME.parents[2]/'melt/MeltHome.kt').read_text(encoding='utf-8'))
        self.assertNotIn('近 24 小時官方 RSS 公告；是否仍有效請核對官方資訊',s)
        self.assertIn('LaunchedEffect(query)',(HOME.parents[2]/'ui/CitySearchSheet.kt').read_text())

    def test_manual_official_ota_does_not_falsely_verify_22_items(self):
        g=json.loads(GATE.read_text(encoding='utf-8'))
        self.assertEqual(len(g['requirements']),22)
        # Manifest is the authority. This test never writes or promotes status.
        self.assertIn('verified_full_release',g)
        tool=(ROOT/'tools/verify_next_release_gate.py').read_text(encoding='utf-8')
        self.assertIn("x.get('status')!='verified'",tool)
        self.assertIn('verified_full_release',tool)
        workflow=(ROOT.parent/'.github/workflows/build-apk.yml').read_text(encoding='utf-8')
        self.assertNotIn('NEXT complete feature acceptance gate',workflow)
        self.assertIn('verify_next_release_gate.py',workflow)
        self.assertIn('if: inputs.publish_release == true',workflow)
        self.assertIn('Publish the Google Play App Bundle as a GitHub Release',workflow)
        self.assertIn("github.event_name == 'workflow_dispatch'",workflow)
        self.assertIn("if: env.SIGN_READY == 'true'",workflow.split(
            'Sign and verify the Google Play App Bundle',1)[1].split('run:',1)[0])

    def test_signed_ota_checks_still_mandatory(self):
        workflow=(ROOT.parent/'.github/workflows/build-apk.yml').read_text(encoding='utf-8')
        # Google Play is the only release channel: the signed bundle is checked before it is published.
        for t in ('Sign and verify the Google Play App Bundle', 'jarsigner -verify thinn-khi-play.aab',
                  'Verify tracked Android source', 'Play bundle still asks to install packages',
                  'Publish the Google Play App Bundle as a GitHub Release','embedded-build-source-proof.json'):
            self.assertIn(t,workflow)

if __name__=='__main__':unittest.main()


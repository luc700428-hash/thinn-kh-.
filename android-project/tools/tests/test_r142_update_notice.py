"""r142: users of the Play build never got a "new version" notice; it now reads the release feed too and says when the app was updated."""
import re
import unittest
import zlib
from pathlib import Path
ROOT = Path(__file__).resolve().parents[2]
UPD = ROOT / 'app/src/main/java/io/atmos/weather/update'
I18N = ROOT / 'app/src/main/assets/i18n'
LANGS = ('en', 'de', 'es', 'fr', 'id', 'ja', 'ko', 'ms', 'pt', 'th', 'vi', 'zh-CN')


def key(s):
    return '%08x' % zlib.crc32(s.encode())


class UpdateNotice(unittest.TestCase):
    def setUp(self):
        self.worker = (UPD / 'UpdateCheckWorker.kt').read_text(encoding='utf-8')
        self.notice = (UPD / 'UpdatedNotice.kt').read_text(encoding='utf-8')

    def test_play_build_announces_only_what_play_offers(self):
        play = self.worker.split('if (io.atmos.weather.BuildConfig.THINN_PLAY_STORE) {', 1)[1].split('} else (try', 1)[0]
        self.assertIn('val offered=PlayUpdates.availableVersion(ctx)', play)
        self.assertIn('chase(ctx,target,', play)
        self.assertIn('return Result.success()', play)
        self.assertNotIn('playListing', self.worker)
        self.assertNotIn('FEED_GRACE', self.worker)

    def test_chase_looks_again_every_15_minutes_for_a_day(self):
        self.assertIn('CHASE_STEP_MIN=15L', self.worker)
        self.assertIn('CHASE_MS=24*60*60*1000L', self.worker)
        self.assertIn('"thinn_update_chase"', self.worker)
        self.assertIn('if (fromChase) androidx.work.ExistingWorkPolicy.APPEND_OR_REPLACE else androidx.work.ExistingWorkPolicy.KEEP', self.worker)
        self.assertIn('.setInitialDelay(3,TimeUnit.SECONDS)', self.worker)

    def test_release_push_starts_a_check_and_shows_nothing_itself(self):
        svc = (ROOT / 'app/src/main/java/io/atmos/weather/push/ThinnFirebaseMessagingService.kt').read_text(encoding='utf-8')
        handler = svc.split('override fun onMessageReceived', 1)[1]
        self.assertLess(handler.index('UpdatePushTopic.KIND'), handler.index('SeismicPushRegistration.optedIn(this)'))
        self.assertIn('UpdateCheckWorker.checkNow(applicationContext,message.data["version"])', handler)
        topic = (ROOT / 'app/src/main/java/io/atmos/weather/push/UpdatePushTopic.kt').read_text(encoding='utf-8')
        self.assertIn('TOPIC = "thinn_updates_v1"', topic)
        self.assertIn('io.atmos.weather.push.UpdatePushTopic.follow(context,true)', self.worker)
        self.assertIn('io.atmos.weather.push.UpdatePushTopic.follow(context,false)', self.worker)
        self.assertIn('SeismicPushRegistration.init(this)', (ROOT / 'app/src/main/java/io/atmos/weather/ThinnApplication.kt').read_text(encoding='utf-8'))

    def test_release_workflow_sends_the_push(self):
        import subprocess, sys, os, tempfile
        w = (ROOT.parent / '.github/workflows/build-apk.yml').read_text(encoding='utf-8')
        step = w.split('Tell installed apps a new version is out (Firebase push)', 1)[1]
        self.assertIn("inputs.publish_release == true", step.split('run:', 1)[0])
        self.assertIn('secrets.FIREBASE_SERVICE_ACCOUNT_JSON', step)
        self.assertLess(w.index('gh release create "v$version"'), w.index('Tell installed apps a new version is out'))
        sys.path.insert(0, str(ROOT / 'tools'))
        import send_update_push as push
        m = push.message('26.0.450')['message']
        self.assertEqual({'kind': 'APP_UPDATE', 'version': '26.0.450'}, m['data'])
        self.assertEqual('thinn_updates_v1', m['topic'])
        with self.assertRaises(ValueError):
            push.message('26.0.450; rm')
        with tempfile.TemporaryDirectory() as d:
            env = {k: v for k, v in os.environ.items() if k not in ('FIREBASE_SERVICE_ACCOUNT_JSON',)}
            env['GITHUB_STEP_SUMMARY'] = os.path.join(d, 's.md')
            r = subprocess.run([sys.executable, str(ROOT / 'tools/send_update_push.py'), '26.0.450'], env=env, capture_output=True, text=True)
            self.assertEqual(0, r.returncode)
            self.assertIn('沒有送出', open(env['GITHUB_STEP_SUMMARY'], encoding='utf-8').read())

    def test_the_hourly_check_and_loud_channel_stay(self):
        self.assertIn('PeriodicWorkRequestBuilder<UpdateCheckWorker>(1,TimeUnit.HOURS)', self.worker)
        self.assertIn('.setPriority(NotificationCompat.PRIORITY_HIGH)', self.worker)
        self.assertIn('last_update_notified', self.worker)

    def test_updated_notice_runs_after_an_update(self):
        manifest = (ROOT / 'app/src/main/AndroidManifest.xml').read_text(encoding='utf-8')
        block = manifest.split('.update.UpdatedNoticeReceiver', 1)[1].split('</receiver>', 1)[0]
        self.assertIn('android.intent.action.MY_PACKAGE_REPLACED', block)
        self.assertIn('android:exported="false"', manifest.split('.update.UpdatedNoticeReceiver', 1)[1][:40])
        self.assertIn('Intent.ACTION_MY_PACKAGE_REPLACED', self.notice)
        self.assertIn('cancel(752)', self.notice)
        self.assertIn('"last_updated_notified"', self.notice)
        self.assertIn('PermissionGuide.canNotify(ctx)', self.notice)
        self.assertIn('check_updates_automatically', self.notice)

    def test_new_words_are_translated(self):
        for text in ('點這裡看這次更新了哪些內容', 'thinn-khì 已更新到 {0}'):
            for lang in LANGS:
                rows = dict(l.split('\t', 1) for l in (I18N / f'{lang}.tsv').read_text(encoding='utf-8').splitlines() if l)
                self.assertIn(key(text), rows, f'{lang}: {text}')
                if lang not in ('zh-CN', 'ja'):
                    self.assertFalse(re.search(r'[一-鿿]', rows[key(text)]), f'{lang}: {text}')
        self.assertIn('\tthinn-khì 已更新到 {0}', (I18N / 'templates.tsv').read_text(encoding='utf-8'))

    def test_tables_stay_sorted(self):
        for lang in LANGS + ('templates',):
            keys = [l.split('\t', 1)[0] for l in (I18N / f'{lang}.tsv').read_text(encoding='utf-8').splitlines() if l]
            self.assertEqual(keys, sorted(keys), lang)
            self.assertEqual(len(keys), len(set(keys)), lang)


class HighRefreshWindowAgreement(unittest.TestCase):
    """r141 CI: on Android 15 the window asked for the fallback top rate while the views asked for 60."""
    def test_views_and_window_ask_for_the_same_rate(self):
        h = (ROOT / 'app/src/main/java/io/atmos/weather/ui/HighRefreshWindow.kt').read_text(encoding='utf-8')
        self.assertIn('fun topHz(view:View):Float = topMode(view)?.hz ?: RefreshRatePolicy.FALLBACK_HZ', h)
        self.assertIn('val hz=chosen?.hz?:RefreshRatePolicy.FALLBACK_HZ', h)
        self.assertIn('requestViews(view,chosen?.hz?:topHz(view))', h)

    def test_motion_vote_is_always_given_back_in_the_test(self):
        t = (ROOT / 'app/src/test/java/io/atmos/weather/ui/HighRefreshWindowTest.kt').read_text(encoding='utf-8')
        self.assertIn('} finally { HighRefreshWindow.motion(root,false) }', t)

    def test_every_shard_runs_to_the_end(self):
        w = (ROOT.parent / '.github/workflows/build-apk.yml').read_text(encoding='utf-8')
        self.assertIn('fail-fast: false', w)
        self.assertNotIn('fail-fast: true', w)


if __name__ == '__main__':
    unittest.main()

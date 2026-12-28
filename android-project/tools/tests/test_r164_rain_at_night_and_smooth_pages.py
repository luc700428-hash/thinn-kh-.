"""r164 / 26.1.015: rain at night is told, 勿擾 keeps nothing quiet, a silent phone still shows every notice, and pages travel as one finished picture."""
import re
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
MAIN = ROOT / 'app/src/main/java'
JAVA = MAIN / 'io/atmos/weather'


def read(p):
    return (JAVA / p).read_text(encoding='utf-8')


def code(text):
    """Without comments."""
    return re.sub(r'(?m)//.*$', '', re.sub(r'/\*.*?\*/', '', text, flags=re.S))


class RainAtNight(unittest.TestCase):
    def test_quiet_hours_are_only_for_who_set_them(self):
        t = read('comfort/ComfortServices.kt')
        self.assertIn('it.getBoolean("quiet_on", it.contains("quiet_from_h") || it.contains("quiet_to_h"))', t)
        self.assertNotIn('getBoolean("quiet_on", true)', t)

    def test_two_gauges_next_door_are_believed(self):
        now, gauges = read('comfort/RainNow.kt'), read('comfort/RainGauges.kt')
        self.assertIn('const val SURE_MEASURED = .35', now)
        self.assertIn('if (p[0] >= SURE || measured)', now)
        self.assertIn('fun agree(gauges: List<Gauge>', gauges)
        for name in ('sanxing-radar.gz', 'sanxing-gauges.csv.gz'):
            self.assertTrue((ROOT / 'app/src/test/resources/rain' / name).is_file(), name)

    def test_the_rain_clock_goes_to_the_minute_and_starts_again_after_an_update(self):
        t = read('comfort/RainWatch.kt')
        self.assertIn('if (clock.canScheduleExactAlarms()) clock.setExactAndAllowWhileIdle(', t)
        # 26.1.016: on mobile data a picture is skipped only when the last one was empty for 160 km around.
        self.assertIn('!prefs(c).getBoolean("glance_far", true)) return false', t)
        self.assertIn('ACTION_MY_PACKAGE_REPLACED', read('briefing/WeatherBriefingScheduler.kt'))
        self.assertIn('android.intent.action.MY_PACKAGE_REPLACED', (ROOT / 'app/src/main/AndroidManifest.xml').read_text(encoding='utf-8'))

    def test_every_word_about_rain_comes_down_over_the_screen(self):
        t = read('comfort/ComfortServices.kt')
        rain = t[t.index('RainWatch.near = '):t.index('return if (dry) Rain.DRY else Rain.UNKNOWN')]
        self.assertEqual(4, rain.count('ThinnNotificationChannels.Type.RAIN, text'))
        self.assertNotIn('Type.SMART', rain)
        self.assertIn('ThinnNotificationChannels.Type.RAIN', read('notifications/IslandEventPublisher.kt'))


class DoNotDisturb(unittest.TestCase):
    def test_nothing_decides_by_ringer_or_filter_whether_a_notice_is_shown(self):
        """The owner, 2026-12-27: 「靜音就不要響」「但是要有訊息」."""
        for f in ['notifications/WeatherNotificationDispatcher.kt', 'notifications/IslandEventPublisher.kt', 'notifications/RichNotification.kt',
                  'comfort/ComfortServices.kt', 'comfort/RainWatch.kt', 'life/RuleActions.kt', 'update/UpdateReminderWorker.kt', 'earthquake/SeismicCare.kt',
                  'briefing/WeatherBriefingScheduler.kt', 'alerts/CwaAlertWorker.kt']:
            self.assertNotRegex(code(read(f)), r'ringerMode|InterruptionFilter|DoNotDisturb\.(on|silenced|ringer)\(', f)

    def test_the_ringer_is_asked_in_one_place(self):
        """While 勿擾 is on Android reports a silent ringer; only DoNotDisturb knows the real one."""
        # The weather alarm and the earthquake warnings go their own ways and stay as they were.
        own = {'notifications/DoNotDisturb.kt', 'earthquake/SeismicCriticalMode.kt'}
        asks = {str(f.relative_to(JAVA)) for f in JAVA.rglob('*.kt') if re.search(r'\bringerMode\s*(==|!=)|==\s*\w+\.ringerMode', code(f.read_text(encoding='utf-8')))}
        self.assertLessEqual(asks, own, asks - own)
        for f in ['audio/WeatherAudio.kt', 'festival/FestivalSound.kt', 'ui/AppIntro.kt', 'widgets/game/BuddyMusic.kt', 'earthquake/SeismicTrainingVoice.kt', 'earthquake/SeismicExperience.kt']:
            self.assertIn('DoNotDisturb.silenced(', read(f), f)

    def test_channels_are_let_through_but_for_the_alarm_and_the_warnings(self):
        t = read('notifications/DoNotDisturb.kt')
        self.assertIn('c.setBypassDnd(true)', t)
        self.assertIn('!id.startsWith("thinn_eq_eew_") && !id.startsWith("thinn_weather_alarm_")', t)
        self.assertIn('"thinn_weather_alarm_', read('alarm/WeatherAlarmAudioService.kt'))
        self.assertIn('DoNotDisturb.letThrough(', read('notifications/WeatherNotificationDispatcher.kt'))

    def test_the_exception_can_be_given_where_quiet_hours_are_set(self):
        t = read('alerts/LiveNoticeSettings.kt')
        self.assertIn('手機開勿擾時也要響', t)
        self.assertIn('DoNotDisturb.granted(', t)


class PagesAsOnePicture(unittest.TestCase):
    """「跳出視窗的一鏡到底動畫沒有高刷的感覺」: glass on a page read, blurred and bent the home page anew for every frame of its way."""

    def test_glass_on_a_travelling_page_is_not_drawn_again(self):
        node = (MAIN / 'com/kyant/backdrop/DrawBackdropModifier.kt').read_text(encoding='utf-8')
        self.assertIn('val now = backdrop.placeOf(coordinates)', node)
        self.assertRegex(node, r'if \(now == null \|\| now != place \|\|')
        self.assertIn('if (node.backdrop != backdrop) node.place = null', node)
        t = read('ui/ThinnBackdrop.kt')
        self.assertIn('drawBackdrop(backdrop=source.onPage(LocalPageAnchor.current)', t)
        self.assertIn('(page?.inRoot(it)?:it.positionInRoot()).y', t)
        for f in ('ui/FluidPage.kt', 'ui/MainDetailLayer.kt'):
            s = read(f)
            self.assertIn('LocalPageAnchor provides anchor', s, f)
            self.assertIn('anchor.rest=it', s, f)
            # Measured inside the layer that travels, never outside it.
            self.assertGreater(s.index('anchor.page=it'), s.index('graphicsLayer{wear('), f)

    def test_a_page_sets_out_when_its_first_picture_is_done(self):
        page = read('ui/FluidPage.kt')
        self.assertIn('registerFrameCommitCallback', page)
        self.assertLess(page.index('view.awaitPicture()'), page.index('shot.travel.go(true)'))
        self.assertIn('view.awaitPicture()', read('ui/MainDetailLayer.kt'))
        self.assertIn('b.prepareToDraw()', page)
        self.assertIn('it.setLayout(WindowManager.LayoutParams.MATCH_PARENT,WindowManager.LayoutParams.MATCH_PARENT)', read('ui/HighRefreshWindow.kt'))

    def test_what_moves_around_it_rests_and_nothing_leaps(self):
        frames, motion = read('ui/DecorFrames.kt'), read('ui/FluidMotion.kt')
        self.assertIn('if (DecorFrames.atRest) continue', frames)
        self.assertIn('finally {wake()}', motion)
        # Every loop that rests begins in the same time.
        for f in ('ui/TkPrecipitationCardLens.kt', 'ui/RainCollisionScene.kt', 'ui/PointStage.kt'):
            self.assertIn('decorFrame()', read(f), f)
        for f in ('presentation/home/RainParticles.kt', 'presentation/home/WeatherSurface.kt', 'presentation/home/HomeMeteors.kt'):
            self.assertNotIn('System.nanoTime()', read(f), f)

    def test_a_countdown_never_rests(self):
        clock = read('ui/DisplayFrameClock.kt')
        self.assertIn('awaitClockFrame(last', clock)
        self.assertNotIn('awaitDecorFrame', clock)
        body = read('ui/DecorFrames.kt').split('internal suspend fun awaitClockFrame', 1)[1].split('\n}\n', 1)[0]
        self.assertNotIn('atRest', body)

    def test_the_page_itself_still_makes_the_whole_way(self):
        motion = read('ui/FluidMotion.kt')
        for spring in ('opening=Springs(s(1f,300f),s(.80f,190f))', 'closing=Springs(s(.86f,215f,.0012f),s(.84f,265f,.0012f))'):
            self.assertIn(spring, motion)
        self.assertIn('const val BOW=.30f', motion)


class Words(unittest.TestCase):
    def test_the_release_notes_say_so_in_both_places(self):
        a = (ROOT / 'app/src/main/assets/current_release_notes.md').read_text(encoding='utf-8')
        self.assertEqual(a, (ROOT / 'tools/stable_maintenance_notes.md').read_text(encoding='utf-8'))
        for line in ('- 修正半夜下大雨沒有通知，\n', '  勿擾時通知與音效照樣響，\n', '  跳出視窗的動畫更滑順，\n', '  並且抓了幾隻臭蟲\n'):
            self.assertIn(line, a)

    def test_new_words_are_in_every_language(self):
        import zlib
        words = ['手機為靜音，演練不會發出聲音', '開啟勿擾時，所有通知仍會響', '手機開勿擾時也要響', '半夜下雨一樣通知，手機開勿擾也照樣響',
                 '修正半夜下大雨沒有通知', '勿擾時通知與音效照樣響', '跳出視窗的動畫更滑順', '降雨通知']
        files = [f for f in sorted((ROOT / 'app/src/main/assets/i18n').glob('*.tsv')) if f.stem not in ('templates', 'zh-HK-words')]
        self.assertEqual(13, len(files))
        for f in files:
            have = {l.split('\t')[0] for l in f.read_text(encoding='utf-8').splitlines()}
            for w in words:
                self.assertIn('%08x' % zlib.crc32(w.encode('utf-8')), have, f'{f.name}: {w}')


if __name__ == '__main__':
    unittest.main()

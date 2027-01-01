"""r142: tapping the widget buddy shows the hop and the reply again (the redraw came after the reaction ended)."""
import sys
import unittest
from pathlib import Path
SRC = Path(__file__).resolve().parents[2] / 'app/src/main/java/io/atmos/weather/widgets'


class BuddyPatShows(unittest.TestCase):
    def setUp(self):
        self.widget = (SRC / 'WeatherBuddyWidget.kt').read_text(encoding='utf-8')
        self.mood = (SRC / 'BuddyMood.kt').read_text(encoding='utf-8')

    def test_pat_redraw_is_expedited(self):
        redraw = self.widget.split('object BuddyPetRedraw', 1)[1].split('class BuddyPetRedrawWorker', 1)[0]
        self.assertIn('setExpedited(androidx.work.OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)', redraw)
        self.assertIn('BuddyPetRedrawWorker.PAT to true', redraw)

    def test_reaction_counts_from_when_it_is_shown(self):
        self.assertIn('SHOW_WITHIN_MS', self.mood)
        self.assertIn('react_shown', self.mood)
        worker = self.widget.split('class BuddyPetRedrawWorker', 1)[1]
        self.assertIn('BuddyMood.holdReaction(app)', worker)
        self.assertIn('BuddyMood.releaseReaction(app)', worker)
        self.assertIn('BuddyMood.reactionLeft(app)', worker)

    def test_tap_answers_at_once_in_place(self):
        receiver = self.widget.split('class BuddyPetReceiver', 1)[1].split('    private fun feel(', 1)[0]
        self.assertIn('BuddyPatInstant.show(app,intent,line,resting)', receiver)
        self.assertLess(receiver.index('BuddyPatInstant.show('), receiver.index('BuddyPetRedraw.schedule(app)'))
        instant = self.widget.split('internal object BuddyPatInstant', 1)[1].split('\n}\n', 1)[0]
        self.assertIn('partiallyUpdateAppWidget', instant)
        self.assertIn('runCatching{manager.partiallyUpdateAppWidget(id,views)}', instant)
        cards = (SRC / 'CardWidgets.kt').read_text(encoding='utf-8')
        self.assertIn('BuddyPatInstant.q3Pat(context, entry.reactions, place.w, motion, place.x, pic.buddyKind, widgetId, stand)', cards)

    def test_q3_variant_does_not_use_the_raw_end_time(self):
        cards = (SRC / 'CardWidgets.kt').read_text(encoding='utf-8')
        self.assertIn('BuddyMood.reactionSeed(context)', cards)


class FailedTestsShowAtTheEndOfTheLog(unittest.TestCase):
    """r142: the CI log ends with the names of the failed tests, so a screenshot of its end shows them."""

    def test_workflow_lists_failures_after_gradle(self):
        root = Path(__file__).resolve().parents[3]
        w = (root / '.github/workflows/build-apk.yml').read_text(encoding='utf-8')
        self.assertIn('|| { status=$?; python3 android-project/tools/list_failed_tests.py android-project/app/build/test-results/testDebugUnitTest; exit $status; }', w)

    def test_lister_names_class_test_and_reason(self):
        import subprocess, tempfile, os
        tools = Path(__file__).resolve().parents[1]
        with tempfile.TemporaryDirectory() as d:
            with open(os.path.join(d, 'TEST-x.xml'), 'w', encoding='utf-8') as f:
                f.write('<testsuite><testcase classname="io.atmos.weather.X.FooTest" name="bar">'
                        '<failure message="boom happened">trace</failure></testcase><testcase classname="a.B" name="ok"/></testsuite>')
            summary = os.path.join(d, 'summary.md')
            env = dict(os.environ, GITHUB_STEP_SUMMARY=summary)
            out = subprocess.run([sys.executable, str(tools / 'list_failed_tests.py'), d], capture_output=True, text=True, env=env).stdout
            page = open(summary, encoding='utf-8').read()
        self.assertIn('FooTest > bar FAILED: boom happened', out)
        self.assertIn('Failed tests (1)', out)
        self.assertIn('FooTest > bar FAILED: boom happened', page)


if __name__ == '__main__':
    unittest.main()

import json, subprocess, unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
RAW = ROOT / 'app/src/main/res/raw'
SRC = ROOT / 'app/src/main/java/io/atmos/weather/festival'
CLIPS = ['launch', 'boom', 'boom_small', 'crackle', 'firecracker', 'sleigh', 'carol', 'tick', 'chime', 'ghost', 'drum']


class FestivalEasterEggTests(unittest.TestCase):
    def test_every_sound_is_a_small_ogg(self):
        for c in CLIPS:
            data = (RAW / f'festival_{c}.ogg').read_bytes()
            self.assertTrue(data.startswith(b'OggS'), c)
            self.assertLess(len(data), 300_000, c)

    def test_every_festival_draws_something(self):
        overlay = (SRC / 'FestivalOverlay.kt').read_text()
        enum = (SRC / 'FestivalCalendar.kt').read_text()
        names = [l.strip().split('(')[0] for l in enum.split('enum class Festival')[1].split('}')[0].splitlines() if '("' in l]
        self.assertGreaterEqual(len(names), 18)
        for n in names:
            self.assertIn(f'Festival.{n}', overlay, n)

    def test_overlay_never_blocks_touches_or_runs_in_tests(self):
        overlay = (SRC / 'FestivalOverlay.kt').read_text()
        self.assertNotIn('pointerInput', overlay)
        self.assertNotIn('clickable', overlay)
        self.assertIn('FestivalDirector.disabled', overlay)
        self.assertIn('rememberAppleReduceMotion', overlay)

    def test_words_never_sit_on_a_card(self):
        # A card behind the greeting or countdown hid the weather and the page under it.
        overlay = (SRC / 'FestivalOverlay.kt').read_text()
        words = overlay.split('internal fun FestivalWords', 1)[1].split('private fun emojiFor', 1)[0]
        self.assertNotIn('.background(', words)
        self.assertNotIn('drawRect(Color(0xFF060814), alpha = minOf(1f, s / 1.5f, (show.seconds - s) / 2.5f).coerceIn(0f, 1f) * .55f)', overlay)

    def test_sounds_respect_silent_mode_and_setting(self):
        sound = (SRC / 'FestivalSound.kt').read_text()
        # Silent and vibrate keep it quiet; 勿擾 alone does not (26.1.015).
        self.assertIn('return !DoNotDisturb.silenced(ctx)', sound)
        self.assertIn('ringer(ctx) != AudioManager.RINGER_MODE_NORMAL', (SRC.parent / 'notifications/DoNotDisturb.kt').read_text())
        self.assertIn('festival_sound', sound)

    def test_names_never_misname_taiwan(self):
        for f in SRC.glob('*.kt'):
            text = f.read_text()
            self.assertNotIn('中國台灣', text)
            self.assertNotIn('中華台北', text)


if __name__ == '__main__':
    unittest.main()

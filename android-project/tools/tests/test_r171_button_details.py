"""r171: each project the user named gave the buttons one thing of its own; the question about rain is gone."""
import re
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
JAVA = ROOT / 'app/src/main/java/io/atmos/weather'


def read(p):
    return (JAVA / p).read_text(encoding='utf-8')


class ButtonDetails(unittest.TestCase):
    def test_every_project_is_named_beside_what_came_from_it(self):
        s = read('ui/ButtonMotion.kt')
        for name in ('affectui', 'Remotion', 'Motion (MIT)', 'Lottie', 'Anime.js', 'Motion Canvas', 'Manim', 'Two.js', 'Konva', 'TweenJS', 'Lume', 'Shifty', 'Ola'):
            self.assertIn(name, s)

    def test_the_parts_are_used_on_real_pages(self):
        src = {str(p.relative_to(JAVA)): p.read_text(encoding='utf-8') for p in JAVA.rglob('*.kt') if p.name != 'ButtonMotion.kt'}
        for part, least in (('MorphIcon(', 8), ('WordButton(', 10), ('DrawnCheck(', 1), ('busy', 4), ('inkWithFace(', 8), ('RollingText(', 1), ('AppleBadge(', 1), ('passingLight(', 1)):
            self.assertGreaterEqual(sum(part in s for s in src.values()), least, part)

    def test_a_button_at_work_cannot_be_pressed_twice(self):
        s = read('ui/GlassControls.kt')
        self.assertIn('val live=enabled&&!busy', s)
        self.assertIn('enabled=live,role=', s)

    def test_the_words_turn_with_the_face(self):
        s = read('ui/GlassChoiceGroup.kt')
        self.assertEqual(2, s.count('val ink=inkWithFace('))


class TheRainQuestionIsGone(unittest.TestCase):
    """先把這個移除: 你那裡現在有下雨嗎？ with 有下雨 / 沒下雨."""

    def test_no_page_asks_it(self):
        for p in JAVA.rglob('*.kt'):
            s = p.read_text(encoding='utf-8')
            for gone in ('你那裡現在有下雨嗎', 'reportRain', '"有下雨"', 'rain-yes'):
                self.assertNotIn(gone, s, p.name)


if __name__ == '__main__':
    unittest.main()

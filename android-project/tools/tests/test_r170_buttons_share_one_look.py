"""r170: APP的按鈕我希望全部都改成APPLE的樣式. Every button is painted by one face (ui/AppleButtons.kt), on every page."""
import re
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
JAVA = ROOT / 'app/src/main/java/io/atmos/weather'


def read(p):
    return (JAVA / p).read_text(encoding='utf-8')


class ButtonsShareOneLook(unittest.TestCase):
    def test_the_shared_controls_use_the_face(self):
        for p in ('ui/GlassControls.kt', 'ui/GlassChoiceGroup.kt', 'ui/MapChrome.kt', 'ui/IOS27Appearance.kt', 'melt/MeltKit.kt', 'life/LifePages.kt', 'widgets/game/House.kt', 'permission/SetupChoices.kt'):
            self.assertIn('appleFace(', read(p), p)
        self.assertIn('AppleFacePainter()', read('ui/LiquidSegmented.kt'))

    def test_no_page_paints_a_capsule_button_of_its_own(self):
        """A round or capsule shape that is filled by hand and can be pressed: only wells of colour, the shutter and the tiny cross in a search field."""
        mine = re.compile(r'\.clip\((?:CircleShape|RoundedCornerShape\((?:50|99+)(?:\.dp)?\))\)\s*\.background\(')
        allowed = {'ui/CitySearchSheet.kt': 1, 'ui/WidgetCardColors.kt': 3, 'widgets/game/FaceStudio.kt': 3, 'life/LifeCamera.kt': 1}
        for p in sorted(JAVA.rglob('*.kt')):
            name = str(p.relative_to(JAVA)); s = p.read_text(encoding='utf-8')
            found = [s.count('\n', 0, m.start()) + 1 for m in mine.finditer(s) if re.search(r'\.(clickable|selectable|toggleable)\b', s[m.end():m.end() + 170].split('\n\n')[0].split('{')[0])]
            self.assertLessEqual(len(found), allowed.get(name, 0), f'{name}: {found}')

    def test_a_switch_rests_as_a_plain_white_pill(self):
        s = read('ui/GlassControls.kt')
        self.assertNotIn('A bead: white where the light falls in', s)
        self.assertIn('drawPath(path,Color.White.copy(alpha=face))', s)


if __name__ == '__main__':
    unittest.main()

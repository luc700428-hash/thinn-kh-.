"""26.1.006: ten songs, eighty-four guests with looks of their own, and pages that come to rest."""
import re
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
SRC = ROOT / 'app/src/main/java/io/atmos/weather'
RAW = ROOT / 'app/src/main/res/raw'


def read(name):
    return (SRC / name).read_text(encoding='utf-8')


class SongsGuestsAndRest(unittest.TestCase):
    def test_every_song_and_effect_is_packed(self):
        names = {p.stem for p in RAW.iterdir()}
        songs = re.findall(r'R\.raw\.(buddy_music_\w+)', read('widgets/game/BuddyMusic.kt'))
        self.assertEqual(10, len(set(songs)))
        used = set(songs)
        for f in SRC.rglob('*.kt'):
            used |= set(re.findall(r'R\.raw\.(buddy_\w+)', f.read_text(encoding='utf-8')))
        self.assertFalse(used - names)

    def test_more_than_eighty_guests_each_with_a_look(self):
        rows = [r for f in ('people1', 'people2', 'people3')
                for r in (ROOT / f'tools/stories/{f}.tsv').read_text(encoding='utf-8').splitlines() if r.strip()]
        self.assertEqual(84 * 4, len(rows))
        looks = re.findall(r'^\s*(?:boy|rear|bang|hat|outfit|tail|ears|skin|dye|tall|cape|glasses|hold|plates)=.*$', read('widgets/game/Folk.kt'), re.M)
        self.assertEqual(84, len(looks))
        self.assertEqual(84, len({x.strip() for x in looks}))

    def test_a_sheet_is_measured_on_its_page_not_on_the_moving_screen(self):
        t = read('ui/FluidPage.kt')
        found = t[t.index('internal class FluidFrame'):t.index('internal val LocalFluidFrame')]
        self.assertIn('localBoundingBoxOf(sheet,clipBounds=false)', found)
        self.assertNotRegex(found, r'localToWindow|boundsInWindow|positionInWindow')
        self.assertIn('<.5f)return', found)


if __name__ == '__main__':
    unittest.main()

"""26.1.005: the companion's world in the round, its shapes and small pictures, and the first launch."""
import re
import struct
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
MAIN = ROOT / 'app/src/main'
GAME = MAIN / 'java/io/atmos/weather/widgets/game'
WORLD = MAIN / 'assets/buddy3d'


def models(name):
    d = (WORLD / f'{name}.t3d').read_bytes(); o = 6; out = {}
    magic, n = struct.unpack_from('>IH', d, 0)
    assert magic == 0x54334433, name

    def text():
        nonlocal o
        k = struct.unpack_from('>H', d, o)[0]; o += 2 + k
        return d[o - k:o].decode()
    for _ in range(n):
        title = text(); bones = struct.unpack_from('>H', d, o)[0]; o += 2; names = []
        for _ in range(bones):
            names.append(text()); o += 14
        anchors = struct.unpack_from('>H', d, o)[0]; o += 2
        for _ in range(anchors):
            text(); o += 14
        parts = struct.unpack_from('>H', d, o)[0]; o += 2; kinds = set()
        for _ in range(parts):
            kinds.add(text()); o += 8
        points, corners = struct.unpack_from('>II', d, o); o += 8 + 24 + points * 34 + corners * 3
        out[title] = (points, corners // 3, names, kinds)
    assert o == len(d), f'{name}: {o} of {len(d)} bytes'
    return out


class BuddyWorld(unittest.TestCase):
    def test_every_shape_the_game_asks_for_is_packed(self):
        hero, folk, things, props = (models(n) for n in ('hero', 'folk', 'things', 'props'))
        self.assertEqual({'body', 'cape', 'plates', 'cap', 'capfull', 'her', 'his', 'capshort'} | {f'bang{i}' for i in range(14)} | {f'side{i}' for i in range(1, 8)} | {f'rear{i}' for i in range(22)} | {f'ear{i}' for i in range(1, 11)} | {f'tail{i}' for i in range(1, 4)}, hero['hero'][3] - {'side0', 'ear0'})
        self.assertEqual({'spirit', 'puff', 'drop', 'spike', 'ghost', 'snowball', 'hail', 'flame', 'twister', 'typhoon'}, set(folk))
        for weapon in ('stick', 'umbrella', 'hammer', 'ice', 'thunder', 'rainbow', 'blade'):
            self.assertIn(weapon, things)
        for prop in ('coin', 'gift', 'star', 'ball', 'tub', 'duck', 'cloud', 'crystal', 'machine', 'capsule'):
            self.assertIn(prop, props)
        self.assertIn('crank', props['machine'][2]); self.assertIn('glass', props['machine'][3])
        # All styles together; only the parts somebody wears are shaped and drawn.
        self.assertLess(hero['hero'][0], 220_000)
        for m in (folk, things, props):
            for name, (points, *_rest) in m.items():
                self.assertLess(points, 40_000, name)

    def test_everything_one_can_wear_has_its_shape_and_its_picture(self):
        kt = (GAME / 'BuddyItems.kt').read_text(); things = models('things'); prefix = {'HAT': 'hat_', 'GLASSES': 'glasses_', 'NECK': 'neck_', 'HAND': 'hold_', 'AURA': 'aura_', 'SCENE': 'place_'}
        items = [(slot, i) for slot, row in re.findall(r'add\(Slot\.(\w+), Rarity\.\w+, (.*)\)', kt) for i in re.findall(r'"(\w+)" to', row)] + [(slot, i) for i, slot in re.findall(r'add\(Item\("(\w+)", "[^"]+", Slot\.(\w+)', kt)]
        self.assertGreater(len(items), 60)
        for slot, i in items:
            if i == 'weather':
                continue
            self.assertTrue((WORLD / f'pic/{prefix[slot]}{i}.webp').is_file(), (slot, i))
            if slot in ('HAT', 'GLASSES', 'NECK', 'HAND'):
                self.assertIn(prefix[slot] + i, things)

    def test_the_story_has_a_place_and_a_picture_for_each_chapter(self):
        story = (GAME / 'Story.kt').read_text(); places = (GAME / 'three/Places.kt').read_text(); known = set(re.findall(r'"(\w+)" to Spec\(', places))
        self.assertGreaterEqual(len(known), 19)
        for p in known:
            self.assertTrue((WORLD / f'pic/place_{p}.webp').is_file(), p)
        for b in ('puff', 'drop', 'spike', 'ghost', 'snowball', 'hail', 'flame', 'twister', 'typhoon'):
            self.assertTrue((WORLD / f'pic/beast_{b}.webp').is_file(), b)
        self.assertIn('Beast.', story)

    def test_the_package_stays_light(self):
        import zlib
        shapes = sum(len(zlib.compress(f.read_bytes(), 6)) for f in WORLD.glob('*.t3d')); pictures = sum(f.stat().st_size for f in WORLD.glob('pic/*.webp'))
        self.assertLess(shapes + pictures, 9_000_000)

    def test_the_world_never_blocks_the_page_and_can_fall_back(self):
        stage = (GAME / 'three/Stage3.kt').read_text()
        for needed in ('HandlerThread("buddy-stage"', 'EGL_CONTEXT_LOST', 'fun flat(on: Boolean)', 'Choreographer.getInstance()', 'if (++fails > 3)'):
            self.assertIn(needed, stage)
        for page in ('HomePage.kt', 'CarePages.kt', 'PlayPages.kt', 'AdventurePage.kt', 'WardrobePages.kt'):
            self.assertIn('Engine3.broken', (GAME / page).read_text(), page)

    def test_shapes_are_made_by_the_workshop_in_the_tree(self):
        for f in ('kit.py', 'hero.py', 'folk.py', 'things.py', 'props.py', 'occlude.c', 'occlude.py'):
            self.assertTrue((ROOT / 'tools/models3d' / f).is_file(), f)


class FirstLaunch(unittest.TestCase):
    def test_one_button_asks_for_everything_one_after_another(self):
        items = (MAIN / 'java/io/atmos/weather/permission/OnboardingPermissions.kt').read_text(); guide = (MAIN / 'java/io/atmos/weather/permission/FirstRunGuide.kt').read_text(); manifest = (MAIN / 'AndroidManifest.xml').read_text()
        for name, permission in (('CALENDAR', 'READ_CALENDAR'), ('CAMERA', 'CAMERA'), ('MICROPHONE', 'RECORD_AUDIO')):
            self.assertIn(f'Item.{name} to arrayOf(Manifest.permission.{permission})', items); self.assertIn(f'android.permission.{permission}"', manifest)
        self.assertIn('一次全部允許', guide); self.assertIn('fun run(sdk: Int', items)
        # Google Play: what the location in the background is for is said before it is asked for.
        self.assertIn('open == listOf(Item.BACKGROUND_LOCATION) -> if (OnboardingPermissions.granted(ctx, Item.LOCATION)) disclose = true', guide)

    def test_likes_are_chosen_once_at_the_start_and_again_from_the_settings(self):
        choices = (MAIN / 'java/io/atmos/weather/permission/SetupChoices.kt').read_text(); guide = (MAIN / 'java/io/atmos/weather/permission/FirstRunGuide.kt').read_text()
        for needed in ('IOS27AppearanceMode.update', 'Temp.choose', 'LifestylePreferenceStore.save', 'ComfortStore.setSmart', 'ComfortStore.setMorning', 'ComfortStore.setEvening', 'touch.save(ctx)', '"sound_enabled"', 'I18n.set(ctx, lang)'):
            self.assertIn(needed, choices)
        self.assertIn('SetupDots(step, 4,', guide)
        self.assertIn('重新設定權限與偏好', (MAIN / 'java/io/atmos/weather/presentation/home/SettingsDiagnosticsPage.kt').read_text())


if __name__ == '__main__':
    unittest.main()

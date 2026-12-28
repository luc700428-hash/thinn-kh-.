"""r167: Google Play's check finds the edge-to-edge call in the release build.

The app calls enableEdgeToEdge(), but R8 copied the function into its caller, so the released app
no longer named androidx.activity.EdgeToEdge and Play Console advised calling it.
"""
import re
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]


class PlaySeesEdgeToEdge(unittest.TestCase):
    def test_the_entry_points_keep_their_name(self):
        rules = (ROOT / 'app/proguard-rules.pro').read_text()
        block = re.search(r'^-keep class androidx\.activity\.EdgeToEdge \{(.*?)^\}', rules, re.M | re.S)
        self.assertIsNotNone(block)
        self.assertIn('public static void enable(...);', block.group(1))
        self.assertIn('public static void enable$default(...);', block.group(1))
        # Only this class: the rest of the library stays shrunk and renamed.
        self.assertNotRegex(rules, r'(?m)^-keep.*androidx\.activity\.\*')

    def test_the_call_is_there_to_be_seen(self):
        main = (ROOT / 'app/src/main/java/io/atmos/weather/MainActivity.kt').read_text()
        self.assertRegex(main, r'(?m)^\s+enableEdgeToEdge\(\)')


if __name__ == '__main__':
    unittest.main()

"""r137: the CI step that requires every tablet/seismic JVM result lists the tests as they are named now."""
import re
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
TESTS = ROOT / 'app/src/test/java'


def expected():
    src = (ROOT / 'tools/verify_tablet_seismic_results.py').read_text()
    g = {}
    exec(src.split('\ndef ')[0], g)
    return g['EXPECTED']


class ExpectedResultsMatchTheTests(unittest.TestCase):
    def test_refresh_rate_policy_methods_match(self):
        names = set(re.findall(r'@Test fun (\w+)', (TESTS / 'io/atmos/weather/ui/RefreshRatePolicyTest.kt').read_text()))
        self.assertEqual(expected()['io.atmos.weather.ui.RefreshRatePolicyTest'], names)

    def test_every_listed_method_of_a_plain_test_file_exists(self):
        # Files whose tests are written as "@Test fun name(": every listed name must be one of them.
        for cls, methods in expected().items():
            path = TESTS / (cls.replace('.', '/') + '.kt')
            if not path.exists():
                continue
            names = set(re.findall(r'@Test\s+fun\s+(\w+)', path.read_text()))
            if not names:
                continue
            missing = methods - names
            # Some classes get tests from a shared base class; only check those that define them all.
            if len(missing) == len(methods):
                continue
            self.assertFalse(missing, f'{cls}: {sorted(missing)}')


if __name__ == '__main__':
    unittest.main()

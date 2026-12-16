import importlib.util
import unittest
from pathlib import Path

TOOLS = Path(__file__).resolve().parents[1]
ROOT = TOOLS.parent
spec = importlib.util.spec_from_file_location('test_shard', TOOLS / 'test_shard.py')
shard = importlib.util.module_from_spec(spec); spec.loader.exec_module(shard)
spec = importlib.util.spec_from_file_location('tablet_seismic_results', TOOLS / 'verify_tablet_seismic_results.py')
results = importlib.util.module_from_spec(spec); spec.loader.exec_module(results)


class CiShardTest(unittest.TestCase):
    def test_three_machines_together_run_every_test_class_once(self):
        groups = shard.groups(3)
        names = [n for g in groups for n in g]
        self.assertEqual(len(names), len(set(names)))
        self.assertTrue(all(groups))
        for path in shard.files():
            if '@Test' in path.read_text(encoding='utf-8'):
                self.assertTrue(shard.classes(path), f'no class found in {path.name}')
        for required in results.EXPECTED:
            self.assertIn(required, names)

    def test_workflow_runs_each_share_and_checks_its_required_results(self):
        w = (ROOT.parent / '.github/workflows/build-apk.yml').read_text(encoding='utf-8')
        self.assertIn('shard: [0, 1, 2]', w)
        self.assertIn('tools/test_shard.py ${{ matrix.shard }} 3', w)
        self.assertIn('testDebugUnitTest ${{ matrix.shard }} 3', w)


if __name__ == '__main__':
    unittest.main()

import importlib.util
import pathlib
import unittest

SCRIPT_PATH = pathlib.Path(__file__).with_name('bump-version.py')
SPEC = importlib.util.spec_from_file_location('bump_version', SCRIPT_PATH)
assert SPEC is not None and SPEC.loader is not None
bump_version = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(bump_version)


class BumpVersionTests(unittest.TestCase):
    def test_parse_version_normalizes_to_four_segments(self) -> None:
        self.assertEqual(bump_version.parse_version('v1.0.1'), [1, 0, 1, 0])
        self.assertEqual(bump_version.parse_version('v2.3.4.5'), [2, 3, 4, 5])
        self.assertEqual(bump_version.parse_version('1.2'), [1, 2, 0, 0])

    def test_determine_bump_priority(self) -> None:
        self.assertEqual(bump_version.determine_bump(['refactor: ajusta SOLID']), 'REVISION')
        self.assertEqual(bump_version.determine_bump(['fix: corrige NPE no filtro']), 'PATCH')
        self.assertEqual(bump_version.determine_bump(['chore(deps): bump lib (CVE-2026-1234)']), 'PATCH')
        self.assertEqual(bump_version.determine_bump(['fix: algo', 'feat(ui): barra de força']), 'MINOR')
        self.assertEqual(bump_version.determine_bump(['feat!: nova api']), 'MAJOR')
        self.assertEqual(
            bump_version.determine_bump(['chore: ajuste\n\nBREAKING CHANGE: remove legado']),
            'MAJOR',
        )
        self.assertEqual(
            bump_version.determine_bump(['chore(release): bump version [skip ci]']),
            'REVISION',
        )

    def test_compute_next_version_xyzh(self) -> None:
        self.assertEqual(bump_version.compute_next_version([1, 0, 1, 0], 'REVISION'), '1.0.1.1')
        self.assertEqual(bump_version.compute_next_version([1, 0, 1, 3], 'PATCH'), '1.0.2.0')
        self.assertEqual(bump_version.compute_next_version([1, 0, 1, 3], 'MINOR'), '1.1.0.0')
        self.assertEqual(bump_version.compute_next_version([1, 2, 3, 4], 'MAJOR'), '2.0.0.0')

    def test_update_gradle_version_only_updates_top_level_version(self) -> None:
        sample = (
            'plugins {\n'
            '    kotlin("jvm") version "2.5.0"\n'
            '}\n\n'
            'group = "br.com.dhionata"\n'
            'version = "1.0.1.0"\n'
        )
        updated = bump_version.update_gradle_version(sample, '1.1.0.0')
        self.assertIn('kotlin("jvm") version "2.5.0"', updated)
        self.assertIn('version = "1.1.0.0"', updated)
        self.assertEqual(bump_version.extract_gradle_version(updated), '1.1.0.0')

    def test_update_gradle_version_preserves_crlf_line_endings(self) -> None:
        sample = 'group = "br.com.dhionata"\r\nversion = "1.0.1.0"\r\n'
        updated = bump_version.update_gradle_version(sample, '1.2.0.0')
        self.assertEqual(updated, 'group = "br.com.dhionata"\r\nversion = "1.2.0.0"\r\n')


if __name__ == '__main__':
    unittest.main()

import hashlib
import importlib.util
import sys
import tempfile
import unittest
from pathlib import Path

SCRIPTS_DIR = Path(__file__).resolve().parent
if str(SCRIPTS_DIR) not in sys.path:
    sys.path.insert(0, str(SCRIPTS_DIR))

from integrity import ArtifactDigest, Blake3FileHasher, ReleaseIntegrityService, ReleaseNotesFormatter

CLI_PATH = SCRIPTS_DIR / 'append-blake3-notes.py'
CLI_SPEC = importlib.util.spec_from_file_location('append_blake3_notes', CLI_PATH)
assert CLI_SPEC is not None and CLI_SPEC.loader is not None
append_blake3_notes = importlib.util.module_from_spec(CLI_SPEC)
CLI_SPEC.loader.exec_module(append_blake3_notes)


class FakeHasher:
    @property
    def algorithm_name(self) -> str:
        return 'BLAKE3'

    def hash_file(self, path: Path) -> str:
        return hashlib.sha256(path.read_bytes()).hexdigest()


class IntegrityNotesTests(unittest.TestCase):
    def test_artifact_digest_formats_sizes(self) -> None:
        self.assertEqual(ArtifactDigest.format_size(512), '512 B')
        self.assertEqual(ArtifactDigest.format_size(2048), '2.0 KB')
        self.assertEqual(ArtifactDigest.format_size(3 * 1024 * 1024), '3.00 MB')
        self.assertEqual(ArtifactDigest.format_size(2 * 1024 * 1024 * 1024), '2.00 GB')
        with self.assertRaises(ValueError):
            ArtifactDigest.format_size(-1)

    def test_formatter_includes_attestation_only_when_enabled(self) -> None:
        digests = [
            ArtifactDigest('App-1.0.0.0-windows-x64-installer.msi', 31_457_280, 'a' * 64),
            ArtifactDigest('App-1.0.0.0.jar', 2_097_152, 'b' * 64),
        ]

        public_notes = ReleaseNotesFormatter(
            algorithm_name='BLAKE3',
            owner='Dhionata',
            include_attestation=True,
        ).format_section(digests)
        self.assertIn('### Verificação de Integridade (BLAKE3)', public_notes)
        self.assertIn('| `App-1.0.0.0-windows-x64-installer.msi` | 30.00 MB | `' + 'a' * 64 + '` |', public_notes)
        self.assertIn('gh attestation verify <arquivo> --owner Dhionata', public_notes)
        self.assertIn('SHA-256', public_notes)

        private_notes = ReleaseNotesFormatter(
            algorithm_name='BLAKE3',
            owner='Dhionata',
            include_attestation=False,
        ).format_section(digests)
        self.assertIn('### Verificação de Integridade (BLAKE3)', private_notes)
        self.assertNotIn('gh attestation verify', private_notes)

    def test_service_resolves_directory_sorts_deterministically_and_appends(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            dist = root / 'dist'
            dist.mkdir()
            (dist / 'App-1.0.0.0.jar').write_bytes(b'jar-data')
            (dist / 'App-1.0.0.0-windows-x64-portable.zip').write_bytes(b'zip-data')
            (dist / 'App-1.0.0.0-windows-x64-installer.msi').write_bytes(b'msi-data')

            notes_file = root / 'changelog.txt'
            notes_file.write_text('### Alterações\n- feat: algo novo\n', encoding='utf-8')

            service = ReleaseIntegrityService(
                hasher=FakeHasher(),
                formatter=ReleaseNotesFormatter(owner='Dhionata', include_attestation=True),
            )
            service.append_to_notes(notes_file, [dist])

            content = notes_file.read_text(encoding='utf-8')
            self.assertTrue(content.startswith('### Alterações\n- feat: algo novo\n\n### Verificação de Integridade'))
            msi_pos = content.index('installer.msi')
            zip_pos = content.index('portable.zip')
            jar_pos = content.index('App-1.0.0.0.jar')
            self.assertLess(msi_pos, zip_pos)
            self.assertLess(zip_pos, jar_pos)

    def test_parse_bool_flag(self) -> None:
        self.assertTrue(append_blake3_notes.parse_bool_flag('true'))
        self.assertTrue(append_blake3_notes.parse_bool_flag('TRUE'))
        self.assertFalse(append_blake3_notes.parse_bool_flag('false'))
        self.assertFalse(append_blake3_notes.parse_bool_flag(''))

    def test_blake3_hasher_when_installed(self) -> None:
        try:
            import blake3  # noqa: F401
        except ImportError:
            self.skipTest('Pacote blake3 não instalado no ambiente de teste local')

        with tempfile.TemporaryDirectory() as tmp:
            sample = Path(tmp) / 'sample.bin'
            sample.write_bytes(b'hello blake3')
            digest = Blake3FileHasher().hash_file(sample)
            self.assertEqual(len(digest), 64)


if __name__ == '__main__':
    unittest.main()

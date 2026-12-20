from pathlib import Path
from typing import Sequence

from .artifact_digest import ArtifactDigest
from .file_hasher import FileHasher
from .release_notes_formatter import ReleaseNotesFormatter

EXTENSION_ORDER: dict[str, int] = {
    '.msi': 0,
    '.exe': 1,
    '.zip': 2,
    '.jar': 3,
}


class ReleaseIntegrityService:
    def __init__(self, hasher: FileHasher, formatter: ReleaseNotesFormatter) -> None:
        self._hasher = hasher
        self._formatter = formatter

    @staticmethod
    def resolve_files(inputs: Sequence[Path]) -> list[Path]:
        resolved: list[Path] = []
        seen: set[Path] = set()

        for entry in inputs:
            if entry.is_dir():
                candidates = [p for p in entry.iterdir() if p.is_file()]
            elif entry.is_file():
                candidates = [entry]
            else:
                raise FileNotFoundError(f'Artefato não encontrado: {entry}')

            for candidate in candidates:
                canonical = candidate.resolve()
                if canonical not in seen:
                    seen.add(canonical)
                    resolved.append(candidate)

        resolved.sort(key=lambda p: (EXTENSION_ORDER.get(p.suffix.lower(), 99), p.name.lower()))
        return resolved

    def collect_digests(self, inputs: Sequence[Path]) -> list[ArtifactDigest]:
        files = self.resolve_files(inputs)
        if not files:
            raise ValueError('Nenhum arquivo encontrado para cálculo de integridade.')

        return [
            ArtifactDigest(
                filename=file_path.name,
                size_bytes=file_path.stat().st_size,
                digest_hex=self._hasher.hash_file(file_path),
            )
            for file_path in files
        ]

    def append_to_notes(self, notes_path: Path, inputs: Sequence[Path]) -> str:
        digests = self.collect_digests(inputs)
        section = self._formatter.format_section(digests)

        existing = ''
        if notes_path.exists():
            existing = notes_path.read_text(encoding='utf-8').rstrip()

        final_content = f'{existing}\n\n{section}' if existing else section
        notes_path.parent.mkdir(parents=True, exist_ok=True)
        notes_path.write_text(final_content, encoding='utf-8', newline='\n')
        return section

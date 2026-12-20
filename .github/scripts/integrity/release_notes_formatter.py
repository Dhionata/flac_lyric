from typing import Sequence

from .artifact_digest import ArtifactDigest


class ReleaseNotesFormatter:
    def __init__(
        self,
        algorithm_name: str = 'BLAKE3',
        owner: str = '',
        include_attestation: bool = False,
        include_native_sha256_note: bool = True,
    ) -> None:
        self._algorithm_name = algorithm_name
        self._owner = owner.strip()
        self._include_attestation = include_attestation
        self._include_native_sha256_note = include_native_sha256_note

    def format_section(self, digests: Sequence[ArtifactDigest]) -> str:
        if not digests:
            raise ValueError('Nenhum artefato informado para gerar a tabela de integridade.')

        lines = [
            f'### Verificação de Integridade ({self._algorithm_name})',
            '',
            f'| Arquivo | Tamanho | {self._algorithm_name} |',
            '| :--- | ---: | :--- |',
        ]
        for item in digests:
            lines.append(f'| `{item.filename}` | {item.formatted_size} | `{item.digest_hex}` |')

        notes: list[str] = []
        if self._include_native_sha256_note:
            notes.append(
                '> Os hashes **SHA-256** oficiais também são exibidos automaticamente pelo GitHub na seção **Assets** abaixo.'
            )
        if self._include_attestation and self._owner:
            notes.append(
                f'> **Proveniência verificável (SLSA / Sigstore):** valide a autenticidade de qualquer artefato via GitHub CLI: '
                f'`gh attestation verify <arquivo> --owner {self._owner}`'
            )

        if notes:
            lines.append('')
            lines.extend(notes)

        return '\n'.join(lines) + '\n'

import argparse
import sys
from pathlib import Path
from typing import Sequence

SCRIPTS_DIR = Path(__file__).resolve().parent
if str(SCRIPTS_DIR) not in sys.path:
    sys.path.insert(0, str(SCRIPTS_DIR))

from integrity import Blake3FileHasher, ReleaseIntegrityService, ReleaseNotesFormatter


def parse_bool_flag(value: str) -> bool:
    normalized = value.strip().lower()
    if normalized in {'true', '1', 'yes', 'y'}:
        return True
    if normalized in {'false', '0', 'no', 'n', ''}:
        return False
    raise argparse.ArgumentTypeError(f'Valor booleano inválido: {value!r}')


def build_parser() -> argparse.ArgumentParser:
    parser = argparse.ArgumentParser(
        description='Calcula hashes BLAKE3 dos artefatos e anexa tabela Markdown nas notas de Release.',
    )
    parser.add_argument(
        '--notes-file',
        required=True,
        type=Path,
        help='Caminho do arquivo Markdown de notas da Release (criado ou atualizado).',
    )
    parser.add_argument(
        '--owner',
        default='',
        help='Proprietário do repositório GitHub para comando de verificação de Attestation.',
    )
    parser.add_argument(
        '--is-private',
        default=False,
        type=parse_bool_flag,
        help='Define se o repositório é privado (oculta instrução de GitHub Attestations quando true).',
    )
    parser.add_argument(
        'artifacts',
        nargs='+',
        type=Path,
        help='Arquivos ou diretórios contendo os artefatos da Release.',
    )
    return parser


def main(argv: Sequence[str] | None = None) -> int:
    args = build_parser().parse_args(argv)
    hasher = Blake3FileHasher()
    formatter = ReleaseNotesFormatter(
        algorithm_name=hasher.algorithm_name,
        owner=args.owner,
        include_attestation=not args.is_private,
    )
    service = ReleaseIntegrityService(hasher=hasher, formatter=formatter)
    section = service.append_to_notes(args.notes_file, args.artifacts)
    print(section)
    return 0


if __name__ == '__main__':
    raise SystemExit(main())

import argparse
import re
import subprocess
import sys
from typing import Optional, Sequence

VERSION_LINE_PATTERN = re.compile(r'^(version\s*=\s*")([^"]+)(")', re.MULTILINE)
CONVENTIONAL_HEADER_PATTERN = re.compile(r'^([a-zA-Z0-9_-]+)(?:\([^)]+\))?(!?):')
TAG_PATTERN = re.compile(r'v[0-9]+(?:\.[0-9]+)*')


def run_cmd(cmd: Sequence[str]) -> tuple[str, str, int]:
    result = subprocess.run(cmd, stdout=subprocess.PIPE, stderr=subprocess.PIPE, text=True, shell=False)
    return result.stdout.strip(), result.stderr.strip(), result.returncode


def get_latest_tag() -> Optional[str]:
    # Busca a tag mais recente alcançável que comece com 'v' seguida de números
    stdout, _, code = run_cmd(['git', 'describe', '--tags', '--match', 'v[0-9]*', '--abbrev=0'])
    if code == 0 and stdout and TAG_PATTERN.fullmatch(stdout):
        return stdout

    # Fallback: maior tag semântica existente no repositório
    stdout, _, code = run_cmd(['git', 'tag', '--list', 'v[0-9]*', '--sort=-v:refname'])
    if code == 0 and stdout:
        for line in stdout.splitlines():
            candidate = line.strip()
            if TAG_PATTERN.fullmatch(candidate):
                return candidate
    return None


def get_commits_since(tag: Optional[str]) -> list[str]:
    if tag:
        cmd = ['git', 'log', f'{tag}..HEAD', '--format====COMMIT_START===%n%B']
    else:
        cmd = ['git', 'log', '-n', '50', '--format====COMMIT_START===%n%B']

    stdout, _, _ = run_cmd(cmd)
    if not stdout:
        return []

    commits = stdout.split('===COMMIT_START===\n')
    return [c.strip() for c in commits if c.strip() and '[skip ci]' not in c]


def parse_version(version_str: str) -> list[int]:
    cleaned = version_str.strip().lstrip('v')
    parts = cleaned.split('.')
    ints: list[int] = []
    for part in parts:
        try:
            ints.append(int(part))
        except ValueError:
            ints.append(0)
    while len(ints) < 4:
        ints.append(0)
    return ints[:4]


def determine_bump(commit_messages: Sequence[str]) -> str:
    if not commit_messages:
        return 'REVISION'

    has_breaking = False
    has_feat = False
    has_fix = False

    for msg in commit_messages:
        if '[skip ci]' in msg:
            continue

        lines = msg.splitlines()
        if not lines:
            continue
        header = lines[0].strip()

        if 'BREAKING CHANGE' in msg or 'BREAKING-CHANGE' in msg:
            has_breaking = True
            continue

        lower_msg = msg.lower()
        if 'cve-' in lower_msg or 'security' in lower_msg or 'vulnerability' in lower_msg:
            has_fix = True

        match = CONVENTIONAL_HEADER_PATTERN.match(header)
        if match:
            commit_type = match.group(1).lower()
            bang = match.group(2)

            if bang == '!':
                has_breaking = True
            elif commit_type == 'feat':
                has_feat = True
            elif commit_type == 'fix':
                has_fix = True

    if has_breaking:
        return 'MAJOR'
    if has_feat:
        return 'MINOR'
    if has_fix:
        return 'PATCH'
    return 'REVISION'


def compute_next_version(version_parts: Sequence[int], bump_type: str) -> str:
    major, minor, patch, revision = version_parts[:4]
    if bump_type == 'MAJOR':
        next_parts = [major + 1, 0, 0, 0]
    elif bump_type == 'MINOR':
        next_parts = [major, minor + 1, 0, 0]
    elif bump_type == 'PATCH':
        next_parts = [major, minor, patch + 1, 0]
    else:
        next_parts = [major, minor, patch, revision + 1]
    return '.'.join(map(str, next_parts))


def extract_gradle_version(gradle_content: str) -> Optional[str]:
    match = VERSION_LINE_PATTERN.search(gradle_content)
    return match.group(2) if match else None


def update_gradle_version(gradle_content: str, new_version: str) -> str:
    updated_content, replacements = VERSION_LINE_PATTERN.subn(
        rf'\g<1>{new_version}\g<3>',
        gradle_content,
        count=1,
    )
    if replacements == 0:
        raise ValueError('Propriedade top-level `version = "..."` não encontrada em build.gradle.kts.')
    return updated_content


def main(argv: Optional[Sequence[str]] = None) -> None:
    parser = argparse.ArgumentParser(description='Calcula e aplica versão x.y.z.h em build.gradle.kts.')
    parser.add_argument(
        '--set-version',
        dest='set_version',
        default=None,
        help='Define explicitamente a versão em build.gradle.kts sem recalcular via git.',
    )
    args = parser.parse_args(argv)
    gradle_file = 'build.gradle.kts'

    try:
        with open(gradle_file, 'r', encoding='utf-8', newline='') as file:
            content = file.read()
    except FileNotFoundError:
        print(f'Erro: Arquivo {gradle_file} não encontrado.')
        sys.exit(1)

    if args.set_version:
        new_version = args.set_version.strip().lstrip('v')
        updated_content = update_gradle_version(content, new_version)
        with open(gradle_file, 'w', encoding='utf-8', newline='') as file:
            file.write(updated_content)
        print(f'Arquivo {gradle_file} atualizado explicitamente para versão: {new_version}')
        return

    current_version_in_file = extract_gradle_version(content)
    print(f'Versão atual em build.gradle.kts: {current_version_in_file}')

    latest_tag = get_latest_tag()
    print(f'Tag Git mais recente: {latest_tag}')

    if latest_tag:
        base_version = latest_tag
    elif current_version_in_file:
        base_version = current_version_in_file
    else:
        base_version = '1.0.0.0'

    version_parts = parse_version(base_version)
    print(f'Versão base interpretada (x.y.z.h): {version_parts}')

    commits = get_commits_since(latest_tag)
    print(f'Total de commits encontrados para análise: {len(commits)}')

    bump_type = determine_bump(commits)
    print(f'Tipo de incremento determinado: {bump_type}')

    new_version = compute_next_version(version_parts, bump_type)
    print(f'Nova versão calculada: {new_version}')

    updated_content = update_gradle_version(content, new_version)
    with open(gradle_file, 'w', encoding='utf-8', newline='') as file:
        file.write(updated_content)
    print(f'Arquivo {gradle_file} atualizado com sucesso para versão: {new_version}')

    with open('new_version.txt', 'w', encoding='utf-8') as file:
        file.write(new_version)


if __name__ == '__main__':
    main()

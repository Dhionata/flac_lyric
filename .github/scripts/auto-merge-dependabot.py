import json
import os
import subprocess
import sys
import time
from typing import Any, Sequence

REQUIRED_CHECK_NAME = 'Run Automated Tests'
ALLOWED_AUTHORS = {'dependabot', 'dependabot[bot]', 'app/dependabot'}
PASSING_CONCLUSIONS = {'SUCCESS', 'NEUTRAL', 'SKIPPED'}
IGNORED_CHECK_NAMES = {'Auto-Merge Verified Dependabot PRs'}


def run_cmd(cmd: Sequence[str]) -> tuple[str, str, int]:
    result = subprocess.run(cmd, stdout=subprocess.PIPE, stderr=subprocess.PIPE, text=True, shell=False)
    return result.stdout.strip(), result.stderr.strip(), result.returncode


def is_dependabot_author(pr: dict[str, Any]) -> bool:
    author = pr.get('author') or {}
    login = str(author.get('login') or '').strip().lower()
    if login not in ALLOWED_AUTHORS:
        return False
    if 'is_bot' in author and not author.get('is_bot'):
        return False
    return True


def is_security_pr(pr: dict[str, Any]) -> bool:
    labels = pr.get('labels') or []
    for label in labels:
        name = str(label.get('name') if isinstance(label, dict) else label).strip().lower()
        if 'security' in name:
            return True
    title = str(pr.get('title') or '').lower()
    return 'cve-' in title or 'security' in title


def checks_passed(pr: dict[str, Any], required_checks: Sequence[str] = (REQUIRED_CHECK_NAME,)) -> bool:
    checks = pr.get('statusCheckRollup') or []
    if not checks:
        return False

    passed_names: set[str] = set()
    for check in checks:
        name = str(check.get('name') or check.get('context') or '').strip()
        if name in IGNORED_CHECK_NAMES:
            continue

        if 'status' in check:
            status = str(check.get('status') or '').upper()
            conclusion = str(check.get('conclusion') or '').upper()
            if status != 'COMPLETED' or conclusion not in PASSING_CONCLUSIONS:
                return False
            if conclusion == 'SUCCESS':
                passed_names.add(name)
        else:
            state = str(check.get('state') or '').upper()
            if state != 'SUCCESS':
                return False
            passed_names.add(name)

    return all(req in passed_names for req in required_checks)


def evaluate_pr(pr: dict[str, Any], required_checks: Sequence[str] = (REQUIRED_CHECK_NAME,)) -> str:
    if pr.get('isDraft'):
        return 'SKIP_DRAFT'
    if not is_dependabot_author(pr):
        return 'SKIP_AUTHOR'
    if not checks_passed(pr, required_checks):
        return 'SKIP_CHECKS'

    mergeable = str(pr.get('mergeable') or 'UNKNOWN').upper()
    if mergeable == 'CONFLICTING':
        return 'REBASE'
    if mergeable != 'MERGEABLE':
        return 'SKIP_NOT_MERGEABLE'
    return 'MERGE'


def write_github_output(name: str, value: str) -> None:
    output_path = os.environ.get('GITHUB_OUTPUT', '').strip()
    if output_path:
        with open(output_path, 'a', encoding='utf-8') as f:
            f.write(f'{name}={value}\n')


def fetch_open_dependabot_prs(repo: str) -> list[dict[str, Any]]:
    stdout, stderr, code = run_cmd([
        'gh', 'pr', 'list',
        '--repo', repo,
        '--author', 'app/dependabot',
        '--state', 'open',
        '--json', 'number,title,author,labels,isDraft,mergeable,headRefOid,statusCheckRollup',
    ])
    if code != 0:
        raise RuntimeError(f'Falha ao listar PRs do Dependabot: {stderr}')
    prs = json.loads(stdout) if stdout else []
    # Prioriza PRs de segurança (CVE) primeiro na fila de merge
    return sorted(prs, key=lambda pr: (0 if is_security_pr(pr) else 1, int(pr.get('number', 0))))


def refresh_mergeable(repo: str, pr_number: int) -> str:
    for _ in range(3):
        stdout, _, code = run_cmd([
            'gh', 'pr', 'view', str(pr_number),
            '--repo', repo,
            '--json', 'mergeable',
        ])
        if code == 0 and stdout:
            state = str(json.loads(stdout).get('mergeable') or 'UNKNOWN').upper()
            if state != 'UNKNOWN':
                return state
        time.sleep(2)
    return 'UNKNOWN'


def merge_pr(repo: str, pr_number: int) -> bool:
    _, approve_err, approve_code = run_cmd([
        'gh', 'pr', 'review', str(pr_number),
        '--repo', repo,
        '--approve',
    ])
    if approve_code != 0:
        print(f'PR #{pr_number}: aprovação automática ignorada ({approve_err}). Tentando merge direto...')

    stdout, stderr, code = run_cmd([
        'gh', 'pr', 'merge', str(pr_number),
        '--repo', repo,
        '--squash',
        '--delete-branch',
    ])
    if code != 0:
        print(f'PR #{pr_number}: falha ao fazer merge ({stderr}).')
        return False

    print(f'PR #{pr_number}: merge concluído com sucesso. {stdout}')
    return True


def request_dependabot_rebase(repo: str, pr_number: int) -> None:
    stdout, _, code = run_cmd([
        'gh', 'pr', 'view', str(pr_number),
        '--repo', repo,
        '--json', 'comments',
    ])
    if code == 0 and stdout:
        comments = json.loads(stdout).get('comments') or []
        if comments and '@dependabot rebase' in str(comments[-1].get('body') or ''):
            print(f'PR #{pr_number}: rebase já solicitado anteriormente.')
            return

    _, stderr, comment_code = run_cmd([
        'gh', 'pr', 'comment', str(pr_number),
        '--repo', repo,
        '--body', '@dependabot rebase',
    ])
    if comment_code == 0:
        print(f'PR #{pr_number}: conflito detectado — @dependabot rebase solicitado.')
    else:
        print(f'PR #{pr_number}: não foi possível solicitar rebase ({stderr}).')


def main() -> None:
    repo = os.environ.get('REPO', '').strip()
    if not repo:
        print('Erro: variável de ambiente REPO não definida.')
        sys.exit(1)

    raw_required = os.environ.get('REQUIRED_CHECKS', REQUIRED_CHECK_NAME).strip()
    required_checks = [c.strip() for c in raw_required.split(',') if c.strip()] or [REQUIRED_CHECK_NAME]

    prs = fetch_open_dependabot_prs(repo)
    print(f'PRs abertos do Dependabot encontrados: {len(prs)}')

    merged_any = False
    for pr in prs:
        number = int(pr['number'])
        title = pr.get('title', '')
        security_tag = ' [SECURITY]' if is_security_pr(pr) else ''

        if merged_any or str(pr.get('mergeable') or 'UNKNOWN').upper() == 'UNKNOWN':
            pr['mergeable'] = refresh_mergeable(repo, number)

        decision = evaluate_pr(pr, required_checks)
        print(f'PR #{number}{security_tag} ("{title}") -> decisão: {decision}')

        if decision == 'MERGE':
            if merge_pr(repo, number):
                merged_any = True
            elif refresh_mergeable(repo, number) == 'CONFLICTING':
                request_dependabot_rebase(repo, number)
        elif decision == 'REBASE':
            request_dependabot_rebase(repo, number)

    write_github_output('merged', 'true' if merged_any else 'false')
    if merged_any:
        print('Pelo menos um PR do Dependabot foi aceito automaticamente.')
    else:
        print('Nenhum PR elegível para auto-merge neste momento.')


if __name__ == '__main__':
    main()

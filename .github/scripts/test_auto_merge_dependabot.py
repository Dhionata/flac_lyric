import importlib.util
import pathlib
import unittest

SCRIPT_PATH = pathlib.Path(__file__).with_name('auto-merge-dependabot.py')
SPEC = importlib.util.spec_from_file_location('auto_merge_dependabot', SCRIPT_PATH)
assert SPEC is not None and SPEC.loader is not None
auto_merge = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(auto_merge)


class AutoMergeDependabotTests(unittest.TestCase):
    def _base_pr(self, **overrides):
        pr = {
            'number': 10,
            'title': 'chore(deps): bump dependencies',
            'author': {'login': 'dependabot', 'is_bot': True},
            'isDraft': False,
            'mergeable': 'MERGEABLE',
            'statusCheckRollup': [
                {'name': 'Run Automated Tests', 'status': 'COMPLETED', 'conclusion': 'SUCCESS'},
            ],
        }
        pr.update(overrides)
        return pr

    def test_merges_when_dependabot_and_required_tests_pass(self) -> None:
        self.assertEqual(auto_merge.evaluate_pr(self._base_pr()), 'MERGE')
        self.assertEqual(
            auto_merge.evaluate_pr(self._base_pr(author={'login': 'dependabot[bot]', 'is_bot': True})),
            'MERGE',
        )
        self.assertEqual(
            auto_merge.evaluate_pr(self._base_pr(author={'login': 'app/dependabot'})),
            'MERGE',
        )

    def test_skips_non_dependabot_or_non_bot_author(self) -> None:
        pr = self._base_pr(author={'login': 'some-user', 'is_bot': False})
        self.assertEqual(auto_merge.evaluate_pr(pr), 'SKIP_AUTHOR')

        impostor = self._base_pr(author={'login': 'dependabot', 'is_bot': False})
        self.assertEqual(auto_merge.evaluate_pr(impostor), 'SKIP_AUTHOR')

    def test_skips_draft_pr(self) -> None:
        pr = self._base_pr(isDraft=True)
        self.assertEqual(auto_merge.evaluate_pr(pr), 'SKIP_DRAFT')

    def test_skips_when_tests_failed_or_in_progress(self) -> None:
        failed_pr = self._base_pr(statusCheckRollup=[
            {'name': 'Run Automated Tests', 'status': 'COMPLETED', 'conclusion': 'FAILURE'},
        ])
        self.assertEqual(auto_merge.evaluate_pr(failed_pr), 'SKIP_CHECKS')

        running_pr = self._base_pr(statusCheckRollup=[
            {'name': 'Run Automated Tests', 'status': 'IN_PROGRESS', 'conclusion': ''},
        ])
        self.assertEqual(auto_merge.evaluate_pr(running_pr), 'SKIP_CHECKS')

        missing_required = self._base_pr(statusCheckRollup=[
            {'name': 'Other Check', 'status': 'COMPLETED', 'conclusion': 'SUCCESS'},
        ])
        self.assertEqual(auto_merge.evaluate_pr(missing_required), 'SKIP_CHECKS')

    def test_requests_rebase_when_conflicting(self) -> None:
        pr = self._base_pr(mergeable='CONFLICTING')
        self.assertEqual(auto_merge.evaluate_pr(pr), 'REBASE')


if __name__ == '__main__':
    unittest.main()


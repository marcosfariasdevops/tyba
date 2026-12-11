import os
import sys
import unittest

sys.path.insert(0, os.path.join(os.path.dirname(__file__), "..", "scripts"))
import scan  # noqa: E402

NOW = 1_800_000_000
DAY = 86400
CFG = {"remote": "origin", "forge": "github", "integration": "dev", "default": "master", "keep": [], "stale_days": 30}


def facts(local=(), remote=(), worktrees=None):
    return {
        "local": list(local),
        "remote": list(remote),
        "remote_refs": {"origin/dev", "origin/master"} | {f"origin/{r['name']}" for r in remote},
        "worktrees": worktrees if worktrees is not None else [{"path": "/repo", "branch": "dev", "main": True, "dirty": False}],
    }


def branch(name, sha, **kw):
    return {"name": name, "sha": sha, "upstream": f"origin/{name}", "gone": False, "ahead": 0, "behind": 0, "date": NOW, **kw}


def pr(n, head, state, sha, body="", base="dev"):
    return {"number": n, "state": state, "head": head, "head_sha": sha, "base": base, "title": f"pr {n}", "body": body, "updated": NOW}


def ancestors(pairs):
    return lambda sha, ref: (sha, ref) in pairs


def by_id(actions):
    return {a["id"]: a for a in actions}


class IssueRefs(unittest.TestCase):
    def test_closing_keywords_and_branch_number(self):
        closing, weak = scan.issue_refs(pr(9, "feat/4-x", "merged", "a", body="Closes #5, #6 and #7\nRefs #8\nfixes: #10"))
        self.assertEqual(closing, {4, 5, 6, 7, 10})
        self.assertEqual(weak, {8})

    def test_own_number_ignored(self):
        closing, _ = scan.issue_refs(pr(9, "fix/9-x", "merged", "a"))
        self.assertEqual(closing, set())


class ParseRemote(unittest.TestCase):
    def test_forms(self):
        self.assertEqual(scan.parse_remote("git@github.com:o/r.git"), ("github", "o", "r"))
        self.assertEqual(scan.parse_remote("http://localhost:3000/o/r.git"), ("gitea", "o", "r"))
        self.assertEqual(scan.parse_remote("ssh://git@host:2222/o/r"), ("gitea", "o", "r"))


class Classify(unittest.TestCase):
    def run_plan(self, f, prs=(), issues=(), anc=frozenset()):
        return by_id(scan.classify(f, list(prs), list(issues), CFG, ancestors(anc), NOW))

    def test_branch_in_base_deleted(self):
        a = self.run_plan(facts([branch("feat/1-a", "s1")]), anc={("s1", "origin/dev")})
        self.assertEqual(a["branch:feat/1-a"]["level"], "safe")
        self.assertEqual(a["branch:feat/1-a"]["commands"], [["git", "branch", "-D", "feat/1-a"]])

    def test_squash_merged_branch_deleted(self):
        a = self.run_plan(facts([branch("feat/1-a", "s1")]), prs=[pr(2, "feat/1-a", "merged", "s1")])
        self.assertEqual(a["branch:feat/1-a"]["commands"], [["git", "branch", "-D", "feat/1-a"]])

    def test_commits_after_merge_ask(self):
        a = self.run_plan(facts([branch("feat/1-a", "s2")]), prs=[pr(2, "feat/1-a", "merged", "s1")])
        self.assertEqual(a["branch:feat/1-a"]["level"], "ask")

    def test_open_pr_keeps_branch_and_issue(self):
        a = self.run_plan(facts([branch("feat/1-a", "s1")], [{"name": "feat/1-a", "sha": "s1", "date": NOW}]),
                          prs=[pr(2, "feat/1-a", "open", "s1")], issues=[{"number": 1, "title": "a", "updated": NOW}],
                          anc={("s1", "origin/dev")})
        self.assertEqual(a, {"pr:2": a["pr:2"]})
        self.assertEqual(a["pr:2"]["level"], "ask")

    def test_clean_worktree_removed_dirty_asked(self):
        wts = [{"path": "/repo", "branch": "dev", "main": True, "dirty": False},
               {"path": "/wt/a", "branch": "feat/1-a", "main": False, "dirty": False},
               {"path": "/wt/b", "branch": "feat/2-b", "main": False, "dirty": True}]
        a = self.run_plan(facts([branch("feat/1-a", "s1"), branch("feat/2-b", "s2")], worktrees=wts),
                          prs=[pr(3, "feat/1-a", "merged", "s1"), pr(4, "feat/2-b", "merged", "s2")])
        self.assertEqual(a["branch:feat/1-a"]["level"], "safe")
        self.assertEqual(a["branch:feat/1-a"]["commands"][0], ["git", "worktree", "remove", "/wt/a"])
        self.assertEqual(a["branch:feat/2-b"]["level"], "ask")

    def test_fresh_branch_in_worktree_without_pr_asked(self):
        wts = [{"path": "/repo", "branch": "dev", "main": True, "dirty": False},
               {"path": "/wt/a", "branch": "feat/1-a", "main": False, "dirty": False}]
        a = self.run_plan(facts([branch("feat/1-a", "s1", upstream="")], worktrees=wts), anc={("s1", "origin/dev")})
        self.assertEqual(a["branch:feat/1-a"]["level"], "ask")

    def test_main_checkout_switched_after_asking(self):
        wts = [{"path": "/repo", "branch": "feat/1-a", "main": True, "dirty": False}]
        a = self.run_plan(facts([branch("feat/1-a", "s1")], worktrees=wts), anc={("s1", "origin/dev")})
        self.assertEqual(a["branch:feat/1-a"]["level"], "ask")
        self.assertEqual(a["branch:feat/1-a"]["commands"], [
            ["git", "-C", "/repo", "switch", "dev"],
            ["git", "-C", "/repo", "merge", "--ff-only", "origin/dev"],
            ["git", "branch", "-D", "feat/1-a"]])

    def test_dirty_main_checkout_only_reported(self):
        wts = [{"path": "/repo", "branch": "feat/1-a", "main": True, "dirty": True}]
        a = self.run_plan(facts([branch("feat/1-a", "s1")], worktrees=wts), anc={("s1", "origin/dev")})
        self.assertEqual(a["branch:feat/1-a"]["level"], "info")
        self.assertEqual(a["branch:feat/1-a"]["commands"], [])

    def test_fast_forwards_come_first(self):
        acts = scan.classify(facts([branch("chore/1-a", "s1"), branch("dev", "d", behind=2)], worktrees=[]), [], [], CFG,
                             ancestors({("s1", "origin/dev")}), NOW)
        self.assertEqual([a["id"] for a in acts], ["ff:dev", "branch:chore/1-a"])

    def test_protected_branch_fast_forwarded(self):
        a = self.run_plan(facts([branch("dev", "d", behind=3), branch("master", "m", behind=1, ahead=1)], worktrees=[]))
        self.assertEqual(a["ff:dev"]["commands"], [["git", "fetch", "origin", "dev:dev"]])
        self.assertNotIn("ff:master", a)
        self.assertNotIn("branch:dev", a)

    def test_remote_branches(self):
        remote = [{"name": "feat/1-a", "sha": "s1", "date": NOW}, {"name": "feat/2-b", "sha": "s2", "date": NOW},
                  {"name": "old", "sha": "s3", "date": NOW - 90 * DAY}, {"name": "dev", "sha": "d", "date": NOW}]
        a = self.run_plan(facts(remote=remote), prs=[pr(5, "feat/1-a", "merged", "s1"), pr(6, "feat/2-b", "closed", "s2")])
        self.assertEqual(a["remote:feat/1-a"]["commands"], [["git", "push", "origin", "--delete", "feat/1-a"]])
        self.assertEqual(a["remote:feat/2-b"]["level"], "ask")
        self.assertEqual(a["remote:old"]["level"], "info")
        self.assertNotIn("remote:dev", a)

    def test_issues(self):
        issues = [{"number": n, "title": str(n), "updated": NOW} for n in (1, 2, 3)] + [{"number": 4, "title": "old", "updated": NOW - 60 * DAY}]
        prs = [pr(10, "feat/1-a", "merged", "x"), pr(11, "chore/x", "merged", "y", body="Refs #2"), pr(12, "feat/3-c", "closed", "z")]
        a = self.run_plan(facts(), prs=prs, issues=issues)
        self.assertEqual(a["issue:1"]["level"], "safe")
        self.assertEqual(a["issue:1"]["commands"], [["gh", "issue", "close", "1", "--comment", "Done in #10, merged."]])
        self.assertEqual(a["issue:2"]["level"], "ask")
        self.assertNotIn("issue:3", a)
        self.assertEqual(a["issue:4"]["level"], "info")

    def test_gitea_commands(self):
        cfg = dict(CFG, forge="gitea")
        a = by_id(scan.classify(facts(), [pr(10, "feat/1-a", "merged", "x")], [{"number": 1, "title": "a", "updated": NOW}], cfg, ancestors(set()), NOW))
        self.assertEqual(a["issue:1"]["commands"], [["tea", "comment", "1", "Done in #10, merged."], ["tea", "issues", "close", "1"]])


if __name__ == "__main__":
    unittest.main()

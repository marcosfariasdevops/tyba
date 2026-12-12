import os
import sys
import unittest

sys.path.insert(0, os.path.join(os.path.dirname(__file__), "..", "scripts"))
from watch import WIP, ci_gitea, ci_github, line, parse_remote  # noqa: E402


class RemoteTest(unittest.TestCase):
    def test_forgejo_http(self):
        self.assertEqual(parse_remote("http://localhost:3000/me/tyba.git\n"), ("gitea", "http://localhost:3000", "me", "tyba"))

    def test_github_https_and_ssh(self):
        self.assertEqual(parse_remote("https://github.com/o/r"), ("github", "https://github.com", "o", "r"))
        self.assertEqual(parse_remote("git@github.com:o/r.git"), ("github", "https://github.com", "o", "r"))

    def test_credentials_in_url_are_dropped(self):
        self.assertEqual(parse_remote("https://user:tok@forge.example/o/r.git")[1], "https://forge.example")

    def test_unreadable_url(self):
        with self.assertRaises(ValueError):
            parse_remote("not a url")


class CiTest(unittest.TestCase):
    def test_github_rollup(self):
        run = lambda status, conclusion=None: {"__typename": "CheckRun", "name": "ci", "status": status, "conclusion": conclusion}
        self.assertEqual(ci_github([])[0], "none")
        self.assertEqual(ci_github([run("IN_PROGRESS")])[0], "pending")
        self.assertEqual(ci_github([run("COMPLETED", "SUCCESS"), run("COMPLETED", "SKIPPED")])[0], "success")
        self.assertEqual(ci_github([run("COMPLETED", "FAILURE"), run("IN_PROGRESS")]), ("failure", ["ci"]))
        self.assertEqual(ci_github([{"__typename": "StatusContext", "context": "x", "state": "PENDING"}])[0], "pending")

    def test_gitea_status(self):
        self.assertEqual(ci_gitea({"state": "", "statuses": None})[0], "none")
        self.assertEqual(ci_gitea({"statuses": [{"status": "pending"}]})[0], "pending")
        state, failing = ci_gitea({"statuses": [{"status": "failure", "context": "ci / check", "target_url": "http://f/run/1"}]})
        self.assertEqual((state, failing), ("failure", ["ci / check http://f/run/1"]))


class LineTest(unittest.TestCase):
    def test_wip_titles(self):
        for t in ("WIP: x", "wip: x", "[WIP] x", "Draft: x"):
            self.assertTrue(WIP.match(t), t)
        self.assertFalse(WIP.match("feat: wipe cache"))

    def test_line_names_failing_checks(self):
        s = {"state": "open", "ci": "failure", "wip": False, "title": "feat: x", "failing": ["ci"], "url": "u"}
        self.assertEqual(line(5, s), 'PR 5 open ci=failure "feat: x" failing: ci u')


if __name__ == "__main__":
    unittest.main()

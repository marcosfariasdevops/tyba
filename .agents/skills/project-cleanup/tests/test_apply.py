import json
import os
import subprocess
import sys
import tempfile
import unittest
from contextlib import redirect_stdout
from io import StringIO

sys.path.insert(0, os.path.join(os.path.dirname(__file__), "..", "scripts"))
import apply  # noqa: E402

ACTIONS = [
    {"id": "branch:a", "level": "safe", "what": "delete a", "reason": "", "commands": [["git", "branch", "-d", "a"]]},
    {"id": "issue:1", "level": "ask", "what": "close 1", "reason": "", "commands": [["x", "1"], ["y", "1"]]},
    {"id": "branch:b", "level": "info", "what": "b", "reason": "", "commands": []},
]


class Apply(unittest.TestCase):
    def setUp(self):
        fd, self.path = tempfile.mkstemp(suffix=".json")
        with os.fdopen(fd, "w") as f:
            json.dump({"actions": ACTIONS}, f)
        self.calls = []

    def tearDown(self):
        os.unlink(self.path)

    def runner(self, fail=()):
        def run(cmd, **_):
            self.calls.append(cmd)
            return subprocess.CompletedProcess(cmd, 1 if cmd[0] in fail else 0, "", "boom")
        return run

    def main(self, *args, fail=()):
        with redirect_stdout(StringIO()) as out:
            code = apply.main([self.path, *args], runner=self.runner(fail))
        return code, out.getvalue()

    def test_safe_only(self):
        code, _ = self.main("--safe")
        self.assertEqual((code, self.calls), (0, [["git", "branch", "-d", "a"]]))

    def test_ids_and_info_skipped(self):
        self.main("--ids", "issue:1,branch:b")
        self.assertEqual(self.calls, [["x", "1"], ["y", "1"]])

    def test_failure_stops_the_action(self):
        code, out = self.main("--ids", "issue:1", fail=("x",))
        self.assertEqual((code, self.calls), (1, [["x", "1"]]))
        self.assertIn("FAILED", out)

    def test_dry_run(self):
        _, out = self.main("--safe", "--dry-run")
        self.assertEqual(self.calls, [])
        self.assertIn("would run: git branch -d a", out)

    def test_unknown_id(self):
        with self.assertRaises(SystemExit):
            self.main("--ids", "nope")


if __name__ == "__main__":
    unittest.main()

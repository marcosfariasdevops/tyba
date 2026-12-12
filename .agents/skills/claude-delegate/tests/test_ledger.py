# SPDX-License-Identifier: GPL-3.0-or-later
import io
import os
import subprocess
import sys
import tempfile
import unittest
from contextlib import redirect_stdout

sys.path.insert(0, os.path.join(os.path.dirname(__file__), "..", "scripts"))
import ledger  # noqa: E402
import scope  # noqa: E402

SPEC = {"model": "m-1", "effort": "low"}


def repo():
    root = tempfile.mkdtemp()
    subprocess.run(["git", "init", "-q", root], check=True)
    with open(os.path.join(root, "a.txt"), "w", encoding="utf-8") as fh:
        fh.write("a")
    subprocess.run(["git", "-C", root, "add", "-A"], check=True)
    subprocess.run(["git", "-C", root, "-c", "user.name=t", "-c", "user.email=t@t", "commit", "-qm", "i"], check=True)
    return root


class LedgerTest(unittest.TestCase):
    def setUp(self):
        self.root = repo()
        self.env = {}

    def entry(self, handoff, **kw):
        e = ledger.new_entry("codex", "easy", SPEC, read_only=False, base=ledger.head(self.root), handoff=handoff,
                             scope=scope.Scope(write=["src"]), read_block=True, check="make", **kw)
        e["result"] = {"secs": 1.5, "input_tokens": 100, "cached_tokens": 80, "output_tokens": 5}
        return e

    def test_handoff_is_kept_once_by_hash(self):
        d = ledger.save_handoff(self.root, "do it")
        self.assertEqual(d, ledger.save_handoff(self.root, "do it"))
        self.assertEqual(ledger.load_handoff(self.root, d), "do it")
        with self.assertRaisesRegex(ValueError, "not kept"):
            ledger.load_handoff(self.root, "0" * 64)

    def test_record_and_find(self):
        e = self.entry("abc")
        path = ledger.record(self.root, e, self.env)
        self.assertEqual(path, os.path.join(self.root, ".agent-delegate", "ledger.jsonl"))
        self.assertEqual(ledger.find(self.root, e["id"], self.env)["scope"], {"name": None, "write": ["src"],
                                                                              "read": []})
        self.assertTrue(ledger.find(self.root, e["id"], self.env)["read_block"])

    def test_env_moves_the_ledger(self):
        target = os.path.join(tempfile.mkdtemp(), "l.jsonl")
        self.assertEqual(ledger.record(self.root, self.entry("x"), {"AGENT_DELEGATE_LEDGER": target}), target)

    def test_same_task_groups_by_handoff(self):
        first, other, again = self.entry("aaa111"), self.entry("bbb222"), self.entry("aaa111", replay_of="x")
        for e in (first, other, again):
            ledger.record(self.root, e, self.env)
        ids = [e["id"] for e in ledger.same_task(self.root, first["id"], self.env)]
        self.assertEqual(ids, [first["id"], again["id"]])
        self.assertEqual(len(ledger.same_task(self.root, "aaa", self.env)), 2)

    def test_no_scope_means_no_read_block(self):
        e = ledger.new_entry("claude", "easy", SPEC, read_only=False, base=None, handoff=None, scope=None,
                             read_block=True, check=None)
        self.assertEqual((e["scope"], e["read_block"]), (None, False))

    def test_compare_prints_a_table(self):
        e = self.entry("abc")
        e["result"]["cost_usd"] = 0.1234
        e["check_passed"] = True
        ledger.record(self.root, e, self.env)
        buf = io.StringIO()
        with redirect_stdout(buf):
            self.assertEqual(ledger.main(["--cwd", self.root, "compare", e["id"]]), 0)
        self.assertIn("0.123", buf.getvalue())
        self.assertIn("pass", buf.getvalue())

    def test_worktree_gets_local_files_and_setup(self):
        with open(os.path.join(self.root, ".gitignore"), "w", encoding="utf-8") as fh:
            fh.write("local.properties\nbuild/\n")
        subprocess.run(["git", "-C", self.root, "add", ".gitignore"], check=True)
        subprocess.run(["git", "-C", self.root, "-c", "user.name=t", "-c", "user.email=t@t", "commit", "-qm", "g"],
                       check=True)
        with open(os.path.join(self.root, "local.properties"), "w", encoding="utf-8") as fh:
            fh.write("sdk.dir=/sdk")
        os.makedirs(os.path.join(self.root, "build"))
        with ledger.worktree_at(self.root, ledger.head(self.root), setup="touch ready") as path:
            self.assertTrue(os.path.isfile(os.path.join(path, "local.properties")))
            self.assertTrue(os.path.isfile(os.path.join(path, "ready")))
            self.assertFalse(os.path.exists(os.path.join(path, "build")))
        with self.assertRaisesRegex(ValueError, "setup failed"):
            with ledger.worktree_at(self.root, ledger.head(self.root), setup="false"):
                pass

    def test_worktree_at_base_is_removed(self):
        with ledger.worktree_at(self.root, ledger.head(self.root)) as path:
            self.assertTrue(os.path.isfile(os.path.join(path, "a.txt")))
        self.assertFalse(os.path.exists(path))


if __name__ == "__main__":
    unittest.main()

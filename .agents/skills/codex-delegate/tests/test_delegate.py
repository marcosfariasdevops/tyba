# SPDX-License-Identifier: GPL-3.0-or-later
import io
import json
import os
import subprocess
import sys
import tempfile
import tomllib
import unittest
from contextlib import redirect_stderr, redirect_stdout

sys.path.insert(0, os.path.join(os.path.dirname(__file__), "..", "scripts"))
import delegate  # noqa: E402
import ledger  # noqa: E402


class TiersTest(unittest.TestCase):
    def test_defaults_when_no_file(self):
        self.assertEqual(delegate.load_tiers("/nonexistent/tiers.json"), delegate.DEFAULT_TIERS)

    def test_override_merges_per_tier(self):
        with tempfile.NamedTemporaryFile("w", suffix=".json", delete=False) as fh:
            json.dump({"easy": {"model": "small-model"}}, fh)
        try:
            tiers = delegate.load_tiers(fh.name)
        finally:
            os.unlink(fh.name)
        self.assertEqual(tiers["easy"], {"model": "small-model", "effort": "low"})
        self.assertEqual(tiers["hard"], delegate.DEFAULT_TIERS["hard"])

    def test_rejects_unknown_tier_and_bad_effort(self):
        for bad in ({"huge": {"model": "x"}}, {"hard": {"effort": "ultra"}},
                    {"hard": {"effort": "persistent"}}, {"easy": {"effort": "minimal"}}):
            with tempfile.NamedTemporaryFile("w", suffix=".json", delete=False) as fh:
                json.dump(bad, fh)
            try:
                with self.assertRaises(ValueError):
                    delegate.load_tiers(fh.name)
            finally:
                os.unlink(fh.name)

    def test_accepts_max_effort(self):
        with tempfile.NamedTemporaryFile("w", suffix=".json", delete=False) as fh:
            json.dump({"hard": {"effort": "max"}}, fh)
        try:
            self.assertEqual(delegate.load_tiers(fh.name)["hard"]["effort"], "max")
        finally:
            os.unlink(fh.name)

    def test_path_precedence(self):
        self.assertEqual(delegate.tiers_path("a.json", {"CODEX_DELEGATE_TIERS": "b.json"}), "a.json")
        self.assertEqual(delegate.tiers_path(None, {"CODEX_DELEGATE_TIERS": "b.json"}), "b.json")
        self.assertEqual(delegate.tiers_path(None, {}, "/h"), "/h/.config/codex-delegate/tiers.json")

    def test_escalate(self):
        self.assertEqual(delegate.escalate("easy"), "medium")
        self.assertEqual(delegate.escalate("medium"), "hard")
        self.assertIsNone(delegate.escalate("hard"))


class CompanionTest(unittest.TestCase):
    def test_env_wins(self):
        self.assertEqual(delegate.find_companion({"CODEX_COMPANION": "/x.mjs"}, "/h"), "/x.mjs")

    def test_picks_highest_version(self):
        with tempfile.TemporaryDirectory() as home:
            for v in ("1.0.10", "1.0.9"):
                d = os.path.join(home, ".claude", "plugins", "cache", "openai-codex", "codex", v, "scripts")
                os.makedirs(d)
                open(os.path.join(d, "codex-companion.mjs"), "w").close()
            self.assertIn("/1.0.10/", delegate.find_companion({}, home))

    def test_none_when_missing(self):
        with tempfile.TemporaryDirectory() as home:
            self.assertIsNone(delegate.find_companion({}, home))


class CommandTest(unittest.TestCase):
    def test_write_by_default(self):
        cmd = delegate.build_command("/c.mjs", {"model": "m", "effort": "low"}, "/w", "/p.md")
        self.assertEqual(cmd, ["node", "/c.mjs", "task", "--cwd", "/w", "--prompt-file", "/p.md",
                               "--model", "m", "--effort", "low", "--write"])

    def test_read_only_background_json(self):
        cmd = delegate.build_command("/c.mjs", {"model": "m", "effort": "high"}, "/w", "/p.md",
                                     write=False, background=True, as_json=True)
        self.assertNotIn("--write", cmd)
        self.assertEqual(cmd[-2:], ["--background", "--json"])

    def test_dry_run_prints_tier_model(self):
        with tempfile.TemporaryDirectory() as d:
            prompt = os.path.join(d, "p.md")
            open(prompt, "w").close()
            os.environ["CODEX_COMPANION"] = "/c.mjs"
            os.environ["CODEX_DELEGATE_TIERS"] = os.path.join(d, "none.json")
            out = io.StringIO()
            try:
                with redirect_stdout(out):
                    code = delegate.main(["hard", "--prompt-file", prompt, "--cwd", d, "--dry-run"])
            finally:
                del os.environ["CODEX_COMPANION"], os.environ["CODEX_DELEGATE_TIERS"]
        self.assertEqual(code, 0)
        self.assertIn('exec -C ', out.getvalue())
        self.assertIn('-m gpt-6.2-sol -c model_reasoning_effort="high"', out.getvalue())
        self.assertIn("-s workspace-write <handoff>", out.getvalue())

    def test_background_goes_through_the_plugin(self):
        with tempfile.TemporaryDirectory() as d:
            prompt = os.path.join(d, "p.md")
            open(prompt, "w").close()
            os.environ["CODEX_COMPANION"] = "/c.mjs"
            out = io.StringIO()
            try:
                with redirect_stdout(out):
                    code = delegate.main(["easy", "--prompt-file", prompt, "--cwd", d, "--dry-run", "--background",
                                          "--tiers", "/nonexistent"])
            finally:
                del os.environ["CODEX_COMPANION"]
        self.assertEqual(code, 0)
        self.assertIn("/c.mjs task", out.getvalue())
        self.assertIn("--background", out.getvalue())

    def test_next_from_top_exits_1(self):
        out = io.StringIO()
        with redirect_stdout(out):
            self.assertEqual(delegate.main(["--next", "hard"]), 1)
        self.assertEqual(out.getvalue().strip(), "none")


class ExecCommandTest(unittest.TestCase):
    spec = {"model": "m", "effort": "low"}
    plan = {"write": ["app"], "outputs": ["desktop/build"], "deny_write": ["core"], "deny_read": ["docs", "x.md"]}

    def overrides(self, cmd):
        return [cmd[i + 1] for i, c in enumerate(cmd) if c == "-c"]

    def test_unscoped_uses_the_legacy_sandbox(self):
        cmd = delegate.exec_command("codex", self.spec, "go", "/w")
        self.assertEqual(cmd[:6], ["codex", "exec", "-C", "/w", "--json", "-m"])
        self.assertIn("workspace-write", cmd)
        self.assertEqual(delegate.exec_command("codex", self.spec, "go", "/w", write=False)[-2], "read-only")
        self.assertEqual(cmd[-1], "go")

    def test_scope_becomes_a_permission_profile(self):
        cmd = delegate.exec_command("codex", self.spec, "go", "/w", plan=self.plan)
        self.assertNotIn("-s", cmd)
        parsed = tomllib.loads("\n".join(self.overrides(cmd)[2:4]).replace("permissions.delegate.filesystem",
                                                                            "fs", 1))
        self.assertEqual(parsed["default_permissions"], "delegate")
        self.assertEqual(parsed["fs"][":root"], "read")
        self.assertEqual(parsed["fs"]["/w"], {"app": "write", "desktop/build": "write", "docs": "deny",
                                              "x.md": "deny"})

    def test_read_only_scope_writes_nothing_in_the_tree(self):
        fs = delegate.filesystem_profile("/w", self.plan, write=False)
        self.assertEqual(fs["/w"], {"docs": "deny", "x.md": "deny"})

    def test_check_adds_an_approved_mcp_server(self):
        cmd = delegate.exec_command("codex", self.spec, "go", "/w", check="make test")
        joined = "\n".join(self.overrides(cmd))
        parsed = tomllib.loads(joined)
        server = parsed["mcp_servers"]["delegate_check"]
        self.assertEqual(server["args"][1:], ["/w", "make test"])
        self.assertEqual(server["default_tools_approval_mode"], "approve")


FAKE = r'''#!/usr/bin/env python3
import json, os, sys
with open(os.environ["FAKE_ARGV"], "w") as fh:
    json.dump(sys.argv[1:], fh)
touch = os.environ.get("FAKE_TOUCH")
if touch:
    with open(touch, "a") as fh:
        fh.write("changed")
for e in ({"type": "thread.started", "thread_id": "t1"},
          {"type": "item.completed", "item": {"type": "command_execution", "command": "ls"}},
          {"type": "item.completed", "item": {"type": "agent_message", "text": "done"}},
          {"type": "turn.completed", "usage": {"input_tokens": 100, "cached_input_tokens": 80,
                                               "output_tokens": 5}}):
    print(json.dumps(e))
'''


def git_repo():
    root = tempfile.mkdtemp()
    subprocess.run(["git", "init", "-q", root], check=True)
    for rel in ("app/Main.kt", "core/Core.kt", "docs/guide.md", "README.md"):
        os.makedirs(os.path.dirname(os.path.join(root, rel)), exist_ok=True)
        with open(os.path.join(root, rel), "w", encoding="utf-8") as fh:
            fh.write("x")
    subprocess.run(["git", "-C", root, "add", "-A"], check=True)
    subprocess.run(["git", "-C", root, "-c", "user.name=t", "-c", "user.email=t@t", "commit", "-qm", "i"], check=True)
    return root


class ScopedRunTest(unittest.TestCase):
    def setUp(self):
        self.root = git_repo()
        tmp = tempfile.mkdtemp()
        self.fake = os.path.join(tmp, "codex")
        with open(self.fake, "w", encoding="utf-8") as fh:
            fh.write(FAKE)
        os.chmod(self.fake, 0o755)
        self.argv_file = os.path.join(tmp, "argv.json")
        self.prompt = os.path.join(tmp, "handoff.md")
        with open(self.prompt, "w", encoding="utf-8") as fh:
            fh.write("add a thing")
        self.env = {"CODEX_BIN": self.fake, "FAKE_ARGV": self.argv_file}

    def main(self, argv, touch=None):
        env = dict(self.env, **({"FAKE_TOUCH": os.path.join(self.root, touch)} if touch else {}))
        old = {k: os.environ.get(k) for k in env}
        os.environ.update(env)
        out, err = io.StringIO(), io.StringIO()
        try:
            with redirect_stdout(out), redirect_stderr(err):
                code = delegate.main(argv + ["--cwd", self.root, "--tiers", "/nonexistent"])
        finally:
            for k, v in old.items():
                if v is None:
                    os.environ.pop(k, None)
                else:
                    os.environ[k] = v
        return code, out.getvalue(), err.getvalue()

    def run_unit(self, extra, touch=None):
        return self.main(["easy", "--prompt-file", self.prompt] + extra, touch)

    def argv(self):
        with open(self.argv_file, encoding="utf-8") as fh:
            return json.load(fh)

    def test_scoped_run_is_enforced_and_recorded(self):
        code, out, _ = self.run_unit(["--write", "app", "--read", "core", "--check", "true"], touch="app/Main.kt")
        self.assertEqual((code, out.strip()), (0, "done"))
        argv = self.argv()
        self.assertIn('default_permissions="delegate"', argv)
        profile = next(c for c in argv if c.startswith("permissions.delegate.filesystem="))
        self.assertIn('"app" = "write"', profile)
        self.assertIn('"docs" = "deny"', profile)
        self.assertNotIn('"core"', profile)
        [entry] = ledger.entries(self.root)
        self.assertEqual((entry["harness"], entry["guard"], entry["check_passed"]), ("codex", [], True))
        self.assertEqual(entry["result"]["input_tokens"], 100)
        self.assertEqual(entry["result"]["cached_tokens"], 80)
        self.assertEqual(entry["result"]["tool_calls"], 1)
        self.assertEqual(entry["result"]["session_id"], "t1")

    def test_write_outside_scope_fails_the_unit(self):
        code, _, err = self.run_unit(["--write", "app"], touch="core/Core.kt")
        self.assertEqual(code, 4)
        self.assertIn("core/Core.kt", err)

    def test_failed_check_fails_the_unit(self):
        self.assertEqual(self.run_unit(["--write", "app", "--check", "false"])[0], 5)

    def test_background_refuses_a_scope(self):
        os.environ["CODEX_COMPANION"] = "/c.mjs"
        try:
            code, _, err = self.run_unit(["--write", "app", "--background"])
        finally:
            del os.environ["CODEX_COMPANION"]
        self.assertEqual(code, 2)
        self.assertIn("#76", err)

    def test_replay_with_another_effort(self):
        self.run_unit(["--write", "app"])
        first = ledger.entries(self.root)[0]
        code, _, _ = self.main(["--replay", first["id"], "--effort", "high"])
        self.assertEqual(code, 0)
        again = ledger.entries(self.root)[1]
        self.assertEqual((again["replay_of"], again["effort"], again["model"]), (first["id"], "high", first["model"]))
        self.assertTrue(again["read_block"])


if __name__ == "__main__":
    unittest.main()

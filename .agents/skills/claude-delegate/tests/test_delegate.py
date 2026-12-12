# SPDX-License-Identifier: GPL-3.0-or-later
import io
import json
import os
import subprocess
import sys
import tempfile
import unittest
from contextlib import redirect_stderr, redirect_stdout

sys.path.insert(0, os.path.join(os.path.dirname(__file__), "..", "scripts"))
import delegate  # noqa: E402
import ledger  # noqa: E402


def write_json(data):
    fh = tempfile.NamedTemporaryFile("w", suffix=".json", delete=False)
    with fh:
        json.dump(data, fh)
    return fh.name


class TiersTest(unittest.TestCase):
    def test_defaults_when_no_file(self):
        self.assertEqual(delegate.load_tiers("/nonexistent/tiers.json"), delegate.DEFAULT_TIERS)

    def test_defaults_are_valid(self):
        for name, spec in delegate.DEFAULT_TIERS.items():
            with self.subTest(tier=name):
                self.assertIn(spec["effort"], delegate.EFFORTS)
                self.assertTrue(spec["model"].startswith("claude-"))

    def test_override_merges_per_tier(self):
        path = write_json({"easy": {"model": "small-model"}})
        try:
            tiers = delegate.load_tiers(path)
        finally:
            os.unlink(path)
        self.assertEqual(tiers["easy"], {"model": "small-model", "effort": delegate.DEFAULT_TIERS["easy"]["effort"]})
        self.assertEqual(tiers["hard"], delegate.DEFAULT_TIERS["hard"])

    def test_rejects_unknown_tier_and_bad_effort(self):
        for bad in ({"huge": {"model": "x"}}, {"hard": {"effort": "ultra"}},
                    {"easy": {"effort": "minimal"}}, {"medium": {"model": ""}}):
            path = write_json(bad)
            try:
                with self.subTest(bad=bad), self.assertRaises(ValueError):
                    delegate.load_tiers(path)
            finally:
                os.unlink(path)

    def test_accepts_max_effort(self):
        path = write_json({"hard": {"effort": "max"}})
        try:
            self.assertEqual(delegate.load_tiers(path)["hard"]["effort"], "max")
        finally:
            os.unlink(path)

    def test_path_precedence(self):
        self.assertEqual(delegate.tiers_path("x.json", env={"CLAUDE_DELEGATE_TIERS": "y.json"}), "x.json")
        self.assertEqual(delegate.tiers_path(None, env={"CLAUDE_DELEGATE_TIERS": "y.json"}), "y.json")
        self.assertEqual(delegate.tiers_path(None, env={}, home="/h"), "/h/.config/claude-delegate/tiers.json")

    def test_escalate(self):
        self.assertEqual(delegate.escalate("easy"), "medium")
        self.assertEqual(delegate.escalate("medium"), "hard")
        self.assertIsNone(delegate.escalate("hard"))


class CommandTest(unittest.TestCase):
    spec = {"model": "m", "effort": "high"}

    def test_write_run(self):
        cmd = delegate.build_command("claude", self.spec, "do it")
        self.assertEqual(cmd, ["claude", "-p", "--model", "m", "--effort", "high",
                               "--permission-mode", "auto", "--permission-prompts", "none", "do it"])

    def test_read_only_uses_plan_mode(self):
        cmd = delegate.build_command("claude", self.spec, "look", write=False, mode="bypassPermissions")
        self.assertEqual(cmd[cmd.index("--permission-mode") + 1], "plan")

    def test_refuses_unattended_modes(self):
        for mode in ("bypassPermissions", "manual", "plan"):
            with self.subTest(mode=mode), self.assertRaises(ValueError):
                delegate.build_command("claude", self.spec, "x", mode=mode)

    def test_json_and_budget(self):
        cmd = delegate.build_command("claude", self.spec, "x", as_json=True, budget=2.5)
        self.assertIn("--output-format", cmd)
        self.assertEqual(cmd[cmd.index("--max-budget-usd") + 1], "2.5")
        self.assertEqual(cmd[-1], "x")

    def test_settings_go_before_the_prompt(self):
        cmd = delegate.build_command("claude", self.spec, "x", settings={"a": 1})
        i = cmd.index("--settings")
        self.assertEqual(json.loads(cmd[i + 1]), {"a": 1})
        self.assertIn("--strict-mcp-config", cmd)
        self.assertEqual(cmd[-1], "x")

    def test_background(self):
        cmd = delegate.build_command("claude", self.spec, "x", background=True, as_json=True)
        self.assertEqual(cmd[1], "--bg")
        self.assertNotIn("-p", cmd)
        self.assertNotIn("--permission-prompts", cmd)
        self.assertNotIn("--output-format", cmd)


class SandboxTest(unittest.TestCase):
    def test_write_run_matches_codex_workspace_write(self):
        s = delegate.sandbox_settings("/wt", "/repo/.git")
        sb = s["sandbox"]
        self.assertTrue(sb["enabled"] and sb["failIfUnavailable"] and sb["autoAllowBashIfSandboxed"])
        self.assertFalse(sb["allowUnsandboxedCommands"])
        self.assertEqual(sb["network"], {"allowedDomains": [], "strictAllowlist": True})
        self.assertEqual(sb["filesystem"]["denyWrite"], ["/repo/.git"])
        deny = s["permissions"]["deny"]
        for rule in ("WebFetch", "WebSearch", "Bash(git commit *)", "Bash(git push *)", "Edit(//repo/.git/**)"):
            self.assertIn(rule, deny)
        self.assertNotIn("Edit(//wt/**)", deny)

    def test_read_only_run_denies_the_worktree_too(self):
        s = delegate.sandbox_settings("/wt", "/repo/.git", write=False)
        self.assertEqual(s["sandbox"]["filesystem"]["denyWrite"], ["/repo/.git", "/wt"])
        self.assertIn("Edit(//wt/**)", s["permissions"]["deny"])

    def test_outside_a_repository_and_allowed_domains(self):
        s = delegate.sandbox_settings("/wt", None, domains=["registry.npmjs.org"])
        self.assertEqual(s["sandbox"]["filesystem"]["denyWrite"], [])
        self.assertEqual(s["sandbox"]["network"]["allowedDomains"], ["registry.npmjs.org"])

    def test_git_common_dir(self):
        with tempfile.TemporaryDirectory() as d:
            self.assertIsNone(delegate.git_common_dir(d))


class MainTest(unittest.TestCase):
    def run_main(self, argv):
        out = io.StringIO()
        with redirect_stdout(out):
            code = delegate.main(argv)
        return code, out.getvalue()

    def test_dry_run_prints_command_without_prompt_text(self):
        with tempfile.NamedTemporaryFile("w", suffix=".md", delete=False) as fh:
            fh.write("secret handoff text")
        try:
            code, out = self.run_main(["medium", "--prompt-file", fh.name, "--dry-run", "--tiers", "/nonexistent"])
        finally:
            os.unlink(fh.name)
        self.assertEqual(code, 0)
        spec = delegate.DEFAULT_TIERS["medium"]
        self.assertIn(f"--model {spec['model']} --effort {spec['effort']}", out)
        self.assertNotIn("secret handoff text", out)

    def test_show_tiers(self):
        code, out = self.run_main(["--show-tiers", "--tiers", "/nonexistent"])
        self.assertEqual(code, 0)
        self.assertEqual(json.loads(out), delegate.DEFAULT_TIERS)

    def test_next(self):
        self.assertEqual(self.run_main(["--next", "easy", "--tiers", "/nonexistent"]), (0, "medium\n"))
        self.assertEqual(self.run_main(["--next", "hard", "--tiers", "/nonexistent"]), (1, "none\n"))

    def test_missing_prompt_file(self):
        code, _ = self.run_main(["easy", "--prompt-file", "/nonexistent.md", "--tiers", "/nonexistent"])
        self.assertEqual(code, 2)


FAKE = r'''#!/usr/bin/env python3
import json, os, sys
with open(os.environ["FAKE_ARGV"], "w") as fh:
    json.dump(sys.argv[1:], fh)
touch = os.environ.get("FAKE_TOUCH")
if touch:
    with open(touch, "a") as fh:
        fh.write("changed")
print(json.dumps({"type": "assistant", "message": {"content": [{"type": "tool_use", "name": "Edit", "input": {}}]}}))
print(json.dumps({"type": "result", "result": "done", "num_turns": 3, "total_cost_usd": 0.05, "session_id": "s1",
                  "usage": {"input_tokens": 10, "cache_creation_input_tokens": 20, "cache_read_input_tokens": 70,
                            "output_tokens": 7}}))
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
        self.fake = os.path.join(tmp, "claude")
        with open(self.fake, "w", encoding="utf-8") as fh:
            fh.write(FAKE)
        os.chmod(self.fake, 0o755)
        self.argv_file = os.path.join(tmp, "argv.json")
        self.prompt = os.path.join(tmp, "handoff.md")
        with open(self.prompt, "w", encoding="utf-8") as fh:
            fh.write("add a thing")
        self.env = {"CLAUDE_BIN": self.fake, "FAKE_ARGV": self.argv_file}

    def run_main(self, extra, touch=None):
        env = dict(self.env, **({"FAKE_TOUCH": os.path.join(self.root, touch)} if touch else {}))
        old = {k: os.environ.get(k) for k in env}
        os.environ.update(env)
        out, err = io.StringIO(), io.StringIO()
        try:
            with redirect_stdout(out), redirect_stderr(err):
                code = delegate.main(["easy", "--prompt-file", self.prompt, "--cwd", self.root,
                                      "--tiers", "/nonexistent"] + extra)
        finally:
            for k, v in old.items():
                if v is None:
                    os.environ.pop(k, None)
                else:
                    os.environ[k] = v
        return code, out.getvalue(), err.getvalue()

    def settings(self):
        with open(self.argv_file, encoding="utf-8") as fh:
            argv = json.load(fh)
        return argv, json.loads(argv[argv.index("--settings") + 1])

    def test_scoped_run_is_enforced_and_recorded(self):
        code, out, _ = self.run_main(["--write", "app", "--read", "core", "--check", "true"], touch="app/Main.kt")
        self.assertEqual(code, 0)
        self.assertEqual(out.strip(), "done")
        argv, s = self.settings()
        self.assertEqual(argv[argv.index("--permission-mode") + 1], "dontAsk")
        self.assertIn(f"Edit(/{self.root}/app/**)", s["permissions"]["allow"])
        self.assertIn(delegate.CHECK_TOOL, s["permissions"]["allow"])
        self.assertIn(f"Read(/{self.root}/docs/**)", s["permissions"]["deny"])
        self.assertNotIn(f"Read(/{self.root}/core/**)", s["permissions"]["deny"])
        self.assertIn(os.path.join(self.root, "core"), s["sandbox"]["filesystem"]["denyWrite"])
        self.assertIn("--mcp-config", argv)
        [entry] = ledger.entries(self.root)
        self.assertEqual(entry["harness"], "claude")
        self.assertEqual(entry["scope"]["write"], ["app"])
        self.assertTrue(entry["read_block"])
        self.assertEqual(entry["guard"], [])
        self.assertTrue(entry["check_passed"])
        self.assertEqual(entry["result"]["input_tokens"], 100)
        self.assertEqual(entry["result"]["cached_tokens"], 70)
        self.assertEqual(entry["result"]["tool_calls"], 1)
        self.assertEqual(ledger.load_handoff(self.root, entry["handoff"]), "add a thing")

    def test_write_outside_scope_fails_the_unit(self):
        code, _, err = self.run_main(["--write", "app"], touch="core/Core.kt")
        self.assertEqual(code, 4)
        self.assertIn("core/Core.kt", err)
        self.assertEqual(ledger.entries(self.root)[0]["guard"], ["core/Core.kt"])

    def test_failed_check_fails_the_unit(self):
        code, _, _ = self.run_main(["--write", "app", "--check", "false"])
        self.assertEqual(code, 5)
        self.assertFalse(ledger.entries(self.root)[0]["check_passed"])

    def test_no_read_block_and_no_handoff(self):
        self.run_main(["--write", "app", "--no-read-block", "--no-handoff"])
        _, s = self.settings()
        self.assertFalse(any(r.startswith("Read(") for r in s["permissions"]["deny"]))
        entry = ledger.entries(self.root)[0]
        self.assertFalse(entry["read_block"])
        self.assertIsNone(entry["handoff"])

    def test_unscoped_run_keeps_todays_settings_and_is_recorded(self):
        code, _, _ = self.run_main([])
        self.assertEqual(code, 0)
        argv, s = self.settings()
        self.assertEqual(argv[argv.index("--permission-mode") + 1], "auto")
        self.assertNotIn("allow", s["permissions"])
        self.assertIsNone(ledger.entries(self.root)[0]["scope"])

    def test_no_ledger(self):
        self.run_main(["--no-ledger"])
        self.assertEqual(ledger.entries(self.root), [])

    def test_replay_runs_the_same_handoff_with_other_settings(self):
        self.run_main(["--write", "app", "--check", "true"])
        first = ledger.entries(self.root)[0]
        old = {k: os.environ.get(k) for k in self.env}
        os.environ.update(self.env)
        try:
            with redirect_stdout(io.StringIO()), redirect_stderr(io.StringIO()):
                code = delegate.main(["--replay", first["id"], "--cwd", self.root, "--model", "other-model",
                                      "--no-read-block", "--tiers", "/nonexistent"])
        finally:
            for k, v in old.items():
                if v is None:
                    os.environ.pop(k, None)
                else:
                    os.environ[k] = v
        self.assertEqual(code, 0)
        again = ledger.entries(self.root)[1]
        self.assertEqual(again["replay_of"], first["id"])
        self.assertEqual(again["model"], "other-model")
        self.assertEqual(again["handoff"], first["handoff"])
        self.assertEqual(again["scope"]["write"], ["app"])
        self.assertFalse(again["read_block"])
        self.assertEqual(len(ledger.same_task(self.root, first["id"])), 2)

    def test_named_scope(self):
        with open(os.path.join(self.root, ".agent-scopes.toml"), "w", encoding="utf-8") as fh:
            fh.write('[scope.app]\nwrite = ["app"]\ncheck = "true"\n')
        code, _, _ = self.run_main(["--scope", "app"])
        self.assertEqual(code, 0)
        entry = ledger.entries(self.root)[0]
        self.assertEqual((entry["scope"]["name"], entry["check"]), ("app", "true"))


if __name__ == "__main__":
    unittest.main()

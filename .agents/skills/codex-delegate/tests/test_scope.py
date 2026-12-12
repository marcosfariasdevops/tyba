# SPDX-License-Identifier: GPL-3.0-or-later
import os
import subprocess
import sys
import tempfile
import unittest

sys.path.insert(0, os.path.join(os.path.dirname(__file__), "..", "scripts"))
import scope  # noqa: E402


def git_repo(files):
    root = tempfile.mkdtemp()
    subprocess.run(["git", "init", "-q", root], check=True)
    for rel, text in files.items():
        path = os.path.join(root, rel)
        os.makedirs(os.path.dirname(path), exist_ok=True)
        with open(path, "w", encoding="utf-8") as fh:
            fh.write(text)
    subprocess.run(["git", "-C", root, "add", "-A"], check=True)
    subprocess.run(["git", "-C", root, "-c", "user.name=t", "-c", "user.email=t@t", "commit", "-qm", "init"],
                   check=True)
    return root


FILES = {
    "settings.gradle.kts": "", "README.md": "",
    "app/build.gradle.kts": "", "app/src/Main.kt": "", "app/src/ui/View.kt": "",
    "core/build.gradle.kts": "", "core/src/Core.kt": "",
    "desktop/build.gradle.kts": "", "desktop/src/Desk.kt": "",
    "docs/guide.md": "",
}


class CleanTest(unittest.TestCase):
    def test_normalises(self):
        self.assertEqual(scope.clean("./app/src/**"), "app/src")
        self.assertEqual(scope.clean("app/"), "app")
        self.assertEqual(scope.clean("/app"), "app")

    def test_refuses_escaping_paths(self):
        for bad in ("..", "../other", "app/../../x", ".", ""):
            with self.subTest(bad=bad):
                self.assertEqual(scope.clean(bad), "")


class OutsideTest(unittest.TestCase):
    files = sorted(FILES)

    def test_denies_whole_directories_outside(self):
        self.assertEqual(scope.outside(self.files, ["app", "core"]), ["desktop", "docs"])

    def test_opens_a_subtree_inside_a_denied_directory(self):
        self.assertEqual(scope.outside(self.files, ["app/src/ui"]),
                         ["app/build.gradle.kts", "app/src/Main.kt", "core", "desktop", "docs"])

    def test_root_files_stay_readable_but_not_writable(self):
        self.assertNotIn("README.md", scope.outside(self.files, ["app"]))
        self.assertIn("README.md", scope.outside(self.files, ["app"], keep_root_files=False))


class ScopesFileTest(unittest.TestCase):
    def test_named_scope_widened_inline(self):
        root = git_repo({**FILES, ".agent-scopes.toml":
                         '[scope.android]\nwrite = ["app"]\nread = ["core/"]\ncheck = "./gradlew :app:build"\n'})
        s = scope.resolve_scope(root, "android", write=["docs"])
        self.assertEqual((s.write, s.read, s.check), (["app", "docs"], ["core"], "./gradlew :app:build"))

    def test_unknown_scope_names_the_known_ones(self):
        root = git_repo({**FILES, ".agent-scopes.toml": '[scope.android]\nwrite = ["app"]\n'})
        with self.assertRaisesRegex(ValueError, "android"):
            scope.resolve_scope(root, "web")

    def test_rejects_unknown_keys_and_escaping_paths(self):
        root = git_repo({**FILES, ".agent-scopes.toml": '[scope.x]\nwrite = ["app"]\nexclude = ["y"]\n'})
        with self.assertRaisesRegex(ValueError, "unknown keys"):
            scope.resolve_scope(root, "x")
        with self.assertRaisesRegex(ValueError, "inside it"):
            scope.resolve_scope(git_repo(FILES), write=["../elsewhere"])

    def test_no_file_means_no_named_scopes(self):
        self.assertEqual(scope.load_scopes(git_repo(FILES)), {})


class PlanTest(unittest.TestCase):
    def test_build_outputs_that_exist_stay_writable(self):
        root = git_repo(FILES)
        os.makedirs(os.path.join(root, "desktop", "build"))
        p = scope.plan(root, scope.Scope(write=["app"], read=["core"]))
        self.assertEqual(p["outputs"], ["desktop/build"])
        self.assertIn("desktop/src", p["deny_write"])
        self.assertNotIn("desktop", p["deny_write"])
        self.assertIn("docs", p["deny_read"])
        self.assertNotIn("core", p["deny_read"])

    def test_read_block_off_denies_no_reads(self):
        p = scope.plan(git_repo(FILES), scope.Scope(write=["app"]), read_block=False)
        self.assertEqual(p["deny_read"], [])


class GuardTest(unittest.TestCase):
    def test_flags_changes_outside_write_scope_and_ignores_the_ledger(self):
        root = git_repo(FILES)
        for rel in ("app/src/New.kt", "core/src/Core.kt", ".agent-delegate/ledger.jsonl"):
            os.makedirs(os.path.dirname(os.path.join(root, rel)), exist_ok=True)
            with open(os.path.join(root, rel), "a", encoding="utf-8") as fh:
                fh.write("x")
        self.assertEqual(scope.guard(root, scope.Scope(write=["app"])), ["core/src/Core.kt"])

    def test_changes_from_before_the_run_do_not_count_unless_touched_again(self):
        root = git_repo(FILES)
        for rel in ("docs/guide.md", "README.md"):
            with open(os.path.join(root, rel), "w", encoding="utf-8") as fh:
                fh.write("dirty before")
        before = scope.snapshot(root)
        with open(os.path.join(root, "README.md"), "w", encoding="utf-8") as fh:
            fh.write("touched by the run")
        self.assertEqual(scope.guard(root, scope.Scope(write=["app"]), before), ["README.md"])

    def test_read_only_unit_may_change_nothing(self):
        root = git_repo(FILES)
        with open(os.path.join(root, "README.md"), "w", encoding="utf-8") as fh:
            fh.write("changed")
        self.assertEqual(scope.guard(root, scope.Scope(read=["app"])), ["README.md"])


if __name__ == "__main__":
    unittest.main()

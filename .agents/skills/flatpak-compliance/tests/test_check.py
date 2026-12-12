import glob
import os
import subprocess
import sys
import unittest

from helpers import project, run
from test_scripts import APP, DESKTOP, GOOD_ARGS, GOOD_META, GOOD_MODULES, HEAD

import check

MANIFEST = f"{APP}.yml"
BAD = HEAD + "finish-args:\n  - --socket=session-bus\n  - --filesystem=home\n" + GOOD_MODULES


def clean():
    return {MANIFEST: HEAD + GOOD_ARGS + GOOD_MODULES, f"data/{APP}.metainfo.xml": GOOD_META, f"data/{APP}.desktop": DESKTOP}


class CheckTest(unittest.TestCase):
    def test_groups_by_rule_with_level_and_title(self):
        code, out = run(check, [project({MANIFEST: BAD})])
        self.assertEqual(code, 1)
        self.assertRegex(out, r"SOCK-05 \[must\] .+\(1, references/permissions\.md\)")
        self.assertIn("FS-02 [should]", out)
        self.assertTrue(out.strip().endswith("rule(s)"))

    def test_must_comes_first(self):
        out = run(check, [project({MANIFEST: BAD})])[1]
        levels = [l.split("[", 1)[1].split("]", 1)[0] for l in out.splitlines() if not l.startswith(" ") and "[" in l]
        self.assertEqual(levels, sorted(levels, key=lambda x: x != "must"))

    def test_only_and_must_filters(self):
        root = project({MANIFEST: BAD})
        out = run(check, [root, "--only", "FS"])[1]
        self.assertIn("FS-02", out)
        self.assertNotIn("SOCK-05", out)
        out = run(check, [root, "--must"])[1]
        self.assertNotIn("[should]", out)

    def test_clean_project(self):
        self.assertEqual(run(check, [project(clean())]), (0, "no findings\n"))

    def test_changed_keeps_only_files_in_the_diff(self):
        files = clean()
        files[f"other/{APP}.desktop"] = DESKTOP.replace("Exec=devices", "Exec=flatpak run x")
        root = project(files)
        g = lambda *a: subprocess.run(["git", "-c", "user.email=t@t", "-c", "user.name=t", *a], cwd=root, check=True, capture_output=True)  # noqa: E731
        g("init", "-q")
        g("add", "-A")
        g("commit", "-qm", "base")
        with open(os.path.join(root, MANIFEST), "w") as f:
            f.write(BAD)
        out = run(check, [root, "--changed", "HEAD"])[1]
        self.assertIn(MANIFEST, out)
        self.assertNotIn("other/", out)

    def test_every_script_runs_isolated(self):
        # `python3 -I` drops the script directory from sys.path
        scripts = os.path.join(os.path.dirname(__file__), "..", "scripts")
        root = project({"main.py": "print(1)\n"})
        for path in sorted(glob.glob(os.path.join(scripts, "*.py"))):
            if os.path.basename(path) in ("common.py", "yamlish.py", "fppage.py", "quotes.py"):
                continue
            r = subprocess.run([sys.executable, "-I", path, root], capture_output=True, text=True)
            self.assertNotIn("ModuleNotFoundError", r.stderr, os.path.basename(path))
            self.assertEqual(r.returncode, 0, os.path.basename(path) + r.stderr)

    def test_paths_are_relative_to_the_project_root(self):
        out = run(check, [project({MANIFEST: BAD})])[1]
        self.assertIn(f"\n  {MANIFEST}:", out)
        self.assertNotIn("../", out)

    def test_bad_flag(self):
        self.assertEqual(run(check, ["--nope"])[0], 2)


if __name__ == "__main__":
    unittest.main()

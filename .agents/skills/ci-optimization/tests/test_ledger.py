import io
import json
import os
import shutil
import subprocess
import sys
import tempfile
import unittest
from contextlib import redirect_stdout

sys.path.insert(0, os.path.join(os.path.dirname(__file__), "..", "scripts"))
import ledger  # noqa: E402

DAY = 86400
LANDED = 1_800_000_000


def run(rid, created, tools, test=100, conclusion="success", with_tools=True):
    """A normalised run (timings.py's shape): one kde job with a tools step and a test step."""
    steps = [{"name": "test", "started": created + 10 + tools, "completed": created + 10 + tools + test, "conclusion": "success"}]
    if with_tools:
        steps.insert(0, {"name": "tools", "started": created + 10, "completed": created + 10 + tools, "conclusion": "success"})
    return {"id": rid, "workflow": "ci.yml", "event": "pull_request", "branch": "x", "conclusion": conclusion, "created": created,
            "jobs": [{"name": "kde (x86_64)", "started": created + 5, "completed": created + 10 + tools + test, "conclusion": "success",
                      "steps": steps}]}


class PrApi:
    def __init__(self, merged=None):
        self.merged = merged
        self.calls = []

    def __call__(self, argv):
        self.calls.append(argv)
        assert argv[:3] == ["gh", "pr", "view"], argv
        return {"mergedAt": self.merged}


class LedgerTest(unittest.TestCase):
    def setUp(self):
        self.dir = tempfile.mkdtemp()
        os.environ["CI_OPT_LEDGER"] = os.path.join(self.dir, "ledger.jsonl")
        self.addCleanup(os.environ.pop, "CI_OPT_LEDGER")

    def runs_file(self, runs):
        path = os.path.join(self.dir, f"runs{len(os.listdir(self.dir))}.json")
        with open(path, "w", encoding="utf-8") as f:
            json.dump(runs, f)
        return path

    def main(self, *argv, api=None):
        out = io.StringIO()
        with redirect_stdout(out):
            code = ledger.main(list(argv), api or PrApi())
        return code, out.getvalue()

    def record(self, before_runs, **kw):
        args = ["record", "--repo", "o/r", "--forge", "github", "--rule", kw.get("rule", "IMG-01"), "--workflow", "ci.yml",
                "--job", kw.get("job", "kde (x86_64)"), "--step", "tools", "--change", "tools in the image", "--pr", "7",
                "--load", self.runs_file(before_runs)]
        return self.main(*args)

    def verify(self, runs, merged=True, min_runs=None):
        # why: 2027-01-15T08:00:00Z is LANDED, between the before runs and the after runs
        api = PrApi("2027-01-15T08:00:00Z" if merged else None)
        args = ["verify", "--repo", "o/r", "--forge", "github", "--load", self.runs_file(runs)]
        if min_runs:
            args += ["--min-runs", str(min_runs)]
        return self.main(*args, api=api)

    def before(self, tools=900):
        return [run(i, LANDED - DAY * (i + 1), tools + i) for i in range(5)]

    def after(self, tools, n=5, with_tools=True):
        return [run(100 + i, LANDED + DAY * (i + 1), tools, with_tools=with_tools) for i in range(n)]

    def test_record_keeps_a_baseline(self):
        code, out = self.record(self.before())
        self.assertEqual(code, 0)
        self.assertIn("#1 IMG-01", out)
        (entry,) = ledger.load()
        self.assertEqual(entry["before"]["step"]["median"], 902)
        self.assertEqual(entry["before"]["step"]["n"], 5)
        self.assertEqual(entry["status"], "pending")

    def test_record_refuses_a_step_it_cannot_measure(self):
        code = self.main("record", "--repo", "o/r", "--forge", "github", "--rule", "X-01", "--workflow", "ci.yml", "--job", "nope",
                         "--step", "tools", "--change", "c", "--load", self.runs_file(self.before()))[0]
        self.assertEqual(code, 2)
        self.assertEqual(ledger.load(), [])

    def test_a_matrix_family_name_matches_its_variants(self):
        self.record(self.before(), job="kde")
        self.assertEqual(ledger.load()[0]["before"]["step"]["n"], 5)

    def test_confirmed_when_the_median_drops_past_the_noise(self):
        self.record(self.before())
        _, out = self.verify(self.before() + self.after(30))
        self.assertIn("confirmed", out)
        e = ledger.load()[0]
        self.assertEqual((e["status"], e["level"]), ("confirmed", "step"))
        self.assertEqual(e["saved"], 872)

    def test_no_effect_and_regressed(self):
        self.record(self.before(100))
        self.verify(self.after(98))
        self.assertEqual(ledger.load()[0]["status"], "no-effect")
        self.record(self.before(100))
        self.verify(self.after(300))
        self.assertEqual(ledger.load()[1]["status"], "regressed")

    def test_too_few_runs_stays_pending_as_inconclusive(self):
        self.record(self.before())
        _, out = self.verify(self.after(30, n=2))
        self.assertIn("inconclusive", out)
        self.assertEqual(ledger.load()[0]["status"], "inconclusive")
        self.verify(self.after(30))
        self.assertEqual(ledger.load()[0]["status"], "confirmed")

    def test_not_merged_is_not_judged(self):
        self.record(self.before())
        _, out = self.verify(self.after(30), merged=None)
        self.assertIn("not landed yet", out)
        self.assertEqual(ledger.load()[0]["status"], "pending")

    def test_a_removed_step_is_judged_by_its_job(self):
        self.record(self.before())
        self.verify(self.after(0, with_tools=False))
        e = ledger.load()[0]
        self.assertEqual((e["status"], e["level"]), ("confirmed", "job"))

    def test_link_landed_without_a_pr(self):
        self.main("record", "--repo", "o/r", "--forge", "github", "--rule", "WF-01", "--workflow", "ci.yml", "--change", "c",
                  "--load", self.runs_file(self.before()))
        self.main("link", "1", "--landed", "2027-01-15T08:00:00Z")
        self.verify(self.after(30))
        self.assertNotEqual(ledger.load()[0]["status"], "pending")

    def test_notes_list_and_stats(self):
        self.record(self.before(100), rule="RUST-03")
        self.verify(self.after(98))
        self.record(self.before(100), rule="RUST-03")
        self.verify(self.after(99))
        self.record(self.before(900), rule="IMG-01")
        self.verify(self.after(30))
        self.main("note", "3", "apt mirrors on x86_64 runners stall")
        _, out = self.main("list", "--repo", "o/r", "--forge", "github")
        self.assertIn("note: apt mirrors", out)
        stats = ledger.rule_stats(ledger.load())
        self.assertTrue(stats["RUST-03"]["flag"])
        self.assertEqual((stats["IMG-01"]["confirmed"], stats["IMG-01"]["median_saved"]), (1, 872))
        _, out = self.main("stats")
        self.assertIn("RUST-03: confirmed 0, no-effect 2", out)
        self.assertIn("failed more often than it worked", out)

    def test_entries_of_another_repository_are_left_alone(self):
        self.record(self.before())
        _, out = self.main("verify", "--repo", "o/other", "--forge", "github", "--load", self.runs_file(self.after(30)))
        self.assertEqual(out, "nothing pending for o/other\n")


class LedgerPathTest(unittest.TestCase):
    def setUp(self):
        self.repo = tempfile.mkdtemp()
        self.addCleanup(shutil.rmtree, self.repo)
        subprocess.run(["git", "init", "-q", self.repo], check=True)
        os.makedirs(os.path.join(self.repo, "sub"))
        cwd = os.getcwd()
        os.chdir(os.path.join(self.repo, "sub"))
        self.addCleanup(os.chdir, cwd)
        saved = os.environ.pop("CI_OPT_LEDGER", None)
        if saved is not None:
            self.addCleanup(os.environ.__setitem__, "CI_OPT_LEDGER", saved)

    def test_the_ledger_lives_at_the_top_of_the_checkout(self):
        self.assertEqual(os.path.realpath(ledger.ledger_path()),
                         os.path.realpath(os.path.join(self.repo, ".ci-optimization", "ledger.jsonl")))

    def test_import_takes_this_repositorys_entries_once(self):
        old = os.path.join(self.repo, "old.jsonl")
        with open(old, "w", encoding="utf-8") as f:
            for i, repo in enumerate(["o/r", "o/other", "o/r"], start=1):
                f.write(json.dumps({"id": i, "repo": repo, "rule": f"R-0{i}", "workflow": "ci.yml", "job": None, "step": None,
                                    "recorded": "2027-01-01T00:00:00Z", "status": "pending", "notes": []}) + "\n")
        for _ in range(2):
            with redirect_stdout(io.StringIO()) as out:
                ledger.main(["import", old, "--repo", "o/r", "--forge", "github"])
        self.assertIn("imported 0 of 2", out.getvalue())
        self.assertEqual([(e["id"], e["rule"]) for e in ledger.load()], [(1, "R-01"), (2, "R-03")])


if __name__ == "__main__":
    unittest.main()

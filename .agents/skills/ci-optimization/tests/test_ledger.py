import io
import json
import os
import shutil
import subprocess
import sys
import tempfile
import unittest
from contextlib import redirect_stderr, redirect_stdout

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


class LedgerCase(unittest.TestCase):
    """A ledger of its own, and the commands the tests call."""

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


class LedgerTest(LedgerCase):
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

    def test_the_rate_limit_keeps_the_verdicts_given_before_it(self):
        self.record(self.before())
        self.record(self.before())
        answers = [{"mergedAt": "2027-01-15T08:00:00Z"}]

        def api(argv):
            if not answers:
                raise ledger.timings.RateLimited("used up")
            return answers.pop()
        with redirect_stderr(io.StringIO()):
            code, _ = self.main("verify", "--repo", "o/r", "--forge", "github", "--load", self.runs_file(self.after(30)), api=api)
        self.assertEqual((code, [e["status"] for e in ledger.load()]), (75, ["confirmed", "pending"]))

    def test_a_removed_step_is_other_work(self):
        self.record(self.before())
        self.assertIn("5 before and 0 after", self.verify(self.after(0, with_tools=False))[1])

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


def gate(rid, created, seconds, other=300, event="pull_request", conclusion="success"):
    """A run with an `other` job and a `build` job whose work step takes seconds, or is skipped when seconds is None."""
    def timed(name, start, took, **more):
        end = "skipped" if took is None else "success"
        return {"name": name, "started": start, "completed": start + (took or 0), "conclusion": end, **more}
    build = timed("build", created + 5, 5 + (seconds or 0), steps=[timed("work", created + 10, seconds)])
    return {"id": rid, "workflow": "ci.yml", "event": event, "branch": "x", "conclusion": conclusion, "created": created,
            "jobs": [build, timed("other", created, other, steps=[])]}


class KindOfRuns(LedgerCase):
    """Changes that skip work, and runs that cannot be compared."""

    def judge(self, before, after, *more, step=True):
        self.main("record", "--repo", "o/r", "--forge", "github", "--rule", "WF-03", "--workflow", "ci.yml", "--job", "build",
                  *(["--step", "work"] if step else []), "--change", "c", "--pr", "7", *more,
                  "--load", self.runs_file([gate(i, LANDED - DAY * (i + 1), **r) for i, r in enumerate(before)]))
        _, out = self.verify([gate(100 + i, LANDED + DAY * (i + 1), **r) for i, r in enumerate(after)])
        return ledger.load()[-1], out

    def test_the_usual_runs_never_prove_a_skip_but_show_its_numbers(self):
        # why: the median of the runs that still do the work goes up, from 100 to 400, while a run costs less
        runs = [{"seconds": 100}] * 3 + [{"seconds": 400}] * 2, [{"seconds": None}] * 4 + [{"seconds": 400}]
        self.assertIn("inconclusive: too few runs that did the same work: 5 before and 1 after, need 5", self.judge(*runs)[1])
        ledger.save([])
        e, out = self.judge(*runs, "--metric", "runner")
        self.assertEqual((e["status"], e["saved"]), ("inconclusive", None))
        self.assertIn("3m40s -> 1m20s of runner time per run, skipped work as zero (5 runs after)", out)
        self.assertIn("ledger.py note", out)

    def test_a_job_skipped_as_a_whole_counts_as_zero(self):
        after = [gate(100 + i, LANDED + DAY * (i + 1), None) for i in range(5)]
        for r in after:
            r["jobs"][0].update(conclusion="skipped", steps=[])
        self.assertEqual(ledger.measure(after, "ci.yml", "build", "work")["runner"]["target"], 0)
        self.assertEqual(ledger.measure(after, "ci.yml", "build")["runner"]["target"], 0)

    def test_other_events_make_it_inconclusive(self):
        _, out = self.judge([{"seconds": 100}] * 5, [{"seconds": 20, "event": "push"}] * 5)
        self.assertIn("too few runs that did the same work: 5 before and 0 after", out)

    def test_an_old_baseline_judges_nothing(self):
        # why: its runs did unknown work, and the failures before are unknown too
        self.judge([{"seconds": 600}] * 5, [])
        entries = ledger.load()
        entries[0]["before"] = {k: {"median": 600, "p90": 600, "n": 5} for k in ("step", "job", "wall")}
        ledger.save(entries)
        after = [gate(100 + i, LANDED + DAY * (i + 1), 300, conclusion="success" if i < 5 else "failure") for i in range(10)]
        self.assertIn("inconclusive: the baseline of an older version does not say", self.verify(after)[1])

    def test_a_time_verdict_shows_the_runner_time_too(self):
        _, out = self.judge([{"seconds": 400}] * 5, [{"seconds": 100}] * 5)
        self.assertIn("whole run 11m45s -> 6m45s of runner time", out)

    def test_no_runs_after_the_change_says_so(self):
        _, out = self.judge([{"seconds": 400}] * 5, [])
        self.assertIn("5 before and 0 after, need 5", out)

    def test_a_rerun_does_not_count_toward_runner_time(self):
        runs = [gate(1, 0, 100), dict(gate(2, 0, None), attempts=2)]
        self.assertEqual(ledger.measure(runs, "ci.yml", "build", "work")["runner"]["n"], 1)

    def test_a_verdict_can_be_taken_back(self):
        self.judge([{"seconds": 100}] * 5, [{"seconds": 300}] * 5)
        self.assertEqual(self.main("retract", "1", "--because", "the runs had other work")[0], 0)
        self.assertEqual(ledger.rule_stats(ledger.load()), {})
        self.assertIn("regressed taken back: the runs had other work", self.main("list", "--repo", "o/r", "--forge", "github")[1])
        self.assertIn("nothing pending", self.verify([])[1])
        with redirect_stderr(io.StringIO()):
            self.assertEqual(self.main("retract", "1", "--because", "again")[0], 2)


def plain(rid, created, jobs, conclusion="success"):
    """A run from {job name: seconds or (seconds, conclusion)}; seconds None is a skipped job."""
    out = []
    for name, spec in jobs.items():
        took, end = spec if isinstance(spec, tuple) else (spec, "skipped" if spec is None else "success")
        out.append({"name": name, "started": created, "completed": created + (took or 0), "conclusion": end, "steps": []})
    return {"id": rid, "workflow": "ci.yml", "event": "pull_request", "branch": "x", "conclusion": conclusion, "created": created, "jobs": out}


class Proof(LedgerCase):
    """Runs that got cheaper for another reason than the change confirm nothing."""

    def judge(self, before, after, *more, conclusion="success", job="tests"):
        def some(runs):
            return runs if isinstance(runs, list) else [runs] * 5
        self.main("record", "--repo", "o/r", "--forge", "github", "--rule", "WF-03", "--workflow", "ci.yml", *(["--job", job] if job else []),
                  "--change", "c", "--pr", "7", *more, "--load", self.runs_file([plain(i, LANDED - DAY * (i + 1), r) for i, r in enumerate(some(before))]))
        return self.verify([plain(100 + i, LANDED + DAY * (i + 1), r, conclusion) for i, r in enumerate(some(after))])[1]

    def assert_too_few(self, out, before, after):
        self.assertIn(f"inconclusive: too few runs that did the same work: {before} before and {after} after, need 5", out)

    def test_another_mix_of_the_same_runs(self):
        full, docs = {"lint": 60, "tests": 900}, {"lint": 10, "tests": None}
        for job in (None, "lint"):
            self.assert_too_few(self.judge([full] * 3 + [docs] * 2, [full] * 2 + [docs] * 3, job=job), 3, 2)
            self.assertIn("no-effect", self.judge([full] * 5, [full] * 5 + [docs] * 5, job=job))
            self.assertIn("no-effect", self.judge([full] * 5 + [docs] * 4, [full] * 5 + [docs] * 9, job=job))
            self.assertNotIn("confirmed", self.judge([full] * 3 + [docs] * 2, [full] * 2 + [docs] * 3, "--metric", "runner", job=job))

    def test_jobs_that_skip_their_steps_inside(self):
        def mix(rid, created, long, short, tests=600):
            runs = []
            for i in range(long + short):
                r = plain(rid + i, created + DAY * i, {"compile": 900 if i < long else 10, "tests": tests if i < long else 10})
                for j in r["jobs"]:
                    j["steps"] = [{"name": n, "started": j["started"], "completed": j["completed"], "conclusion": c}
                                  for n, c in (("changes", "success"), ("gradle", "success" if i < long else "skipped"))]
                runs.append(r)
            return runs
        self.main("record", "--repo", "o/r", "--forge", "github", "--rule", "WF-03", "--workflow", "ci.yml", "--job", "tests", "--change", "c", "--pr", "7",
                  "--load", self.runs_file(mix(0, LANDED - 9 * DAY, 3, 2)))
        self.assert_too_few(self.verify(mix(100, LANDED + DAY, 2, 3))[1], 3, 2)
        self.main("record", "--repo", "o/r", "--forge", "github", "--rule", "WF-03", "--workflow", "ci.yml", "--job", "tests", "--change", "c", "--pr", "7",
                  "--load", self.runs_file(mix(0, LANDED - 30 * DAY, 5, 12)))
        self.assertIn("confirmed: job median 10m00s -> 3m20s", self.verify(mix(100, LANDED + DAY, 5, 12, tests=200))[1])

    def test_one_run_in_five_that_skips_is_no_saving(self):
        full = {"tests": 600, "build": 900}
        self.assertIn("inconclusive: the usual runs do not show", self.judge(full, [full] * 4 + [{"tests": None, "build": None}], "--metric", "runner"))

    def test_runs_that_skip_for_their_own_reasons(self):
        self.assert_too_few(self.judge({"tests": 600}, {"tests": None}), 5, 0)
        self.assertNotIn("confirmed", self.judge({"tests": 600}, {"tests": None}, "--metric", "runner"))

    def test_a_job_or_a_variant_only_one_side_has(self):
        self.assert_too_few(self.judge({"tests": 600, "lint": 90}, {"tests": 300}), 5, 0)
        self.assert_too_few(self.judge({"tests (a)": 600, "tests (b)": 900}, {"tests (a)": 600}, job=None), 5, 0)

    def test_runs_that_skip_the_target_do_not_hide_its_failures(self):
        full, docs, broken = {"checks": 10, "tests": 900}, {"checks": 10, "tests": None}, {"checks": 10, "tests": (300, "failure")}
        fast = dict(full, tests=300)

        def runs(first, *groups):
            out = []
            for spec, n in groups:
                out += [plain(first + len(out) + i, LANDED + (DAY if first else -40 * DAY), spec, "failure" if spec is broken else "success")
                        for i in range(n)]
            return out
        for failures, skips in ((1, 5), (4, 41)):
            for job in (["--job", "tests"], []):
                ledger.save([])
                self.main("record", "--repo", "o/r", "--forge", "github", "--rule", "WF-03", "--workflow", "ci.yml", *job, "--change", "c",
                          "--pr", "7", "--load", self.runs_file(runs(0, (full, 5))))
                self.verify(runs(100, (fast, 5), (broken, failures), (docs, skips)))
                self.assertEqual(ledger.load()[0]["status"], "inconclusive")
                self.assertIn("failed in 0% of the runs before", ledger.load()[0]["why"])
        ledger.save([])
        self.main("record", "--repo", "o/r", "--forge", "github", "--rule", "WF-03", "--workflow", "ci.yml", "--job", "tests", "--change", "c",
                  "--pr", "7", "--load", self.runs_file(runs(0, (full, 5))))
        self.assertIn("confirmed: job median 15m00s -> 5m00s", self.verify(runs(100, (fast, 12), (broken, 1), (docs, 9)))[1])

    def test_failures_of_another_event_hide_nothing(self):
        def runs(first, start, took, broken, pushes):
            spec = [("pull_request", took, True)] * 5 + [("pull_request", took, False)] * broken + [("push", 60, True)] * 4 + [("push", 60, False)] * pushes
            return [dict(plain(first + i, start, {"tests": s if ok else (s, "failure")}, "success" if ok else "failure"), event=event)
                    for i, (event, s, ok) in enumerate(spec)]
        for job in (["--job", "tests"], []):
            for broken, pushes, said in ((3, 0, "failed in 0% of the runs before and 38% after"), (0, 7, "confirmed")):
                ledger.save([])
                self.main("record", "--repo", "o/r", "--forge", "github", "--rule", "WF-03", "--workflow", "ci.yml", *job, "--change", "c",
                          "--pr", "7", "--load", self.runs_file(runs(0, LANDED - DAY, 900, 0, 3)))
                self.assertIn(said, self.verify(runs(100, LANDED + DAY, 300, broken, pushes))[1])

    def test_a_target_most_runs_skip_is_measured_where_it_works(self):
        full, docs = {"lint": 60, "tests": 900}, {"lint": 10, "tests": None}
        for job in ("tests", None):
            self.assertIn("confirmed", self.judge([docs] * 12 + [full] * 10, [docs] * 12 + [dict(full, tests=300)] * 10, job=job))
        self.judge([docs] * 12 + [full] * 10, [docs] * 5, "--metric", "runner")
        self.assertEqual(ledger.load()[-1]["before"]["job"]["n"], 10)

    def test_record_says_which_runs_it_measured(self):
        full, docs = {"lint": 60, "tests": 900}, {"lint": 10, "tests": None}
        runs = [plain(i, LANDED - DAY, r) for i, r in enumerate([docs] * 12 + [full] * 10)]
        out = self.main("record", "--repo", "o/r", "--forge", "github", "--rule", "WF-03", "--workflow", "ci.yml", "--change", "c",
                        "--load", self.runs_file(runs))[1]
        self.assertIn("measured on 10 of 22 passed runs", out)
        self.assertIn("ran in them: lint, tests", out)

    def test_a_faster_variant_does_not_stand_for_the_family(self):
        before = {"tests (a)": 300, "tests (b)": 900}
        self.assertIn("regressed", self.judge(before, {"tests (a)": 150, "tests (b)": 1800}))
        self.assertIn("confirmed: job median 10m00s -> 5m00s", self.judge(before, {"tests (a)": 150, "tests (b)": 450}))

    def test_no_match_after_names_the_likely_cause(self):
        self.assertIn("called after its command, which changed. Compare the same commits", self.judge({"tests": 600}, {"unit": 600}))

    def test_the_same_work_done_faster(self):
        full, docs = {"lint": 60, "tests": 900}, {"lint": 10, "tests": None}
        self.assertIn("confirmed: job median 15m00s -> 5m00s", self.judge([full] * 5 + [docs] * 3, [dict(full, tests=300)] * 5 + [docs] * 9))

    def test_a_change_that_breaks_the_job(self):
        for more in ((), ("--metric", "runner")):
            out = self.judge({"tests": 600}, {"tests": (30, "failure")}, *more, conclusion="failure")
            self.assertIn("inconclusive: tests failed in 0% of the runs before and 100% after", out)

    def test_cancelled_jobs(self):
        for conclusion in ("cancelled", "failure"):
            self.assert_too_few(self.judge({"tests": 600}, {"tests": (60, "cancelled")}, conclusion=conclusion), 5, 0)

    def test_a_matrix_counts_as_one_run(self):
        five = {f"tests ({x})": 600 for x in "abcde"}
        self.assert_too_few(self.judge(five, [{k: 300 for k in five}]), 5, 1)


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

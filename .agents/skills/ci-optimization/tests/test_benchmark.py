import io
import json
import os
import subprocess
import sys
import tempfile
import unittest
from contextlib import redirect_stderr, redirect_stdout

sys.path.insert(0, os.path.join(os.path.dirname(__file__), "..", "scripts"))
import benchmark  # noqa: E402
import ledger  # noqa: E402
import timings  # noqa: E402

START = 1_800_000_000


def job(rid, number, name, start, seconds, steps=()):
    """A job as the API answers it; seconds None is a skipped job."""
    return {"id": rid * 100 + number * 10 + len(name), "name": name, "run_attempt": number, "created_at": timings.iso(start), "started_at": timings.iso(start),
            "completed_at": timings.iso(start + (seconds or 0)), "conclusion": "skipped" if seconds is None else "success",
            "runner_id": None if seconds is None else 1,
            "steps": [{"name": n, "started_at": timings.iso(start), "completed_at": timings.iso(start + (s or 0)),
                       "conclusion": "skipped" if s is None else "success"} for n, s in steps]}


class FakeForge:
    """One run (id 7) whose attempts last the seconds given, first attempt first; a rerun takes the next one."""

    def __init__(self, attempts, event="pull_request", merged=None, busy=0, conclusions=(), log="Cache restored from key: k"):
        self.attempts, self.event, self.merged, self.busy, self.conclusions = attempts, event, merged, busy, conclusions
        self.done, self.sleeps, self.deleted, self.others, self.caches = 1, 0, [], [], []
        self.log = log

    def run(self, number):
        start = START + number * 10_000
        return {"id": 7, "path": ".github/workflows/ci.yml", "event": self.event, "head_branch": "x", "head_sha": "abc", "status": "completed",
                "conclusion": dict(self.conclusions).get(number, "success"), "run_attempt": number, "created_at": timings.iso(START),
                "run_started_at": timings.iso(start), "updated_at": timings.iso(start + 900)}

    def jobs(self, number):
        spec = self.attempts[number - 1]
        spec = spec if isinstance(spec, dict) else {"checks": 10, "tests": spec}
        return [job(7, number, n, START + number * 10_000, *(s if isinstance(s, tuple) else (s,))) for n, s in spec.items()]

    def api(self, argv):
        path = argv[2].removeprefix("repos/o/r/").removeprefix("repos/o/other/")
        if path.startswith("actions/runs/7/attempts/"):
            number = int(path.split("/")[4].split("?")[0])
            return {"jobs": self.jobs(number)} if "/jobs" in path else self.run(number)
        if path == "actions/runs/7":
            return self.run(self.done)
        if path.startswith("pulls?state=all&head=o:x&"):
            return [{"number": 42, "state": "closed" if self.merged else "open", "merged_at": self.merged, "head": {"sha": "abc"}}]
        if path.startswith("actions/caches"):
            return {"actions_caches": self.caches}
        if "status=queued" in path and self.busy:
            self.busy -= 1
            return {"workflow_runs": [{"id": 9, "path": ".github/workflows/release.yml"}]}
        if "status=completed" in path and "&page=1&" in path:
            return {"workflow_runs": self.others}
        return {"workflow_runs": []}

    def text(self, argv):
        if argv[:3] == ["gh", "run", "rerun"]:
            self.done += 1
            return ""
        if "DELETE" in argv:
            self.deleted.append(argv[-1])
            return ""
        return "2026-01-01T00:00:00.0Z " + self.log + "\n"

    def sleep(self, _):
        self.sleeps += 1


class Case(unittest.TestCase):
    def setUp(self):
        self.dir = tempfile.mkdtemp()

    def path(self, name="b.json"):
        return os.path.join(self.dir, name)

    def main(self, *argv, forge=None):
        forge = forge or FakeForge([])
        out = io.StringIO()
        with redirect_stdout(out), redirect_stderr(out):
            code = benchmark.main(list(argv), forge.api, forge.text, forge.sleep)
        return code, out.getvalue()

    def rerun(self, forge, *more, name="b.json", case="full", change="c", repo="o/r", yes=True):
        return self.main("run", self.path(name), f"{case}=7", "--repo", repo, "--change", change, *(["--yes"] if yes else []), *more, forge=forge)


class Run(Case):
    def test_three_repeats_and_the_first_attempt_kept_apart(self):
        code, out = self.rerun(FakeForge([600, 500, 520, 540]))
        self.assertEqual(code, 0)
        self.assertIn("first: wall 10m00s", out)
        self.assertIn("median of 3: wall 8m40s (repeats 40s apart)", out)
        self.assertIn("caches warm", out)

    def test_a_rerun_that_skips_every_job_is_refused_and_not_repeated(self):
        forge = FakeForge([600, {"checks": 10, "tests": None}], merged="2026-01-01T00:00:00Z")
        code, out = self.rerun(forge)
        self.assertEqual((code, forge.done), (1, 2))
        self.assertIn("pull request #42 is merged", out)
        self.assertIn("not a measurement: 1 of 2 jobs were skipped that ran at first: tests", out)
        self.assertIn("no measurement", out)
        self.assertEqual(benchmark.usable_runs(self.path(), "o/r")[2], [])

    def test_a_job_that_skips_its_work_inside_is_refused(self):
        first, again = {"t": (600, [("diff", 5), ("build", 590)])}, {"t": (100, [("diff", 5), ("build", None)])}
        self.assertIn("t skipped steps that took 9m50s of its 10m00s", self.rerun(FakeForge([first, again]))[1])

    def test_a_job_that_leaves_early_without_a_skipped_step_is_refused(self):
        self.assertIn("it took 20s of runner time against 10m10s at first", self.rerun(FakeForge([600, 10]))[1])

    def test_a_failed_repeat_does_not_count_and_the_others_go_on(self):
        _, out = self.rerun(FakeForge([600, 500, 520, 540], conclusions=[(3, "failure")]))
        self.assertIn("attempt 3 is not a measurement: it ended as failure", out)
        self.assertIn("median of 2", out)

    def test_without_yes_it_only_says_the_cost(self):
        forge = FakeForge([600, 500])
        code, out = self.rerun(forge, yes=False)
        self.assertEqual((code, forge.done), (0, 1))
        self.assertIn("about 30 runner minutes to go", out)

    def test_an_attempt_that_only_ran_some_jobs_again_is_not_the_first_row(self):
        forge = FakeForge([600, 500], conclusions=[(1, "failure")])
        forge.done, plain = 2, forge.jobs
        forge.jobs = lambda number: [dict(j, started_at=timings.iso(START + 10_000)) if j["name"] == "checks" else j for j in plain(number)]
        with self.assertRaises(SystemExit):
            self.rerun(forge)

    def test_it_waits_for_a_release(self):
        forge = FakeForge([600, 500], busy=2)
        _, out = self.rerun(forge, "--times", "1", "--release", "Release.yml")
        self.assertEqual(forge.sleeps, 2)
        self.assertIn("waiting: release.yml", out)

    def test_the_same_command_goes_on_where_it_stopped(self):
        forge = FakeForge([600, 500, 520, 540])
        self.rerun(forge, "--times", "1")
        with open(self.path(), encoding="utf-8") as f:
            data = json.load(f)
        forge.done, data["cases"]["full"]["started"] = 3, 3
        benchmark.save(self.path(), data)
        self.rerun(forge)
        self.assertEqual(forge.done, 4)
        self.assertEqual(len(benchmark.usable_runs(self.path(), "o/r")[2]), 3)

    def test_a_run_that_never_passed_is_refused(self):
        with self.assertRaises(SystemExit):
            self.rerun(FakeForge([600], conclusions=[(1, "failure")]))

    def test_the_rate_limit_stops_it_and_the_same_command_goes_on(self):
        forge = FakeForge([600, 500])
        answer, forge.api = forge.api, None

        def limited(argv):
            if "/attempts/2" in argv[2]:
                raise timings.RateLimited("used up")
            return answer(argv)
        forge.api = limited
        self.assertEqual(self.rerun(forge, "--times", "1")[0], 75)
        forge.api = answer
        self.assertEqual(self.rerun(forge, "--times", "1")[0], 0)
        self.assertEqual(forge.done, 2)

    def test_a_refusal_of_the_forge_is_shown(self):
        forge = FakeForge([600])

        def text(argv):
            if "rerun" in argv:
                raise subprocess.CalledProcessError(1, argv, stderr="run 7 cannot be rerun; it is too old")
            return ""
        forge.text = text
        self.assertEqual(self.rerun(forge)[0], 1)


class Compare(Case):
    def compare(self, before, after, **kw):
        self.rerun(FakeForge([600, *before]), name="b.json")
        self.rerun(FakeForge([600, *after], **kw), name="a.json")
        return self.main("compare", self.path("b.json"), self.path("a.json"))[1]

    def test_a_difference_past_the_spread_is_a_result(self):
        self.assertIn("wall: 8m40s -> 5m00s, 3m40s less (repeats 40s apart)", self.compare([500, 520, 540], [290, 300, 310]))

    def test_a_smaller_one_is_none(self):
        self.assertIn("no result: 20s of difference, and the repeats lie 1m40s apart", self.compare([500, 520, 600], [490, 500, 510]))

    def test_other_caches_are_named(self):
        self.assertIn("no result: caches differ: warm before, cold after",
                      self.compare([500, 520, 540], [290, 300, 310], log="Cache not found for input keys: k"))

    def test_after_no_result_the_numbers_stand_without_a_conclusion(self):
        out = self.compare([900] * 3, [300] * 3, log="Cache not found for input keys: k")
        self.assertIn("wall: 15m00s -> 5m00s\n", out)
        self.assertNotIn("less", out)


class Caches(Case):
    def reran(self, **kw):
        forge = FakeForge([600, 500], **kw)
        self.rerun(forge, "--times", "1")
        forge.caches = [{"id": i, "key": f"k{i}", "size_in_bytes": 1e6, "created_at": timings.iso(t)}
                        for i, t in ((1, START), (2, START + 20_100))]
        return forge

    def test_it_lists_what_was_saved_while_the_reruns_ran_and_deletes_nothing(self):
        forge = self.reran()
        out = self.main("caches", self.path(), forge=forge)[1]
        self.assertIn("1 caches saved on refs/pull/42/merge", out)
        self.assertIn("k2: gh cache delete 2 --repo o/r", out)
        self.assertEqual(forge.deleted, [])


class Ledger(Case):
    def setUp(self):
        super().setUp()
        os.environ["CI_OPT_LEDGER"] = self.path("ledger.jsonl")
        self.addCleanup(os.environ.pop, "CI_OPT_LEDGER")

    def ledger(self, *argv):
        out = io.StringIO()
        with redirect_stdout(out), redirect_stderr(out):
            code = ledger.main([*argv, "--repo", "o/r", "--forge", "github"], None)
        return code, out.getvalue()

    def record(self, name="b.json", job="tests"):
        return self.ledger("record", "--rule", "WF-04", "--workflow", "ci.yml", "--job", job, "--benchmark", self.path(name))

    def judge(self, before, after, **kw):
        self.rerun(FakeForge([600, *before]), name="b.json")
        self.rerun(FakeForge([600, *after], **kw), name="a.json")
        self.assertEqual(self.record()[0], 0)
        return self.ledger("verify", "1", "--benchmark", self.path("a.json"))[1]

    def test_a_benchmark_is_a_baseline_and_judges_it(self):
        self.assertIn("confirmed: job median 8m40s -> 5m00s", self.judge([500, 520, 540], [290, 300, 310]))

    def test_a_difference_inside_the_spread_is_no_effect(self):
        self.assertIn("no-effect", self.judge([400, 520, 640], [430, 440, 450]))

    def test_other_caches_are_no_proof(self):
        self.assertIn("inconclusive: caches differ: warm before, cold after",
                      self.judge([900, 900, 900], [300, 300, 300], log="Cache not found for input keys: k"))

    def test_one_cache_in_ten_is_a_difference_for_both_commands(self):
        found, missed = "Cache restored from key: k", "Cache not found for input keys: big"
        self.rerun(FakeForge([{"tests": s} for s in (900, 901, 901, 901)], log="\n2026-01-01T00:00:00.0Z ".join([found] * 9 + [missed])), name="b.json")
        self.rerun(FakeForge([{"tests": s} for s in (300, 301, 301, 301)], log="\n2026-01-01T00:00:00.0Z ".join([found] * 10)), name="a.json")
        self.record()
        said = "caches differ: 9 of 10 found before, warm after"
        self.assertIn("inconclusive: " + said, self.ledger("verify", "1", "--benchmark", self.path("a.json"))[1])
        self.assertIn("no result: " + said, self.main("compare", self.path("b.json"), self.path("a.json"))[1])

    def test_logs_that_cannot_be_read_are_not_equal(self):
        for name, took in (("b.json", 900), ("a.json", 300)):
            forge = FakeForge([took] * 4)
            answer = forge.text

            def text(argv, answer=answer):
                if argv[-1].endswith("/logs"):
                    raise subprocess.CalledProcessError(1, argv)
                return answer(argv)
            forge.text = text
            self.rerun(forge, name=name)
        self.record()
        self.assertIn("inconclusive: the logs could not all be read", self.ledger("verify", "1", "--benchmark", self.path("a.json"))[1])
        self.assertIn("no result: the logs could not all be read", self.main("compare", self.path("b.json"), self.path("a.json"))[1])

    def skip_fix(self, after, *more):
        self.rerun(FakeForge([600] * 4), name="b.json")
        self.rerun(FakeForge([after] * 4), name="a.json")
        self.ledger("record", "--rule", "WF-03", "--workflow", "ci.yml", *more, "--benchmark", self.path("b.json"))
        return self.ledger("verify", "1", "--benchmark", self.path("a.json"))[1]

    def test_a_benchmark_confirms_a_skip_of_the_named_job_alone(self):
        self.assertIn("confirmed: 10m00s -> 0s of runner time per run", self.skip_fix({"checks": 10, "tests": None}, "--job", "tests", "--metric", "runner"))
        ledger.save([])
        os.remove(self.path("a.json"))
        self.assertIn("inconclusive: work that ran before is skipped after, in checks",
                      self.skip_fix({"checks": None, "tests": 5}, "--job", "tests", "--metric", "runner"))

    def two_variants(self, before, after, *more):
        """Repeats of tests (a) and tests (b); each side is (seconds of a, of b, whether b skips its gradle step), 0 to 2 s apart."""
        for name, (a, b, idle) in (("b.json", before), ("a.json", after)):
            if os.path.exists(self.path(name)):
                os.remove(self.path(name))
            forge = FakeForge([{"tests (a)": (a + i, [("gradle", a)]), "tests (b)": (b + i, [("gradle", None if idle else b)])} for i in (0, 0, 1, 2)])
            self.rerun(forge, name=name)
        ledger.save([])
        self.ledger("record", "--rule", "WF-03", "--workflow", "ci.yml", *more, "--benchmark", self.path("b.json"))
        return self.ledger("verify", "1", "--benchmark", self.path("a.json"))[1], self.main("compare", self.path("b.json"), self.path("a.json"))[1]

    def test_a_variant_that_skips_its_work_is_seen(self):
        for out in self.two_variants((300, 900, False), (300, 10, True)):
            self.assertIn("work that ran before is skipped after, in tests (b)", out)
            self.assertNotIn("less", out)
        self.assertIn("confirmed", self.two_variants((300, 900, False), (300, 300, False))[0])

    def test_the_distance_between_variants_is_no_noise(self):
        self.assertIn("confirmed: job median 10m01s -> 5m01s", self.two_variants((300, 900, False), (150, 450, False), "--job", "tests")[0])
        self.assertIn("no-effect", self.two_variants((300, 900, False), (299, 899, False), "--job", "tests")[0])

    def family(self, before, after, *more):
        """Each side is {variant: (seconds of the job, its steps)}."""
        for name, jobs in (("b.json", before), ("a.json", after)):
            if os.path.exists(self.path(name)):
                os.remove(self.path(name))
            self.rerun(FakeForge([jobs] * 4), name=name)
        ledger.save([])
        self.ledger("record", "--rule", "WF-03", "--workflow", "ci.yml", *more, "--benchmark", self.path("b.json"))
        return self.ledger("verify", "1", "--benchmark", self.path("a.json"))[1]

    def test_other_variants_give_the_family_no_verdict(self):
        two = {"tests (a)": 600, "tests (b)": 600}
        three = {"tests (a)": 600, "tests (b1)": 300, "tests (b2)": 300}
        out = self.family(two, three, "--job", "tests")
        self.assertIn("inconclusive: tests ran as tests (a), tests (b) before and as tests (a), tests (b1), tests (b2) after", out)
        self.assertIn("record the wall time, without --job", out)
        self.assertIn("no-effect: wall", self.family(two, three))
        self.assertIn("inconclusive", self.family({"tests": 600}, two, "--job", "tests"))
        self.assertIn("confirmed: job median 10m00s -> 5m00s", self.family(two, {k: 300 for k in two}, "--job", "tests"))

    def test_a_step_that_left_one_variant_gives_no_verdict_on_the_step(self):
        before = {"tests (a)": (600, [("gradle", 100)]), "tests (b)": (600, [("gradle", 500)])}
        after = {"tests (a)": (600, [("gradle", 100)]), "tests (b)": (600, [("other", 500)])}
        self.assertIn("inconclusive", self.family(before, after, "--job", "tests", "--step", "gradle"))
        self.assertIn("confirmed: step", self.family(before, {k: (300, [("gradle", 50)]) for k in before}, "--job", "tests", "--step", "gradle"))

    def test_failed_repeats_count(self):
        for failures, passes, said in ((1, 3, "25%"), (7, 3, "70%")):
            for name in ("a.json", "b.json", "ledger.jsonl"):
                if os.path.exists(self.path(name)):
                    os.remove(self.path(name))
            self.rerun(FakeForge([600] * 4), name="b.json")
            self.rerun(FakeForge([300] * 11, conclusions=[(n, "failure") for n in range(2, 2 + failures)]), "--times", str(failures + passes), name="a.json")
            self.ledger("record", "--rule", "WF-04", "--workflow", "ci.yml", "--benchmark", self.path("b.json"))
            self.assertIn(f"inconclusive: the run failed in 0% of the runs before and {said} after", self.ledger("verify", "1", "--benchmark", self.path("a.json"))[1])
            out = self.main("compare", self.path("b.json"), self.path("a.json"))[1]
            self.assertIn(f"failed repeats: 0 before, {failures} after", out)
            self.assertIn("no result: the run failed", out)
            self.assertNotIn("less", out)

    def test_an_improvement_confirms_when_both_sides_fail_alike(self):
        for name, took in (("b.json", 600), ("a.json", 300)):
            self.rerun(FakeForge([took] * 5, conclusions=[(3, "failure")]), "--times", "4", name=name)
        self.ledger("record", "--rule", "WF-04", "--workflow", "ci.yml", "--benchmark", self.path("b.json"))
        self.assertIn("confirmed: wall", self.ledger("verify", "1", "--benchmark", self.path("a.json"))[1])

    def test_one_odd_cache_says_to_start_again(self):
        warm = {"caches": ["warm"], "ran": [], "skipped": []}
        self.assertIn("start the case again with a new file", benchmark.not_comparable(warm, dict(warm, caches=["cold", "warm"])))

    def test_a_split_is_judged_by_the_wall_time(self):
        self.assertIn("confirmed: wall median 10m00s -> 5m00s", self.skip_fix({"checks": 10, "unit": 300, "screens": 300}))

    def test_runs_that_skip_the_work_are_no_proof(self):
        self.rerun(FakeForge([600] * 4), name="b.json")
        self.rerun(FakeForge([{"checks": 10, "tests": None}] * 4), name="a.json")
        self.record()
        self.assertIn("inconclusive", self.ledger("verify", "1", "--benchmark", self.path("a.json"))[1])

    def test_a_file_judges_the_one_entry_of_its_change_and_repository(self):
        self.rerun(FakeForge([600] * 4), name="b1.json", change="A")
        self.rerun(FakeForge([900] * 4), name="b2.json", change="B")
        self.rerun(FakeForge([300] * 4), name="a2.json", change="B")
        self.rerun(FakeForge([300] * 4), name="far.json", change="B", repo="o/other")
        self.record("b1.json")
        self.record("b2.json")
        for ident, name, said in (("1", "a2.json", "another change"), ("2", "far.json", "measures o/other")):
            with self.assertRaisesRegex(SystemExit, said):
                self.ledger("verify", ident, "--benchmark", self.path(name))
        with self.assertRaisesRegex(SystemExit, "measures o/other"):
            self.record("far.json")
        with self.assertRaises(SystemExit):
            self.ledger("verify", "--benchmark", self.path("a2.json"))
        self.ledger("verify", "2", "--benchmark", self.path("a2.json"))
        self.assertEqual([e["status"] for e in ledger.load()], ["pending", "confirmed"])

    def test_usual_runs_do_not_judge_a_benchmark(self):
        self.rerun(FakeForge([600] * 4))
        self.record()
        self.assertIn("verify 1 --benchmark", self.ledger("verify")[1])

    def test_a_refused_benchmark_is_no_baseline(self):
        self.rerun(FakeForge([600, {"checks": 10, "tests": None}]))
        self.assertEqual(self.record()[0], 2)


if __name__ == "__main__":
    unittest.main()

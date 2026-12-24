import io
import re
import json
import os
import subprocess
import sys
import tempfile
import unittest
import unittest.mock
from contextlib import redirect_stderr, redirect_stdout

sys.path.insert(0, os.path.join(os.path.dirname(__file__), "..", "scripts"))
import timings  # noqa: E402

T0 = "2026-01-01T00:00:00Z"


def at(seconds):
    m, s = divmod(seconds, 60)
    return f"2026-01-01T00:{m:02d}:{s:02d}Z"


def job(name, start, end, conclusion="success", steps=()):
    return {"name": name, "started_at": at(start), "completed_at": at(end), "conclusion": conclusion,
            "steps": [{"name": n, "started_at": at(a), "completed_at": at(b), "conclusion": c} for n, a, b, c in steps]}


class FakeGitHub:
    """Answers the two gh api calls timings.py makes, from {run id: (run fields, jobs)}."""

    def __init__(self, runs):
        self.runs = runs
        self.calls = []

    def __call__(self, argv):
        self.calls.append(argv)
        path = argv[2]
        if "/jobs" in path:
            rid = int(path.split("/runs/")[1].split("/")[0])
            return {"jobs": self.runs[rid][1]}
        if not re.search(r"page=1(&|$)", path):
            return {"workflow_runs": []}
        return {"workflow_runs": [{"id": rid, "created_at": T0, "status": "completed", **fields}
                                  for rid, (fields, _) in self.runs.items()]}


def ci_run(kde_end, tools=10, conclusion="success", failing_step=None):
    steps = [("tools", 40, 40 + tools, "success"), ("test", 40 + tools, kde_end, failing_step or "success")]
    return ({"name": "ci", "path": ".github/workflows/ci.yml", "event": "pull_request", "head_branch": "x", "conclusion": conclusion},
            [job("where", 0, 10), job("image", 12, 30), job("kde", 35, kde_end, steps=steps), job("lint", 31, 60)])


def captured(fn, *a):
    out = io.StringIO()
    with redirect_stdout(out):
        code = fn(*a)
    return code, out.getvalue()


class Helpers(unittest.TestCase):
    def test_percentile_is_nearest_rank(self):
        self.assertEqual(timings.pct([5, 1, 3, 2, 4], 0.5), 3)
        self.assertEqual(timings.pct([1, 2, 3, 4, 5, 6, 7, 8, 9, 10], 0.9), 9)

    def test_fmt(self):
        self.assertEqual((timings.fmt(59), timings.fmt(61), timings.fmt(None)), ("59s", "1m01s", "-"))

    def test_family_drops_the_matrix_variant(self):
        self.assertEqual(timings.family("build (fedora, x86_64)"), "build")
        self.assertEqual(timings.family("check"), "check")

    def test_workflow_name_is_the_file_and_dynamic_ones_are_marked(self):
        self.assertEqual(timings.workflow_name({"path": ".github/workflows/ci.yml", "name": "PR title"}), "ci.yml")
        self.assertEqual(timings.workflow_name({"path": "dynamic/github-code-scanning/codeql", "name": "PR #3"}), "codeql (dynamic)")
        self.assertEqual(timings.workflow_name({"name": "ci"}), "ci")

    def test_parse_remote_checks_host_not_substring(self):
        self.assertEqual(timings.parse_remote("https://github.com/o/r.git"), ("o/r", "github"))
        self.assertEqual(timings.parse_remote("git@github.com:o/r.git"), ("o/r", "github"))
        self.assertEqual(timings.parse_remote("https://evil.com/github.com/r"), ("github.com/r", "forgejo"))
        self.assertEqual(timings.parse_remote("https://forge.example/o/r.git"), ("o/r", "forgejo"))


class GitHub(unittest.TestCase):
    def test_runs_are_normalised_and_filtered_by_workflow(self):
        other = ({"name": "x", "path": ".github/workflows/other.yml", "conclusion": "success"}, [job("a", 0, 5)])
        api = FakeGitHub({1: ci_run(200), 2: other})
        runs = timings.github_runs(api, "o/r", 10, workflow="ci.yml")
        self.assertEqual([r["id"] for r in runs], [1])
        self.assertEqual(runs[0]["workflow"], "ci.yml")
        self.assertEqual([j["name"] for j in runs[0]["jobs"]], ["where", "image", "kde", "lint"])
        self.assertEqual(runs[0]["jobs"][2]["steps"][0]["name"], "tools")

    def test_limit_stops_fetching_jobs(self):
        api = FakeGitHub({i: ci_run(100) for i in range(1, 6)})
        self.assertEqual(len(timings.github_runs(api, "o/r", 2)), 2)
        self.assertEqual(sum("/jobs" in c[2] for c in api.calls), 2)


class Period(unittest.TestCase):
    """--since and --until, and the attempts of one run."""

    def test_the_period_goes_into_the_query(self):
        api = FakeGitHub({1: ci_run(200)})
        captured(timings.main, ["--repo", "o/r", "--forge", "github", "--since", "2026-01-01", "--until", "2026-01-02T12:00:00Z"], api)
        self.assertIn("&created=2026-01-01T00:00:00Z..2026-01-02T12:00:00Z", api.calls[0][2])

    def test_a_period_is_read_whole_and_a_limit_still_cuts_it(self):
        def count(*more):
            api = FakeGitHub({i: ci_run(100) for i in range(1, 41)})
            captured(timings.main, ["--repo", "o/r", "--forge", "github", *more], api)
            return sum("/jobs" in c[2] for c in api.calls)
        self.assertEqual((count(), count("--since", "2026-01-01"), count("--since", "2026-01-01", "--limit", "3")), (30, 40, 3))

    def test_more_than_a_thousand_runs_go_on_from_the_oldest(self):
        made = [{"id": i, "created_at": timings.iso(1_800_000_000 - i), "path": ".github/workflows/ci.yml"} for i in range(1500)]

        def api(argv):
            until = timings.ts(re.search(r"\.\.([^&]+)", argv[2]).group(1))
            page = int(re.search(r"[?&]page=(\d+)", argv[2]).group(1))
            left = [r for r in made if timings.ts(r["created_at"]) <= until]
            return {"workflow_runs": left[(page - 1) * 100:page * 100]}
        got = list(timings.github_listing(api, "o/r", "", 1_700_000_000, 1_800_000_000))
        self.assertEqual([r["id"] for r in got], list(range(1500)))

    def test_a_listing_that_was_cut_says_so(self):
        page = [{"id": i, "created_at": T0, "path": "ci.yml"} for i in range(100)]
        with redirect_stdout(io.StringIO()) as out:
            list(timings.github_listing(lambda argv: {"workflow_runs": page}, "o/r", "", until=1_800_000_000))
        self.assertIn("the listing was cut", out.getvalue())

    def test_a_branch_name_is_encoded(self):
        api = FakeGitHub({1: ci_run(200)})
        timings.github_runs(api, "o/r", 5, branch="feat/a&b")
        self.assertIn("&branch=feat%2Fa%26b", api.calls[0][2])

    def test_a_bad_time_is_refused(self):
        with redirect_stderr(io.StringIO()), self.assertRaises(SystemExit):
            timings.main(["--since", "yesterday"])

    def test_filters_apply_to_loaded_runs(self):
        other = ({"name": "x", "path": ".github/workflows/other.yml", "conclusion": "success"}, [job("a", 0, 5)])
        path = os.path.join(tempfile.mkdtemp(), "runs.json")
        captured(timings.main, ["--repo", "o/r", "--forge", "github", "--save", path], FakeGitHub({1: ci_run(200), 2: other}))
        _, out = captured(timings.main, ["--load", path, "--workflow", "other.yml"])
        self.assertIn("== other.yml", out)
        self.assertNotIn("== ci.yml", out)

    def attempts(self, second):
        first = [dict(job("a", 0, 60), run_attempt=1), dict(job("b", 0, 120, "failure"), run_attempt=1)]
        fields = {"path": ".github/workflows/ci.yml", "conclusion": "success", "run_started_at": at(600)}
        return timings.github_runs(FakeGitHub({1: (fields, first + second)}), "o/r", 5)[0]

    def test_a_full_rerun_keeps_the_first_attempt_apart(self):
        r = self.attempts([dict(job("a", 610, 670), run_attempt=2), dict(job("b", 610, 700), run_attempt=2)])
        self.assertEqual((r["attempts"], len(r["jobs"]), len(r["earlier"])), (2, 2, 2))
        self.assertEqual(timings.wall(r), 100)
        s = timings.summarize([r])["ci.yml"]
        self.assertEqual((s["runner_minutes"], s["rerun_minutes"]), (5.5, 2.5))

    def test_jobs_carried_over_to_a_rerun_count_once(self):
        r = self.attempts([dict(job("a", 0, 60), run_attempt=2), dict(job("b", 610, 700), run_attempt=2)])
        s = timings.summarize([r])["ci.yml"]
        self.assertEqual((s["runner_minutes"], s["rerun_minutes"]), (4.5, 1.5))
        self.assertIsNone(timings.wall(r))

    def test_a_job_that_never_got_a_runner_takes_no_time(self):
        waiting = dict(job("late", 0, 900, "cancelled"), runner_id=None)
        r = timings.github_runs(FakeGitHub({1: ({"path": "ci.yml", "conclusion": "cancelled"}, [waiting])}), "o/r", 5)[0]
        self.assertEqual(timings.worked(r["jobs"][0]), 0)
        self.assertEqual(timings.waste([r])["unserved"], {"jobs": 1, "minutes": 15})


class RateLimit(unittest.TestCase):
    def setUp(self):
        self.path = os.path.join(tempfile.mkdtemp(), "runs.json")

    def fetch(self, api, *more, text=None):
        with redirect_stderr(io.StringIO()) as err:
            code, _ = captured(timings.main, ["--repo", "o/r", "--forge", "github", "--save", self.path, *more], api, text)
        return code, err.getvalue()

    def saved(self):
        with open(self.path, encoding="utf-8") as f:
            return sorted(r["id"] for r in json.load(f))

    def limited(self, api, allowed):
        """api until it has given the jobs of `allowed` runs, then the rate limit."""
        def call(argv):
            if "/jobs" in argv[2] and sum("/jobs" in c[2] for c in api.calls) >= allowed:
                raise timings.RateLimited("the API rate limit is used up; it resets at 2026-01-01T01:00:00Z, in 9 min")
            return api(argv)
        return call

    def test_it_stops_keeps_what_it_has_and_goes_on_from_there(self):
        runs = {i: ci_run(100) for i in range(1, 21)}
        with unittest.mock.patch.object(timings, "PARALLEL_CALLS", 1):
            code, err = self.fetch(self.limited(FakeGitHub(runs), 5))
        self.assertEqual((code, len(self.saved())), (75, 5))
        self.assertIn("resets at 2026-01-01T01:00:00Z", err)
        self.assertIn(f"kept 5 runs in {self.path}", err)
        api = FakeGitHub(runs)
        self.assertEqual(self.fetch(api)[0], 0)
        self.assertEqual((sum("/jobs" in c[2] for c in api.calls), len(self.saved())), (15, 20))

    def test_a_run_with_a_newer_attempt_is_read_again(self):
        self.fetch(FakeGitHub({1: ci_run(100)}))
        fields, jobs = ci_run(100)
        api = FakeGitHub({1: ({**fields, "run_attempt": 2}, jobs)})
        self.fetch(api)
        self.assertEqual(sum("/jobs" in c[2] for c in api.calls), 1)

    def test_logs_read_before_the_limit_are_kept(self):
        calls = []

        def text(argv):
            calls.append(argv[2])
            if len(calls) == 2:
                raise timings.RateLimited("used up")
            return log("Cache restored from key: a")
        api = FakeGitHub({1: ({"path": "ci.yml", "conclusion": "success"}, [dict(job("a", 0, 60), id=1), dict(job("b", 0, 60), id=2)])})
        with unittest.mock.patch.object(timings, "PARALLEL_CALLS", 1):
            self.assertEqual(self.fetch(api, "--logs", text=text)[0], 75)
        self.assertEqual(self.fetch(api, "--logs", text=text)[0], 0)
        self.assertEqual([c.split("/")[-2] for c in calls], ["1", "2", "2"])

    def test_the_answer_of_the_forge_is_recognised_and_other_errors_are_not(self):
        def answer(argv, **_):
            if argv[-1] == "rate_limit":
                return subprocess.CompletedProcess(argv, 0, '{"resources": {"core": {"reset": 1800000000}}}', "")
            return subprocess.CompletedProcess(argv, 1, "", said)
        with unittest.mock.patch.object(timings.subprocess, "run", answer):
            said = "gh: API rate limit exceeded for user ID 1. (HTTP 403)"
            with self.assertRaisesRegex(timings.RateLimited, "resets at 2027-01-15T08:00:00Z"):
                timings.api_runner(["gh", "api", "x"])
            said = "gh: You have exceeded a secondary rate limit (HTTP 403)"
            with self.assertRaisesRegex(timings.RateLimited, "secondary"):
                timings.text_runner(["gh", "api", "x"])
            said = "gh: Not Found (HTTP 404)"
            with self.assertRaises(subprocess.CalledProcessError):
                timings.api_runner(["gh", "api", "x"])


class Forgejo(unittest.TestCase):
    def test_tasks_are_grouped_into_runs(self):
        tasks = [
            {"workflow_id": "ci.yml", "run_number": 7, "name": "check", "status": "success", "event": "pull_request",
             "head_branch": "x", "created_at": T0, "run_started_at": at(5), "updated_at": at(65)},
            {"workflow_id": "ci.yml", "run_number": 7, "name": "build", "status": "failure", "event": "pull_request",
             "head_branch": "x", "created_at": T0, "run_started_at": at(5), "updated_at": at(125)},
            {"workflow_id": "ci.yml", "run_number": 8, "name": "check", "status": "running", "created_at": T0},
            {"workflow_id": "ci.yml", "run_number": 8, "name": "lint", "status": "success", "created_at": T0, "run_started_at": at(5), "updated_at": at(6)},
        ]
        api = lambda argv: {"workflow_runs": tasks if re.search(r"page=1(&|$)", argv[2]) else []}  # noqa: E731
        runs = timings.forgejo_runs(api, "o/r", 10)
        self.assertEqual(len(runs), 1)
        self.assertEqual(runs[0]["conclusion"], "failure")
        self.assertEqual(timings.wall(runs[0]), 125)


class Summary(unittest.TestCase):
    def runs(self, specs):
        api = FakeGitHub({i: spec for i, spec in enumerate(specs, 1)})
        return timings.github_runs(api, "o/r", 50)

    def test_wall_and_chain(self):
        s = timings.summarize(self.runs([ci_run(200), ci_run(300), ci_run(400)]))["ci.yml"]
        self.assertEqual((s["wall_median"], s["wall_p90"]), (300, 400))
        self.assertEqual([n for n, _ in s["chain"]], ["where", "image", "kde"])

    def test_cancelled_runs_do_not_count_toward_wall_time(self):
        s = timings.summarize(self.runs([ci_run(200), ci_run(50, conclusion="cancelled")]))["ci.yml"]
        self.assertEqual(s["wall_median"], 200)
        self.assertEqual(s["conclusions"], {"success": 1, "cancelled": 1})

    def test_outlier_step(self):
        s = timings.summarize(self.runs([ci_run(300, tools=10), ci_run(300, tools=12), ci_run(300, tools=11), ci_run(1200, tools=900)]))
        self.assertIn(("kde", "tools"), {(o["job"], o["step"]) for o in s["ci.yml"]["outliers"]})

    def test_matrix_skew(self):
        def variant(arch, tools):
            return job(f"flatpak ({arch})", 0, 100 + tools, steps=[("tools", 0, tools, "success"), ("build", tools, tools + 100, "success")])
        run = ({"name": "release", "path": ".github/workflows/release.yml", "conclusion": "success"},
               [variant("x86_64", 900), variant("aarch64", 30)])
        skew = timings.summarize(self.runs([run]))["release.yml"]["skew"]
        self.assertEqual([(k["family"], k["step"], k["slow"]) for k in skew], [("flatpak", "tools", "flatpak (x86_64)")])

    def test_failing_steps_are_counted(self):
        s = timings.summarize(self.runs([ci_run(200, conclusion="failure", failing_step="failure"), ci_run(200)]))["ci.yml"]
        self.assertEqual(s["failing"], [{"job": "kde", "step": "test", "count": 1}])


def build(rid, start, conclusion="success", tree="t1", names=("test",), branch="x", workflow="ci.yml", seconds=600, passed="success"):
    steps = [{"name": "run it", "started": start, "completed": start + seconds, "conclusion": passed}]
    return {"id": rid, "workflow": workflow, "event": "push", "branch": branch, "conclusion": conclusion, "tree": tree, "created": start,
            "jobs": [{"name": n, "attempt": 1, "created": start - 30, "started": start, "completed": start + seconds, "conclusion": passed,
                      "runner": "linux", "steps": steps} for n in names]}


class Waste(unittest.TestCase):
    def test_minutes_by_result_workflow_and_branch(self):
        w = timings.waste([build(1, 0, tree="a"), build(2, 0, "cancelled", "b", branch="y"), build(3, 0, "failure", "c", workflow="d.yml")])
        self.assertEqual((w["builds"], w["minutes"]), (3, 30))
        self.assertEqual(w["results"]["cancelled"], {"builds": 1, "minutes": 10})
        self.assertEqual([k for k, _ in w["workflows"]], ["ci.yml", "d.yml"])
        self.assertEqual(sorted(k for k, _ in w["branches"]), ["x", "y"])

    def test_the_same_tree_again_counts_only_jobs_that_had_passed(self):
        called = build(3, 4000, names=("gate / test", "publish"), workflow="release.yml")
        w = timings.waste([build(2, 2000), build(1, 0), called, build(4, 0, tree="other")])["repeated"]
        self.assertEqual([(x["tree"], x["minutes"], x["builds"]) for x in w], [("t1", 20, 3)])
        self.assertEqual([a["workflow"] for a in w[0]["again"]], ["ci.yml", "release.yml"])

    def test_a_tree_run_again_after_a_failure_is_no_repeat(self):
        self.assertEqual(timings.waste([build(1, 0, "failure", passed="failure"), build(2, 2000)])["repeated"], [])

    def test_a_pass_that_did_nothing_is_no_pass_of_the_work(self):
        idle, full = build(1, 0, seconds=10), build(2, 2000)
        idle["jobs"][0]["steps"].append({"name": "gradle", "started": 0, "completed": 0, "conclusion": "skipped"})
        full["jobs"][0]["steps"].append({"name": "gradle", "started": 2000, "completed": 2600, "conclusion": "success"})
        self.assertEqual(timings.waste([idle, full])["repeated"], [])

    def test_a_failed_attempt_keeps_its_minutes_when_a_rerun_passes(self):
        first = [dict(job("a", 0, 60), run_attempt=1), dict(job("b", 0, 120, "failure"), run_attempt=1)]
        again = [dict(job("a", 0, 60), run_attempt=2), dict(job("b", 610, 700), run_attempt=2)]
        fake = FakeGitHub({1: ({"path": "ci.yml", "conclusion": "success", "run_attempt": 2}, first + again)})
        runs = timings.github_runs(lambda argv: {"conclusion": "failure"} if argv[2].endswith("/attempts/1") else fake(argv), "o/r", 5)
        self.assertEqual(timings.waste(runs)["results"], {"success": {"builds": 1, "minutes": 1.5}, "failure": {"builds": 0, "minutes": 3}})

    def test_the_wait_for_a_runner(self):
        self.assertEqual(timings.waste([build(1, 100)])["queue"], [{"runner": "linux", "n": 1, "median": 30, "p90": 30}])

    def test_reruns_are_counted_apart(self):
        r = build(1, 2000)
        r["jobs"][0]["attempt"], r["attempts"], r["earlier"] = 2, 2, build(1, 0)["jobs"]
        self.assertEqual(timings.waste([r])["reruns"], {"builds": 1, "minutes": 10})

    def test_the_report_has_the_section(self):
        out = io.StringIO()
        timings.report_waste(timings.waste([build(1, 0), build(2, 2000, "cancelled")]), out)
        self.assertIn("== waste: 2 builds, 20 runner minutes", out.getvalue())
        self.assertIn("same tree again: 10 min", out.getvalue())


STAMP = "2026-01-01T00:00:00.0000000Z "


def log(*lines):
    return "".join(STAMP + x + "\n" for x in lines)


class Logs(unittest.TestCase):
    def test_cache_use(self):
        text = log("Cache hit for: k-1", "Cache restored from key: k-1", "Cache not found for input keys: b-0123456789abcdef, b-",
                   "Cache restored successfully")
        self.assertEqual(timings.cache_use(text), {"hit": 1, "miss": 1, "missed": ["b-*"]})

    def test_failure_kinds(self):
        for kind, line in (("compile", "e: file:///w/A.kt:1:2 Unresolved reference 'x'."), ("compile", "error[E0308]: mismatched types"),
                           ("static analysis", "> Task :core:detektMainJvm FAILED"), ("test", "> Task :core:jvmTest FAILED"),
                           ("test", "FAILED (failures=1)"), ("machine or network", "write: No space left on device"), ("other", "nope")):
            self.assertEqual(timings.failure_kind(log(line)), kind, line)

    def test_a_compile_error_wins_and_colours_do_not_hide_it(self):
        self.assertEqual(timings.failure_kind(log("There were failing tests", "\x1b[31merror[E0308]\x1b[0m: mismatched")), "compile")

    def test_the_script_the_runner_prints_is_not_a_finding(self):
        self.assertEqual(timings.failure_kind(log("\x1b[36;1mFAILED (failures=1)\x1b[0m")), "other")

    def test_findings_reach_the_report_and_a_missing_log_is_named(self):
        def text(argv):
            if argv[2].endswith("/3/logs"):
                raise subprocess.CalledProcessError(1, argv)
            return log("Cache not found for input keys: a") if argv[2].endswith("/1/logs") else log("Cache restored from key: a", "FAILED (errors=1)")
        jobs = [dict(job("t", 0, 300), id=1), dict(job("t2", 0, 60, "failure"), id=2), dict(job("t3", 0, 60), id=3)]
        api = FakeGitHub({1: ({"path": "ci.yml", "conclusion": "failure"}, jobs)})
        with redirect_stderr(io.StringIO()) as err:
            _, out = captured(timings.main, ["--repo", "o/r", "--forge", "github", "--logs"], api, text)
        self.assertIn("t: 1 of 1 missed one, 5m00s against - (a 1x)", out)
        self.assertIn("test: 1x, 1 min: t2 1x", out)
        self.assertIn("1 logs could not be read", err.getvalue())


class Main(unittest.TestCase):
    def test_save_then_load_gives_the_same_report(self):
        api = FakeGitHub({1: ci_run(200), 2: ci_run(260)})
        path = os.path.join(tempfile.mkdtemp(), "runs.json")
        code, first = captured(timings.main, ["--repo", "o/r", "--forge", "github", "--save", path], api)
        self.assertEqual(code, 0)
        with open(path, encoding="utf-8") as f:
            self.assertEqual(len(json.load(f)), 2)
        code, second = captured(timings.main, ["--load", path])
        self.assertEqual((code, second), (0, first))
        self.assertIn("critical chain", first)
        self.assertIn("== ci.yml: 2 runs", first)

    def test_no_runs(self):
        api = lambda argv: {"workflow_runs": []}  # noqa: E731
        self.assertEqual(captured(timings.main, ["--repo", "o/r", "--forge", "github"], api), (1, "no finished runs\n"))


if __name__ == "__main__":
    unittest.main()

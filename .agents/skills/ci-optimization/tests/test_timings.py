import io
import re
import json
import os
import sys
import tempfile
import unittest
from contextlib import redirect_stdout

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


class Forgejo(unittest.TestCase):
    def test_tasks_are_grouped_into_runs(self):
        tasks = [
            {"workflow_id": "ci.yml", "run_number": 7, "name": "check", "status": "success", "event": "pull_request",
             "head_branch": "x", "created_at": T0, "run_started_at": at(5), "updated_at": at(65)},
            {"workflow_id": "ci.yml", "run_number": 7, "name": "build", "status": "failure", "event": "pull_request",
             "head_branch": "x", "created_at": T0, "run_started_at": at(5), "updated_at": at(125)},
            {"workflow_id": "ci.yml", "run_number": 8, "name": "check", "status": "running", "created_at": T0},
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

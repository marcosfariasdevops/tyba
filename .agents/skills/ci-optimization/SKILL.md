---
name: ci-optimization
description: Find where a repository's CI spends its time and what to change, measured from the runs it already made and ranked by the time each change saves. Scripts read the last runs (GitHub Actions, Forgejo/Gitea), print the critical chain of jobs, slow and failing steps, and keep a committed ledger that later verifies whether each fix worked. A rule catalogue with sources covers the pipeline (workflow graph, caches, CI images, Rust, Gradle/Kotlin, releases, code scanning) and its use by people and agents (batching pushes, stacked branches, preview branches, reruns, cancelled runs, review beside the gate, who merges). Use when the user asks why CI is slow, to speed up or optimise CI or a workflow, to cut runner minutes or cache usage, to review a workflow for performance, to compare CI timings before and after a change, or to check whether a CI fix worked; also when many runs are cancelled or rerun, merges keep restarting the gate, or several people or agents share one CI and need rules for pushing and merging.
---

# ci-optimization

Numbers first, then rules, then a check that the change worked. The rules cover two areas: **the pipeline** (how the workflows, caches, images and builds are written) and **its use** (how people and agents push, review, rerun and merge). A well-written pipeline still wastes its minutes when every merge restarts it, so check both. All paths below are relative to this skill's directory; run the scripts from the repository's checkout.

## The ledger: what the skill learned

`scripts/ledger.py` is the skill's memory of its own fixes. Each proposed fix gets a baseline: the step's, the job's and the wall time's median, p90 and n, and the runner time per run. Once the fix lands, the runs after it get a verdict:
- **confirmed**: the median dropped by at least max(10 %, 15 s);
- **no-effect**;
- **regressed**;
- **inconclusive**: the runs prove nothing, or not yet; `verify` says why, and the entry stays pending.

How a verdict is reached:
- **Time**, by default. Only passed runs that did the same work are compared: the same event started them, the same jobs ran, and so did the same steps of the measured job (of every job for the wall time). The baseline takes the kind of run on which the target spent the most time, so runs with nothing to do are left out (`record` prints which it took), and `verify` compares it with the same kind after the change; each side needs `--min-runs` of it. The variants of a matrix count as their mean, one duration per run; when a benchmark has other variants before than after, record the wall time instead, without `--job`. A target that fails more often after the change gets no verdict.
- **A change that skips work** is recorded with `--metric runner`. The usual runs cannot prove it, since they do not show whether the change or their own work made them skip, so `verify` prints the runner time per run, with skipped work as zero, and stays inconclusive. A benchmark (step 7) gives the verdict, or a person writes it down with `ledger.py note`.
- **A change that adds, removes, renames or splits jobs or steps** makes every later run another kind of work. Use a benchmark for it from the start. A step without a name counts as renamed when its command changes, since it is called after the command.

What a verdict cannot see: a script that finds nothing to do and ends early inside a step looks like the same work done faster. Where a workflow decides that way, use a benchmark.

`ledger.py retract <id> --because "<reason>"` takes back a verdict that turns out wrong, or closes an entry that will get none; `stats` leaves it out. An entry recorded by an older version does not say what work its runs did, so it gets no verdict: record it again or close it.

The ledger lives in the repository it measures, at `.ci-optimization/ledger.jsonl` in the top level of the checkout (`CI_OPT_LEDGER` overrides it). It is committed, so everyone who clones the repository sees which fixes were tried and what they saved:
- commit `record` and `link` with the change's own pull request;
- commit what `verify`, `note` and `retract` write the way the repository takes any other change.

Never copy its entries into this skill. A lesson that holds beyond one repository reaches `references/` only through a pull request the user reviews, written without repository names (step 8).

A ledger kept outside the repository by an older version of this skill moves over with `python3 scripts/ledger.py import <path>`, run in each repository it names: it copies that repository's entries once.

## Steps

0. **Verify what is pending.**

   ```sh
   python3 scripts/ledger.py verify     # this repository's pending entries: merged? enough runs? verdict
   python3 scripts/ledger.py stats      # per rule: verdicts and the seconds actually saved
   ```

   For each new verdict, add what it taught with `ledger.py note <id> "<lesson>"`:
   - why it worked;
   - why it did not (another bottleneck took its place, or the cache never hit);
   - what to check first next time.

   Report the verdicts to the user before the new analysis. Done when no entry is left pending that could be judged.

1. **Measure.**

   ```sh
   python3 scripts/timings.py [--limit 30] [--workflow ci.yml] [--branch dev] [--event pull_request] --save <scratchpad>/runs.json
   python3 scripts/timings.py --since 2026-01-05T08:00:00Z --until 2026-01-05T18:00:00Z [--logs] --save <scratchpad>/day.json   # a whole period
   python3 scripts/timings.py --load <scratchpad>/runs.json --workflow ci.yml   # later looks, no API calls
   ```

   `--save` into a file that is there reads only the new runs. When the API's rate limit is used up, the script keeps what it has read, says when the limit resets and exits with 75: run the same command after that. Everyone who uses the same account shares that limit, so save once and look with `--load`.

   The repository and the forge come from `origin` (`--repo OWNER/NAME --forge github|forgejo` to override). GitHub gives jobs and steps; Forgejo's API gives jobs only. Per workflow it prints: runs by conclusion; wall time median and p90 (cancelled runs left out); the **critical chain** of the median run (inferred from timestamps: the job that ended last, back through the job that ended last before it started); every job's median, p90, max and total; the slowest steps by total time; `outlier` steps (max ≥ 3× median and ≥ 60 s); `matrix skew` (the same step ≥ 3× slower in one matrix variant); `failing` steps. Measure the workflows that gate merges and the release workflow apart: pass `--event pull_request` for the first.

   The `waste` section at the end says where the runner minutes went; measure a whole period for it (a day, a week, a work session). It prints:
   - the minutes by result (success, failure, cancelled), per workflow and for the branches that lost the most;
   - the minutes of rerun attempts;
   - the minutes of jobs that had already passed on the same tree;
   - the wait for each kind of runner.

   `--logs` adds the cache misses per job, set against its time, and the failures by kind (compile, static analysis, test, machine or network). It costs one API call per job, so give it a short period.

   Done when you have the output of every workflow that matters.

2. **Read what the numbers point at.** The workflows, the CI image's Containerfile, the build tool's settings (`gradle.properties`, `settings.gradle.kts`, `.cargo/config.toml`, `[profile.*]`), the change-detection scripts, and the repo's ADRs and docs on CI (an earlier decision may explain a choice that looks slow). Done when you can say, for each job on the critical chain and each step over a minute, what it does and why.

3. **Check against the catalogue.**

   | Area | The run shows or the repo has | Read |
   |---|---|---|
   | Pipeline | triggers, concurrency, skipped or duplicated work, job graph, timeouts, tests | `references/workflow.md` |
   | Pipeline | cache steps, cache keys, cache quota, ccache/sccache | `references/cache.md` |
   | Pipeline | `Initialize containers`, `apt-get`/`dnf` in a job, a CI image, setup actions | `references/images.md` |
   | Pipeline | Cargo | `references/rust.md` |
   | Pipeline | Gradle, Kotlin, Kotlin/Native | `references/gradle.md` |
   | Pipeline | a release workflow, a matrix, a reproducibility rebuild, CodeQL | `references/release.md` |
   | Use | many cancelled runs or reruns, one failure on several branches, failures that first show after the merge, merges that wait or restart the gate | `references/usage.md` |

   Each rule has an ID, a level and its official source (`references/FORMAT.md`). Done when every rule that applies has a verdict: met, partly met, not met, or not applicable with the reason.

4. **Rank.** For each rule not met, estimate the seconds it saves on the critical chain (from the step and job times, not a guess) and how often that path runs (runs per week from the run list). Sort by saved wall time × frequency for the gate, by runner minutes for cost. A change off the critical chain saves runner minutes, not waiting time: say which. Use `ledger.py stats` as evidence:
   - a rule confirmed elsewhere, with its median saving, ranks on that evidence;
   - a rule flagged as failing more often than it worked needs a reason why this case differs, or it drops.

   Done when every finding has an estimate and a source line.

5. **Report**, one row per finding, highest first:

   ```
   | # | Rule | Where | Now | Change | Saves (est.) |
   | 1 | IMG-01 | release.yml flatpak/tools (x86_64) | 15-17 min apt-get update | tools in the image | ~30 min per release |
   ```

   then what is already done well (so it is not "fixed" later), and the measurements behind each estimate. If the user wants changes, file one issue per change (the repo's own process), each with its numbers and rule source.

6. **Record a baseline for every change that goes ahead**, with the same filters you measured it with:

   ```sh
   python3 scripts/ledger.py record --rule CACHE-01 --workflow ci.yml --job "tests (linux)" --step test \
       --change "only the integration branch saves caches" --expect 120 --ref <issue> [--pr N] [--event pull_request] [--min-runs 5] [--load runs.json]
   python3 scripts/ledger.py link <id> --pr N            # once the pull request exists; verify reads its merge time
   ```

   `--job` without the matrix variant (`tests`) covers every variant. Set `--min-runs` to what the workflow can reach in a week or two: 5 for a gate, 1 or 2 for a release. For a change that skips work, add `--metric runner`. For one that adds, removes or splits jobs or steps, record a benchmark (step 7). Done when every change has an entry with a baseline.

7. **Compare on the same commits** when the usual runs differ too much to judge a change, or when a verdict must not wait for them. It costs runner minutes: without `--yes` the command only says how many, so agree on that with the user first.

   ```sh
   python3 scripts/benchmark.py run <scratchpad>/before.json small=<run id> large=<run id> full=<run id> --change "<change>"   # the cost; add --yes for 3 reruns each and the table
   python3 scripts/ledger.py record --rule WF-06 --workflow ci.yml --job tests --benchmark <scratchpad>/before.json --case full
   python3 scripts/benchmark.py run <scratchpad>/after.json small=<run id> large=<run id> full=<run id> --change "<change>" --yes
   python3 scripts/benchmark.py compare <scratchpad>/before.json <scratchpad>/after.json
   python3 scripts/ledger.py verify <id> --benchmark <scratchpad>/after.json
   python3 scripts/benchmark.py caches <scratchpad>/before.json   # the caches saved meanwhile, with the command to delete each
   ```

   - Give both files the same `--change` text. A file judges only the entry of its change and its repository.
   - Choose finished, passed runs that stand for the usual work: a small change, a large one, the full gate.
   - A rerun uses the commit and the workflow file of its run. The runs of `after` therefore come from the same code with the change on top: a branch per case, with its own run.
   - Choose runs whose pull request is still open, or that a push started. The diff of a merged pull request against its base is empty, so its rerun can skip every job and still be green. The command compares each rerun with the first attempt, says "not a measurement" when work is missing, and stops repeating that run.
   - Both sides need the same state of the caches in the table, and readable logs to know it; any difference is no result, since it can weigh more than the change. When one repeat found other caches than the rest of its side, start the case again with a new file.
   - A change that adds or repairs a cache therefore gets no verdict from a benchmark: its caches differ by design. Read `timings.py --logs` instead, which sets each job's time with a miss against its time with every cache found, together with the time of the restore and save steps, and write what you find with `ledger.py note`.
   - Repeats that failed are counted: when they are a larger share after the change, there is no result.
   - Work that ran before and is skipped after is no result either, except for the job of an entry recorded with `--metric runner`. A change that makes several jobs skip gets no verdict.
   - A difference smaller than how far the repeats lie apart is no result.
   - The command holds back while a release workflow is queued or running, and the same command goes on where it stopped.

   Done when `compare` gives a result or says there is none.

8. **Close the loop** on a later use (step 0), or when the user asks whether a change helped.
   - A confirmed saving goes into the report with its before and after medians.
   - A no-effect or regressed verdict gets its cause found and noted.
   - When the same lesson shows up in two repositories, or one lesson contradicts a rule, propose a pull request to this skill's `references/`: a pitfall line, a changed level, or a dropped rule.

## Pitfalls

- A job's `Set up job`, `Initialize containers` and cache restore are real time on the critical path; a split job pays them twice (WF-06).
- A run on a pull request that changes the CI image or the lockfile misses the caches; leave such runs out (or look at them apart) when you measure the steady state.
- Failures look like slowness: a job that fails at minute 2 is fast but wasted. The `failing:` lines tell you which step to move earlier (WF-05) or which test is flaky.
- Caches written by every pull request evict the integration branch's (CACHE-01); check the repository's cache usage (`gh api repos/OWNER/NAME/actions/cache/usage`) and add up what the caches need (CACHE-06) before adding a cache.
- Wall time hides waste: `timings.py` leaves cancelled runs out of it, yet they used runner minutes. Many cancelled runs on one pull request point at its use (AG-01, AG-03) or its concurrency (WF-12), not at a slow job.

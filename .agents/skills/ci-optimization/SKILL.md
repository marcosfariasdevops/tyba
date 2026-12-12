---
name: ci-optimization
description: Find where a repository's CI spends its time and what to change, measured from the runs it already made and ranked by the time each change saves on the critical path. A script reads the last runs (GitHub Actions through gh, Forgejo/Gitea through tea) and prints wall time, the chain of jobs that sets it, per-job and per-step medians, outlier steps, matrix variants far slower than their siblings and the steps that fail; a rule catalogue with official sources (GitHub Actions, Gradle's performance guide, Kotlin, Cargo, Docker, ccache) covers the workflow graph, caches, CI images, Rust, Gradle/Kotlin, release pipelines and code scanning. A ledger committed in the repository records a baseline for each proposed fix and, once it lands, whether it worked (confirmed, no effect, regressed), so each use starts by verifying the last one's fixes and ranks rules on what they actually saved. Use when the user asks why CI is slow, to speed up or optimise CI or a workflow, to cut runner minutes or cache usage, to review a workflow for performance, or to compare CI timings before and after a change, or to check whether a CI fix worked.
---

# ci-optimization

Numbers first, then rules, then a check that the change worked. All paths below are relative to this skill's directory; run the scripts from the repository's checkout.

## The ledger: what the skill learned

`scripts/ledger.py` is the skill's memory of its own fixes. Each proposed fix gets a baseline (the step's, the job's and the wall time's median, p90 and n). Once the fix lands, the runs after it get a verdict:
- **confirmed**: the median dropped by at least max(10 %, 15 s) over at least `--min-runs` runs;
- **no-effect**;
- **regressed**;
- **inconclusive**: too few runs yet, or not merged; it stays pending.

The ledger lives in the repository it measures, at `.ci-optimization/ledger.jsonl` in the top level of the checkout (`CI_OPT_LEDGER` overrides it). It is committed, so everyone who clones the repository sees which fixes were tried and what they saved:
- commit `record` and `link` with the change's own pull request;
- commit what `verify` and `note` write the way the repository takes any other change.

Never copy its entries into this skill. A lesson that holds beyond one repository reaches `references/` only through a pull request the user reviews, written without repository names (step 7).

A ledger kept outside the repository by an older version of this skill (`~/.claude/ci-optimization/ledger.jsonl`) moves over with `python3 scripts/ledger.py import <path>`, run in each repository it names: it copies that repository's entries once.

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
   python3 scripts/timings.py --load <scratchpad>/runs.json --workflow ci.yml   # later looks, no API calls
   ```

   The repository and the forge come from `origin` (`--repo OWNER/NAME --forge github|forgejo` to override). GitHub gives jobs and steps; Forgejo's API gives jobs only. Per workflow it prints: runs by conclusion; wall time median and p90 (cancelled runs left out); the **critical chain** of the median run (inferred from timestamps: the job that ended last, back through the job that ended last before it started); every job's median, p90, max and total; the slowest steps by total time; `outlier` steps (max ≥ 3× median and ≥ 60 s); `matrix skew` (the same step ≥ 3× slower in one matrix variant); `failing` steps. Measure the workflows that gate merges and the release workflow apart: pass `--event pull_request` for the first. Done when you have the output of every workflow that matters.

2. **Read what the numbers point at.** The workflows, the CI image's Containerfile, the build tool's settings (`gradle.properties`, `settings.gradle.kts`, `.cargo/config.toml`, `[profile.*]`), the change-detection scripts, and the repo's ADRs and docs on CI (an earlier decision may explain a choice that looks slow). Done when you can say, for each job on the critical chain and each step over a minute, what it does and why.

3. **Check against the catalogue.**

   | The run shows or the repo has | Read |
   |---|---|
   | triggers, concurrency, skipped or duplicated work, job graph, timeouts, tests | `references/workflow.md` |
   | cache steps, cache keys, cache quota, ccache/sccache | `references/cache.md` |
   | `Initialize containers`, `apt-get`/`dnf` in a job, a CI image, setup actions | `references/images.md` |
   | Cargo | `references/rust.md` |
   | Gradle, Kotlin, Kotlin/Native | `references/gradle.md` |
   | a release workflow, a matrix, a reproducibility rebuild, CodeQL | `references/release.md` |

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
   python3 scripts/ledger.py record --rule IMG-01 --workflow release.yml --job "flatpak (x86_64, kde, ubuntu-24.04)" --step tools \
       --change "flatpak tools in the image" --expect 900 --ref <issue> [--pr N] [--event pull_request] [--min-runs 5] [--load runs.json]
   python3 scripts/ledger.py link <id> --pr N            # once the pull request exists; verify reads its merge time
   ```

   `--job` without the matrix variant (`flatpak`) covers every variant. Set `--min-runs` to what the workflow can reach in a week or two: 5 for a gate, 1 or 2 for a release. Done when every change has an entry with a baseline.

7. **Close the loop** on a later use (step 0), or when the user asks whether a change helped.
   - A confirmed saving goes into the report with its before and after medians.
   - A no-effect or regressed verdict gets its cause found and noted.
   - When the same lesson shows up in two repositories, or one lesson contradicts a rule, propose a pull request to this skill's `references/`: a pitfall line, a changed level, or a dropped rule.

## Pitfalls

- A job's `Set up job`, `Initialize containers` and cache restore are real time on the critical path; a split job pays them twice (WF-06).
- A run on a pull request that changes the CI image or the lockfile misses the caches; leave such runs out (or look at them apart) when you measure the steady state.
- Failures look like slowness: a job that fails at minute 2 is fast but wasted. The `failing:` lines tell you which step to move earlier (WF-05) or which test is flaky.
- Caches written by every pull request evict the integration branch's (CACHE-01); check the repository's cache usage (`gh api repos/OWNER/NAME/actions/cache/usage`) before adding a cache.

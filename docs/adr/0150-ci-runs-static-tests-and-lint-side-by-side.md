# 0150: CI runs static checks, tests and Android lint side by side

Status: accepted, 2026-12-09. Issue #546. Supersedes the one-job point of [0146](0146-github-is-the-only-forge.md) ("split the check job by step" was rejected until its time said otherwise).

## Context
The one `check` job took 12 to 15 min on a pull request and 14 to 21 min on a push to `dev` or `master` (runs 48348467288 to 48387353262). Almost all of it went to two Gradle calls that ran one after the other on one 4-core runner: `detektChecks` (4.5 to 8 min, mostly the compiles type resolution needs) and `check coverageRatchet` (6 to 9 min: the `jvmTest` of `sharedLogic` and `sharedUI`, Android lint of both at about 2 min each, `verifyScreenshots` about 70 s, Kover). Setup, the cache restore and the seconds-long checks took under a minute. The repository is public, so GitHub's runners cost nothing and jobs run in parallel.

## Decision
- `.github/workflows/ci.yml` has five jobs. `checks` runs the seconds-long checks and `scripts/ci/affected.sh`, whose output names each Gradle job's tasks. Three jobs then run side by side, each on its own runner: `static` (`spotlessCheck`, then `detektChecks`), `tests` (`check coverageRatchet` with `-x detektChecks -x lint`) and `lint` (the `lint` task of the affected Android modules).
- `check` needs the other four and passes when each passed or was skipped. Branch protection keeps requiring `check` alone, so a job skipped because a change does not affect it does not leave a pull request waiting.
- Each Gradle job sets up Gradle with its own cache entries (the Gradle home key carries the job name), so the jobs do not race to write one entry.

## Consequences
- The wall time is the longest of the three jobs, not their sum. Each pays its own setup (about 40 s) and compiles what its tasks need, so `sharedLogic` and `sharedUI` compile up to three times, from the cache when their sources did not change.
- A spotless or detekt finding no longer stops the tests from starting; all three report on every run.
- Three runners hold the Gradle cache's entries, about three times the build cache and Gradle home entries of one job.

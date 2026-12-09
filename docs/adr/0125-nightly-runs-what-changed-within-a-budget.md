# 0125: The nightly runs only what dev changed, within a time budget

Status: accepted, 2026-11-30. Issue #459. Amends [0110](0110-one-gate-for-every-module.md) (the nightly runs PIT by package group and long fuzzing every night). Amended by [0146](0146-github-is-the-only-forge.md): the jobs run side by side on GitHub's runners, fuzzing runs every night, the state and the corpus live in the Actions cache, and PIT has 40 minutes.

## Context
The first scheduled nightly (run 815, 2026-11-30) held the only runner for 1 h 46 min and was cancelled, while five pull request runs waited about 1.5 h behind it. `release-builds` failed in 2 s on a `keytool` flag. `fuzz` took 14 min, 6 of them forking a JVM for every non-fuzz test class. Each PIT group ran the coverage of all 5624 `:sharedLogic` test classes (about 5 min) and started from nothing; `library.*` (2439 mutation units) hit its 60-minute timeout unfinished and `player.*` ran 32 more minutes. A nightly that runs everything, every night, from scratch does not fit beside pull request CI on one runner.

## Decision
- Each job records the commit it last passed in the runner's `/ci-cache/tyba-nightly` and runs only when `scripts/ci/affected.sh` finds a module it covers changed since: `sharedLogic` for `fuzz` and every PIT group, `androidApp` or `desktopApp` (with what they depend on) for `release-builds`. With nothing recorded, or run by hand, it runs. `scripts/ci/nightly.sh` holds the logic and `scripts/ci/nightly-test.sh` its cases.
- PIT is one job, last in the run: `nightly.sh pitest` runs the changed groups, the one tried longest ago first, cuts the running group off when its 20-minute budget is spent and starts none after. Each group runs only the tests of its own packages and mutates only the main classes, without Room's and kotlinx.serialization's generated ones. A group's threshold is measured that way. `library.*` leaves the nightly like `sync.*`: even its first fifth did not finish in 20 minutes (run 854).
- Job timeouts: `fuzz` 12 min, `release-builds` 15 min, `pitest` 25 min, so a night where everything changed stays under an hour of runner time and a quiet night takes seconds.

## Consequences
- A night without changes to `sharedLogic` or the apps costs three container starts and a checkout. Fuzzing no longer adds corpus on nights without changes.
- After a large change some PIT groups wait a night or more for their turn; the order keeps every group moving.
- A test in another package that kills a group's mutant no longer counts for that group, so the scores are lower than with every test, and the thresholds follow the new measure.
- `library.*` and `sync.*` have no mutation score until their hanging mutants get cheaper (docs/testing.md). A group that outgrows the budget is cut off and goes last the next night, so it cannot take every night's budget.

## Alternatives
- Raising the timeouts: the nightly then holds the runner for hours, as in run 815.
- A second runner for the nightly: the machine's 12 GB do not fit two 6 GB CI containers beside the desktop.
- PIT with every test per group: about 5 minutes of coverage per group per night before any mutant runs, and survivors run the slow sync tests.
- PIT's incremental analysis (`--historyInputLocation`): since PIT 1.30 it needs the commercial arcmutate history plugin, and without it PIT stops with "no history plugin has been installed" (run 825).

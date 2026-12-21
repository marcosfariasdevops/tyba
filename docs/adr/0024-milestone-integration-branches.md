# 0024: A milestone's work merges through its own integration branch under a light gate

Status: accepted

## Context
A milestone lands as many small pull requests, often in parallel. Each paid the full gate (static analysis, every affected test and screenshot, Android lint) and, when it touched the packaging, the Windows and macOS package builds, though the milestone's next pull request changed the same modules minutes later. The runner minutes and the wait went to checks the later work made stale.

## Decision
- Every milestone has an integration branch its work goes through, `milestone/<n>-<slug>` (its number and title), made from `dev` when its work starts (`scripts/dev/milestone.sh start`). A ruleset on `milestone/*` requires a pull request and the `check` job and blocks deletion and force-push.
- An issue in a milestone branches from that branch and its pull request goes into it: `start.sh` makes a missing branch and `pr.sh` stops without one. `finish.sh` follows the pull request's base.
- A pull request into `milestone/*` runs a light gate: the seconds-long `checks` job, the formatting check and a compile job (the affected modules' Kotlin, and their JVM tests, #1450). It skips static analysis, Android tests, coverage, lint and the desktop packages. The mode depends only on the pull request's base branch.
- The branch reaches `dev` through one pull request (`milestone.sh finish`), which runs the full gate. It stays a draft and merges only once every issue of the milestone is closed (`finish.sh` refuses it until then), so `dev` never holds part of one; `dev` merges into the branch through another (`milestone.sh sync`).
- A milestone closes once its last issue is closed and its branch has merged into `dev`.
- The jobs and the scripts are described in [docs/testing.md](../testing.md) and the [tyba-flow skill](../../.agents/skills/tyba-flow/SKILL.md).

## Alternatives
- The full gate on every pull request: correct, and the cost this replaces.
- Merging each pull request into `dev` with a lighter gate: `dev` would hold untested work between merges.
- No gate on the milestone branch: a change that does not compile would break every branch from it.

## Consequences
- Android test and static-check failures surface at the milestone's pull request into `dev`, possibly far from the commit that caused them. So `milestone.sh finish` runs per wave of merged work, though the merge waits for the end, and agents compile locally (compile tasks only, through `tyba-gradle`) before pushing to a branch into a milestone.
- Issues merged into a milestone branch are closed by `finish.sh`, since GitHub closes issues only on merges into the default branch.
- The compile job is never run on a push, so it starts from the `tests` job's Gradle home and build cache on `dev`.

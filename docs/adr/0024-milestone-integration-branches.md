# 0024: A milestone's work merges through its own integration branch under a light gate

Status: accepted

## Context
A milestone lands as many small pull requests, often worked on in parallel. Each paid the full gate (static analysis, every affected test and screenshot, Android lint) and, when it touched the packaging, the Windows and macOS package builds, though the next pull request of the same milestone changed the same modules again minutes later. The runner minutes and the wait went to checks that the milestone's later work made stale.

## Decision
- A milestone's work goes through an integration branch, `milestone/<n>-<slug>` (the milestone's number and title), made from `dev` when its work starts (`scripts/dev/milestone.sh start`). A ruleset on `milestone/*` requires a pull request and the `check` job and blocks deletion and force-push.
- An issue in a milestone with such a branch is branched from it and its pull request goes into it (`start.sh`, `pr.sh`); `finish.sh` follows the pull request's base.
- A pull request into `milestone/*` runs a light gate: the seconds-long `checks` job, the formatting check and a compile job (the main and test Kotlin of the affected modules for the JVM and Android). It skips static analysis, tests and lint, and the desktop package builds. The mode depends only on the pull request's base branch.
- The branch reaches `dev` through one pull request (`milestone.sh finish`), which runs the full gate as every pull request into `dev` does; `dev` merges into the branch through another (`milestone.sh sync`).
- A milestone closes once its last issue is closed and its branch has merged into `dev` (or it has none).
- The jobs and the scripts are described in [docs/testing.md](../testing.md) and the [tyba-flow skill](../../.agents/skills/tyba-flow/SKILL.md).

## Alternatives
- The full gate on every pull request: correct, and the cost this replaces.
- Merging each pull request into `dev` with a lighter gate: `dev` would hold untested work between merges.
- No gate on the milestone branch: a change that does not compile would break every branch started from it.

## Consequences
- Test and static-check failures surface at the milestone's pull request into `dev`, possibly far from the commit that caused them. So `milestone.sh finish` runs per wave of merged work, not only at the end, and agents compile locally (compile tasks only, through `tyba-gradle`) before pushing to a branch into a milestone.
- Issues merged into a milestone branch are closed by `finish.sh`, since GitHub closes issues only on merges into the default branch.
- The compile job is never run on a push, so it starts from the `tests` job's Gradle home and build cache on `dev`.

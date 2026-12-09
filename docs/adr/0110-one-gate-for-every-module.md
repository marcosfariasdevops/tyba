# 0110: One gate for every module

Status: accepted, 2026-11-28. Issue #350. Amends [0099](0099-zero-findings-every-standard-rule.md) (coverage, PIT and fuzzing rows). Amended by [0111](0111-drop-mstack.md) (mstack and its stages are gone; CI runs `.forgejo/workflows/ci.yml`) and [0122](0122-ci-skips-gradle-on-wip-and-master-pushes.md) (a `WIP:` pull request skips the Gradle steps) and [0123](0123-ci-builds-only-affected-modules.md) (Gradle runs only for the affected modules) and [0125](0125-nightly-runs-what-changed-within-a-budget.md) (the nightly runs only what changed, within a budget). Amended by [0146](0146-github-is-the-only-forge.md) (CI runs `.github/workflows/ci.yml` and `.github/workflows/nightly.yml` on GitHub's runners).

## Context
The mstack stage of a module decided which checks ran on it. The beta modules (extension-api, sharedLogic, testing) ran the tests, coverage (50%), imports, no-mocks, comments, flags and docs checks; the alpha modules (sharedUI, androidApp, desktopApp, harness and the rest of the tree) ran only formatting, doc links and secrets in mstack. Gradle's `check` covered them all, but nothing stopped coverage in sharedUI, desktopApp or harness from falling, and the comment and no-mocks rules did not hold there. Two tools existed but no workflow ran them: PIT and long fuzzing. The coverage numbers also counted generated code (Compose resources, Room's DAO implementations).

## Decision
- Every stage runs the same checks. A stage now names only the release channel and the process, never a lighter gate.
- Coverage is a ratchet per module: `config/coverage/floors.properties` holds each module's line and branch floor, set at today's coverage, and `./gradlew coverageRatchet` fails when the merged Kover report drops below one. A change that lifts a module raises its floor. Floors never go down. The target for every module is 85%.
- Generated code is left out of the Kover report.
- The baseline profile module gets the shared conventions (warnings as errors, detekt), and `check` compiles it. AGP has no lint for a test module.
- CI runs `./gradlew --continue check coverageRatchet` on every pull request.
- `.forgejo/workflows/nightly.yml` runs every night on `dev`, and on demand: Jazzer in fuzzing mode with the corpus kept in the runner's cache, then PIT on sharedLogic by package group, each group with a mutation-score threshold that only goes up.
- Nothing needs a local run. Local runs are for working on a change: the tests it touches, or reproducing a CI failure.

## Consequences
- Pull requests in the former alpha modules get the comment, no-mocks, imports and docs checks. The first pass fixed their findings.
- A pull request that adds code without tests in a module that sits at its floor fails. Raising a floor is part of the change that adds the tests.
- detekt's type-resolved tasks, which run the rules that need types, join `check` once their 364 findings reach zero (#351), as ADR 0099 requires of every tool.
- A scheduled workflow runs from the default branch's copy of the file, so the nightly run starts once this reaches `master`. Until then it runs by hand.
- PIT on `sync.*` stays out of the nightly run until its timed-out mutants are fixed (docs/testing.md).

## Alternatives
- Promote every module to one stage: rejected. The release channel is the lowest stage, so every module at beta would move the version tags from alpha to beta.
- One coverage number for all modules (mstack's per-stage threshold): at 85% CI would be red until the missing tests are written; at 50% it would not stop sharedUI or sharedLogic from falling.
- PIT and fuzzing on every pull request: the full PIT run takes hours, and the host has already run out of memory under the current check job.
- Android instrumented tests, StrictMode and LeakCanary in CI: they need KVM and an emulator, which the 12 GB runner host cannot fit next to the check job.

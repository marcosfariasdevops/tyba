# 0122: CI skips Gradle on WIP pull requests and on master pushes

Status: accepted, 2026-11-30. Issue #438. Amends [0110](0110-one-gate-for-every-module.md) (the gate runs on every pull request) and [0111](0111-drop-mstack.md) (gitleaks over the whole tree on `master`). Amended by [0123](0123-ci-builds-only-affected-modules.md) (every edit of a ready pull request runs the affected Gradle tasks). The `WIP:` mode and the missing push run are superseded by [0146](0146-github-is-the-only-forge.md): a draft pull request runs CI like any other, and a push to `dev` or `master` runs every module.

## Context
On 2026-11-29 (CI runs 736 to 792) about 200 of 352 Gradle minutes went to work that did not need doing. Every push to a pull request still being built (the waves of a feature batch) paid the 15 to 20 minute Gradle job on the runner's one slot. A formatting or detekt finding only showed after the tests, at the end of that job. Every merge into `master` ran the whole job a second time on a tree its pull request from `dev` had already tested.

## Decision
- A pull request whose title starts with `WIP:` runs only the checks that take seconds (commit lint, gitleaks, `scripts/check/docs.sh`) and skips the Gradle steps. The workflow also runs on `edited`, so retitling the pull request runs the full job on the same head commit.
- A `static` step, `./gradlew --continue spotlessCheck detektChecks`, runs before `./gradlew --continue check coverageRatchet` in the same job and daemon.
- `ci.yml` has no push trigger. `dev` and `master` take only pull requests, and the required check stays `ci / check (pull_request)`.

## Consequences
- A WIP pull request shows a green required check that did not build. It must not be merged before it is retitled and the full run passes; review and the merge rule hold this, not a tool.
- `master` has no push run, so gitleaks scans pull request commits only; branch protection keeps commits from reaching `master` without a pull request.
- A static finding stops the job before the tests, so a run reports static findings or test results, not both.
- Forgejo sends one `edited` event per changed field (title, description), so on `edited` the Gradle steps run only when the edit takes `WIP:` off the title; a description edit or another retitle runs the seconds-long checks only.

## Alternatives
- A draft flag instead of the title: Forgejo marks a draft pull request by its `WIP:` title prefix, so the title is the draft flag.
- Separate jobs per check: the runner has one slot, so they would run one after another, each with its own container and Gradle configuration (`docs/build-performance.md`).
- Skipping the whole job on WIP: the commit lint and gitleaks would not run either, and they take seconds.

---
id: 002.1
title: "CI: Gradle skipped on WIP: pull requests, a fast static step, no run on pushes to master"
wave: 002
depends_on: [001.1]
---

## Goal
Three changes to `.forgejo/workflows/ci.yml` (issue #438, approved by the user):
1. A pull request whose title starts with `WIP:` runs only the checks that take seconds (checkout, commits, secrets, docs) and skips every Gradle step. The workflow also runs when a pull request is edited, so retitling it from `WIP: ...` to its final title runs the full job on the same head commit. The required check `ci / check (pull_request)` then passes on a WIP pull request without Gradle; that is accepted, because a WIP pull request is not merged (AGENTS.md already asks for a `WIP:` title while a pull request is not ready).
2. A `static` step before `gradle` runs `./gradlew --continue spotlessCheck detektChecks`, so a formatting or detekt finding fails in a few minutes instead of after the tests. `detektChecks` is the lifecycle task plan 001.1 added in every module with detekt; it runs exactly the detekt tasks `check` runs. The `gradle` step stays `./gradlew --continue check coverageRatchet`, and finds those tasks up to date. Both steps share the job's `GRADLE_OPTS` (one worker, Kotlin in-process) and the daemon the first one starts.
3. The `push: branches: [master]` trigger goes. Branch protection on `dev` and `master` requires only `ci / check (pull_request)`, and `master` only takes merges of pull requests from `dev`, whose run already tested the tree. With it go the push-only branches of the steps (`gitleaks dir` over the whole tree, the `if: github.event_name == 'pull_request'` on `commits`).

ADR 0110 says CI runs `check coverageRatchet` on every pull request, and ADR 0111 says gitleaks scans the whole tree on `master`; both change, so this plan adds a new ADR that amends them.

## Scope
In: `.forgejo/workflows/ci.yml`, a new ADR in `docs/adr/`, the Status lines of `docs/adr/0110-one-gate-for-every-module.md` and `docs/adr/0111-drop-mstack.md`, `docs/adr/README.md` (regenerated), the CI paragraph of `docs/testing.md`, the CI section of `docs/build-performance.md`, the Checks bullet of `AGENTS.md`.
Not in: `nightly.yml`, `release.yml`, any Gradle file, the CI image.

## Files
- `.forgejo/workflows/ci.yml`
- `docs/adr/NNNN-ci-skips-gradle-on-wip-and-master-pushes.md` (new; NNNN is the next free number on `origin/dev` when you start, 0122 at planning time)
- `docs/adr/0110-one-gate-for-every-module.md`
- `docs/adr/0111-drop-mstack.md`
- `docs/adr/README.md`
- `docs/testing.md`
- `docs/build-performance.md`
- `AGENTS.md`

## Steps
1. `ci.yml`, trigger:
   ```yaml
   on:
     # why: edited, so retitling a WIP: pull request runs the Gradle steps it skipped (#438). No push run: master and dev take only
     # pull requests, whose run already tested the merged tree, and the required check is the pull_request one (#344, #438)
     pull_request:
       types: [opened, synchronize, reopened, edited]
   ```
   Remove `push: branches: [master]` and its comment (its rationale moves into the comment above).
2. `ci.yml`, steps:
   - `commits`: drop `if: github.event_name == 'pull_request'` (every run is a pull request now).
   - `secrets`: keep only the pull request branch: `run: gitleaks git --no-banner --redact --log-opts="origin/$BASE_REF..HEAD" .` with its `env: BASE_REF`.
   - `docs`: unchanged.
   - `android-sdk`, then the new `static`, then `gradle`: each gets `if: ${{ !startsWith(github.event.pull_request.title, 'WIP:') }}`. Put one `why:` comment above `android-sdk` saying a `WIP:` pull request runs only the checks that take seconds, and the full job runs once it is retitled.
   - The new step, between `android-sdk` and `gradle`:
     ```yaml
     # why: formatting and detekt fail in minutes, before the tests run; the gradle step then finds them up to date (#438)
     - name: static
       if: ${{ !startsWith(github.event.pull_request.title, 'WIP:') }}
       run: ./gradlew --continue spotlessCheck detektChecks
     ```
   - `gradle` keeps `run: ./gradlew --continue check coverageRatchet` and its comment.
   - Keep the existing comment above `commits` about the quick checks running first; adjust it if it now reads wrong.
3. New ADR (copy the shape of `docs/adr/0111-drop-mstack.md`: title line `# NNNN: ...`, `Status: accepted, <today's date>. Issue #438. Amends [0110](0110-one-gate-for-every-module.md) and [0111](0111-drop-mstack.md).`, then Context, Decision, Consequences, Alternatives). Content:
   - Context: CI runs of 2026-11-29 (runs 736 to 792): every push to a WIP branch paid the 15 to 20 minute Gradle job on the one-slot runner; a formatting or detekt finding showed only after the tests; every merge into `master` ran the whole job a second time on a tree its pull request had already tested.
   - Decision: the three changes above; the required check stays `ci / check (pull_request)`.
   - Consequences: a WIP pull request shows a green check that did not build; it must not be merged before it is retitled and the full run passes (review and the merge rule hold this, not a tool). `master` has no push run, so a commit that reached it without a pull request is not scanned; branch protection forbids that. A static finding stops the job before the tests, so a run reports either static findings or test results, not both.
   - Alternatives: a draft flag instead of the title (Forgejo's `WIP:` prefix is its draft marker, so the title is the draft flag); separate jobs per check (the runner has one slot, see `docs/build-performance.md`); skipping the whole job on WIP (then the commit lint and gitleaks would not run either).
4. Add "Amended by [NNNN](NNNN-....md) (WIP pull requests skip Gradle; ...)" to the Status lines of ADR 0110 and ADR 0111, the way ADR 0099's Status line names its amendments. Do not edit their Decision text. Then `sh scripts/check/adr-index.sh > docs/adr/README.md`.
5. `docs/testing.md`, the paragraph after "Before you commit": CI runs the commit lint, gitleaks, `scripts/check/docs.sh`, then `./gradlew --continue spotlessCheck detektChecks` and `./gradlew --continue check coverageRatchet`, on every pull request; on a `WIP:` pull request only the first three.
6. `docs/build-performance.md`, section CI: the first sentence lists the new order (commit lint, gitleaks, doc check, the static step, then `check coverageRatchet`) and says a `WIP:` pull request stops after the doc check; add one bullet: the static step runs in the same job and daemon, so it costs no extra container or configuration. Keep the memory subsection.
7. `AGENTS.md`, Checks bullet: `.forgejo/workflows/ci.yml` runs on every pull request (not on pushes), the static step, and that a `WIP:` title skips the Gradle steps until the pull request is retitled. Keep the rest of the bullet.
8. Commit: `ci: skip Gradle on WIP pull requests, run spotless and detekt first, drop the master push run` and `docs(adr): NNNN CI skips Gradle on WIP pull requests and on master pushes`.

## Acceptance
```sh
python3 -c 'import yaml; d=yaml.safe_load(open(".forgejo/workflows/ci.yml")); on=d.get("on", d.get(True)); assert set(on) == {"pull_request"}, on; assert on["pull_request"]["types"] == ["opened", "synchronize", "reopened", "edited"]; steps=d["jobs"]["check"]["steps"]; names=[s["name"] for s in steps]; s={x["name"]: x for x in steps}; assert names.index("docs") < names.index("android-sdk") < names.index("static") < names.index("gradle"), names; assert all("WIP:" in s[n]["if"] for n in ("android-sdk", "static", "gradle")); assert all("if" not in s[n] for n in ("commits", "secrets", "docs")); assert s["static"]["run"].strip() == "./gradlew --continue spotlessCheck detektChecks"; assert s["gradle"]["run"].strip() == "./gradlew --continue check coverageRatchet"; assert "gitleaks dir" not in s["secrets"]["run"]'
! grep -q 'branches: \[master\]' .forgejo/workflows/ci.yml
tyba-gradle spotlessCheck detektChecks --dry-run --console=plain | grep -q '^:sharedLogic:detektMainJvm SKIPPED$'
sh scripts/check/adr-index.sh | diff - docs/adr/README.md
ls docs/adr | grep -q -- '-ci-skips-gradle-on-wip-and-master-pushes.md$'
grep -q 'WIP:' AGENTS.md
grep -q 'detektChecks' docs/testing.md
grep -q 'detektChecks' docs/build-performance.md
```

## Risks
- Forgejo Actions evaluates `startsWith` and `github.event.pull_request.title` like GitHub; if a test pull request shows the steps skipped on a non-WIP title (or run on a WIP one), check the expression against the run's event payload. Open the pull request of this plan with a `WIP:` title first, look at the run (Gradle steps skipped), then retitle it and check the full run starts.
- `edited` also fires on a body edit, which reruns the job; with a warm cache that costs a few minutes. Acceptable; filter on `github.event.changes.title` only if Forgejo's payload carries it.
- Another branch may take the next ADR number first: take it from `origin/dev` when you start and again before the pull request is merged.

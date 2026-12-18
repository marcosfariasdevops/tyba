# Task: wire the new :feature-player module into the checks, CI paths and docs (issue #1252)

## Context
Commit f68a7ec8 moved the sharedUI packages `player` and `watch` (main source sets only; Kotlin packages unchanged: `io.gitlab.marcosfariasdev.tyba.sharedui.player` / `.watch`) into the new Gradle module `:feature-player` (directory `feature-player/`), with their `strings_player_*.xml` behind `PlayerRes` in `io.gitlab.marcosfariasdev.tyba.featureplayer.resources`. It also moved `BookmarkViews.kt`, `QrCode.kt`, `QrScanner.kt` and `QueueBounce.kt` into ui-core's `core` package. settings.gradle.kts, `feature-player/build.gradle.kts` (plugin `tyba.ui.library`), sharedUI (`implementation(projects.featurePlayer)`, `hostTestComposeResourcesOf`) and desktopApp's test dependency are done. Do the same remaining wiring that commit 3afd11e4 did for `:feature-reader` (read it with `git show 3afd11e4`), now for `:feature-player`.

## Scope
- Write only in: scripts/ci, .github/workflows, architecture, build.gradle.kts (root), sharedUI/src/commonTest/kotlin/StringResourcesTest.kt, ARCHITECTURE.md, AGENTS.md (root), sharedUI/AGENTS.md, feature-player/AGENTS.md (new), .agents/rules, docs/testing.md, docs/ui.md, docs/build-performance.md, docs/platforms.md.
- Do NOT move or edit Kotlin source files of the modules, build scripts other than the root one, or `.agent-delegate/`.

## Tasks
1. `scripts/ci/affected-test.sh` and `scripts/ci/desktop-paths-test.sh`: expectations now include `:feature-player` after `:feature-reader` (failing sample: `FAIL lint logic: got :sharedLogic:lint :ui-core:lint :feature-reader:lint :feature-player:lint :sharedUI:lint :androidApp:lint`). Add a case: a file under `feature-player/src/commonMain/kotlin/` affects `:feature-player`, `:sharedUI` and the apps but not `:ui-core`, `:feature-reader` or `:sharedLogic`. Run `sh scripts/ci/affected-test.sh` and `sh scripts/ci/desktop-paths-test.sh` until they pass.
2. `.github/workflows/*.yml` paths filters: add `feature-player/**` with the same exclusions `feature-reader` has.
3. `architecture/src/test/kotlin/ArchitectureTest.kt`: everywhere `feature-reader` appears (module lists, path checks, package maps, modulesOnlyDependDownTheLayers), add `feature-player` the same way. Add a rule like the feature-reader one: main files of packages `sharedui.player` and `sharedui.watch` live only under `/feature-player/`, and files under `/feature-player/` import no `$base.sharedui.` package except core, itemdialogs, player, watch (plus `$base.uicore.resources` and `$base.featureplayer.resources`). The feature-reader rule must also not let reader import player and vice versa. Any lambda variable used in a string template must be in scope.
4. Root `build.gradle.kts` Kover: add `:feature-player` to the reported list and exclude `io.gitlab.marcosfariasdev.tyba.featureplayer.resources` like the feature-reader resources package.
5. `sharedUI/src/commonTest/kotlin/StringResourcesTest.kt`: also walk `../feature-player/src/commonMain/composeResources`.
6. Docs: `ARCHITECTURE.md` (module table row for `feature-player` like `feature-reader`'s; remove `player` and `watch` from sharedUI's package list; Mermaid dependency graph: feature-player depends on ui-core, sharedUI on it, desktopApp test-only on it; the Conventions bullets naming feature-reader; in the convention plugin list replace "and `tyba.compose` (" with ", `tyba.compose` (" so the list has one "and"). Root `AGENTS.md` Layout bullet: player and watch screens live in `feature-player`. `sharedUI/AGENTS.md`, `docs/testing.md`, `docs/ui.md`, `docs/build-performance.md` and `docs/platforms.md` wherever feature-reader is named as a feature module. New `feature-player/AGENTS.md` modelled on `feature-reader/AGENTS.md` (what lives here, depends only on ui-core, strings in `strings_player_*.xml` via `PlayerRes`, tests in sharedUI, applies `tyba.ui.library`). Then run `sh scripts/check/agents.sh --write` so `.agents/rules/feature-player.md` is generated.

## Done when
`sh scripts/check/fast.sh --fix` passes (it runs docs, affected-test and agents checks without Gradle).

## Rules
- Follow the repository's `AGENTS.md`. Docs describe the present: no issue numbers or plans in ARCHITECTURE.md or docs/.
- Never run Gradle (no ./gradlew, no tyba-gradle): the host lacks memory; CI compiles.
- Do not commit, push, merge or open a pull request: leave changes in the working tree. Do not ask questions: report any blocker instead.

## Report
List the files changed per task, the result of the done-when check, and anything left undone or uncertain.

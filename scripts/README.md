# scripts

Shell for what Gradle does not do: git, GitHub, the CI jobs and packaging outside Gradle. Builds, tests and checks are Gradle tasks (`build-logic`). Every script runs from any directory (`sh scripts/<dir>/<name>.sh`); its header says what it takes.

| Folder | What | Scripts |
| --- | --- | --- |
| `scripts/check` | Checks CI runs besides Gradle | `commits.sh` and `commit-header.sh` (Conventional Commits), `docs.sh` (links and paths in the docs), `adr-index.sh` (prints `docs/adr/README.md`), `test-commits.sh` (a `test(...)` commit changes only tests), `agents.sh` (skills, symlinks, `.claude/agents`, `.codex/agents`, `.agents/agents`, `.agents/rules` and `.claude/settings.json` agree with `.agents/skills`, `.agents/roles`, the nested `AGENTS.md` files and `.antigravityignore`; `--write` regenerates them), `fast.sh` (the checks that take seconds, ktlint on the changed Kotlin files included, run by the pre-push hook; `--fix` formats and regenerates the ADR index and the agent files) |
| `scripts/ci` | The CI jobs | `jdk.sh` (fetches the exact Temurin build), `android-sdk.sh` (installs the pinned SDK in a job), `affected.sh` (the Gradle tasks a change needs) and `affected-test.sh` (its cases), `nightly.sh` (what the nightly runs) and `nightly-test.sh` (its cases) |
| `scripts/package` | Packages built outside Gradle | `flatpak.sh`, `metainfo.sh` (Flatpak release list), `icons.sh` (the Windows and macOS icons) |
| `scripts/release` | Versions, tags and the GitHub release | `tag.sh` (tags the next release), `version.sh`, `changelog.sh`, `github.sh` (uploads to the GitHub release) |
| `scripts/dev` | A dev machine | `setup.sh` (checks `gh`, enables the hooks, installs `tyba-gradle`), `tyba-gradle` (local Gradle, one run at a time), `flags.sh` (bundles the country flags), `tdd-worktree.sh` (a worktree without the implementation or without the tests, for TDD), `start.sh` (starts or continues the work on an issue in a worktree), `pr.sh` (pushes the branch, opens its draft pull request), `ci.sh` (waits for a pull request's CI, prints a failed job's log), `finish.sh` (auto-merges an approved low-risk pull request, then removes its worktree and branch; `--sweep` for every merged one); `tests/` holds their tests, with a fake `gh` |
| `scripts/hooks` | Git hooks (`core.hooksPath`) | `commit-msg`, `pre-commit`, `pre-push` |

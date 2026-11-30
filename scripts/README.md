# scripts

Shell for what Gradle does not do: git, the forge, the CI host and packaging outside Gradle. Builds, tests and checks are Gradle tasks (`build-logic`). Every script runs from any directory (`sh scripts/<dir>/<name>.sh`); its header says what it takes.

| Folder | What | Scripts |
| --- | --- | --- |
| `scripts/check` | Checks CI runs besides Gradle | `commits.sh` and `commit-header.sh` (Conventional Commits), `docs.sh` (links and paths in the docs), `adr-index.sh` (prints `docs/adr/README.md`) |
| `scripts/ci` | The CI runner's host and jobs | `image.sh` (builds the check job's image), `android-sdk.sh` (installs the pinned SDK in a job), `affected.sh` (the Gradle tasks a change needs) and `affected-test.sh` (its cases) |
| `scripts/package` | Packages built outside Gradle | `flatpak.sh`, `portable.sh` (Windows and macOS, with `msi.sh` and `windows-jvm-args.sh`), `metainfo.sh` (Flatpak release list) |
| `scripts/release` | Versions, tags and the forge | `tag.sh` (tags the next release), `version.sh`, `changelog.sh`, `upload.sh` and `prune.sh` (Forgejo releases), `sync-public.sh` (the GitLab mirror) |
| `scripts/dev` | A dev machine | `setup.sh` (tea, its logins, the hooks, the sync timer) |
| `scripts/hooks` | Git hooks (`core.hooksPath`) | `commit-msg`, `pre-commit` |

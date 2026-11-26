# AGENTS.md

- Read `docs/PRD.md` for scope and `docs/adr/` for why. A change that contradicts an ADR needs a new ADR, not a silent edit.
- Never add source or scraping code to this repo. Extensions live in `tyba-extensions` ([ADR 0003](docs/adr/0003-extension-trust.md)).
- Pick libraries on their own merits. Don't import other apps' setups or code (FreeTube, Materialious, Grayjay and Mihon are GPL, AGPL or non-commercial).
- Read and write settings with `pref`, `set` or `rememberPref` on the `Pref`. Do not add a function that only forwards to a public `Pref`; `PrefTest.noFunctionOnlyForwardsToAPublicPref` fails the gate on one.
- Git: run `mstack who` first, then `mstack branch <issue>` (`mstack branch <issue> --wt` for parallel work; clean up with `mstack worktree prune`), commit per step, run `./gradlew spotlessApply` (the `jvm-format` check holds every Kotlin file a change touches against `origin/dev` to ktlint), `sh scripts/check.sh` and `mstack check`, then `mstack pr open` and `mstack pr finish --push`. Fix posted text with `mstack issue edit <n>` and `mstack pr edit`; wait on the forge with `mstack wait pr|issue|branch` under a Monitor. The merge into `dev` happens on Forgejo, not locally.
- Run: desktop `./gradlew :desktopApp:run`; Flatpak `sh scripts/flatpak.sh`; portable Windows and macOS packages `sh scripts/portable.sh` (to `build/portable`); every package and the signed extension repo `sh scripts/dist.sh` (to `~/Downloads/tyba-<version>`).
- Release (only when asked): after a PR from `dev` into `master` is merged, on `master` run `mstack release --dry-run`, then `mstack release` and `git push origin <tag>`; the tag pipeline builds the APK. The version and notes come from the commits; nothing in the tree is bumped.

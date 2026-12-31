# Contributing

Thanks for helping with Tyba. Bugs and ideas go in the [issues](https://github.com/marcosfariasdevops/tyba/issues); security problems go through [SECURITY.md](SECURITY.md). Everyone taking part follows the [Code of Conduct](CODE_OF_CONDUCT.md).

## Before you start

For anything beyond a small fix, open an issue first and say what you plan, so we can agree on the approach before you spend time on it. Read the [PRD](docs/PRD.md) for what the app does and leaves out, and the [ADRs](docs/adr/README.md) behind the part you change: a change that goes against one edits that ADR in place and says why in the pull request (then `sh scripts/check/fast.sh --fix` regenerates the ADR index), and a change of behaviour updates the topic doc under `docs/`. The app has no sources of its own: source and scraping code goes to the extensions (the official ones are in [tyba-official-extensions](https://github.com/marcosfariasdevops/tyba-official-extensions)), never here ([ADR 0004](docs/adr/0004-extension-trust.md)). The UI follows Material 3 and its adaptive layouts. [AGENTS.md](AGENTS.md) holds the full rules; this page is the short version.

## Building and checking

You need JDK 25 (`jdk` in `gradle/libs.versions.toml`) and the Android SDK (`local.properties` with `sdk.dir`). Running the desktop app and building the APK also need [Rust](https://rustup.rs), and the APK the NDK ([translation](docs/translation.md#building-it)). Then:

```sh
sh scripts/dev/setup.sh                       # once: the git hooks and tyba-gradle
./gradlew :app:desktopApp:run                     # run the desktop app
./gradlew :app:androidApp:assembleDebug           # build the Android app
sh scripts/check/fast.sh --fix                # format and regenerate before committing
```

[`docs/testing.md`](docs/testing.md) says what to test and where. CI runs the full gate (tests, ktlint, detekt, Android lint, the architecture rules and the coverage floors) on every pull request; you only need to run the test you changed. Every tool runs with its full rule set and the tree holds zero findings: fix a finding rather than suppress it.

## Text and translations

The interface is in English, Brazilian Portuguese and Simplified Chinese. A new string goes into all three, with the words the [glossary](GLOSSARY.md) uses.

## Commits and pull requests

From issue to merge, with what each step runs:

```mermaid
flowchart TD
    issue["issue<br/>gh issue create"] --> start["sh scripts/dev/start.sh n<br/>worktree type-n-slug from origin/dev"]
    start --> commit["commit"]
    commit --> hooks["commit-msg: Conventional Commits, Refs #n<br/>pre-commit: gitleaks"]
    hooks --> commit
    commit --> push["git push<br/>pre-push: scripts/check/fast.sh"]
    push --> pr["sh scripts/dev/pr.sh<br/>draft pull request into dev"]
    pr --> review["reviewer comment review<br/>at the tier review-tier.sh names, none for skip"]
    pr --> ci["CI: required check"]
    review --> fixes["apply every finding, one push"]
    ci --> fixes
    fixes --> ready["gh pr ready n"]
    ready --> finish["sh scripts/dev/finish.sh n<br/>auto-merge into dev"]
```

- Branch from `dev` as `<type>/<n>-<slug>` (`feat/12-seek-by-chapter`), and open the pull request into `dev`, not `master`. Every milestone has an integration branch (`milestone/<m>-<slug>`): an issue in a milestone branches from it and opens its pull request into it instead, and the branch merges into `dev` only once every issue of the milestone is closed; `start.sh`, `pr.sh` and `finish.sh` hold to that ([ADR 0024](docs/adr/0024-milestone-integration-branches.md)).
- Commit headers follow [Conventional Commits](https://www.conventionalcommits.org/): `fix(player): keep the queue after a seek`. The release notes are made from them.
- Keep a pull request to one change that closes its issue, and merge `dev` into the branch rather than rebasing it.

[AGENTS.md](AGENTS.md) has the rules, and the [tyba-flow skill](.agents/skills/tyba-flow/SKILL.md) the procedure for each step: the hooks, review, CI and merging.

## Releases

A release happens only when a maintainer asks for one. The version and the notes come from the commits:

```mermaid
flowchart TD
    dev["dev"] --> pr["pull request dev into master"]
    pr --> master["master, CI push run"]
    master --> preview["tag-release.yml preview<br/>version and notes"]
    preview --> approve["the owner approves<br/>release environment"]
    approve --> tag["sh scripts/release/tag.sh --push<br/>tag v*"]
    tag --> gate["release.yml gate<br/>tag name, tag on master, ci.yml passed"]
    gate --> packages["packages, desktop and ios<br/>APK, MSI, AppImage, DMG and .ipa"]
    gate --> flatpak["flatpak-x64 and flatpak-arm64"]
    gate --> captures["captures<br/>app screens for the home page"]
    packages --> release["GitHub release<br/>scripts/release/github.sh"]
    flatpak --> release
    captures --> release
    release --> site["site.yml<br/>home page with the new version"]
```

## Licence

The app is [GPL-3.0](LICENSE) and the extension API is Apache-2.0. By contributing you agree that your contribution is licensed the same way as the code it changes.

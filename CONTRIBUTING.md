# Contributing

Thanks for helping with Tyba. Bugs and ideas go in the [issues](https://github.com/marcosfariasdevops/tyba/issues); security problems go through [SECURITY.md](SECURITY.md). Everyone taking part follows the [Code of Conduct](CODE_OF_CONDUCT.md).

## Before you start

For anything beyond a small fix, open an issue first and say what you plan, so we can agree on the approach before you spend time on it. Read the [PRD](docs/PRD.md) for what the app does and leaves out, and the [ADRs](docs/adr/README.md) behind the part you change: a change that goes against one edits that ADR in place and says why in the pull request (then `sh scripts/check/adr-index.sh > docs/adr/README.md`), and a change of behaviour updates the topic doc under `docs/`. The app has no sources of its own: source and scraping code goes to the extensions (the official ones are in [tyba-official-extensions](https://github.com/marcosfariasdevops/tyba-official-extensions)), never here ([ADR 0004](docs/adr/0004-extension-trust.md)). The UI follows Material 3 and its adaptive layouts. [AGENTS.md](AGENTS.md) holds the full rules; this page is the short version.

## Building and checking

You need the JDK that `jdkBuild` in `desktopApp/build.gradle.kts` names and the Android SDK (`local.properties` with `sdk.dir`). Then:

```sh
sh scripts/dev/setup.sh                       # once: the git hooks and tyba-gradle
./gradlew :desktopApp:run                     # run the desktop app
./gradlew :androidApp:assembleDebug           # build the Android app
tyba-gradle :sharedLogic:spotlessApply        # format each module you touched before committing
```

[`docs/testing.md`](docs/testing.md) says what to test and where. CI runs the full gate (tests, ktlint, detekt, Android lint, the architecture rules and the coverage floors) on every pull request; you only need to run the test you changed. Every tool runs with its full rule set and the tree holds zero findings: fix a finding rather than suppress it.

## Text and translations

The interface is in English, Brazilian Portuguese and Simplified Chinese. A new string goes into all three, with the words the [glossary](GLOSSARY.md) uses.

## Commits and pull requests

- Branch from `dev` as `<type>/<n>-<slug>` (`feat/12-seek-by-chapter`), and open the pull request into `dev`, not `master`.
- Commit headers follow [Conventional Commits](https://www.conventionalcommits.org/): `fix(player): keep the queue after a seek`. The hooks the setup script enables check them, and so does CI; the release notes are made from them.
- Keep a pull request to one change, and say in its description which issue it closes (`Closes #12`).
- CI has to pass before the pull request is merged. Don't rebase a branch after review starts; to catch up with `dev`, merge `dev` into it.

## Licence

The app is [GPL-3.0](LICENSE) and the extension API is Apache-2.0. By contributing you agree that your contribution is licensed the same way as the code it changes.

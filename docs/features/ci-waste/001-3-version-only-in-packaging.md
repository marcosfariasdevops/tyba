---
id: 001.3
title: Only packaging builds read the release version and the tag notes
wave: 001
depends_on: []
---

## Goal
Today every build reads the git tags at configuration time:
- `build.gradle.kts` (root): `val appVersion = providers.exec { commandLine("sh", file("scripts/release/version.sh").path) }...get()` and `allprojects { version = appVersion }`. Consumers of `project.version`: `androidApp/build.gradle.kts` (`versionName`, `versionCode` via `versionCodeOf`, the per-ABI `out.versionCode`, the `releaseApks` file names), `desktopApp/build.gradle.kts` (`nativeDistributions.packageVersion`), `sharedUI/build.gradle.kts` (`aboutFiles` writes `version.txt`), and every module's jar names.
- `sharedUI/build.gradle.kts`: `aboutFiles` writes `CHANGELOG.md` (the output of `scripts/release/changelog.sh`, which reads every tag's notes), `LICENSE` and `version.txt` into `sharedUI/src/commonMain/composeResources/files/about/` (gitignored). Every Compose resources task of sharedUI depends on it, so the files reach sharedUI's jvm resources, its tests and screenshot goldens, its Android assets and lint, and every module downstream.

So a new tag changes the inputs of nearly every test, lint and resource task, and CI reruns them all. After this change a build reads the real version and the tag notes only when it is given `-PappVersion=<version>`, and only the packaging entry points pass it: `scripts/package/flatpak.sh`, `scripts/package/portable.sh` and the android step of `.forgejo/workflows/release.yml`. Every other build (CI's check job, tests, lint, detekt, `./gradlew :desktopApp:run`, the verify-tyba journeys) uses the fixed version `0.0.0-dev` and a changelog made from the tracked `CHANGELOG.md` alone, so a new tag changes no cache key there.

Accepted by the user (issue #438): in dev builds and tests Settings > About shows `0.0.0-dev` and the changelog without the tag notes; packaged builds (APK, Flatpak, portable zips, MSI) show the real version and changelog; release APKs keep their exact `versionName` and `versionCode`. No test asserts the real version (checked: no test reads `version.txt` or the changelog).

## Scope
In: root `build.gradle.kts`, `sharedUI/build.gradle.kts`, `scripts/release/changelog.sh`, `scripts/package/flatpak.sh`, `scripts/package/portable.sh`, `.forgejo/workflows/release.yml`, `docs/build-performance.md`, the Run line of `AGENTS.md`.
Not in: `androidApp/build.gradle.kts` and `desktopApp/build.gradle.kts` (they keep reading `project.version`, which now holds the property or the dev version), `.forgejo/workflows/ci.yml`, `.forgejo/workflows/nightly.yml` (its release builds may show the dev version), the Kotlin code that reads `files/about/*` (`AboutSettings.kt`, `TrayTexts.kt`), `scripts/release/version.sh` (packaging still calls it).

## Files
- `build.gradle.kts`
- `sharedUI/build.gradle.kts`
- `scripts/release/changelog.sh`
- `scripts/package/flatpak.sh`
- `scripts/package/portable.sh`
- `.forgejo/workflows/release.yml`
- `docs/build-performance.md`
- `AGENTS.md`

## Steps
1. Root `build.gradle.kts`: replace the two lines and their comment with
   ```kotlin
   // why: the app version (Settings > About, Android versionName, desktop packages) is the release tag only in packaging builds, which pass
   // -PappVersion=$(sh scripts/release/version.sh) (scripts/package/*.sh, release.yml); every other build is 0.0.0-dev, so a new tag
   // changes no input of the tests, lint and detekt (#438)
   val appVersion = providers.gradleProperty("appVersion").getOrElse("0.0.0-dev")
   allprojects { version = appVersion }
   ```
   `0.0.0-dev` keeps every consumer working: `versionCodeOf` treats a version its regex does not match as stable `0.0.0` (code 999, times 10 plus the ABI offset), and the desktop `numericVersion` becomes `0.0.0`, the same values a checkout without tags got before.
2. `scripts/release/changelog.sh`: add a `--no-tags` option that prints the same layout without any tag section: `# Changelog`, an empty line, then `CHANGELOG.md` from its first `## ` heading (the existing last `sed`). Keep the default (no argument) output byte-for-byte as today. Update the header comment with the usage, e.g. `sh scripts/release/changelog.sh [--no-tags]` and why (dev builds must not depend on the tags). Keep it POSIX `sh` with `set -eu`.
3. `sharedUI/build.gradle.kts`: build the changelog provider from the property:
   ```kotlin
   // why: only a packaging build (-PappVersion) shows the tags' release notes; any other build shows CHANGELOG.md alone, so a new tag changes
   // no input of aboutFiles and of every task that reads sharedUI's resources (#438)
   val changelogCommand = listOfNotNull("sh", rootProject.file("scripts/release/changelog.sh").path, "--no-tags".takeUnless { providers.gradleProperty("appVersion").isPresent })
   val changelog = providers.exec { commandLine(changelogCommand) }.standardOutput.asText
   ```
   `aboutFiles` keeps its declared inputs (`version`, `changelog`, `LICENSE`) and outputs; its `version` is now `0.0.0-dev` unless the property is given. Leave the rest of the file (the about directory, `aboutLibraries`, the resource task wiring) as it is. Update the comment `Settings > About reads these ...` only if it becomes wrong.
4. Packaging entry points pass the real version:
   - `scripts/package/flatpak.sh`: compute `VERSION=$(sh scripts/release/version.sh)` once near the top and pass `-PappVersion="$VERSION"` to both `./gradlew :desktopApp:createDistributable` and `./gradlew :desktopApp:createReleaseDistributable`. Add a `why:` comment: only packaging builds carry the release version.
   - `scripts/package/portable.sh`: `VERSION` already exists; add `-PappVersion="$VERSION"` to the `./gradlew -q ...portableJars-...` call.
   - `.forgejo/workflows/release.yml`, step `android`: `./gradlew -q -PappVersion="$(sh scripts/release/version.sh)" :androidApp:releaseApks` (`CI_COMMIT_TAG` is set for the whole workflow, and `version.sh` reads it first). The `flatpak` and `windows-macos` jobs call the scripts above, so they need nothing else.
   - `scripts/package/msi.sh` calls no Gradle; leave it.
5. `docs/build-performance.md`, Settings table: the "No work at configuration time" row now says `providers.exec` only for `scripts/release/changelog.sh` (a few `git` calls, `--no-tags` and so only `CHANGELOG.md` outside packaging), and add a row, e.g. "Release version | `-PappVersion` only from the packaging scripts and `release.yml`; every other build is `0.0.0-dev` | A new tag changed the About files and every Android manifest, so it reran nearly every test and lint task; now it changes no cache key outside packaging".
6. `AGENTS.md`, the Run bullet: add one sentence: the packaging scripts and the release pipeline pass the release version (`-PappVersion`), every other build, `:desktopApp:run` included, shows `0.0.0-dev` in Settings > About.
7. Commit: `build: read the release version and the tag notes only in packaging builds` (body: why, #438), plus `docs: ...` for the docs if you split them.

## Acceptance
```sh
mkdir -p build
CI_COMMIT_TAG=v8.8.8 tyba-gradle :sharedUI:jvmProcessResources :androidApp:processDebugManifest
CI_COMMIT_TAG=v9.9.9 tyba-gradle :sharedUI:jvmProcessResources :androidApp:processDebugManifest --console=plain > build/ci-waste-version.txt
grep -q '^> Task :sharedUI:aboutFiles UP-TO-DATE$' build/ci-waste-version.txt
grep -q '^> Task :sharedUI:jvmProcessResources UP-TO-DATE$' build/ci-waste-version.txt
grep -q '^> Task :androidApp:processDebugManifest UP-TO-DATE$' build/ci-waste-version.txt
grep -qx '0.0.0-dev' sharedUI/src/commonMain/composeResources/files/about/version.txt
[ "$(sh scripts/release/changelog.sh --no-tags)" = "$(cat sharedUI/src/commonMain/composeResources/files/about/CHANGELOG.md)" ]
[ "$(sh scripts/release/changelog.sh --no-tags | head -n 1)" = '# Changelog' ]
tyba-gradle :sharedUI:aboutFiles -PappVersion=1.2.3
grep -qx '1.2.3' sharedUI/src/commonMain/composeResources/files/about/version.txt
tyba-gradle :androidApp:processReleaseManifest -PappVersion=1.2.3
grep -rqs 'android:versionName="1.2.3"' androidApp/build/intermediates --include=AndroidManifest.xml
tyba-gradle :sharedUI:aboutFiles
grep -qx '0.0.0-dev' sharedUI/src/commonMain/composeResources/files/about/version.txt
python3 -c 'import yaml; yaml.safe_load(open(".forgejo/workflows/release.yml"))'
grep -q 'appVersion' .forgejo/workflows/release.yml
grep -q -- '-PappVersion' scripts/package/flatpak.sh
grep -q -- '-PappVersion' scripts/package/portable.sh
sh -n scripts/release/changelog.sh scripts/package/flatpak.sh scripts/package/portable.sh
tyba-gradle spotlessCheck
```
The first two Gradle calls prove the point of the change: Gradle no longer reads the tags (`version.sh` reads `CI_COMMIT_TAG` first), so a different "release" leaves the About files, sharedUI's resources and the Android manifest up to date.

## Risks
- `--console=plain` prints `UP-TO-DATE` for each task that was up to date; if a task in between (for example a Compose resources task) is not up to date for an unrelated reason on the first run, run the first line twice before the second.
- `processReleaseManifest` may want the release signing config at configuration time; the config falls back to the debug keystore (`~/.android/debug.keystore`), which exists on this machine. If the task name differs in AGP 9.5, take it from `tyba-gradle :androidApp:tasks --all` and keep the grep.
- The nightly `release-builds` job now builds with `0.0.0-dev`; its smoke test does not read the version.
- Forgetting `-PappVersion` in a new packaging path ships `0.0.0-dev`: every packaging path is a script or `release.yml`, so keep it in those two places.

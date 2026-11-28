---
id: 001.10
title: "CI supply chain and release hardening: pinned tools and images, checksums, tag ancestry, no token or password left behind, idempotent uploads"
wave: 001
depends_on: []
---

## Goal
Fix Forgejo issue #380 (end the commit message with `Closes #380`). The issue's `scripts/portable.sh` item (delete a cached download whose hash fails) is done by plan 001.9 (#379), because both issues touch `portable.sh`. Say so in the PR body.

## Scope
Workflows and scripts only. No Kotlin. Not done, on purpose: `gradle/verification-metadata.xml` (the issue says "consider"). It would pin every dependency of every configuration, including Android's, and break each dependency bump. Say this in the PR body and leave it out.

Values obtained while planning (use them as they are):
- mstack: `https://gitlab.com/project-mstack/m-stack.git` HEAD is `f08c17cd3c792e652ff3b6de60429a9d58c1af07`, read over ssh from `~/Projects/mstack` (`git ls-remote gitlab HEAD`). Anonymous https says "Access denied", which is why it was read there. Before committing, re-check with `git -C ~/Projects/mstack ls-remote gitlab HEAD`, and use the newer sha if HEAD has moved.
- gitleaks 8.30.1 `gitleaks_8.30.1_linux_x64.tar.gz` sha256: `551f6fc83ea457d62a0d98237cbad105af8d557003051f41f3e7ca7b3f2470eb` (from the release's checksums file, and the same when downloaded).
- Android `commandlinetools-linux-15859902_latest.zip` sha256: `4e4c464f145a7512b57d088ac6c278c03c9eea610886b35a5e0804e74eedf583` (downloaded and hashed).
- Gradle 9.9.1 `gradle-9.9.1-bin.zip` sha256: `d8a18a7a841dd5df825d35a685fad6f2d7f12ac0c280e57b67c27b4a520ba228` (services.gradle.org `.sha256`).
- rustup-init 1.29.3 for `x86_64-unknown-linux-gnu` at `https://static.rust-lang.org/rustup/archive/1.29.3/x86_64-unknown-linux-gnu/rustup-init`, sha256 `b1c8cb14e30889e7e2999e6b69e62d9e9b9ffc0f4df8180564d306d9680e6c55` (downloaded and hashed).
- `docker.io/library/eclipse-temurin:25-jdk-noble` index digest: `sha256:4ddc1a8bdaf283421df5487411aff10b797ccf1e06a339041005114c8f489b5c`. Its `JAVA_VERSION` is `jdk-25.0.5.1+2` (`skopeo inspect`), which equals `jdkBuild = "25.0.5.1+2"` in `desktopApp/build.gradle.kts`. Pinning the digest therefore fixes the mismatch, and `jdkBuild` stays as it is.
- `registry.fedoraproject.org/fedora:latest` is currently `45`, digest `sha256:e211ec1185709f42dadf927dafd2bc672923511c7367c6747975f76878fb71e3`.

## Files
- `.forgejo/workflows/mstack.yml`
- `.forgejo/workflows/release.yml`
- `.forgejo/workflows/nightly.yml`
- `.forgejo/ci.Containerfile`
- `scripts/ci-android-sdk.sh`
- `scripts/apk.sh`
- `scripts/upload-release.sh`
- `gradle/wrapper/gradle-wrapper.properties`

## Steps
1. `mstack.yml` tools step:
   - gitleaks: download to a temp file, `echo "<sha>  <file>" | sha256sum -c -`, then extract. No pipe from curl into tar.
   - Rust: if `cargo` is missing, download the pinned `rustup-init` above, check its sha256, `chmod +x`, then run `./rustup-init -y --profile minimal`. No `curl | sh`.
   - Both `cargo install --locked --git https://gitlab.com/project-mstack/m-stack.git mstack ...` lines (the install and the `--force` upgrade in the check step) gain `--rev f08c17cd3c792e652ff3b6de60429a9d58c1af07`. Add a `# why:` comment: a pinned rev is the code that runs with the job's token; bump it on purpose.
2. Token: in every checkout step that adds the remote with `ci:${{ github.token }}@` (`mstack.yml` check and plans jobs, `release.yml` packages, flatpak and prune, `nightly.yml` both jobs), add `git remote set-url origin "${server}/${{ github.repository }}.git"` right after the fetch. The build scripts of a pull request then run with no token in `.git/config`. Add a `# why:` comment once per file.
3. `release.yml`:
   - `image: eclipse-temurin:25-jdk-noble@sha256:4ddc1a8bdaf283421df5487411aff10b797ccf1e06a339041005114c8f489b5c` (packages and prune), with a `# why:` comment that the digest's JDK must equal `jdkBuild` in `desktopApp/build.gradle.kts`, so move both together.
   - `image: registry.fedoraproject.org/fedora:45@sha256:e211ec1185709f42dadf927dafd2bc672923511c7367c6747975f76878fb71e3` (flatpak).
   - Tag ancestry: in the packages and flatpak jobs, right after checkout, add a step `git merge-base --is-ancestor '${{ github.sha }}' origin/master || { echo "release tags must point at a commit on master"; exit 1; }`, with a `# why:`: a `v*` tag pushed from any commit would build and sign.
   - Android step: `ks=$(mktemp)` followed by `trap 'rm -f "$ks"' EXIT`, so the keystore is removed even when `apk.sh` fails. Drop the trailing `rm -f "$ks"`.
4. `apk.sh`: `export TYBA_APK_PASS="${TYBA_APK_PASS:-android}"`, and call `apksigner sign --ks "$KS" --ks-pass env:TYBA_APK_PASS --key-pass env:TYBA_APK_PASS ...`, so the password is not on the command line. Update the header comment if it names `PASS`.
5. `upload-release.sh`:
   - Create the release with `curl -s -o /dev/null -w '%{http_code}'`. Treat 201 and 409 (already exists, for example when the other job made it first) as success, then read `id` again.
   - Before each upload, list the assets (`GET $api/releases/$id/assets`, with `jq -r --arg n "$name" '.[] | select(.name == $n) | .id'`). Delete a same-named one (`DELETE $api/releases/$id/assets/<asset id>`) so a re-run replaces it.
6. `ci.Containerfile`: download gitleaks to a file and check `551f6f...` with `sha256sum -c` before extracting (add `ARG GITLEAKS_SHA256=...`). Changing this file means rebuilding the CI image: bump `localhost/tyba-ci:1` to `localhost/tyba-ci:2` in `mstack.yml`, then run `sh scripts/ci-image.sh` on this machine (it is the runner's host; it runs `podman build` and takes a few minutes, so run it in the background and wait for it). Do this before pushing, otherwise the pull request's check job cannot find its image.
7. `ci-android-sdk.sh`: after the download, `echo "4e4c464f145a7512b57d088ac6c278c03c9eea610886b35a5e0804e74eedf583  /tmp/ct.zip" | sha256sum -c -`, with the sha in a variable next to `tools=` and a `# why:` comment.
8. `gradle-wrapper.properties`: add `distributionSha256Sum=d8a18a7a841dd5df825d35a685fad6f2d7f12ac0c280e57b67c27b4a520ba228`.
9. Commit with `Closes #380`.

## Acceptance
```sh
sh -n scripts/ci-android-sdk.sh && sh -n scripts/apk.sh && sh -n scripts/upload-release.sh
python3 -c "import yaml,sys; [yaml.safe_load(open(f)) for f in sys.argv[1:]]" .forgejo/workflows/mstack.yml .forgejo/workflows/release.yml .forgejo/workflows/nightly.yml
grep -q '^distributionSha256Sum=d8a18a7a841dd5df825d35a685fad6f2d7f12ac0c280e57b67c27b4a520ba228$' gradle/wrapper/gradle-wrapper.properties
test "$(grep -c -- '--rev ' .forgejo/workflows/mstack.yml)" -ge 2
! grep -n 'sh.rustup.rs' .forgejo/workflows/mstack.yml
test "$(grep -c 'remote set-url origin' .forgejo/workflows/mstack.yml .forgejo/workflows/release.yml .forgejo/workflows/nightly.yml | awk -F: '{s+=$2} END {print s}')" -ge 7
grep -q 'merge-base --is-ancestor' .forgejo/workflows/release.yml
! grep -n 'pass:\$PASS\|pass:"\$PASS"' scripts/apk.sh
grep -q 'sha256sum' .forgejo/ci.Containerfile && grep -q 'tyba-ci:2' .forgejo/workflows/mstack.yml
export ANDROID_HOME=$HOME/.local/opt/android-sdk; flock /tmp/tyba-gradle.lock ./gradlew -q help
```

## Risks
- The `mstack` cargo install needs to reach gitlab.com from the runner, as today. A rev that does not exist fails the job, so re-check the sha before pushing.
- `set-url` without the token: if a later step fetches (for example, `mstack check` fetching the base), it now fails. Read the check step and the mstack check behaviour. If it fetches, run that fetch before the reset.
- The CI image tag bump only works after `scripts/ci-image.sh` has built `localhost/tyba-ci:2` on the runner host. Old branches keep using `:1`, which stays.
- A new Gradle wrapper version needs a new `distributionSha256Sum`. Note this in the PR body.

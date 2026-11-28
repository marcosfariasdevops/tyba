---
id: 001.8
title: "Nightly: build the shrunk Android and desktop releases with a launch smoke test; honest PIT thresholds"
wave: 001
depends_on: []
---

## Goal
Fix Forgejo issue #381 (end the last commit message with `Closes #381`).
1. R8 (`androidApp`, `isMinifyEnabled = true` in `androidApp/build.gradle.kts`) and ProGuard (`desktopApp/proguard-rules.pro`, `proguardReleaseJars`) run only in `.forgejo/workflows/release.yml` on a `v*` tag, so a shrink break reaches users first.
2. `.forgejo/workflows/nightly.yml` (about lines 60-80): the PIT groups `library` and `rest` have `threshold: 0` and `sync.*` is in no group; `docs/testing.md` does not say these have no real threshold.

## Scope
Only `.forgejo/workflows/nightly.yml` and `docs/testing.md` (grill.md). The PR gate (`.forgejo/workflows/mstack.yml`) does not change: shrunk builds run only at night. No app code changes: the smoke test starts the real shrunk desktop jars as they are. Not in scope: measuring the PIT scores (that is what the first night does).

## Files
- `.forgejo/workflows/nightly.yml`
- `docs/testing.md`

## Steps
1. Add a job `release-builds` to `nightly.yml`, independent of `fuzz` and `pitest` (no `needs`), with the same `runs-on`, `container.image`, `env` (ANDROID_HOME, GRADLE_OPTS) and the same `checkout` and `android-sdk` steps the other jobs use, `timeout-minutes: 60`. Steps:
   - `android`: `./gradlew :androidApp:assembleRelease` (unsigned APKs; R8 and resource shrinking run, no keystore needed).
   - `desktop`: `./gradlew :desktopApp:proguardReleaseJars`.
   - `smoke`: install a virtual display in the job (`apt-get update -qq && apt-get install -y -qq --no-install-recommends xvfb xauth >/dev/null`; the image is Ubuntu-based `eclipse-temurin:25-jdk-noble` and runs as root), then start the shrunk jars on a throwaway home and data dir for 45 s: `HOME=$(mktemp -d) timeout 45 xvfb-run -a java -Xmx768m -cp "desktopApp/build/compose/tmp/main-release/proguard/*" io.gitlab.marcosfariasdev.tyba.desktop.MainKt > smoke.log 2>&1; code=$?`. Pass when `code` is 124 (still running when the time ran out) or the app ended without a JVM crash, and `smoke.log` has none of `ClassNotFoundException`, `NoClassDefFoundError`, `NoSuchMethodError`, `NoSuchFieldError`, `VerifyError`, `ExceptionInInitializerError`, `AbstractMethodError`; print the log's last 100 lines on failure. Read the ProGuard output directory and the main class from `desktopApp/build.gradle.kts` (about lines 137-190, `mainClass` and the `proguardReleaseJars` output) and use what it says if it differs from the above. Add a `why:` comment above the job (the tag build was the only place R8/ProGuard ran; a shrink break should fail a night, not a release).
2. PIT: keep `library` and `rest` at `threshold: 0` but say in the matrix comment that 0 means informational (no score measured yet), and that `sync.*` is left out because its mutation run does not finish (docs/testing.md). Do not invent thresholds.
3. `docs/testing.md`, "Nightly" section: add a bullet for the shrunk release builds (what runs, that the smoke test starts the ProGuard'd desktop jars under Xvfb for 45 s and fails on a missing class or member, that Android builds the unsigned R8 APKs, and that the PR gate does not run them). In the mutation testing bullet, list `library.*` and `rest` as informational until their first score, and `sync.*` as not run, with the reason already given there.
4. Validate locally without Gradle: the YAML parses and the new job is there. Commit.

## Acceptance
```sh
python3 -c "import yaml,sys; d=yaml.safe_load(open('.forgejo/workflows/nightly.yml')); j=d['jobs']['release-builds']; s=' '.join(x.get('run','') for x in j['steps']); assert ':androidApp:assembleRelease' in s and ':desktopApp:proguardReleaseJars' in s and 'xvfb-run' in s, s"
grep -q 'informational' .forgejo/workflows/nightly.yml
grep -q 'proguardReleaseJars' docs/testing.md
grep -q 'assembleRelease' docs/testing.md
! grep -q 'proguardReleaseJars' .forgejo/workflows/mstack.yml
```

## Risks
- `python3 -c "import yaml"` needs PyYAML on the machine running the acceptance; if it is missing, install it for the check only (`pip install --user pyyaml`), do not add it to the repo.
- libmpv is not in the CI image. If the shrunk app exits on its own because a native library is missing, that is not a shrink break: the step fails only on the class-loading errors listed above or on a JVM crash (`hs_err_pid*.log` written), and otherwise prints the exit code. Write it that way if a local try (`HOME=$(mktemp -d) timeout 45 java -cp ... MainKt` after one `flock /tmp/tyba-gradle.lock ./gradlew :desktopApp:proguardReleaseJars`) shows an early exit without mpv. The first real run is by hand from the Actions page (`workflow_dispatch`) after the merge; report its result in the PR.
- The job shares the runner host with PR checks; the Gradle settings in `env` (two workers, in-process Kotlin) keep it as light as the other nightly jobs.

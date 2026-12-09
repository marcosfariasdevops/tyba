# 0134: CI reuses its configuration cache and skips the self-checks a pull request cannot affect

Status: accepted, 2026-11-30. Issue #482. Amends [0123](0123-ci-builds-only-affected-modules.md) (`affected-test.sh` runs in every job). The cache volume and one-worker points are superseded by [0146](0146-github-is-the-only-forge.md): GitHub's runners keep no volume, and the job runs with `gradle.properties`' settings.

## Context
After ADRs 0110, 0122 and 0123 a pull request whose tasks all came from the build cache still took about 42 s (runs 860 to 894): about 9 s of checks before Gradle, and 2 to 7 s of configuration in each Gradle call, because the configuration cache lived in the checkout's `.gradle` and every job checked out anew. The doc check and the self-tests of `affected.sh` and `nightly.sh` ran in every job, though most pull requests change no file they read. A formatting finding showed only after detekt's compiles, since spotless and detekt shared one call. The measurements are in [build performance](../build-performance.md#configuration-cache-and-the-seconds-long-checks).

## Decision
- The project cache dir, which holds the configuration cache, lives on the runner's cache volume (`-Dorg.gradle.projectcachedir=/ci-cache/gradle-project`). Every job checks out to the same path, so a later job's calls with the same tasks and build files reuse the configuration; the job's first call configures anyway, since `build-logic`'s outputs are missing in a new checkout.
- Configuring reads no git state: Spotless writes LF line endings instead of reading them from git (the repository has no `.gitattributes`, so the result is the same), so a new commit keeps the configuration cache entry.
- `scripts/check/docs.sh <base>` passes at once when, since the merge base, no Markdown file changed, no file was deleted or renamed, no top-level directory appeared and neither it nor `adr-index.sh` changed. `affected-test.sh` and `nightly-test.sh` run only when their scripts, `affected.sh`, `nightly.sh` or a `*.gradle.kts` file changed.
- The spotless tasks run in their own Gradle call before detekt's.
- The job stays at one worker. Two test forks need two workers (a fork holds a worker lease), and run 902 with two workers and two forks was OOM-killed under the 6 GB cap. The job's last step prints the container's peak anonymous memory and its OOM kills, so the next change to these settings has its number.

## Consequences
- A cached pull request run spends its time in the Gradle work itself; the configuration is reused whenever the requested tasks and the build files match an earlier job's.
- A stale or broken entry would hit every later job: delete `/ci-cache/gradle-project` on the cache volume to start over. Only one job runs at a time (one runner slot), so jobs do not share the directory concurrently.
- A doc check skipped by mistake would let a dead path into `dev`; the skip covers every way a path a doc names can disappear (a deletion or a rename), and the next pull request that touches a doc runs it in full.
- A Windows checkout with `core.autocrlf` would now see spotless findings for CRLF files; the project builds on Linux.

## Alternatives
- Copying `.gradle/configuration-cache` in and out of the cache volume in the job: the same effect with more script.
- Keeping build-logic's own project cache on the volume as well: the first call still found `build-logic`'s outputs missing and configured (runs 901, 905).
- Leaving spotless inside the static call: it saved the extra call, but a formatting finding waited for detekt's compiles.
- Two workers with two forks only for `sharedLogic`: the OOM in run 902 came from a fork running beside Android lint, which a second worker allows whatever the fork count.

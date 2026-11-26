---
id: 003.2
title: ActionRunner stays busy when its job is cancelled before it starts
wave: 003
depends_on: []
---

## Goal
Refs #226. Wave 003's `sh scripts/check.sh` fails on `ActionRunnerTest.cancellationIsNotAFailure`: `ActionRunner.run` counts down `running` in a `finally` inside the launched block, so a job cancelled before it is dispatched never enters the block and `busy` stays true for good (a screen left before its action starts keeps a spinner).

## Scope
Only `ActionRunner.run`: count down in `Job.invokeOnCompletion`, which runs for a job cancelled before it starts too.

## Files
- `ui/src/commonMain/kotlin/ActionRunner.kt`

## Steps
1. Remove the `finally { running-- }` and add `.also { it.invokeOnCompletion { running-- } }` to the launched job, with a `// why:` line.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :ui:jvmTest --rerun --tests '*ActionRunnerTest*'
```

## Risks
- `invokeOnCompletion` runs on the thread that completes the job; `running` is snapshot state, which is safe to write from any thread.

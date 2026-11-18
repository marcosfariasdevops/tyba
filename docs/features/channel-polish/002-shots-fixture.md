---
id: 002.3
title: Shots seed - install the signed fake extension, a subscription to it, members-only feed items
wave: 002
depends_on: [001.1, 001.2]
---

## Goal
Let `scripts/shots.sh` (and the wave 003 implementers) see the new channel features offline: the screenshot seed installs `harness/fixtures/fake-channel` as a real, signed, runnable extension, subscribes to its `fc-full` channel, and marks some seeded feed items members-only. No new shots here (004.1 adds them once the screens exist).

## Scope
In: `UiShots.kt` seed and env, the shots task's system properties, the desktop test dependency on bouncycastle.
Not in: any `ui/` or `core/` source, new shot entries.

## Files
- `desktop/build.gradle.kts`
- `desktop/src/jvmTest/kotlin/shots/UiShots.kt`

## Steps
Context (merged before this wave): the fixture `harness/fixtures/fake-channel/{manifest.json,dist/index.js}` and API 1.2.0 (001.1); `FeedItem.membersOnly` (001.2). Read `AGENTS.md`, `desktop/build.gradle.kts` (the `shots` task), `desktop/src/jvmTest/kotlin/shots/UiShots.kt` (`seed`, `env`, `shot`), `scripts/shots.sh`, `core/.../extension/Repos.kt` (`openRuntime`: verifies the signature against the repo key), `core/.../extension/Signing.kt` (`signedMessage`, `decodeKey`), `harness/src/main/kotlin/Harness.kt` (`keygen`, `sign`: copy the few Ed25519 lines, do not depend on `:harness`). Run gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`; after the last run `./gradlew --stop; pkill -f '[K]otlinCompileDaemon'`. Commit per step.

1. `desktop/build.gradle.kts`: `jvmTest.dependencies` gets `implementation(libs.bouncycastle)` (with a `// why:` comment: the shots seed signs the fake extension). The `shots` task gets `systemProperty("fixtures.dir", rootProject.file("harness/fixtures").absolutePath)`.
2. `UiShots.kt` `seed(...)`:
   - Read `manifest.json` and `dist/index.js` from `File(System.getProperty("fixtures.dir"), "fake-channel")` as bytes (sign exactly the bytes you store).
   - Generate an Ed25519 key pair, insert a `Repo("https://fixtures.example.org/index.json", <base64 public key>, ...)`, and `upsertInstalled(InstalledExtension("fake-channel", thatRepo, "Fake Channel", "1.0.0", manifestText, codeText, <base64 signature over signedMessage(manifest, bundle)>, ...))`.
   - Subscribe without the network: `db.subscriptions().insertIgnore(listOf(Subscription("fake-channel", "fc-full", "Fake Channel", "https://fake-channel.example.com/c/fc-full", null, now - 5 * 24 * h, now - h)))`, and add it to the `"Retro"` group.
   - Sanity check that fails the seed loudly if the fixture cannot run: `lib.openRuntime("fake-channel")!!.use { check(it.creator("fc-full").tabs.size == 5) }`.
   - Members-only feed items: in the existing `items` builder set `membersOnly = true` for `i % 7 == 3` (not for podcasts).
3. Keep every existing shot name and step working (the new subscription appears in the Subscriptions grid; that is expected).

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :desktop:compileTestKotlinJvm
sh scripts/shots.sh 'subscriptions'
test -f build/shots/desktop/subscriptions.png
grep -q 'fixtures.dir' desktop/build.gradle.kts
grep -q 'fake-channel' desktop/src/jvmTest/kotlin/shots/UiShots.kt
grep -q 'membersOnly = ' desktop/src/jvmTest/kotlin/shots/UiShots.kt
```

## Risks
- The seed runs once per fork into a file DB that is copied per shot; the runtime check opens QuickJS once, which is fine.
- `fixtures.dir` is only set on the `shots` task; `jvmTest` excludes `*.shots.*`, so `check` never needs it. If it is missing, fail with a clear message.
- The shots harness disables the feed's start-up refresh; channel pages call the fake extension directly, so they work offline.

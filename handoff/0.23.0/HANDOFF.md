# Handoff: Tyba 0.23.0 (written 2026-12-30 about 15:20 UTC)

Stopped on Marco's ask (to move the work to another channel). This branch only holds this handoff; never merge it.

## Commits
- Release commit checked: `dev` 44214923f25f6c924f896872da7940a8e0b48a3c (database 62; v0.22.2 has 60).
- `master` DID receive it: PR #2465 (dev -> master) merged 15:15 UTC, `master` = 3ba4b433200864050d19fed8b9dbb7b58011fc0c, same tree as that `dev`. Not tagged. tag-release.yml was NOT dispatched.
- Because `master` already holds unreleased work, a patch release from `master` or a tag now would ship all of this.

## Still to go into 0.23.0 (Marco, 15:15 UTC: "also put the subtitle download in this new version")
- #2459 (head daa0454b, ready, into dev) and #2461 (head 55cf7950, draft, into dev). Done by the other channel.
- After they reach `dev`: new `dev` -> `master` PR, and every check below applies to the new head. If they change the database, rerun the upgrade test.

## Checks on 44214923f
- CI on dev: passed https://github.com/marcosfariasdevops/tyba/actions/runs/52770785003
- CI on the release PR: passed https://github.com/marcosfariasdevops/tyba/actions/runs/52772568894
- CI on master 3ba4b433: was running https://github.com/marcosfariasdevops/tyba/actions/runs/52778646818
- Desktop packages: Linux x64/arm64, macOS x64, Windows passed. macOS arm64 cancelled (not a build failure seen; check the job has no steps, then rerun) https://github.com/marcosfariasdevops/tyba/actions/runs/52770785022
- iOS scheduled run: simulator job cancelled with no steps (no runner); device job was running https://github.com/marcosfariasdevops/tyba/actions/runs/52771701290
- iOS run I dispatched for the simulator (both jobs queued; cancel it once the simulator job passes) https://github.com/marcosfariasdevops/tyba/actions/runs/52778314966
- Still owed: iOS simulator start (#2330 is an open simulator failure; hold the release for a real failure) and the macOS arm64 package.
- Upgrade and sync from v0.22.2 to 44214923f: passed ("UPGRADE OK": follows, groups, playlists, history, a pending deletion). Older peers are refused by the version check (read and covered by tests; not run against the old app).
- Kotlin standards audit: done, nothing new (#2464). Found on the way: a fail-closed network test never runs (#2466), not blocking.
- The `review` status on a dev -> master PR is red by design (as on #2280, #2239).

## Exact steps left
1. Subtitle PRs into `dev`; tell other threads to keep `dev` still after that.
2. PR dev -> master, wait for the required `check`, merge with a merge commit.
3. On the new head: rerun desktop.yml and ios.yml on `dev`, rerun the upgrade test if the database changed.
4. `gh api -X POST repos/marcosfariasdevops/tyba/actions/workflows/tag-release.yml/dispatches -f ref=master` (it waits for master's CI, about 25 min). Version will be v0.23.0.
5. Give Marco the run's link. Only Marco approves the `release` environment. Never approve it.
6. After the approval: check release.yml, ios.yml and the files; keep `master` unchanged until the tag exists. Then `dev` is free (milestone 56 folder move), and after publishing, the website update (PR #2359).

## Waits for Marco
Only the approval in the `release` environment, once the above is done. Tell them: every paired device must update (0.22.x stops syncing, no way back); what was never tried on a real device (see notes-draft-pt.md). Do not describe the extension sandbox security flaw (#2440) in public notes.

## Compile and test from a cloud thread
1. `apt-get update && apt-get install -y openjdk-25-jdk-headless`
2. `export JAVA_HOME=/usr/lib/jvm/java-25-openjdk-amd64 ANDROID_HOME=/root/android-sdk; mkdir -p $ANDROID_HOME`
3. `mkdir -p ~/.gradle/init.d && cp handoff/0.23.0/mirror.gradle.kts.txt ~/.gradle/init.d/mirror.gradle.kts` (Maven Central rate-limits cloud addresses; this uses Google's mirror with verification on).
4. compose-gradle-plugin still fails verification from the mirror. Make a local repo: for `org/jetbrains/compose/compose-gradle-plugin/1.12.2/`, download `.pom`, `.module` and their `.asc` from https://plugins.gradle.org/m2/, and `.jar`, `.jar.asc` from https://maven-central.storage-download.googleapis.com/maven2/. Then add, first inside `pluginManagement.repositories {` of the init script:
   `exclusiveContent { forRepository { maven { setUrl(file("<local repo>")) } }; filter { includeModule("org.jetbrains.compose", "compose-gradle-plugin") } }`
5. Never edit verification-metadata.xml or turn verification off.
6. One filtered test: `sh scripts/dev/tyba-gradle :sharedLogic:jvmTest --tests '*SomeTest'`.

## Upgrade test
Files in upgrade-test/ (drop the `.txt`, put in `sharedLogic/src/jvmSharedTest/kotlin/sync/` of throwaway worktrees, set `UPGRADE_DIR`). On a v0.22.2 worktree add Common + Generate and run `--tests '*UpgradeGenerateTest'`; then on the release head add Common + Verify and run `--tests '*UpgradeVerifyTest' -i` against the same directory. Pass prints `UPGRADE OK`.

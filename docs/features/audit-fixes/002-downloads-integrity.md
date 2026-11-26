---
id: 002.8
title: Downloads - a short body is not DONE, a pause during claim is never lost (findings 16, 17)
wave: 002
depends_on: []
---

## Goal
Issue #198, findings 16 and 17 in the download manager:
- 16: `fetchTo` returns the part file's length when the body ends, even when the server announced more bytes (a connection cut on a close-delimited or ranged response), so a truncated file is marked DONE.
- 17: a pause that lands between `claim()` and the job's registration is missed: `claim()` registers the key with a null job, so `pause()` has nothing to cancel, and `claim()` writes the whole stale row back as RUNNING with `dao.upsert`, which can also overwrite a pause made while it was choosing the row. The download then runs to DONE.

## Scope
In:
- 16 (`download/Fetch.kt`): after the body is read, when the expected full size is known (the response's `Content-Length` on a 200, the sidecar's total on a 206) and the part file is shorter, throw `java.io.IOException("Download cut short: <have> of <expected> bytes")`. The part file and its `.total` sidecar stay, so the retry (`process()` catches it, `nextStatus(... FAIL ...)` re-queues) resumes with a Range request.
- 17 (`download/Manager.kt`, `library/DownloadDao.kt`): `claim()` marks the row RUNNING with a conditional update that only moves a QUEUED row (`markRunning`, returns the changed row count) and skips the candidate when it changed nothing; `process()` returns at once when the row is no longer RUNNING when it starts.
Not in: `Artifact.kt`, `Rules.kt`, `Store.kt`, the Android worker, UI.

## Files
- `core/src/commonMain/kotlin/download/Fetch.kt`
- `core/src/commonMain/kotlin/download/Manager.kt`
- `core/src/commonMain/kotlin/library/DownloadDao.kt`
- `core/src/commonTest/kotlin/download/FetchTest.kt`
- `core/src/commonTest/kotlin/download/ManagerTest.kt`
- `core/src/commonTest/kotlin/download/FakeHost.kt`

## Steps
Ground rules (every step):
- Work only in your feature worktree. Read `AGENTS.md` first. Never add source or scraping code (ADR 0003).
- Gradle is shared with parallel agents: always run it as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} flock /tmp/tyba-gradle.lock ./gradlew ...` (worktrees have no `local.properties`). Never run `./gradlew --stop` or kill Kotlin daemons: other agents use them.
- Tests first: write the test, run it and see it fail for the reason the finding names, then fix. Tests use real in-memory libraries (`testLibrary()`, the `:testing` module) and hand-written fakes like the neighbouring tests; no mocking libraries (`mstack check` runs `no-mocks`).
- Comments: only `// why: ...` comments, KDoc on public items; no other comments. `:core` uses explicit API mode (`public`/`internal` on every declaration).
- Settings only through `pref`/`prefValue`/`set` on a `Pref`; never a function that only forwards to a public `Pref`.
- Commit per step with Conventional Commits (`fix(<area>): ...`), and end every commit message with a line `Refs #198` (your branch name may not carry the issue number, so the hook will not add it). Run `mstack check` before each commit.

Context: package `io.gitlab.marcosfariasdev.tyba.core.download` (`DownloadDao` is in `...core.library`). Read `Fetch.kt`, `Manager.kt` (`pause`, `start`, `claim`, `runNext`, `process`), `DownloadDao.kt` (the targeted updates `setProgress`, `pause`), `FetchTest.kt` (MockEngine with `respond(bytes, status, headers)`), `ManagerTest.kt` (`Env`: in-memory Room, `FakeHost`, `runNext()` drives one download inline, `requests` records fetched URLs) and `FakeHost.kt`.

1. Finding 16, test first, in `FetchTest.kt`: a part file holding the first 10 bytes with sidecar `100000`; the server answers 206 with `Content-Range: bytes 10-99999/100000` but only 50 body bytes (`Content-Length: 50`). `fetchTo` throws `IOException`; the part file now holds 60 bytes and the sidecar still says 100000. A second test for a 200: if the mock engine lets a body shorter than its `Content-Length` through, assert `IOException` and that the part file keeps what arrived; if Ktor itself already fails such a response, keep only the 206 test (it is the case that reaches DONE today). Run: today `fetchTo` returns 60.
   Fix: after the copy loop inside `execute`, `val expected = total` (already `known` for 206 and `contentLength()` for 200); `if (expected != null && part.length() < expected) throw java.io.IOException(...)`. Update the KDoc ("Throws IOException on an HTTP error or a body shorter than announced; the part file stays for the retry"). Commit.
2. Finding 17, test first. In `FakeHost.kt` add `var onUnmetered: () -> Unit = {}` called at the start of `unmetered()` (it is called inside `claim()` for ARCHIVE rows while Wi-Fi-only archiving is on, after the candidate list was read and before the row is marked RUNNING). In `ManagerTest.kt` add a test: `Env()`, body for the stream URL, `t.m.archive(item("1"), null, false)` (check it queues an ARCHIVE row with the archive prefs at their defaults; set `ArchivePref`/`ArchiveWifiOnlyPref` with `t.lib.set` if needed so the row is runnable and Wi-Fi-only is on), `t.host.onUnmetered = { runBlocking { t.dao.pause("ext", "1") } }`; then `t.m.runNext()` returns false, `t.row("1").status == DownloadStatus.PAUSED` and `t.requests` is empty. Today the row ends DONE. (`runBlocking` inside the callback is fine: Room runs its queries on its own executor.)
   Fix: in `DownloadDao` add `@Query("UPDATE downloads SET status = 'RUNNING' WHERE source = :source AND itemId = :itemId AND status = 'QUEUED'") public suspend fun markRunning(source: String, itemId: String): Int` (KDoc). In `claim()` walk the runnable candidates in order; for the first that passes the filter, `if (dao.markRunning(it.source, it.itemId) == 1)` register `running[key] = null` and return `e.copy(status = DownloadStatus.RUNNING)`, else try the next candidate; no `dao.upsert` of the whole row. At the top of `process()`, `if (dao.get(e.source, e.itemId)?.status != DownloadStatus.RUNNING) return` with a `// why:` (a pause between claim and the job's registration found no job to cancel). Commit.
3. Run the acceptance commands.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} flock /tmp/tyba-gradle.lock ./gradlew -q :core:jvmTest --tests '*FetchTest*' --tests '*ManagerTest*' --tests '*SeriesManagerTest*' --tests '*ArtifactTest*' --tests '*ChapterTest*' --tests '*StoreTest*'
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} flock /tmp/tyba-gradle.lock ./gradlew -q :core:compileAndroidMain
```

## Risks
- A server that sends `Content-Length` for a compressed body and fewer bytes after decoding would now fail; media servers send identity bodies, and `fetchTo` already relies on byte counts for resume.
- A response with no length at all (close-delimited 200 without `Content-Length`) still cannot be checked; nothing announces its size.
- `claim()` keeps running under the manager's `lock`; `markRunning` is one UPDATE, so the lock is held no longer than today.

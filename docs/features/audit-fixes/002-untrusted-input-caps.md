---
id: 002.4
title: Untrusted files and feeds - NewPipe bad entries and zip cap, OPML YouTube host, podcast extras cap (findings 12, 13, 18)
wave: 002
depends_on: []
---

## Goal
Issue #198, findings 12, 13 and 18, all about input the user or a feed hands the app:
- 12: podcast chapters JSON and transcripts are fetched with `http.get(url).bodyAsText()` and no size cap.
- 13: in a NewPipe JSON export one entry whose `service_id` is not a number (`.jsonPrimitive.int` throws) aborts the whole import; in a NewPipe zip the `newpipe.db` entry is copied to a temp file with no size cap.
- 18: `youtubeChannelFromFeedUrl` accepts any host that ends with `youtube.com` (`evilyoutube.com`).

## Scope
In:
- 12: `Podcast.kt` `fetchText` reads through `HttpClient.getCapped(url, max)` (`network/Network.kt`, internal, returns null over the cap) with a 2 MB cap for chapters JSON and transcripts; over the cap counts as not fetched (no chapters / next transcript), as a failed fetch does today.
- 13: `parseNewPipeJson`: an entry whose `service_id` is missing, not a primitive or not an int is skipped and counted in `skipped` like other skipped entries. `parseNewPipeZip`: the `newpipe.db` entry is copied with a 256 MB cap; over it the parse throws `BackupRejected("newpipe.db is larger than 256 MB")` and the temp file is deleted.
- 18: the feed host must be `youtube.com` or a subdomain of it (`www.youtube.com`, `m.youtube.com`), compared lowercase without the port.
Not in: Takeout and FreeTube parsing, the OPML parser itself, `network/Network.kt` (use `getCapped` as is), the Mihon decoder.

## Files
- `core/src/commonMain/kotlin/library/Podcast.kt`
- `core/src/commonMain/kotlin/library/Imports.kt`
- `core/src/commonMain/kotlin/library/Opml.kt`
- `core/src/commonTest/kotlin/library/PodcastTest.kt`
- `core/src/commonTest/kotlin/library/ImportsTest.kt`
- `core/src/commonTest/kotlin/library/OpmlTest.kt`

## Steps
Ground rules (every step):
- Work only in your feature worktree. Read `AGENTS.md` first. Never add source or scraping code (ADR 0003).
- Gradle is shared with parallel agents: always run it as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} flock /tmp/tyba-gradle.lock ./gradlew ...` (worktrees have no `local.properties`). Never run `./gradlew --stop` or kill Kotlin daemons: other agents use them.
- Tests first: write the test, run it and see it fail for the reason the finding names, then fix. Tests use real in-memory libraries (`testLibrary()`, the `:testing` module) and hand-written fakes like the neighbouring tests; no mocking libraries (`mstack check` runs `no-mocks`).
- Comments: only `// why: ...` comments, KDoc on public items; no other comments. `:core` uses explicit API mode (`public`/`internal` on every declaration).
- Settings only through `pref`/`prefValue`/`set` on a `Pref`; never a function that only forwards to a public `Pref`.
- Commit per step with Conventional Commits (`fix(<area>): ...`), and end every commit message with a line `Refs #198` (your branch name may not carry the issue number, so the hook will not add it). Run `mstack check` before each commit.

Context: package `io.gitlab.marcosfariasdev.tyba.core.library`. Read `Podcast.kt` (`fetchText`, `podcastExtras`), `network/Network.kt` (`getCapped`), `Imports.kt` (`parseNewPipeJson`, `parseNewPipeZip`, `openFile` which turns any exception into `ImportOutcome.Rejected`), `Backup.kt` (`BackupRejected`), `Opml.kt` (`youtubeChannelFromFeedUrl`), and the tests `PodcastTest.kt`, `ImportsTest.kt` (how it builds a NewPipe zip with `ZipOutputStream`), `OpmlTest.kt`, `FeedTest.kt` (`testLibrary(HttpClient(MockEngine { ... }))`).

1. Finding 18, test first. In `OpmlTest.kt`: `youtubeChannelFromFeedUrl("https://evilyoutube.com/feeds/videos.xml?channel_id=UC1")` is null; `https://youtube.com/...`, `https://www.youtube.com/...`, `https://m.youtube.com/...` and `https://www.YouTube.com:443/...` give `UC1`. Fix: `val host = m.groupValues[1].lowercase().substringBefore(':')`; accept only `host == "youtube.com" || host.endsWith(".youtube.com")`. Commit.
2. Finding 13, tests first. In `ImportsTest.kt`:
   - JSON: a NewPipe export with three subscriptions, one with `"service_id": "x"`, one with `"service_id": {}` and one valid YouTube entry: `parseNewPipeJson` returns the valid one and `skipped == 2`. Today it throws.
   - Zip: give `parseNewPipeZip` an internal overload `parseNewPipeZip(bytes: ByteArray, maxDbBytes: Long): ParsedImport` (the public one calls it with `NEWPIPE_DB_MAX_BYTES = 256L * 1024 * 1024`, a private const). A zip whose `newpipe.db` entry holds 2 KiB of zeros, parsed with `maxDbBytes = 1024`, throws `BackupRejected`. The existing zip test stays green.
   Fix JSON: `(o?.get("service_id") as? JsonPrimitive)?.intOrNull == 0` (import `kotlinx.serialization.json.intOrNull`; drop the now unused `int` import if nothing else uses it). Fix zip: copy `z` to the temp file with a read loop that counts bytes and throws `BackupRejected(...)` past `maxDbBytes`; the outer `finally { file.delete() }` already removes the file. Add a `// why:` (a zip is untrusted; the entry would fill the disk). Commit.
3. Finding 12, test first. In `PodcastTest.kt` add a test with `testLibrary(HttpClient(MockEngine { ... }))`: insert a subscription for `RSS_SOURCE` and a feed item of it (`FeedItem` has a FK to `subscriptions`) whose `chaptersUrl` points to a URL the engine answers with a valid chapters JSON padded past 2 MiB (e.g. one chapter plus a long `"x"` string field), and `transcripts` (via `encodeTranscripts`) pointing to a VTT body past 2 MiB; `podcastExtras(...)` returns no chapters and `transcriptVtt == null`. A second item whose bodies are small gets its chapter and transcript. The first part fails today. Use `FeedItem`'s real fields (read `Entities.kt`) and `parseChaptersJson`'s expected JSON shape (read `Podcast.kt`).
   Fix: `private const val EXTRAS_MAX_BYTES = 2L * 1024 * 1024`; `fetchText` becomes `runCatching { http.getCapped(url, EXTRAS_MAX_BYTES)?.decodeToString() }.getOrNull()` (`getCapped` already throws on a non-success status, which `runCatching` turns into null as before). Update the KDoc of `podcastExtras` (bodies over 2 MB are skipped). Commit.
4. Run the acceptance commands.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} flock /tmp/tyba-gradle.lock ./gradlew -q :core:jvmTest --tests '*PodcastTest*' --tests '*ImportsTest*' --tests '*OpmlTest*' --tests '*OpenFileTest*' --tests '*RssTest*' --tests '*ResolveTest*'
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} flock /tmp/tyba-gradle.lock ./gradlew -q :core:compileAndroidMain
```

## Risks
- `fetchText`'s `runCatching` also swallows `CancellationException` (as it does today); leave it, `podcastMedia` wraps the call in `withTimeoutOrNull`.
- `getCapped` checks `Content-Length` first, then reads at most cap+1 bytes, so a server lying about its length still stops at the cap.
- A NewPipe zip entry over 256 MB is refused as a whole; real NewPipe databases are a few MB.

---
id: 002.3
title: Imports - YouTube Takeout CSV, FreeTube, NewPipe
wave: 002
depends_on: [001.1]
---

## Goal
Import subscriptions from YouTube Takeout `subscriptions.csv`, a FreeTube subscriptions export (profiles -> groups) and a NewPipe export (channel groups -> groups), stored with source `youtube` (grill §4, §5).

## Scope
In: `Imports.kt` with pure parsers plus `Library` entry points, tests with small hand-written fixtures.
Not in: OPML (002.1), file picking / format detection by file name (UI, 003.4), DAO edits (use 001.1 DAOs and `mergeImport` as they are), non-YouTube NewPipe services (counted as skipped).

## Files
- `core/src/commonMain/kotlin/library/Imports.kt`
- `core/src/commonTest/kotlin/library/ImportsTest.kt`

## Steps
Context: package `io.gitlab.marcosfariasdev.tyba.core.library`. From 001.1: `Subscription(source, creatorId, name, url, avatar, ...)`, `SubKey`, `YOUTUBE_SOURCE = "youtube"`, `Library.mergeImport(subs, groups: List<Pair<String, List<SubKey>>>, skipped: Int): ImportResult` (adds new subs, keeps existing, creates/fills groups by name), `testLibrary()`. JSON via kotlinx.serialization (`Json { ignoreUnknownKeys = true }`, already on the classpath). Run gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`.

Formats (checked against the apps' sources on 2026-11-17):
- **Takeout** `subscriptions.csv`: a header row (`Channel Id,Channel Url,Channel Title` in English; localized in other languages, so skip the first non-empty line by position, not by text), then one row per channel: `UC…,http://www.youtube.com/channel/UC…,Title`. Titles may be quoted with `""` escapes and contain commas. Files may start with a UTF-8 BOM and use CRLF.
- **FreeTube** `freetube-subscriptions-<date>.db`: newline-delimited JSON, one profile per line: `{"name":"All Channels","bgColor":"#000000","textColor":"#FFFFFF","subscriptions":[{"id":"UC…","name":"…","thumbnail":"https://…"}],"_id":"allChannels"}`. `_id == "allChannels"` is the main profile (all channels, not a group); every other profile is a group named by `name`. The old pre-profile format (lines with `channelId`, `channelName`, `channelThumbnail`) maps to plain subscriptions without groups.
- **NewPipe** subscriptions export `newpipe_subscriptions_<date>.json`: `{"app_version":"…","app_version_int":…,"subscriptions":[{"service_id":0,"url":"https://www.youtube.com/channel/UC…","name":"…"}]}` (no groups). NewPipe database export `NewPipeData-<date>.zip` contains `newpipe.db` (SQLite) with tables `subscriptions(uid, service_id, url, name, avatar_url, …)`, `feed_group(uid, name, icon_id, sort_order)` and `feed_group_subscription_join(group_id, subscription_id)`; channel groups come only from this file. `service_id` 0 is YouTube; other services are skipped.

1. `Imports.kt`:
   - `public data class ParsedImport(val subs: List<Subscription>, val groups: List<Pair<String, List<SubKey>>> = emptyList(), val skipped: Int = 0)`.
   - `public fun parseTakeout(csv: String): ParsedImport` - small private CSV row splitter (quotes, `""`); column 0 id, 1 url, 2 title; skip rows with an empty id; name falls back to the id.
   - `public fun parseFreeTube(text: String): ParsedImport` - parse each non-blank line as a `JsonObject`; new format -> union of all profiles' subscriptions (`id`, `name`, `thumbnail` -> avatar), groups from non-main profiles in file order; old format -> subscriptions only. Throw `IllegalArgumentException` when no line parses.
   - `public fun parseNewPipeJson(json: String): ParsedImport` and `public fun parseNewPipeZip(bytes: ByteArray): ParsedImport`. For the zip: `ZipInputStream`, copy entry `newpipe.db` to `File.createTempFile("newpipe", ".db")`, open with `BundledSQLiteDriver().open(path, SQLITE_OPEN_READONLY)` (`androidx.sqlite.driver.bundled.*`), read the three tables with `connection.prepare(sql).use { st -> while (st.step()) … st.getLong(i) / st.getText(i) / st.isNull(i) }`, close, delete the temp file in `finally`. Groups ordered by `sort_order`, members resolved via `subscription_id -> uid`. Missing `newpipe.db` -> `IllegalArgumentException`.
   - Channel id from a YouTube URL: private regex `/channel/([A-Za-z0-9_-]+)`; URLs without it (`/@handle`, `/user/…`) and `service_id != 0` count as `skipped`.
   - All produce `Subscription(YOUTUBE_SOURCE, channelId, name, url = "https://www.youtube.com/channel/$id", avatar)`.
   - Entry points: `public suspend fun Library.importTakeout(csv: String)`, `importFreeTube(text: String)`, `importNewPipe(bytes: ByteArray)` (zip when bytes start with `PK\u0003\u0004`, else UTF-8 JSON) each returning `mergeImport(p.subs, p.groups, p.skipped)`.
2. `ImportsTest.kt`, fixtures as inline strings (3-4 channels each):
   - Takeout with BOM, CRLF, a quoted title containing a comma and `""`, a localized header, a trailing blank line.
   - FreeTube with `allChannels` + two profiles sharing a channel -> 2 groups, the shared channel in both; old-format line; garbage throws.
   - NewPipe JSON with one `service_id` 3 entry -> skipped 1; a `/@handle` URL -> skipped.
   - NewPipe zip: build the fixture in the test: create a temp SQLite file with `BundledSQLiteDriver().open(path)`, `execSQL` the three `CREATE TABLE`s with the columns above and a few `INSERT`s (two groups, one channel in both), zip it as `newpipe.db` with `ZipOutputStream`, then `importNewPipe(bytes)` and assert subscriptions, groups and members in `testLibrary()`.
   - Re-importing the same file adds 0 and reports them as existing.
3. Commit per step.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :core:jvmTest --tests 'io.gitlab.marcosfariasdev.tyba.core.library.ImportsTest'
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :core:jvmTest :core:compileAndroidMain
```

## Risks
- Real exports vary by app version; parse leniently (ignore unknown keys and columns) and skip bad rows rather than fail the file.
- Never copy FreeTube/NewPipe code (GPL, AGENTS.md); the format facts above are all you need.
- Keep CSV/regex helpers `private` (sibling plans share the package).

---
id: 001.6
title: "Imports and RSS: strip the BOM, lenient RSS dates, first-seen future dates, Atom enclosures, NewPipe without groups"
wave: 001
depends_on: []
---

## Goal
Fix Forgejo issue #372 (end the commit message with `Closes #372`). All paths are under `sharedLogic/src/commonMain/kotlin/library/`:
1. `Imports.kt:70,76` and `Podcast.kt:41,69` call `removePrefix("")`, which is a no-op (verified: the string literal is empty, there is no BOM character in it). A BOM-prefixed Takeout CSV, FreeTube export, chapters JSON or VTT fails.
2. `Rss.kt` `parseDate`/`parseInstant` (about lines 25-35) accept only RFC 1123, ISO with offset and `Instant`. A wrong weekday, a trailing `Z` or `UTC`, ISO without offset, a date-only value or a full month name gives no publish date, so there is no new-upload notification.
3. `Rss.kt` clamps a future date to `now`, and every refresh writes the new `now`, so the item keeps moving up. Keep the first-seen time.
4. `Rss.kt` `parseFeed` ignores Atom `<link rel="enclosure" href=… type=…>`.
5. `Imports.kt` `readNewPipeZip` (about lines 168-173) rejects a NewPipe database without the `feed_group` table as a whole. Import it without groups.

## Scope
In scope: the five fixes with fixture tests. Out of scope: other import formats and the fuzz targets (they keep passing, since the parsers only become more lenient).

## Files
- `sharedLogic/src/commonMain/kotlin/library/Imports.kt`
- `sharedLogic/src/commonMain/kotlin/library/Podcast.kt`
- `sharedLogic/src/commonMain/kotlin/library/Rss.kt`
- `sharedLogic/src/commonTest/kotlin/library/ImportsTest.kt`
- `sharedLogic/src/commonTest/kotlin/library/PodcastTest.kt`
- `sharedLogic/src/commonTest/kotlin/library/RssTest.kt`

## Steps
1. BOM: add `internal const val BOM: String = "﻿"` in `Imports.kt`. Write it as the escape, never as a literal invisible character. Use it in the four `removePrefix` calls (`Podcast.kt` is in the same package).
2. Dates in `Rss.kt`. Keep `parseInstant`'s current attempts first, then add fallbacks. All use `Locale.ROOT`/`Locale.ENGLISH` and treat a missing zone as UTC:
   - Drop a leading weekday (`^[A-Za-z]{3,9},\s*`), so a wrong weekday no longer fails RFC 1123. Then parse with a lenient pattern built by `DateTimeFormatterBuilder().parseCaseInsensitive()` covering `d MMM yyyy HH:mm[:ss]` and `d MMMM yyyy HH:mm[:ss]`, followed by an optional zone: `Z`, `UT`, `UTC`, `GMT`, an offset like `+0000` or `+00:00`, or one of the existing `zones` names, which are already mapped to offsets.
   - ISO local date-time (`2024-05-01T10:00:00`, also with a space instead of `T`) is taken as UTC.
   - Date only (`2024-05-01`, `1 May 2024`) is midnight UTC.
   Keep `parseDate`'s clamp to `now` (the existing test `futureDatesAreClampedToNow` stays).
3. First-seen time in `Library.fetchFeed`. After `parseFeed`, for each item whose `publishedAtMillis == now` (that is, clamped, or genuinely published this millisecond, which is harmless), look up `db.feed().get(RSS_SOURCE, item.itemId)?.publishedAtMillis` and use it when present. Add a `why:` comment (a future date would otherwise move to the newest refresh on every fetch). Look up only the clamped items, one `get` each (there are few of them), and add nothing to `FeedDao`.
4. Atom enclosure: in `parseFeed`, for Atom take `e.kids("link").firstOrNull { it.at("rel").equals("enclosure", true) }` as the enclosure. Its URL is `href`, not `url`, and its `type` decides video or podcast like `enclosure`. Today `enclosure?.at("url")` reads `url`, so give the Atom link its own `encUrl` read of `href`.
5. NewPipe without groups: in `readNewPipeZip`, read `feed_group` and `feed_group_subscription_join` only when both tables exist (`SELECT name FROM sqlite_master WHERE type = 'table' AND name IN ('feed_group', 'feed_group_subscription_join')`). Otherwise leave `groupRows` and `members` empty. Add a `why:` comment (older NewPipe exports have no groups).
6. Tests (fixtures inline, as the existing tests do):
   - `ImportsTest`: a Takeout CSV and a FreeTube export, each prefixed with `"﻿"`, parse like the plain ones. A NewPipe zip whose database has only `subscriptions` imports its channels with `groups` empty (copy the `newPipeZip` fixture and drop the two group tables).
   - `PodcastTest`: `parseChaptersJson("﻿" + json)` and `parseVttCues("﻿" + vtt)` give the same result as without the BOM.
   - `RssTest`: one test per date shape giving the expected epoch millis: `Tue, 02 Jan 2023 10:00:00 GMT` (wrong weekday), `2023-01-02T10:00:00Z`, `2023-01-02T10:00:00`, `2023-01-02`, `02 January 2023 10:00:00 +0000`, `Mon, 02 Jan 2023 10:00:00 UTC`. An Atom entry with `<link rel="enclosure" href="https://x/a.mp3" type="audio/mpeg"/>` gives `url == "https://x/a.mp3"` and `ContentType.PODCAST`. With `testLibrary(HttpClient(MockEngine { respond(xmlWithFutureDate) }) { expectSuccess = true }, clock = { t })`, a first `fetchFeed` stores the clamped time (store it through `addRssFeed` or `storeFeed`), and a second fetch at a later `t` keeps the first time.
7. `./gradlew spotlessApply`, commit with `Closes #372`.

## Acceptance
```sh
export ANDROID_HOME=$HOME/.local/opt/android-sdk; flock /tmp/tyba-gradle.lock ./gradlew :sharedLogic:jvmTest --tests '*library.ImportsTest' --tests '*library.PodcastTest' --tests '*library.RssTest'
export ANDROID_HOME=$HOME/.local/opt/android-sdk; flock /tmp/tyba-gradle.lock ./gradlew :sharedLogic:jvmTest --tests '*fuzz.ParseFeedFuzzTest' --tests '*fuzz.ParseNewPipeZipFuzzTest'
```

## Risks
- `testLibrary`'s `clock` parameter: check its signature in `testing/src/commonMain/kotlin/TestLibrary.kt` (`now`, `clock`) before writing the refresh test.
- The second acceptance line replays the fuzz seeds of `ParseFeedFuzzTest` and `ParseNewPipeZipFuzzTest` (`sharedLogic/src/jvmTest/kotlin/fuzz/FuzzTests.kt`), which takes seconds. A fallback that throws something other than the parser's documented rejection fails there.

---
id: 002.1
title: RSS/podcast parsing, add feed by URL, OPML import/export
wave: 002
depends_on: [001.1]
---

## Goal
Native RSS/Atom parsing into `FeedItem`s, adding a podcast/RSS feed by URL, and OPML import (folders -> groups) and export (groups -> nested folders).

## Scope
In: `Rss.kt`, `Opml.kt` in `:core` `library` package, with tests on small inline fixtures.
Not in: feed refresh of all subscriptions (003.1 reuses `fetchFeed`), UI, DAO changes (do not edit any `*Dao.kt`; use the DAOs from 001.1 as they are).

## Files
- `core/src/commonMain/kotlin/library/Rss.kt`
- `core/src/commonMain/kotlin/library/Opml.kt`
- `core/src/commonTest/kotlin/library/RssTest.kt`
- `core/src/commonTest/kotlin/library/OpmlTest.kt`

## Steps
Context: package `io.gitlab.marcosfariasdev.tyba.core.library` (source dirs omit the prefix). From 001.1 you have `Library(db, http, extensionHttp, scope, clock)`, entities `Subscription`, `Group`, `GroupMember`, `FeedItem`, `SubKey`, `Subscription.key`, constants `RSS_SOURCE = "rss"`, `YOUTUBE_SOURCE = "youtube"`, `mergeImport(subs, groups: List<Pair<String, List<SubKey>>>, skipped): ImportResult`, and in tests `testLibrary(http = HttpClient(MockEngine { ... }) { expectSuccess = true }, now = ...)`. XML parsing uses Ksoup (already a dependency): `Ksoup.parse(xml, parser = Parser.xmlParser())` (`com.fleeksoft.ksoup.parser.Parser`). The XML parser keeps tag case and prefixes (`itunes:duration` is one tag name), so match children by `tagName()` with `equals(name, ignoreCase = true)` via a small helper instead of CSS selectors with namespaces; read attributes case-insensitively (`attributes().firstOrNull { it.key.equals("xmlUrl", true) }`). Run gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`.

1. `Rss.kt`:
   - `public data class ParsedFeed(val title: String, val link: String?, val image: String?, val items: List<FeedItem>)`.
   - `public fun parseFeed(feedUrl: String, xml: String, now: Long): ParsedFeed` handling RSS 2.0 (`rss > channel > item`, iTunes tags) and Atom (`feed > entry`). Throw `IllegalArgumentException("not an RSS or Atom feed")` when neither root is found.
   - Per item build `FeedItem(source = RSS_SOURCE, itemId = "$feedUrl#$guid", creatorId = feedUrl, creatorName = channel title, type, title, url, thumbnail, durationSeconds, publishedAtMillis, fetchedAtMillis = now)` where: `guid` = `<guid>` / Atom `<id>`, else enclosure URL, else link, else title; `url` = enclosure URL (`<enclosure url>` or `<media:content url>`), else `<link>` (Atom: `link[href]` with rel alternate or no rel), else `feedUrl`; `type` = `ContentType.VIDEO` when the enclosure/media type starts with `video/` or an Atom entry has a `media:group` (YouTube-style Atom), else `ContentType.PODCAST`; `thumbnail` = item `itunes:image[href]`, else `media:thumbnail[url]` (also inside `media:group`), else channel image; `durationSeconds` from `itunes:duration` accepting `SS`, `MM:SS`, `HH:MM:SS`; `publishedAtMillis` from `pubDate` (RFC 822: `DateTimeFormatter.RFC_1123_DATE_TIME`, after mapping named zones EST/EDT/CST/CDT/MST/MDT/PST/PDT/UT to offsets) or Atom `published`/`updated` (`OffsetDateTime.parse`, fallback `Instant.parse`); unparseable -> `null`. Channel title: `channel > title` / `feed > title`, fallback `feedUrl`; channel image: `itunes:image[href]` or `image > url`. Skip items with no title and no url.
   - `public suspend fun Library.fetchFeed(feedUrl: String): ParsedFeed` = `parseFeed(feedUrl, http.get(feedUrl).bodyAsText(), clock())`.
   - `public fun normalizeFeedUrl(input: String): String`: trim; prepend `https://` when there is no scheme; reject non-http(s) with `IllegalArgumentException`.
   - `public suspend fun Library.addRssFeed(input: String): Subscription`: normalize, `fetchFeed`, then upsert `Subscription(RSS_SOURCE, url, name = feed.title, url = feed.link, avatar = feed.image, addedAtMillis = existing?.addedAtMillis ?: clock(), lastRefreshMillis = clock())` (keep `addedAtMillis` if it already exists, via `db.subscriptions().get`), then `db.feed().upsertAll(feed.items)`. Return the subscription.
2. `Opml.kt`:
   - `public data class OpmlFeed(val xmlUrl: String, val title: String, val htmlUrl: String?)`; `public data class Opml(val feeds: List<OpmlFeed>, val folders: List<Pair<String, List<String>>>)` (folder name -> xmlUrls).
   - `public fun parseOpml(xml: String): Opml`: every `outline` with an `xmlUrl` is a feed (title from `title`, else `text`, else xmlUrl); its nearest ancestor `outline` without `xmlUrl` is its folder (name from `text`, else `title`); feeds with no folder ancestor are ungrouped. Dedupe feeds by xmlUrl. Throw `IllegalArgumentException` when there is no `opml` root.
   - `public fun youtubeChannelFromFeedUrl(xmlUrl: String): String?`: returns the `channel_id` query value for `https://www.youtube.com/feeds/videos.xml?channel_id=...` URLs (any host ending in `youtube.com`), else null. These map to `SubKey(YOUTUBE_SOURCE, id)` (grill §4: stored as `youtube`, refreshed once an extension with that id exists); every other feed maps to `SubKey(RSS_SOURCE, xmlUrl)`.
   - `public suspend fun Library.importOpml(xml: String): ImportResult`: parse, map to `Subscription`s (`name = title`, `url = htmlUrl`), call `mergeImport(subs, folders mapped to SubKeys)`. No network: items arrive on the next refresh.
   - `public fun writeOpml(subs: List<Subscription>, groups: List<Group>, members: List<GroupMember>): String`: OPML 2.0, `<head><title>tyba subscriptions</title></head>`. Exportable subscriptions: `rss` (xmlUrl = creatorId) and `youtube` (xmlUrl = `https://www.youtube.com/feeds/videos.xml?channel_id=<id>`); other sources have no feed URL and are left out. Each group (in `position` order) is an `<outline text="<name>" title="<name>">` folder containing `<outline type="rss" text title xmlUrl htmlUrl?/>` for its exportable members; exportable subscriptions in no group go at the top level. A subscription in several groups appears in each folder. `allChannels` groups are filters, not lists: skip them (no folder). Escape attribute values (`&`, `<`, `>`, `"`).
   - `public suspend fun Library.exportOpml(): String` = `writeOpml(db.subscriptions().list(), db.groups().list(), db.groups().listMembers())`.
3. Tests (fixtures as inline strings, a few lines each):
   - `RssTest`: a podcast RSS with iTunes tags (enclosure audio, duration `1:02:03` -> 3723, RFC 822 date with `GMT` and one with `PST`, an item without guid); an Atom feed with `media:group`/`media:thumbnail` -> VIDEO with ISO date; a non-feed XML throws; `addRssFeed` with a `MockEngine` serving the podcast stores the subscription and its items (`db.feed().observe().first()`).
   - `OpmlTest`: parse nested folders + top-level feed + YouTube feed URL; `importOpml` creates groups by folder name and the youtube subscription; `writeOpml` -> `parseOpml` round trip keeps folders and ungrouped feeds; a subscription in two groups appears in both folders.
4. Commit per step.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :core:jvmTest --tests 'io.gitlab.marcosfariasdev.tyba.core.library.RssTest' --tests 'io.gitlab.marcosfariasdev.tyba.core.library.OpmlTest'
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :core:jvmTest :core:compileAndroidMain
```

## Risks
- Real feeds are messy (HTML in titles, missing dates, relative links). Prefer null over throwing per item; only a missing root is an error.
- Item ids are prefixed with the feed URL because RSS guids are only unique within a feed.
- Sibling plans in this wave add other files in the same package; do not create helpers with generic top-level names (`child`, `text`) as `public`: keep helpers `private`.

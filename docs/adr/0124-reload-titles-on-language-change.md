# 0124: Reload titles when the titles language changes

Status: accepted, 2026-11-30. Amends [0041](0041-content-language.md) and [0117](0117-titles-language-per-source.md). Issue #441.

## Context
[0041](0041-content-language.md) applied a new titles and descriptions language only to the next call: what the library stores (feed items, a series' header and sections, channel headers, cached Browse pages) kept the old text until a refresh fetched it again, and fresh cache rows ([0062](0062-cache-spares-the-sources.md)) were not fetched again at all. After switching the language the user saw the old one almost everywhere and had to refresh by hand.

## Decision
- **The device notes each source's resolved `contentLanguage`** (`device.content.titlesSeen.<extensionId>`) from the global pick, the source's override and the app language. When it changes, the time goes to `device.content.titlesStaleBefore.<extensionId>`. The first look at a source only records its language. Both are device settings: what is stale depends on what this device fetched.
- **A cache row written before that time is not fresh**, whatever its reuse window, so the next read asks the source.
- **Three steps, in this order:**
  1. **The open work reloads at once.** A series or channel page that is open loads its header and open section or tab again. The old text stays until the new arrives.
  2. **What is on screen goes next.** Browse reloads the first pages of that source that shelves and feeds asked for, in the order they asked, keeping their items until the new page arrives. In the feed and the subscriptions list, the works whose items or rows come on screen move to the front of the queue below.
  3. **The rest of the library reloads slowly.** Every subscription of the source last refreshed before the change is queued and refreshed again (its uploads or latest section; for a channel also its header). One source's reloads are spaced 5 s apart, 1 s for a work on screen, and wait while the source's rate limiter holds calls back ([`Pacers`](../../sharedLogic/src/commonMain/kotlin/extension/RateLimit.kt)); sources run side by side. A work refreshed since the change, by a refresh round or by opening it, is skipped. The queue is rebuilt from the same timestamps at start-up, so a pass cut short by closing the app goes on.
- **Snapshots keep their text.** History, playlists, the queue, downloads and Updates record what was watched; they are not fetched again.

## Alternatives
- **Drop the cache and the feed on a change.** Every list would go blank until the sources answered, and a library of hundreds of works would hit every rate limit at once.
- **Store the language with every row.** A schema change on every cached table for a fact a timestamp per source already gives.
- **Fetch every item's own detail.** One call per item, the cost ADR 0041 accepted only for *Original*; the uploads page carries the titles for far fewer calls.

## Consequences
- A change costs one pass over the source's library at about 12 works a minute, on top of the calls the user makes.
- A synced device applies the change when the setting arrives; rows fetched by the other device before its arrival are fetched again once.
- The setting's hint says that what is loaded updates by itself.

# Grill: thumbs-batch

Umbrella: #216. Items: #212, #213, #214 (read each with `curl -s http://localhost:3000/api/v1/repos/marcosfariasdev/tyba/issues/<n>`).

## Q1 (#212) Category icon placement
A: In the video page (`ui/src/commonMain/kotlin/player/PlayerScreen.kt`, `Details`, the `facts` supporting line under the channel name), show `categoryIcon(category)` before the category label, same line: "1.2M views · 2 days ago · [icon] Gaming". Icon plus text (like `CategoryChip`).

## Q2 (#213) Retry of a failed thumbnail
A: Automatic retry, up to 3 attempts with backoff 2 s, 8 s, 30 s. When it still fails, the broken-image icon becomes a button that retries now (accessible label).
Source protection (user requirement): automatic retries do not run while the item's source is under heavy load (`Library.isHeavyLoad(source)`, `core/.../library/HeavyLoad.kt`) or source-limited (`Subscription.sourceLimitRetryAt`); at most 2 retries in flight app-wide; a 429/503 from the image host stops automatic retries for that image. A tap always retries at once. Images load through Coil (`ui/.../ImageGate.kt`), not through the extension Pacer.

## Q3 (#213) Permanent failure (404)
A: Store the item's thumbnail sizes (`SizedImage` list, API 1.16.0, `extension-api` Item.thumbnails) in the database with each stored item, wherever the item's thumbnail is stored. On a 404 (or other permanent failure), step down to the next smaller stored size. Never rewrite source URLs in the host (ADR 0003: no source-specific code).
Assumption (planner applies): the size is picked at display time from the stored sizes with the current thumbnail quality (`pickImage`, `ImagePrefs`, heavy-load step-down), so changing Settings > Data saver > Images > Thumbnails applies to stored items without a refresh. Items without stored sizes keep their single URL. Check how `withPickedImages` replaces the URL today and keep the list instead of dropping it. Follow each table's existing BackupRole/SyncRole (`core/.../library/Tables.kt`); a schema change needs a migration. If this contradicts an ADR, write a new ADR.
Thumbnail quality option itself already exists; no new setting.

## Q4 (#214) DeArrow thumbnail load failure
A: When the DeArrow thumbnail fails to load (including HTTP 204, which the thumbnail server answers for a frame not generated), show the original thumbnail, not the broken icon.

## Q5 (#214) DeArrow coverage and random frame
A:
- Bookmark pages (`BookmarkPages.kt`), player side panel (`player/SidePanel.kt`) and parts panel (`player/PartsPanel.kt`) show branded thumbnails where they show an item's thumbnail (not chapter/part stills of their own).
- New DeArrow setting "Random frame when there is no submitted thumbnail", default off, next to the DeArrow thumbnails switch (`IntegrationsSettings.kt`, `IntegrationSwitch`). Time = `randomTime × duration`, duration from the branding response `videoDuration` or the item's `durationSeconds`; no known duration keeps the original.
- DeArrow thumbnail URLs add `generateNow=true` (both submitted timestamps and random frames). Verified live: without it an ungenerated frame answers 204; with it the server generates in ~1.4 s. Time must be formatted with a decimal point (`time=10` answers 400; `10.0` is fine).
- Failure falls back to the original (Q4).

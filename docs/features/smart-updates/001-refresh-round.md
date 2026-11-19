---
id: 001.1
title: Watch tiers, upload cadence and the refresh round
wave: 001
depends_on: []
---

## Goal
Decisions 1, 2, 3 and 8: a refresh orders subscriptions by watch tier and skips the ones whose tier cadence or upload cadence says they are not due. "Refresh all", opening a subscribed channel's page and a new subscription always refresh. Smart updates off = every subscription every refresh, as today.

## Scope
In scope: pure functions (`watchTiers`, `uploadCadence`, `nextCheckAt`, `planRound`), `RefreshMode` (SMART, ALL) on `Library.refresh`, one refresh at a time (`Library.refreshLock`), a library-wide `updates` state flow (running, progress), `refreshLater`, the channel page's first uploads page counting as a check, import order kept in `addedAtMillis`.

Not in scope: heavy load (002.1), prefs UI (004.1). No schema change (DAO queries only).

## Files
- `core/src/commonMain/kotlin/library/SmartUpdates.kt` (new: tiers, cadence, round plan)
- `core/src/commonMain/kotlin/library/Feed.kt`
- `core/src/commonMain/kotlin/library/Library.kt`
- `core/src/commonMain/kotlin/library/Channel.kt`
- `core/src/commonMain/kotlin/library/Subscriptions.kt`
- `core/src/commonMain/kotlin/library/FeedDao.kt`
- `core/src/commonTest/kotlin/library/SmartUpdatesTest.kt` (new)
- `core/src/commonTest/kotlin/library/FeedTest.kt`

## Steps
1. `SmartUpdates.kt`: `enum class WatchTier { FREQUENT, OCCASIONAL, RARE }`; `data class TierCadences(frequent = 0, occasional = 6 h, rare = 24 h)` in millis; `watchTiers(history, now): Map<SubKey, Watch(tier, score)>` (score `sum 0.5^(age/14d)`, tier from the newest view: 30 d / 182 d); `uploadCadence(publishedAt: List<Long>): UploadCadence?` (null under 3 distinct times; median of consecutive gaps; `lastUploadMillis`); `nextCheckAt(lastCheck, tier, cadence, cadences): Long` (null last check = due now; `max(lastCheck + tierGap, lastUpload + gap*2/3)` capped at `lastCheck + 30 d`); `planRound(subs, watch, cadences(by key), cadence settings, now, mode, smart): RoundPlan(due, skippedByCadence)` ordered FREQUENT, OCCASIONAL, RARE, score desc, `addedAtMillis` asc. Off or ALL: every subscription, today's order.
2. `FeedDao.publishedTimes(source, creatorId)` and `publishedTimesAll()` (rows of source, creatorId, publishedAtMillis) for the cadence.
3. `Feed.kt`: `refresh(mode = SMART, onProgress)` builds the plan, refreshes only `plan.due` (same per-source runtime and RSS paths as today, in plan order), progress totals are `due.size`; `RefreshResult` gains `skipped`. Hold `refreshLock` for the round. `Library.updates: MutableStateFlow<UpdatesState>` with `running` and `progress`; `refreshLater(mode)` launches one in `scope` unless one runs.
4. `Channel.kt` `channelTab(VIDEOS, cursor = null)` for a subscribed channel upserts the items into the feed and sets it refreshed.
5. `Subscriptions.importAll` stamps `addedAtMillis = now + index` so import order survives; after adding, `refreshLater(SMART)`.
6. Smart updates pref read through `smartUpdatesPref` (`updates.smart`, default true) and cadence prefs (003.1 adds the UI); defined here so the round reads them.
7. Tests (`SmartUpdatesTest`): tiers from history (30 d, 6 mo, rest, fresh import Rare; score order); cadence median with lives/premieres, <3 uploads = null; skip until 2/3 of the gap, then tier cadence, 30-day cap; plan order and skip counts; smart off and ALL = everything. `FeedTest`: second SMART refresh skips a Rare channel checked moments ago; ALL refreshes it.

## Acceptance
```sh
./gradlew :core:jvmTest --tests '*SmartUpdatesTest*' --tests '*FeedTest*' --offline -q
```

## Risks
- Existing tests call `refresh()` once on never-checked subscriptions, which are always due, so they keep passing.
- `refreshLock` makes a second concurrent refresh wait; the UI reads `updates.running` instead of keeping its own flag.

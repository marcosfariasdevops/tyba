---
id: 003.1
title: Update prefs and per-source stats
wave: 003
depends_on: [002.1]
---

## Goal
Decision 6's data: Smart updates toggle and tier cadences as synced settings; per-source stats stored on the device: calls and refusals by hour (last 24 h), last full refresh, failures and channels skipped by cadence in the last round, heavy flag, source-limit retry time. A read model gives per-source tiers counts, current pace and per-channel cadence lines.

## Scope
In scope: `UpdateStats.kt` (serializable `SourceStats`, `device.updates.stats.<source>` prefs, merge of hourly counts), `updateOverview()` flow for the UI, `ChannelUpdate` (tier, typical gap, next check) per subscription.

## Files
- `core/src/commonMain/kotlin/library/UpdateStats.kt` (new)
- `core/src/commonMain/kotlin/library/SmartUpdates.kt`
- `core/src/commonMain/kotlin/library/Feed.kt`
- `core/src/commonTest/kotlin/library/UpdateStatsTest.kt` (new)

## Steps
1. `SourceStats` JSON in a device pref per source; `recordRound(source, ...)` merges the drained counts into the hour of `clock()` and drops buckets older than 24 h.
2. `Library.updateOverview(): Flow<List<SourceOverview>>`: per source, subscriptions per tier, calls/refusals in 24 h, pace (`RateLimit` + current auto gap), last full refresh, failures, skipped, heavy, retry time.
3. `Library.channelUpdates(source): List<ChannelUpdate>` with tier, typical gap and next check.
4. Tests: hourly merge and 24 h window; stats survive a round; overview counts tiers.

## Acceptance
```sh
./gradlew :core:jvmTest --tests '*UpdateStatsTest*' --tests '*SmartUpdatesTest*' --offline -q
```

## Risks
- Stats keys use the `device.` prefix, so backups skip them.

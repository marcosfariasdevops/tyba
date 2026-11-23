# Plan #141: series and seasons

Decisions: [ADR 0066](../../docs/adr/0066-series-and-seasons.md), API in [ADR 0002 § 1.24.0](../../docs/adr/0002-extension-format.md). Extensions are not ported here (later, in tyba-extensions).

## Goal
Episodes are items of their own; a series has a page with seasons and watched episodes; a series can be followed like a channel; the player has an Episodes panel and moves to the next episode.

## Steps
1. **API 1.24.0** (done, effbf53): `ItemKind`, `EpisodeRef`, `Season`, `Series`, `Item.kind`/`episode`, `UrlKind.SERIES`, runtime `hasSeries/series/season`, harness calls, fake-channel series `sr1` (seasons s1 4 eps, s2 3 eps, ids `sr1-s<S>e<E>`, feed section `episodes` = series card + S2 episodes).
2. **Core** (branch feat/141-series): episode on feed/history rows, subscription kind, series read model, follow and refresh, backup and sync. Public interface in "Core interface" below.
3. **UI** (branch feat/141-series-ui, after 2): series page, cards, navigation.
4. **Player** (branch feat/141-series-player, after 2): Episodes panel, next episode.

## Core interface (step 2)
- `Subscription.kind: SubscriptionKind` (`CHANNEL` default, `SERIES`), column default CHANNEL. For SERIES, `creatorId` is the series id, `name` the title, `avatar` the poster.
- `FeedItem.episode: EpisodeRef?` and `HistoryEntry.episode: EpisodeRef?` (JSON column via `Converters`). `PlayItem.episode: EpisodeRef? = null` and `PlayItem.kind: ItemKind = MEDIA`; every `toPlayItem` and `toFeedItem` carries what its source has; `recordProgress`/`recordPartProgress` store `item.episode`.
- DB 27, `AutoMigration(26, 27)`, schema JSON exported.
- `data class SeriesInfo(source, series: Series, followed: Boolean, error: String?)`; `Library.seriesInfo(source, seriesId): SeriesInfo` (cached like `channelInfo`, ADR 0062); `Library.seasonEpisodes(source, seriesId, seasonId, cursor): Page<Item>` (first page cached).
- `Library.followSeries(source, series: Series, groupIds, newGroups)` and unfollow through the existing unsubscribe. Following stores the latest season's first page in the feed at once.
- Refresh of a SERIES subscription: `series(id)`, its last season, first page of `season` -> feed items (`creatorName` = series title). Notifications, Updates, groups and smart playlists follow unchanged.
- `Library.seriesProgress(source, itemIds): Flow<Map<String, HistoryEntry>>` for watched/progress on the series page; `Library.nextEpisode(source, ref: EpisodeRef, currentId): Item?` (next in season, else first of the next season).
- Backup (`BSub.kind`, episode on history/feed wire rows) and sync records carry the new fields; an older backup reads as CHANNEL / no episode.
- Linked-creator matching and auto categories skip SERIES subscriptions.

## Acceptance
- `./gradlew :core:jvmTest` green, new tests for refresh of a series subscription, followSeries, seriesInfo cache, nextEpisode, backup round trip.
- UI and player verified with verify-tyba against the fake-channel series.

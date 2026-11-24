# 0066: Series and seasons

Status: accepted, 2026-11-23, amended by [0067](0067-series-continue-from-history.md) and [0068](0068-series-in-generic-terms.md) (generic names) and [0071](0071-media-links.md) (series join media links). Issue #141. Adds API 1.24.0 to [0002](0002-extension-format.md); followed series reuse subscriptions ([0028](0028-device-sync.md), [0031](0031-selective-sync.md)); the series page layout is superseded by [0074](0074-series-page-layout.md).

## Context
Sources such as anime, TV and podcast sites organise their content as a series with seasons of episodes. API 1.14.0 has one way to say this: one item whose episodes are `Detail.parts` (`partsKind: episodes`). So Browse shows a whole season as one card, an episode cannot be listed, queued or watched on its own, other seasons only show as "Up next", and nothing can be followed but a channel.

## Decision
- **API 1.24.0 (additive).** A `Series` (title, poster, banner, description, genres, year, ongoing, creator, seasons) and its `Season`s (id, title, number, episode count). The bundle may implement `series(id)` and `season(seriesId, seasonId, cursor)` -> `Page<Item>`, the season's episodes in order. `Item.episode` (`EpisodeRef`: series id and title, season id and number, episode number) marks an item as one episode, a normal item in every list. `Item.kind` `"series"` marks a card that stands for a whole series: the host opens its page instead of playing it. `UrlKind.SERIES` lets `resolveUrl` claim a series link. No capability (an older host would refuse an unknown one): the host checks that `series` exists. `Detail.parts` stays for one video in several parts (分P).
- **Series page.** Header (poster, title, year, genres, description), seasons as M3 tabs, the season's episodes as list rows with their progress and watched state, a Continue (or Play) button for the first unfinished episode, and Follow. It opens from a series card, an episode's series link, a followed series in Subscriptions and a claimed series link.
- **Following a series is a subscription** of kind `SERIES` whose `creatorId` is the series id. A refresh calls `series(id)` and the first page of its last season, and stores those episodes as feed items under that subscription. So the Feed, new-episode notifications, Updates, groups, smart playlists, backup and sync handle a series the way they handle a channel, with no second path. Linked-creator matching leaves series out.
- **History stays per episode.** A history row of an episode reads "Series · S2 E5"; the series page reads its episodes' progress from history.
- **Player.** An episode with no parts gets an Episodes panel listing its season (from `season`), the current one highlighted. When it ends and the queue has nothing next, the next episode of the season plays; after a season's last episode, the first of the next season.

## Alternatives
- **Keep parts, add seasons to Detail.** One item per season still hides episodes from Browse and the Feed, and per-part progress cannot be queued, bookmarked or synced as an item.
- **A separate followed-series table.** Every feature that keys on subscriptions (refresh, groups, notifications, backup, sync, smart playlists) would need a second path.
- **Season as a playlist.** Playlists have no series header, seasons or "Continue", and are not followed for new items.

## Consequences
- Extensions keep working unchanged; one that adopts series needs `minApi` 1.24.0 only to rely on the host reading the new fields. Porting kotoplay and the Bilibili sources is later work in `tyba-extensions`.
- Database 27 adds the subscription kind and an episode column on feed and history rows. Series items stored by the parts model before (alpha) are not migrated.
- A followed series costs two calls per refresh instead of one.

# Feed

The Feed is the home screen: uploads from every subscription, narrowed by its media chips and by the panel of `View and filters`, with types, groups, sources, frequencies and Hide finished (docs/ui.md). The bar holds Recent, Inbox and Upcoming (`feed-mode-recent`, `feed-mode-inbox`, `feed-mode-upcoming`), the media chips where they fit, search (`bar-search`), `View and filters` (`feed-filter-action`), Subscriptions, Stop while a refresh runs, and `More options`. The panel has the saved views chip (`feed-views-action`), the layout and the filters.

## Sub-features

- `feed-list`: the seeded uploads show as cards.
- `feed-group-chip`: a group in the filter editor such as `Retro` narrows to that group's channels.
- `feed-filter-panel`: the fixed filter action (test tag `feed-filter-action`) opens the filter editor: the Show only and Hide switch (`feed-filter-tap-show`, `feed-filter-tap-hide`), then a chip per type, group, source and frequency, and Hide finished. The picks are a draft until `Apply` (`feed-filter-apply`); `key Escape` drops them.
- `feed-type-filter`: a type chip such as `Podcasts` (test tag `feed-filter-type-PODCAST`) shows only that content type, or hides it while the switch is on Hide.
- `feed-source-filter`: the source chips (test tag `feed-filter-source-<source>`) can only be shown, so they rest while the switch is on Hide; the editor stays open while you pick several.
- `feed-view`: in Recent, the panel's Layout heading has Auto, Grid and List (`feed-layout-auto`, `feed-layout-grid`, `feed-layout-list`), staged like the filters.
- `feed-also-new`: from expanded, the Also new pane (test tag `feed-highlights-pane`) with a card per work, its close button (`feed-highlights-close`) and the entry of `More options` that brings it back (`feed-also-new-switch`); below expanded, the same cards in a row (`feed-highlights`).
- `feed-overflow`: `More options` opens the bar's menu with Refresh (desktop), Refresh all and Show Also new.
- `feed-item-menu`: a card's `More` menu.

## How to get to it (user POV)

- Launch the app, which opens on the Feed, or choose `Feed` in the top bar.
- Upcoming (`feed-mode-upcoming`) has its list (`upcoming-view-agenda`) and month (`upcoming-view-month`, days `upcoming-day-<date>`), and `upcoming-filter-action`; seed it with `showcase+upcoming`.
- The media chips (`feed-media-<family>`) sit beside Recent and Inbox, or under them on a narrow window; the ones with no room go behind a menu (`feed-media-more`). `View and filters` opens the filter editor (test tag `feed-filter-action`).

## Driving it with journey.sh

Preconditions:

- `seed showcase`.

- **Feed loads.** Commands: `expect-card Episode 112`, `shot feed`.
- **Group chip.** Commands: `tag feed-filter-action`, `click Retro`, `tag feed-filter-apply`, `shot feed-retro`. Only Retro channels' uploads show.
- **Type chip.** Commands: `tag feed-filter-action`, `tag feed-filter-type-PODCAST`, `tag feed-filter-apply`, `expect-card Slow Software Podcast`, `shot feed-podcast`.
- **Layout options.** Commands: `tag feed-filter-action`, `expect Layout`, `shot view-options`.
- **Source chip.** Commands: `tag feed-filter-action`, `tag feed-filter-source-fake-tube`, `tag feed-filter-apply`, `shot source-picked`. The editor stays open while chips are picked; apply them or `key Escape` before clicking elsewhere.
- **Proof.** `journeys/feed-filter.journey`.

## Gotchas

- `Refresh` and the start-up refresh would reach the network. In a journey they do nothing useful, so a new-uploads claim needs the live path.
- The empty Feed ("You don't follow anything yet" or "Your feed starts with a source") needs `seed empty`.

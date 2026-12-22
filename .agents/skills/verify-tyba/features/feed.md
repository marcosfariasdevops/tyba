# Feed

The Feed is the home screen: uploads from every subscription, filtered by group and category tag chips and by the filter panel (opened by the fixed filter action) with types, sources, Hide finished and frequencies (docs/ui.md). The bar holds Subscriptions, Refresh (desktop), `View` (layout options only) and `More options` (Refresh all).

## Sub-features

- `feed-list`: the seeded uploads show as cards.
- `feed-group-chip`: a group chip such as `Retro` narrows to that group's channels.
- `feed-filter-panel`: the fixed filter action (test tag `feed-filter-action`) opens the filter panel with the type, source, Hide finished and frequency rows.
- `feed-type-filter`: a type row such as `Podcast` (test tag `feed-filter-type-PODCAST`) narrows to that content type.
- `feed-source-filter`: the source rows (test tag `feed-filter-source-<source>`) have checkboxes; the panel stays open while you tick several.
- `feed-view`: `View` opens the layout options, the same as every screen's (a bottom sheet on a one-pane window, a menu under the button from expanded).
- `feed-also-new`: from expanded, the Also new pane (test tag `feed-highlights-pane`) with a card per work, its close button (`feed-highlights-close`) and the switch in `View` that brings it back (`feed-also-new-switch`); below expanded, the same cards in a row (`feed-highlights`).
- `feed-overflow`: `More options` opens the bar's menu with Refresh all.
- `feed-item-menu`: a card's `More` menu.

## How to get to it (user POV)

- Launch the app, which opens on the Feed, or choose `Feed` in the top bar.
- Chips sit under the top bar and scroll sideways. The filter action stays fixed at the trailing end and opens the filter panel (test tag `feed-filter-action`).

## Driving it with journey.sh

Preconditions:

- `seed showcase`.

- **Feed loads.** Commands: `expect-card Episode 112`, `shot feed`.
- **Group chip.** Commands: `chip Retro`, `shot feed-retro`. Only Retro channels' uploads show.
- **Type row.** Commands: `tag feed-filter-action`, `tag feed-filter-type-PODCAST`, `key Escape`, `expect-card Episode 112`, `shot feed-podcast`.
- **Layout options.** Commands: `desc View`, `expect Columns`, `shot view-options`.
- **Source row.** Commands: `tag feed-filter-action`, `tag feed-filter-source-fake-tube`, `key Escape`, `shot source-picked`. The filter panel stays open while rows are ticked; close it with `key Escape` before clicking elsewhere.
- **Proof.** `journeys/feed-filter.journey`.

## Gotchas

- `Refresh` and the start-up refresh would reach the network. In a journey they do nothing useful, so a new-uploads claim needs the live path.
- The tag bar scrolls sideways; the filter panel holds the type, source, Hide finished and frequency rows.
- The empty Feed ("No subscriptions yet", "Go to Subscriptions") needs `seed empty`.

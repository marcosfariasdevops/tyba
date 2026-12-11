# Feed

The Feed is the home screen: uploads from every subscription, filtered by group, category and content-type chips, plus a `Source` menu chip and a `Hide watched` chip (docs/ui.md). The bar holds Subscriptions, Refresh (desktop), `View` (layout options only) and `More options` (Refresh all).

## Sub-features

- `feed-list`: the seeded uploads show as cards.
- `feed-group-chip`: a group chip such as `Retro` narrows to that group's channels.
- `feed-type-chip`: a type chip such as `Podcast` narrows to that content type.
- `feed-source-chip`: the `Source` chip (test tag `feed-source-chip`) opens a menu of sources with checkboxes; it stays open while you tick several, and the chip then shows the source's name or a count.
- `feed-view`: `View` opens the layout options, the same as every screen's (a bottom sheet on a one-pane window, a menu under the button from expanded).
- `feed-overflow`: `More options` opens the bar's menu with Refresh all.
- `feed-item-menu`: a card's `More` menu.

## How to get to it (user POV)

- Launch the app, which opens on the Feed, or choose `Feed` in the top bar.
- Chips sit under the top bar. Extra chips are behind the overflow chip (test tag `chips-more`).

## Driving it with journey.sh

Preconditions:

- `seed showcase`.

- **Feed loads.** Commands: `expect-card Episode 112`, `shot feed`.
- **Group chip.** Commands: `chip Retro`, `shot feed-retro`. Only Retro channels' uploads show.
- **Type chip.** Commands: `chip Podcast`, `expect-card Episode 112`, `shot feed-podcast`.
- **Layout options.** Commands: `desc View`, `expect Columns`, `shot view-options`.
- **Source menu.** Commands: `tag feed-source-chip`, `click Fake Tube`, `shot source-picked`. A menu left open swallows the next click: open it last in a journey.
- **Proof.** `journeys/feed-filter.journey` (PASS 2026-11-22).

## Gotchas

- `Refresh` and the start-up refresh would reach the network. In a journey they do nothing useful, so a new-uploads claim needs the live path.
- `chip` opens the overflow when the chip is hidden. On a phone more chips sit there.
- The empty Feed ("No subscriptions yet", "Go to Subscriptions") needs `seed empty`.

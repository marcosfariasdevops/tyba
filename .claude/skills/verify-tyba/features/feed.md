# Feed

The Feed is the home screen: uploads from every subscription, filtered by group, category and content-type chips, with a filter sheet and a layout choice (auto, 1–4 columns, list).

## Sub-features

- `feed-list`: the seeded uploads show as cards.
- `feed-group-chip`: a group chip such as `Retro` narrows to that group's channels.
- `feed-type-chip`: a type chip such as `Podcast` narrows to that content type.
- `feed-filter`: `Filter` opens the filter sheet.
- `feed-layout`: `Layout` opens the density menu.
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
- **Filter sheet.** Commands: `desc Filter`, `shot filter-sheet`.
- **Proof.** `journeys/feed-filter.journey` (PASS 2026-11-22).

## Gotchas

- `Refresh` and the start-up refresh would reach the network. In a journey they do nothing useful, so a new-uploads claim needs the live path.
- `chip` opens the overflow when the chip is hidden. On a phone more chips sit there.
- The empty Feed ("No subscriptions yet", "Go to Subscriptions") needs `seed empty`.

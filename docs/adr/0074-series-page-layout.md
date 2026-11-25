# 0074: The series page names the series in the bar, lays its episodes out with the View button and lists a comic's volumes in one grid

Status: accepted, 2026-11-24. Supersedes the layout points of the series page in [0066](0066-series-and-seasons.md). Issue #152. The comic point is superseded by [0080](0080-comic-volume-shelf.md).

## Context

ADR 0066 gave the series page a medium flexible bar, a header that repeated the title, seasons as tabs and the episodes as list rows with no View button. On a phone the title took two rows above the header and then a third in it. Every other media list (Feed, Library, playlists) lets the user pick a grid or a list. Comics usually have no artwork per chapter beyond a page, and a volume of a dozen chapters fits on one screen, so tabs hid most of a series behind taps. Four header, three episode and four chapter layouts were tried behind a prototype switch (branch `proto/152-series-views`).

## Decision

- **The title sits in the bar.** The page uses Material's small top app bar: Back, the series name, then the actions. The header keeps poster, year, genres, source, the Continue and Library buttons and the description, without repeating the name.
- **Episodes follow the View button.** The series page has a layout screen of its own (`LayoutScreen.SERIES`, device scoped, grid by default) and the same View button and options as the Feed; seasons stay tabs.
- **A comic's volumes are one grid.** A series that opens in the reader lists every section under its own header, one after another, with no tabs. Chapters are cards with portrait (2:3) artwork, about 120dp wide and at least two across. A section's first page is fetched once its place comes into view, and its next pages as its end does.

## Consequences

- The media link page's series tab gets the comic layout too, as it draws the same body.
- A long manga fetches its volumes as the user scrolls, one request per volume in view, rather than one per tab tapped.

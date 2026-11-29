# 0080: A comic's volumes are a shelf of covers, and only the chosen volume's chapters are listed

Status: accepted, 2026-11-25. Supersedes the comic point of [0074](0074-series-page-layout.md). Issue #160. Amended by [0114](0114-every-work-is-a-shelf-grouped-by-presets.md): a shelf also for one volume and one section.

## Context

ADR 0074 listed every section of a comic one after another, each chapter a 2:3 card about 120dp wide. Comics have no artwork per chapter beyond a page, so the cards repeated the same image, and a manga of a hundred chapters took dozens of screens; a volume was only a line of text between them. Sources such as MangaDex have a cover per volume, which `Section.thumbnail` (API 1.25.0) already carries. Three layouts were tried behind a prototype switch (tag `prototype/series-volumes`): collapsible volume cards, a volume shelf, and numbered tiles. The shelf was picked.

## Decision

- **Volumes are a shelf.** A series that opens in the reader shows its sections as covers: `Section.thumbnail`, else the series poster; the name; and how far it is read (`Read`, `6/11`, `6 read`, or its chapter count when none is). The chosen volume is outlined; the shelf is a group of tabs for accessibility.
- **Only the chosen volume's chapters are listed**, as list rows led by the chapter number (dimmed and checked once read), with the page reached, the date and the release group; the row keeps the item menu. A heading names the volume, its chapter range and count, and offers Download volume.
- **The page opens on the volume holding the chapter to continue**, else the first.
- **Layout.** Below a medium pane the shelf is a row that scrolls sideways above the chapters. From a medium pane the shelf is a grid of covers and the chapters a pane beside it (Material's list-detail); the page header stays in its side pane from expanded, else above the shelf.
- **Read counts come from history**, grouped by the entry's section id, so the shelf needs no request per volume.

## Consequences

- A volume's chapters are fetched when it is chosen, not as the page scrolls; a long series costs one request per volume opened.
- A source that puts every chapter in one section shows no shelf, only that section's chapters; MangaDex splits its chapters by volume with their covers (tyba-extensions #8).
- The media link page's series tab lists a comic the compact way, as it draws the same body.

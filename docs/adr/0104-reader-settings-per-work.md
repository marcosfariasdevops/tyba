# 0104. Reader settings: defaults in Settings, values saved per work

Date: 2026-11-26

## Status

Accepted. Extends [0069](0069-image-sources-and-the-reader.md).

## Context

ADR 0069 saved the reading mode per work and left every other reader setting global, and the "default in Settings" it names was never built: the defaults could only be changed from the reader sheet of a chapter outside a series. Works differ (a webtoon wants vertical with no gap, a scanned volume wants two pages and a black surface), so a change made for one work should not reach the others. The sheet had also grown to a dozen rows in one list.

## Decision

- **Settings > Reader** holds the default of every reader setting: mode, page gap, pages per screen, fit, zoom start, first page alone, background, page number, tap zones, skip read chapters, and chapters per group.
- **Per work.** A work opens with those defaults. A change in the reader sheet is saved for that work only (`reader.work.<source>.<series>.<setting>`, synced like the mode) and wins over the default from then on; a later change of the default leaves it. "Use defaults" in the sheet drops every value the work holds. A chapter outside a series has no work, so its sheet sets the defaults, as before. The mode keeps its order: the work's pick, then the source's hint, then the default.
- **Chapters per group** stays global: it groups the series page, where it is also set, not the reader.
- **Tabs.** The sheet and the Settings page group the settings the same way: Reading (mode, tap zones, skip read chapters), Layout (what the mode's pages use) and Display (background, page number).

## Consequences

- Each overridden setting is one more synced row per work; untouched works store nothing.
- A user who wants a change everywhere makes it in Settings > Reader; works that already hold their own value keep it until reset.

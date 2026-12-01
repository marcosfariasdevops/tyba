# 0140: The reader's next and previous visit one release of each entry

Status: accepted, 2026-11-30. Issue #476. Amends [0089](0089-per-work-reading-languages.md), [0119](0119-one-row-per-entry.md) and [0026](0026-hide-by-keyword-and-channel.md). Keeps [0096](0096-chapter-transition-is-a-stop.md).

## Context
The series page shows one row per entry ([0119](0119-one-row-per-entry.md)), but the reader's next and previous chapter walked the source's list item by item. With several releases of one number (groups, translations), "Next" opened another release of the chapter just read, and a chapter the user keeps hidden by a word ([0026](0026-hide-by-keyword-and-channel.md)) was opened all the same. [0089](0089-per-work-reading-languages.md) left "one chapter per number" for later.

## Decision
- **Next and previous visit entries, not items.** Releases of one entry (same section and number, [0119](0119-one-row-per-entry.md)) form one stop, wherever the source lists them. Entries without a number stay alone. Needs no API change: `Item.group` and `Item.language` ([API 1.28.0](../../extension-api/src/commonMain/kotlin/Api.kt)) tell the releases apart.
- **The release to open** is the first of these, in order: the language of the chapter being read, the group of the chapter being read, the work's reading-language order ([0116](0116-reading-languages-are-ordered.md)), the source's order. So a reader of one group's English chapters stays with that group, and a chapter that group lacks goes to another group's English release before another language. A chapter the source cannot open (API 1.29.0) is never a release.
- **Hidden chapters are skipped.** The reader's next and previous pass over what the Distractions rules hide on a new surface, `Surface.READER`: the members-only switch, and hidden words matched against the chapter's title ([0026](0026-hide-by-keyword-and-channel.md)). The Shorts and lives switches and hidden channels do not apply to a chapter. The series page still lists every chapter, as a channel page does: a chapter the user picks from the list, or opens through a link, always opens, and from it next and previous continue as usual.
- **Always on, no setting.** It is what "next" means once rows are entries; a toggle would be one more row on a page being rebuilt, with no reader asking for the old behaviour. "Skip read chapters" stays the one switch ([0104](0104-reader-settings-per-work.md)) and tests the release that would open: read state is per release.
- **The transition stays a stop** ([0096](0096-chapter-transition-is-a-stop.md)); its "missing chapters" warning counts numbers between the open chapter and the neighbour that opens, so another release of an entry is no gap, while a chapter skipped as hidden still counts as one.
- Callers: the comic and the book reader. The player's next episode and "continue" on the series page keep the source's order.

## Alternatives
- Group before language: a user reading one group's Japanese edition would be moved to the same group's Japanese edition only, or to the wrong language when the group has just a Portuguese one.
- A per-work switch: another synced row per work for a rule nobody wants off.
- Applying the rules to the series page: a separate decision about what a series page hides.

## Consequences
- A work with no release in the current chapter's language moves to the first language in the reading order, which may differ from the language of the chapter before.
- A release of an entry that the source lists only on a later page than the entry's first release is found only when that page is loaded (the walk reads a few pages).

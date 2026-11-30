# 0116: Reading languages are an ordered list

Status: accepted, 2026-11-29. Amends [0089](0089-per-work-reading-languages.md). Issue #389. Amended by [0119](0119-one-row-per-entry.md): one row per entry. Amended by [0124](0124-one-adaptive-dialog-and-one-language-picker.md): the picker is the shared language picker, opened from one row.

## Context
Reading languages were a set: the global list in Settings › Language and a work's pick both held tags, but nothing said which one wins. A work that lists Japanese, English and Portuguese showed its translations in whatever order the source gave them, and the series page's language menu grew past the screen with dozens of languages.

## Decision
- **Both lists are ordered, and the first language is the default.** Settings › Language › Reading languages and a work's pick are priorities, reordered by dragging a row's grip, with Move up and Move down buttons and as accessibility actions.
- **The same prefs hold the order.** `ReadingLanguagesPref` and `workLanguagesPref(source, id)` already store comma-separated tags in list order, so there is no new pref and no migration. "Use default" clears a work's pick.
- **The picker is a dialog.** Checked languages come first, in their order, each with a grip and arrows; unchecked ones follow by name and sit outside the order. Checking one appends it, and the last checked one cannot be unchecked. The list has a bounded height and scrolls.
- **`effectiveWorkLanguages` keeps the pick's order**, not the work's listing order, with the work's spelling of each tag. The covered branch already followed the global order.
- **Translations of one chapter follow the order** until the click rule lands (#388): rows with the same section and number and different `language` are sorted by the effective order, the first language on top. The cache keeps the source order, and only rows within one page are sorted.
- **The order is sent as `readingLanguages`**, so a source that ranks by it gets the priority too. Reordering a work's pick drops its cached sections, as any change of it does.

## Alternatives
- A separate "default language" pref next to the set: two settings that can disagree.
- Sorting the whole section by language: the chapter order is the source's, and only translations of one chapter are ours to arrange.

## Consequences
- An old pick saved in the work's listing order keeps that order until the user changes it.
- A run of translations that spans two pages is left as the source gave it.

# Grill: lang-rows (#388)

Source issue: #388 (one row per chapter with every language's flag).

## Questions and answers

1. How does the user pick a language on a grouped row?
   A section in the existing item menu (right-click / long-press): "Languages" lists every translation (flag, language name, scanlation group, read mark). The menu's other actions (download, mark read) act on the translation a tap would open.
2. What does selecting a grouped row select (move to volume, download)?
   Every translation of that entry.
3. Scope: chapters only, or video episodes too?
   Both ChapterRow and EpisodeRow, same pattern.
4. Translations of one entry split across section pages (known gap of `inLanguageOrder`, deferred from PR #429)?
   Group in the shelf over all loaded chapters by section + number, regardless of adjacency or page; when a later page brings another translation of an entry already shown, it joins that row.

## Assumptions

- A tap opens the first translation in `Library.languageOrder(source, seriesId)` order (ADR 0116); if none matches, the first one the source listed. Several groups for one language: the first the source listed.
- The row's read check, progress and downloaded badge show the translation a tap would open; read/downloaded state stays per translation.
- Entries without a number (`entry?.number == null`) are never grouped.
- A single-language entry looks like today.
- Flags: show every language's flag on the row (LanguageFlag, ADR 0115); if they overflow, show the first few and "+N".
- New strings go in a new `strings_langrows.xml` (values, values-pt, values-zh).
- Needs an ADR (next free number 0119) amending ADR 0089 / 0116 for one row per entry.

# 0119: One row per entry, with every translation's flag

Status: accepted, 2026-11-29. Amends [0089](0089-per-work-reading-languages.md), [0114](0114-every-work-is-a-shelf-grouped-by-presets.md) and [0116](0116-reading-languages-are-ordered.md). Issue #388. Amended by [0140](0140-reader-next-and-previous-visit-one-release-per-entry.md): the reader's next and previous visit one release of each entry.

## Context

Translations of one chapter or episode sat side by side as separate rows ([0089](0089-per-work-reading-languages.md)). [0116](0116-reading-languages-are-ordered.md) sorted them only within a page, so a run that spanned two pages stayed split.

## Decision

- A shelf's chapters and episodes are grouped per entry (same section and number) over every loaded chapter of the volume, whatever the page or position. A later page's translation joins the row already shown. An entry without a number is never grouped.
- A tap opens the first translation in the work's language order. If none matches, or several groups share a language, the first the source listed wins.
- The row's read check, progress and downloaded badge are the opened translation's. Read and download state stay per translation.
- The row shows every language's flag ([0115](0115-a-flag-or-badge-for-every-language.md)), the first few and "+N" when they overflow. A single-translation entry looks as before.
- The item menu (right-click or long-press where the row does not start a selection, and the row's overflow button) lists every translation (flag, language, group, read mark) to open it. Its other actions act on the translation a tap opens.
- Selecting a row selects every translation (Move to volume, New volume).
- Blocks hold N entries, not N items. Volume counts are per entry.
- Read with nothing to continue starts the first openable translation in the order.
- The pages and cache keep the source order. `inLanguageOrder` stays for other callers.

## Alternatives

- Hiding the other languages behind the work's pick: loses translations the user wants to see.
- Grouping in the cache: the cache stays the source's.

## Consequences

- A translation placed by hand in an own volume, or with another volume number, can still split a row across volumes.
- Download volume still queues every translation.

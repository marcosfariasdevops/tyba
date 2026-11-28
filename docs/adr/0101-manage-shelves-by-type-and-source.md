# 0101: Manage shelves by type and source

Status: accepted, 2026-11-25. Amends the type's home and Manage shelves of [0100](0100-browse-by-type.md). Issue #191.

## Context
A type's home ended with "N more sections you can pin" and a Manage shelves button, the same action the top bar already has. Manage shelves listed every section of every source, one type after another. Most sources have many sections, so the list was long and a section was found by scrolling.

## Decision
- **One entry point.** Manage shelves is only the top bar action. The row at the end of a type's home is gone.
- **Type chips.** Manage shelves has Browse's type chips and opens on the type Browse shows. It lists only the picked type's sections. With a single type the chips are left out.
- **Pinned, then by source.** The type's pinned sections come first, under "On Browse", in order and draggable. The other sections follow under "More sections", grouped by source. Each source is a header (icon, name, section count) that opens or folds its sections. The groups start folded, except when only one source has sections to pin.

## Alternatives
- **A search field in Manage shelves.** It finds a section by name, but the user does not know the section names before seeing them.
- **Keeping the bottom row as a hint.** The count told how many could be pinned, but it repeated the top bar action on every type.

## Consequences
- A type with many sources opens as a short list of pinned shelves and source headers.
- The `browse_more_sections` and `browse_all_pinned` strings are gone.

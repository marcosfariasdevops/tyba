# 0152: Filter icon button replaces the +N overflow chip

Status: accepted, 2026-12-09. Issue #579. Amends [0054](0054-one-bar-pattern.md) (replaces the "+N" text label on the chip row's overflow trigger with a compact filter icon chip opening an adaptive popup or bottom sheet).

## Context
[ADR 0054](0054-one-bar-pattern.md) collapsed filter chips that do not fit on one line behind a `"+N"` text chip with a dropdown arrow (`MoreChip` in `OverflowChipRow`). On narrow windows with several content types, upload frequencies and categories, a `"+18"` label adds visual noise and changes width as the count changes, while a filter icon communicates the same affordance more clearly.

## Decision
- `MoreChip` in `OverflowChipRow` displays a compact filter icon (`Icons.Default.Tune`) instead of `"+N"` text and a dropdown arrow, keeping the `chips-more` test tag and the accessible `contentDescription` naming how many filters overflow.
- `MoreChip` shows its selected state while the overflow container is open or while any non-pinned filter in the row is active.
- Opening `MoreChip` presents all filter segments of the row in a `ModalBottomSheet` on compact windows and in `ChipPopup` (`DropdownMenu`) from medium width up, matching [ADR 0126](0126-one-adaptive-dialog-and-one-language-picker.md).
- `ChipBarSkeleton` ends with a compact icon-sized chip placeholder matching the new trigger.

## Consequences
- The overflow trigger has a fixed compact width regardless of how many chips collapse, leaving slightly more room for inline chips on narrow windows.
- Toggling a filter inside the open sheet or popup keeps it in place while also surfacing it inline on the row.

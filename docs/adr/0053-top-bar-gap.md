# 0053: A gap above every top bar where no status bar sits

Status: accepted, 2026-11-23. Refines [0052](0052-one-view-button-one-search-bar.md). Issue #125.

## Context
Material's app bars put their content 4dp under the top inset: `AppBarWithSearch` pads the 56dp field by 4dp, and the small top app bar centres its title in 64dp. On a phone the status bar sits above, so the bar has room. A desktop window and the rail layout's content card (ADR 0045) have no status bar: the search field sat 4dp under the card's rounded top edge and looked glued to it. Screens with a search bar and screens with a title bar also started their content at slightly different heights.

## Decision
Every top bar, search or title (`AppBar`, `SearchTopBar`), takes the system-bar insets Material uses with at least 12dp at the top (`barInsets()`, a union, so a status bar taller than 12dp is used as it is). The gap is inside the bar, in the bar's colour. With the bar's own 4dp, the search field sits 16dp under the top edge, the width of the gutter, and a title is centred on the same line as a search field.

## Alternatives
- **A taller bar (72dp) everywhere.** It would add 8dp under a phone's status bar too, where Material's spacing already works.
- **Padding only the rail card.** The phone layout on the desktop (title bar above the content) had the same glued bar.

## Consequences
- On Android with a status bar nothing changes. On the desktop every screen's content starts 12dp lower.

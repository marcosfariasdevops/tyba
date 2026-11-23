# 0050: Material's snackbar, tooltip, menu and dialog in place of hand-made overlays

Status: accepted, 2026-11-22. Continues [0046](0046-material3-adaptive-feed-first.md). Issue #119.

## Context
Four overlays were drawn by hand: a themed snackbar host (surface colours, its own shape) with a second host inside the player, the help popover (a `Popup` and `Surface` with a shadow on the desktop, a bottom sheet elsewhere), the chip popup (a `Popup` and `Surface` with a shadow) and the layout dialog (`BasicAlertDialog` with a hand-made surface). Shapes and shadows across the player were fixed numbers.

## Decision
- **Snackbar:** one host, Material's own `Snackbar` with its default (inverse) colours and shape. Compact windows take the full width inside the 16dp margin; from medium it keeps its natural width up to 600dp, centred at the bottom, so the lift above the floating mini-player still holds. While the player is expanded the same host is drawn above it, so the player has no host of its own.
- **Help:** `TooltipBox` with a persistent `RichTooltip` (title, text, caret) anchored to the ?, on the desktop build and from the medium window class. A compact touch window keeps the bottom sheet, since a rich tooltip opens on hover or long press.
- **Chip popup:** `DropdownMenu` with the chips as custom content.
- **Dialogs:** `AlertDialog` for the layout dialog. The save-to-playlist dialog stays a `BasicAlertDialog`, Material's custom-content dialog, as it is a three-column grid with its own title and search.
- **Shapes and elevation** come from `MaterialTheme.shapes`, `CircleShape` and the `Surface` shadow parameter; raw colours over video stay.

## Alternatives
- **Keep the surface-coloured snackbar.** A custom colour set with no reason recorded; the default is what Material specifies.
- **A sheet for help everywhere.** Heavier than the text it carries on a window with a pointer.

## Consequences
- Snackbars are inverse-coloured again, light on a dark theme.
- On a wide desktop window, hovering the ? opens the tooltip as well as clicking it.

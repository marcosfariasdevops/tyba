# 0144: The desktop app has no menu bar

Status: accepted, 2026-12-01. Issue #494.

## Context
The Material 3 compliance list asked for a desktop `MenuBar` (DESK-20). Compose Desktop's `MenuBar` is a Swing `JMenuBar`, not a Material 3 component: it ignores the app's colour scheme, shapes and type, and looks foreign next to the rest of the window, most of all on GNOME, whose own applications have no menu bar.

## Decision
- The desktop app does not add a `MenuBar`.
- What a menu bar does is covered elsewhere: the navigation rail reaches every screen, the overflow (⋮) menus and the right-click menus hold the actions of an item, and the keyboard shortcuts hold the global commands.

## Consequences
- The window keeps one look on every platform, themed by Material 3.
- A command that has no shortcut, no overflow entry and no context-menu entry is not reachable from a menu bar either; such a gap is fixed in the screen that owns the command.

## Alternatives
- A Swing `MenuBar`: foreign look, no theming, no Android counterpart.
- A custom M3 menu bar drawn in the app: a second navigation surface that repeats the rail and the overflow menus.

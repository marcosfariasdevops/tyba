# 0014: Layout follows Material 3 Adaptive, with Material's components

Status: accepted

## Context
The shell once chose its navigation by hand (a bottom bar, a rail, or a desktop header) and every screen derived its own layout from dp breakpoints. Search fields, snackbars, tooltips and dialogs were drawn by hand, and each screen invented its own height for list dialogs. Compose Multiplatform publishes Material 3 Adaptive in full: window size classes, a navigation suite that picks bar or rail per window, and the canonical layouts (list-detail, supporting pane) as pane scaffolds with navigators, adapt strategies and pane expansion.

## Decision
- **Follow the library's own way.** Dependencies are `material3-adaptive-navigation-suite` (on the material3 version) and `adaptive`, `adaptive-layout`, `adaptive-navigation` 1.3.0. Window classes come from `currentWindowAdaptiveInfoV2()`; a pane's own width is classed with the same breakpoints (`paneSizeClass`), so content in a pane asks its own width and screens that fill the window ask the window.
- **Navigation** is `NavigationSuiteScaffold`. Under Auto Material picks the short bar or the collapsed wide rail; the Interface override maps Phone to the bar and Tablet and Desktop to the rail. The rail is always collapsed so its width, and the content card beside it, never change. There is no desktop header and no desktop menu bar; search is Browse's field (Ctrl+K).
- **Canonical layouts**: list-detail for Settings and Library; supporting pane for the player's side panel, page headers and the comic shelf. Subscriptions and Groups are plain full-width grids, because a grid that is browsed is a page that opens other pages, not a list with a detail.
- **Material's components over hand-made ones**: the search bar, top app bars with scroll behaviours, snackbar, rich tooltip, dropdown menu, alert dialog, filter chips, FABs and FAB menus, pull to refresh.
- **Where Material has no component** (a list dialog with a pinned header and body, a language picker), the app has exactly one (`AdaptiveDialog`, `LanguagePicker`) and every screen uses it.
- **One pattern per concern across screens**: filters are chips, View holds only layout, create actions are FABs, the overflow holds rarer actions.
- A change to these rules is made in [docs/ui.md](../ui.md) and in this record.

## Alternatives
- **A hand-made navigation decision** ignores Material's tabletop and short-window rules and keeps the decision in the app.
- **Window-class breakpoints everywhere**: a detail pane of a wide window is narrow while the window says expanded.
- **A Swing `MenuBar`** on desktop: it ignores the colour scheme, shapes and type, and has no Android counterpart.
- **Keeping per-screen widgets** (a pill search, popovers, ad hoc dialogs): a second widget beside the one Material ships, drifting per screen.

## Consequences
- An Android tablet held upright gets the rail, as Material's rule says.
- Wide desktop windows have no always-visible header search; searching is Browse or Ctrl+K.
- Medium windows show one pane in Settings and Library, where a wide split once stood; switching Library sections on a phone is Back then a tap.
- Adaptive 1.3.0 has no navigable list-detail scaffold, so each screen pairs a navigator with a `BackHandler`.
- New screens pick a canonical layout and a Material component before drawing their own, and are checked against the `m3-compliance` skill.

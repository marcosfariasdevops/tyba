# 0046: Material 3 Adaptive, feed first

Status: accepted, 2026-11-22; the rail part is amended by [0057](0057-rail-always-collapsed.md). Refines [0001](0001-stack.md) ("Material 3, adaptive layout") and [0045](0045-feed-view-button-and-rail-card.md) (the View overlay). Issue #105. Replaces the approach of `refactor/104-adaptive-shell` (#104), which was dropped unmerged.

## Context
The shell picked its navigation by hand (`navLayout()`: a bottom bar, a rail, or on the desktop build from 1100dp a header of its own), and every screen re-derived window classes from its own width breakpoints. The #104 branch moved the bar and rail onto `NavigationSuiteScaffold` but kept the hand-made decision, and left the screens as they were. Compose Multiplatform publishes Material 3 Adaptive in full: window size classes, the navigation suite with Material's own pick per window, and the canonical layouts as pane scaffolds with their navigators, adapt strategies, pane motion and pane expansion. The owner asked to follow the library's own way, starting with the first screen, the Feed.

## Decision
- **Libraries:** `material3-adaptive-navigation-suite` on the material3 version, and `adaptive`, `adaptive-layout` and `adaptive-navigation` 1.3.0.
- **Window classes:** `currentWindowAdaptiveInfoV2()` (compact, medium, expanded, large, extra-large). `Shell` carries it, so screens ask the window class instead of a breakpoint of their own.
- **Navigation:** `NavigationSuiteScaffold` with `NavigationSuiteItem`s. Under Auto the type is `NavigationSuiteScaffoldDefaults.navigationSuiteType`: the short bar on compact width, the short bar with icons beside labels on compact height, the collapsed wide rail otherwise. A menu button in the rail's header expands it; on a large desktop window it starts expanded. The Interface override maps Phone, Tablet and Desktop onto the short bar, the collapsed rail and the expanded rail.
- **The desktop header goes**, as it has no Material counterpart. Search is Browse's own field (Ctrl+K opens Browse and focuses it); the window buttons stay in the chrome strip above the content card; Library's side list shows from the large class.
- **Feed is Material's supporting-pane layout.** The feed grid is the main pane; the View options (filter, layout, actions; ADR 0045) are the supporting pane of a `SupportingPaneScaffold` driven by `rememberSupportingPaneScaffoldNavigator` and `calculatePaneScaffoldDirective`:
  - two-pane windows (expanded and up): the pane sits beside the feed with Material's 24dp spacer, resizable with a `VerticalDragHandle` on pane-expansion anchors; the View button and the pane's close hide or show it, kept per device (`device.feed.viewPane`);
  - one-pane windows: the pane is levitated as a bottom sheet (`AdaptStrategy.Levitate(...).onlyIfSinglePane`, `LevitatedPaneScrim`, drag to resize); the View button navigates to it and back closes it.
- **Feed margins** come from the window class: 16dp on compact, 24dp from medium.

## Alternatives
- **Keep a hand-made suite type (#104).** It ignores Material's tabletop and short-window rules and keeps the decision in the app.
- **Keep the View overlay as a popover and a sheet.** Two widgets the library already covers with one pane in two adapted states.
- **Keep the header beside the suite.** A second shell with no Material component behind it.

## Consequences
- An Android tablet held upright now gets the rail, as Material's rule says, instead of the bottom bar.
- Wide desktop windows lose the always-visible header search: searching is Browse, or Ctrl+K.
- Settings is always a navigation destination with no Back arrow at its top.
- Other screens (Library, Browse, Settings, Groups, the player) moved to pane scaffolds in issues of their own (ADRs 0047, 0048); the remaining components followed in ADRs 0049-0051.

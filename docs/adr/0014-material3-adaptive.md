# 0014: Layout follows Material 3 Adaptive, with Material's components

Status: accepted

## Context
The shell once chose its navigation by hand and every screen derived its own layout from dp breakpoints, with hand-drawn search fields, snackbars, tooltips and dialogs. Compose Multiplatform publishes Material 3 Adaptive: window size classes, a navigation suite, and list-detail and supporting-pane scaffolds.

## Decision
- Follow the library's own way: window classes for screens that fill the window, the pane's own width for content in a pane.
- Navigation is the navigation suite; there is no desktop header and no menu bar.
- The back stacks are the app's own state, shown by Navigation 3's `NavDisplay`, one stack per place of the suite ([docs/ui.md](../ui.md#destinations-and-navigation)). A list and detail that are two destinations are one Navigation 3 scene: Browse's sources and their pages use its own `BrowseSceneStrategy` over the shared list-detail layout, since the list belongs to the scene, not to a destination, and is a sheet below expanded; the list-detail layouts inside one destination (Library's sections, Settings' categories, a bookmark's items) stay `ListDetailPaneScaffold`, whose bar and selection belong to that destination.
- Use the canonical layouts (list-detail, supporting pane) where a screen fits one.
- Use Material's components over hand-made ones; where Material has none, the app has exactly one shared component.
- One pattern per concern across screens.
- The rules live in [docs/ui.md](../ui.md); a change to them is made there and in this record.

## Alternatives
- A hand-made navigation decision: ignores Material's tabletop and short-window rules.
- Navigation Compose's `NavHost` with typed routes: the back stack is the library's, not the app's, and Navigation 3 is the current Jetpack and Compose Multiplatform line.
- Window-class breakpoints everywhere: a narrow pane of a wide window still reads expanded.
- A Swing `MenuBar`: ignores the color scheme, shapes and type, and has no Android counterpart.
- Per-screen widgets: a second widget beside the one Material ships, drifting per screen.

## Consequences
- An Android tablet held upright gets the rail, as Material's rule says.
- Wide desktop windows have no always-visible header search.
- Medium windows show one pane in Settings and Library.
- New screens are checked against the `m3-compliance` skill.

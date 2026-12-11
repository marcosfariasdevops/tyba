# Adaptive layout and navigation

Sources used (all rendered and read): the m3.material.io pages for breakpoints (overview, compact, medium, expanded, large and extra-large), canonical layouts (overview, feed, list-detail, supporting pane), layout overview and parts of layout, grids and spacing, and the navigation bar, navigation rail and navigation drawer guidelines. Each rule cites the M3 page first and, where one exists, the developer.android.com page for the Compose API second. M3 calls window size classes "breakpoints" (renamed May 2026); the Compose API keeps `WindowSizeClass`. Rules with no M3 line (LAYOUT-01, -02, -10, -11, -18, NAV-02, NAV-10 to NAV-12) are API or Compose-only guidance; the M3 pages say nothing about them.

## Window size classes

### LAYOUT-01: Take breakpoints from `WindowSizeClass`, never from hand-written dp widths.

- Scope: `all`; window: `any`
- Level: `must`
- Check: `script` (adaptive.py)
- Source: https://developer.android.com/develop/ui/compose/layouts/adaptive/use-window-size-classes, "Use window size classes to make high‑level application layout decisions"

Flag comparisons of `maxWidth`, `LocalConfiguration.screenWidthDp` or `LocalWindowInfo` sizes against literals such as `600.dp`, `840.dp`, `1200.dp`. Use `windowSizeClass.isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_MEDIUM_LOWER_BOUND)` (and `_EXPANDED_`, `_LARGE_`, `_EXTRA_LARGE_` bounds) or `isHeightAtLeastBreakpoint(...)`.

### LAYOUT-02: Compute the size class with `currentWindowAdaptiveInfo().windowSizeClass`.

- Scope: `all`; window: `any`
- Level: `must`
- Check: `script` (adaptive.py)
- Source: https://developer.android.com/develop/ui/compose/layouts/adaptive/use-window-size-classes, "Compute the current WindowSizeClass using the currentWindowAdaptiveInfo() top‑level function"

### LAYOUT-03: Know the width breakpoints and use only the named bounds.

- Scope: `all`; window: `any`
- Level: `must`
- Check: `review`
- Source: https://m3.material.io/foundations/layout/applying-layout/window-size-classes, "Compact | Under 600dp"
- Source: https://m3.material.io/foundations/layout/applying-layout/window-size-classes, "Medium | 600–839dp"
- Source: https://m3.material.io/foundations/layout/applying-layout/window-size-classes, "Expanded | 840–1199dp"
- Source: https://m3.material.io/foundations/layout/applying-layout/window-size-classes, "Large | 1200–1599dp"
- Source: https://m3.material.io/foundations/layout/applying-layout/window-size-classes, "Extra-large | 1600dp+"
- Source: https://developer.android.com/develop/ui/compose/layouts/adaptive/use-window-size-classes, "Compact width | width < 600dp", "Medium width | 600dp ≤ width < 840dp", "Expanded width | 840dp ≤ width < 1200dp"

Reference only. Large is 1200dp to under 1600dp, extra-large is 1600dp and up.

### LAYOUT-04: Know the height breakpoints; treat compact height as "no two panes".

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/foundations/layout/applying-layout/window-size-classes, "On Android, compact, medium, and expanded breakpoints are also available for height. These can be used to adjust the layout when available vertical space is unusually small or large. However, since most layouts contain vertically scrolling content, it's rare that layouts need to adjust to available height."
- Source: https://developer.android.com/develop/ui/compose/layouts/adaptive/use-window-size-classes, "Compact height | height < 480dp", "two pane layouts are not practical"

Reference: medium height is 480dp to under 900dp, expanded height is 900dp and up. Width alone is enough for most apps; check height for landscape phones.

### LAYOUT-05: Pass `supportLargeAndXLargeWidth = true` when the UI differs at large or extra-large width.

- Scope: `desktop`; window: `large`, `extra-large`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/foundations/layout/applying-layout/large-extra-large, "Some products may not need large and extra-large breakpoints. Consider your platform’s conventions and users when making decisions on which breakpoints to design for."
- Source: https://m3.material.io/foundations/layout/applying-layout/large-extra-large, "These breakpoints are most useful for creating web experiences tailored to laptop and desktop devices."
- Source: https://developer.android.com/develop/ui/compose/layouts/adaptive/use-window-size-classes, "To support large and extra-large breakpoints, add the supportLargeAndXLargeWidth parameter set to true"

Without it the class tops out at expanded. Desktop windows are routinely wider than 1200dp.

### LAYOUT-06: Do not branch on device type (`isTablet`, `isDesktop`) for layout.

- Scope: `all`; window: `any`
- Level: `must`
- Check: `script` (adaptive.py)
- Source: https://m3.material.io/foundations/layout/applying-layout/window-size-classes, "Design for breakpoints instead of specific devices because: The amount of available window space is dynamic and changes based on user behavior, such as multi-window modes or unfolding a foldable device"
- Source: https://developer.android.com/develop/ui/compose/layouts/adaptive/use-window-size-classes, "Window size classes are not intended for isTablet‑type logic."

Decide from the window, not the platform: the window resizes at runtime on desktop and in multi-window.

### LAYOUT-07: Recompute layout when the size class changes; pass it down as state, do not cache it.

- Scope: `all`; window: `any`
- Level: `must`
- Check: `review`
- Source: https://m3.material.io/foundations/layout/applying-layout/compact, "A compact layout will need to transition dynamically to a medium or expanded layout when: A foldable device is unfolded ... A free-form window is resized"
- Source: https://developer.android.com/develop/ui/compose/layouts/adaptive/use-window-size-classes, "The window size class can change throughout the lifetime of your app."

Read it once near the root and pass it (or booleans derived from it) down: "passing window size classes down as state to nested composables".

### LAYOUT-08: Replace layout components per size class instead of stretching one layout.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/foundations/layout/applying-layout/window-size-classes, "When moving across breakpoints, decide which elements to reveal, divide, resize, reposition, or swap"
- Source: https://developer.android.com/develop/ui/compose/layouts/adaptive, "Instead of just stretching or shrinking UI elements in response to different window sizes, adaptive apps replace layout components and show or hide content."

### LAYOUT-09: Show one pane at compact and medium width, several panes at expanded width.

- Scope: `all`; window: `compact`, `medium`, `expanded`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/foundations/layout/applying-layout/window-size-classes, "Compact | 1 ... Medium | 1 (recommended) or 2 ... Expanded | 1 or 2 (recommended)"
- Source: https://developer.android.com/develop/ui/compose/layouts/adaptive, "On compact and medium window size classes, apps display a single pane"

M3 allows two panes at medium only for low-density content ("Limit use of two panes for content with lower information density, such as a settings screen"); a single pane stays the default there. Expanded and large: two panes recommended; extra-large: one to three panes.

## Canonical layouts and panes

### LAYOUT-10: Build list-detail with `ListDetailPaneScaffold` or `NavigableListDetailPaneScaffold`, not a hand-rolled Row or width check.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://developer.android.com/develop/ui/compose/layouts/adaptive/canonical-layouts, "ListDetailPaneScaffold is a high-level composable that simplifies the implementation of list-detail layouts. It automatically handles pane logic based on window size classes"

Needs `androidx.compose.material3.adaptive:adaptive`, `adaptive-layout` and `adaptive-navigation`.

### LAYOUT-11: Prefer `NavigableListDetailPaneScaffold` for pane navigation and back handling.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://developer.android.com/develop/ui/compose/layouts/adaptive/list-detail, "It wraps ListDetailPaneScaffold and adds built-in navigation and predictive back animations."

Create the state with `rememberListDetailPaneScaffoldNavigator<T>()` (T `Parcelable` or otherwise saveable) and move with `navigator.navigateTo(ListDetailPaneScaffoldRole.Detail, item)`. Wrap pane content in `AnimatedPane`.

### LAYOUT-12: List-detail shows list and detail together at expanded width and one at a time below it.

- Scope: `all`; window: `compact`, `medium`, `expanded`
- Level: `must`
- Check: `review`
- Source: https://m3.material.io/foundations/layout/canonical-layouts/list-detail, "Medium (600-839) | 1 (recommended) or 2 panes"
- Source: https://m3.material.io/foundations/layout/canonical-layouts/list-detail, "Expanded (840+) | 2 panes"
- Source: https://developer.android.com/develop/ui/compose/layouts/adaptive/canonical-layouts, "Medium- and compact-width displays show either the list or the detail, depending on user interaction with the app."

In the single-pane case back from the detail returns to the list. Keep the default `PopUntilScaffoldValueChange` back behavior unless there is a reason: "Default and recommended in most cases".

M3 differs from the Android page for medium: a single pane is recommended, but two panes are allowed ("Use a two-pane layout to browse collections and switch between items quickly"); with two panes at medium use a navigation bar or modal rail to keep horizontal space. Compact is always one pane ("Only one view is visible at a time, either list or detail").

### LAYOUT-13: List-detail keeps the selection when the size class changes.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/foundations/layout/canonical-layouts/list-detail, "A single-pane layout shows a list view, while a two-pane layout shows placeholder content in the detail pane."
- Source: https://m3.material.io/foundations/layout/canonical-layouts/list-detail, "When switching from a single- to two-pane layout, both panes should be shown and the selected item’s details are visible."
- Source: https://developer.android.com/develop/ui/compose/layouts/adaptive/canonical-layouts, "the list and detail are shown together, and the list indicates that the item corresponding to the content in the detail pane is selected"

A list-only compact window that widens shows "a placeholder detail pane". Hoist the selected item so it survives the change.

Going from two panes to one, show the detail pane for the selected item with an app bar, unless the product supports multi-select; return to the view that was shown before ("Consistency is key"). Keep scroll position and read state when moving between details.

### LAYOUT-14: Use supporting pane only when the second pane means nothing without the main content; otherwise use list-detail.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/foundations/layout/canonical-layouts/supporting-pane, "Use the supporting pane layout when the secondary content is only meaningful in relation to the primary content. For content with a parent-child relationship, use a list-detail layout instead."
- Source: https://developer.android.com/develop/ui/compose/layouts/adaptive/canonical-layouts, "Secondary pane content is meaningful only in relation to the primary content"

Implement with `SupportingPaneScaffold` or `NavigableSupportingPaneScaffold` and `rememberSupportingPaneScaffoldNavigator()`.

### LAYOUT-15: Place the supporting pane below the main pane at compact and medium width, beside it at fixed 360dp at expanded width.

- Scope: `all`; window: `compact`, `medium`, `expanded`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/foundations/layout/canonical-layouts/supporting-pane, "Supporting pane placement | Pane width | Breakpoint: Below | Flexible | Compact or Medium; Leading or trailing | Fixed (360 dp) | Expanded"
- Source: https://m3.material.io/foundations/layout/canonical-layouts/overview, "Primary display area: Contains the main content and occupies the majority of the window (typically about two-thirds)"
- Source: https://developer.android.com/develop/ui/compose/layouts/adaptive/canonical-layouts, "For expanded width, give 70% of the space to the main content, 30% to the supporting content."

Compact: "place the supporting content below the main content or inside a bottom sheet". Medium: "split the display space equally".

Value corrected: M3 puts the supporting pane below the focus pane at medium too (the Android page splits medium equally) and fixes its width at 360dp at expanded (the Android page says 70% / 30%). At compact a bottom sheet is a good container for the supporting content.

### LAYOUT-16: Build feeds as a grid whose column count follows the available width.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/foundations/layout/canonical-layouts/feed, "Feeds support displays of almost any size as grids can adapt from single to multi-column."
- Source: https://m3.material.io/foundations/layout/canonical-layouts/feed, "Compact: A feed layout should stack vertically, like a list of cards with individual items filling the width of the pane."
- Source: https://developer.android.com/develop/ui/compose/layouts/adaptive/canonical-layouts, "GridCells.Adaptive(minSize = 180.dp) creates a grid where each column is at least 180.dp wide."

Use `LazyVerticalGrid` with `GridCells.Adaptive(minSize = ...)` instead of a fixed `GridCells.Fixed(n)` chosen per device. Full-width headers use `maxLineSpan`. The 180.dp is the docs' example, not a mandated value.

Compact is one column of full-width cards; medium adds columns; expanded and up usually add more ("The number of columns should usually increase at expanded breakpoints"). Items reflow when the space changes (rotation, unfolding, multi-window).

### LAYOUT-17: Separate panes with spacers or a distinct container, not gutters or ad-hoc dividers.

- Scope: `all`; window: `medium`, `expanded`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/foundations/layout/understanding-layout/overview, "Spacer : The space between two panes on a foldable device"
- Source: https://m3.material.io/foundations/layout/applying-layout/large-extra-large, "A spacer is the space between two panes. If panes can be resized, the spacer contains a drag handle."
- Source: https://developer.android.com/codelabs/adaptive-material-guidance, "Spacers are similar to gutters, but separate panes."

Panes are "a grouping within the body region". `ListDetailPaneScaffold` provides the spacing through `PaneScaffoldDirective`; avoid overriding it with hand-set paddings. The codelab does not give a spacer dp value, so none is checked here.

The spacer value is 24dp at medium, expanded, large and extra-large (LAYOUT-20). M3 also groups panes implicitly (shared background, close spacing) or explicitly (distinct colour or outline): "In multiple-pane layouts, use color to show emphasis and close spacing to group related content".

### LAYOUT-18: Use `ThreePaneScaffoldNavigator` state, not a separate `BackHandler`, for pane back navigation when using the scaffolds.

- Scope: `android`; window: `compact`, `medium`
- Level: `should`
- Check: `review`
- Source: https://developer.android.com/develop/ui/compose/layouts/adaptive/list-detail, "navigator.navigateBack(backNavigationBehavior = BackNavigationBehavior.PopUntilScaffoldValueChange)"

Opt in to predictive back with `android:enableOnBackInvokedCallback="true"` below API 36.

## Margins, spacers and pane sizes

### LAYOUT-19: Use 16dp window margins at compact width and 24dp at medium and larger.

- Scope: `all`; window: `compact`, `medium`, `expanded`, `large`, `extra-large`
- Level: `must`
- Check: `review`
- Source: https://m3.material.io/foundations/layout/applying-layout/compact, "Margins are 16dp from the leading and trailing edge of the window."
- Source: https://m3.material.io/foundations/layout/applying-layout/medium, "Medium layouts have margins of 24dp."
- Source: https://m3.material.io/foundations/layout/applying-layout/expanded, "Expanded layouts have a leading and trailing margin of 24dp."
- Source: https://m3.material.io/foundations/layout/applying-layout/large-extra-large, "Large and extra-large layouts have a leading and trailing margin of 24dp."

Margin means "The space between the edge of the screen and any elements inside of it" (layout overview). Feed it from the size class, not a fixed `16.dp` at every width.

### LAYOUT-20: Use a 24dp spacer between panes at medium, expanded, large and extra-large.

- Scope: `all`; window: `medium`, `expanded`, `large`, `extra-large`
- Level: `must`
- Check: `review`
- Source: https://m3.material.io/foundations/layout/applying-layout/medium, "The spacer between panes is also 24dp."
- Source: https://m3.material.io/foundations/layout/applying-layout/expanded, "The spacer between panes is 24dp."
- Source: https://m3.material.io/foundations/layout/applying-layout/large-extra-large, "The spacer between panes is 24dp."

Compact has one pane, so no spacer. If panes can be resized the spacer holds a drag handle.

### LAYOUT-21: Use two panes at medium only for low-density content, each 50% wide, with no custom widths.

- Scope: `all`; window: `medium`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/foundations/layout/applying-layout/medium, "Each pane in a two-pane layout should take up 50% of the window width. Avoid setting custom widths."
- Source: https://m3.material.io/foundations/layout/applying-layout/window-size-classes, "Don’t use two panes in medium layouts with high information density, as it can reduce usability."

A drag handle may expand or collapse a pane to 100% of the window width. With navigation in a two-pane medium layout use a navigation bar "This allows the panes to fully use the available window width."

### LAYOUT-22: At expanded width give a fixed pane 360dp by default; a split layout uses two flexible panes with a visually centred spacer.

- Scope: `all`; window: `expanded`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/foundations/layout/applying-layout/expanded, "When using a fixed-and-flexible layout, the fixed pane should have a width of 360dp by default."
- Source: https://m3.material.io/foundations/layout/applying-layout/expanded, "A split-pane layout uses two flexible panes and visually centers the spacer by default."

A single pane is still allowed for information-dense content such as video: "reserve single-pane layouts for information-dense content".

### LAYOUT-23: At large and extra-large width give a fixed pane 412dp, use at most three panes, and make the third a standard side sheet.

- Scope: `all`; window: `large`, `extra-large`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/foundations/layout/applying-layout/large-extra-large, "When using a fixed-and-flexible layout, the fixed pane should have a width of 412dp by default."
- Source: https://m3.material.io/foundations/layout/applying-layout/large-extra-large, "The extra-large breakpoint supports using a standard side sheet as a third pane. ... Don't use more than three panes."

Side sheets have a default maximum width of 400dp. In a split layout the spacer stays visually centred even with an expanded rail ("navigation components shrink the leading pane"). Single-pane layouts only for dense content or media.

### LAYOUT-24: Put all content in a pane and use one to three panes.

- Scope: `all`; window: `any`
- Level: `must`
- Check: `review`
- Source: https://m3.material.io/foundations/layout/understanding-layout/parts-of-layout, "All content must be in a pane. A layout can contain 1–3 panes of various widths"

Pane count by breakpoint: compact 1; medium 1 (recommended) or 2; expanded 1 or 2 (recommended); large 1 or 2 (recommended); extra-large 1 to 3 (recommended).

### LAYOUT-25: Adjust margins and type to keep text lines at 40 to 60 characters at every breakpoint.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/foundations/layout/applying-layout/window-size-classes, "Across all breakpoints, adjust margins and type styles to keep text between 40–60 characters per line."
- Source: https://m3.material.io/foundations/layout/applying-layout/large-extra-large, "Pay attention to typographic elements such as line length to ensure readability on large and extra-large layouts."

### LAYOUT-26: List-detail shows a back button only in single-pane layouts and a selected state only in the list of a two-pane layout.

- Scope: `all`; window: `compact`, `medium`, `expanded`
- Level: `must`
- Check: `review`
- Source: https://m3.material.io/foundations/layout/canonical-layouts/list-detail, "Back button: Appears in detail view only for single-pane layouts"
- Source: https://m3.material.io/foundations/layout/canonical-layouts/list-detail, "Selected state: Appears only in list view for two-pane layouts"

### LAYOUT-27: Swap a component across breakpoints only for a functionally equivalent one that serves an ergonomic purpose.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/foundations/layout/applying-layout/window-size-classes, "Don’t arbitrarily swap components that aren’t functionally equivalent, such as swapping a button with a menu"

Allowed: navigation bar to navigation rail, collapsed rail to expanded rail, basic or full-screen dialog to basic dialog, bottom sheet to menu. "Don’t swap a button for a chip."

### LAYOUT-28: Keep key interactions out of the top 25% of a tablet screen and away from the bottom edge.

- Scope: `all`; window: `medium`, `expanded`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/foundations/layout/applying-layout/medium, "For horizontal tablets and unfolded foldables, the top 25% of the screen is likely out of reach, unless the grip is adjusted. ... limit the amount of interactions that are placed in the upper 25% of the screen."

Also: "Avoid placing essential interactive elements too close to the bottom edge of the screen."

## Navigation components

### NAV-01: Pick the primary navigation component from the window size class; do not use one bottom bar at every size.

- Scope: `all`; window: `any`
- Level: `must`
- Check: `review`
- Source: https://m3.material.io/foundations/layout/applying-layout/window-size-classes, "Different components are recommended for performing the same function across the five layouts."
- Source: https://developer.android.com/design/ui/mobile/guides/layout-and-content/layout-and-nav-patterns, "Use the right layout for the window size class. Avoid using the same bottom navigation bar across sizes."

M3 table: compact navigation bar or modal expanded rail; medium navigation bar or modal expanded rail (the medium page also allows a collapsed rail); expanded, large and extra-large modal or standard expanded rail.

### NAV-02: Use `NavigationSuiteScaffold` for the top-level destinations.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `script` (adaptive.py)
- Source: https://developer.android.com/develop/ui/compose/layouts/adaptive/build-adaptive-navigation, "NavigationSuiteScaffold simplifies switching between navigation UIs by displaying the appropriate navigation UI composable based on WindowSizeClass."

Dependency: `androidx.compose.material3:material3-adaptive-navigation-suite`. Define the destinations once in `navigationSuiteItems`; they are "used across navigation bars, rails, and drawers".

### NAV-03: Use a navigation bar at compact size.

- Scope: `all`; window: `compact`
- Level: `must`
- Check: `review`
- Source: https://m3.material.io/components/navigation-bar/guidelines, "Compact : For narrow windows, use a navigation bar or modal navigation rail."
- Source: https://m3.material.io/components/navigation-rail/guidelines, "Compact windows should always use a navigation bar."
- Source: https://developer.android.com/develop/ui/compose/layouts/adaptive/build-adaptive-navigation, "Navigation bar if the width or height is compact or if the device is in tabletop posture"

The two M3 pages differ slightly: the bar page and the breakpoints table allow a modal expanded rail at compact; the rail page says a standard rail must not be used at compact. A navigation bar is always valid.

### NAV-04: Use a navigation rail at medium and larger sizes; a navigation bar is also allowed at medium.

- Scope: `all`; window: `medium`, `expanded`, `large`, `extra-large`
- Level: `must`
- Check: `review`
- Source: https://m3.material.io/components/navigation-rail/guidelines, "Only use navigation rails for medium breakpoints and larger. Don’t use a navigation bar."
- Source: https://m3.material.io/components/navigation-bar/guidelines, "Only use navigation bars for compact and medium breakpoints."
- Source: https://m3.material.io/foundations/layout/applying-layout/expanded, "Use a navigation rail ... either collapsed or expanded."
- Source: https://developer.android.com/develop/ui/compose/layouts/adaptive/build-adaptive-navigation, "Navigation rail for everything else"

Do not show a bottom `NavigationBar` on large screens: "Don't: Use a bottom navigation bar on large screen sizes." (layout-and-nav-patterns). At medium, "can use the nav rail or horizontal navigation items".

Value corrected: M3 allows a navigation bar at medium (bar page: "Medium : Use a navigation bar or navigation rail. Decide based on whether horizontal or vertical space is more important"; rail page: rail "especially if prioritizing persistent vertical navigation"; breakpoints medium page: rail for single-pane layouts, bar for two-pane layouts). At expanded and larger the rail is required: "Don’t use navigation bars for desktop layouts. Instead, use a navigation rail or tabs." Never show a rail and a bar at once.

### NAV-05: Keep a navigation bar to three to five destinations of equal importance.

- Scope: `all`; window: `compact`
- Level: `must`
- Check: `script` (adaptive.py)
- Source: https://m3.material.io/components/navigation-bar/guidelines, "Navigation bars provide access to three to five destinations."
- Source: https://m3.material.io/components/navigation-bar/guidelines, "Don’t use a navigation bar for fewer than three destinations. Instead, use tabs."
- Source: https://developer.android.com/develop/ui/compose/components/navigation-bar, "Three to five destinations of equal importance"

Count the `NavigationBarItem` or `item(...)` calls in a destinations list. More than five belongs in a drawer or a modal wide rail.

### NAV-06: Keep a navigation rail to three to seven top-level destinations.

- Scope: `all`; window: `medium`, `expanded`, `large`, `extra-large`
- Level: `should`
- Check: `script` (adaptive.py)
- Source: https://m3.material.io/components/navigation-rail/guidelines, "The collapsed nav rail runs along the leading edge of the window, and should contain 3–7 navigation items."
- Source: https://m3.material.io/components/navigation-rail/guidelines, "If there are more than five destinations, consider using a modal expanded nav rail instead."
- Source: https://developer.android.com/develop/ui/compose/components/navigation-rail, "Three to seven main destinations"

Beyond four with `WideNavigationRail`: "consider using a modal expanded navigation rail".

### NAV-07: Use an expanded or permanent drawer, or a `WideNavigationRail`, at expanded width only when the content is one large pane or there are many destinations; set it through `layoutType`.

- Scope: `all`; window: `expanded`, `large`, `extra-large`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/navigation-drawer/guidelines, "Standard navigation drawers for expanded, large and extra-large breakpoints"
- Source: https://m3.material.io/components/navigation-drawer/guidelines, "The navigation drawer is no longer recommended in the Material 3 Expressive update. ... use an expanded navigation rail"
- Source: https://m3.material.io/foundations/layout/applying-layout/large-extra-large, "An expanded navigation rail is best suited for extra-large windows, where there's still plenty of room for content."
- Source: https://developer.android.com/develop/ui/compose/layouts/adaptive/build-adaptive-navigation, "if your app shows a single large pane of content for a feed, the app could use a permanent navigation drawer for expanded windows"

Override with `NavigationSuiteScaffold(layoutType = ...)`, falling back to `NavigationSuiteScaffoldDefaults.calculateFromAdaptiveInfo(adaptiveInfo)`. `WideNavigationRail` and `ModalWideNavigationRail` (collapsed and expanded states) are the Material 3 Expressive rail; its menu button "must announce the expanded or collapsed state of the rail for accessibility" (navigation-rail page).

M3 now steers drawers to the expanded rail (standard or modal); a standard drawer remains valid for pre-Expressive apps. In single-pane expanded layouts a standard drawer or expanded rail beside the content is fine; in split-pane layouts the rail shrinks the leading pane, not the spacer.

### NAV-08: Use `ModalNavigationDrawer` for the many-destination case at compact size, not a permanent drawer.

- Scope: `all`; window: `compact`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/navigation-drawer/guidelines, "Use modal navigation drawers in compact breakpoints. Or swap the drawer for a navigation bar."
- Source: https://m3.material.io/components/navigation-drawer/guidelines, "In medium and compact breakpoints, use modal drawers instead."
- Source: https://developer.android.com/design/ui/mobile/guides/layout-and-content/layout-and-nav-patterns, "The navigation bar and modal navigation drawer are used as primary navigation patterns"

Also: "Although the navigation drawer can hold more than five navigation destinations, the pattern isn't as ideal as the navigation bar."

M3 prefers the modal expanded navigation rail over a modal drawer (see NAV-21). Never combine a drawer with a navigation bar: "Avoid using two navigation components on the same screen".

### NAV-09: Put a FAB for the main action in the rail at larger sizes and pin it with `Scaffold`.

- Scope: `all`; window: `medium`, `expanded`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/navigation-rail/guidelines, "The container of the navigation rail is ideal for anchoring the FAB to the top of a screen, placing the app’s key action above navigation destinations."
- Source: https://m3.material.io/components/navigation-rail/guidelines, "Avoid placing the FAB below navigation items"
- Source: https://developer.android.com/design/ui/mobile/guides/layout-and-content/layout-and-nav-patterns, "Provide only one action at a time at this level."

The codelab lists "moving a FAB to the nav rail" as a repositioning example when the bar becomes a rail.

In the rail the FAB rests at elevation level 0 and becomes an extended FAB when the rail expands. At compact the FAB sits above the bar, right-aligned, and must not cover it (NAV-15).

### NAV-13: Give every navigation bar item an icon and a one-to-two-word label; do not wrap, truncate or shrink it.

- Scope: `all`; window: `compact`, `medium`
- Level: `must`
- Check: `review`
- Source: https://m3.material.io/components/navigation-bar/guidelines, "All navigation items require a label text. It should be 1-2 words."
- Source: https://m3.material.io/components/navigation-bar/guidelines, "Don’t remove the labels from navigation items"

Also "Don’t wrap or truncate text" and "Don’t shrink longer text to fit on a single line".

### NAV-14: Use vertical bar items at compact width and horizontal items at medium width.

- Scope: `all`; window: `compact`, `medium`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/navigation-bar/guidelines, "Vertical navigation items work best in compact windows. Horizontal items work best in medium windows."

Horizontal items stay centred with the same padding at each breakpoint. The bar container spans 100% of the window width and sits at the bottom.

### NAV-15: Keep the navigation bar at the bottom, never permanently covered; put the FAB above it, right-aligned.

- Scope: `all`; window: `compact`, `medium`
- Level: `must`
- Check: `review`
- Source: https://m3.material.io/components/navigation-bar/guidelines, "Navigation bars can be temporarily covered by dialogs, bottom sheets, navigation drawers, the on-screen keyboard, or other elements needed to complete a flow. They should not be permanently obstructed on any screen."
- Source: https://m3.material.io/components/navigation-bar/guidelines, "Don’t cover the navigation bar with a FAB"

### NAV-16: Do not swipe between navigation bar destinations; re-selecting the active one scrolls to the top.

- Scope: `all`; window: `compact`, `medium`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/navigation-bar/guidelines, "Swiping across the screen does not navigate between destinations, and is not supported by the navigation bar."
- Source: https://m3.material.io/components/navigation-bar/guidelines, "Re-selecting the currently active destination should reset the scroll position to the top of the page."

The bar may hide on scroll down, but "Don’t hide the navigation bar on scroll when a screen reader is active." Destinations have fixed positions and do not scroll. Choose per product whether a destination preserves or resets its state.

### NAV-17: Mark only the active destination: filled icon, active indicator, 3:1 contrast.

- Scope: `all`; window: `compact`, `medium`, `expanded`, `large`, `extra-large`
- Level: `must`
- Check: `review`
- Source: https://m3.material.io/components/navigation-bar/guidelines, "Active and inactive icons must have a minimum 3:1 contrast ratio with the container."
- Source: https://m3.material.io/components/navigation-bar/guidelines, "Don’t use the active indicator for more than one destination at a time"
- Source: https://m3.material.io/components/navigation-rail/guidelines, "When a destination is selected, the icon fills and changes color. An active indicator appears behind the icon."

If an icon has no filled version, increase its weight (semibold). Applies to bar, rail and drawer.

### NAV-18: Run the navigation rail vertically on the leading edge, outside the panes, and never together with a navigation bar.

- Scope: `all`; window: `medium`, `expanded`, `large`, `extra-large`
- Level: `must`
- Check: `review`
- Source: https://m3.material.io/components/navigation-rail/guidelines, "The navigation rail should always run vertically along the side of a layout. Don’t make it horizontal."
- Source: https://m3.material.io/components/navigation-rail/guidelines, "In adaptive layouts, the navigation rail should be placed outside any panes, always along the leading edge of the window. Don’t place it within body content."
- Source: https://m3.material.io/components/navigation-rail/guidelines, "Never use the navigation rail and navigation bar simultaneously."

Leading edge is the right side in RTL languages. Rail destinations stay fixed when content scrolls vertically; for horizontally scrolling content add a divider or level 1 elevation.

### NAV-19: Offer a collapsed rail that expands from a menu button; the collapsed rail is never hidden.

- Scope: `all`; window: `medium`, `expanded`, `large`, `extra-large`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/navigation-rail/guidelines, "The expanded navigation rail can be standard or modal, and should always open from a menu icon."
- Source: https://m3.material.io/components/navigation-rail/guidelines, "The collapsed navigation rail should not be hidden."

When expanded the menu icon must change to show it can collapse, the FAB becomes an extended FAB, and page content adjusts. The expanded rail may be hidden in immersive experiences; the menu icon stays reachable. The rail may be hidden on secondary destinations "as long as the primary destination can still be accessed using a back button".

### NAV-20: Use a standard expanded rail beside content in large windows; use a modal one for dense layouts or many destinations.

- Scope: `all`; window: `expanded`, `large`, `extra-large`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/navigation-rail/guidelines, "The standard configuration is placed beside body content. It’s best for larger windows with lots of available space."
- Source: https://m3.material.io/components/navigation-rail/guidelines, "Use the modal configuration for: Information dense layouts where space is limited; Products with many navigation items"

Large and extra-large: "Use a navigation rail, either collapsed or expanded, depending on the amount of content". Expanded is best at extra-large; collapse it when space is needed or deep in the hierarchy. Standard expanded rails suit secondary destinations of lower priority. Predictive back applies only to the modal expanded rail.

### NAV-21: Use a modal drawer or modal expanded rail at compact and medium; a standard one at expanded and larger.

- Scope: `all`; window: `compact`, `medium`, `expanded`, `large`, `extra-large`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/navigation-drawer/guidelines, "Modal navigation drawers use a scrim to block interaction with the rest of an app’s content, and don’t affect the screen’s layout grid."
- Source: https://m3.material.io/components/navigation-drawer/guidelines, "Modal drawers can be dismissed by: Selecting a drawer item; Tapping the scrim; Swiping toward the drawer’s anchoring edge"

A modal drawer is "always opened by an action outside of the drawer, such as clicking a navigation menu icon". Permanently visible standard drawers "can’t be closed or dismissed by the user"; dismissible standard drawers need a visible menu icon. The drawer opens from the start edge. Drawer rules: no dividers between single destinations, icons on all destinations or none, labels not wrapped or shrunk, scrolls independently of the body.

### NAV-22: Use one primary navigation component per screen.

- Scope: `all`; window: `any`
- Level: `must`
- Check: `review`
- Source: https://m3.material.io/components/navigation-drawer/guidelines, "Avoid using a navigation drawer with other primary navigation components, such as a navigation bar."
- Source: https://m3.material.io/components/navigation-drawer/guidelines, "Avoid using two navigation components on the same screen"

Exception: a modal drawer may be used with a rail "as long as the drawer offers enough visual separation between levels of the navigation hierarchy".

### NAV-23: Give each rail item a one-word label; do not truncate or shrink it; align items top or centre, with menu and FAB on top.

- Scope: `all`; window: `medium`, `expanded`, `large`, `extra-large`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/navigation-rail/guidelines, "All navigation items require a one word label text."
- Source: https://m3.material.io/components/navigation-rail/guidelines, "Navigation rail items can be aligned as a group to the top or center of a layout. On tablets, use center alignment to make it easier to reach items."

Where a long label cannot be avoided, break it over two lines. Do not use a logo as the menu button.

### NAV-24: Use tabs, not the rail, for sorting, filtering and secondary navigation inside a pane.

- Scope: `all`; window: `expanded`, `large`, `extra-large`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/foundations/layout/applying-layout/expanded, "For sorting, filtering, or secondary navigation, use tabs or other components directly in the pane."

## Top app bars

### NAV-10: Choose the top app bar type by how much navigation and actions the screen has.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://developer.android.com/develop/ui/compose/components/app-bars, "Small: For screens that don't require a lot of navigation or actions."

Medium is "a moderate amount", large is "a lot". Prefer the flexible variants: "The medium flexible and large flexible app bars are recommended over the medium and large app bars."

### NAV-11: Pass app bars to `Scaffold` and wire `scrollBehavior` with `nestedScroll`.

- Scope: `all`; window: `any`
- Level: `must`
- Check: `review`
- Source: https://developer.android.com/develop/ui/compose/components/app-bars, "App bars are generally passed to the Scaffold composable, which has specific parameters to receive them."

Pair `Modifier.nestedScroll(scrollBehavior.nestedScrollConnection)` on the `Scaffold` with `scrollBehavior = scrollBehavior`. Use `exitUntilCollapsedScrollBehavior` for medium and large bars, `pinnedScrollBehavior` for a fixed bar.

### NAV-12: Make the top app bar's presence a function of the size class, not of the platform.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://developer.android.com/develop/ui/compose/layouts/adaptive/use-window-size-classes, "Decide whether to show the top app bar based on window size class."

The docs example hides it with `windowSizeClass.isHeightAtLeastBreakpoint(WindowSizeClass.HEIGHT_DP_MEDIUM_LOWER_BOUND)` false, that is at compact height.

# Desktop rules

Prefix `DESK-`. Sources: Compose Multiplatform desktop pages on kotlinlang.org (`compose-desktop-*`), the drag and drop page, the Android-only components page, Android Compose tooltip, text selection and keyboard pages.
Not found in a readable source and therefore not turned into rules: a desktop-specific density value for Material components, and `Modifier.pointerHoverIcon` usage guidance beyond the API listing.

## Context menus and text selection

### DESK-01: Add a context menu (secondary click) to list items, files and other objects that have actions, with `ContextMenuArea`.

- Scope: `desktop`; window: `any`
- Level: `should`
- Check: `script` (platform.py)
- Source: https://kotlinlang.org/docs/multiplatform/compose-desktop-context-menus.html, "Use `ContextMenuArea` to define a container where the right mouse click will trigger the appearance of a context menu."

`ContextMenuArea(items = { listOf(ContextMenuItem("Label") { ... }) }) { ... }`. Every action in the menu must also be reachable without a pointer (DESK-12, A11Y-23).

### DESK-02: Wrap read-only text that users may copy in `SelectionContainer`.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://developer.android.com/develop/ui/compose/text/user-interactions, "By default, composables aren't selectable, which means that users can't select and copy text from your app."

Desktop users expect to select titles, paths, error messages and IDs. Use `DisableSelection` for the parts that must not be selected, such as buttons inside the container.

### DESK-03: Wrap `Text` in `SelectionContainer` to get the copy item in its context menu.

- Scope: `desktop`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://kotlinlang.org/docs/multiplatform/compose-desktop-context-menus.html, "To enable a context menu for a `Text` component, make the text selectable by wrapping it in a `SelectionContainer`."

### DESK-04: Add custom items to a text menu with `ContextMenuDataProvider`; do not replace the default text menu without reason.

- Scope: `desktop`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://kotlinlang.org/docs/multiplatform/compose-desktop-context-menus.html, "specify new items via `ContextMenuItem` and add them to the hierarchy of context menu items via `ContextMenuDataProvider`"

`TextField` already has copy, cut, paste and select all.

### DESK-05: Theme the context menu yourself: provide `LocalContextMenuRepresentation` for dark and light.

- Scope: `desktop`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://kotlinlang.org/docs/multiplatform/compose-desktop-context-menus.html, "are not applied to context menu colors automatically."

Provide `DarkDefaultContextMenuRepresentation` or `LightDefaultContextMenuRepresentation`, or a custom one, matching `MaterialTheme`.

## Tooltips

### DESK-06: Give every icon-only button a tooltip that shows on hover.

- Scope: `desktop`; window: `any`
- Level: `should`
- Check: `script` (platform.py)
- Source: https://developer.android.com/develop/ui/compose/components/tooltip, "Use `PlainTooltip` to describe elements or actions of icon buttons."

Use M3 `TooltipBox(positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(), tooltip = { PlainTooltip { Text(...) } }, state = rememberTooltipState())`. The page says hovering with a cursor shows it; long-press does it on touch. The tooltip text should equal the button's `contentDescription` (A11Y-13).

### DESK-07: Use `TooltipArea` when `TooltipBox` is not available in the target.

- Scope: `desktop`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://kotlinlang.org/docs/multiplatform/compose-desktop-tooltips.html, "You can add a tooltip to any component using the `TooltipArea` composable."

Parameters: `tooltip`, `tooltipPlacement`, `delayMillis` ("The default value is 500 ms."). The example needs `@OptIn(ExperimentalFoundationApi::class)`. Do not mix both APIs in one codebase without a reason.

### DESK-08: Keep tooltips short and non-interactive; use a `RichTooltip` only when an action is needed.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://developer.android.com/develop/ui/compose/components/tooltip, "Plain tooltips: Describe elements or actions of icon buttons."

## Pointer: hover, cursor, mouse buttons

### DESK-09: Show hover feedback on every clickable element; use `clickable` or `hoverable` with an `InteractionSource`, not nothing.

- Scope: `desktop`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://kotlinlang.org/docs/multiplatform/compose-desktop-mouse-events.html, ".onPointerEvent(PointerEventType.Enter) { active = true }"

Material components already draw hover state. For custom surfaces, observe `collectIsHoveredAsState()` or `PointerEventType.Enter` / `Exit` and change the surface. Hover must never be the only way to reveal an action (see DESK-10).

### DESK-10: Do not hide required actions behind hover only; touch and keyboard users cannot hover.

- Scope: `all`; window: `any`
- Level: `must`
- Check: `review`
- Source: https://www.w3.org/TR/WCAG22/, "All functionality of the content is operable through a keyboard interface."

Show row actions on focus as well as hover, or keep them visible.

### DESK-11: Set the pointer icon on non-standard interactive areas with `Modifier.pointerHoverIcon(PointerIcon.Hand)`.

- Scope: `desktop`; window: `any`
- Level: `should`
- Check: `script` (platform.py)
- Source: https://developer.android.com/reference/kotlin/androidx/compose/ui/input/pointer/package-summary, "Modifier that lets a developer define a pointer icon to display when the cursor is hovered over the element."

The package summary lists the modifier as common code (`Cmn`). Use Hand for links and custom clickable surfaces; Text for editable text.

### DESK-12: Use `combinedClickable` for primary click, double click and long click; use `Modifier.onClick` with `PointerMatcher.mouse(PointerButton.Secondary)` only for other buttons.

- Scope: `desktop`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://kotlinlang.org/docs/multiplatform/compose-desktop-mouse-events.html, "The `combinedClickable` modifier supports only the primary button (left mouse button) and touch events."

`Modifier.onClick` is desktop only and experimental: it "doesn't handle accessibility `click` events out of the box", has no indication or semantics and does not react to Enter. If you use it, add the keyboard and semantics path yourself (A11Y-16, A11Y-23).

### DESK-13: Prefer stable `Modifier.pointerInput` in common code; use experimental `onPointerEvent` only on desktop code and with an opt-in.

- Scope: `desktop`; window: `any`
- Level: `should`
- Check: `script` (platform.py)
- Source: https://kotlinlang.org/docs/multiplatform/compose-desktop-mouse-events.html, "The `onPointerEvent` modifier is Experimental. Opt-in is required (see details below), and you should use it only for evaluation purposes. For a Stable API, see `Modifier.pointerInput`."

Flag `onPointerEvent` in `commonMain`, and without `@OptIn(ExperimentalComposeUiApi::class)`.

## Scrolling

### DESK-14: Attach a visible scrollbar to every long scrolling list or panel on desktop.

- Scope: `desktop`; window: `any`
- Level: `should`
- Check: `script` (platform.py)
- Source: https://kotlinlang.org/docs/multiplatform/compose-desktop-scrollbars.html, "the scrollbar and scrollable components share a common state to synchronize with each other."

`VerticalScrollbar(modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight(), adapter = rememberScrollbarAdapter(state))`, with the same `ScrollState` or `LazyListState` as the scroller. Leave end padding on the content so the bar does not cover it (the page's example uses `padding(end = 12.dp)`).

The check counts only a screen's or pane's primary vertical scroll (`LazyColumn`, `LazyVerticalGrid`, `LazyVerticalStaggeredGrid`, `verticalScroll`). It skips horizontal scrolls, scrolls inside a dialog, bottom sheet or menu (a project wrapper or a helper only they call counts too), and a scroll with a `why:` comment on its line or in the comment block above it, for a bar that would be wrong, such as a panel over video.

### DESK-15: Support the mouse wheel, touchpad and Shift+wheel for horizontal scrolling; do not rely on drag-to-scroll.

- Scope: `desktop`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://kotlinlang.org/docs/multiplatform/compose-desktop-scrollbars.html, "side-click the wheel or hold down Shift."

The page also says touchscreen and touchpad scrolling is currently handled as mouse events (CMP-1609, CMP-1610), so pinch-to-zoom is not available there.

## Keyboard

### DESK-16: Define shortcuts with `onPreviewKeyEvent`, not `onKeyEvent`, and return `true` only when the event is handled.

- Scope: `desktop`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://kotlinlang.org/docs/multiplatform/compose-desktop-keyboard.html, "With the `onKeyEvent` modifier, you can handle an individual keystroke, while `onPreviewKeyEvent` is preferable for defining shortcuts."

Check `it.type == KeyEventType.KeyDown` (or `KeyUp`) so one keystroke does not fire twice, and check the modifier keys exactly (`isCtrlPressed`, `isShiftPressed`, ...) as the Android page advises.

### DESK-17: Put app-wide shortcuts on the window (`Window(onPreviewKeyEvent = ...)`), and Escape on dialogs.

- Scope: `desktop`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://kotlinlang.org/docs/multiplatform/compose-desktop-keyboard.html, "Typically, `onPreviewKeyEvent` is preferred for intercepting events, as it allows implementing even screen-wide keyboard shortcuts."

`onPreviewKeyEvent` and `onKeyEvent` exist on `Window`, `singleWindowApplication` and `DialogWindow`. The page closes a dialog on `Key.Escape`.

### DESK-18: Let Tab and Shift+Tab move focus in order; add `focusable()` only to non-interactive targets, and use `focusProperties` for a custom order.

- Scope: `desktop`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://kotlinlang.org/docs/multiplatform/compose-desktop-tabbing.html, "By default, tab navigation allows users to move between focusable components in the order of their appearance."

For a multiline `TextField`, Tab inserts a tab character (CMP-5822); add the `onPreviewKeyEvent` + `focusManager.moveFocus` workaround from the page when focus must leave.

### DESK-19: Use `Ctrl` for standard shortcuts, and `meta` for the Command key on macOS; do not hard-code one.

- Scope: `desktop`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://kotlinlang.org/docs/multiplatform/compose-desktop-menu-bar.html, "Setting `ctrl = true` in `KeyShortcut` always maps to Ctrl, including on macOS."

Choose per platform: `meta = true` on macOS, `ctrl = true` elsewhere.

## Menu bar, window, tray

### DESK-20: Provide a `MenuBar` in the main `Window` with mnemonics and shortcuts for primary commands.

- Scope: `desktop`; window: `any`
- Level: `should`
- Check: `script` (platform.py)
- Source: https://kotlinlang.org/docs/multiplatform/compose-desktop-menu-bar.html, "You can create a menu bar for a specific window using the `MenuBar()` composable."

`Menu("File", mnemonic = 'F') { Item("Copy", onClick = ..., shortcut = KeyShortcut(Key.C, ctrl = true)); Separator() }`. On macOS it lands in the system menu bar. Use `CheckboxItem` and `RadioButtonItem` for state.

### DESK-21: Make menu shortcuts and context menu items trigger the same action as the button, from one callback.

- Scope: `desktop`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://kotlinlang.org/docs/multiplatform/compose-desktop-menu-bar.html, "Items also accept a `shortcut` parameter – a `KeyShortcut` that triggers the action without navigating the menu."

### DESK-22: Create the window with `application { Window(onCloseRequest = ..., state = rememberWindowState(...)) }`, and keep window state remembered.

- Scope: `desktop`; window: `any`
- Level: `must`
- Check: `script` (platform.py)
- Source: https://kotlinlang.org/docs/multiplatform/compose-desktop-top-level-windows-management.html, "The `WindowState` class holds window placement, current position, and size."

Do not construct a new `WindowState` on every recomposition. Persist size and position if the app should reopen where it was.

### DESK-23: Set a minimum window size so layouts never collapse below the smallest supported width; pick it from the narrowest layout you support.

- Scope: `desktop`; window: `compact`
- Level: `should`
- Check: `script` (platform.py)
- Source: https://kotlinlang.org/docs/multiplatform/compose-desktop-top-level-windows-management.html, "the user will not be able to resize the window past these bounds."

The page documents `minSize` and `maxSize` on the v2 `Window()` and `DialogWindow()` ("Where the underlying window manager supports it"). If the Compose version in use lacks them, set `window.minimumSize` on the AWT window instead (not covered by the page, verify).

### DESK-24: Handle window close with `onCloseRequest` and ask before discarding unsaved work.

- Scope: `desktop`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://kotlinlang.org/docs/multiplatform/compose-desktop-top-level-windows-management.html, "you can override the close action using the `onCloseRequest` callback."

### DESK-25: Use `DialogWindow` (modal) for confirmations and pickers that block the app; use in-window `AlertDialog` for light prompts.

- Scope: `desktop`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://kotlinlang.org/docs/multiplatform/compose-desktop-top-level-windows-management.html, "This is useful for confirmations, file pickers, or any interaction the user must complete before continuing."

### DESK-26: Check `isTraySupported` before showing tray options, and always give a tray menu an Exit item.

- Scope: `desktop`; window: `any`
- Level: `must`
- Check: `script` (platform.py)
- Source: https://kotlinlang.org/docs/multiplatform/compose-desktop-tray.html, "Check the `isTraySupported` property before you show tray-related options in your application."

Without support `Tray()` only writes to standard error. If the app runs only from the tray, "`exitApplication()` should be called from a menu item". Notifications go through the `TrayState` attached to a `Tray()`; on macOS they need a packaged app.

## Drag and drop

### DESK-27: Use `dragAndDropSource` / `dragAndDropTarget` for drag and drop, wrap data in the desktop types, and opt in.

- Scope: `desktop`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://kotlinlang.org/docs/multiplatform/compose-drag-drop.html, "Both `dragAndDropSource` and `dragAndDropTarget` modifiers are experimental, subject to change, and require an opt-in annotation."

Desktop data: `DragAndDropTransferData(transferable = DragAndDropTransferable(StringSelection(text)))`; read a drop from `event.awtTransferable`. Keep the AWT types in `desktopMain`/`jvmMain` (DESK-29). Offer a non-drag alternative (menu or button) for the same action (A11Y-22).

### DESK-28: Show a visible drop-target state in `onStarted` / `onEnded`.

- Scope: `desktop`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://kotlinlang.org/docs/multiplatform/compose-drag-drop.html, "override fun onStarted(event: DragAndDropEvent) { showTargetBorder = true }"

The border or highlight must keep 3:1 contrast (A11Y-03).

## Source sets

### DESK-29: Keep Compose UI in `commonMain`; put desktop-only APIs (`Window`, `MenuBar`, `Tray`, AWT, `Modifier.onClick`, `ContextMenuArea` on its desktop-only forms) in the desktop source set.

- Scope: `all`; window: `any`
- Level: `must`
- Check: `review`
- Source: https://kotlinlang.org/docs/multiplatform/compose-multiplatform-and-jetpack-compose.html, "Some platform-specific APIs, such as window handling APIs for desktop or the UIKit compatibility APIs for iOS, are only available on their respective platforms."

Flag `java.awt.*`, `javax.swing.*`, `androidx.compose.ui.window.Window/MenuBar/Tray` and `awtEventOrNull` imports in `commonMain`. The desktop source set is `desktopMain` or `jvmMain`, depending on the target name in Gradle (`jvm()` gives `jvmMain`); the hierarchy page says a name like `myDesktopMain` is a name you choose, not a fixed convention.

### DESK-30: Keep Android-only APIs out of `commonMain`; keep them in `androidMain`.

- Scope: `all`; window: `any`
- Level: `must`
- Check: `review`
- Source: https://kotlinlang.org/docs/multiplatform/compose-android-only-components.html, "Usually, there isn't a strong reason to commonize parts of an API like this, so it's best to keep it in `androidMain` only."

Flag `LocalContext`, `LocalConfiguration`, `android.*`, `Modifier.pointerInteropFilter`, `LocalView`, `Modifier.magnifier`, material3-adaptive and window-size-class imports in `commonMain`, per the page's list.

### DESK-31: Use `expect`/`actual` or an interface for behavior that differs per platform (shortcut modifier key, file dialogs, notifications); do not branch on `System.getProperty("os.name")` inside composables.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://kotlinlang.org/docs/multiplatform/multiplatform-hierarchy.html, "use the Kotlin mechanism of expected and actual declarations"

The page's wording is about shared native source sets; the same mechanism applies to platform differences in common UI code.

### DESK-32: Keep touch-first and pointer-first interactions both working in common UI: every gesture path has a pointer and keyboard path.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://developer.android.com/develop/ui/compose/touch-input/focus, "Desktop environments: Users navigate and input data with physical hardware keyboards and trackpads."

Long press maps to hover tooltip or context menu, swipe-to-dismiss maps to a menu item or Delete key, pinch maps to a zoom control.

# Component rules

Rules for Material 3 components in Compose Multiplatform (Android and desktop). Format: `FORMAT.md`.
Source shorthands used in the URLs below are full URLs; "KDoc" pages are the Compose Material 3 API reference (`.md.txt` form), "MDC" pages are the material-components-android docs, which restate the M3 guidance.
The first Source of a rule is the m3.material.io page (guidelines, specs or accessibility; rendered with `../scripts/m3page.py`); the second Source is the Compose or MDC doc, kept for the API name. Numeric values from the androidx Material3 Kotlin source (Menu.kt etc.) are used only where the M3 site gives none, and are marked as such.

## Menus

### MENU-01: Use `DropdownMenu` for a list of choices opened from a button, icon or other control, and anchor it to that control.

- Scope: `all`; window: `any`
- Level: `must`
- Check: `review`
- Source: https://m3.material.io/components/menus/guidelines, "Use a menu to show a temporary set of actions."
- Source: https://developer.android.com/reference/kotlin/androidx/compose/material3/DropdownMenu.composable.md.txt, "Menus display a list of choices on a temporary surface. They appear when users interact with a button, action, or other control."

Put `DropdownMenu` in the same `Box` as its trigger, with `expanded` and `onDismissRequest`.

### MENU-02: Use `ExposedDropdownMenuBox` with `ExposedDropdownMenu` when the menu belongs to a text field (select, combo box, autocomplete), not `DropdownMenu`.

- Scope: `all`; window: `any`
- Level: `must`
- Check: `review`
- Source: https://m3.material.io/components/menus/guidelines, "Text field dropdown menus"
- Source: https://developer.android.com/reference/kotlin/androidx/compose/material3/ExposedDropdownMenuBox.composable.md.txt, "display the currently selected item in a text field to which the menu is anchored"

Pass `Modifier.menuAnchor(...)` to the text field. A read-only field is a select; an editable field may implement autocomplete.

### MENU-03: Prefer a menu over a set of radio buttons or chips when space is tight; use a toolbar, not a menu, for actions that must stay on screen at all times.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/menus/guidelines, "A menu takes up less space than a set of"
- Source: https://github.com/material-components/material-components-android/blob/master/docs/components/Menu.md, "They are less prominent and take up less space than selection controls, such as a set of radio buttons."

### MENU-04: Build menu content from `DropdownMenuItem`; do not use a `LazyColumn` or other scrollable as the menu root.

- Scope: `all`; window: `any`
- Level: `must`
- Check: `script` (platform.py)
- Source: https://m3.material.io/components/menus/guidelines, "Menus can scroll when all menu items can't display at once. In this state, menus show a persistent scrollbar."
- Source: https://developer.android.com/reference/kotlin/androidx/compose/material3/DropdownMenu.composable.md.txt, "the `)` is placed inside a scrollable `)`, so using a `)` as the root layout inside `)` is unsupported."

The menu scrolls by itself when items exceed the available height ("`DropdownMenu` is scrollable by default", developer.android.com/develop/ui/compose/components/menu).

### MENU-05: Separate groups of related menu items with `HorizontalDivider`, or use `DropdownMenuGroup` (M3 Expressive) for segmented menus.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/menus/guidelines, "Vertical menu items can be grouped by adding a divider or small gap."
- Source: https://developer.android.com/develop/ui/compose/components/menu, "Segmented menus group related actions into distinct visual sections separated by gaps or dividers."

Use `DropdownMenuPopup`, `DropdownMenuGroup`, `CheckableDropdownMenuItem` for the Expressive variant.

### MENU-06: Keep menu item height at 48.dp on touch and size menus between 112.dp and 280.dp wide; do not override with fixed widths outside that range.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `script` (platform.py)
- Source: https://m3.material.io/components/menus/specs, "Container width 112dp min, 280dp max"
- Source: https://github.com/androidx/androidx/blob/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/Menu.kt, "DropdownMenuItemDefaultMinWidth get() = 112.dp" and "DropdownMenuItemDefaultMaxWidth get() = 280.dp"

Source constants: `MenuListItemContainerHeight = 48.dp`, `DropdownMenuVerticalPadding = 8.dp`, `MenuHorizontalMargin = 8.dp`.

### MENU-07: On desktop and other precise-pointer input, let the library apply its denser pointer sizing; do not hard-code touch-size menu item dimensions.

- Scope: `desktop`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/menus/guidelines, "In dense products, such as on desktop, menus can open instantly to reduce motion."
- Source: https://github.com/androidx/androidx/blob/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/Menu.kt, "if (shouldUsePrecisionPointerComponentSizing.value) 12.dp else 8.dp"

The M3 menus page describes density only for web ("On web only, density levels control the spacing between elements"); the pointer-sizing branch below is Compose source, not an M3 site value. Menu icon-to-text padding and dialog/button paddings branch on `shouldUsePrecisionPointerComponentSizing`; custom `Modifier.height(48.dp)` on items defeats it.

### MENU-08: Give an overflow ("more") icon button that opens a menu a content description and a tooltip.

- Scope: `all`; window: `any`
- Level: `must`
- Check: `script` (platform.py)
- Source: https://m3.material.io/components/icon-buttons/accessibility, "When applicable, a tooltip should be available to help describe the icon button's purpose"
- Source: https://developer.android.com/develop/ui/compose/components/menu, "Icon button should have a tooltip associated with it for a11y."

M3 puts the hover tooltip on web; on touch a long press shows it.

### MENU-09: Limit gaps in a menu to one or two, keep their size fixed, and use dividers instead of gaps in a scrollable menu.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/menus/guidelines, "Limit the number of gaps in a menu to one or two"
- Source: https://m3.material.io/components/menus/guidelines, "Don't use gaps in scrollable menus"

Gaps are not available on web; use a divider there.

### MENU-10: Show a menu item that is unavailable as disabled rather than removing it; a disabled item can take focus but cannot be selected.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/menus/guidelines, "When a menu item can only be used under specific conditions, it should appear disabled"
- Source: https://m3.material.io/components/menus/accessibility, "menu items can receive focus but aren't selectable"

### MENU-11: Move focus to the first menu item when a menu opens; Escape, a tap outside and the system back button close it.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/menus/accessibility, "When a menu opens, focus should be placed on the first menu item."

### MENU-12: Support keyboard use: Up/Down move between items, Left/Right open and close submenus, Space or Enter select, Escape closes, and a letter moves to the next item starting with it.

- Scope: `desktop`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/menus/accessibility, "Letters Focus moves to the next menu item starting with letter"

### MENU-13: In compact windows consider a bottom sheet in place of a menu; in medium and expanded windows keep the menu in context with the content.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/menus/guidelines, "Consider adapting menus into bottom sheets"
- Source: https://m3.material.io/components/menus/guidelines, "On large screens, a menu is often more appropriate than a bottom sheet"

### MENU-14: Keep the trigger button or icon unchanged when an option is chosen (it only shows a pressed state while open); a multi-select menu stays open until dismissed.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/menus/guidelines, "Choosing a menu option doesn't change the icon generating the menu."
- Source: https://m3.material.io/components/menus/guidelines, "Multi-select menus can have many selected items. They stay open until the person dismisses the menu."

### MENU-15: Do not put buttons, switches or other direct actions inside a menu item; a nested element performs one action and keeps 48x48dp targets.

- Scope: `all`; window: `any`
- Level: `must`
- Check: `review`
- Source: https://m3.material.io/components/menus/accessibility, "Don't add buttons, switches, or other direct actions into the menu item."
- Source: https://m3.material.io/components/menus/accessibility, "Targets should be 48x48dp or larger"

### MENU-16: Show a selected menu item with more than colour, for example a checkmark; the default selected/unselected contrast is 3:1.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/menus/accessibility, "It's recommended to include another visual cue, like a checkmark"

### MENU-17: Open a context menu on a secondary click (right-click, two-finger tap) on desktop, or on press-and-hold on touch.

- Scope: `desktop`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/menus/guidelines, "A secondary click, like a right-click on a mouse or a two-finger tap on a trackpad, opens a context menu."

### MENU-18: Open a submenu beside its parent item without overlapping it; use submenus on large screens, not compact ones.

- Scope: `all`; window: `medium`, `expanded`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/menus/guidelines, "Submenus should open next to the parent menu item without overlapping it."
- Source: https://m3.material.io/components/menus/guidelines, "Submenus are best used on large screens where there's space."

M3 notes submenus are not currently available on Jetpack Compose.

### MENU-19: Use the menu item text as its accessibility label and mark a leading icon decorative.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/menus/accessibility, "The accessibility label should be the same as the menu item text."

## Dialogs

### DIALOG-01: Use a dialog sparingly, only for alerts, quick selection or confirmation that must interrupt the user.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/dialogs/guidelines, "Dialogs are purposefully interruptive, so they should be used sparingly."
- Source: https://github.com/material-components/material-components-android/blob/master/docs/components/Dialog.md, "Dialogs are purposefully interruptive, so they should be used sparingly."

Prefer a snackbar (SNACK-) for non-blocking feedback.

### DIALOG-02: Use `AlertDialog` for confirm/dismiss dialogs; use `BasicAlertDialog` or `Dialog` only for custom content.

- Scope: `all`; window: `any`
- Level: `must`
- Check: `review`
- Source: https://m3.material.io/components/dialogs/guidelines, "Common use cases for basic dialogs include alerts, quick selection"
- Source: https://developer.android.com/develop/ui/compose/components/dialog, "If you only need to display a two-button dialog as in this example, you should use `AlertDialog` and its more convenient API."

### DIALOG-03: Put actions in `confirmButton` and `dismissButton` as `TextButton`s; a dialog has at most two actions (one confirming, one dismissing), or a single acknowledgement action.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/dialogs/guidelines, "Dialogs should contain a maximum of two actions."
- Source: https://developer.android.com/reference/kotlin/androidx/compose/material3/AlertDialog.composable.md.txt, "The dialog will position its buttons, typically `TextButton`s, based on the available space."

M3 states the maximum: two actions; a third such as "Learn more" is not recommended (see DIALOG-09). The API exposes exactly two slots.

### DIALOG-04: Make the confirm button name the action ("Delete", "Save"), not a generic label.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/dialogs/guidelines, "The confirmation action should be clear about what happens next"
- Source: https://developer.android.com/reference/kotlin/androidx/compose/material3/AlertDialog.composable.md.txt, "button which is meant to confirm a proposed action, thus resolving what triggered the dialog."

M3 (full-screen dialog section): avoid vague terms like Done, OK or Close; use Send or Create.

### DIALOG-05: Provide a title that states the purpose, or omit it only when the text alone is sufficient.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/dialogs/guidelines, "Icon (optional) Headline (optional) Supporting text"
- Source: https://developer.android.com/reference/kotlin/androidx/compose/material3/AlertDialog.composable.md.txt, "title which should specify the purpose of the dialog. The title is not mandatory, because there may be sufficient information inside the `text`."

### DIALOG-06: Keep dialog width within 280.dp to 560.dp; do not set a wider fixed width on desktop.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `script` (platform.py)
- Source: https://m3.material.io/components/dialogs/specs, "Container width Min 280dp; Max 560dp"
- Source: https://github.com/androidx/androidx/blob/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/AlertDialog.kt, "DialogMinWidth get() = 280.dp" and "DialogMaxWidth get() = 560.dp"

KDoc: "By default, the displayed dialog has the minimum height and width that the Material Design spec defines."

### DIALOG-07: Handle `onDismissRequest` (outside click, Back, Escape) by closing the dialog; it is not called when the dismiss button is clicked.

- Scope: `all`; window: `any`
- Level: `must`
- Check: `review`
- Source: https://m3.material.io/components/dialogs/accessibility, "Escape Closes the dialog"
- Source: https://developer.android.com/reference/kotlin/androidx/compose/material3/AlertDialog.composable.md.txt, "called when the user tries to dismiss the Dialog by clicking outside or pressing the back button. This is not called when the dismiss button is clicked."

### DIALOG-08: For a custom `Dialog`, supply the container yourself with the dialog shape and surface color.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/dialogs/specs, "Container shape 28dp corner radius"
- Source: https://developer.android.com/develop/ui/compose/components/dialog, "Unlike the example of `AlertDialog` in the preceding section, you need to manually specify the size and shape of `Dialog`."

Use `MaterialTheme.shapes.extraLarge` and `surfaceContainerHigh`, actions end-aligned 8.dp apart (same page).

### DIALOG-09: Use a full-screen dialog only in compact windows; use a basic dialog in medium and expanded windows.

- Scope: `all`; window: `compact`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/dialogs/guidelines, "Full-screen dialogs are for compact breakpoints"

### DIALOG-10: Give a dialog at most two actions: a single action must be an acknowledgement, two must be one confirming and one dismissing; do not add a third such as "Learn more".

- Scope: `all`; window: `any`
- Level: `must`
- Check: `review`
- Source: https://m3.material.io/components/dialogs/guidelines, "If a single action is provided, it must be an acknowledgement action"
- Source: https://m3.material.io/components/dialogs/guidelines, "Providing a third action, such as Learn more , is not recommended"

Also from the buttons guidelines: "there should be no more than 3 buttons in a single arrangement" (chips page, for button groups in general).

### DIALOG-11: Show errors about dialog fields inline where they occur; show general errors (for example a failed save) in a basic dialog.

- Scope: `all`; window: `any`
- Level: `must`
- Check: `review`
- Source: https://m3.material.io/components/dialogs/guidelines, "Errors about the dialog fields should always appear inline where they occur."

### DIALOG-12: Align dialog buttons to the trailing edge with the confirming action closest to the edge and the dismissive action to its left (above, when stacked).

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/dialogs/guidelines, "Buttons are aligned to the trailing edge of the dialog for easier interaction. The confirmation button is always closest to the edge."

### DIALOG-13: In a basic dialog disable the confirming action until a choice is made; never disable a dismissive action.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/dialogs/guidelines, "Dismissive actions are never disabled."

M3 says the opposite for full-screen dialogs (do not disable the confirmation button); follow the variant.

### DIALOG-14: Avoid scrolling dialog content; when it must scroll, pin the title at the top and the buttons at the bottom.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/dialogs/guidelines, "Most dialog content should avoid scrolling."

### DIALOG-15: Word the headline as a brief, clear statement or question; avoid apologies, alarm ("Warning!") and ambiguity ("Are you sure?").

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/dialogs/guidelines, "Contain a brief, clear statement or question"

### DIALOG-16: When a dialog opens, put focus on its first interactive element and keep Tab and Shift+Tab cycling inside it.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/dialogs/accessibility, "When a dialog appears, focus should automatically land on the first interactive element within the dialog."

### DIALOG-17: On Android keep the dialog headline short enough to fit within four lines at 200% text size.

- Scope: `android`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/dialogs/accessibility, "On Android, headlines should be kept concise enough to fit within four lines after the text size is increased to 200%."

### DIALOG-18: When a basic dialog is positioned away from the centre on a large window, keep it at least 56dp from the screen edges.

- Scope: `desktop`; window: `expanded`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/dialogs/guidelines, "Basic dialogs can be custom-positioned anywhere on larger screens"

M3 caption: "Custom placement area for basic dialogs that respects a 56dp margin from the edges of the screen".

### DIALOG-19: When a full-screen dialog is dismissed with unsaved changes, confirm the discard in a basic dialog; its app bar holds only the close icon button.

- Scope: `all`; window: `compact`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/dialogs/guidelines, "When someone dismisses a full-screen dialog, a basic dialog should appear to confirm that they want to discard the unsaved changes."

## Sheets

### SHEET-01: Use `ModalBottomSheet` as a mobile alternative to inline menus or simple dialogs, for long action lists or items with descriptions and icons.

- Scope: `android`; window: `compact`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/bottom-sheets/guidelines, "Modal bottom sheets are used in mobile apps only."
- Source: https://developer.android.com/reference/kotlin/androidx/compose/material3/ModalBottomSheet.composable.md.txt, "Modal bottom sheets are used as an alternative to inline menus or simple dialogs on mobile"

On desktop and wide windows prefer `DropdownMenu`, a dialog or a side sheet (SHEET-04).

### SHEET-02: Use `BottomSheetScaffold` (standard sheet) when the sheet content must stay usable beside the main content.

- Scope: `android`; window: `compact`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/bottom-sheets/guidelines, "Standard bottom sheets co-exist with the screen's main UI region and allow for simultaneously viewing and interacting with both regions"
- Source: https://developer.android.com/reference/kotlin/androidx/compose/material3/BottomSheetScaffold.composable.md.txt, "Standard bottom sheets co-exist with the screen's main UI region and allow for simultaneously viewing and interacting with both regions."

### SHEET-03: Remove `ModalBottomSheet` from composition after `sheetState.hide()` completes, and drive visibility from state.

- Scope: `all`; window: `any`
- Level: `must`
- Check: `review`
- Source: https://developer.android.com/develop/ui/compose/components/bottom-sheets, "Make sure to remove the `ModalBottomSheet` from composition upon hiding the bottom sheet."

No M3 page states this; it is Compose API behaviour.

### SHEET-04: Use a side sheet (not a bottom sheet) for secondary content on wide windows; standard side sheets sit beside the main region, modal ones over a scrim.

- Scope: `all`; window: `medium`, `expanded`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/bottom-sheets/guidelines, "like desktop, a bottom sheet can be swapped for a side sheet"
- Source: https://github.com/material-components/material-components-android/blob/master/docs/components/SideSheet.md, "Standard side sheets co-exist with the screen's main UI region and allow for simultaneously viewing and interacting with both regions."

Compose Material3 has no stock side-sheet composable in the pages I read; build it with `Row`/`Scaffold` for standard, or a `Dialog`/`Popup` with a scrim for modal.

### SHEET-05: Cap bottom sheet width on large windows (default `sheetMaxWidth`, 640.dp in MDC); do not stretch it edge to edge on desktop.

- Scope: `all`; window: `medium`, `expanded`
- Level: `should`
- Check: `script` (platform.py)
- Source: https://m3.material.io/components/bottom-sheets/specs, "Width Full width, up to max-width 640dp"
- Source: https://github.com/material-components/material-components-android/blob/master/docs/components/BottomSheet.md, "**Max width**  | `android:maxWidth` ... | `640dp`"

KDoc `sheetMaxWidth`: "Pass in `Dp.Unspecified` for a sheet that spans the entire screen width."

### SHEET-06: Cap the initial height of a modal bottom sheet at 50% of the screen height; taller content is pulled up and scrolls inside.

- Scope: `android`; window: `compact`
- Level: `must`
- Check: `review`
- Source: https://m3.material.io/components/bottom-sheets/guidelines, "The initial vertical position of modal bottom sheets can't exceed 50% of the screen height"

### SHEET-07: Give every drag action on a bottom sheet a single-pointer alternative: the drag handle cycles through preset heights on select (and is focusable, Space or Enter), the scrim closes it.

- Scope: `all`; window: `any`
- Level: `must`
- Check: `review`
- Source: https://m3.material.io/components/bottom-sheets/accessibility, "Include a single-pointer alternative for any action that can be completed by dragging."
- Source: https://m3.material.io/components/bottom-sheets/guidelines, "Selecting the drag handle should toggle through preset heights or close the sheet, while selecting the scrim should always close the bottom sheet."

The top 48dp of a sheet with a drag handle is the interactive area. Label only the drag handle (role button).

### SHEET-08: Let a modal bottom sheet be dismissed by choosing an item, tapping the scrim or swiping down, and show a close affordance when it is full screen.

- Scope: `android`; window: `compact`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/bottom-sheets/guidelines, "Display a close affordance in a full-screen modal bottom sheet."

### SHEET-09: Always include a close affordance (a close icon button) in a side sheet.

- Scope: `all`; window: `any`
- Level: `must`
- Check: `review`
- Source: https://m3.material.io/components/side-sheets/accessibility, "Material requires that a close affordance"

Add a back icon button only where the sheet navigates between levels.

### SHEET-10: Place a side sheet along the trailing screen edge (usually the right; left in RTL), inset at most 16dp, with a maximum width of 400dp.

- Scope: `all`; window: `medium`, `expanded`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/side-sheets/guidelines, "Place side sheets along the edge of the screen, usually on the right side to avoid interference with any navigational components on the left edge."
- Source: https://m3.material.io/components/side-sheets/specs, "Max-width 400dp"

### SHEET-11: Let a side sheet scroll vertically only; never scroll or lay it out horizontally.

- Scope: `all`; window: `any`
- Level: `must`
- Check: `review`
- Source: https://m3.material.io/components/side-sheets/guidelines, "Side sheets cannot scroll horizontally."

### SHEET-12: Use a modal side sheet in compact windows and a standard side sheet in medium and expanded windows; a standard one shrinks the body area instead of covering it.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/side-sheets/guidelines, "Modal side sheets on smaller screens can transition to standard side sheets at larger screen sizes"

## Floating action buttons

### FAB-01: Use a FAB only for the single primary or most common action of a screen.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/floating-action-button/guidelines, "Use a FAB for the most important action on a screen; it appears in front of all other content."
- Source: https://github.com/material-components/material-components-android/blob/master/docs/components/FloatingActionButton.md, "A FAB performs the primary or the most common action on a screen."

M3 states it directly ("Don't display multiple FABs on a single screen"); the earlier "one FAB per screen" was an inference. KDoc: "The FAB represents the most important action on a screen."

### FAB-02: Pass the FAB through `Scaffold(floatingActionButton = ...)` so it is placed and insets are handled; do not hand-position it.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `script` (platform.py)
- Source: https://m3.material.io/components/floating-action-button/accessibility, "In compact windows, place the FAB in the bottom trailing edge"
- Source: https://developer.android.com/develop/ui/compose/components/snackbar, "floatingActionButton = { ExtendedFloatingActionButton("

M3 also places the FAB in the navigation rail in expanded windows (see FAB-07). FAB is "typically found anchored to the bottom right of the screen" (https://developer.android.com/develop/ui/compose/components/fab).

### FAB-03: Use `ExtendedFloatingActionButton` when the action needs a text label; use `FloatingActionButton` when an icon alone is unambiguous.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/floating-action-button/guidelines, "Use the extended FAB when label text is necessary"
- Source: https://developer.android.com/reference/kotlin/androidx/compose/material3/FloatingActionButton.composable.md.txt, "FAB typically contains an icon, for a FAB with text and an icon, see `ExtendedFloatingActionButton`."

### FAB-04: Collapse an extended FAB to its icon when the main content scrolls, using `expanded`.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/extended-fab/guidelines, "The extended FAB can transform into a FAB when scrolling down, and back to an extended FAB when scrolling up."
- Source: https://developer.android.com/reference/kotlin/androidx/compose/material3/ExtendedFloatingActionButton.composable.md.txt, "In a collapsed state, the FAB will show only the `icon`."

### FAB-05: Prefer the medium FAB in compact and medium windows and the large FAB where the action must be prominent (best in expanded windows); do not use the small FAB, M3 no longer recommends it.

- Scope: `all`; window: `compact`, `medium`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/floating-action-button/guidelines, "Medium FAB (most recommended)"
- Source: https://developer.android.com/develop/ui/compose/components/fab, "The medium FAB is recommended for most situations, and works best in compact and medium windows."

`MediumFloatingActionButton`; large: `LargeFloatingActionButton`. M3 specs: "The small FAB is still available, but no longer recommended." (`SmallFloatingActionButton`).

### FAB-06: Give an icon-only FAB a content description (and a tooltip on hover/long-press).

- Scope: `all`; window: `any`
- Level: `must`
- Check: `script` (platform.py)
- Source: https://m3.material.io/components/floating-action-button/accessibility, "The accessibility label should describe the action that the button is performing"
- Source: https://developer.android.com/develop/ui/compose/components/fab, `Icon(painter = rememberVectorPainter(AppIcons.Add), "Floating action button.")`

M3 puts the tooltip on web: "When hovering over a FAB on web products, FABs should display a tooltip with an accompanying icon text label." FAB KDoc samples wrap the FAB in `TooltipBox`.

### FAB-07: Place the FAB in the upper left, in the navigation rail, in expanded windows; test the placement with users.

- Scope: `desktop`; window: `expanded`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/floating-action-button/guidelines, "For large screens, place the FAB in the upper left corner"
- Source: https://m3.material.io/components/floating-action-button/accessibility, "In expanded windows, place the FAB in the navigation rail"

### FAB-08: Do not disable a FAB; hide it when its action is unavailable.

- Scope: `all`; window: `any`
- Level: `must`
- Check: `review`
- Source: https://m3.material.io/components/floating-action-button/accessibility, "Don't disable the FAB. If the action represented in the FAB is unavailable, the FAB shouldn't appear."

### FAB-09: Keep the FAB icon at 3:1 contrast or better with its container.

- Scope: `all`; window: `any`
- Level: `must`
- Check: `review`
- Source: https://m3.material.io/components/floating-action-button/accessibility, "Ensure the icon has a minimum 3:1 contrast ratio with the container."

### FAB-10: Use a FAB for primary, constructive actions (create, favorite, share, start); not for minor, overflow, unclear or destructive ones.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/floating-action-button/guidelines, "Use FABs for primary, positive actions"
- Source: https://m3.material.io/components/floating-action-button/guidelines, "Don't use FABs for minor, overflow, unclear, or destructive actions"

### FAB-11: Use a filled icon, not an outlined one, in a FAB.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/floating-action-button/guidelines, "Use a filled icon instead of an outlined icon."

### FAB-12: Do not give a card or other component its own FAB.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/floating-action-button/guidelines, "Individual components, such as cards, shouldn't have their own FAB"

### FAB-13: When tabs switch page, make the FAB disappear and reappear with the new content, and keep it only if it is relevant to the new screen.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/floating-action-button/guidelines, "When tabs are present, the FAB should briefly disappear, then reappear when the new content moves into place."

### FAB-14: Use a FAB menu when many kinds of actions relate to the FAB.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/floating-action-button/guidelines, "Use a FAB menu when there are many kinds of actions relevant to the FAB"

`FloatingActionButtonMenu` (Compose M3 Expressive).

### FAB-15: Do not let the FAB completely cover the focus indicator of an actionable element.

- Scope: `desktop`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/floating-action-button/accessibility, "avoid positioning the FAB in a way that completely obscures the focus indicator of an actionable element."

## Extended floating action buttons

### EFAB-01: Use only one extended FAB per screen.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/extended-fab/guidelines, "Like the regular FAB, only one extended FAB should be used per screen."

### EFAB-02: Do not use an extended FAB as one option in a set of actions; use a filled button for similar emphasis.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/extended-fab/guidelines, "The extended FAB shouldn't be used as an option in a set of actions. Instead, use filled buttons for a similar level of emphasis."

### EFAB-03: Use an extended FAB on long scrolling screens that need persistent access to an action, or where label text clarifies the action.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/extended-fab/guidelines, "Use an extended FAB on screens with long, scrolling views that require persistent access to an action, such as a checkout screen."

### EFAB-04: Give an extended FAB a label of one or two words that is never wrapped or truncated; it may omit the icon but never the label.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/extended-fab/guidelines, "Use 1–2 words at most."
- Source: https://m3.material.io/components/extended-fab/guidelines, "An extended FAB can't have an icon without a text label"

### EFAB-05: Place the extended FAB above the rest of the UI, not on a toolbar, card or container, not in the upper half of a mobile screen, and not beside a floating toolbar.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/extended-fab/guidelines, "Don't place the extended FAB on top of toolbars."
- Source: https://m3.material.io/components/extended-fab/guidelines, "Floating toolbars can be paired with FABs, but not extended FABs"

### EFAB-06: In compact and medium windows put the extended FAB at the bottom, centred or on the trailing edge; in expanded windows at the bottom right (also in RTL) or at the top of the expanded navigation rail.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/extended-fab/guidelines, "the extended FAB should be placed at the bottom of the screen, either center-aligned or aligned to the trailing edge of the window"
- Source: https://m3.material.io/components/extended-fab/guidelines, "At the bottom right edge of the window, in both LTR and RTL languages"

### EFAB-07: Turn a FAB into an extended FAB when space allows (expanded navigation rail) and an extended FAB into a FAB when space is limited.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/extended-fab/guidelines, "When space is limited, an extended FAB can transform into a FAB"

### EFAB-08: Pick the extended FAB size by emphasis: a large one can suit a compact window with one prominent action; use medium or large in larger windows.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/extended-fab/guidelines, "In compact windows with one prominent action, the large extended FAB can be appropriate."

### EFAB-09: Keep a 16dp margin around the extended FAB; the baseline container is 56dp high, at least 80dp wide and has a 16dp corner radius.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/extended-fab/specs, "Extended FABs should have margins of 16dp"
- Source: https://m3.material.io/components/extended-fab/specs, "Container height 56dp Container width Dynamic, 80dp min"

The 56dp, 80dp and 16dp corner values are the baseline specs; M3 Expressive has small, medium and large extended FABs.

### EFAB-10: Start the extended FAB accessibility label with the same first word as the visible label.

- Scope: `all`; window: `any`
- Level: `must`
- Check: `review`
- Source: https://m3.material.io/components/extended-fab/accessibility, "The accessibility label must include the same first word as the visible label."

### EFAB-11: Put the icon before the label in LTR and after it in RTL.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/extended-fab/guidelines, "Icons should be placed to the right of labels for RTL languages"

## App bars

### BAR-01: Use `TopAppBar` (small) for the default top bar; use a medium flexible or large flexible bar only when a bigger title fits the screen, and centered text only as a configuration of the small bar.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/top-app-bar/guidelines, "Small Use in dense layouts or when a page is scrolled. Medium flexible Use to display a larger headline."
- Source: https://developer.android.com/reference/kotlin/androidx/compose/material3/MediumTopAppBar.composable.md.txt, "In its default expanded state, the title is displayed in a second row under the navigation and actions."

Medium and large bars collapse to the small height on scroll; pair them with `TopAppBarDefaults.exitUntilCollapsedScrollBehavior()`.

### BAR-02: Hold only a title, a navigation icon and actions in a top app bar; use a `Scaffold` `topBar` slot.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/top-app-bar/guidelines, "Use an app bar to provide content and actions related to the current page, such as page navigation actions, headlines, images, and 1–2 essential actions."
- Source: https://developer.android.com/reference/kotlin/androidx/compose/material3/CenterAlignedTopAppBar.composable.md.txt, "This CenterAlignedTopAppBar has slots for a title, navigation icon, and actions."

### BAR-03: Show contextual actions for selected items in an app bar that replaces the regular one while selection is active.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://github.com/material-components/material-components-android/blob/master/docs/components/TopAppBar.md, "Contextual action bars provide actions for selected items."

No M3 page rendered states this; the top app bar page does not mention contextual action bars (the vibrant toolbar "can also indicate a temporary change in the page behavior, such as entering edit mode").

### BAR-04: Do not build a new bottom app bar for desktop or large windows; prefer the docked toolbar / `FlexibleBottomAppBar` where a bottom bar is needed.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/toolbars/specs, "The baseline bottom app bar is no longer recommended. It should be replaced with the docked toolbar"
- Source: https://github.com/material-components/material-components-android/blob/master/docs/components/BottomAppBar.md, "The bottom app bar is being deprecated and should be replaced with the docked toolbar"

### BAR-05: Put at most four actions, including the FAB, in a bottom app bar.

- Scope: `android`; window: `compact`
- Level: `must`
- Check: `review`
- Source: https://m3.material.io/components/toolbars/guidelines, "Be cautious of including too many controls as it can be overwhelming."
- Source: https://github.com/material-components/material-components-android/blob/master/docs/components/BottomAppBar.md, "Bottom app bars provide access to up to four actions, including the floating action button (FAB)."

The M3 toolbars page sets no action count for the baseline bottom app bar (now not recommended in favour of the docked toolbar); the limit of four comes only from the MDC page.

### BAR-06: Hold one action in a top app bar, two if necessary, and avoid an overflow menu; put more actions in a toolbar.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/top-app-bar/guidelines, "App bars should only have one action, two if necessary."
- Source: https://m3.material.io/components/top-app-bar/guidelines, "Avoid placing an overflow menu in the app bar when possible."

### BAR-07: Do not put more than one filled or tonal icon button in an app bar.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/top-app-bar/guidelines, "Don't put multiple filled or tonal buttons in the app bar"

### BAR-08: Give a top app bar straight corners, its default height and the full window width.

- Scope: `all`; window: `any`
- Level: `must`
- Check: `review`
- Source: https://m3.material.io/components/top-app-bar/guidelines, "Always use the default height of the app bar, and make it span the full width of the window."

### BAR-09: Do not truncate an app bar headline; wrap it to at most two lines in a medium or large flexible bar and never wrap in a small bar.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/top-app-bar/guidelines, "Don't truncate the headline text."

### BAR-10: Keep the app bar the colour of the background at rest and fill it with surface container on scroll.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/top-app-bar/guidelines, "App bars should initially be the same color as the background, then fill with a contrasting color on scroll to provide visual separation from the background."

### BAR-11: Let medium and large flexible app bars collapse to a small bar on scroll and stay small until the page is back at the top; do not turn them into a search app bar.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/top-app-bar/guidelines, "When scrolled, medium flexible and large flexible app bars can transform into small app bars."

### BAR-12: Use a search app bar when search is key to the product; allow up to two trailing icons with an avatar on mobile and up to four on larger screens.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/top-app-bar/guidelines, "Use on home pages when search is key to the product."
- Source: https://m3.material.io/components/top-app-bar/guidelines, "There should be up to four trailing icons on larger screens."

### BAR-13: Let trailing app bar actions collapse into an overflow menu at smaller breakpoints; the bar always spans 100% of the window width.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/top-app-bar/guidelines, "Resizing may cause actions at the trailing edge of the app bar to collapse into an overflow menu at smaller breakpoints."

### BAR-14: Use the leading button of an app bar for navigation (a menu icon or a back arrow) and focus it first.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/top-app-bar/guidelines, "The leading button should be used for navigating the product."
- Source: https://m3.material.io/components/top-app-bar/accessibility, "Focus should initially land on the leading button, since it's the first interactive element of the app bar."

### BAR-15: Use filled icons for app bar actions when possible; outlined icons only where needed, such as unselected toggle buttons.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/top-app-bar/guidelines, "Use filled icons when possible for the best visibility."

## Toolbars

### TOOLBAR-01: Use a docked toolbar for global actions that stay the same across pages and a floating toolbar for actions relevant to the body content or page.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/toolbars/guidelines, "Docked toolbar Spans the full width of the window. It's best used for global actions that remain the same across multiple pages."
- Source: https://m3.material.io/components/toolbars/guidelines, "Floating toolbar Floats above the body content. It's best used for contextual actions relevant to the body content or the specific page."

### TOOLBAR-02: Do not show a bottom toolbar and a navigation bar together; show the navigation bar on primary pages and the toolbar on subsequent pages with actions.

- Scope: `all`; window: `any`
- Level: `must`
- Check: `review`
- Source: https://m3.material.io/components/toolbars/guidelines, "Don't show a navigation bar and a toolbar with navigation controls at the same time"

### TOOLBAR-03: Place a docked toolbar only at the bottom of the window, with straight corners.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/toolbars/guidelines, "Only place docked toolbars at the bottom of the window."
- Source: https://m3.material.io/components/toolbars/guidelines, "Use straight corners for docked toolbars"

On web and large screens M3 allows a rounded docked toolbar.

### TOOLBAR-04: Keep at least 16dp of padding at the toolbar edges (32dp between items by default), 48x48dp targets and a 64dp height.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/toolbars/guidelines, "All elements need a minimum 48x48dp target area to be accessible."
- Source: https://m3.material.io/components/toolbars/specs, "By default all toolbars are 64dp high, center-aligned, have equal padding between items, and have a minimum outside padding of 16dp."

### TOOLBAR-05: Keep a floating toolbar fully on screen with a 16dp margin (24dp when vertical) and move the rest to an overflow menu.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/toolbars/guidelines, "Horizontal toolbars should have a minimum 16dp margin from the edge of the window."
- Source: https://m3.material.io/components/toolbars/guidelines, "Vertical toolbars should have a minimum 24dp margin."

### TOOLBAR-06: Emphasise only one toolbar action at a time; do not pair a filled button with a FAB or use square icon buttons in a floating toolbar.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/toolbars/guidelines, "Avoid emphasizing more than one action at a time."

### TOOLBAR-07: Use a vertical floating toolbar only in larger windows, opposite the navigation rail, with narrow or default icon buttons.

- Scope: `all`; window: `medium`, `expanded`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/toolbars/guidelines, "Vertical toolbars aren't recommended for compact windows."

### TOOLBAR-08: Do not use multiple toolbars in compact windows.

- Scope: `all`; window: `compact`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/toolbars/guidelines, "Don't use multiple toolbars in compact windows."

### TOOLBAR-09: Pair a floating toolbar with a FAB for one high-priority action, not with an extended FAB.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/toolbars/guidelines, "Floating toolbars can be paired with FABs"

Compose: `HorizontalFloatingToolbar` takes the FAB slot.

### TOOLBAR-10: Do not collapse a toolbar's actions and scroll it off the page at the same time.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/toolbars/guidelines, "Toolbars shouldn't both collapse and transition off page"

### TOOLBAR-11: Space docked toolbar items evenly in compact windows and centre them or align key actions in wider ones.

- Scope: `all`; window: `compact`, `medium`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/toolbars/guidelines, "Docked toolbar items should be evenly spaced in compact windows"

### TOOLBAR-12: Put focus on the first interactive toolbar element; Tab or arrow keys move between elements and Space or Enter activate them.

- Scope: `desktop`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/toolbars/accessibility, "Tab or Arrows Navigate between interactive elements"

On web the container has the toolbar role.

## Buttons

### BUTTON-01: Choose button emphasis by importance: higher emphasis for more important actions.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/buttons/guidelines, "Use visually-prominent filled buttons for the most important actions"
- Source: https://developer.android.com/reference/kotlin/androidx/compose/material3/TextButton.composable.md.txt, "Choose the best button for an action based on the amount of emphasis it needs. The more important an action is, the higher emphasis its button should be."

### BUTTON-02: Use `Button` (filled) for the important final action of a flow, and use it ideally for only one action on a page.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/buttons/guidelines, "Since they have such strong emphasis, the filled style should be used sparingly, ideally for only one action on a page."
- Source: https://developer.android.com/reference/kotlin/androidx/compose/material3/Button.composable.md.txt, "should be used for important, final actions that complete a flow, like \"Save\", \"Join now\", or \"Confirm\"."

### BUTTON-03: Pair an `OutlinedButton` with a `Button` for an alternative, secondary action.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/buttons/guidelines, "Outlined buttons pair well with filled buttons to indicate alternative, secondary actions."
- Source: https://developer.android.com/reference/kotlin/androidx/compose/material3/OutlinedButton.composable.md.txt, "Outlined buttons pair well with `Button`s to indicate an alternative, secondary action."

### BUTTON-04: Use `TextButton` for the lowest-priority actions, in dialogs and cards.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/buttons/guidelines, "The text button style should be used for the lowest priority actions, especially when presenting multiple options."
- Source: https://developer.android.com/reference/kotlin/androidx/compose/material3/TextButton.composable.md.txt, "Text buttons are typically used for less-pronounced actions, including those located in dialogs and cards."

### BUTTON-05: Use `FilledTonalButton` for a medium-emphasis action such as "Next"; use `ElevatedButton` only when it must stand off a patterned container.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/buttons/guidelines, "The tonal button style is useful in contexts where a lower-priority button requires slightly more emphasis than an outline would give"
- Source: https://developer.android.com/reference/kotlin/androidx/compose/material3/ElevatedButton.composable.md.txt, "To prevent shadow creep, only use them when absolutely necessary"

### BUTTON-06: Use `IconButton` for compact supplementary actions in toolbars or image lists, and give it a content description.

- Scope: `all`; window: `any`
- Level: `must`
- Check: `review`
- Source: https://m3.material.io/components/icon-buttons/guidelines, "Use icon buttons to display common actions."
- Source: https://developer.android.com/reference/kotlin/androidx/compose/material3/IconButton.composable.md.txt, "They're used when a compact button is required, such as in a toolbar or image list."

### BUTTON-07: Do not put a high-emphasis button above the FAB in visual weight on the same screen.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/buttons/guidelines, "The filled button style has the most visual impact after the FAB"
- Source: https://developer.android.com/reference/kotlin/androidx/compose/material3/Button.composable.md.txt, "Filled buttons have the most visual impact after the `FloatingActionButton`"

### BUTTON-08: Use sentence case and one line for a button label of ideally one to three words; never wrap or truncate it.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/buttons/guidelines, "Use sentence case, which only capitalizes the first word and proper nouns."
- Source: https://m3.material.io/components/buttons/guidelines, "Don't truncate or wrap label text. It should always be fully visible on a single line."

### BUTTON-09: Show no more than three buttons in a single arrangement; move low-priority actions into an overflow menu or icon buttons.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/chips/guidelines, "whereas there should be no more than 3 buttons in a single arrangement."
- Source: https://m3.material.io/components/buttons/guidelines, "Don't clutter your UI with too many buttons."

### BUTTON-10: Place a button icon before the label (after it in RTL) and use at most one icon.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/buttons/guidelines, "They should be placed on the leading side of the button, before the label text."
- Source: https://m3.material.io/components/buttons/guidelines, "Don't use two icons in the same button"

### BUTTON-11: Use a toggle button only for a binary selection and keep the label length similar in both states; there is no text-style toggle.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/buttons/guidelines, "Toggle buttons should be used for binary selections"

### BUTTON-12: Place outlined and text buttons on simple backgrounds, not on images or video.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/buttons/guidelines, "They should be placed on simple backgrounds, not visually prominent backgrounds such as images or videos."

### BUTTON-13: Keep an enabled button at 3:1 contrast with its background (container for elevated, filled, tonal; label for outlined, text).

- Scope: `all`; window: `any`
- Level: `must`
- Check: `review`
- Source: https://m3.material.io/components/buttons/accessibility, "Enabled buttons need a 3:1 contrast ratio with the background to meet accessibility best practices."

### BUTTON-14: Give extra small and small buttons a 48x48dp target or larger.

- Scope: `all`; window: `any`
- Level: `must`
- Check: `review`
- Source: https://m3.material.io/components/buttons/specs, "Extra small and small icon buttons must have a target size of 48x48dp or larger to be accessible."

### BUTTON-15: In large windows constrain button width or place buttons beside other content rather than stretching them; keep icon and label grouped and centred, and keep the order of items.

- Scope: `all`; window: `expanded`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/buttons/guidelines, "To avoid creating very long buttons in large windows, constrain button width or place buttons beside other elements."

### BUTTON-16: Make a button's accessibility label match its visible label, with extra context only if needed; keep labels within two lines at 200% text size on Android.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/buttons/accessibility, "label for a button should match the visible label text on the button"
- Source: https://m3.material.io/components/buttons/accessibility, "button labels should be kept concise enough to fit within two lines after the text size is increased to 200%"

## Icon buttons

### ICONBTN-01: Use a toggle icon button only for an action that has a selected state; not for an overflow menu button.

- Scope: `all`; window: `any`
- Level: `must`
- Check: `review`
- Source: https://m3.material.io/components/icon-buttons/guidelines, "Don't use toggle icon buttons for actions that don't have a selected state, such as an icon button for an overflow menu"

### ICONBTN-02: Show a tooltip on hover that describes the action, not the icon name.

- Scope: `desktop`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/icon-buttons/guidelines, "On hover, the icon button displays a tooltip describing its action, rather than the name of the icon itself."

### ICONBTN-03: Show a selected toggle icon button with an outlined icon when unselected and a filled one when selected; if no filled glyph exists, raise the weight to semibold.

- Scope: `all`; window: `any`
- Level: `must`
- Check: `review`
- Source: https://m3.material.io/components/icon-buttons/guidelines, "Toggle buttons should use an outlined icon when unselected, and a filled version of the icon when selected."
- Source: https://m3.material.io/components/icon-buttons/guidelines, "For selected toggle buttons, if a filled version of an icon doesn't exist, increase the icon weight to semibold."

### ICONBTN-04: Give extra small and small icon buttons a 48x48dp target or larger.

- Scope: `all`; window: `any`
- Level: `must`
- Check: `review`
- Source: https://m3.material.io/components/icon-buttons/specs, "Extra small and small icon buttons must have a target size of 48x48dp or larger to be accessible."

Sizes: extra small 32dp, small 40dp (default), medium 56dp, large 96dp, extra large 136dp (icon-buttons guidelines).

### ICONBTN-05: Keep the icon at 3:1 contrast or better with its surface.

- Scope: `all`; window: `any`
- Level: `must`
- Check: `review`
- Source: https://m3.material.io/components/icon-buttons/accessibility, "Ensure the icon has contrast of at least 3:1 with the surface or background."

### ICONBTN-06: Label an icon button with the action it performs ("Add to favorites"), not the icon's name.

- Scope: `all`; window: `any`
- Level: `must`
- Check: `review`
- Source: https://m3.material.io/components/icon-buttons/accessibility, "The accessibility label for icon buttons describes the action the button is executing"

### ICONBTN-07: Use the filled style sparingly, make the main action the most prominent, and give equally important buttons the same size.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/icon-buttons/guidelines, "Avoid overusing the filled style on a screen."

### ICONBTN-08: Do not apply density by default to icon buttons; offer density as a user choice that keeps 48x48 targets.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/icon-buttons/accessibility, "Don't apply density to icon buttons by default."

The same page text applies to chips and tabs.

### ICONBTN-09: Use only a few icon buttons at once for common, easily understood actions.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/icon-buttons/guidelines, "Only use a few icon buttons at once."

## Chips

### CHIP-01: Choose the chip by role: `AssistChip` for contextual smart actions, `FilterChip` for toggled filters, `InputChip` for user-entered items, `SuggestionChip` for generated suggestions.

- Scope: `all`; window: `any`
- Level: `must`
- Check: `review`
- Source: https://m3.material.io/components/chips/guidelines, "Assist chips represent smart or automated actions that can span multiple apps"
- Source: https://developer.android.com/reference/kotlin/androidx/compose/material3/AssistChip.composable.md.txt, "Assist chips represent smart or automated actions that can span multiple apps"

### CHIP-02: Use `FilterChip` (with selected state) instead of toggle buttons or checkboxes when filtering content with tags or words.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/chips/guidelines, "Tapping on a filter chip activates it and appends a leading checkmark icon to the starting edge of the chip label."
- Source: https://developer.android.com/reference/kotlin/androidx/compose/material3/FilterChip.composable.md.txt, "Filter chips use tags or descriptive words to filter content. They can be a good alternative to toggle buttons or checkboxes."

Give a selected filter chip a leading checkmark icon: "A selection state `leadingIcon` can be provided (e.g. a checkmark)".

### CHIP-03: Use `InputChip` for discrete user-entered items (contacts, tags) with a trailing remove icon.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/chips/guidelines, "On input chips, it's required and must be used to remove the chip."
- Source: https://developer.android.com/reference/kotlin/androidx/compose/material3/InputChip.composable.md.txt, "Input chips represent discrete pieces of information entered by a user."

### CHIP-04: Keep chip container height at 32.dp with a 48.dp minimum touch target; the 48.dp target also applies on desktop, and may extend beyond the visible container.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/chips/guidelines, "Chips must also have a minimum 48dp target size, regardless of placement or density."
- Source: https://github.com/material-components/material-components-android/blob/master/docs/components/Chip.md, "**Min height** ... `32dp`" and "**Min touch target** ... `48dp`"

### CHIP-05: Do not use chips for primary actions or navigation; they are compact elements for input, attributes or actions.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/chips/guidelines, "Avoid replacing major actions with chips. Actions that progress people to the next or previous step should always be displayed as buttons."
- Source: https://github.com/material-components/material-components-android/blob/master/docs/components/Chip.md, "Chips are compact elements that represent an input, attribute, or action."

### CHIP-06: Round chips to an 8dp corner and keep the label to 20 characters or fewer in the button type style.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/chips/guidelines, "Chip label text should be 20 characters or fewer"
- Source: https://m3.material.io/components/chips/specs, "Container shape 8dp corner radius"

### CHIP-07: Show chips as a set, never a single chip alone, with at least 8dp between them; wrap them, or scroll horizontally when the field is one row high.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/chips/guidelines, "Don't display a single chip by itself. Chips should appear in a set."
- Source: https://m3.material.io/components/chips/guidelines, "Keep an 8dp minimum space between chips."

### CHIP-08: Do not mix single-select and multi-select chip sets on a page.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/chips/guidelines, "However, avoid mixing chip set behaviors."

### CHIP-09: Keep chip label contrast at 3:1 or better and show chips are interactive with an outline colour at 3:1, a leading label such as "Filter results", or an icon.

- Scope: `all`; window: `any`
- Level: `must`
- Check: `review`
- Source: https://m3.material.io/components/chips/accessibility, "The chip label needs at least 3:1 contrast with the background."
- Source: https://m3.material.io/components/chips/accessibility, "Material requires that chips use a secondary indicator to show that they are interactive in context"

### CHIP-10: Give a way to show all chips at once when they overflow horizontally (a leading Show all filter chip that reflows, or a leading button that opens a menu).

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/chips/accessibility, "When there are too many chips to fit on one row, provide a way to display them all at once and avoid scrolling."

### CHIP-11: Give an input chip a trailing remove icon with a 48x48dp target (minimum chip width 88dp) and support Backspace or Delete to remove a focused one.

- Scope: `all`; window: `any`
- Level: `must`
- Check: `review`
- Source: https://m3.material.io/components/chips/guidelines, "must have a 48x48dp interaction target that doesn't interfere with the chip's primary action"
- Source: https://m3.material.io/components/chips/accessibility, "Backspace or Delete Removes currently focused"

### CHIP-12: In compact windows make the whole filter chip open its menu or perform the action, since a trailing icon target is too small.

- Scope: `all`; window: `compact`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/chips/guidelines, "In compact windows, make sure the whole chip opens the menu."

### CHIP-13: Elevate a chip only on an image or busy background, never on a plain page; show press with a ripple, not elevation.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/chips/guidelines, "Chips shouldn't be elevated when placed directly on the page"

### CHIP-14: Do not apply density by default to chips; keep 48x48 targets when offering a denser option.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/chips/accessibility, "Don't apply density to chips by default"

### CHIP-15: Support keyboard use: Tab to the chip group, arrows between chips, Space or Enter to activate, select or deselect.

- Scope: `desktop`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/chips/accessibility, "Arrows Moves focus between chips"

## Tooltips

### TIP-01: Wrap an icon-only control in `TooltipBox` with a `PlainTooltip` to name it.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `script` (platform.py)
- Source: https://m3.material.io/components/tooltips/guidelines, "Use plain tooltips to label icon-only buttons"
- Source: https://developer.android.com/reference/kotlin/androidx/compose/material3/TooltipBox.composable.md.txt, "Tooltips provide a descriptive message for an anchor."

Use `rememberTooltipState()` and `TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Above)`.

### TIP-02: Keep `enableUserInput = true` so the tooltip opens on long press (touch), mouse hover and keyboard focus.

- Scope: `all`; window: `any`
- Level: `must`
- Check: `script` (platform.py)
- Source: https://m3.material.io/components/tooltips/accessibility, "Tooltips can appear when an actionable element, like a button or navigation rail, is hovered or focused."
- Source: https://developer.android.com/reference/kotlin/androidx/compose/material3/TooltipBox.composable.md.txt, "will handle long press and, mouse hover, and keyboard focus to trigger the tooltip"

Touch: long-press; desktop: hover and focus. Do not add a separate hover handler.

### TIP-03: Use `PlainTooltip` for a short label; use `RichTooltip` (title, text, action) only when more explanation or an action is needed.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/tooltips/guidelines, "Rich tooltips are best used for longer text like definitions or explanations."
- Source: https://developer.android.com/reference/kotlin/androidx/compose/material3/RichTooltip.composable.md.txt, "Rich text tooltip that allows the user to pass in a title, text, and action."

### TIP-04: Keep plain tooltips to one short line (within 200.dp width) and rich tooltips within 320.dp.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/tooltips/guidelines, "Avoid wrapping text to multiple lines or including many pieces of information"
- Source: https://github.com/androidx/androidx/blob/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/Tooltip.kt, "plainTooltipMaxWidth: Dp = 200.dp" and "richTooltipMaxWidth: Dp = 320.dp"

### TIP-05: Do not put critical information only in a tooltip; use a dialog for that. Do not add a plain tooltip to an element that already has label text.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/tooltips/guidelines, "Don't hide critical information within tooltips as it's easy to miss."
- Source: https://m3.material.io/components/tooltips/guidelines, "Plain tooltips aren't needed when the UI element already has label text"

### TIP-06: Place a plain tooltip above its element (4dp away from a button, 8dp from text; below it in an app bar) and keep it from covering the element.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/tooltips/guidelines, "By default, plain tooltips are positioned directly above the parent element."
- Source: https://m3.material.io/components/tooltips/guidelines, "Tooltips shouldn't cover the parent element."

Rich tooltips default to the bottom right of the element; on desktop a tooltip may be centred below it.

### TIP-07: Show one tooltip at a time and hide a transient tooltip 1.5 seconds after the pointer leaves its target.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/tooltips/guidelines, "disappear 1.5 seconds after navigating away from the target region."

### TIP-08: Show a persistent rich tooltip only on click or tap, or on page load for a new feature; never on an icon button.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/tooltips/guidelines, "Don't use a persistent rich tooltip on icon buttons"

### TIP-09: Limit a rich tooltip to an optional one-line subhead, supporting text and at most two text buttons, side by side.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/tooltips/guidelines, "Rich tooltips can have up to two text buttons"

### TIP-10: Do not trap keyboard or screen-reader focus in a rich tooltip and do not let a tooltip hide needed information.

- Scope: `all`; window: `any`
- Level: `must`
- Check: `review`
- Source: https://m3.material.io/components/tooltips/accessibility, "Avoid trapping screen reader and keyboard focus on rich tooltips."

Give the container the Tooltip role on web.

## Lists

### LIST-01: Use `ListItem` for list rows and pick one-, two- or three-line templates consistently across a list.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/lists/guidelines, "Limit supporting text to one to three lines"
- Source: https://developer.android.com/reference/kotlin/androidx/compose/material3/ListItem.composable.md.txt, "One-line list items have a singular line of headline content. Two-line list items additionally have either supporting or overline content."

### LIST-02: Keep list items short, ordered logically and consistent in icon, text and action placement.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/lists/guidelines, "Place supporting visuals and primary text in the same position in each list item. Don't vary the position of elements within a list."
- Source: https://github.com/material-components/material-components-android/blob/master/docs/components/List.md, "Order list items in logical ways (like alphabetical or numerical)" and "Show icons, text, and actions in a consistent format"

### LIST-03: Use the interactive `ListItem` overloads (click, selectable) for clickable rows rather than wrapping a non-interactive `ListItem` in a custom clickable.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/lists/guidelines, "In a single-action list, the entire list item performs one action, such as navigating to a new page."
- Source: https://developer.android.com/reference/kotlin/androidx/compose/material3/ListItem.composable.md.txt, "This overload of `ListItem` does not handle any interaction events. See other overloads for handling general click actions, single-selection, or multi-selection interactions."

### LIST-04: Use one selection control per item and one selection mode per list: checkboxes for multiple items, radio buttons for one, switches for settings.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/lists/specs, "For selection lists, use only one selection interaction per list item."
- Source: https://m3.material.io/components/lists/specs, "A list can have only one selection mode at a time."

### LIST-05: Show a selected list item with more than colour, for example a checkmark plus a filled container.

- Scope: `all`; window: `any`
- Level: `must`
- Check: `review`
- Source: https://m3.material.io/components/lists/accessibility, "Use two visual cues to show a list item is selected, like a leading checkmark and filled color"

### LIST-06: Run lists edge to edge in compact windows and show list and detail side by side in medium and expanded windows.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/lists/guidelines, "Lists should extend edge-to-edge in compact windows. Selecting a list item should open a page with the details."
- Source: https://m3.material.io/components/lists/guidelines, "On larger screens, a list-detail view can be more appropriate"

### LIST-07: Keep line length to roughly 40 to 60 characters, up to 120 on large screens, by adjusting margins or using columns.

- Scope: `all`; window: `expanded`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/lists/guidelines, "The ideal line length for text is typically between 40 to 60 characters, but large-screen devices can accommodate up to 120 characters per line."

### LIST-08: Keep list item targets at 48dp or larger and use standard list item padding in custom slots.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/lists/specs, "Target size must be at least 48x48dp"

### LIST-09: Use gaps for contained lists and dividers only for uncontained or complex lists that need stronger separation.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/lists/guidelines, "Use gaps for contained lists."

### LIST-10: Give a swipe-to-reveal list item an alternative such as a more icon, tap or long press; swipe-to-reveal is Android only.

- Scope: `android`; window: `any`
- Level: `must`
- Check: `review`
- Source: https://m3.material.io/components/lists/accessibility, "List items that can be swiped should include alternative ways to access hidden actions, such as a more icon."

### LIST-11: Support keyboard use: Tab focuses the first (or selected) item, arrows move between items, Space or Enter activate.

- Scope: `desktop`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/lists/accessibility, "The first element in a list should always receive focus, unless the list has a selected element."

### LIST-12: In a multi-action item let the primary action take most of the width and put supplementary actions, such as a bookmark or menu, in the trailing position.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/lists/guidelines, "Place supplementary actions, like a bookmark or menu, in the trailing position."

### LIST-13: Prefer the expressive list over the baseline list for new designs.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/lists/specs, "Lists (baseline) Available Not recommended. Use expressive lists instead."

## Snackbars

### SNACK-01: Show transient feedback through `SnackbarHostState.showSnackbar` in a `SnackbarHost`; do not block the user.

- Scope: `all`; window: `any`
- Level: `must`
- Check: `review`
- Source: https://m3.material.io/components/snackbar/guidelines, "Snackbars communicate messages that are minimally interruptive and don't require user action."
- Source: https://developer.android.com/reference/kotlin/androidx/compose/material3/Snackbar.composable.md.txt, "They shouldn't interrupt the user experience, and they don't require user input to disappear."

### SNACK-02: Show one snackbar at a time and never stack them; queue the rest, or let one with updated information replace an outdated one.

- Scope: `all`; window: `any`
- Level: `must`
- Check: `review`
- Source: https://m3.material.io/components/snackbar/guidelines, "Consecutive snackbars must appear one at a time."
- Source: https://github.com/material-components/material-components-android/blob/master/docs/components/Snackbar.md, "Only one snackbar will be shown at a time."

`SnackbarHostState` queues `showSnackbar` calls.

### SNACK-03: Offer at most one action, for undo or retry.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/snackbar/guidelines, "A snackbar can contain a single action."
- Source: https://github.com/material-components/material-components-android/blob/master/docs/components/Snackbar.md, "Snackbars can also offer the ability to perform an action, such as undoing an action that was just taken, or retrying an action that had failed."

`showSnackbar(actionLabel = ...)` takes a single `actionLabel`; handle `SnackbarResult.ActionPerformed`.

### SNACK-04: Do not let a snackbar with an action time out on its own; use `SnackbarDuration.Indefinite`; a dismiss or close action is optional.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `script` (platform.py)
- Source: https://m3.material.io/components/snackbar/guidelines, "Snackbars with actions should remain on the screen until the user takes an action on the snackbar, or dismisses it."
- Source: https://developer.android.com/reference/kotlin/androidx/compose/material3/Snackbar.composable.md.txt, "Snackbars with an action should not timeout or self-dismiss until the user performs another action."

KDoc: with `Indefinite` "it's recommended to display an additional close affordance action" (`withDismissAction = true`). Desktop keyboard focus movement is not an action.

### SNACK-05: Keep the message short and cap the container at 600.dp wide.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/snackbar/guidelines, "snackbars should scale horizontally to accommodate longer text strings"
- Source: https://github.com/androidx/androidx/blob/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/Snackbar.kt, "ContainerMaxWidth get() = 600.dp"

KDoc: "Snackbars provide brief messages about app processes at the bottom of the screen."

### SNACK-06: Let a snackbar without an action auto-dismiss after 4 to 10 seconds; on web also give the same feedback inline.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/snackbar/guidelines, "Snackbars without actions can auto-dismiss after 4–10 seconds, depending on platform."
- Source: https://m3.material.io/components/snackbar/accessibility, "Information in auto-dismissing snackbars must also be communicated inline or near the action that triggered the snackbar."

Snackbar accessibility page rendered; the inline-feedback sentence appears on both pages.

### SNACK-07: Place a snackbar at the bottom above a FAB, never in front of a FAB or navigation, and keep it from covering a focused element.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/snackbar/guidelines, "Snackbars should appear above FABs"
- Source: https://m3.material.io/components/snackbar/guidelines, "Don't let the snackbar fully cover elements in focus"

### SNACK-08: Do not put an icon, styled text or inline link in a snackbar, and use a text button, not a filled or elevated one, for its action.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/snackbar/guidelines, "Avoid adding icons to snackbars."
- Source: https://m3.material.io/components/snackbar/guidelines, "Don't use a filled or elevated button in a snackbar, as it draws too much attention"

### SNACK-09: In compact windows allow a snackbar one or two lines (48dp to 64dp high); keep it to one line where possible.

- Scope: `all`; window: `compact`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/snackbar/guidelines, "snackbars should expand vertically from 48dp to 64dp to accommodate one or two lines of text"
- Source: https://m3.material.io/components/snackbar/guidelines, "Keep the snackbar text label to one line long when possible"

### SNACK-10: Announce a snackbar through a polite live region without moving focus or trapping it; Escape dismisses a focused snackbar.

- Scope: `all`; window: `any`
- Level: `must`
- Check: `review`
- Source: https://m3.material.io/components/snackbar/accessibility, "When a snackbar appears, announce the message but don't move focus."
- Source: https://m3.material.io/components/snackbar/accessibility, "Esc Dismisses the snackbar when in focus"

### SNACK-11: Do not animate other components, such as the FAB, along with a snackbar; a snackbar must not be the only way to reach a core use case.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/snackbar/guidelines, "Don't animate other components along with snackbar animations, such as the floating action button"
- Source: https://m3.material.io/components/snackbar/guidelines, "Snackbars shouldn't be the only way to access a core use case, to make an app usable."

### SEARCH-01: Use `SearchBar` with `ExpandedFullScreenSearchBar` on compact windows, and `DockedSearchBar` / `ExpandedDockedSearchBar` on large windows and desktop.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/search/guidelines, "Search suggestions or results should swap from full-screen in compact windows to docked in larger breakpoints"
- Source: https://developer.android.com/reference/kotlin/androidx/compose/material3/SearchBar.composable.md.txt, "If this expansion behavior is undesirable, for example on large tablet screens, `DockedSearchBar` can be used instead."

### SEARCH-02: Pair a collapsed `SearchBar` with an expanded search view that shows suggestions or results.

- Scope: `all`; window: `any`
- Level: `must`
- Check: `review`
- Source: https://m3.material.io/components/search/guidelines, "When focused, a search bar expands to show search suggestions or results in a list"
- Source: https://developer.android.com/reference/kotlin/androidx/compose/material3/SearchBar.composable.md.txt, "It should be used in conjunction with an `ExpandedFullScreenSearchBar` or `ExpandedDockedSearchBar` to display search results when expanded."

### SEARCH-03: Keep the search bar persistent and prominent at the top of the screen; the search view is a full-screen modal opened from it or a search icon.

- Scope: `all`; window: `compact`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/search/guidelines, "A search bar is typically placed at the top of a screen to remain prominent and accessible."
- Source: https://github.com/material-components/material-components-android/blob/master/docs/components/Search.md, "Search bar** is a persistent and prominent search field at the top of the screen and **search view** is a full-screen modal typically opened by selecting a search icon."

### SEARCH-04: Choose the search entry point by role: a search bar for a specific view, a search app bar when search is the primary global function, a search icon button when it is secondary.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/search/guidelines, "variant when search is the primary, global function"

### SEARCH-05: Use at most two trailing icons in a search bar, or an avatar plus one icon button.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/search/guidelines, "Use a maximum of two trailing icons"

### SEARCH-06: Use the hinted search text (for example "Search your messages") as the accessibility label; use the Text field role on Android.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/search/accessibility, "The hinted search text should be used as the accessibility label describing the search bar."

### SEARCH-07: Announce search suggestions and results to screen readers when they appear.

- Scope: `all`; window: `any`
- Level: `must`
- Check: `review`
- Source: https://m3.material.io/components/search/accessibility, "When search suggestions and results appear, the screen reader must announce the change."

### SEARCH-08: Size a search bar 56dp high and 360dp to 720dp wide; a docked results container is 240dp to two thirds of the screen high.

- Scope: `all`; window: `medium`, `expanded`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/search/specs, "Container Width Min: 360dp, max: 720dp Height 56dp"
- Source: https://m3.material.io/components/search/specs, "Height Min: 240dp, max: 2/3 of screen height"

### SEARCH-09: Give a search bar the surface container high colour, and keep it more than one surface-container step from its background.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/search/guidelines, "Search bars use the surface container high color role"

### SEARCH-10: Run a search on Enter or on choosing a suggestion; arrows move between results; the back icon releases focus and returns the bar to rest.

- Scope: `desktop`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/search/guidelines, "Type a query and press Enter"
- Source: https://m3.material.io/components/search/accessibility, "Arrows Navigate between search result items"

## Tabs

### TAB-01: Use `PrimaryTabRow` for the main content destinations under a top app bar.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `script` (platform.py)
- Source: https://m3.material.io/components/tabs/guidelines, "Primary tabs display an app's main content destinations."
- Source: https://developer.android.com/reference/kotlin/androidx/compose/material3/PrimaryTabRow.composable.md.txt, "Primary tabs are placed at the top of the content pane under a top app bar. They display the main content destinations."

### TAB-02: Use `SecondaryTabRow` inside a content area to separate related content one level down, not for top-level destinations.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/tabs/guidelines, "Secondary tabs are used within a content area to further separate related content and establish hierarchy."
- Source: https://developer.android.com/reference/kotlin/androidx/compose/material3/SecondaryTabRow.composable.md.txt, "Secondary tabs are used within a content area to further separate related content and establish hierarchy."

### TAB-03: Use fixed tabs (`PrimaryTabRow`/`SecondaryTabRow`) for a small related set; use scrollable tab rows only when tabs do not fit.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/tabs/guidelines, "When a set of tabs cannot fit on screen, use scrollable tabs."
- Source: https://developer.android.com/reference/kotlin/androidx/compose/material3/PrimaryTabRow.composable.md.txt, "Fixed tabs display all tabs in a set simultaneously. They are best for switching between related content quickly"

### TAB-04: Keep tab height at 48.dp for text-only tabs and 64.dp (M3 spec) for tabs with both text and icon.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/tabs/specs, "Container height (label text only) 48dp Container height (icon and label text) 64dp"
- Source: https://github.com/material-components/material-components-android/blob/master/docs/components/Tabs.md, "**Height** ... `48dp` (inline text) or `72dp` (non-inline text and icon)"

Differs from the M3 spec: MDC says 72dp and Compose source has `LargeTabHeight get() = 72.dp`; the M3 specs page says 64dp.

### TAB-05: Allow switching by swipe on touch; on desktop keep tabs clickable and keyboard reachable.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/tabs/guidelines, "To navigate between fixed tabs, tap an individual tab, or swipe left or right in the content area."
- Source: https://developer.android.com/reference/kotlin/androidx/compose/material3/SecondaryTabRow.composable.md.txt, "To navigate between fixed tabs, tap an individual tab, or swipe left or right in the content area."

### TAB-06: Use no more than four fixed tabs; use scrollable tabs when more are needed.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/tabs/guidelines, "Avoid using more than four tabs at once. At five or more tabs, the container becomes cramped."

### TAB-07: Use tabs for related content, not for sequential content that must be read in order.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/tabs/guidelines, "Don't use tabs to move through sequential content that needs to be read in a particular order."

### TAB-08: Give every tab an icon and a label, or none of them; do not mix tabs that have both with tabs that have only text.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/tabs/guidelines, "Don't use tabs with both icons and text labels on only some tabs, but not others"

### TAB-09: Offset the first tab of a scrollable set 52dp from the leading edge and avoid truncating labels.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/tabs/guidelines, "Offset the first scrollable tab 52dp from the leading edge so it's clear that more content is available"

### TAB-10: Place secondary tabs below primary tabs, never above them.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/tabs/guidelines, "Secondary tabs display related content within a content area. They're always placed below primary tabs."

### TAB-11: Do not loop a scrollable tab set; do not use Space or Enter to move between tabs (arrows move, Space or Enter activate).

- Scope: `desktop`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/tabs/accessibility, "It's not recommended to loop a tab set where it scrolls infinitely."
- Source: https://m3.material.io/components/tabs/accessibility, "Don't use Space/Enter for navigating tabs."

### TAB-12: Draw the active tab indicator 3dp high on primary tabs and 2dp on secondary tabs, at least 24dp long, with a 1dp divider under the container.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/tabs/specs, "Primary active indicator height 3dp Secondary active indicator height 2dp"

### TAB-13: Limit a tab badge to four characters including a plus, and clear it once the content is viewed.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/tabs/guidelines, "Limit badge content to four characters, including a "+"."

### TAB-14: Do not scroll tabs behind an app bar; a tab bar attached to another component moves with it as one unit. Do not put other swipeable content in a tabbed content area.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/components/tabs/guidelines, "Don't scroll tabs behind an app bar."
- Source: https://m3.material.io/components/tabs/guidelines, "Avoid placing swipeable items in the content area of a UI that has tabs"

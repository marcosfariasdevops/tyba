# Accessibility rules

Prefix `A11Y-`. Sources: the Material 3 accessibility pages (https://m3.material.io/foundations/designing/color-contrast and its siblings), WCAG 2.2 (https://www.w3.org/TR/WCAG22/), Android Compose accessibility pages, Compose Multiplatform accessibility pages, the Android Material 3 theming page.
WCAG sizes are in CSS pixels; in Compose treat 1 CSS px as 1 dp.

## Contrast

### A11Y-01: Give text a contrast ratio of at least 4.5:1 against its background.

- Scope: `all`; window: `any`
- Level: `must`
- Check: `script` (contrast.py)
- Source: https://m3.material.io/foundations/designing/color-contrast, Small text: "At least 4.5:1 against the background"
- Source: https://www.w3.org/TR/WCAG22/, "The visual presentation of text and images of text has a contrast ratio of at least 4.5:1."

Applies to every `Text`, including disabled-looking secondary text that still carries information. Measure the rendered colors, including alpha.

### A11Y-02: Give large text a contrast ratio of at least 3:1; large text is 18pt, or 14pt bold, and up.

- Scope: `all`; window: `any`
- Level: `must`
- Check: `review`
- Source: https://m3.material.io/foundations/designing/color-contrast, "Large text (at 14 pt bold/18 pt regular and up) and graphics: At least 3:1 against the background"
- Source: https://www.w3.org/TR/WCAG22/, "Large-scale text and images of large-scale text have a contrast ratio of at least 3:1;" and the definition "large scale (text): with at least 18 point or 14 point bold or font size that would yield equivalent size for Chinese, Japanese and Korean (CJK) fonts"

In Compose, 18pt is 24sp and 14pt bold is about 18.7sp bold (1pt = 1.333 CSS px). M3 states the thresholds in pt only and gives no pt-to-sp figure, so this conversion is ours. Anything smaller is normal text and needs A11Y-01.

### A11Y-03: Give icons, control boundaries and other meaningful graphics a contrast ratio of at least 3:1 against adjacent colors.

- Scope: `all`; window: `any`
- Level: `must`
- Check: `script` (contrast.py)
- Source: https://m3.material.io/foundations/designing/color-contrast, "Some non-text elements, such as button containers, should meet a contrast ratio of 3:1 between their container color and the color of their background."
- Source: https://www.w3.org/TR/WCAG22/, "The visual presentation of the following have a contrast ratio of at least 3:1 against adjacent color(s): User Interface Components: Visual information required to identify user interface components and states, except for inactive components or where the appearance of the component is determined by the user agent and not modified by the author; Graphical Objects: Parts of graphics required to understand the content, except when a particular presentation of graphics is essential to the information being conveyed."

Covers text-field outlines, checkbox and switch tracks, slider tracks, focus indicators, icons that carry meaning. Does not apply to decorative graphics or to disabled components (M3: "Disabled states do not need to meet contrast requirements.").

### A11Y-04: Pair each container color role with its matching on-color role.

- Scope: `all`; window: `any`
- Level: `must`
- Check: `script` (contrast.py)
- Source: https://developer.android.com/develop/ui/compose/designsystems/material3, "Use on-primary on top of primary, and on-primary-container on top of primary-container"

Flag `containerColor = X` with `contentColor = onY` where X and Y are different roles (the page's bad example is `tertiaryContainer` with `primaryContainer`). Prefer `contentColorFor(...)`.

### A11Y-05: Do not hard-code `Color(0x...)` for text or icon tint in screens; take colors from `MaterialTheme.colorScheme`.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `script` (tokens.py)
- Source: https://developer.android.com/develop/ui/compose/designsystems/material3, "All Material components and dynamic theming already use the above color roles from a set of tonal palettes, selected to meet accessibility requirements."

Literal colors bypass the tonal palettes and dark theme. Allowed in the theme definition itself.

### A11Y-06: Check contrast in both light and dark themes.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `script` (contrast.py)
- Source: https://developer.android.com/develop/ui/compose/designsystems/material3, "To support light and dark themes, use `isSystemInDarkTheme()`."

A color that passes in one theme can fail in the other, especially custom emphasis colors and alpha overlays.

### A11Y-07: Do not convey information by color alone; add text, an icon, a shape or a state description.

- Scope: `all`; window: `any`
- Level: `must`
- Check: `review`
- Source: https://m3.material.io/foundations/designing/structure, "To emphasize which information is important, multiple visual and textual cues like color, shape, text, and motion add clarity."
- Source: https://www.w3.org/TR/WCAG22/, "Color is not used as the only visual means of conveying information, indicating an action, prompting a response, or distinguishing a visual element."

Errors, selected state, status dots and chart series need a second cue. For errors also set `semantics { error("...") }` (A11Y-17).

## Touch and pointer targets

### A11Y-08: Make every touch target at least 48dp by 48dp.

- Scope: `android`; window: `any`
- Level: `must`
- Check: `script` (a11y.py)
- Source: https://m3.material.io/foundations/designing/structure, "For most platforms, consider making touch targets at least 48 x 48dp."
- Source: https://developer.android.com/develop/ui/compose/accessibility/api-defaults, "set the minimum size to 48dp"

Flag `.clickable`, `.toggleable`, `.selectable` on a node with `.size(<48.dp)` and no `minimumInteractiveComponentSize()`. `must` although M3 writes "consider": Compose applies the 48dp minimum to Material components by default and the Android accessibility guidance treats it as the minimum. `commonMain` UI counts as touch UI, since it runs on Android.

### A11Y-09: Keep a small visual element and still reserve 48dp with `Modifier.minimumInteractiveComponentSize()`.

- Scope: `all`; window: `any`
- Level: `must`
- Check: `review`
- Source: https://m3.material.io/foundations/designing/structure, "an icon may appear to be 24 x 24dp, but the padding surrounding it comprises the full 48 x 48dp touch target."
- Source: https://developer.android.com/develop/ui/compose/accessibility/api-defaults, "It reserves at least 48 dp of layout space in each dimension and centers the element in that space"

Put it before any size modifier: "a size modifier before it limits the space that it can reserve."

### A11Y-10: Do not set a custom `LocalMinimumInteractiveComponentSize` below 48.dp on touch UIs.

- Scope: `android`; window: `any`
- Level: `should`
- Check: `script` (a11y.py)
- Source: https://developer.android.com/develop/ui/compose/accessibility/api-defaults, "Material components such as `Checkbox` use this modifier internally."

Providing a smaller value shrinks every Material component below the guideline. Allowed on desktop (see A11Y-11).

### A11Y-11: Make pointer targets at least 24dp by 24dp on desktop, unless an exception applies; 48dp stays the target for touch.

- Scope: `desktop`; window: `any`
- Level: `must`
- Check: `script` (a11y.py)
- Source: https://m3.material.io/foundations/designing/structure, "Consider making pointer targets minimums 44 x 44dp."
- Source: https://www.w3.org/TR/WCAG22/, "The size of the target for pointer inputs is at least 24 by 24 CSS pixels, except when:" (Spacing, Equivalent, Inline, User Agent Control, Essential)

The WCAG floor; M3's 44dp recommendation is A11Y-48. Exceptions: spacing (a 24px circle around the undersized target does not touch another target), an equivalent control, inline text links, user-agent controls, essential presentation. Prefer 32dp or more so a dense layout stays usable.

### A11Y-12: Do not place two clickable areas so close that their touch areas overlap.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/foundations/designing/structure, "In most cases, targets separated by 8dp of space or more promote balanced information density and usability."
- Source: https://developer.android.com/develop/ui/compose/accessibility/api-defaults, "To prevent possible overlap between touch areas of different composables, always use a large enough minimum size for the composable."

## Labels and semantics

### A11Y-13: Give every `Icon` and `Image` a localized `contentDescription`, or `null` when it is purely decorative.

- Scope: `all`; window: `any`
- Level: `must`
- Check: `script` (a11y.py)
- Source: https://m3.material.io/foundations/designing/elements, "Interactive icons or buttons with no visible text or not enough context in the text (for example, an edit button with a pencil icon)" need labels
- Source: https://developer.android.com/develop/ui/compose/accessibility/api-defaults, "The `contentDescription` parameter describes a graphic element. Use a localized string, as it is visible to the user."

Use `stringResource(...)` (or `Res.string` in Compose Multiplatform), not a literal. Flag a missing argument; `contentDescription = null` is valid only with A11Y-14.

### A11Y-14: Set `contentDescription = null` on decorative graphics and on icons next to a text label that already says the same thing.

- Scope: `all`; window: `any`
- Level: `must`
- Check: `review`
- Source: https://m3.material.io/foundations/designing/elements, "Decorative icons and images that don't enhance the experience for a visually-impaired user should be annotated as decorative in order to hide them in code."
- Source: https://developer.android.com/develop/ui/compose/accessibility/api-defaults, "When you set the `contentDescription` parameter to `null`, you indicate to the Android framework that this element does not have associated actions or state."

Do not repeat the label: a `Button` with `Icon` plus `Text("Like")` takes `contentDescription = null` on the icon.

### A11Y-15: Do not add a `contentDescription` to the clickable or toggleable parent when its children already describe it; put the action label in `onClickLabel`.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://developer.android.com/develop/ui/compose/accessibility/api-defaults, "`clickable` and `toggleable` merge their children's semantics by default, so that the component is treated as one logical entity."

Use `clickable(onClickLabel = "Open this article")` so the screen reader says "Double tap to open this article" rather than "activate".

### A11Y-16: Use the Material or Foundation interaction modifiers (`clickable`, `toggleable`, `selectable`, `triStateToggleable`) with a `role`, instead of `pointerInput` tap detectors.

- Scope: `all`; window: `any`
- Level: `must`
- Check: `review`
- Source: https://m3.material.io/foundations/designing/elements, "For non-web, assign roles based on your design system components (button, slider, menu, etc.)"
- Source: https://developer.android.com/develop/ui/compose/accessibility/api-defaults, "make heavy use of Foundation modifiers, as these include built-in accessibility considerations"

Flag `detectTapGestures` or `pointerInput` used as the only click handler with no `semantics { onClick(...) }`. Pass `role = Role.Button`, `Role.Checkbox`, `Role.Switch`, `Role.RadioButton`, `Role.Tab` where it applies.

### A11Y-17: Mark errors, state and dynamic changes with semantics: `error(...)`, `stateDescription`, `liveRegion`.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/foundations/designing/elements, Visual elements that need labels include "Visual cues (including progress bars and error handling)"
- Source: https://developer.android.com/develop/ui/compose/accessibility/semantics, "Alert-like components can be marked with the `liveRegion` semantics property."

Use `LiveRegionMode.Polite` for most alerts; `Assertive` only for time-sensitive content; never on frequently updating content such as a countdown or a player position.

### A11Y-18: Mark section titles with `Modifier.semantics { heading() }`.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/foundations/designing/structure, "Identify headings based on content hierarchy, rather than visual styling" (the page marks this web only)
- Source: https://developer.android.com/develop/ui/compose/accessibility/semantics, "indicate that your component is a `heading` by defining its semantics property"

Flag a `Text` styled `headlineX` or `titleX` that serves as a section title with no `heading()`.

### A11Y-19: Merge a logical group into one node with `Modifier.semantics(mergeDescendants = true) {}`; do not leave every child focusable alone.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://developer.android.com/develop/ui/compose/accessibility/merging-clearing, "accessibility services treat the component as one entity, and all semantics properties of the descendants are merged"

Typical: avatar plus name plus subtitle in a list row. A parent cannot merge children that have their own `clickable`.

### A11Y-20: Use `clearAndSetSemantics` sparingly, and only with replacement semantics; use `hideFromAccessibility()` for purely decorative or redundant nodes.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://developer.android.com/develop/ui/compose/accessibility/merging-clearing, "Because services receive no information when this API is set, it's better to use it sparingly."

An empty `clearAndSetSemantics {}` on interactive content hides it from screen readers, from testing and from automation.

### A11Y-21: Give every custom low-level composable (Canvas, `Layout`) its own semantics.

- Scope: `all`; window: `any`
- Level: `must`
- Check: `review`
- Source: https://developer.android.com/develop/ui/compose/accessibility/semantics, "when you're adding custom low-level composables, you have to manually provide its semantics"

Set `role`, `contentDescription`/`text`, `stateDescription`, and `progressBarRangeInfo` for custom sliders and progress bars.

### A11Y-22: Offer a custom accessibility action as an alternative to swipe and drag gestures.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://developer.android.com/develop/ui/compose/accessibility/semantics, "Custom actions can be used for more complex touchscreen gestures, like swipe to dismiss or drag and drop"

Use `semantics { customActions = listOf(CustomAccessibilityAction(label) { ...; true }) }`.

## Focus and keyboard

### A11Y-23: Make every interactive element reachable and operable with the keyboard (Tab, Shift+Tab, arrows, Enter, Space).

- Scope: `all`; window: `any`
- Level: `must`
- Check: `review`
- Source: https://m3.material.io/foundations/designing/flow, "People should be able to navigate and interact with your app without the use of a traditional mouse or touch screen."
- Source: https://www.w3.org/TR/WCAG22/, "All functionality of the content is operable through a keyboard interface without requiring specific timings for individual keystrokes, except where the underlying function requires input that depends on the path of the user's movement and not just the endpoints."

Desktop and tablets with a keyboard depend on this. Do not handle activation only through `pointerInput` (A11Y-16).

### A11Y-24: Do not combine `focusable()` and `clickable` on the same element.

- Scope: `all`; window: `any`
- Level: `must`
- Check: `script` (a11y.py)
- Source: https://developer.android.com/develop/ui/compose/touch-input/focus/focus-target, "Don't use the `focusable` modifier and the `clickable` modifier at the same time. It leads to incorrect behavior because it creates two independent focus targets."

`clickable` is already a focus target. Use `focusable()` alone only for non-clickable targets.

### A11Y-25: Keep a visible focus indicator on every focus target; do not remove the default indication.

- Scope: `all`; window: `any`
- Level: `must`
- Check: `review`
- Source: https://www.w3.org/TR/WCAG22/, "Any keyboard operable user interface has a mode of operation where the keyboard focus indicator is visible."

Flag `indication = null` on a `clickable` without a replacement `.indication(interactionSource, ripple())` or a custom focus indication. The indicator itself needs 3:1 (A11Y-03).

### A11Y-26: Keep focus order matching the reading order; fix it with `focusProperties`/`FocusRequester`, and screen-reader order with `isTraversalGroup`/`traversalIndex`.

- Scope: `all`; window: `any`
- Level: `must`
- Check: `review`
- Source: https://m3.material.io/foundations/designing/flow, "Use the defaults unless you have a UX pattern or custom component that breaks from the default pattern."
- Source: https://www.w3.org/TR/WCAG22/, "focusable components receive focus in an order that preserves meaning and operability."

Default is appearance order. `traversalIndex` has effect only on a focusable node or a node under `isTraversalGroup = true`.

### A11Y-27: Place initial focus on the element the user most likely uses, and restore focus after a dialog closes.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/foundations/designing/flow, "When the user closes or cancels the dialog, focus returns to the interactive element that initiated the action"
- Source: https://developer.android.com/develop/ui/compose/touch-input/focus, "Logical initial focus: Place the initial focus on the element users are most likely to interact with when entering a screen."

Request focus from `LaunchedEffect(Unit)`.

### A11Y-28: Do not trap focus in multiline text fields; handle Tab through `onPreviewKeyEvent` + `moveFocus` only when the design needs it.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://developer.android.com/develop/ui/compose/touch-input/focus/focus-in-text-fields, "Pressing the Tab key inserts a tab character (`\t`) into the text buffer instead of moving focus."

Shift+Tab always moves focus backward. Single-line fields already let Tab advance.

## Text scaling

### A11Y-29: Size text in `sp`, never `dp` or `px`.

- Scope: `all`; window: `any`
- Level: `must`
- Check: `script` (a11y.py)
- Source: https://m3.material.io/foundations/writing/text-resizing, "Text and line height scale up proportionally, multiplied by scale value"
- Source: https://developer.android.com/develop/ui/compose/accessibility/scalable-content, "Only affects text elements. The overall layout and non-text components stay the same size."

The font scale applies to `sp` only (derived from the page: font scaling changes text). Flag `fontSize = <n>.dp`, `.toDp()` on text size, and `fontSize` in `px`. Prefer `MaterialTheme.typography` styles (sp-based).

### A11Y-30: Do not fix the height of a container that holds text; use `heightIn(min = ...)`, wrap content, and allow wrapping.

- Scope: `all`; window: `any`
- Level: `must`
- Check: `review`
- Source: https://m3.material.io/foundations/writing/text-resizing, "Resizing containers can prevent text from overlapping, clipping, or truncating."
- Source: https://developer.android.com/develop/ui/compose/accessibility/scalable-content, "Check that your app's layouts adapt correctly without breaking, overlapping, or hiding content."

Flag `.height(<n>.dp)` or `.size(...)` on a parent of `Text`, and `maxLines = 1` without `overflow` on essential content. WCAG 1.4.4 requires text to resize "up to 200 percent" (https://www.w3.org/TR/WCAG22/).

### A11Y-31: Do not override `LocalDensity` to pin `fontScale = 1f`.

- Scope: `all`; window: `any`
- Level: `must`
- Check: `script` (a11y.py)
- Source: https://m3.material.io/foundations/writing/text-resizing, "People with low vision or those who prefer large text must be able to scale up the size of text in a UI."
- Source: https://developer.android.com/develop/ui/compose/accessibility/scalable-content, "Test your UI against both in-app scaling and system-wide font or display settings."

Flag `Density(density, fontScale = 1f)` that ignores the user's value. Scaling the factor up is fine (as in the page's own examples).

### A11Y-32: Test layouts at the largest font scale and with long strings.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/foundations/writing/text-resizing, "UIs should support a minimum text increase of 200%."
- Source: https://developer.android.com/develop/ui/compose/accessibility/scalable-content, "Build for all scales: Test your UI against both in-app scaling and system-wide font or display settings."

## Desktop assistive technology

### A11Y-33: Provide semantics on desktop, and know the platform support: macOS full, Windows through Java Access Bridge, Linux not supported.

- Scope: `desktop`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://kotlinlang.org/docs/multiplatform/compose-desktop-accessibility.html, "Windows: Supported via Java Access Bridge" and "Linux: Not supported"

Because Linux has no screen reader support, keyboard operability (A11Y-23) and visible focus (A11Y-25) carry more weight there. Windows packages need `modules("jdk.accessibility")`.

### A11Y-34: When the OS does not control text size, offer in-app text size multipliers such as 1.5x and 2x.

- Scope: `desktop`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/foundations/writing/text-resizing, "When text resizing isn't controlled by the device OS, offer multipliers such as 1.5x or 2x to allow users to increase the text size."

Scaled size is the default size times the multiplier: 14 at 1x becomes 28 at 2x.

### A11Y-35: Keep padding and spacing inside a component constant when text scales, and do not resize components that contain no text.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/foundations/writing/text-resizing, "Padding remains constant at 1x the default size"

Progress indicators, checkboxes and radio buttons are not affected by text resizing (M3 page, same section).

### A11Y-36: Reflow side-by-side controls into a stack and scroll vertically when enlarged text does not fit; do not require scrolling in both directions.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/foundations/writing/text-resizing, "Vertical scrolling is preferable to horizontal. Users should only be asked to scroll in one direction, rather than both vertically and horizontally."

Example from the page: two buttons side by side at 1x are stacked at 2x.

### A11Y-37: Show enlarged labels in a touch-and-hold tooltip for top app bars, navigation bars, navigation rails and fixed tabs.

- Scope: `android`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/foundations/writing/text-resizing, "Tooltips are the best choice for displaying enlarged text in:" Top app bar, Navigation bar, Navigation rail, Tabs when fixed to the top of a screen

The component text stays at 1x and the tooltip shows the scaled text.

### A11Y-38: Separate adjacent targets by at least 8dp.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/foundations/designing/structure, "In most cases, targets separated by 8dp of space or more promote balanced information density and usability."

Page example: 48dp touch targets with 8dp padding between them.

### A11Y-39: Use a combination of two or more keys for every keyboard shortcut by default.

- Scope: `desktop`; window: `any`
- Level: `must`
- Check: `review`
- Source: https://m3.material.io/foundations/designing/flow, "Keyboard shortcuts should use a combination of two or more keys by default."

Protects speech-input users from activating several shortcuts at once.

### A11Y-40: Document every custom keyboard shortcut in a tutorial, list or help page.

- Scope: `desktop`; window: `any`
- Level: `must`
- Check: `review`
- Source: https://m3.material.io/foundations/designing/flow, "Include a tutorial, list, or help center page of all custom keyboard shortcuts in your product."

### A11Y-41: For a single-key shortcut, remap it to include a non-printable key, or activate it only while its component has focus.

- Scope: `desktop`; window: `any`
- Level: `must`
- Check: `review`
- Source: https://m3.material.io/foundations/designing/flow, "(Most preferred) Remap the shortcut to include one or more non-printable keyboard keys." and "(Preferred) Activate the shortcut only when a relevant component is focused."

Turning the shortcut off is "Not preferred, only use as a temporary solution".

### A11Y-42: Group a collection of related interactive elements as one tab stop and traverse the sub-elements with arrow keys.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/foundations/designing/flow, "In the case of unique layouts and use cases, it can help to group a collection of interactive elements as one tab stop, and use arrow keys to traverse sub-elements"

Tab moves between elements, Shift+Tab reverses, arrow keys move inside a component, Enter activates.

### A11Y-43: Do not put the element role (button, menu) in an accessibility label.

- Scope: `all`; window: `any`
- Level: `must`
- Check: `review`
- Source: https://m3.material.io/foundations/designing/elements, "Do not use an element role (for example, button or menu) in your label."

The screen reader adds the role from the node role; a repeated one reads "Got it button button".

### A11Y-44: Write labels that describe the purpose of an icon, not its appearance.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/foundations/designing/elements, "The accessibility labels for these icons describe their purpose—NOT what the icon looks like (for example, "magnifying glass")"

Page example: "voice search".

### A11Y-45: Give a generic link or button text ("Learn more", repeated "Save") an accessibility label with more context.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/foundations/designing/elements, "Generic links (for example, "Learn more")" and "Buttons with generic text (for example, "Save" when there are multiple such buttons on a page)" need labels

### A11Y-46: Give a container in a cluster of components (a group of buttons) 3:1 contrast against the background; a standalone component such as a FAB does not need it.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/foundations/designing/color-contrast, "Elements that are clustered with others, such as a group of buttons, require the user to distinguish each one from the group. These elements benefit from 3:1 contrast between themselves and the background."

Standalone components "don't need to meet Material's minimum contrast of 3:1 between the container and background colors because of their prominence".

### A11Y-47: Order content in code so the screen reader reads it in the intended top-down order.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/foundations/designing/structure, "screen readers rely on the top-down structure of HTML on any platform (mobile or web)"

In Compose this is composition order; adjust with traversal semantics (A11Y-26).

### A11Y-48: Aim for 44dp by 44dp pointer targets on desktop where the layout allows; dense lists and toolbars may sit between 24dp and 44dp.

- Scope: `desktop`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/foundations/designing/structure, "Consider making pointer targets minimums 44 x 44dp."

A11Y-11 holds the 24dp floor. Not scripted: desktop UI is dense on purpose, so a size check would fire on every compact row.

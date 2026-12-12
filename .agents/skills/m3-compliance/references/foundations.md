# Foundations: color, type, shape, elevation, motion, Expressive

Sources: the first Source line of a rule is the m3.material.io page that states it (rendered in headless Chromium with `../scripts/m3page.py`); the second is the developer.android.com Compose page or the Material Components Android theming docs (GitHub) that give the Compose or View API and token values. Quotes are verbatim from pages read. The M3 site renders its type-token and spring-token tables collapsed, so type sizes and spring stiffness/damping values rest on the second source only.

## Color

### COLOR-01: Read colors from `MaterialTheme.colorScheme`, never from `Color(0x...)` literals in UI code.

- Scope: `all`; window: `any`
- Level: `must`
- Check: `script` (tokens.py)
- Source: https://m3.material.io/styles/color/roles, "If your product contains custom components, they'll need to be properly mapped to this set of color roles."
- Source: https://developer.android.com/develop/ui/compose/designsystems/material3, "You can access Material theme colors in your app via `MaterialTheme.colorScheme`"

Literals belong only in the theme file that builds the `ColorScheme`.

### COLOR-02: Pair `onPrimary` content with a `primary` container.

- Scope: `all`; window: `any`
- Level: `must`
- Check: `script` (contrast.py)
- Source: https://m3.material.io/styles/color/roles, "On – Roles starting with this term indicate a color for text or icons on top of its paired parent color."
- Source: https://developer.android.com/develop/ui/compose/designsystems/material3, "Use on-primary on top of primary, and on-primary-container on top of primary-container, and the same for other accent and neutral colors to provide accessible contrast to the user."

### COLOR-03: Pair `onPrimaryContainer` content with a `primaryContainer` container; the same on-X/X rule holds for secondary, tertiary and error.

- Scope: `all`; window: `any`
- Level: `must`
- Check: `script` (contrast.py)
- Source: https://m3.material.io/styles/color/roles, "To ensure accessible visual contrast in your app, apply colors only in the intended pairs or layering orders described in the following sections."
- Source: https://developer.android.com/develop/ui/compose/designsystems/material3, "Use on-primary on top of primary, and on-primary-container on top of primary-container"

### COLOR-04: Never mix roles across families, such as `primaryContainer` content on a `tertiaryContainer` background.

- Scope: `all`; window: `any`
- Level: `must`
- Check: `review`
- Source: https://m3.material.io/styles/color/roles, "Improper color mappings can produce unintended visual results and break accessibility."
- Source: https://developer.android.com/develop/ui/compose/designsystems/material3, "The use of a tertiary container on top of primary gives the user a poor contrast button"

The source marks `containerColor = tertiaryContainer` with `contentColor = primaryContainer` as the bad example.
The roles page marks `primary` + `primary container` + `secondary container` + `on surface` buttons as the Don't example: they become illegible as the contrast level changes.

### COLOR-05: Use `onSurface` or `onSurfaceVariant` for text and icons on `surface` and the `surfaceContainer*` roles.

- Scope: `all`; window: `any`
- Level: `must`
- Check: `review`
- Source: https://m3.material.io/styles/color/roles, "On surface: Text and icons against any surface or surface container color"
- Source: https://developer.android.com/develop/ui/compose/designsystems/material3, "surface can be used with on-surface-variant and surface-variant can be used with on-surface to provide different levels of emphasis."

`onSurfaceVariant` is the lower-emphasis alternative; the type page says "The default color for typography is on surface , although on surface variant is a strong alternative." (https://m3.material.io/styles/typography/applying-type).

### COLOR-06: Use the `surfaceContainerLowest`..`surfaceContainerHighest`, `surfaceDim` and `surfaceBright` roles to separate containers, not hand-tinted surfaces.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/styles/color/roles, "Surface container is the default role, but the others are especially helpful for creating hierarchy and nested containers in layouts for expanded screens"
- Source: https://github.com/material-components/material-components-android/blob/master/docs/theming/Color.md, "Material3 components will use the following tonal surface color roles by default (instead of elevation overlays"

Roles: `surfaceContainerLowest`, `surfaceContainerLow`, `surfaceContainer`, `surfaceContainerHigh`, `surfaceContainerHighest`, `surfaceDim`, `surfaceBright`.
`surfaceDim` and `surfaceBright` are add-on roles: "Most products won't need to use these add-on color roles." Keep the body area on `surface` and the navigation area on `surfaceContainer` at every breakpoint.

### COLOR-07: Use `outline` for borders that must be seen (text field outline) and `outlineVariant` for dividers and decorative strokes.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/styles/color/roles, "Outline: Important boundaries, such as a text field outline"
- Source: https://github.com/material-components/material-components-android/blob/master/docs/theming/Color.md, "Outline Variant           | colorOutlineVariant"

The Color table lists `colorOutline` and `colorOutlineVariant` as separate roles (light baseline neutral_variant50 and neutral_variant80).
The roles page adds: "Outline variant: Decorative elements, such as dividers, and when other elements provide 4.5:1 contrast".

### COLOR-08: Use `error`/`onError` and `errorContainer`/`onErrorContainer` for error state, as pairs.

- Scope: `all`; window: `any`
- Level: `must`
- Check: `review`
- Source: https://m3.material.io/styles/color/roles, "Use error roles to communicate error states, such as an incorrect password entered into a text field."
- Source: https://github.com/material-components/material-components-android/blob/master/docs/theming/Color.md, "Error Container           | colorErrorContainer"

Table pairs `colorError` with `colorOnError`, `colorErrorContainer` with `colorOnErrorContainer`.

### COLOR-09: Use `primary` for the main action and tint of active states; use `secondary` for less prominent components and `tertiary` for contrasting accents.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/styles/color/roles, "Primary roles are for important actions and elements needing the most emphasis, like a FAB to start a new message."
- Source: https://developer.android.com/develop/ui/compose/designsystems/material3, "Primary is the base color, used for main components like prominent buttons, active states, and the tint of elevated surfaces."

The roles page: secondary is for "elements that don't need immediate attention", tertiary for "smaller elements that need special emphasis but don't require immediate attention, such as a badge or notification".

### COLOR-10: Provide both a `lightColorScheme` and a `darkColorScheme`, and select with `isSystemInDarkTheme()`.

- Scope: `all`; window: `any`
- Level: `must`
- Check: `review`
- Source: https://m3.material.io/styles/color/system/how-the-system-works, "The same color roles are used in light and dark themes"
- Source: https://developer.android.com/develop/ui/compose/designsystems/material3, "To support light and dark themes, use `isSystemInDarkTheme()`."

### COLOR-11: Offer dynamic color on Android 12+ via `dynamicLightColorScheme`/`dynamicDarkColorScheme`, gated by an SDK check.

- Scope: `android`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/styles/color/dynamic/choosing-a-source, "Both types of dynamic color are accessible and personalized, so deciding which type to use is based on what's most important in the product: content or user preference."
- Source: https://developer.android.com/develop/ui/compose/designsystems/material3, "Dynamic color is available on Android 12 and above."

`Build.VERSION.SDK_INT >= Build.VERSION_CODES.S`.

### COLOR-12: Fall back to a custom light or dark `ColorScheme` when dynamic color is unavailable (API below 31, desktop).

- Scope: `all`; window: `any`
- Level: `must`
- Check: `review`
- Source: https://m3.material.io/styles/color/system/how-the-system-works, "The default static color scheme for Material products."
- Source: https://developer.android.com/develop/ui/compose/designsystems/material3, "If not, you should fall back to using a custom light or dark `ColorScheme`."

The page calls this the "Baseline static color" scheme; the app's fallback should be a complete static scheme, baseline or its own.

### COLOR-13: Express disabled state as the on-color with alpha, not a new literal color.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://developer.android.com/develop/ui/compose/designsystems/material3, "For disabled states in M3, it's still acceptable to use "on-x" (where x can be primary, secondary, surface etc.) colors with alpha values."

### COLOR-14: Customize component colors through the `*Defaults.colors(...)` builders using `MaterialTheme.colorScheme` roles.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/styles/color/roles, "Color roles are mapped to Material Components"
- Source: https://developer.android.com/develop/ui/compose/designsystems/material3, "Most components, like cards and buttons, provide a default object exposing color and elevation interfaces that can be modified to customize your component"

e.g. `CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)`.

### COLOR-15: Keep every foreground/background pair at WCAG contrast: 4.5:1 for small text, 3:1 for large text, icons and non-text UI.

- Scope: `all`; window: `any`
- Level: `must`
- Check: `review`
- Source: https://m3.material.io/styles/typography/applying-type, "3:1 for large text" and "4.5:1 for small text"
- Source: https://developer.android.com/develop/ui/compose/designsystems/material3, "Dynamic color is designed to meet accessibility standards for color contrast."

Custom schemes must keep the standard tone gaps; check the list under `## Color role pairs`. The M3 roles page says the role pairs "provide an accessible minimum 3:1 contrast"; medium contrast is 3:1 and high contrast 7:1 (https://m3.material.io/styles/color/system/how-the-system-works). Large text at 3:1 is the M3 site's value; the earlier text said 4.5:1 for all text.

### COLOR-16: Use `outlineVariant`, not `outline`, for dividers.

- Scope: `all`; window: `any`
- Level: `must`
- Check: `review`
- Source: https://m3.material.io/styles/color/roles, "for dividers since they have different contrast requirements. Instead, use outline variant"

### COLOR-17: Use `outlineVariant`, not `outline`, for components that contain multiple elements, such as cards.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/styles/color/roles, "Don’t use the outline color for components that contain multiple elements, such as cards. Instead, use outline variant"

### COLOR-18: Do not use `outlineVariant` to define the visual boundary of a target; use `outline` or another color with 3:1 contrast against the surface.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/styles/color/roles, "Don’t use the outline variant color to create visual hierarchy or define the visual boundary of targets."

Exception on the same page: chips and buttons may use `outlineVariant` for the border when the icons and text inside meet 4.5:1.

### COLOR-19: Use container roles only as fills for foreground elements such as buttons, never for text or icons.

- Scope: `all`; window: `any`
- Level: `must`
- Check: `review`
- Source: https://m3.material.io/styles/color/roles, "Container – Roles used as a fill color for foreground elements like buttons. They should not be used for text or icons."

### COLOR-20: Use `inverseSurface`, `inverseOnSurface` and `inversePrimary` together for components that reverse the surrounding UI (a snackbar), not as general colors.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/styles/color/roles, "Inverse roles are applied selectively to components to achieve colors that are the reverse of those in the surrounding UI, creating a contrasting effect."

Snackbar: `inverseSurface` background, `inverseOnSurface` text, `inversePrimary` text button.

### COLOR-21: Keep the surface color mapping of each layout region the same across breakpoints.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/styles/color/roles, "All color mappings – but especially surface colors – should remain the same for layout regions across"

Larger windows may add other surface container roles to the regions, as long as they are applied consistently.

### COLOR-22: Do not remap the error roles from the dynamic source; they are static and only follow light or dark theme.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/styles/color/roles, "Error is an example of a static color (it doesn't change even in dynamic color schemes)."

### COLOR-23: Use the fixed roles (`primaryFixed`, `onPrimaryFixed`, and siblings) only where a color must stay the same in light and dark theme, and never where contrast is needed.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/styles/color/roles, "Fixed colors don't change based on light or dark theme, so they're likely to cause contrast issues. Avoid using them where contrast is necessary."

Add-on roles: "Most products won't need to use these add-on color roles."

### COLOR-24: Build custom components from the standard role pairs so they hold up under the medium and high contrast levels.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/styles/color/system/how-the-system-works, "Custom components can support contrast levels by using Material's appropriate"

Example on the page: a custom volume slider with `primaryContainer` and `onPrimaryContainer`.

## Typography

### TYPE-01: Set text style from `MaterialTheme.typography.<role>`, not from ad-hoc `TextStyle(fontSize = ...)`.

- Scope: `all`; window: `any`
- Level: `must`
- Check: `script` (tokens.py)
- Source: https://m3.material.io/styles/typography/type-scale-tokens, "A type scale is a selection of type styles used across a product to ensure consistency."
- Source: https://developer.android.com/develop/ui/compose/designsystems/material3, "You can retrieve the typography provided to the M3 `MaterialTheme` composable by using `MaterialTheme.typography`"

### TYPE-02: Choose among the 15 roles display, headline, title, body, label, each in large, medium, small.

- Scope: `all`; window: `any`
- Level: `must`
- Check: `review`
- Source: https://m3.material.io/styles/typography/applying-type, "The Material 3 type scale organizes styles into five roles that are named to describe their purposes: display, headline, title, label, body. Each role has three sizes: large, medium, and small."
- Source: https://developer.android.com/develop/ui/compose/designsystems/material3, "The naming and grouping have been simplified to: display, headline, title, body, and label, with large, medium, and small sizes for each."

The M3 scale has 15 baseline plus 15 emphasized styles (30 tokens); see EXPR-05.

### TYPE-03: Default sizes (sp/line height): display 57/64, 45/52, 36/44; headline 32/40, 28/36, 24/32; title 22/28, 16/24, 14/20.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://developer.android.com/develop/ui/compose/designsystems/material3, "| `titleLarge` | `New- Roboto Medium 22/28` |"

Source table: displayLarge `Roboto 57/64`, headlineLarge `Roboto 32/40`, titleMedium `Roboto Medium 16/24`.
The M3 site renders its type-token tables collapsed, so these sizes could not be checked against m3.material.io; they stay on the Compose source. The site does state the scale: "Material Design uses the Major Second type scale with 14 as its key base size."

### TYPE-04: Default body sizes are 16/24, 14/20, 12/16; label sizes are 14/20, 12/16, 11/16. Use body for reading text and label for controls and captions.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/styles/typography/applying-type, "Label styles are smaller, utilitarian styles, used for things like the text inside components or for very small text in the content body, such as captions."
- Source: https://developer.android.com/develop/ui/compose/designsystems/material3, "| `bodyLarge` | `Roboto 16/24` |"

Source table: labelLarge `Roboto Medium 14/20`, labelSmall `Roboto Medium, 11/16`.
Same page: "Body styles are used for longer passages of text in your app." and "Buttons, for example, use the label large style." Sizes could not be checked on the M3 site (see TYPE-03).

### TYPE-05: Size text in `sp`, never `dp`, so it follows user font scale.

- Scope: `all`; window: `any`
- Level: `must`
- Check: `script` (a11y.py)
- Source: https://m3.material.io/styles/typography/type-scale-tokens, "The following units are used to express font size on Android and the web."
- Source: https://developer.android.com/develop/ui/compose/designsystems/material3, "fontSize = 22.sp,"

The source's `Typography` examples set `fontSize` and `lineHeight` in `.sp`.
The page table gives `sp` for Android and `rem` for the web (rem = sp / 16).

### TYPE-06: Set a custom font through `fontFamily` on the `Typography` styles in the theme, not per `Text`.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/styles/typography/type-scale-tokens, "The brand typeface is used for larger type styles, like Headline and Display, to focus on expression."
- Source: https://developer.android.com/develop/ui/compose/designsystems/material3, "the M3 `Typography` class doesn't currently include a `defaultFontFamily` parameter. You'll need to use the `fontFamily` parameter in each of the individual `TextStyles` instead."

The plain typeface is used for Body and Label; "Roboto is the default for both typefaces."

### TYPE-07: Vary emphasis by font weight on a role, or by `onSurface`/`onSurfaceVariant`, not by a new size.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/styles/typography/type-scale-tokens, "Avoid changing the type size; this can affect how components render and reflow."
- Source: https://developer.android.com/develop/ui/compose/designsystems/material3, "Using different font weights for text."

The same page recommends emphasized styles "on text that already uses weight (such as medium, bold) to communicate hierarchy".

### TYPE-08: Limit the app to the roles it needs; do not define styles outside the scale.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/styles/typography/type-scale-tokens, "No single product will use all the styles. Instead, select styles from the scale that are most appropriate."
- Source: https://developer.android.com/develop/ui/compose/designsystems/material3, "Your product will likely not need all 15 default styles from the Material Design type scale."

### TYPE-09: Set line height near 1.2 times the size for title, headline and display, and near 1.5 times for body and label.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/styles/typography/applying-type, "For larger type legibility using styles like title, headline, and display, we recommend a line height ratio of 1.2 times the type size"
- Source: https://m3.material.io/styles/typography/applying-type, "For smaller body copy using styles like body and label, we recommend a line height ratio around 1.5 times the type size."

### TYPE-10: Use tabular figures for values that change often (clocks, timers, tables) so the layout does not shift.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/styles/typography/applying-type, "Use tabular numbers to prevent layout shifting when values change, such as in a clock UI"

### TYPE-11: Underline hyperlinked text and color it `primary` (or `tertiary` for less prominence).

- Scope: `all`; window: `any`
- Level: `must`
- Check: `review`
- Source: https://m3.material.io/styles/typography/applying-type, "Hyperlinked text must also be underlined."

### TYPE-12: Use readable body typefaces for body text; keep expressive or decorative fonts to display and headline.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/styles/typography/applying-type, "Avoid expressive or decorative fonts for body text because these can be harder to read at small sizes."

### TYPE-13: Default to medium language height and adapt line height to the detected script; do not fix component heights that clip tall scripts.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/styles/typography/type-scale-tokens, "Ignoring language height can lead to overlapping text and broken UI elements, leading to major internationalization issues and failing readability standards."

Page: "It’s recommended to default to medium language height , as most languages fall in that category".

## Shape

### SHAPE-01: Take corner shapes from `MaterialTheme.shapes`, not inline `RoundedCornerShape(n.dp)` in UI code.

- Scope: `all`; window: `any`
- Level: `must`
- Check: `script` (tokens.py)
- Source: https://m3.material.io/styles/shape/corner-radius-scale, "Material components use a corner radius scale to define all rectangular shapes, such as buttons, carousels, and dialogs."
- Source: https://developer.android.com/develop/ui/compose/designsystems/material3, "Card(shape = MaterialTheme.shapes.medium) { /* card content */ }"

Inline radii belong only in the theme `Shapes(...)` definition.

### SHAPE-02: Use the scale steps extraSmall 4dp, small 8dp, medium 12dp, large 16dp, extraLarge 28dp (Compose default for extraLarge is 28dp).

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/styles/shape/corner-radius-scale, "Extra large - 28dp"
- Source: https://github.com/material-components/material-components-android/blob/master/docs/theming/Shape.md, "Corner Size Extra Large           | shapeCornerSizeExtraLarge          | 28dp"

The M3 scale has ten styles: None 0dp, Extra small 4dp, Small 8dp, Medium 12dp, Large 16dp, Large increased 20dp, Extra large 28dp, Extra large increased 32dp, Extra extra large 48dp, Full. All values match the earlier source.

### SHAPE-03: The scale also has largeIncreased 20dp, extraLargeIncreased 32dp, extraExtraLarge 48dp, and full (circle); use them via `Shapes`, not by guessing radii.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/styles/shape/corner-radius-scale, "Extra extra large - 48dp"
- Source: https://github.com/material-components/material-components-android/blob/master/docs/theming/Shape.md, "`ShapeAppearance.Material3.Corner.ExtraExtraLarge`     | Shape with extra extra large corner size"

Compose: `Shapes.largeIncreased`, `extraLargeIncreased`, `extraExtraLarge` (see https://developer.android.com/reference/kotlin/androidx/compose/material3/Shapes).
M3 overview: "Updated fully rounded corners to use full . Previously, this was defined using 50% of the component size." (https://m3.material.io/styles/shape/overview-principles).

### SHAPE-04: Use `RectangleShape` for no radius and `CircleShape` for full rounding.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/styles/shape/corner-radius-scale, "Full - fully rounded corners"
- Source: https://developer.android.com/develop/ui/compose/designsystems/material3, "Rectangle shape is with no border radius and circle shape shows full circled edges"

### SHAPE-05: Override a shape for all components by passing `shapes = Shapes(...)` to the theme.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/styles/shape/corner-radius-scale, "Shapes can be customized at the style or component level."
- Source: https://developer.android.com/develop/ui/compose/designsystems/material3, "You can customize the shape scale for all components in the `MaterialTheme` or you can do it on a per component basis."

### SHAPE-06: Use the same shape role for the same component kind (cards medium, FAB large) on every screen.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/styles/shape/corner-radius-scale, "Generally, products should consistently use the Material 3 shape styles."
- Source: https://developer.android.com/develop/ui/compose/designsystems/material3, "FloatingActionButton(
    shape = MaterialTheme.shapes.large,"

Source: medium for `Card`, large for `FloatingActionButton`.

### SHAPE-07: Give nested rounded shapes proportional radii: inner radius = outer radius minus padding.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/styles/shape/corner-radius-scale, "Outer radius - padding = inner radius"

Example on the page: 48dp - 14dp = 34dp.

### SHAPE-08: Do not use large or full corners on information-dense components such as cards.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/styles/shape/corner-radius-scale, "Be careful not to apply large or full corners to information-dense components, such as cards"

### SHAPE-09: Keep unconventional (shape library) shapes off text-heavy containers; use them for mostly visual elements.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/styles/shape/corner-radius-scale, "Avoid applying unconventional shapes to text-heavy containers."

### SHAPE-10: Use asymmetric inner corners for closely grouped items such as menus and split buttons.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/styles/shape/corner-radius-scale, "Asymmetrical shapes are used in M3 components with closely-grouped items, such as menus and split buttons."

## Elevation

### ELEV-01: Separate surfaces by tone (`surfaceContainer*` roles), with shadows as a secondary cue.

- Scope: `all`; window: `any`
- Level: `must`
- Check: `review`
- Source: https://m3.material.io/styles/elevation/applying-elevation, "By default, Material 3's surfaces use tonal difference to indicate separation."
- Source: https://developer.android.com/develop/ui/compose/designsystems/material3, "Material 3 represents elevation mainly using tonal color overlays."

M3 says the surface container roles "are not tied to elevation", so a `Surface(tonalElevation = ...)` call is a Compose convenience, not the M3 rule. Title changed from naming `tonalElevation` as the first choice.

### ELEV-02: Do not draw a primary-tinted overlay or a hand-made dark-theme elevation tint; let `Surface` or the container roles supply it.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/styles/elevation/tokens, "Surface tint color is deprecated. Use elevation level tokens (0–5) instead."
- Source: https://developer.android.com/develop/ui/compose/designsystems/material3, "Elevation overlays in dark themes have also changed to tonal color overlays in Material 3. The overlay color comes from the primary color slot."

Correction: the earlier source said the dark-theme overlay "comes from the primary color slot"; the M3 elevation tokens page says surface tint is deprecated, so draw no tint by hand.

### ELEV-03: Set elevation through `Surface(tonalElevation, shadowElevation)` or the component `*Defaults.*Elevation(...)`, not `Modifier.shadow` on a plain `Box`.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/styles/elevation/overview, "Tokens have no shadows or color; each platform determines the specific shadows and values to use at each elevation level"
- Source: https://developer.android.com/develop/ui/compose/designsystems/material3, "includes support for both tonal and shadow elevation"

`Surface` is the backing composable of most M3 components.

### ELEV-04: Increase elevation only for a reason (raised, pressed, focused state); give every raised state a distinct value via `CardDefaults.cardElevation(...)`.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/styles/elevation/overview, "Avoid changing the default elevation of Material 3 components"
- Source: https://developer.android.com/develop/ui/compose/designsystems/material3, "defaultElevation = 8.dp,
    pressedElevation = 2.dp,
    focusedElevation = 4.dp"

M3: "hovering a FAB temporarily increases the elevation by 1 level, from level 3 to level 4."

### ELEV-05: Use the six elevation levels 0 to 5, worth 0, 1, 3, 6, 8 and 12 dp; rest on levels 0 to 3 and use levels 4 and 5 only for hover, drag and similar interacted states.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/styles/elevation/applying-elevation, "An element’s resting state can be on levels 0 to +3, while levels +4 and +5 are reserved for user-interacted states such as hover and dragged."

Token values from https://m3.material.io/styles/elevation/tokens: level 0 = 0dp, 1 = 1dp, 2 = 3dp, 3 = 6dp, 4 = 8dp, 5 = 12dp. Compose: `Surface(shadowElevation = 6.dp)` for level 3.

### ELEV-06: Give each component its M3 resting level: 0 for filled, tonal and outlined buttons, filled and outlined cards, list, navigation rail, tabs; 1 for elevated button, card and chip, modal bottom sheet, modal side sheet and drawer, banner; 2 for scrolled app bar, menu, navigation bar, rich tooltip, toolbar; 3 for FAB, extended FAB, modal dialog, search, date and time pickers.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/styles/elevation/tokens, "Most components have a default elevation."

Hover or focus "usually raises elevation by one level".

### ELEV-07: Raise every similar component by the same step on hover or interaction (one level).

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/styles/elevation/overview, "Components should change elevation in response to system events or user interaction, like hovering. This elevation change should be consistent across all similar elements."

### ELEV-08: Put a scrim (the `scrim` role at 32% opacity) beneath modals and expanded navigation menus.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/styles/elevation/applying-elevation, "Use the scrim beneath elements like modals and expanded navigation menus."

The page gives 32% opacity for the scrim color role.

### ELEV-09: Give overlapping containers different color roles so their separation is visible.

- Scope: `all`; window: `any`
- Level: `must`
- Check: `review`
- Source: https://m3.material.io/styles/elevation/applying-elevation, "Any overlapping containment areas or components should have different color roles in order to visually communicate separation."

### ELEV-10: Use shadows only to protect an element from a busy background or to encourage interaction, not at every level.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/styles/elevation/overview, "Shadows: Instead of applying shadows by default to all levels, use shadows only when required to create additional protection against a background or to encourage interaction"

## Motion

### MOTION-01: Take animation specs from `MaterialTheme.motionScheme`, not literal `tween(...)`/`spring(...)` values.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `script` (tokens.py)
- Source: https://m3.material.io/styles/motion/overview/how-it-works, "Use tokens to easily apply motion to any element, making all motion feel predictable and consistent across multiple platforms."
- Source: https://developer.android.com/reference/kotlin/androidx/compose/material3/MotionScheme, "A motion scheme provides all the `FiniteAnimationSpec`s for a `MaterialTheme`."

Use `fastSpatialSpec()`, `defaultSpatialSpec()`, `slowSpatialSpec()` and the `*EffectsSpec()` equivalents.

### MOTION-02: Use a spatial spec for animations that change position, size or shape, and an effects spec for color and alpha.

- Scope: `all`; window: `any`
- Level: `must`
- Check: `review`
- Source: https://m3.material.io/styles/motion/overview/how-it-works, "Spatial spring tokens are used for animations that move something on screen, for example the x and y position, rotation, size, rounded corners."
- Source: https://developer.android.com/reference/kotlin/androidx/compose/material3/MotionScheme, "For color or alpha animations use the `effects` equivalent which ensures a "non-spatial" motion."

Effects springs are for "color and opacity animations, where there shouldn't be any overshoot."

### MOTION-03: Match speed to size: fast for small components, default for partial-screen surfaces (sheet, drawer), slow for full-screen.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/styles/motion/overview/how-it-works, "Most motion should use the default speed, while smaller elements may use fast and larger elements may use slow."
- Source: https://github.com/material-components/material-components-android/blob/master/docs/theming/Motion.md, "full screen animations or transitions should use the slow spring, and everything in between should use the default spring."

### MOTION-04: Where literal specs are unavoidable, use the standard easing cubic-bezier(0.2, 0, 0, 1) for utility motion that begins and ends on screen.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/styles/motion/easing-and-duration/tokens-specs, "This set is used for simple, small, or utility-focused transitions."
- Source: https://github.com/material-components/material-components-android/blob/master/docs/theming/Motion.md, "`cubic-bezier: 0.2, 0, 0, 1`  | Easing used for utility focused animations that begin and end on screen."

Compose: `CubicBezierEasing(0.2f, 0f, 0f, 1f)`.
M3 marks easing and duration legacy: "components and motion now use the motion physics system, which uses springs. Products should migrate to the new system." Prefer MOTION-01 and keep the cubic-bezier only where a spec is unavoidable.

### MOTION-05: Use the emphasized easing family for common M3-styled transitions; decelerate when entering, accelerate when exiting permanently, plain emphasized when exiting temporarily.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/styles/motion/easing-and-duration/applying-easing-and-duration, "These transitions use Emphasized decelerate easing. It begins at peak velocity then comes to a gentle rest."
- Source: https://github.com/material-components/material-components-android/blob/master/docs/theming/Motion.md, "`cubic-bezier: 0.05, 0.7, 0.1, 1` | Easing used for common, M3-styled animations that enter the screen."

Emphasized decelerate `0.05, 0.7, 0.1, 1`; emphasized accelerate `0.3, 0, 0.8, 0.15`; standard decelerate `0, 0, 0, 1`; standard accelerate `0.3, 0, 1, 1`.
M3 CSS curves match the values above; plain Emphasized has no curve ("N/A (Use Standard as a fallback)"). Exiting for good: "It begins at rest and ends at peak velocity." Exiting temporarily uses plain Emphasized "ending at rest just off screen".

### MOTION-06: Use duration tokens in the set 50-1000 ms (short1 50, short2 100, short3 150, short4 200, medium1 250 ... medium4 400, long1 450 ... long4 600, extraLong1 700 ... extraLong4 1000), not arbitrary milliseconds.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/styles/motion/easing-and-duration/tokens-specs, "md.sys.motion.duration.short1 50ms"
- Source: https://github.com/material-components/material-components-android/blob/master/docs/theming/Motion.md, "**?attr/motionDurationShort1** | `50ms`"

Source lists 16 duration tokens in 50 ms steps to 200, then 250-400, 450-600, 700-1000.
All 16 values checked against the M3 page and match.

### MOTION-07: Make duration grow with the area an animation covers.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/styles/motion/easing-and-duration/applying-easing-and-duration, "Transitions that cover small areas of the screen have short durations. Those that traverse large areas have long durations."
- Source: https://github.com/material-components/material-components-android/blob/master/docs/theming/Motion.md, "duration should increase as the area/traversal of an animation increases."

### MOTION-08: Use the `expressive` motion scheme for most motion, including hero moments and key interactions; use `standard` for utilitarian products or a single element that needs less bounce.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/styles/motion/overview, "Expressive is Material’s opinionated motion scheme, and should be used for most situations, particularly hero moments and key interactions."
- Source: https://developer.android.com/reference/kotlin/androidx/compose/material3/MotionScheme, "The standard scheme is Material's basic motion scheme for utilitarian UI elements and recurring interactions."

Correction: the earlier rule (from the Compose reference) said expressive only for prominent elements. M3: "Standard feels more functional with minimal bounce, and should be used for utilitarian products." and "most motion in a product should use the same scheme".

### MOTION-09: Do not hard-code spring values; the theme springs are fast spatial damping 0.9 / stiffness 1400, default spatial 0.9 / 700, slow spatial 0.9 / 300, fast effects 1 / 3800, default effects 1 / 1600, slow effects 1 / 800.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/styles/motion/overview/how-it-works, "Notice that the "expressive" scheme isn't part of the token itself. Rather, it's called at the product level and applied to all tokens."
- Source: https://github.com/material-components/material-components-android/blob/master/docs/theming/Motion.md, "`damping: 0.9, stiffness: 1400`  | Spring for small components like switches and buttons."

The M3 site does not render the numeric stiffness and damping values (token tables collapsed), so the numbers above stay on the MDC source and could not be checked on m3.material.io; they are the `standard` scheme. The expressive spatial springs overshoot ("overshoots the final values to add bounce").

### MOTION-10: Where easing and duration are still used (transitions), start from the suggested pairs: emphasized 500 ms begin and end on screen, emphasized decelerate 400 ms enter, emphasized accelerate 200 ms exit, standard 300 ms, standard decelerate 250 ms, standard accelerate 200 ms.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/styles/motion/easing-and-duration/applying-easing-and-duration, "Emphasized decelerate 400ms Enter the screen"

### MOTION-11: Make exit, dismiss and collapse transitions shorter than enter transitions.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/styles/motion/easing-and-duration/applying-easing-and-duration, "Transitions that exit, dismiss, or collapse an element use shorter durations."

### MOTION-12: Never animate a transition without easing.

- Scope: `all`; window: `any`
- Level: `must`
- Check: `review`
- Source: https://m3.material.io/styles/motion/easing-and-duration/applying-easing-and-duration, "Transitions without easing look stiff and mechanical, while a transition with easing appears more natural."

### MOTION-13: Use one motion scheme for most of the product and swap it per element only for key moments.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/styles/motion/overview, "While most motion in a product should use the same scheme, products can make advanced customizations to swap the scheme to emphasize key moments."

Compose: override the `MotionScheme` CompositionLocal for that element.

### MOTION-14: Use durations above 600 ms (extra long) only for ambient transitions that involve no user input.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/styles/motion/easing-and-duration/tokens-specs, "Though rare, some transitions use durations above 600ms. These are usually used for ambient transitions that don't involve user input."

## Expressive

### EXPR-01: Wrap an Expressive app in `MaterialExpressiveTheme` (with `ExperimentalMaterial3ExpressiveApi` opt-in) instead of `MaterialTheme`.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/blog/building-with-m3-expressive, "Material 3 Expressive is an evolution of the Material 3 design system. It’s a set of new features, updated components, and design tactics for creating emotionally impactful UX."
- Source: https://developer.android.com/reference/kotlin/androidx/compose/material3/package-summary, "| `MaterialExpressiveTheme` | Material Expressive Theming refers to the customization of your Material Design app to better reflect your product's brand. |"

### EXPR-02: Use `expressiveLightColorScheme()` for light and `darkColorScheme()` for dark under `MaterialExpressiveTheme`.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/blog/building-with-m3-expressive, "An expanded range of colors can be used to sharpen hierarchy and clarify key actions."
- Source: https://developer.android.com/reference/kotlin/androidx/compose/material3/package-summary, "The default color scheme for `MaterialExpressiveTheme`. For dark mode, use `darkColorScheme`."

### EXPR-03: Use `MotionScheme.expressive()` for hero interactions and spring-based motion.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/styles/motion/overview, "The expressive motion scheme overshoots the final values to add bounce"
- Source: https://developer.android.com/reference/kotlin/androidx/compose/material3/MotionScheme, "The expressive scheme is Material's recommended motion scheme for prominent UI elements and hero interactions."

### EXPR-04: Take shapes for morphing from `MaterialShapes` and animate with `Morph`/`Morph.toPath`, not hand-built paths.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/styles/shape/shape-morph, "The Material shape library supports easy transitioning, or morphing, between shapes."
- Source: https://developer.android.com/reference/kotlin/androidx/compose/material3/package-summary, "Holds predefined Material Design shapes as `RoundedPolygon`s that can be used at various components as they are, or as part of a `Morph`."

M3 states the library has 35 shapes and morph "uses the expressive motion scheme by default".

### EXPR-05: Use the emphasized type styles (`bodyLargeEmphasized` and siblings) for selection, actions and headlines.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/styles/typography/type-scale-tokens, "Material recommends using emphasized styles for selection, actions, headlines, and other editorial treatments"
- Source: https://developer.android.com/reference/kotlin/androidx/compose/material3/Typography, "The emphasized versions of the baseline styles add dynamism and personality to the baseline styles."

"Material components don’t use emphasized type styles by default"; swap the baseline token for the emphasized token of the same style.

### EXPR-06: Prefer the Expressive components where they fit: `ButtonGroup`, `ToggleButton`, `SplitButtonLayout`, `LoadingIndicator`, wavy progress indicators, `HorizontalFloatingToolbar`, `FlexibleBottomAppBar`, `WideNavigationRail`.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/blog/building-with-m3-expressive, "Fourteen new or updated components now feature more configuration capabilities, shape options, emphasized text, and other expressive updates."
- Source: https://developer.android.com/reference/kotlin/androidx/compose/material3/package-summary, "| `LoadingIndicator` | A Material Design loading indicator. |"

All are listed in the package summary of `androidx.compose.material3`.
M3 lists: app bars, button groups, common buttons, extended FAB, FAB menu, FABs, icon buttons, loading indicator, navigation bar, navigation rail, progress indicators, sliders, split button, toolbars.

### EXPR-07: Use the larger corner steps (`largeIncreased`, `extraLargeIncreased`, `extraExtraLarge`) for Expressive containers.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/blog/building-with-m3-expressive, "Use the shape library and the new corner-radii options to mix round and square shapes for tension and visual contrast."
- Source: https://developer.android.com/reference/kotlin/androidx/compose/material3/Shapes, "A shape style with 4 same-sized corners whose size are bigger than `Shapes.large` and smaller than `Shapes.extraExtraLarge`."

Caution from the corner radius page: "Be careful not to apply large or full corners to information-dense components, such as cards".

### EXPR-08: Limit hero moments to one or two in the product.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/blog/building-with-m3-expressive, "Stick to one or two hero moments in your product; too many moments can be overwhelming or distracting."

### EXPR-09: Use contrast between primary, secondary and tertiary roles to rank actions.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/blog/building-with-m3-expressive, "Use contrast between primary, secondary, and tertiary color roles to prioritize actions and simplify navigation."

### EXPR-10: Group related content in containers and give the key content the most space and the brightest surface mapping.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/blog/building-with-m3-expressive, "Give the most important content, tasks, or actions visual prominence through ample space and the brightest surface mapping."

### EXPR-11: Morph shapes to show interaction state, progress or a change in the environment, driven by a spring spec.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/styles/shape/overview-principles, "Shapes should morph to improve understanding and add moments of delight."

### EXPR-12: Use abstract shapes sparingly and never at the cost of clarity.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://m3.material.io/styles/shape/overview-principles, "Be intentional when using shapes in product UI. Don’t compromise clarity for the sake of visual design."

## Color role pairs

- onPrimary on primary
- onPrimaryContainer on primaryContainer
- onSecondary on secondary
- onSecondaryContainer on secondaryContainer
- onTertiary on tertiary
- onTertiaryContainer on tertiaryContainer
- onError on error
- onErrorContainer on errorContainer
- onSurface on surface
- onSurface on surfaceContainerLowest
- onSurface on surfaceContainerLow
- onSurface on surfaceContainer
- onSurface on surfaceContainerHigh
- onSurface on surfaceContainerHighest
- onSurfaceVariant on surface
- onSurfaceVariant on surfaceContainer
- onSurfaceVariant on surfaceVariant
- onBackground on background
- inverseOnSurface on inverseSurface
- inversePrimary on inverseSurface
- primary on surface
- error on surface
- secondary on surface
- tertiary on surface
- outline on surface
- onSurface on surfaceDim
- onSurface on surfaceBright
- onPrimaryFixed on primaryFixed
- onPrimaryFixedVariant on primaryFixed
- onSecondaryFixed on secondaryFixed
- onSecondaryFixedVariant on secondaryFixed
- onTertiaryFixed on tertiaryFixed
- onTertiaryFixedVariant on tertiaryFixed

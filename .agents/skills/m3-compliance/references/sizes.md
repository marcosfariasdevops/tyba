# Component sizes

Sizes the m3.material.io specs pages show only as images, taken from the Material 3 design tokens that androidx generates into `material3/tokens/*.kt` (commit `c23a4e3fe32b`). Quotes are the token name and value, elided to `...`. The Material 3 components already apply these; the rules matter when a component is sized or rebuilt by hand.

## Sizes

### SIZE-01: Size a FAB only to a token size: small 40dp (not recommended), baseline 56dp, medium 80dp, large 96dp; pick the size with `SmallFloatingActionButton`, `FloatingActionButton`, `MediumFloatingActionButton` or `LargeFloatingActionButton`, not `Modifier.size`.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `script` (platform.py)
- Source: https://github.com/androidx/androidx/blob/c23a4e3fe32b3373176680e92fd0434acd171e55/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/tokens/FabSmallTokens.kt, "ContainerHeight ... 40.0.dp"
- Source: https://github.com/androidx/androidx/blob/c23a4e3fe32b3373176680e92fd0434acd171e55/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/tokens/FabBaselineTokens.kt, "ContainerHeight ... 56.0.dp"
- Source: https://github.com/androidx/androidx/blob/c23a4e3fe32b3373176680e92fd0434acd171e55/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/tokens/FabMediumTokens.kt, "ContainerHeight ... 80.0.dp"
- Source: https://github.com/androidx/androidx/blob/c23a4e3fe32b3373176680e92fd0434acd171e55/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/tokens/FabLargeTokens.kt, "ContainerHeight ... 96.0.dp"

FAB-05 says which size to use where.

### SIZE-02: Size an icon button only to a token container: extra small 32dp, small 40dp, medium 56dp, large 96dp, extra large 136dp; pick it with `IconButtonDefaults` sizes rather than `Modifier.size`.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `script` (platform.py)
- Source: https://github.com/androidx/androidx/blob/c23a4e3fe32b3373176680e92fd0434acd171e55/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/tokens/IconButtonXSmallTokens.kt, "ContainerHeight ... 32.0.dp"
- Source: https://github.com/androidx/androidx/blob/c23a4e3fe32b3373176680e92fd0434acd171e55/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/tokens/IconButtonSmallTokens.kt, "ContainerHeight ... 40.0.dp"
- Source: https://github.com/androidx/androidx/blob/c23a4e3fe32b3373176680e92fd0434acd171e55/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/tokens/IconButtonMediumTokens.kt, "ContainerHeight ... 56.0.dp"
- Source: https://github.com/androidx/androidx/blob/c23a4e3fe32b3373176680e92fd0434acd171e55/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/tokens/IconButtonLargeTokens.kt, "ContainerHeight ... 96.0.dp"
- Source: https://github.com/androidx/androidx/blob/c23a4e3fe32b3373176680e92fd0434acd171e55/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/tokens/IconButtonXLargeTokens.kt, "ContainerHeight ... 136.0.dp"

A container below 48dp still reserves a 48dp touch target (A11Y-08); `IconButton` does this itself.

### SIZE-03: Give an extended FAB the token height of its size: small 56dp, medium 80dp, large 96dp.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://github.com/androidx/androidx/blob/c23a4e3fe32b3373176680e92fd0434acd171e55/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/tokens/ExtendedFabSmallTokens.kt, "ContainerHeight ... 56.0.dp"
- Source: https://github.com/androidx/androidx/blob/c23a4e3fe32b3373176680e92fd0434acd171e55/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/tokens/ExtendedFabMediumTokens.kt, "ContainerHeight ... 80.0.dp"
- Source: https://github.com/androidx/androidx/blob/c23a4e3fe32b3373176680e92fd0434acd171e55/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/tokens/ExtendedFabLargeTokens.kt, "ContainerHeight ... 96.0.dp"

### SIZE-04: Keep top app bar heights at the tokens: small 64dp, medium flexible 112dp (136dp with a subtitle), large flexible 120dp (152dp with a subtitle).

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://github.com/androidx/androidx/blob/c23a4e3fe32b3373176680e92fd0434acd171e55/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/tokens/AppBarSmallTokens.kt, "ContainerHeight ... 64.0.dp"
- Source: https://github.com/androidx/androidx/blob/c23a4e3fe32b3373176680e92fd0434acd171e55/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/tokens/AppBarMediumFlexibleTokens.kt, "ContainerHeight ... 112.0.dp"
- Source: https://github.com/androidx/androidx/blob/c23a4e3fe32b3373176680e92fd0434acd171e55/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/tokens/AppBarLargeFlexibleTokens.kt, "ContainerHeight ... 120.0.dp"

Set them by choosing `TopAppBar`, `MediumFlexibleTopAppBar` or `LargeFlexibleTopAppBar`, not with `Modifier.height`.

### SIZE-05: Keep a navigation bar at 64dp (80dp for the tall variant) and a collapsed navigation rail at 96dp wide (80dp narrow).

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://github.com/androidx/androidx/blob/c23a4e3fe32b3373176680e92fd0434acd171e55/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/tokens/NavigationBarTokens.kt, "ContainerHeight ... 64.0.dp"
- Source: https://github.com/androidx/androidx/blob/c23a4e3fe32b3373176680e92fd0434acd171e55/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/tokens/NavigationRailCollapsedTokens.kt, "ContainerWidth ... 96.0.dp"

### SIZE-06: Keep chip containers 32dp high (assist, filter, input, suggestion).

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://github.com/androidx/androidx/blob/c23a4e3fe32b3373176680e92fd0434acd171e55/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/tokens/ChipsTokens.kt, "Height ... 32.0.dp"
- Source: https://github.com/androidx/androidx/blob/c23a4e3fe32b3373176680e92fd0434acd171e55/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/tokens/FilterChipTokens.kt, "ContainerHeight ... 32.0.dp"

The touch target stays 48dp (CHIP-04).

### SIZE-07: Keep tabs 48dp high, 64dp when a primary tab has both icon and label.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://github.com/androidx/androidx/blob/c23a4e3fe32b3373176680e92fd0434acd171e55/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/tokens/PrimaryNavigationTabTokens.kt, "ContainerHeight ... 48.0.dp"
- Source: https://github.com/androidx/androidx/blob/c23a4e3fe32b3373176680e92fd0434acd171e55/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/tokens/PrimaryNavigationTabTokens.kt, "LargeContainerHeight ... 64.0.dp"
- Source: https://github.com/androidx/androidx/blob/c23a4e3fe32b3373176680e92fd0434acd171e55/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/tokens/SecondaryNavigationTabTokens.kt, "ContainerHeight ... 48.0.dp"

Agrees with TAB-04.

### SIZE-08: Keep list rows at the token heights: one line 56dp, two lines 72dp, three lines 88dp.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://github.com/androidx/androidx/blob/c23a4e3fe32b3373176680e92fd0434acd171e55/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/tokens/ListTokens.kt, "ItemOneLineContainerHeight ... 56.0.dp"
- Source: https://github.com/androidx/androidx/blob/c23a4e3fe32b3373176680e92fd0434acd171e55/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/tokens/ListTokens.kt, "ItemTwoLineContainerHeight ... 72.0.dp"
- Source: https://github.com/androidx/androidx/blob/c23a4e3fe32b3373176680e92fd0434acd171e55/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/tokens/ListTokens.kt, "ItemThreeLineContainerHeight ... 88.0.dp"

`ListItem` sets these; a hand-built row should match them.

### SIZE-09: Keep a search bar 56dp high and buttons at their size tokens (small 40dp, medium 56dp).

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://github.com/androidx/androidx/blob/c23a4e3fe32b3373176680e92fd0434acd171e55/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/tokens/SearchBarTokens.kt, "ContainerHeight ... 56.0.dp"
- Source: https://github.com/androidx/androidx/blob/c23a4e3fe32b3373176680e92fd0434acd171e55/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/tokens/ButtonSmallTokens.kt, "ContainerHeight ... 40.0.dp"
- Source: https://github.com/androidx/androidx/blob/c23a4e3fe32b3373176680e92fd0434acd171e55/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/tokens/ButtonMediumTokens.kt, "ContainerHeight ... 56.0.dp"

### SIZE-10: Keep a plain tooltip within 40..320dp wide and 24..56dp high.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://github.com/androidx/androidx/blob/c23a4e3fe32b3373176680e92fd0434acd171e55/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/tokens/PlainTooltipTokens.kt, "MaxWidth ... 320.0.dp"
- Source: https://github.com/androidx/androidx/blob/c23a4e3fe32b3373176680e92fd0434acd171e55/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/tokens/PlainTooltipTokens.kt, "MaxHeight ... 56.0.dp"

Supersedes the 200dp figure TIP-04 cites from MDC.

### SIZE-11: Keep a snackbar 48dp high for one line and 68dp for two lines or a long action.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://github.com/androidx/androidx/blob/c23a4e3fe32b3373176680e92fd0434acd171e55/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/tokens/SnackbarTokens.kt, "ContainerHeight ... 48.0.dp"
- Source: https://github.com/androidx/androidx/blob/c23a4e3fe32b3373176680e92fd0434acd171e55/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/tokens/SnackbarTokens.kt, "LargeContainerHeight ... 68.0.dp"

### SIZE-12: Keep a docked toolbar 64dp high, and a floating toolbar 64dp across.

- Scope: `all`; window: `any`
- Level: `should`
- Check: `review`
- Source: https://github.com/androidx/androidx/blob/c23a4e3fe32b3373176680e92fd0434acd171e55/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/tokens/DockedToolbarTokens.kt, "ContainerHeight ... 64.0.dp"
- Source: https://github.com/androidx/androidx/blob/c23a4e3fe32b3373176680e92fd0434acd171e55/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/tokens/FloatingToolbarTokens.kt, "HorizontalContainerHeight ... 64.0.dp"

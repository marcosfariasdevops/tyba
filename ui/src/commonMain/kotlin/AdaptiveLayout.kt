package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.material3.adaptive.WindowAdaptiveInfo
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffoldDefaults
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.window.core.layout.WindowSizeClass
import io.gitlab.marcosfariasdev.tyba.core.library.UiLayout

/**
 * The navigation the shell draws (ADR 0046). Auto takes Material's own pick for the window ([NavigationSuiteScaffoldDefaults.navigationSuiteType]);
 * the Interface setting forces one. Wherever a rail shows, [railExpanded] widens it to the expanded rail with labels beside the icons.
 */
internal fun navigationSuiteType(mode: UiLayout, info: WindowAdaptiveInfo, railExpanded: Boolean): NavigationSuiteType {
    val picked = when (mode) {
        UiLayout.PHONE -> NavigationSuiteType.ShortNavigationBarCompact
        UiLayout.TABLET -> NavigationSuiteType.WideNavigationRailCollapsed
        UiLayout.DESKTOP -> return NavigationSuiteType.WideNavigationRailExpanded
        UiLayout.AUTO -> NavigationSuiteScaffoldDefaults.navigationSuiteType(info)
    }
    return if (picked == NavigationSuiteType.WideNavigationRailCollapsed && railExpanded) NavigationSuiteType.WideNavigationRailExpanded else picked
}

internal val NavigationSuiteType.isRail: Boolean
    get() = this == NavigationSuiteType.WideNavigationRailCollapsed || this == NavigationSuiteType.WideNavigationRailExpanded

/** Material's window classes, read where a layout means one rather than a width of its own content. */
internal val WindowAdaptiveInfo.atLeastMedium: Boolean get() = windowSizeClass.isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_MEDIUM_LOWER_BOUND)
internal val WindowAdaptiveInfo.atLeastExpanded: Boolean get() = windowSizeClass.isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_EXPANDED_LOWER_BOUND)
internal val WindowAdaptiveInfo.atLeastLarge: Boolean get() = windowSizeClass.isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_LARGE_LOWER_BOUND)

/** Material's window margin for the width class: 16dp on compact windows, 24dp from medium up. */
internal val WindowAdaptiveInfo.windowMargin: Dp get() = if (atLeastMedium) 24.dp else 16.dp

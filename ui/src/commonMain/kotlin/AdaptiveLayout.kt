package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.material3.adaptive.Posture
import androidx.compose.material3.adaptive.WindowAdaptiveInfo
import androidx.compose.material3.adaptive.layout.PaneExpansionAnchor
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffoldDefaults
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.window.core.layout.WindowSizeClass
import androidx.window.core.layout.computeWindowSizeClass
import io.gitlab.marcosfariasdev.tyba.core.library.UiLayout

/**
 * The navigation the shell draws (ADR 0046). Auto takes Material's own pick for the window ([NavigationSuiteScaffoldDefaults.navigationSuiteType]);
 * the Interface setting forces one. A rail is always the collapsed one (ADR 0057).
 */
internal fun navigationSuiteType(mode: UiLayout, info: WindowAdaptiveInfo): NavigationSuiteType =
    when (mode) {
        UiLayout.PHONE -> NavigationSuiteType.ShortNavigationBarCompact
        UiLayout.TABLET, UiLayout.DESKTOP -> NavigationSuiteType.WideNavigationRailCollapsed
        UiLayout.AUTO -> NavigationSuiteScaffoldDefaults.navigationSuiteType(info)
    }

internal val NavigationSuiteType.isRail: Boolean
    get() = this == NavigationSuiteType.WideNavigationRailCollapsed || this == NavigationSuiteType.WideNavigationRailExpanded

/** Material's window classes, read where a layout means one rather than a width of its own content. */
internal val WindowAdaptiveInfo.atLeastMedium: Boolean get() = windowSizeClass.atLeastMedium
internal val WindowAdaptiveInfo.atLeastExpanded: Boolean get() = windowSizeClass.atLeastExpanded
internal val WindowAdaptiveInfo.atLeastLarge: Boolean get() = windowSizeClass.atLeastLarge

internal val WindowSizeClass.atLeastMedium: Boolean get() = isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_MEDIUM_LOWER_BOUND)
internal val WindowSizeClass.atLeastExpanded: Boolean get() = isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_EXPANDED_LOWER_BOUND)
internal val WindowSizeClass.atLeastLarge: Boolean get() = isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_LARGE_LOWER_BOUND)

/**
 * Material's size class of a pane or bar [width] (ADR 0051), for content that sits in less than the window: a screen that fills the
 * window reads `LocalShell.current.window`, anything inside a pane, a detail pane or a bar asks its own width. Height is left at 0 because layouts here
 * decide on width alone.
 */
internal fun paneSizeClass(width: Dp): WindowSizeClass = WindowSizeClass.BREAKPOINTS_V2.computeWindowSizeClass(width.value, 0f)

/** The window info of a pane [width], so Material's directive calculators can be asked about a pane the way they are about a window. */
internal fun paneAdaptiveInfo(width: Dp): WindowAdaptiveInfo = WindowAdaptiveInfo(paneSizeClass(width), Posture())

/** Material's window margin for the width class: 16dp on compact windows, 24dp from medium up. */
internal val WindowAdaptiveInfo.windowMargin: Dp get() = if (atLeastMedium) 24.dp else 16.dp

/** The list pane of a list-detail screen whose list is a page of its own (Groups, Subscriptions). */
internal val ListPaneWidth: Dp = 360.dp

// why: the list pane's width snaps to narrow, the usual list width, or wide
internal val ListPaneAnchors = listOf(
    PaneExpansionAnchor.Offset.fromStart(280.dp),
    PaneExpansionAnchor.Offset.fromStart(ListPaneWidth),
    PaneExpansionAnchor.Offset.fromStart(520.dp),
)

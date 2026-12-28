package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.VerticalDragHandle
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.Posture
import androidx.compose.material3.adaptive.WindowAdaptiveInfo
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.material3.adaptive.layout.AnimatedPane
import androidx.compose.material3.adaptive.layout.DragToResizeState
import androidx.compose.material3.adaptive.layout.ListDetailPaneScaffold
import androidx.compose.material3.adaptive.layout.ListDetailPaneScaffoldRole
import androidx.compose.material3.adaptive.layout.PaneAdaptedValue
import androidx.compose.material3.adaptive.layout.PaneExpansionAnchor
import androidx.compose.material3.adaptive.layout.PaneExpansionState
import androidx.compose.material3.adaptive.layout.PaneScaffoldDirective
import androidx.compose.material3.adaptive.layout.PaneScaffoldScope
import androidx.compose.material3.adaptive.layout.SupportingPaneScaffold
import androidx.compose.material3.adaptive.layout.ThreePaneScaffoldDestinationItem
import androidx.compose.material3.adaptive.layout.ThreePaneScaffoldScope
import androidx.compose.material3.adaptive.layout.ThreePaneScaffoldValue
import androidx.compose.material3.adaptive.layout.calculatePaneScaffoldDirective
import androidx.compose.material3.adaptive.layout.rememberPaneExpansionState
import androidx.compose.material3.adaptive.navigation.rememberListDetailPaneScaffoldNavigator
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffoldDefaults
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteType
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.window.core.layout.WindowSizeClass
import androidx.window.core.layout.computeWindowSizeClass
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.UiLayout

/**
 * The navigation the shell draws (ADR 0014). Auto takes Material's own pick for the window ([NavigationSuiteScaffoldDefaults.navigationSuiteType]);
 * the Interface setting forces one. A rail is always the collapsed one (docs/ui.md).
 */
fun navigationSuiteType(mode: UiLayout, info: WindowAdaptiveInfo): NavigationSuiteType = when (mode) {
    UiLayout.PHONE -> NavigationSuiteType.ShortNavigationBarCompact
    UiLayout.TABLET, UiLayout.DESKTOP -> NavigationSuiteType.WideNavigationRailCollapsed
    UiLayout.AUTO -> NavigationSuiteScaffoldDefaults.navigationSuiteType(info)
}

val NavigationSuiteType.isRail: Boolean
    get() = this == NavigationSuiteType.WideNavigationRailCollapsed || this == NavigationSuiteType.WideNavigationRailExpanded

/** Material's window classes, read where a layout means one rather than a width of its own content. */
val WindowAdaptiveInfo.atLeastMedium: Boolean get() = windowSizeClass.atLeastMedium
val WindowAdaptiveInfo.atLeastExpanded: Boolean get() = windowSizeClass.atLeastExpanded
val WindowAdaptiveInfo.atLeastLarge: Boolean get() = windowSizeClass.atLeastLarge

val WindowSizeClass.atLeastMedium: Boolean get() = isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_MEDIUM_LOWER_BOUND)
val WindowSizeClass.atLeastExpanded: Boolean get() = isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_EXPANDED_LOWER_BOUND)
val WindowSizeClass.atLeastLarge: Boolean get() = isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_LARGE_LOWER_BOUND)

/**
 * Material's size class of a pane or bar [width] (docs/ui.md), for content that sits in less than the window: a screen that fills the
 * window reads `LocalShell.current.window`, anything inside a pane, a detail pane or a bar asks its own width. Height is left at 0 because layouts here
 * decide on width alone.
 */
fun paneSizeClass(width: Dp): WindowSizeClass = WindowSizeClass.BREAKPOINTS_V2.computeWindowSizeClass(width.value, 0f)

/** The window info of a pane [width], so Material's directive calculators can be asked about a pane the way they are about a window. */
fun paneAdaptiveInfo(width: Dp): WindowAdaptiveInfo = WindowAdaptiveInfo(paneSizeClass(width), Posture())

/** Material's window margin for the width class: 16dp on compact windows, 24dp from medium up. */
val WindowAdaptiveInfo.windowMargin: Dp get() = if (atLeastMedium) 24.dp else 16.dp

// why: a supporting pane's width snaps to the same widths as the player's panel
val SidePaneAnchors = listOf(
    PaneExpansionAnchor.Offset.fromEnd(Sizes.sidePanel),
    PaneExpansionAnchor.Offset.fromEnd(480.dp),
    PaneExpansionAnchor.Offset.fromEnd(Sizes.sidePanelMax),
)

/** Only the main pane of a supporting-pane scaffold, so a page can hide its side pane and keep its main pane where it is in the composition. */
val SidePaneMainOnly = ThreePaneScaffoldValue(PaneAdaptedValue.Expanded, PaneAdaptedValue.Hidden, PaneAdaptedValue.Hidden)

/** Both panes of a supporting-pane scaffold beside each other, the third hidden. */
val SidePaneBeside = ThreePaneScaffoldValue(PaneAdaptedValue.Expanded, PaneAdaptedValue.Expanded, PaneAdaptedValue.Hidden)

/** The drag handle between two panes (docs/ui.md), tagged "$tag-pane-handle"; every pane scaffold that can be resized draws this one. */
@OptIn(ExperimentalMaterial3AdaptiveApi::class, ExperimentalComposeUiApi::class)
@Composable
fun ThreePaneScaffoldScope.PaneDragHandle(state: PaneExpansionState, tag: String, target: Dp = LocalMinimumInteractiveComponentSize.current) {
    val interaction = remember { MutableInteractionSource() }
    // why: Material's handle takes this size itself, so [target] alone would not make it smaller
    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides target) {
        VerticalDragHandle(
            Modifier.paneExpansionDraggable(state, target, interaction).testTag("$tag-pane-handle"),
            interactionSource = interaction,
        )
    }
}

@OptIn(ExperimentalMaterial3AdaptiveApi::class)
@Composable
private fun RestoreAnchorOnResize(
    expansion: PaneExpansionState,
    widthPx: Int,
    twoPane: Boolean,
    preferredAnchor: PaneExpansionAnchor? = null,
    onSettledWidth: (Int) -> Unit = {},
) {
    // why: Material's PaneExpansionState clamps pixel widths when a window shrinks and keeps the clamped width when it widens back
    val onSettled by rememberUpdatedState(onSettledWidth)
    var lastWidthPx by remember { mutableIntStateOf(0) }
    LaunchedEffect(expansion, widthPx, twoPane, preferredAnchor) {
        if (widthPx <= 0) return@LaunchedEffect
        if (!twoPane) {
            lastWidthPx = widthPx
            return@LaunchedEffect
        }
        val target = preferredAnchor ?: expansion.currentAnchor
        val widened = lastWidthPx in 1 until widthPx
        if (target != null && (widened || expansion.currentAnchor != target)) {
            expansion.animateTo(target)
            withFrameNanos {}
        }
        lastWidthPx = widthPx
        onSettled(widthPx)
    }
}

/**
 * The one supporting-pane scaffold (docs/ui.md): [main] with [side] beside it as a pane, snapping to [SidePaneAnchors] and resized by
 * [PaneDragHandle]. The caller picks the [directive] and the [value] that decides which panes show; [value] also keys the expansion state. Panes are
 * tagged "$tag-main-pane" and [sideTag] (none when null). [sideModifier] sizes the side pane (default [Sizes.sidePanel] wide) and [sideDragToResize]
 * draws a sheet handle when the caller levitates it; [expansion] lets the caller keep the width it was dragged to.
 */
@OptIn(ExperimentalMaterial3AdaptiveApi::class, ExperimentalComposeUiApi::class)
@Composable
fun SidePaneScaffold(
    directive: PaneScaffoldDirective,
    value: ThreePaneScaffoldValue,
    tag: String,
    sideTag: String?,
    modifier: Modifier = Modifier,
    sideModifier: @Composable PaneScaffoldScope.() -> Modifier = { Modifier.preferredWidth(Sizes.sidePanel) },
    sideDragToResize: (@Composable (DragToResizeState) -> Unit)? = null,
    expansion: PaneExpansionState = rememberPaneExpansionState(keyProvider = value, anchors = SidePaneAnchors),
    preferredAnchor: PaneExpansionAnchor? = null,
    onSettledWidth: (Int) -> Unit = {},
    main: @Composable () -> Unit,
    side: @Composable () -> Unit,
) {
    var widthPx by remember { mutableIntStateOf(0) }
    val twoPane = directive.maxHorizontalPartitions > 1 && value.primary == PaneAdaptedValue.Expanded && value.secondary == PaneAdaptedValue.Expanded
    RestoreAnchorOnResize(expansion, widthPx, twoPane, preferredAnchor, onSettledWidth)
    SupportingPaneScaffold(
        directive = directive,
        value = value,
        modifier = modifier.onSizeChanged { widthPx = it.width },
        mainPane = { AnimatedPane(Modifier.testTag("$tag-main-pane")) { main() } },
        supportingPane = {
            AnimatedPane(sideModifier().then(if (sideTag != null) Modifier.testTag(sideTag) else Modifier), dragToResizeHandle = sideDragToResize) { side() }
        },
        paneExpansionState = expansion,
        // why: with one pane there is nothing to resize; a handle passed while the side pane hides stays drawn beside the main pane (#1414).
        // It leaves on the first frame of the hide, while the side pane still animates out
        paneExpansionDragHandle = if (twoPane) { state -> PaneDragHandle(state, tag) } else null,
    )
}

/**
 * Material's pane directive for [info], the one way this app builds it (docs/ui.md), with at most [partitions] side by side, [spacer] apart.
 * Material moves the focus to the pane a scaffold goes to, which on a phone or a tablet opens the keyboard over a page whose first focusable is
 * a field, so only the desktop keeps that. Change a directive here and never with its `copy`, which turns that focus back on.
 */
@OptIn(ExperimentalMaterial3AdaptiveApi::class)
@Composable
@ReadOnlyComposable
fun paneDirective(info: WindowAdaptiveInfo, partitions: Int? = null, spacer: Dp? = null): PaneScaffoldDirective {
    val material = calculatePaneScaffoldDirective(info)
    return PaneScaffoldDirective(
        maxHorizontalPartitions = partitions ?: material.maxHorizontalPartitions,
        horizontalPartitionSpacerSize = spacer ?: material.horizontalPartitionSpacerSize,
        maxVerticalPartitions = material.maxVerticalPartitions,
        verticalPartitionSpacerSize = material.verticalPartitionSpacerSize,
        defaultPanePreferredWidth = material.defaultPanePreferredWidth,
        defaultPanePreferredHeight = material.defaultPanePreferredHeight,
        excludedBounds = material.excludedBounds,
        shouldAutoFocusCurrentDestination = LocalDesktop.current,
    )
}

/**
 * A supporting pane that the pane's own [width] decides (docs/ui.md), not the window's, as the page can sit in a detail pane: from an expanded
 * width [side] is beside [main], else there is one pane and this draws [fallback]. [main] and [side] get their pane's width; [main] also gets
 * whether [side] is beside it. Panes are tagged "$tag-main-pane" and [sideTag].
 */
@OptIn(ExperimentalMaterial3AdaptiveApi::class)
@Composable
fun SidePane(
    width: Dp,
    tag: String,
    sideTag: String,
    fallback: @Composable () -> Unit,
    main: @Composable (mainWidth: Dp) -> Unit,
    side: @Composable (sideWidth: Dp) -> Unit,
) {
    if (!paneSizeClass(width).atLeastExpanded) return fallback()
    val directive = paneDirective(paneAdaptiveInfo(width), partitions = 2)
    SidePaneScaffold(
        directive,
        SidePaneBeside,
        tag,
        sideTag,
        main = { BoxWithConstraints(Modifier.fillMaxSize()) { main(maxWidth) } },
        side = { BoxWithConstraints(Modifier.fillMaxSize()) { side(maxWidth) } },
    )
}

/**
 * A page with a header (about, actions) over a grid, laid out as Material's supporting pane (docs/ui.md): once the page's own [width] is expanded,
 * [header] is a supporting pane beside the grid, given its width, and each of the two is a card on the chrome; narrower, there is one pane and the page
 * draws the header as the grid's first row. [content] gets the main pane's width and whether the header is beside it. [headerScroll] is the pane's own
 * scroll. [tag] names the panes for tests.
 */
@OptIn(ExperimentalMaterial3AdaptiveApi::class)
@Composable
// why: the header and the content show in one pane layout or the other, never both, so only one copy of the slot is alive
@Suppress("ContentSlotReused")
fun HeaderBeside(
    width: Dp,
    tag: String,
    header: @Composable (width: Dp) -> Unit,
    headerScroll: ScrollState = rememberScrollState(),
    content: @Composable (mainWidth: Dp, beside: Boolean) -> Unit,
) {
    if (!paneSizeClass(width).atLeastExpanded) return content(width, false)
    val card = MaterialTheme.shapes.large
    SidePaneScaffold(
        paneDirective(paneAdaptiveInfo(width), partitions = 2, spacer = Spacing.sm),
        SidePaneBeside,
        tag,
        "$tag-header-pane",
        Modifier.background(MaterialTheme.colorScheme.surfaceContainer),
        main = { Surface(Modifier.fillMaxSize(), shape = card) { BoxWithConstraints { content(maxWidth, true) } } },
        side = {
            Surface(Modifier.fillMaxSize(), shape = card) {
                BoxWithConstraints {
                    val paneWidth = maxWidth
                    Column(Modifier.fillMaxSize().verticalScroll(headerScroll)) { header(paneWidth) }
                }
            }
        },
    )
}

/**
 * What a pane of [ListDetail] is given: its own [width], whether both panes show, the way back to the list (null on two panes) and how far the drag
 * handle's target reaches over the pane's edge ([handleReach]), where the pane has no controls of its own.
 */
class ListDetailPane(val width: Dp, val twoPane: Boolean, val back: (() -> Unit)?, val handleReach: Dp = 0.dp)

/** Two panes fit [info]'s window (Material's directive), so [ListDetail] shows the list and the detail side by side. */
@OptIn(ExperimentalMaterial3AdaptiveApi::class)
fun listDetailTwoPane(info: WindowAdaptiveInfo): Boolean = calculatePaneScaffoldDirective(info).maxHorizontalPartitions > 1

/** The smallest target a mouse needs. */
private val MOUSE_TARGET = 24.dp

private class LastKey<K : Any> {
    var value: K? = null
}

/**
 * Material's list-detail layout (ADR 0014 and docs/ui.md) driven by one [selected] key that the caller owns (saveable, deep links): on one pane the
 * list shows iff [selected] is null, else the detail; on two panes both show. Back, the system's or [ListDetailPane.back], calls
 * [onSelect] with null; on two panes only when [backOnTwoPanes]. [detail] gets the selection, or on one pane the last one while its pane
 * animates out; null only on two panes with nothing picked. Panes are tagged "$tag-list-pane", "$tag-detail-pane", "$tag-pane-handle";
 * [listWidth] and [anchors] size the list pane on two panes. With [cardGap], two panes are cards with edges of their own, that far apart on the chrome's colour;
 * with [listOnChrome] too, the list stands on that colour with no card, for rows that are cards themselves.
 */
@OptIn(ExperimentalMaterial3AdaptiveApi::class, ExperimentalComposeUiApi::class)
@Composable
fun <K : Any> ListDetail(
    selected: K?,
    onSelect: (K?) -> Unit,
    tag: String,
    listWidth: Dp,
    anchors: List<PaneExpansionAnchor>,
    modifier: Modifier = Modifier,
    info: WindowAdaptiveInfo = currentWindowAdaptiveInfoV2(),
    backOnTwoPanes: Boolean = false,
    cardGap: Dp? = null,
    listOnChrome: Boolean = false,
    list: @Composable (ListDetailPane) -> Unit,
    detail: @Composable (key: K?, pane: ListDetailPane) -> Unit,
) {
    val directive = paneDirective(info, spacer = cardGap)
    val twoPane = directive.maxHorizontalPartitions > 1
    // why: in the narrow gap between two cards a touch target would lie over what is at their edges, which a mouse does not need (A11Y-11)
    val handle = if (cardGap != null && LocalDesktop.current) MOUSE_TARGET else LocalMinimumInteractiveComponentSize.current
    val reach = if (twoPane) ((handle - directive.horizontalPartitionSpacerSize) / 2).coerceAtLeast(0.dp) else 0.dp
    // why: one card fills the pane the shell draws, so only two have edges; the surface stays, so a resize keeps what is in it
    val card = if (twoPane) MaterialTheme.shapes.large else RectangleShape
    val chrome = MaterialTheme.colorScheme.surfaceContainer
    // why: one Surface for every width, whose shape and colour alone change, since another composable in its place would forget what the pane holds
    val paneCard: @Composable (Boolean, @Composable () -> Unit) -> Unit = { onChrome, content ->
        if (cardGap == null) content() else Surface(Modifier.fillMaxSize(), shape = if (onChrome) RectangleShape else card, color = if (onChrome) chrome else MaterialTheme.colorScheme.surface, content = content)
    }
    val navigator = rememberListDetailPaneScaffoldNavigator<Nothing>(
        scaffoldDirective = directive,
        initialDestinationHistory = listOfNotNull(
            ThreePaneScaffoldDestinationItem<Nothing>(ListDetailPaneScaffoldRole.List),
            if (selected != null) ThreePaneScaffoldDestinationItem<Nothing>(ListDetailPaneScaffoldRole.Detail) else null,
        ),
    )
    // why: the caller owns the selection (deep links, restore), so the navigator follows it
    LaunchedEffect(selected != null) {
        val onDetail = navigator.currentDestination?.pane == ListDetailPaneScaffoldRole.Detail
        if (selected != null && !onDetail) {
            navigator.navigateTo(ListDetailPaneScaffoldRole.Detail)
        } else if (selected == null && onDetail) {
            navigator.navigateBack()
        }
    }
    // why: Compose Material3 Adaptive 1.3.0 has no NavigableListDetailPaneScaffold, so back goes through the caller-owned selection, including on two panes when asked
    BackHandler(enabled = selected != null && (!twoPane || backOnTwoPanes)) { onSelect(null) }
    // why: a plain holder, not state, so composition does not write state; the page being left stays drawn while its pane animates out
    val last = remember { LastKey<K>() }
    if (selected != null) last.value = selected
    val shown = selected ?: if (twoPane) null else last.value
    val back: (() -> Unit)? = if (twoPane) null else ({ onSelect(null) })
    val expansion = rememberPaneExpansionState(keyProvider = navigator.scaffoldValue, anchors = anchors)
    var widthPx by remember { mutableIntStateOf(0) }
    RestoreAnchorOnResize(expansion, widthPx, twoPane)
    ListDetailPaneScaffold(
        directive = directive,
        scaffoldState = navigator.scaffoldState,
        listPane = {
            AnimatedPane(Modifier.testTag("$tag-list-pane").then(if (twoPane) Modifier.preferredWidth(listWidth) else Modifier)) {
                paneCard(listOnChrome && twoPane) { BoxWithConstraints(Modifier.fillMaxSize()) { list(ListDetailPane(maxWidth, twoPane, null, reach)) } }
            }
        },
        detailPane = {
            AnimatedPane(Modifier.testTag("$tag-detail-pane")) {
                paneCard(false) { BoxWithConstraints(Modifier.fillMaxSize()) { detail(shown, ListDetailPane(maxWidth, twoPane, back, reach)) } }
            }
        },
        paneExpansionState = expansion,
        paneExpansionDragHandle = { state -> PaneDragHandle(state, tag, handle) },
        modifier = modifier.onSizeChanged { widthPx = it.width }.then(if (cardGap != null && twoPane) Modifier.background(chrome) else Modifier),
    )
}

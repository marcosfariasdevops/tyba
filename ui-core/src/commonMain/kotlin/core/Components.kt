package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuGroup
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenuPopup
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonColors
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MediumFlexibleTopAppBar
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SplitButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.adaptive.WindowAdaptiveInfo
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteType
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.unit.min
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import androidx.compose.ui.zIndex
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.CardShape
import io.gitlab.marcosfariasdev.tyba.sharedlogic.startup.StartupNotice
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailAction
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_cancel
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_more_options
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_failed
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_failed_show
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_no_extension
import io.gitlab.marcosfariasdev.tyba.uicore.resources.groups_kept_notice
import io.gitlab.marcosfariasdev.tyba.uicore.resources.nav_back
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

/** The app's one snackbar: [show] returns at once and outlives the screen that called it. */
class Notices(val host: SnackbarHostState, private val scope: CoroutineScope) {
    private val latest = HashMap<String, Job>()

    fun show(message: String, action: String? = null, onAction: () -> Unit = {}) {
        scope.launch { if (host.showSnackbar(message, action, duration = durationFor(action)) == SnackbarResult.ActionPerformed) onAction() }
    }

    /** Like [showSuspending], in place of the last notice of the same [kind], shown or still waiting, so the action on screen is the latest one's. */
    fun showLatest(kind: String, message: String, action: String, onAction: suspend () -> Unit) {
        latest.remove(kind)?.cancel()
        latest[kind] = scope.launch {
            // why: the action runs apart from this job, or the next notice of the kind would cancel it half way
            if (host.showSnackbar(message, action, duration = durationFor(action)) == SnackbarResult.ActionPerformed) scope.launch { onAction() }
        }
    }

    /** Like [show], for an action that suspends; the caller is not held while the snackbar is up. */
    fun showSuspending(message: String, action: String, onAction: suspend () -> Unit) {
        scope.launch { if (host.showSnackbar(message, action, duration = durationFor(action)) == SnackbarResult.ActionPerformed) onAction() }
    }
}

// why: Material 3 keeps a snackbar with an action up until dismissed, so an action snackbar names a finite duration
private fun durationFor(action: String?) = if (action == null) SnackbarDuration.Short else SnackbarDuration.Long

/** Shows what start-up or a refresh round wants the user told; a refresh failure offers to show the failed subscriptions. */
suspend fun Notices.show(notice: StartupNotice, nav: Navigator) = when (notice) {
    StartupNotice.CategoriesSplit -> show(getString(CoreRes.string.groups_kept_notice))
    is StartupNotice.RefreshFailed -> show(getString(CoreRes.string.feed_failed, notice.count), getString(CoreRes.string.feed_failed_show)) { nav.openFailedSubscriptions() }
    is StartupNotice.NoExtension -> show(getString(CoreRes.string.feed_no_extension, notice.count))
}

val LocalNotices = staticCompositionLocalOf<Notices> { error("Notices not provided") }

/**
 * The app's snackbar host, Material's own [Snackbar] on the highest surface container. Compact windows take the full width inside the 16dp margin;
 * from medium it keeps its natural width up to Material's widest ([Sizes.snackbarMax]). The caller centres it at the bottom.
 */
@Composable
fun NoticesHost(state: SnackbarHostState, modifier: Modifier = Modifier) {
    val window = LocalShell.current.window
    // why: Material's Snackbar carries 12dp of its own padding, so the window margin is what is left to add
    val placement = if (window.atLeastMedium) Modifier.widthIn(max = Sizes.snackbarMax) else Modifier.fillMaxWidth().padding(horizontal = window.windowMargin - 12.dp)
    val colors = MaterialTheme.colorScheme
    SnackbarHost(state, modifier.then(placement)) { data ->
        // why: the owner asked for a dark snackbar on the dark theme (#50); Material's inverse surface turns it light there
        Snackbar(
            data,
            containerColor = colors.surfaceContainerHighest,
            contentColor = colors.onSurface,
            actionColor = colors.primary,
            dismissActionContentColor = colors.onSurface,
        )
    }
}

/** True when the app runs with a mouse and keyboard (the desktop build). */
val LocalDesktop = staticCompositionLocalOf { false }

/** The desktop has a system tray the app can stay in. */
val LocalTray = staticCompositionLocalOf { false }

/** How the desktop shows a notification: its [SERVICE], the app's own [TRAY] icon, which is there only while the window is hidden, or [NONE]. */
enum class DesktopNotifications { SERVICE, TRAY, NONE }

val LocalDesktopNotifications = staticCompositionLocalOf { DesktopNotifications.SERVICE }

/** What screens get from the app's frame: the [nav]igator, the [suite] of navigation it draws and the [window]'s Material size classes. */
class Shell(val nav: Navigator, val suite: NavigationSuiteType, val window: WindowAdaptiveInfo) {
    val rail: Boolean get() = suite.isRail
}

val LocalShell = staticCompositionLocalOf<Shell> { error("Shell not provided") }

@Composable
fun ScrollToTopOnReselect(place: PlaceRoot, state: LazyGridState) = ScrollToTopOnReselect(place, state) { animate -> if (animate) state.animateScrollToItem(0) else state.scrollToItem(0) }

/** [ScrollToTopOnReselect] for a list that is a column, such as the Music feed's shelves. */
@Composable
fun ScrollToTopOnReselect(place: PlaceRoot, state: LazyListState) = ScrollToTopOnReselect(place, state) { animate -> if (animate) state.animateScrollToItem(0) else state.scrollToItem(0) }

// why: [state] is only the effect's key, so a new list restarts the collector; [toTop] does the typed scroll
@Composable
private fun ScrollToTopOnReselect(place: PlaceRoot, state: Any, toTop: suspend (animate: Boolean) -> Unit) {
    val reselected = LocalShell.current.nav.reselected
    val reduce = reduceMotion()
    val scroll by rememberUpdatedState(toTop)
    LaunchedEffect(reselected, state, reduce) {
        // why: collectLatest drops a scroll still waiting on a list that is not drawn, so it never blocks the next reselect
        reselected.collectLatest { if (it == place) scroll(!reduce) }
    }
}

/**
 * A screen's bar: [title], back, [actions], then its [filters] row (beside the title from rail width).
 * Under the desktop header a top-level screen drops the title (the selected tab already names it) and puts filters and actions in one row.
 * [lead] stands in the title's place, for a bar whose first item is a control, and then [filters] is always the row below. [under] is what stands below the bar at every
 * width: the filters in use, or the chips of a pane too narrow to have them beside its title.
 * A [search] replaces the title with Material's search bar ([ScreenSearchBar]); one with a [SearchToggle] is the first action until it opens. [scroll] (from [rememberBarScroll], its [BarKind] matching the
 * bar drawn) hides or collapses the bar with the screen's content, which carries [barScroll]. A [flexible] bar is Material's medium flexible
 * one, for a page named by its content: the title is large over the content and collapses on scroll, to two lines when long. A [subtitle] sits under a small bar's title.
 * [container] is the bar's colour, [barColour] unless the page draws something behind its bar; [overImage], that is an image, so the back button
 * stands on a scrim.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AppBar(
    title: String,
    onBack: (() -> Unit)? = null,
    filters: (@Composable () -> Unit)? = null,
    search: SearchSpec? = null,
    scroll: BarScroll? = null,
    flexible: Boolean = false,
    subtitle: String? = null,
    container: Color = barColour(),
    overImage: Boolean = false,
    lead: (@Composable () -> Unit)? = null,
    under: (@Composable () -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val shell = LocalShell.current
    if (search != null && search.toggle?.open != false) {
        ScreenSearchBar(search, container, onBack, scroll?.search, actions)
        filters?.invoke()
        under?.invoke()
        return
    }
    // why: from rail width the chips fit beside the title (they scroll), so they share its row instead of adding one
    val filtersBesideTitle = filters != null && shell.rail && !flexible && lead == null
    // why: a button's scrim is as wide as its target, so it needs a gap to the edge that a bare icon has within its own
    val extraMargin = (LocalGridMargin.current - Spacing.gutter).coerceAtLeast(if (overImage) Spacing.xs else 0.dp)
    val titleContent: @Composable () -> Unit = lead ?: {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (subtitle == null) {
                // why: a page whose content shows the title passes none, and an empty heading is a stop with no name for a screen reader
                if (title.isNotEmpty()) Text(title, Modifier.semantics { heading() }, maxLines = if (flexible) 2 else 1, overflow = TextOverflow.Ellipsis)
            } else {
                Column {
                    if (title.isNotEmpty()) Text(title, Modifier.semantics { heading() }, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (filtersBesideTitle) Box(Modifier.weight(1f)) { filters() }
        }
    }
    val navigationIcon: @Composable () -> Unit = {
        val back = stringResource(CoreRes.string.nav_back)
        when {
            onBack == null -> Unit
            overImage -> RoundAction(Icons.AutoMirrored.Filled.ArrowBack, back, onBack, colors = imageActionColors())
            else -> IconAction(Icons.AutoMirrored.Filled.ArrowBack, back, onBack)
        }
    }
    // why: Material's bar insets its content by 16dp; from medium the window margin is 24dp, and the grid below sits on it
    val insets = barInsets().add(WindowInsets(left = extraMargin, right = extraMargin))
    val colors = TopAppBarDefaults.topAppBarColors(containerColor = container, scrolledContainerColor = container)
    if (flexible) {
        MediumFlexibleTopAppBar(
            title = titleContent,
            modifier = Modifier.semantics { isTraversalGroup = true },
            navigationIcon = navigationIcon,
            actions = actions,
            windowInsets = insets,
            colors = colors,
            scrollBehavior = scroll?.top,
        )
    } else {
        TopAppBar(
            modifier = Modifier.semantics { isTraversalGroup = true },
            title = titleContent,
            navigationIcon = navigationIcon,
            actions = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    search?.toggle?.let { SearchAction(it, search.hint) }
                    actions()
                }
            },
            windowInsets = insets,
            colors = colors,
            scrollBehavior = scroll?.top,
        )
    }
    if (!filtersBesideTitle) filters?.invoke()
    under?.invoke()
}

/** The icon that opens a bar's search, which takes the focus back when its field closes. */
@Composable
private fun SearchAction(toggle: SearchToggle, hint: String) {
    val focus = remember { FocusRequester() }
    SideEffect(Unit) {
        if (toggle.focusIcon) focus.requestFocus()
        toggle.focusIcon = false
    }
    SearchAction(hint, Modifier.testTag("bar-search").focusRequester(focus), toggle::show)
}

/** The search icon of a bar, for one whose search is another page's. */
@Composable
fun SearchAction(hint: String, modifier: Modifier = Modifier, onClick: () -> Unit) = IconAction(Icons.Default.Search, hint, onClick, modifier)

/** An [AppBar]'s colour. */
// why: the rail layout draws content as a rounded card on the chrome, so its bar sits on the card's colour
@Composable
@ReadOnlyComposable
fun barColour(): Color = if (LocalShell.current.rail) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.surfaceContainer

/**
 * The bar's overflow menu (docs/ui.md): the last action on the bar, a ⋮ opening a menu of the screen's rarer and destructive actions.
 * [items] gets a close function to call before running an item. A [round] one is a [RoundAction] in these [colors], for a row of them in the page or a bar over an image.
 */
@Composable
fun OverflowAction(round: Boolean = false, colors: IconButtonColors = pageActionColors(), items: @Composable ColumnScope.(close: () -> Unit) -> Unit) = Box {
    var open by remember { mutableStateOf(false) }
    val label = stringResource(CoreRes.string.common_more_options)
    if (round) RoundAction(Icons.Default.MoreVert, label, { open = true }, colors = colors) else BarAction(Icons.Default.MoreVert, label, { open = true })
    DropdownMenu(open, { open = false }) { items { open = false } }
}

/** The overflow of [actions] as Material's grouped menu: the rows of one [DetailAction.group] stand together under its name, in the order they first come. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun GroupedOverflowAction(actions: List<DetailAction>, round: Boolean = false, colors: IconButtonColors = pageActionColors()) = Box {
    var open by remember { mutableStateOf(false) }
    val label = stringResource(CoreRes.string.common_more_options)
    if (round) RoundAction(Icons.Default.MoreVert, label, { open = true }, colors = colors) else BarAction(Icons.Default.MoreVert, label, { open = true })
    DropdownMenuPopup(open, { open = false }) {
        val groups = actions.groupBy { it.group }.entries.toList()
        groups.forEachIndexed { index, (name, rows) ->
            DropdownMenuGroup(MenuDefaults.groupShape(index, groups.size), containerColor = MaterialTheme.colorScheme.surfaceContainerHigh) {
                name?.let { MenuDefaults.DropdownMenuGroupLabel { Text(it, color = MaterialTheme.colorScheme.primary) } }
                rows.forEachIndexed { i, a ->
                    DropdownMenuItem(
                        {
                            open = false
                            a.onClick()
                        },
                        { Text(a.label) },
                        MenuDefaults.itemShape(i, rows.size).shape,
                        leadingIcon = { Icon(a.icon, null) },
                        enabled = a.enabled,
                    )
                }
            }
            if (index < groups.lastIndex) Spacer(Modifier.height(MenuDefaults.GroupSpacing))
        }
    }
}

/** One row of an [OverflowAction] menu. */
@Composable
fun OverflowItem(label: String, icon: ImageVector, enabled: Boolean = true, onClick: () -> Unit) = DropdownMenuItem({ Text(label) }, onClick, leadingIcon = { Icon(icon, null) }, enabled = enabled)

/** A row of an [OverflowAction] menu that turns something on or off: a check at its end while it is [on]. [modifier] is the row's. */
@Composable
fun OverflowToggle(label: String, icon: ImageVector, on: Boolean, modifier: Modifier = Modifier, onChange: (Boolean) -> Unit) = DropdownMenuItem(
    { Text(label) },
    { onChange(!on) },
    modifier.semantics {
        role = Role.Checkbox
        toggleableState = ToggleableState(on)
    },
    leadingIcon = { Icon(icon, null) },
    trailingIcon = if (on) ({ Icon(Icons.Default.Check, null) }) else null,
)

/**
 * The space above every top bar, title or search (docs/ui.md): Material's system-bar insets, with at least [BarTopGap] at the top.
 * Material's bars sit 4dp under the status bar, which gives them room on a phone; a desktop window and the rail's content card have no
 * status bar, so without the gap the bar touched the top edge.
 */
@Composable
fun barInsets(): WindowInsets = TopAppBarDefaults.windowInsets.union(WindowInsets(top = BarTopGap))

private val BarTopGap = Spacing.md

/** A screen action in an [AppBar]: an icon button with a tooltip; [active] marks a filter in use. */
@Composable
fun BarAction(icon: ImageVector, label: String, onClick: () -> Unit, enabled: Boolean = true, active: Boolean = false) = IconAction(icon, label, onClick, enabled = enabled, tint = if (active) MaterialTheme.colorScheme.primary else LocalContentColor.current)

/** An icon button whose label is both its content description and its tooltip. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IconAction(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tint: Color = LocalContentColor.current,
) {
    Tip(label, TipSide.Below) {
        IconButton(onClick = onClick, shapes = IconButtonDefaults.shapes(), modifier = modifier, enabled = enabled) { Icon(icon, label, tint = if (enabled) tint else LocalContentColor.current) }
    }
}

/** What a [RoundAction] is in among the buttons of a page. */
@Composable
fun pageActionColors(): IconButtonColors = IconButtonDefaults.filledIconButtonColors(MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.colorScheme.onSurface)

/** What a [RoundAction] is in over an image, light or dark. */
@Composable
fun imageActionColors(): IconButtonColors = IconButtonDefaults.filledIconButtonColors(if (LocalAccessibility.current.highContrast) Scrim else MaterialTheme.colorScheme.scrim.copy(alpha = IMAGE_SCRIM), OnScrim)

private const val IMAGE_SCRIM = 0.45f

/** An icon button on a round container as large as its touch target, for an action in the page beside its labelled buttons. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun RoundAction(icon: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, colors: IconButtonColors = pageActionColors()) = Tip(label, TipSide.Below) {
    FilledIconButton(
        onClick,
        IconButtonDefaults.shapes(),
        modifier.size(Sizes.touchTarget),
        enabled,
        colors,
    ) { Icon(icon, label) }
}

/** Where a tooltip shows, next to its control. */
// why: Material's TooltipAnchorPosition is experimental, and in a signature it would ask every caller to opt in
enum class TipSide { Above, Below }

@OptIn(ExperimentalMaterial3Api::class)
internal fun TipSide.anchor(): TooltipAnchorPosition = when (this) {
    TipSide.Above -> TooltipAnchorPosition.Above
    TipSide.Below -> TooltipAnchorPosition.Below
}

/** Material's plain tooltip of [label] over [content], for a button that shows no label of its own; with [show] false, [content] alone. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Tip(label: String, side: TipSide = TipSide.Above, show: Boolean = true, content: @Composable () -> Unit) {
    if (!show) return content()
    TooltipBox(
        positionProvider = TooltipDefaults.rememberTooltipPositionProvider(side.anchor()),
        tooltip = { PlainTooltip { Text(label) } },
        state = rememberTooltipState(),
        content = content,
    )
}

/** The trailing arrow of a split button: Material's chevron, turned up while its menu is [open]. */
@Composable
fun SplitArrow(open: Boolean) {
    val turn by animateFloatAsState(if (open) 180f else 0f)
    Icon(Icons.Default.KeyboardArrowDown, null, Modifier.size(SplitButtonDefaults.TrailingIconSize).graphicsLayer { rotationZ = turn })
}

@Composable
fun EmptyState(
    icon: ImageVector,
    message: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: () -> Unit = {},
    actionIcon: ImageVector? = null,
    title: String? = null,
) = EmptyColumn(icon, title, message, modifier) {
    if (actionLabel != null) {
        FilledTonalButton(onAction, Modifier.padding(top = Spacing.lg)) { ActionContent(actionLabel, actionIcon) }
    }
}

/** A next step an empty screen offers. */
class EmptyAction(val label: String, val icon: ImageVector? = null, val onClick: () -> Unit)

/** The empty state of a screen nothing was put in yet (docs/ui.md): what is missing, what goes there, and the [primary] and [secondary] next steps. */
@Composable
fun EmptyState(icon: ImageVector, title: String, message: String, primary: EmptyAction, secondary: EmptyAction, modifier: Modifier = Modifier) = EmptyColumn(icon, title, message, modifier) { NextSteps(primary, secondary, Modifier.padding(top = Spacing.xl)) }

/** [primary] as a filled button and [secondary] as a text one: side by side from [SideBySideSteps] of room, one under the other below it. */
@Composable
fun NextSteps(primary: EmptyAction, secondary: EmptyAction, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val first: @Composable () -> Unit = { Button(primary.onClick, Modifier.heightIn(min = 48.dp)) { ActionContent(primary.label, primary.icon) } }
        val second: @Composable () -> Unit = { TextButton(secondary.onClick) { ActionContent(secondary.label, secondary.icon) } }
        if (maxWidth < SideBySideSteps) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                first()
                second()
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
                first()
                second()
            }
        }
    }
}

// why: a phone's page and a card in it are narrower, a pane from medium up is wider
private val SideBySideSteps = 450.dp

@Composable
private fun ActionContent(label: String, icon: ImageVector?) {
    if (icon != null) {
        Icon(icon, null, Modifier.size(ButtonDefaults.IconSize))
        Spacer(Modifier.width(ButtonDefaults.IconSpacing))
    }
    Text(label)
}

@Composable
private fun EmptyColumn(icon: ImageVector, title: String?, message: String, modifier: Modifier, actions: @Composable () -> Unit) {
    // why: scrollable so pull-to-refresh still works over an empty screen
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(Spacing.xxl),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(Sizes.emptyIcon * 2).background(MaterialTheme.colorScheme.surfaceContainerHigh, CircleShape),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, null, Modifier.size(Sizes.emptyIcon), tint = MaterialTheme.colorScheme.primary) }
        if (title != null) Text(title, Modifier.padding(top = Spacing.xl), style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Text(
            message,
            Modifier.padding(top = if (title == null) Spacing.xl else Spacing.sm).widthIn(max = Sizes.textMax).semantics { liveRegion = LiveRegionMode.Polite },
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        actions()
    }
}

@Composable
fun SkeletonBlock(modifier: Modifier = Modifier, shape: Shape = MaterialTheme.shapes.small) = Box(modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh, shape))

// why: same shape and colour as [Thumbnail] before its image arrives, so the card fills in without a jump
@Composable
fun ThumbnailSkeleton(shape: Shape, modifier: Modifier = Modifier, aspect: Float = CardShape.LANDSCAPE.aspect, height: Dp? = null) = Box(modifier.then(if (height == null) Modifier.aspectRatio(aspect) else Modifier.height(height)).testTag("skeleton-thumb").background(MaterialTheme.colorScheme.surfaceContainerHighest, shape))

@Composable
@ReadOnlyComposable
private fun lineHeight(style: TextStyle): Dp = with(LocalDensity.current) {
    (if (style.lineHeight.isSpecified) style.lineHeight else style.fontSize * 1.4f).toDp()
}

/** A box of [lines] lines of [style] holding bars of the given width fractions, each a bit shorter than a line. */
@Composable
fun SkeletonLines(style: TextStyle, modifier: Modifier = Modifier, vararg widths: Float) {
    val line = lineHeight(style)
    Column(modifier.fillMaxWidth().height(line * widths.size)) {
        widths.forEach { w -> Box(Modifier.fillMaxWidth().height(line), Alignment.CenterStart) { SkeletonBlock(Modifier.fillMaxWidth(w).height(line - 4.dp)) } }
    }
}

/** Whether a skeleton has waited [delayMillis]; one state per list, read by every skeleton slot so scrolling a slot off and back does not wait again. */
@Composable
fun rememberSkeletonDelay(delayMillis: Long = 200): State<Boolean> {
    val shown = remember(delayMillis) { mutableStateOf(delayMillis <= 0) }
    if (delayMillis > 0) {
        LaunchedEffect(delayMillis) {
            delay(delayMillis)
            shown.value = true
        }
    }
    return shown
}

/** Composes nothing for [delayMillis], then [content], so a fast load never flashes a skeleton of the wrong shape. */
@Composable
fun DelayedSkeleton(delayMillis: Long = 200, content: @Composable () -> Unit) {
    val shown by rememberSkeletonDelay(delayMillis)
    if (shown) content()
}

/** Measures like [MediaRow]; keep in step when MediaRow changes. */
@Composable
fun SkeletonRow(modifier: Modifier = Modifier, thumbnail: Dp = Sizes.rowThumbnail, large: Boolean = false, shape: CardShape = CardShape.LANDSCAPE) {
    val type = MaterialTheme.typography
    // why: 10dp is what a Material list item leaves above and below its content
    val vertical = if (large) Spacing.sm else 10.dp
    Row(
        modifier.fillMaxWidth().padding(start = if (large) Spacing.sm else LocalGridMargin.current, end = Spacing.xs, top = vertical, bottom = vertical),
        verticalAlignment = if (large) Alignment.Top else Alignment.CenterVertically,
    ) {
        ThumbnailSkeleton(MaterialTheme.shapes.medium, Modifier.width(rowThumbnailWidth(thumbnail, shape)), shape.aspect)
        Column(Modifier.weight(1f).padding(start = if (large) Spacing.lg else Spacing.md, end = Spacing.xs, top = if (large) Spacing.xs else 0.dp)) {
            SkeletonLines(if (large) type.titleMedium else type.titleSmall, Modifier, 1f, 0.6f)
            SkeletonLines(if (large) type.bodyMedium else type.bodySmall, Modifier.padding(top = if (large) Spacing.xs else 2.dp), 0.5f)
        }
        Spacer(Modifier.size(48.dp))
    }
}

/** Measures like [MediaCard]; keep in step when MediaCard changes. */
@Composable
fun SkeletonCard(modifier: Modifier = Modifier, large: Boolean = false, shape: CardShape = CardShape.LANDSCAPE, cell: JustifiedCell? = null) {
    val type = MaterialTheme.typography
    Column(modifier.padding(horizontal = cell?.inset ?: Spacing.sm, vertical = Spacing.sm)) {
        ThumbnailSkeleton(MaterialTheme.shapes.medium, Modifier.fillMaxWidth(), shape.aspect, cell?.height)
        if (shape == CardShape.LANDSCAPE || cell != null) {
            SkeletonLines(if (large) type.titleMedium else type.titleSmall, Modifier.padding(top = Spacing.sm), 1f)
        } else {
            SkeletonLines(if (large) type.titleMedium else type.titleSmall, Modifier.padding(top = Spacing.sm), 1f, 0.6f)
        }
        SkeletonLines(if (large) type.bodyMedium else type.bodySmall, Modifier.padding(top = 2.dp), 0.5f)
    }
}

/** Measures like the Feed's media chips and the filters' icon after them ([icon]); keep in step when they change. */
@Composable
fun ChipBarSkeleton(icon: Boolean, modifier: Modifier = Modifier) = Row(modifier, Arrangement.spacedBy(Spacing.sm), Alignment.CenterVertically) {
    // why: real chips take the 48dp touch height, so the row keeps the same height when they replace the skeletons
    repeat(3) { SkeletonBlock(Modifier.minimumInteractiveComponentSize().size(width = 72.dp, height = 32.dp)) }
    if (icon) {
        Spacer(Modifier.weight(1f))
        SkeletonBlock(Modifier.minimumInteractiveComponentSize().size(24.dp))
    }
}

/** A progress bar laid over the top of what follows, so content does not move when loading starts or ends. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun LoadingBar(visible: Boolean) = Box(
    Modifier.fillMaxWidth().zIndex(1f).layout { m, c ->
        val p = m.measure(c.copy(minHeight = 0, maxHeight = Constraints.Infinity))
        layout(p.width, 0) { p.place(0, 0) }
    },
) { if (visible) LinearWavyProgressIndicator(Modifier.fillMaxWidth()) }

/** Dialog confirm action: a [TextButton] with a leading [icon] before the [label]. */
@Composable
fun ConfirmButton(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    color: Color = Color.Unspecified,
) {
    TextButton(onClick, modifier, enabled, contentPadding = ButtonDefaults.TextButtonWithIconContentPadding) {
        // why: an Unspecified tint draws the vector black instead of in the button colour
        Icon(icon, null, Modifier.size(ButtonDefaults.IconSize), tint = color.takeOrElse { LocalContentColor.current })
        Spacer(Modifier.width(ButtonDefaults.IconSpacing))
        Text(label, color = color)
    }
}

@Composable
fun ConfirmDialog(
    title: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    text: String? = null,
    destructive: Boolean = false,
    icon: ImageVector = if (destructive) Icons.Default.Delete else Icons.Default.Check,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = text?.let { { Text(it) } },
        confirmButton = {
            ConfirmButton(confirmLabel, icon, {
                onDismiss()
                onConfirm()
            }, color = if (destructive) MaterialTheme.colorScheme.error else Color.Unspecified)
        },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(CoreRes.string.common_cancel)) } },
    )
}

@Composable
fun SectionHeader(text: String, modifier: Modifier = Modifier, inset: Dp = Spacing.gutter, help: String? = null, trailing: (@Composable () -> Unit)? = null, learnMore: (() -> Unit)? = null) {
    val padding = modifier.fillMaxWidth().padding(start = inset, end = inset, top = Spacing.lg, bottom = Spacing.xs)
    if (trailing != null) {
        return Row(padding, verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                Text(text, Modifier.weight(1f, fill = false).semantics { heading() }, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                if (help != null) HelpButton(text, help, Modifier.padding(start = Spacing.xs), learnMore = learnMore)
            }
            trailing()
        }
    }
    if (help == null) return Text(text, padding.semantics { heading() }, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
    Row(padding, verticalAlignment = Alignment.CenterVertically) {
        Text(text, Modifier.semantics { heading() }, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        HelpButton(text, help, Modifier.padding(start = Spacing.xs), learnMore = learnMore)
    }
}

/** The image when there is one that loads, otherwise the name's initial; [onLoaded] gets the image once it is drawn. */
@Composable
fun Avatar(name: String, imageUrl: String?, modifier: Modifier = Modifier, size: Dp = Sizes.avatar, source: String? = null, onLoaded: (url: String) -> Unit = {}) = AvatarCircle(name, size, modifier) {
    if (imageUrl != null) AsyncImage(sourceImageModel(LocalPlatformContext.current, imageUrl, source), null, Modifier.fillMaxSize().mediaCorrection(), contentScale = ContentScale.Crop, onSuccess = { onLoaded(imageUrl) })
}

/** [Avatar] with a [picture] the app holds in memory, which has no URL. */
@Composable
fun PictureAvatar(name: String, picture: ByteArray?, modifier: Modifier = Modifier, size: Dp = Sizes.avatar) = AvatarCircle(name, size, modifier) {
    if (picture != null) AsyncImage(picture, null, Modifier.fillMaxSize().mediaCorrection(), contentScale = ContentScale.Crop)
}

@Composable
private fun AvatarCircle(name: String, size: Dp, modifier: Modifier, image: @Composable () -> Unit) {
    Box(
        modifier.size(size).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            name.trim().take(1).uppercase(),
            Modifier.clearAndSetSemantics {},
            style = when {
                size < Sizes.avatar -> MaterialTheme.typography.labelMedium
                size > Sizes.avatar -> MaterialTheme.typography.headlineSmall
                else -> MaterialTheme.typography.titleMedium
            },
            color = MaterialTheme.colorScheme.onPrimaryContainer,
        )
        image()
    }
}

/**
 * Adaptive overflow container for [OverflowChipRow] (docs/ui.md): a [ModalBottomSheet] on compact windows, or Material's menu popup
 * from medium width up (matching docs/ui.md); call it inside a Box with the chip.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
// why: a popup or a sheet, never both; a window class change moves the content to another window, which keeps no slot state anyway
@Suppress("ContentSlotReused")
fun ChipPopup(onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    if (dialogFits()) {
        DropdownMenu(true, onDismiss) {
            // why: the menu sizes to its content, so the chips' own width cap is what keeps a long list wrapping instead of running off the window
            Column(Modifier.widthIn(max = 520.dp).padding(horizontal = Spacing.md, vertical = Spacing.xs), verticalArrangement = Arrangement.spacedBy(Spacing.sm), content = content)
        }
    } else {
        ModalBottomSheet(
            onDismiss,
            sheetState = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded)),
        ) {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = Spacing.gutter).padding(bottom = Spacing.xxl),
                verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                content = content,
            )
        }
    }
}

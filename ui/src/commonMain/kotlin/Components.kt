package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.material.icons.filled.Search
import androidx.compose.ui.unit.min
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Check
import androidx.compose.foundation.background
import androidx.compose.ui.zIndex
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.layout.layout
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Surface
import androidx.compose.runtime.remember
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.KeyboardArrowDown
import io.gitlab.marcosfariasdev.tyba.core.library.rule
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.foundation.layout.Spacer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ButtonDefaults
import coil3.compose.AsyncImage
import io.gitlab.marcosfariasdev.tyba.core.library.Group
import io.gitlab.marcosfariasdev.tyba.core.library.PrototypeVariant
import io.gitlab.marcosfariasdev.tyba.core.library.StartupNotice
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

/** The app's one snackbar: [show] returns at once and outlives the screen that called it. */
internal class Notices(val host: SnackbarHostState, private val scope: CoroutineScope) {
    fun show(message: String, action: String? = null, onAction: () -> Unit = {}) {
        scope.launch { if (host.showSnackbar(message, action, duration = durationFor(action)) == SnackbarResult.ActionPerformed) onAction() }
    }

    /** Like [show], for an action that suspends; the caller is not held while the snackbar is up. */
    fun showSuspending(message: String, action: String, onAction: suspend () -> Unit) {
        scope.launch { if (host.showSnackbar(message, action, duration = durationFor(action)) == SnackbarResult.ActionPerformed) onAction() }
    }
}

// why: Material 3 keeps a snackbar with an action up until dismissed, so an action snackbar names a finite duration
private fun durationFor(action: String?) = if (action == null) SnackbarDuration.Short else SnackbarDuration.Long

/** Shows what start-up or a refresh round wants the user told; a refresh failure offers to show the failed subscriptions. */
internal suspend fun Notices.show(notice: StartupNotice, nav: Navigator) = when (notice) {
    StartupNotice.CategoriesSplit -> show(getString(Res.string.groups_kept_notice))
    is StartupNotice.RefreshFailed -> show(getString(Res.string.feed_failed, notice.count), getString(Res.string.feed_failed_show)) { nav.openFailedSubscriptions() }
    is StartupNotice.NoExtension -> show(getString(Res.string.feed_no_extension, notice.count))
}

internal val LocalNotices = staticCompositionLocalOf<Notices> { error("Notices not provided") }

/** A snackbar host drawn with the theme's shape and colour roles; the app's and the player's hosts both use it. */
@Composable
internal fun ThemedSnackbarHost(state: SnackbarHostState, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    SnackbarHost(state, modifier) { data ->
        Snackbar(
            data,
            Modifier.padding(Spacing.md),
            shape = MaterialTheme.shapes.medium,
            containerColor = colors.surfaceContainerHighest,
            contentColor = colors.onSurface,
            actionColor = colors.primary,
            dismissActionContentColor = colors.onSurface,
        )
    }
}

/** True when the app runs with a mouse and keyboard (the desktop build). */
internal val LocalDesktop = staticCompositionLocalOf { false }

/** The desktop has a system tray the app can stay in. */
internal val LocalTray = staticCompositionLocalOf { false }

/** What screens get from the app's frame: the [nav]igator and how the frame is laid out. */
internal class Shell(val nav: Navigator, val layout: NavLayout, val wide: Boolean) {
    val rail: Boolean get() = layout == NavLayout.RAIL
    val topNav: Boolean get() = layout == NavLayout.TOP
}

internal val LocalShell = staticCompositionLocalOf<Shell> { error("Shell not provided") }

// TODO(#103): read by the app bar; removed with the chrome prototype
internal val LocalChromeVariant = staticCompositionLocalOf { PrototypeVariant.OFF }

@Composable
internal fun ScrollToTopOnReselect(route: String, state: LazyGridState) {
    val reselected = LocalShell.current.nav.reselected
    val reduce = reduceMotion()
    LaunchedEffect(reselected, state, reduce) {
        reselected.collect { if (it == route) if (reduce) state.scrollToItem(0) else state.animateScrollToItem(0) }
    }
}

/** True inside the desktop toolbar row, where a [BarAction] shows its label. */
internal val LocalToolbar = staticCompositionLocalOf { false }

/**
 * A screen's bar: [title], back, [actions], then its [filters] row (beside the title from rail width).
 * Under the desktop header a top-level screen drops the title (the selected tab already names it) and puts filters and actions in one row.
 * A [search] shows as a field before the actions where the screen is wide enough; on a narrower one it is an action that turns the bar into the field.
 */
@Composable
internal fun AppBar(
    title: String,
    onBack: (() -> Unit)? = null,
    filters: (@Composable () -> Unit)? = null,
    search: SearchSpec? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    if (search == null) return BarRow(title, onBack, filters, null, null, actions)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val width = maxWidth
        val wide = width >= Sizes.searchExpanded
        Column {
            if (!wide && search.open) {
                OpenSearchBar(search)
                filters?.invoke()
            } else BarRow(title, onBack, filters, search, if (wide) min(Sizes.headerSearch, width * 0.4f) else null, actions)
        }
    }
}

/** [AppBar] without its open narrow search: [fieldWidth] is the width of the search field shown in the bar, null for the search action instead. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BarRow(
    title: String,
    onBack: (() -> Unit)?,
    filters: (@Composable () -> Unit)?,
    search: SearchSpec?,
    fieldWidth: Dp?,
    actions: @Composable RowScope.() -> Unit,
) {
    val shell = LocalShell.current
    val searchSlot: @Composable () -> Unit = {
        if (search != null) {
            if (fieldWidth != null) SearchPill(search, Modifier.width(fieldWidth), height = if (LocalToolbar.current) Sizes.toolbarSearch else Sizes.searchPill)
            else BarAction(Icons.Default.Search, search.hint, search.onOpen, text = stringResource(Res.string.common_search))
        }
    }
    if (shell.topNav && onBack == null) {
        CompositionLocalProvider(LocalToolbar provides true) {
            Row(Modifier.fillMaxWidth().padding(end = Spacing.gutter, top = Spacing.sm, bottom = Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { filters?.invoke() }
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
                    searchSlot()
                    actions()
                }
            }
        }
        return
    }
    // why: under the desktop header a sub-screen's title sits on the content surface, or two chrome bands stack
    // TODO(#103): the chrome prototype's A, B, C and D all put the top bar on the content colour on a rail layout
    val chromeVariant = LocalChromeVariant.current
    val chrome = if (shell.topNav || (shell.rail && chromeVariant != PrototypeVariant.OFF)) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.surfaceContainer
    // why: from rail width the chips fit beside the title (they scroll), so they share its row instead of adding one
    val filtersBesideTitle = filters != null && shell.rail
    TopAppBar(
        modifier = Modifier.semantics { isTraversalGroup = true },
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, Modifier.semantics { heading() }, style = if (shell.topNav) MaterialTheme.typography.headlineSmall else LocalTextStyle.current)
                if (filtersBesideTitle) Box(Modifier.weight(1f)) { filters?.invoke() }
            }
        },
        navigationIcon = { if (onBack != null) IconAction(Icons.AutoMirrored.Filled.ArrowBack, stringResource(Res.string.nav_back), onBack) },
        actions = {
            // why: a sub-screen under the desktop header gets the same labelled toolbar buttons as a top-level screen
            CompositionLocalProvider(LocalToolbar provides shell.topNav) {
                Row(Modifier.padding(end = if (shell.topNav) Spacing.gutter else 0.dp), Arrangement.spacedBy(if (shell.topNav) Spacing.sm else 0.dp), Alignment.CenterVertically) {
                    searchSlot()
                    actions()
                }
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(containerColor = chrome, scrolledContainerColor = chrome),
    )
    if (!filtersBesideTitle) filters?.invoke()
}

/**
 * A screen action in an [AppBar]: an icon button with a tooltip, or a labelled button in the desktop toolbar.
 * [text] replaces [label] on the button (the layout menu shows the current layout); [active] marks a filter in use; [primary] is the screen's main action.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun BarAction(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    active: Boolean = false,
    primary: Boolean = false,
    text: String = label,
    trailingIcon: ImageVector? = null,
) {
    if (!LocalToolbar.current) return IconAction(icon, label, onClick, enabled = enabled, tint = if (active) MaterialTheme.colorScheme.primary else LocalContentColor.current)
    // why: chip height, so the actions line up with the filter chips on the same row
    val h = ButtonDefaults.ExtraSmallContainerHeight
    val iconSize = ButtonDefaults.iconSizeFor(h)
    val content: @Composable RowScope.() -> Unit = {
        Icon(icon, null, Modifier.size(iconSize))
        Spacer(Modifier.width(ButtonDefaults.iconSpacingFor(h)))
        Text(text, maxLines = 1, style = MaterialTheme.typography.labelLarge)
        if (trailingIcon != null) Icon(trailingIcon, null, Modifier.padding(start = Spacing.xs).size(iconSize))
    }
    val m = Modifier.height(h).semantics { contentDescription = label }
    val padding = ButtonDefaults.contentPaddingFor(h)
    if (primary || active) FilledTonalButton(onClick, m, enabled, contentPadding = padding, content = content)
    else OutlinedButton(onClick, m, enabled, contentPadding = padding, content = content)
}

/** An icon button whose label is both its content description and its tooltip. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun IconAction(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tint: Color = LocalContentColor.current,
) {
    TooltipBox(
        positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Below),
        tooltip = { PlainTooltip { Text(label) } },
        state = rememberTooltipState(),
    ) {
        IconButton(onClick = onClick, shapes = IconButtonDefaults.shapes(), modifier = modifier, enabled = enabled) { Icon(icon, label, tint = if (enabled) tint else LocalContentColor.current) }
    }
}

@Composable
internal fun EmptyState(
    icon: ImageVector,
    message: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: () -> Unit = {},
) {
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
        Text(
            message,
            Modifier.padding(top = Spacing.xl).widthIn(max = Sizes.textMax).semantics { liveRegion = LiveRegionMode.Polite },
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        if (actionLabel != null) FilledTonalButton(onAction, Modifier.padding(top = Spacing.lg)) { Text(actionLabel) }
    }
}

@Composable
private fun SkeletonBlock(modifier: Modifier, shape: Shape = MaterialTheme.shapes.small) =
    Box(modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh, shape))

// why: same shape and colour as [Thumbnail] before its image arrives, so the card fills in without a jump
@Composable
private fun ThumbnailSkeleton(modifier: Modifier, shape: Shape) =
    Box(modifier.aspectRatio(16f / 9f).background(MaterialTheme.colorScheme.surfaceContainerHighest, shape))

@Composable
private fun lineHeight(style: TextStyle): Dp = with(LocalDensity.current) {
    (if (style.lineHeight.isSpecified) style.lineHeight else style.fontSize * 1.4f).toDp()
}

/** A box of [lines] lines of [style] holding bars of the given width fractions, each a bit shorter than a line. */
@Composable
private fun SkeletonLines(style: TextStyle, modifier: Modifier, vararg widths: Float) {
    val line = lineHeight(style)
    Column(modifier.fillMaxWidth().height(line * widths.size)) {
        widths.forEach { w -> Box(Modifier.fillMaxWidth().height(line), Alignment.CenterStart) { SkeletonBlock(Modifier.fillMaxWidth(w).height(line - 4.dp)) } }
    }
}

/** Measures like [MediaRow]; keep in step when MediaRow changes. */
@Composable
internal fun SkeletonRow(thumbnail: Dp = Sizes.rowThumbnail, large: Boolean = false) {
    val type = MaterialTheme.typography
    Row(
        Modifier.fillMaxWidth().padding(start = if (large) Spacing.sm else Spacing.gutter, end = Spacing.xs, top = Spacing.sm, bottom = Spacing.sm),
        verticalAlignment = if (large) Alignment.Top else Alignment.CenterVertically,
    ) {
        ThumbnailSkeleton(Modifier.width(thumbnail), if (large) MaterialTheme.shapes.large else MaterialTheme.shapes.medium)
        Column(Modifier.weight(1f).padding(start = if (large) Spacing.lg else Spacing.md, end = Spacing.xs, top = if (large) Spacing.xs else 0.dp)) {
            SkeletonLines(if (large) type.titleMedium else type.titleSmall, Modifier, 1f, 0.6f)
            SkeletonLines(if (large) type.bodyMedium else type.bodySmall, Modifier.padding(top = if (large) Spacing.xs else 2.dp), 0.5f)
        }
        Spacer(Modifier.size(48.dp))
    }
}

/** Measures like [MediaCard]; keep in step when MediaCard changes. */
@Composable
internal fun SkeletonCard(large: Boolean = false) {
    val type = MaterialTheme.typography
    Column(Modifier.padding(Spacing.sm)) {
        ThumbnailSkeleton(Modifier.fillMaxWidth(), MaterialTheme.shapes.large)
        SkeletonLines(if (large) type.titleMedium else type.titleSmall, Modifier.padding(top = Spacing.sm), 1f, 0.6f)
        SkeletonLines(if (large) type.bodyMedium else type.bodySmall, Modifier.padding(top = 2.dp), 0.5f)
    }
}

/** Measures like [FilterBar]'s [OverflowChipRow]; keep in step when it changes. */
@Composable
internal fun ChipBarSkeleton(modifier: Modifier = Modifier) = Row(
    modifier.fillMaxWidth().padding(horizontal = Spacing.gutter), Arrangement.spacedBy(Spacing.sm), Alignment.CenterVertically,
) {
    // why: real chips take the 48dp touch height, so the row keeps the same height when they replace the skeletons
    repeat(4) { SkeletonBlock(Modifier.minimumInteractiveComponentSize().size(width = 72.dp, height = 32.dp)) }
}

/** A progress bar laid over the top of what follows, so content does not move when loading starts or ends. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun LoadingBar(visible: Boolean) = Box(
    Modifier.fillMaxWidth().zIndex(1f).layout { m, c ->
        val p = m.measure(c.copy(minHeight = 0, maxHeight = Constraints.Infinity))
        layout(p.width, 0) { p.place(0, 0) }
    },
) { if (visible) LinearWavyProgressIndicator(Modifier.fillMaxWidth()) }

/** Dialog confirm action: a [TextButton] with a leading [icon] before the [label]. */
@Composable
internal fun ConfirmButton(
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
internal fun ConfirmDialog(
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
            ConfirmButton(confirmLabel, icon, { onDismiss(); onConfirm() }, color = if (destructive) MaterialTheme.colorScheme.error else Color.Unspecified)
        },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(Res.string.common_cancel)) } },
    )
}

@Composable
internal fun SectionHeader(text: String, inset: Dp = Spacing.gutter, help: String? = null) {
    val padding = Modifier.fillMaxWidth().padding(start = inset, end = inset, top = Spacing.lg, bottom = Spacing.xs)
    if (help == null) return Text(text, padding.semantics { heading() }, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
    Row(padding, verticalAlignment = Alignment.CenterVertically) {
        Text(text, Modifier.semantics { heading() }, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        HelpButton(text, help, Modifier.padding(start = Spacing.xs))
    }
}

/** The image when there is one that loads, otherwise the name's initial. */
@Composable
internal fun Avatar(name: String, imageUrl: String? = null, size: Dp = Sizes.avatar) {
    Box(
        Modifier.size(size).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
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
        if (imageUrl != null) AsyncImage(imageUrl, null, Modifier.fillMaxSize().mediaCorrection(), contentScale = ContentScale.Crop)
    }
}

/** A scrolling card under the chip it belongs to, for choices too many for one line; call it inside a Box with the chip. */
@Composable
internal fun ChipPopup(onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val gap = with(LocalDensity.current) { Spacing.xs.roundToPx() }
    val below = remember(gap) {
        object : PopupPositionProvider {
            override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize) =
                IntOffset(anchorBounds.left, anchorBounds.bottom + gap)
        }
    }
    Popup(below, onDismiss, properties = PopupProperties(focusable = true, dismissOnClickOutside = true)) {
        val shape = MaterialTheme.shapes.large
        Surface(Modifier.widthIn(max = 520.dp).heightIn(max = 420.dp).shadow(8.dp, shape), shape = shape, color = MaterialTheme.colorScheme.surfaceContainerHighest) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(Spacing.md), verticalArrangement = Arrangement.spacedBy(Spacing.sm), content = content)
        }
    }
}

/** "All" (kept inline) then one chip per group, pick one; collapses after the categories. */
internal fun groupSegment(groups: List<Group>, selected: Long?, title: String, onSelect: (Long?) -> Unit) = ChipSegment(
    listOf(RowChip("all", selected == null, pinned = true) { FilterChip(selected == null, { onSelect(null) }, { Text(stringResource(Res.string.common_all)) }) }) +
        groups.map { g ->
            RowChip("group/${g.id}", selected == g.id) {
                // why: a sparkle tells a group that follows a rule (ADR 0033) from one picked by hand
                FilterChip(
                    selected == g.id, { onSelect(g.id) }, { Text(g.name) },
                    leadingIcon = if (g.rule != null) { { Icon(Icons.Default.AutoAwesome, stringResource(Res.string.groups_has_rule), Modifier.size(16.dp)) } } else null,
                )
            }
        },
    collapseRank = 1, title = title,
)

// why: stacked, so reordering costs a row one icon's width instead of two
@Composable
internal fun ReorderButtons(canUp: Boolean, canDown: Boolean, onUp: () -> Unit, onDown: () -> Unit) {
    val size = Modifier.requiredSize(width = 40.dp, height = 32.dp)
    Column {
        IconAction(Icons.Default.KeyboardArrowUp, stringResource(Res.string.common_move_up), onUp, size, enabled = canUp)
        IconAction(Icons.Default.KeyboardArrowDown, stringResource(Res.string.common_move_down), onDown, size, enabled = canDown)
    }
}

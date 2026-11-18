package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.foundation.background
import androidx.compose.ui.zIndex
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.layout.layout
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Settings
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
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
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
import coil3.compose.AsyncImage
import io.gitlab.marcosfariasdev.tyba.core.library.Group
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** The app's one snackbar: [show] returns at once and outlives the screen that called it. */
internal class Notices(val host: SnackbarHostState, private val scope: CoroutineScope) {
    fun show(message: String) { scope.launch { host.showSnackbar(message) } }
}

internal val LocalNotices = staticCompositionLocalOf<Notices> { error("Notices not provided") }

/** True when the app runs with a mouse and keyboard (the desktop build). */
internal val LocalDesktop = staticCompositionLocalOf { false }

internal class Shell(
    val rail: Boolean,
    val wide: Boolean,
    val openSettings: (SettingsCategory?) -> Unit,
    val openChannel: (ChannelRoute) -> Unit,
    val reselectedRoutes: SharedFlow<String>,
    val topNav: Boolean = false,
) {
    var pendingSearch by mutableStateOf<String?>(null)
}

internal val LocalShell = staticCompositionLocalOf<Shell> { error("Shell not provided") }

@Composable
internal fun ScrollToTopOnReselect(route: String, state: LazyGridState) {
    val reselected = LocalShell.current.reselectedRoutes
    LaunchedEffect(reselected, state) { reselected.collect { if (it == route) state.animateScrollToItem(0) } }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AppBar(title: String, onBack: (() -> Unit)? = null, actions: @Composable RowScope.() -> Unit = {}) {
    val shell = LocalShell.current
    // why: under the desktop header the selected tab already names a top-level screen, so only its actions stay
    if (shell.topNav && onBack == null) {
        Row(Modifier.fillMaxWidth().padding(horizontal = Spacing.gutter, vertical = Spacing.sm), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically, content = actions)
        return
    }
    // why: under the desktop header a sub-screen's title sits on the content surface, or two chrome bands stack
    val chrome = if (shell.topNav) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.surfaceContainer
    TopAppBar(
        title = { Text(title, style = if (shell.topNav) MaterialTheme.typography.headlineSmall else LocalTextStyle.current) },
        navigationIcon = { if (onBack != null) IconAction(Icons.AutoMirrored.Filled.ArrowBack, stringResource(Res.string.nav_back), onBack) },
        actions = {
            actions()
            // why: a top-level screen on a phone has no rail to hold Settings
            if (onBack == null && !shell.rail) IconAction(Icons.Default.Settings, stringResource(Res.string.nav_settings), { shell.openSettings(null) })
        },
        colors = TopAppBarDefaults.topAppBarColors(containerColor = chrome, scrolledContainerColor = chrome),
    )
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
            Modifier.padding(top = Spacing.xl).widthIn(max = Sizes.textMax),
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
internal fun SkeletonRow() {
    val type = MaterialTheme.typography
    Row(Modifier.fillMaxWidth().padding(start = Spacing.gutter, end = Spacing.xs, top = Spacing.sm, bottom = Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
        ThumbnailSkeleton(Modifier.width(Sizes.rowThumbnail), MaterialTheme.shapes.medium)
        Column(Modifier.weight(1f).padding(start = Spacing.md, end = Spacing.xs)) {
            SkeletonLines(type.titleSmall, Modifier, 1f, 0.6f)
            SkeletonLines(type.bodySmall, Modifier.padding(top = 2.dp), 0.5f)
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

/** Measures like [FilterBar]'s [ChipRow]; keep in step when it changes. */
@Composable
internal fun ChipBarSkeleton(modifier: Modifier = Modifier) = ChipRow(modifier) {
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

@Composable
internal fun ConfirmDialog(
    title: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    text: String? = null,
    destructive: Boolean = false,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = text?.let { { Text(it) } },
        confirmButton = {
            TextButton({ onDismiss(); onConfirm() }) {
                Text(confirmLabel, color = if (destructive) MaterialTheme.colorScheme.error else Color.Unspecified)
            }
        },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(Res.string.common_cancel)) } },
    )
}

@Composable
internal fun SectionHeader(text: String, inset: Dp = Spacing.gutter) {
    Text(
        text,
        Modifier.fillMaxWidth().padding(start = inset, end = inset, top = Spacing.lg, bottom = Spacing.xs),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
    )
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
            style = when {
                size < Sizes.avatar -> MaterialTheme.typography.labelMedium
                size > Sizes.avatar -> MaterialTheme.typography.headlineSmall
                else -> MaterialTheme.typography.titleMedium
            },
            color = MaterialTheme.colorScheme.onPrimaryContainer,
        )
        if (imageUrl != null) AsyncImage(imageUrl, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    }
}

@Composable
internal fun ChipRow(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) = Row(
    modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = Spacing.gutter),
    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
    verticalAlignment = Alignment.CenterVertically,
    content = content,
)

@Composable
internal fun GroupChips(groups: List<Group>, selected: Long?, onSelect: (Long?) -> Unit) {
    FilterChip(selected == null, { onSelect(null) }, { Text(stringResource(Res.string.common_all)) })
    groups.forEach { g -> FilterChip(selected == g.id, { onSelect(g.id) }, { Text(g.name) }) }
}

// why: stacked, so reordering costs a row one icon's width instead of two
@Composable
internal fun ReorderButtons(canUp: Boolean, canDown: Boolean, onUp: () -> Unit, onDown: () -> Unit) {
    val size = Modifier.requiredSize(width = 40.dp, height = 32.dp)
    Column {
        IconAction(Icons.Default.KeyboardArrowUp, stringResource(Res.string.common_move_up), onUp, size, enabled = canUp)
        IconAction(Icons.Default.KeyboardArrowDown, stringResource(Res.string.common_move_down), onDown, size, enabled = canDown)
    }
}

package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.foundation.background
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
    // why: under the desktop header the screen title sits on the content surface, or two chrome bands stack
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
private fun SkeletonBlock(modifier: Modifier) =
    Box(modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.shapes.small))

/** Stand-in for a [MediaRow] while its list loads, so the first frame is never the empty state. */
@Composable
internal fun SkeletonRow() {
    Row(Modifier.fillMaxWidth().padding(horizontal = Spacing.gutter, vertical = Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
        SkeletonBlock(Modifier.width(Sizes.rowThumbnail).aspectRatio(16f / 9f))
        Column(Modifier.padding(start = Spacing.md), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            SkeletonBlock(Modifier.fillMaxWidth(0.7f).height(14.dp))
            SkeletonBlock(Modifier.fillMaxWidth(0.4f).height(12.dp))
        }
    }
}

/** Stand-in for a [MediaCard]. */
@Composable
internal fun SkeletonCard() {
    Column(Modifier.padding(Spacing.sm), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        SkeletonBlock(Modifier.fillMaxWidth().aspectRatio(16f / 9f))
        SkeletonBlock(Modifier.fillMaxWidth(0.8f).height(14.dp))
        SkeletonBlock(Modifier.fillMaxWidth(0.5f).height(12.dp))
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

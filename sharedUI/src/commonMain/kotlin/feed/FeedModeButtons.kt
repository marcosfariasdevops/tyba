package io.gitlab.marcosfariasdev.tyba.sharedui.feed

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Badge
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Tip
import io.gitlab.marcosfariasdev.tyba.sharedui.core.badgeText
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_inbox_pending
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_mode_inbox
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_mode_recent
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_mode_upcoming
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** Whether the Feed's buttons have the keyboard focus, for the ones that take their place when the part that shows changes. */
@Stable
internal class ModeFocus {
    var held = false
}

private val FeedMode.label: StringResource
    get() = when (this) {
        FeedMode.RECENT -> Res.string.feed_mode_recent
        FeedMode.INBOX -> Res.string.feed_mode_inbox
        FeedMode.UPCOMING -> Res.string.feed_mode_upcoming
    }

private val FeedMode.icon: ImageVector
    get() = when (this) {
        FeedMode.RECENT -> Icons.Outlined.Schedule
        FeedMode.INBOX -> Icons.Outlined.Inbox
        FeedMode.UPCOMING -> Icons.Outlined.CalendarMonth
    }

/** The room a button's name has on each side, tried from the widest; a bar too narrow for the last one shows the names it has no room for as icons. */
private val NamePaddings = listOf(Spacing.lg, Spacing.md, Spacing.sm)
private val IconSize = 24.dp

/**
 * The Feed's primary navigation (docs/ui.md), first in its bar: Recent, Inbox and Upcoming as a Material 3 connected button group. The Inbox button carries a badge with the
 * number of pending groups ([pending]) and says so to a screen reader; at zero it has none. Where the bar has no room for the three names, the one picked keeps its own and the
 * others are icons that say theirs.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun FeedModeButtons(mode: FeedMode, pending: Int, onPick: (FeedMode) -> Unit, focus: ModeFocus, modifier: Modifier = Modifier) = BoxWithConstraints(modifier) {
    val requester = remember { FocusRequester() }
    SideEffect(Unit) { if (focus.held) requester.requestFocus() }
    val padding = namePadding(maxWidth, pending)
    Row(Modifier.selectableGroup().onFocusChanged { focus.held = it.hasFocus }, Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween), Alignment.CenterVertically) {
        FeedMode.entries.forEach { m ->
            val on = m == mode
            val label = stringResource(m.label)
            val badge = if (m == FeedMode.INBOX) pending else 0
            val described = if (badge > 0) pluralStringResource(Res.plurals.feed_inbox_pending, badge, badge) else label
            val named = padding != null || on
            Tip(label, show = !named) {
                ToggleButton(
                    checked = on,
                    onCheckedChange = { onPick(m) },
                    modifier = Modifier.then(if (on) Modifier.focusRequester(requester) else Modifier).widthIn(min = 48.dp).testTag("feed-mode-${m.name.lowercase()}").semantics {
                        role = Role.RadioButton
                        if (badge > 0 || !named) contentDescription = described
                    },
                    shapes = when (m) {
                        FeedMode.entries.first() -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                        FeedMode.entries.last() -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                        else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                    },
                    colors = ToggleButtonDefaults.toggleButtonColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh, contentColor = MaterialTheme.colorScheme.onSurfaceVariant),
                    contentPadding = PaddingValues(horizontal = padding ?: Spacing.sm),
                ) {
                    if (named) Text(label, Modifier.weight(1f, fill = false), maxLines = 1, overflow = TextOverflow.Ellipsis) else Icon(m.icon, null, Modifier.size(IconSize))
                    if (badge > 0) Badge(Modifier.padding(start = if (named) Spacing.sm else Spacing.xs)) { Text(badgeText(badge)) }
                }
            }
        }
    }
}

/** The widest padding with which the three names, and the badge of [pending] groups, fit in [room]; null when none does. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun namePadding(room: Dp, pending: Int): Dp? {
    val measurer = rememberTextMeasurer()
    val names = FeedMode.entries.map { stringResource(it.label) }
    val type = MaterialTheme.typography
    val density = LocalDensity.current
    return remember(room, pending, names, type, density) {
        with(density) {
            fun width(text: String, style: TextStyle) = measurer.measure(text, style, maxLines = 1).size.width.toDp() + 1.dp
            val badge = if (pending > 0) maxOf(width(badgeText(pending), type.labelSmall) + BadgeInset * 2, BadgeMin) + Spacing.sm else 0.dp
            val held = names.map { width(it, type.labelLarge) }
            val gaps = ButtonGroupDefaults.ConnectedSpaceBetween * (names.size - 1)
            NamePaddings.firstOrNull { pad -> held.mapIndexed { i, name -> maxOf(name + pad * 2 + if (i == FeedMode.INBOX.ordinal) badge else 0.dp, ButtonDefaults.MinWidth) }.fold(gaps) { sum, one -> sum + one } <= room }
        }
    }
}

private val BadgeInset = 4.dp
private val BadgeMin = 16.dp

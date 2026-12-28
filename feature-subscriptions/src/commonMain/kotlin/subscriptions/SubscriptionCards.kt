package io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DownloadForOffline
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.SubscriptionsRes
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.subs_always_archive
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.subs_always_archive_on
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.subs_bell
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.subs_bell_default_off
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.subs_bell_off
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.subs_bell_settings
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.subs_failed_badge
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.subs_groups_menu
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.subs_more
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.subs_source_missing
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.subs_upload_gap
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.key
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.WatchTier
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.failed
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.MediaLinkView
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.SubscriptionRow
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.NotifyFor
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.NotifyMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.notifies
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Avatar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ContextMenuBox
import io.gitlab.marcosfariasdev.tyba.sharedui.core.IconAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.InboxMenuItem
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalShell
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MediaLinkRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MemberIcons
import io.gitlab.marcosfariasdev.tyba.sharedui.core.NotifyMenuItems
import io.gitlab.marcosfariasdev.tyba.sharedui.core.OverflowItem
import io.gitlab.marcosfariasdev.tyba.sharedui.core.RoundAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Sizes
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SkeletonBlock
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SkeletonLines
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.categoryLabelOrSourceName
import io.gitlab.marcosfariasdev.tyba.sharedui.core.contrastOutline
import io.gitlab.marcosfariasdev.tyba.sharedui.core.drawn
import io.gitlab.marcosfariasdev.tyba.sharedui.core.label
import io.gitlab.marcosfariasdev.tyba.sharedui.core.onSecondaryClick
import io.gitlab.marcosfariasdev.tyba.sharedui.core.pageActionColors
import io.gitlab.marcosfariasdev.tyba.sharedui.core.sourceLabel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.span
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.channel_open
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_more
import io.gitlab.marcosfariasdev.tyba.uicore.resources.failed_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.media_link_menu
import io.gitlab.marcosfariasdev.tyba.uicore.resources.media_link_open
import io.gitlab.marcosfariasdev.tyba.uicore.resources.notify_channel
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_badge
import io.gitlab.marcosfariasdev.tyba.uicore.resources.subs_unsubscribe
import org.jetbrains.compose.resources.stringResource

private val CARD_HEIGHT = 72.dp
private val ROW_HEIGHT = 56.dp
private val AVATAR = 48.dp

/** What a card leaves between its edge and its avatar; the page takes it off its margin for the rows, which have no container to stand on it. */
internal val CARD_INSET = Spacing.md

// why: from here two lines are more use than a name cut after a word or two; the cards are wider then too
private const val LARGE_TEXT = 1.3f

/** One entry of Subscriptions: a card with the avatar, name, what is new, the bell and the menu of a channel or series, or of a media link; [SubscriptionsUiState.density] says if it is a row. */
@Composable
internal fun SubscriptionEntry(row: SubscriptionRow, state: SubscriptionsUiState, events: SubscriptionsEvents, modifier: Modifier = Modifier) {
    val status = followStatus(row, state.news, state.sources.installed)
    when (row) {
        is SubscriptionRow.Single -> ChannelEntry(row, status, state, events, modifier)
        is SubscriptionRow.Linked -> MediaLinkEntry(row.link, status, state, events, modifier)
    }
}

@Composable
private fun ChannelEntry(row: SubscriptionRow.Single, status: FollowStatus?, state: SubscriptionsUiState, events: SubscriptionsEvents, modifier: Modifier) {
    val sub = row.subscription
    // why: a card and what it opens say the name the gate leaves; its actions take the follow itself
    val shown = LocalContentGate.current.drawn(sub)
    val list = state.density.list
    val nav = LocalShell.current.nav
    val extensions = state.sources.installed.orEmpty()
    FollowCard(
        name = shown.name,
        list = list,
        tag = if (list) "channel-row" else "channel-cell",
        onOpen = { nav.openSubscription(sub) },
        avatar = { ChannelAvatar(shown, if (list) Sizes.avatar else AVATAR) },
        // why: the source tells apart the same channel followed on two of them; anywhere else it is in the menu
        line = { FollowStatusText(status, sourceLabel(sub.source, extensions).takeIf { sub.name.lowercase() in state.twins }) },
        bell = { ChannelBell(shown, state.newUploads, state.notifyFor, { events.onNotify(sub, it) }, { events.onShowInInbox(sub, it) }) },
        menu = { close -> ChannelMenu(sub, shown.name, state.categoriesOf[sub.key].orEmpty(), extensions, events, close) },
        modifier = modifier,
    )
}

/** A media link among the follows: what is new in all its channels, and each member's source and type icons, which tell it from a channel. */
@Composable
private fun MediaLinkEntry(link: MediaLinkView, status: FollowStatus?, state: SubscriptionsUiState, events: SubscriptionsEvents, modifier: Modifier) {
    val shown = LocalContentGate.current.drawn(link)
    val list = state.density.list
    val nav = LocalShell.current.nav
    val open = { nav.openMediaLink(MediaLinkRoute(link.id, link.name)) }
    FollowCard(
        name = shown.name,
        list = list,
        tag = if (list) "link-row" else "link-cell",
        onOpen = open,
        avatar = { Box(Modifier.clearAndSetSemantics {}) { Avatar(shown.name, shown.avatar, if (list) Sizes.avatar else AVATAR, source = shown.avatarMember?.source) } },
        line = {
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
                if (status != null) FollowStatusText(status, null, Modifier.weight(1f, fill = false))
                Box(Modifier.testTag("link-member-icons")) { MemberIcons(shown.members.map { it.key to it.member.type }, state.sources) }
            }
        },
        bell = null,
        menu = { close ->
            MenuHeader(shown.name)
            OverflowItem(stringResource(CoreRes.string.media_link_open), Icons.Default.Person) {
                close()
                open()
            }
            OverflowItem(stringResource(SubscriptionsRes.string.subs_groups_menu), Icons.AutoMirrored.Outlined.Label) {
                close()
                events.onGroups(emptyList(), link.id)
            }
        },
        modifier = modifier,
    )
}

/**
 * The shape every entry shares: [avatar], [name] over [line], the [bell] when the entry has one, and the button of its [menu]. A click opens the page of the
 * entry with [onOpen]; a right click opens [menu] at the pointer and a long press at its button. A [list] row is lower and has no container.
 */
@Composable
private fun FollowCard(
    name: String,
    list: Boolean,
    tag: String,
    onOpen: () -> Unit,
    avatar: @Composable () -> Unit,
    line: @Composable () -> Unit,
    bell: (@Composable () -> Unit)?,
    menu: @Composable ColumnScope.(close: () -> Unit) -> Unit,
    modifier: Modifier,
) {
    var open by remember { mutableStateOf(false) }
    ContextMenuBox(menu, modifier) { contextMenu ->
        FollowFrame(
            list,
            // why: the ripple follows the rounded shape, so the frame clips before the click
            contextMenu.openOrHold({ open = true }, onOpen).testTag(tag),
        ) {
            avatar()
            Column(Modifier.weight(1f).padding(start = Spacing.md, end = Spacing.xs), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(name, style = MaterialTheme.typography.titleSmall, maxLines = if (LocalDensity.current.fontScale > LARGE_TEXT) 2 else 1, overflow = TextOverflow.Ellipsis)
                line()
            }
            bell?.invoke()
            Box {
                IconAction(Icons.Default.MoreVert, stringResource(SubscriptionsRes.string.subs_more, name), { open = true }, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                DropdownMenu(open, { open = false }) { menu { open = false } }
            }
        }
    }
}

/** The container of an entry, a card or, in a [list], a plain row; [modifier] goes inside its clip, for its click. */
@Composable
private fun FollowFrame(list: Boolean, modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    val shape = MaterialTheme.shapes.large
    Row(
        Modifier.fillMaxWidth()
            .then(if (list) Modifier else Modifier.contrastOutline(shape))
            .clip(shape)
            .background(if (list) Color.Transparent else MaterialTheme.colorScheme.surfaceContainer)
            .then(modifier)
            .heightIn(min = if (list) ROW_HEIGHT else CARD_HEIGHT)
            .padding(start = CARD_INSET, end = Spacing.xs, top = Spacing.xs, bottom = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

/** Holds the place of an entry while the follows load. */
@Composable
internal fun FollowSkeleton(list: Boolean, modifier: Modifier = Modifier) = Box(modifier.testTag("subs-skeleton")) {
    FollowFrame(list) {
        SkeletonBlock(Modifier.size(if (list) Sizes.avatar else AVATAR), CircleShape)
        Column(Modifier.weight(1f).padding(start = Spacing.md, end = Spacing.xxl)) {
            SkeletonLines(MaterialTheme.typography.titleSmall, Modifier, 0.7f)
            SkeletonLines(MaterialTheme.typography.labelMedium, Modifier, 0.4f)
        }
    }
}

@Composable
private fun ChannelAvatar(sub: Subscription, size: Dp) = Box {
    // why: the initial is a picture of the name the card already reads
    Box(Modifier.clearAndSetSemantics {}) { Avatar(sub.name, sub.avatar, size, source = sub.source) }
    if (sub.alwaysArchiveSinceMillis != null) {
        Icon(
            Icons.Default.DownloadForOffline,
            stringResource(SubscriptionsRes.string.subs_always_archive_on),
            Modifier.align(Alignment.BottomEnd).background(MaterialTheme.colorScheme.primary, CircleShape).padding(2.dp).size(BADGE),
            tint = MaterialTheme.colorScheme.onPrimary,
        )
    }
    if (sub.failed) {
        Icon(
            Icons.Default.Warning,
            stringResource(SubscriptionsRes.string.subs_failed_badge),
            Modifier.testTag("failed-badge").align(Alignment.TopEnd).background(MaterialTheme.colorScheme.errorContainer, CircleShape).padding(2.dp).size(BADGE),
            tint = MaterialTheme.colorScheme.onErrorContainer,
        )
    }
}

private val BADGE = 14.dp

private val NotifyMode.outlined: ImageVector
    get() = when (this) {
        NotifyMode.DEFAULT -> Icons.Outlined.Notifications
        NotifyMode.ALWAYS -> Icons.Outlined.NotificationsActive
        NotifyMode.NEVER -> Icons.Outlined.NotificationsOff
    }

/**
 * The bell of [sub]: when its uploads notify, and whether the Inbox lists it. It is dim while nothing of the channel can notify, and its name says why.
 * With [newUploads] off no mode does anything, so its menu leads to that switch instead. The [round] one is the button of the channel's own page, which
 * says what it does and not whose it is.
 */
@Composable
internal fun ChannelBell(sub: Subscription, newUploads: Boolean, notifyFor: NotifyFor, onNotify: (NotifyMode) -> Unit, onShowInInbox: (Boolean) -> Unit, round: Boolean = false) {
    var open by remember { mutableStateOf(false) }
    val nav = LocalShell.current.nav
    // why: how often a channel is watched is not read here, and one watched often enough is what the choice is about
    val notifies = newUploads && notifies(notifyFor, sub.notify, WatchTier.FREQUENT)
    val mode = when {
        !newUploads -> stringResource(SubscriptionsRes.string.subs_bell_off)
        sub.notify == NotifyMode.DEFAULT && !notifies -> stringResource(SubscriptionsRes.string.subs_bell_default_off)
        else -> sub.notify.label()
    }
    Box {
        val tint = if (notifies) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline
        if (round) {
            RoundAction(
                sub.notify.outlined,
                stringResource(CoreRes.string.notify_channel),
                { open = true },
                Modifier.testTag("channel-bell").semantics { stateDescription = mode },
                colors = pageActionColors().copy(contentColor = tint),
            )
        } else {
            IconAction(sub.notify.outlined, stringResource(SubscriptionsRes.string.subs_bell, sub.name, mode), { open = true }, Modifier.testTag("channel-bell"), tint = tint)
        }
        DropdownMenu(open, { open = false }) {
            if (newUploads) {
                NotifyMenuItems(sub.notify, onNotify) { open = false }
            } else {
                OverflowItem(stringResource(SubscriptionsRes.string.subs_bell_settings), Icons.Outlined.Settings) {
                    open = false
                    nav.openSettings(SettingsSection.NOTIFICATIONS)
                }
            }
            HorizontalDivider()
            // why: the Inbox does not depend on notifications (docs/library.md), so its checkbox shows while New uploads is off too
            InboxMenuItem(sub.showInInbox, onShowInInbox)
        }
    }
}

@Composable
private fun ChannelMenu(sub: Subscription, name: String, categories: Set<String>, extensions: List<InstalledExtension>, events: SubscriptionsEvents, close: () -> Unit) {
    val nav = LocalShell.current.nav
    val archives = sub.alwaysArchiveSinceMillis != null
    val source = sourceLabel(sub.source, extensions, stringResource(SubscriptionsRes.string.subs_source_missing, sub.source))
    val series = if (sub.kind == SubscriptionKind.SERIES) stringResource(CoreRes.string.series_badge) else null
    val gap = sub.uploadGapMillis?.let { stringResource(SubscriptionsRes.string.subs_upload_gap, span(it)) }
    MenuHeader(name, listOfNotNull(series, source, gap).joinToString(" · "), categories.map { categoryLabelOrSourceName(it) }.joinToString(" · "))
    OverflowItem(stringResource(SubscriptionsRes.string.subs_groups_menu), Icons.AutoMirrored.Outlined.Label) {
        close()
        events.onGroups(listOf(sub.key), null)
    }
    OverflowItem(stringResource(CoreRes.string.media_link_menu), Icons.Default.Link) {
        close()
        events.onPickLink(sub.key)
    }
    DropdownMenuItem(
        { Text(stringResource(SubscriptionsRes.string.subs_always_archive)) },
        { events.onAlwaysArchive(sub) },
        // why: a checkbox row like the bell's Inbox one: it says its state and leaves the menu open, so the change is seen
        Modifier.semantics {
            role = Role.Checkbox
            toggleableState = ToggleableState(archives)
        },
        leadingIcon = { Icon(Icons.Default.DownloadForOffline, null) },
        trailingIcon = { Checkbox(archives, null) },
    )
    if (sub.failed) {
        OverflowItem(stringResource(CoreRes.string.failed_title), Icons.Default.Warning) {
            close()
            nav.openFailedSubscriptions()
        }
    }
    OverflowItem(stringResource(CoreRes.string.subs_unsubscribe), Icons.Default.Delete) {
        close()
        events.onAskUnsubscribe(sub)
    }
}

/** What the menu of an entry opens with: its whole [name], which its card may cut, over the [facts] that are not on the card; an empty one is left out. */
@Composable
private fun MenuHeader(name: String, vararg facts: String) {
    Column(Modifier.widthIn(max = 280.dp).padding(horizontal = Spacing.lg, vertical = Spacing.sm).testTag("subs-menu-header")) {
        Text(name, style = MaterialTheme.typography.titleSmall)
        facts.filter { it.isNotEmpty() }.forEach { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
    HorizontalDivider()
}

/** Opens a menu with [onMenu] on a right click or a long press, and the channel with [onOpen] on a plain click. */
@Composable
fun Modifier.menuGestures(onMenu: () -> Unit, onOpen: () -> Unit): Modifier = onSecondaryClick { onMenu() }.openOrHold(onMenu, onOpen)

@Composable
private fun Modifier.openOrHold(onMenu: () -> Unit, onOpen: () -> Unit): Modifier = combinedClickable(onClickLabel = stringResource(CoreRes.string.channel_open), role = Role.Button, onLongClickLabel = stringResource(CoreRes.string.common_more), onLongClick = onMenu, onClick = onOpen)

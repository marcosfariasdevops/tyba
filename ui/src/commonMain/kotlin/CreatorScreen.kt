package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.material.icons.filled.Check
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.core.extension.errorText
import io.gitlab.marcosfariasdev.tyba.core.library.MediaLinkView
import io.gitlab.marcosfariasdev.tyba.core.library.MemberView
import io.gitlab.marcosfariasdev.tyba.core.library.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.core.library.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.refreshSubscription
import io.gitlab.marcosfariasdev.tyba.core.library.Subscription
import io.gitlab.marcosfariasdev.tyba.core.library.addToMediaLink
import io.gitlab.marcosfariasdev.tyba.core.library.asMember
import io.gitlab.marcosfariasdev.tyba.core.library.mediaLink
import io.gitlab.marcosfariasdev.tyba.core.library.mediaLinkUploads
import io.gitlab.marcosfariasdev.tyba.core.library.mediaLinks
import io.gitlab.marcosfariasdev.tyba.core.library.memberKey
import io.gitlab.marcosfariasdev.tyba.core.library.newMediaLink
import io.gitlab.marcosfariasdev.tyba.core.library.density
import io.gitlab.marcosfariasdev.tyba.core.library.installedExtensions
import io.gitlab.marcosfariasdev.tyba.core.library.oneCopyEach
import io.gitlab.marcosfariasdev.tyba.core.library.setPreferredSource
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.ui.platform.testTag
import io.gitlab.marcosfariasdev.tyba.core.library.removeFromMediaLink
import io.gitlab.marcosfariasdev.tyba.core.library.renameMediaLink
import io.gitlab.marcosfariasdev.tyba.core.library.setMediaLinkAvatar
import io.gitlab.marcosfariasdev.tyba.core.library.toPlayItem
import io.gitlab.marcosfariasdev.tyba.ui.player.LocalPlayerUi
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import org.jetbrains.compose.resources.stringResource

/** A media link's page (ADR 0071). */
@Serializable
internal data class CreatorRoute(val id: Long, val name: String? = null) : PushedRoute

/** The members' source icons side by side, each labelled with its source's name. */
@Composable
internal fun SourceIcons(library: Library, sources: List<String>, size: Dp = 16.dp) {
    val icons = rememberExtensionIcons(library)
    val extensions by remember { library.installedExtensions() }.collectAsState(emptyList())
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs), verticalAlignment = Alignment.CenterVertically) {
        sources.distinct().forEach { s -> ExtensionIcon(sourceLabel(s, extensions), icons[s], size, label = true) }
    }
}

/** Picks a subscription to link [sub] with: added to [sub]'s media link, else to the picked one's, else a new one. */
@Composable
internal fun LinkCreatorDialog(library: Library, sub: Subscription, onDismiss: () -> Unit) {
    val subs by remember { library.subscriptions.all() }.collectAsState(null)
    val links by remember { library.mediaLinks() }.collectAsState(null)
    val extensions by remember { library.installedExtensions() }.collectAsState(emptyList())
    val scope = rememberCoroutineScope()
    var error by remember { mutableStateOf<String?>(null) }
    val all = subs
    val l = links
    val mine = l?.of(sub.memberKey)?.firstOrNull()
    val candidates = if (all == null || l == null) null
    else all.filter { it.memberKey != sub.memberKey && mine?.keys?.contains(it.memberKey) != true }.sortedBy { it.name.lowercase() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.media_link_title, sub.name), Modifier.semantics { heading() }) },
        text = {
            Column {
                Text(stringResource(Res.string.media_link_body), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                error?.let { Text(stringResource(Res.string.media_link_failed, it), Modifier.padding(top = Spacing.sm), color = MaterialTheme.colorScheme.error) }
                when {
                    candidates == null -> {}
                    candidates.isEmpty() -> Text(stringResource(Res.string.media_link_none), Modifier.padding(top = Spacing.md))
                    else -> LazyColumn(Modifier.padding(top = Spacing.sm).heightIn(max = 360.dp)) {
                        items(candidates, key = { it.source + "\u0000" + it.creatorId }) { c ->
                            val partOf = l?.of(c.memberKey)?.firstOrNull()
                            Row(
                                Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).clickable(role = Role.Button) {
                                    scope.launch {
                                        try {
                                            when {
                                                mine != null -> library.addToMediaLink(mine.id, c.asMember())
                                                partOf != null -> library.addToMediaLink(partOf.id, sub.asMember())
                                                else -> library.newMediaLink(sub.asMember(), c.asMember())
                                            }
                                            onDismiss()
                                        } catch (e: IllegalArgumentException) {
                                            error = e.errorText()
                                        }
                                    }
                                }.padding(vertical = Spacing.sm, horizontal = Spacing.xs),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(Modifier.clearAndSetSemantics {}) { Avatar(c.name, c.avatar) }
                                Column(Modifier.weight(1f).padding(start = Spacing.md)) {
                                    Text(c.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    val line = sourceLabel(c.source, extensions) + partOf?.let { " · " + stringResource(Res.string.media_link_part_of, it.name) }.orEmpty()
                                    Text(line, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onDismiss) { Text(stringResource(Res.string.common_cancel)) } },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CreatorScreen(library: Library, route: CreatorRoute, onBack: () -> Unit) {
    val loaded by remember(route.id) { library.mediaLink(route.id) }.collectAsState(Unit)
    val creator = loaded as? MediaLinkView
    val uploads by remember(route.id) { library.mediaLinkUploads(route.id) }.collectAsState(null)
    val density by remember { library.density(LayoutScreen.CHANNEL) }.collectAsState(null)
    val extensions by remember { library.installedExtensions() }.collectAsState(emptyList())
    val index = rememberMatchIndex(library)
    val icons = rememberExtensionIcons(library)
    val player = LocalPlayerUi.current
    val shell = LocalShell.current
    var preferring by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    var picked by rememberSaveable(route.id) { mutableStateOf(listOf<String>()) }
    var renaming by remember { mutableStateOf(false) }
    var unlinkFor by remember { mutableStateOf<MemberView?>(null) }
    val title = creator?.name ?: route.name.orEmpty()
    var refreshing by remember(route.id) { mutableStateOf(false) }
    val refresh: () -> Unit = {
        val members = creator?.followed.orEmpty()
        if (!refreshing && members.isNotEmpty()) scope.launch {
            refreshing = true
            try { members.forEach { library.refreshSubscription(it.source, it.creatorId) } } finally { refreshing = false }
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val width = maxWidth
        val scroll = rememberBarScroll(BarKind.Medium)
        Column(Modifier.fillMaxSize().barScroll(scroll)) {
            AppBar(title, onBack = onBack, scroll = scroll, flexible = true) {
                if (creator != null) BarAction(Icons.Default.Edit, stringResource(Res.string.media_link_rename), { renaming = true })
                ViewAction(library, LayoutScreen.CHANNEL, density, width)
            }
            if (loaded == null) {
                EmptyState(Icons.Default.LinkOff, stringResource(Res.string.media_link_gone))
                return@Column
            }
            val c = creator ?: return@Column
            val d = density ?: return@Column
            val sources = c.sources
            val shown = uploads?.let { list -> oneCopyEach(if (picked.isEmpty()) list else list.filter { it.source in picked }, index, picked.toSet()) }
            val header: @Composable (Dp) -> Unit = { inset ->
                        Column(Modifier.padding(horizontal = inset, vertical = Spacing.sm)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.clearAndSetSemantics {}) { Avatar(c.name, c.avatar, Sizes.avatarLarge) }
                                Column(Modifier.weight(1f).padding(horizontal = Spacing.md)) {
                                    Text(c.name, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                                        SourceIcons(library, sources)
                                        Text(stringResource(Res.string.media_link_sources, sources.size), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Box {
                                        TextButton({ preferring = true }, Modifier.testTag("creator-preference")) {
                                            Text(preferenceLabel(c.link.preferredSource, extensions), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Icon(Icons.Default.ArrowDropDown, null)
                                        }
                                        DropdownMenu(preferring, { preferring = false }) {
                                            PreferenceChoices(sources, c.link.preferredSource, extensions) { s -> preferring = false; scope.launch { library.setPreferredSource(c.id, s) } }
                                        }
                                    }
                                }
                            }
                            SectionHeader(stringResource(Res.string.media_link_channels), inset = 0.dp)
                            c.members.forEach { m ->
                                MemberRow(library, m, sourceLabel(m.key.source, extensions), m.key == c.avatarMember,
                                    onOpen = {
                                        val k = m.key
                                        if (k.kind == SubscriptionKind.SERIES) shell.nav.openSeries(SeriesRoute(k.source, k.refId, m.name, m.avatar))
                                        else shell.nav.openChannel(ChannelRoute(k.source, k.refId, m.name, m.avatar))
                                    },
                                    onAvatar = { scope.launch { library.setMediaLinkAvatar(c.id, m.key) } },
                                    onUnlink = { unlinkFor = m },
                                )
                            }
                            SectionHeader(stringResource(Res.string.media_link_all_uploads), inset = 0.dp)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                                sources.forEach { s ->
                                    val label = sourceLabel(s, extensions)
                                    FilterChip(s in picked, { picked = if (s in picked) picked - s else picked + s }, { Text(label) })
                                }
                            }
                        }
            }
            HeaderBeside(width, "creator", { inset, _ -> header(inset) }) { mainWidth, beside ->
            val layout = gridLayout(d, mainWidth)
            RefreshBox(refreshing, refresh) {
                MediaGrid(layout) {
                    if (!beside) item(key = "header", span = { GridItemSpan(maxLineSpan) }, contentType = "header") { header(layout.inset) }
                    val list = shown
                    when {
                        list == null -> loadingSkeletons(layout)
                        list.isEmpty() -> item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
                            EmptyState(Icons.Outlined.VideoLibrary, stringResource(Res.string.media_link_empty), Modifier.heightIn(max = 320.dp))
                        }
                        else -> items(list, key = { it.source + "\u0000" + it.itemId }, contentType = { "item" }) { item ->
                            val play = item.toPlayItem()
                            val meta = listOfNotNull(sourceLabel(item.source, extensions), item.publishedAtMillis?.let { relativeTime(it) }).joinToString(" · ")
                            val extras = copyExtras(item, index, extensions, icons)
                            MediaEntry(play, { player.open(play) }, layout, meta = meta, actions = extras.actions, creatorLink = false, source = extras.source)
                        }
                    }
                }
            }
            }
        }
    }

    val c = creator
    if (renaming && c != null) {
        var name by remember { mutableStateOf(c.name) }
        AlertDialog(
            onDismissRequest = { renaming = false },
            title = { Text(stringResource(Res.string.media_link_rename)) },
            text = { OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(Res.string.media_link_name)) }, singleLine = true) },
            confirmButton = {
                ConfirmButton(stringResource(Res.string.common_save), Icons.Default.Check, { scope.launch { library.renameMediaLink(c.id, name) }; renaming = false }, enabled = name.isNotBlank())
            },
            dismissButton = { TextButton({ renaming = false }) { Text(stringResource(Res.string.common_cancel)) } },
        )
    }
    unlinkFor?.let { m ->
        ConfirmDialog(
            title = stringResource(Res.string.media_link_unlink_title, m.name),
            text = stringResource(Res.string.media_link_unlink_body),
            confirmLabel = stringResource(Res.string.media_link_unlink),
            onConfirm = { scope.launch { library.removeFromMediaLink(route.id, m.key) } },
            onDismiss = { unlinkFor = null },
        )
    }
    // why: removing members down to one removes the media link, so the page has nothing left to show
    LaunchedEffect(loaded) { if (loaded == null) onBack() }
}

@Composable
private fun MemberRow(library: Library, m: MemberView, source: String, isAvatar: Boolean, onOpen: () -> Unit, onAvatar: () -> Unit, onUnlink: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    ListItem(
        headlineContent = { Text(m.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        modifier = Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).clickable(onClickLabel = stringResource(Res.string.media_link_open_channel), role = Role.Button, onClick = onOpen),
        supportingContent = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                SourceIcons(library, listOf(m.key.source), 14.dp)
                Text(source, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        },
        leadingContent = { Box(Modifier.clearAndSetSemantics {}) { Avatar(m.name, m.avatar) } },
        trailingContent = {
            Box {
                IconAction(Icons.Default.MoreVert, stringResource(Res.string.common_more), { menu = true })
                DropdownMenu(menu, { menu = false }) {
                    DropdownMenuItem({ Text(stringResource(Res.string.media_link_open_channel)) }, { menu = false; onOpen() }, leadingIcon = { Icon(Icons.AutoMirrored.Filled.OpenInNew, null) })
                    if (!isAvatar && m.avatar != null) DropdownMenuItem({ Text(stringResource(Res.string.media_link_use_avatar)) }, { menu = false; onAvatar() }, leadingIcon = { Icon(Icons.Default.AccountCircle, null) })
                    DropdownMenuItem({ Text(stringResource(Res.string.media_link_unlink)) }, { menu = false; onUnlink() }, leadingIcon = { Icon(Icons.Default.LinkOff, null) })
                }
            }
    
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
    )
}

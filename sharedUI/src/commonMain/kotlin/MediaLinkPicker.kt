package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import io.gitlab.marcosfariasdev.tyba.extensionapi.ItemKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.errorText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.MediaLinkView
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.MemberKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.NewMember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SourcedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.addToMediaLink
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.asMember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.mediaLinks
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.memberKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.newMediaLink
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.searchSession
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.seriesTypeOf
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_failed
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.common_cancel
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.media_link_add_member_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.media_link_add_other
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.media_link_already_in
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.media_link_failed
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.media_link_filter
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.media_link_found
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.media_link_found_none
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.media_link_menu
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.media_link_new
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.media_link_new_body
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.media_link_new_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.media_link_new_with
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.media_link_none
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.media_link_none_match
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.media_link_picker_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.media_link_search
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.media_link_subscriptions
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.nav_back
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** [this] channel of a Browse result as a member to add (ADR 0071), whether followed or not. */
internal fun ChannelRoute.asMember(): NewMember = NewMember(MemberKey(source, SubscriptionKind.CHANNEL, creatorId), name ?: creatorId, avatar)

/** [this] Browse result as a member: a series card is its series, anything else its channel; null for an item with neither. */
internal fun SourcedItem.asMember(): NewMember? = when {
    item.kind == ItemKind.SERIES -> NewMember(MemberKey(source, SubscriptionKind.SERIES, item.id), item.title, item.thumbnail, item.url, item.type)
    else -> item.creator?.let { NewMember(MemberKey(source, SubscriptionKind.CHANNEL, it.id), it.name, it.avatar) }
}

/** What [AddToMediaLinkPicker] lists for [member] (and, from a suggestion, [other]): the media links it can join, filtered by [query]. */
internal class LinkChoice(val link: MediaLinkView, val adds: NewMember?)

/**
 * The media links [member] can be added to, by name matching [query]: every link, with [LinkChoice.adds] null for one it is already in.
 * With [other] (a suggested pair) only the links holding exactly one of the two, each adding the missing one.
 */
internal fun linkChoices(links: List<MediaLinkView>, member: NewMember, other: NewMember?, query: String): List<LinkChoice> {
    val q = query.trim()
    return links.filter { q.isEmpty() || it.name.contains(q, ignoreCase = true) }.mapNotNull { l ->
        val hasA = member.key in l.keys
        if (other == null) return@mapNotNull LinkChoice(l, if (hasA) null else member)
        val hasB = other.key in l.keys
        when {
            hasA && !hasB -> LinkChoice(l, other)
            hasB && !hasA -> LinkChoice(l, member)
            else -> null
        }
    }
}

/**
 * Add to media link… (ADR 0071 "Making one"): the media links [member] can join, filtered, and New media link, which picks the other member
 * from the subscriptions or a search of the sources. With [other] (an accepted suggestion) the pair is preselected. A new media link's page
 * opens. [onLinked] runs once a link is made or joined. An M3 dialog from medium width, a bottom sheet on compact, as the playlist picker.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AddToMediaLinkPicker(
    library: Library,
    member: NewMember,
    other: NewMember? = null,
    wide: Boolean = LocalShell.current.window.atLeastMedium,
    onLinked: () -> Unit = {},
    onDismiss: () -> Unit,
) {
    PickerContainer(wide, onDismiss) { PickerSteps(library, member, other, onLinked, onDismiss, it) }
}

/**
 * Add member (ADR 0071 "Making one", the page edits its members): the subscriptions and a search across the sources, prefilled with
 * media link [link]'s name; the picked channel or series joins [link], followed or not.
 */
@Composable
internal fun AddMemberPicker(library: Library, link: MediaLinkView, wide: Boolean = LocalShell.current.window.atLeastMedium, onDismiss: () -> Unit) {
    PickerContainer(wide, onDismiss) { modifier ->
        val scope = rememberCoroutineScope()
        var error by remember { mutableStateOf<String?>(null) }
        Column(modifier) {
            NewLinkStep(library, stringResource(Res.string.media_link_add_member_title, link.name), link.name, link.keys.toSet(), error, null) { m ->
                scope.launch {
                    try {
                        library.addToMediaLink(link.id, library.typed(m))
                        onDismiss()
                    } catch (e: IllegalArgumentException) {
                        error = e.errorText()
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = Spacing.sm), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.End) {
                TextButton(onDismiss) { Text(stringResource(Res.string.common_cancel)) }
            }
        }
    }
}

/** [m] with its content type: a series with none (one picked from the subscriptions) takes its feed items' type. */
private suspend fun Library.typed(m: NewMember): NewMember = if (m.type != null || m.key.kind != SubscriptionKind.SERIES) m else m.copy(type = seriesTypeOf(m.key))

// why: an M3 dialog from medium width and a bottom sheet on compact, as the playlist picker; the body draws its own title and buttons
@OptIn(ExperimentalMaterial3Api::class)
@Composable
// why: the picker is a dialog or a sheet, never both, and its steps keep their state in the caller
@Suppress("ContentSlotReused")
internal fun PickerContainer(wide: Boolean, onDismiss: () -> Unit, body: @Composable (Modifier) -> Unit) {
    if (wide) {
        BasicAlertDialog(onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Surface(Modifier.width(560.dp), shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                body(Modifier.padding(Spacing.xl))
            }
        }
    } else {
        ModalBottomSheet(onDismiss) { body(Modifier.padding(horizontal = Spacing.gutter).padding(bottom = Spacing.xxl)) }
    }
}

@Composable
private fun PickerSteps(library: Library, member: NewMember, other: NewMember?, onLinked: () -> Unit, onDismiss: () -> Unit, modifier: Modifier) {
    val scope = rememberCoroutineScope()
    val shell = LocalShell.current
    var creating by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val create: (NewMember, NewMember) -> Unit = { a, b ->
        scope.launch {
            try {
                val id = library.newMediaLink(library.typed(a), library.typed(b))
                onDismiss()
                onLinked()
                shell.nav.openMediaLink(MediaLinkRoute(id, a.name))
            } catch (e: IllegalArgumentException) {
                error = e.errorText()
            }
        }
    }
    val add: (Long, NewMember) -> Unit = { id, m ->
        scope.launch {
            try {
                library.addToMediaLink(id, library.typed(m))
                onDismiss()
                onLinked()
            } catch (e: IllegalArgumentException) {
                error = e.errorText()
            }
        }
    }
    Column(modifier) {
        if (creating) {
            NewLinkStep(library, stringResource(Res.string.media_link_new_title, member.name), member.name, setOf(member.key), error, { creating = false }) { create(member, it) }
        } else {
            LinkStep(library, member, other, error, onNew = { if (other == null) creating = true else create(member, other) }, onAdd = add)
        }
        Row(Modifier.fillMaxWidth().padding(top = Spacing.sm), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.End) {
            TextButton(onDismiss) { Text(stringResource(Res.string.common_cancel)) }
        }
    }
}

@Composable
private fun LinkStep(library: Library, member: NewMember, other: NewMember?, error: String?, onNew: () -> Unit, onAdd: (Long, NewMember) -> Unit) {
    val links by remember(library) { library.mediaLinks() }.collectAsState(null)
    var query by remember { mutableStateOf("") }
    val choices = links?.let { linkChoices(it.links, member, other, query) }
    Text(
        if (other == null) stringResource(Res.string.media_link_picker_title, member.name) else stringResource(Res.string.media_link_menu),
        Modifier.semantics { heading() },
        style = MaterialTheme.typography.titleLarge,
    )
    error?.let { Text(stringResource(Res.string.media_link_failed, it), Modifier.padding(top = Spacing.sm), color = MaterialTheme.colorScheme.error) }
    OutlinedTextField(
        query,
        { query = it },
        Modifier.testTag("link-picker-filter").fillMaxWidth().padding(top = Spacing.md),
        label = { Text(stringResource(Res.string.media_link_filter)) },
        singleLine = true,
    )
    LazyColumn(Modifier.testTag("link-picker").padding(top = Spacing.sm).heightIn(max = 420.dp)) {
        item(key = "new") {
            PickRow(
                if (other == null) stringResource(Res.string.media_link_new) else stringResource(Res.string.media_link_new_with, member.name, other.name),
                null,
                Modifier.testTag("link-picker-new"),
                leading = { Icon(Icons.Default.Add, null, Modifier.size(Sizes.avatar), tint = MaterialTheme.colorScheme.primary) },
                onClick = onNew,
            )
        }
        val shown = choices.orEmpty()
        items(shown, key = { it.link.id }) { c ->
            val adds = c.adds
            PickRow(
                if (other == null || adds == null) c.link.name else stringResource(Res.string.media_link_add_other, adds.name, c.link.name),
                if (adds == null) stringResource(Res.string.media_link_already_in) else null,
                Modifier.testTag("link-picker-link"),
                leading = { Box(Modifier.clearAndSetSemantics {}) { Avatar(c.link.name, c.link.avatar) } },
                icons = { MemberIcons(library, c.link.members.map { it.key to it.member.type }, 14.dp) },
                enabled = adds != null,
            ) { if (adds != null) onAdd(c.link.id, adds) }
        }
        if (choices != null && shown.isEmpty() && other == null) {
            item(key = "none") {
                Note(if (query.isBlank()) stringResource(Res.string.media_link_none) else stringResource(Res.string.media_link_none_match, query.trim()))
            }
        }
    }
}

@Composable
private fun NewLinkStep(library: Library, title: String, prefill: String, exclude: Set<MemberKey>, error: String?, onBack: (() -> Unit)?, onPick: (NewMember) -> Unit) {
    val scope = rememberCoroutineScope()
    val subs by remember(library) { library.subscriptions.all() }.collectAsState(null)
    var query by remember { mutableStateOf(prefill) }
    val ss = rememberSearchSources(library)
    val keys = ss.sources.map { it.key }
    val search = remember(library) { library.searchSession(scope) }
    val st by search.state.collectAsState()
    DisposableEffect(keys) {
        search.setScope(keys)
        onDispose {}
    }
    // why: the other member is most often the same work or person elsewhere, so the starting title is searched at once
    DisposableEffect(search) {
        search.submit(prefill)
        onDispose {}
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null) IconAction(Icons.AutoMirrored.Filled.ArrowBack, stringResource(Res.string.nav_back), onBack)
        Text(title, Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
    Text(stringResource(Res.string.media_link_new_body), Modifier.padding(top = Spacing.sm), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    error?.let { Text(stringResource(Res.string.media_link_failed, it), Modifier.padding(top = Spacing.sm), color = MaterialTheme.colorScheme.error) }
    OutlinedTextField(
        query,
        { query = it },
        Modifier.testTag("link-picker-search").fillMaxWidth().padding(top = Spacing.md),
        label = { Text(stringResource(Res.string.media_link_search)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { search.submit(query) }),
        trailingIcon = { IconAction(Icons.Default.Search, stringResource(Res.string.media_link_search), { search.submit(query) }) },
    )
    LoadingBar(st.loading)
    val q = query.trim()
    val mine = subs.orEmpty().filter { it.memberKey !in exclude && (q.isEmpty() || it.name.contains(q, ignoreCase = true)) }.sortedBy { it.name.lowercase() }
    val followed = subs.orEmpty().map { it.memberKey }.toSet()
    val found = st.results.orEmpty().mapNotNull { it.asMember() }.filter { it.key !in exclude && it.key !in followed }.distinctBy { it.key }
    LazyColumn(Modifier.testTag("link-picker-others").padding(top = Spacing.sm).heightIn(max = 420.dp)) {
        if (mine.isNotEmpty()) item(key = "subs") { SectionHeader(stringResource(Res.string.media_link_subscriptions), inset = 0.dp) }
        items(mine, key = { "sub/" + it.source + "/" + it.creatorId }) { s ->
            val m = s.asMember()
            // why: a subscription has no stored content type; a series takes the type of its feed items, as when it is added
            val type by produceState(m.type, m.key) { value = library.typed(m).type }
            PickRow(
                s.name,
                null,
                Modifier.testTag("link-picker-sub"),
                leading = { Box(Modifier.clearAndSetSemantics {}) { Avatar(s.name, s.avatar) } },
                icons = { MemberIcons(library, listOf(m.key to type), 14.dp) },
            ) { onPick(m) }
        }
        item(key = "found") { SectionHeader(stringResource(Res.string.media_link_found), inset = 0.dp) }
        st.error?.let { e -> item(key = "found-error") { Text(stringResource(Res.string.browse_failed, e), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) } }
        items(found, key = { "found/" + it.key.source + "/" + it.key.kind + "/" + it.key.refId }) { m ->
            PickRow(
                m.name,
                null,
                Modifier.testTag("link-picker-found"),
                leading = { Box(Modifier.clearAndSetSemantics {}) { Avatar(m.name, m.avatar) } },
                icons = { MemberIcons(library, listOf(m.key to m.type), 14.dp) },
            ) { onPick(m) }
        }
        if (found.isEmpty() && !st.loading && st.error == null && st.results != null) item(key = "found-none") { Note(stringResource(Res.string.media_link_found_none)) }
    }
}

@Composable
private fun Note(text: String) = Text(text, Modifier.padding(vertical = Spacing.sm), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
private fun PickRow(
    title: String,
    supporting: String?,
    modifier: Modifier,
    leading: @Composable () -> Unit,
    icons: (@Composable () -> Unit)? = null,
    enabled: Boolean = true,
    onClick: () -> Unit,
) = ListItem(
    headlineContent = { Text(title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
    modifier = modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).clickable(enabled = enabled, role = Role.Button, onClick = onClick),
    supportingContent = if (supporting == null && icons == null) {
        null
    } else {
        (
            {
                Column {
                    icons?.invoke()
                    supporting?.let { Text(it) }
                }
            }
            )
    },
    leadingContent = leading,
    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
)

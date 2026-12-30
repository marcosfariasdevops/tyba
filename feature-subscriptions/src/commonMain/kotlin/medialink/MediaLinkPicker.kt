package io.gitlab.marcosfariasdev.tyba.sharedui.medialink

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.extensionapi.ItemKind
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.SubscriptionsRes
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.browse_failed
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.media_link_add_member_title
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.media_link_add_other
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.media_link_already_in
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.media_link_failed
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.media_link_filter
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.media_link_found
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.media_link_found_none
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.media_link_new
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.media_link_new_body
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.media_link_new_title
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.media_link_new_with
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.media_link_none
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.media_link_none_match
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.media_link_picker_title
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.media_link_search
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.media_link_subscriptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.SearchSession
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.MemberKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.NewMember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.key
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentVisibility
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.errorText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.SourcedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.MediaLinkRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.MediaLinkView
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.MediaLinks
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.asMember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.memberKey
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AdaptiveDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Avatar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ChannelRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.IconAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.InstalledSources
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LeftOutNote
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LoadingBar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalShell
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MediaLinkRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MemberIcons
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SearchKeys
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SectionHeader
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Sizes
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.VoiceTextField
import io.gitlab.marcosfariasdev.tyba.sharedui.core.dialogFits
import io.gitlab.marcosfariasdev.tyba.sharedui.core.drawn
import io.gitlab.marcosfariasdev.tyba.sharedui.core.label
import io.gitlab.marcosfariasdev.tyba.sharedui.core.nameOf
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberSearchSources
import io.gitlab.marcosfariasdev.tyba.sharedui.core.text
import io.gitlab.marcosfariasdev.tyba.sharedui.core.title
import io.gitlab.marcosfariasdev.tyba.sharedui.core.visibility
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_cancel
import io.gitlab.marcosfariasdev.tyba.uicore.resources.media_link_menu
import io.gitlab.marcosfariasdev.tyba.uicore.resources.nav_back
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import kotlin.random.Random

/** [this] channel of a Browse result as a member to add (ADR 0006), whether followed or not. */
fun ChannelRoute.asMember(): NewMember = NewMember(MemberKey(source, SubscriptionKind.CHANNEL, creatorId), name ?: creatorId, avatar)

/** [this] Browse result as a member: a series card is its series, anything else its channel; null for an item with neither. */
fun SourcedItem.asMember(): NewMember? = when {
    item.kind == ItemKind.SERIES -> NewMember(MemberKey(source, SubscriptionKind.SERIES, item.id), item.title, item.thumbnail, item.url, item.type, item.contentRating)
    else -> item.creator?.let { NewMember(MemberKey(source, SubscriptionKind.CHANNEL, it.id), it.name, it.avatar, rating = item.contentRating) }
}

/** These results as members, one per channel or series, which counts as the strictest of its results. */
private fun List<SourcedItem>.members(): List<NewMember> = mapNotNull { it.asMember() }.groupBy { it.key }.values.map { same -> same.first().copy(rating = same.mapNotNull { it.rating }.maxOrNull()) }

/** What [AddToMediaLinkPicker] lists for [member] (and, from a suggestion, [other]): the media links it can join, filtered by [query]. */
class LinkChoice(val link: MediaLinkView, val adds: NewMember?)

/**
 * The media links [member] can be added to, by name matching [query]: every link, with [LinkChoice.adds] null for one it is already in.
 * With [other] (a suggested pair) only the links holding exactly one of the two, each adding the missing one.
 */
fun linkChoices(links: List<MediaLinkView>, member: NewMember, other: NewMember?, query: String): List<LinkChoice> {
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

/** What the media link pickers show (ADR 0006): the media links and the subscriptions, null until loaded, and the searchable sources. */
@Immutable
data class LinkPickerState(
    val links: MediaLinks? = null,
    val subscriptions: List<Subscription>? = null,
    val sources: InstalledSources = InstalledSources(),
    val keys: SearchKeys = SearchKeys(),
)

/**
 * What the media link pickers do, over `MediaLinkRepository`: [newLink] makes a media link of two members and gives its id, [addTo] adds a
 * member to a link, and [typed] gives a series member its content type. The first two throw IllegalArgumentException with what went wrong.
 */
@Stable
class LinkPickerEvents(
    val newLink: suspend (NewMember, NewMember) -> Long,
    val addTo: suspend (linkId: Long, member: NewMember) -> Unit,
    val typed: suspend (NewMember) -> NewMember,
)

/** The pickers' events over this repository; each member is [typed] before it is stored. */
fun MediaLinkRepository.pickerEvents(): LinkPickerEvents = LinkPickerEvents(
    { a, b -> newMediaLink(typed(a), typed(b)) },
    { id, m -> addToMediaLink(id, typed(m)) },
    { m -> typed(m) },
)

/** [m] with its content type: a series with none (one picked from the subscriptions) takes its feed items' type. */
private suspend fun MediaLinkRepository.typed(m: NewMember): NewMember = if (m.type != null || m.key.kind != SubscriptionKind.SERIES) m else m.copy(type = seriesTypeOf(m.key))

/**
 * Add to media link… (ADR 0006 "Making one"): the media links [member] can join, filtered, and New media link, which picks the other member
 * from the subscriptions or a search of the sources. With [other] (an accepted suggestion) the pair is preselected. A new media link's page
 * opens. [onLinked] runs once a link is made or joined. An M3 dialog from medium width, a bottom sheet on compact, as the playlist picker.
 * Its own destination, over a [MediaLinkPickerViewModel] of its own: a screen opens it in place of the dialog.
 */
@Composable
fun AddToMediaLinkScreen(member: NewMember, other: NewMember? = null, wide: Boolean = dialogFits(), onLinked: () -> Unit = {}, onDismiss: () -> Unit) {
    // why: Koin keeps a ViewModel under its key until the owner is cleared, so each opening takes a key of its own and starts with no search;
    // the key is saved, so a restored picker finds its state again
    val session = rememberSaveable { Random.nextLong() }
    val viewModel: MediaLinkPickerViewModel = koinViewModel(key = "media-link-picker-$session")
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    AddToMediaLinkPicker(state, { viewModel.search }, viewModel.events, member, other, wide, onLinked, onDismiss)
}

/**
 * The Add to media link dialog over [state], storing through [events]; [newSearch] gives the search of the sources the New step uses, in that
 * step's scope (a ViewModel's own search ignores it).
 */
@Composable
fun AddToMediaLinkPicker(
    state: LinkPickerState,
    newSearch: (CoroutineScope) -> SearchSession,
    events: LinkPickerEvents,
    member: NewMember,
    other: NewMember?,
    wide: Boolean,
    onLinked: () -> Unit,
    onDismiss: () -> Unit,
) {
    AdaptiveDialog(onDismiss, wide, tag = "media-link-picker") { PickerSteps(state, newSearch, events, member, other, onLinked, onDismiss, it) }
}

/**
 * Add member (ADR 0006 "Making one", the page edits its members): the subscriptions and a search across the sources, prefilled with
 * media link [link]'s name; the picked channel or series joins [link], followed or not. Its own destination, over a [MediaLinkPickerViewModel].
 */
@Composable
fun AddMemberScreen(link: MediaLinkView, wide: Boolean = dialogFits(), onDismiss: () -> Unit) {
    // why: as AddToMediaLinkScreen's, a key per opening
    val session = rememberSaveable { Random.nextLong() }
    val viewModel: MediaLinkPickerViewModel = koinViewModel(key = "media-link-picker-$session")
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    AddMemberPicker(state, { viewModel.search }, viewModel.events, link, wide, onDismiss)
}

/** The Add member dialog over [state], storing through [events]; [newSearch] as [AddToMediaLinkPicker]'s. */
@Composable
fun AddMemberPicker(state: LinkPickerState, newSearch: (CoroutineScope) -> SearchSession, events: LinkPickerEvents, link: MediaLinkView, wide: Boolean, onDismiss: () -> Unit) {
    val name = LocalContentGate.current.drawn(link).name
    AdaptiveDialog(onDismiss, wide, tag = "media-link-picker") { modifier ->
        val scope = rememberCoroutineScope()
        var error by remember { mutableStateOf<String?>(null) }
        Column(modifier) {
            NewLinkStep(state, newSearch, events, stringResource(SubscriptionsRes.string.media_link_add_member_title, name), link.name, name != link.name, link.keys.toSet(), error, null) { m ->
                scope.launch {
                    try {
                        events.addTo(link.id, m)
                        onDismiss()
                    } catch (e: IllegalArgumentException) {
                        error = e.errorText()
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = Spacing.sm), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.End) {
                TextButton(onDismiss) { Text(stringResource(CoreRes.string.common_cancel)) }
            }
        }
    }
}

@Composable
private fun PickerSteps(state: LinkPickerState, newSearch: (CoroutineScope) -> SearchSession, events: LinkPickerEvents, member: NewMember, other: NewMember?, onLinked: () -> Unit, onDismiss: () -> Unit, modifier: Modifier) {
    val scope = rememberCoroutineScope()
    val shell = LocalShell.current
    val name = LocalContentGate.current.nameOf(member)
    var creating by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val create: (NewMember, NewMember) -> Unit = { a, b ->
        scope.launch {
            try {
                val id = events.newLink(a, b)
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
                events.addTo(id, m)
                onDismiss()
                onLinked()
            } catch (e: IllegalArgumentException) {
                error = e.errorText()
            }
        }
    }
    Column(modifier) {
        if (creating) {
            NewLinkStep(state, newSearch, events, stringResource(SubscriptionsRes.string.media_link_new_title, name), member.name, name != member.name, setOf(member.key), error, { creating = false }) { create(member, it) }
        } else {
            LinkStep(state, member, other, error, onNew = { if (other == null) creating = true else create(member, other) }, onAdd = add)
        }
        Row(Modifier.fillMaxWidth().padding(top = Spacing.sm), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.End) {
            TextButton(onDismiss) { Text(stringResource(CoreRes.string.common_cancel)) }
        }
    }
}

@Composable
private fun ColumnScope.LinkStep(state: LinkPickerState, member: NewMember, other: NewMember?, error: String?, onNew: () -> Unit, onAdd: (Long, NewMember) -> Unit) {
    val links = state.links
    val gate = LocalContentGate.current
    var query by remember { mutableStateOf("") }
    val choices = links?.let { linkChoices(it.links, member, other, query) }
    val shown = remember(choices, gate) { choices.orEmpty().filter { gate.visibility(it.link) != ContentVisibility.HIDE } }
    Text(
        if (other == null) stringResource(SubscriptionsRes.string.media_link_picker_title, gate.nameOf(member)) else stringResource(CoreRes.string.media_link_menu),
        Modifier.semantics { heading() },
        style = MaterialTheme.typography.titleLarge,
    )
    error?.let { Text(stringResource(SubscriptionsRes.string.media_link_failed, it), Modifier.padding(top = Spacing.sm), color = MaterialTheme.colorScheme.error) }
    VoiceTextField(
        query,
        { query = it },
        Modifier.fillMaxWidth().padding(top = Spacing.md),
        fieldModifier = Modifier.testTag("link-picker-filter"),
        label = { Text(stringResource(SubscriptionsRes.string.media_link_filter)) },
        singleLine = true,
    )
    LazyColumn(Modifier.testTag("link-picker").weight(1f, fill = false).padding(top = Spacing.sm)) {
        item(key = "new") {
            PickRow(
                if (other == null) stringResource(SubscriptionsRes.string.media_link_new) else stringResource(SubscriptionsRes.string.media_link_new_with, gate.nameOf(member), gate.nameOf(other)),
                null,
                Modifier.testTag("link-picker-new"),
                leading = { Icon(Icons.Default.Add, null, Modifier.size(Sizes.avatar), tint = MaterialTheme.colorScheme.primary) },
                onClick = onNew,
            )
        }
        items(shown, key = { it.link.id }) { c ->
            val adds = c.adds
            val link = gate.drawn(c.link)
            PickRow(
                if (other == null || adds == null) link.name else stringResource(SubscriptionsRes.string.media_link_add_other, gate.nameOf(adds), link.name),
                if (adds == null) stringResource(SubscriptionsRes.string.media_link_already_in) else null,
                Modifier.testTag("link-picker-link"),
                leading = { Box(Modifier.clearAndSetSemantics {}) { Avatar(link.name, link.avatar, source = link.avatarMember?.source) } },
                icons = { MemberIcons(link.members.map { it.key to it.member.type }, state.sources, 14.dp) },
                enabled = adds != null,
            ) { if (adds != null) onAdd(c.link.id, adds) }
        }
        if (choices != null && shown.size < choices.size) item(key = "left-out") { LeftOutNote(choices.size - shown.size, Modifier.padding(vertical = Spacing.sm)) }
        if (choices != null && choices.isEmpty() && other == null) {
            item(key = "none") {
                Note(if (query.isBlank()) stringResource(SubscriptionsRes.string.media_link_none) else stringResource(SubscriptionsRes.string.media_link_none_match, query.trim()))
            }
        }
    }
}

@Composable
private fun ColumnScope.NewLinkStep(
    state: LinkPickerState,
    newSearch: (CoroutineScope) -> SearchSession,
    events: LinkPickerEvents,
    title: String,
    prefill: String,
    masked: Boolean,
    exclude: Set<MemberKey>,
    error: String?,
    onBack: (() -> Unit)?,
    onPick: (NewMember) -> Unit,
) {
    val subs = state.subscriptions
    val gate = LocalContentGate.current
    // why: the field would say the name the gate masks; the sources are searched for it all the same
    var query by remember { mutableStateOf(if (masked) "" else prefill) }
    val ss = rememberSearchSources(state.sources, state.keys)
    val keys = ss.sources.map { it.key }
    val scope = rememberCoroutineScope()
    val search = remember { newSearch(scope) }
    val st by search.state.collectAsStateWithLifecycle()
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
        if (onBack != null) IconAction(Icons.AutoMirrored.Filled.ArrowBack, stringResource(CoreRes.string.nav_back), onBack)
        Text(title, Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
    Text(stringResource(SubscriptionsRes.string.media_link_new_body), Modifier.padding(top = Spacing.sm), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    error?.let { Text(stringResource(SubscriptionsRes.string.media_link_failed, it), Modifier.padding(top = Spacing.sm), color = MaterialTheme.colorScheme.error) }
    VoiceTextField(
        query,
        { query = it },
        Modifier.fillMaxWidth().padding(top = Spacing.md),
        fieldModifier = Modifier.testTag("link-picker-search"),
        label = { Text(stringResource(SubscriptionsRes.string.media_link_search)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { search.submit(query) }),
        trailingIcon = { IconAction(Icons.Default.Search, stringResource(SubscriptionsRes.string.media_link_search), { search.submit(query) }) },
    )
    LoadingBar(st.loading)
    val q = query.trim()
    val mine = subs.orEmpty().filter { it.memberKey !in exclude && (q.isEmpty() || it.name.contains(q, ignoreCase = true)) }.sortedBy { it.name.lowercase() }
    val mineShown = remember(mine, gate) { mine.filter { gate.visibility(it) != ContentVisibility.HIDE } }
    val followed = subs.orEmpty().map { it.memberKey }.toSet()
    val found = st.results.orEmpty().members().filter { it.key !in exclude && it.key !in followed }
    val foundShown = remember(found, gate) { found.filter { gate.visibility(it.key, it.rating) != ContentVisibility.HIDE } }
    val leftOut = mine.size - mineShown.size + found.size - foundShown.size
    LazyColumn(Modifier.testTag("link-picker-others").weight(1f, fill = false).padding(top = Spacing.sm)) {
        if (mineShown.isNotEmpty()) item(key = "subs") { SectionHeader(stringResource(SubscriptionsRes.string.media_link_subscriptions), inset = 0.dp) }
        items(mineShown, key = { "sub/" + it.source + "/" + it.creatorId }) { s ->
            val m = s.asMember()
            val shown = gate.drawn(s)
            // why: a subscription has no stored content type; a series takes the type of its feed items, as when it is added
            val type by produceState(m.type, m.key) { value = events.typed(m).type }
            PickRow(
                shown.name,
                null,
                Modifier.testTag("link-picker-sub"),
                leading = { Box(Modifier.clearAndSetSemantics {}) { Avatar(shown.name, shown.avatar, source = s.source) } },
                icons = { MemberIcons(listOf(m.key to type), state.sources, 14.dp) },
            ) { onPick(m) }
        }
        item(key = "found") { SectionHeader(stringResource(SubscriptionsRes.string.media_link_found), inset = 0.dp) }
        st.error?.let { e -> item(key = "found-error") { Text(stringResource(SubscriptionsRes.string.browse_failed, e), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) } }
        items(foundShown, key = { "found/" + it.key.source + "/" + it.key.kind + "/" + it.key.refId }) { m ->
            val name = gate.nameOf(m)
            PickRow(
                name,
                null,
                Modifier.testTag("link-picker-found"),
                leading = { Box(Modifier.clearAndSetSemantics {}) { Avatar(name, m.avatar.takeIf { name == m.name }, source = m.key.source) } },
                icons = { MemberIcons(listOf(m.key to m.type), state.sources, 14.dp) },
            ) { onPick(m) }
        }
        if (found.isEmpty() && !st.loading && st.error == null && st.results != null) item(key = "found-none") { Note(stringResource(SubscriptionsRes.string.media_link_found_none)) }
        if (leftOut > 0) item(key = "left-out") { LeftOutNote(leftOut, Modifier.padding(vertical = Spacing.sm)) }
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

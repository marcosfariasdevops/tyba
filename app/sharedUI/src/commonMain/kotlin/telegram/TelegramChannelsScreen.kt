package io.gitlab.marcosfariasdev.tyba.sharedui.telegram

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.extensionapi.Audience
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.TelegramChannelDetails
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.TelegramContent
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.TelegramPick
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.hasSeries
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AppBar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.EmptyState
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalShell
import io.gitlab.marcosfariasdev.tyba.sharedui.core.NoListMatches
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PictureAvatar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Sizes
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.VoiceTextField
import io.gitlab.marcosfariasdev.tyba.sharedui.core.atLeastMedium
import io.gitlab.marcosfariasdev.tyba.sharedui.core.compactCount
import io.gitlab.marcosfariasdev.tyba.sharedui.core.paneSizeClass
import io.gitlab.marcosfariasdev.tyba.sharedui.core.windowMargin
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_audience
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_audience_adult
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_audience_general
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_audience_mixed
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_channels_search
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_check_again
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_choose
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_chosen_only
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_content_audiobook
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_content_automatic
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_content_book
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_content_comics
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_content_music
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_content_video
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_no_channels
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_only_chosen
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_shown_as
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_subscribers
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.error_try_again
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_kind_series
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/** The account's channels, each with a switch: only the ones turned on appear in Tyba (docs/telegram.md). */
@Composable
fun TelegramChannelsScreen(onBack: () -> Unit) {
    val viewModel: TelegramChannelsViewModel = koinViewModel()
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    TelegramChannelsPage(state, TelegramChannelsEvents(viewModel::load, viewModel::choose, viewModel::show, viewModel::detailsOf), onBack)
}

/** What the channel picker does, as plain functions (docs/ui.md). */
internal class TelegramChannelsEvents(
    val onLoad: () -> Unit,
    val onChoose: (ChannelRowUi, Boolean) -> Unit,
    /** Changes how a chosen channel is shown. */
    val onShow: (TelegramPick) -> Unit,
    val detailsOf: suspend (Long) -> TelegramChannelDetails?,
)

@Composable
internal fun TelegramChannelsPage(state: TelegramChannelsUiState, events: TelegramChannelsEvents, onBack: () -> Unit) = Column(Modifier.fillMaxSize().testTag("telegram-channels")) {
    val rows = state.rows
    AppBar(stringResource(Res.string.telegram_choose), onBack = onBack)
    when {
        state.refusal != null -> EmptyState(Icons.Default.Campaign, stringResource(state.refusal.text), actionLabel = stringResource(CoreRes.string.error_try_again), onAction = events.onLoad, actionIcon = Icons.Default.Refresh)
        rows == null -> Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
        rows.isEmpty() -> EmptyState(Icons.Default.Campaign, stringResource(Res.string.telegram_no_channels), actionLabel = stringResource(Res.string.telegram_check_again), onAction = events.onLoad, actionIcon = Icons.Default.Refresh)
        else -> ChannelList(rows, state.chosen, events)
    }
}

@Composable
private fun ChannelList(rows: List<ChannelRowUi>, chosen: Int, events: TelegramChannelsEvents) = BoxWithConstraints(Modifier.fillMaxSize(), Alignment.TopCenter) {
    val inline = paneSizeClass(maxWidth).atLeastMedium
    var query by remember { mutableStateOf("") }
    val shown = remember(rows, query) { rows.filter { it.title.contains(query.trim(), ignoreCase = true) } }
    val margin = LocalShell.current.window.windowMargin
    Column(Modifier.widthIn(max = Sizes.formMax + margin * 2).padding(horizontal = margin)) {
        VoiceTextField(
            query,
            { query = it },
            Modifier.fillMaxWidth().padding(top = Spacing.md),
            fieldModifier = Modifier.testTag("telegram-channels-search"),
            placeholder = { Text(pluralStringResource(Res.plurals.telegram_channels_search, rows.size, rows.size)) },
            leadingIcon = { Icon(Icons.Default.Search, null) },
            singleLine = true,
        )
        Text(
            if (chosen == 0) stringResource(Res.string.telegram_only_chosen) else pluralStringResource(Res.plurals.telegram_chosen_only, chosen, chosen),
            Modifier.padding(vertical = Spacing.md).semantics { liveRegion = LiveRegionMode.Polite },
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (shown.isEmpty()) {
            NoListMatches { query = "" }
        } else {
            LazyColumn(contentPadding = PaddingValues(bottom = Spacing.xl), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                items(shown, key = { it.id }) { ChannelCard(it, inline, events) }
            }
        }
    }
}

@Composable
private fun ChannelCard(row: ChannelRowUi, inline: Boolean, events: TelegramChannelsEvents) = Surface(Modifier.fillMaxWidth().testTag("telegram-channel-${row.id}"), MaterialTheme.shapes.large, MaterialTheme.colorScheme.surfaceContainer) {
    val on = row.pick != null
    Column {
        Row(Modifier.padding(end = Spacing.lg), verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.weight(1f).toggleable(on, role = Role.Switch) { events.onChoose(row, it) }.padding(Spacing.md),
                Arrangement.spacedBy(Spacing.md),
                Alignment.CenterVertically,
            ) { ChannelNames(row, events) }
            if (inline && row.pick != null) ChannelOptions(row.pick, events.onShow)
            // why: the row beside it is the switch a screen reader finds, so this one is only drawn
            Switch(on, { events.onChoose(row, it) }, Modifier.padding(start = Spacing.sm).focusProperties { canFocus = false }.clearAndSetSemantics {})
        }
        if (!inline && row.pick != null) Box(Modifier.padding(start = Spacing.md, end = Spacing.md, bottom = Spacing.sm)) { ChannelOptions(row.pick, events.onShow) }
    }
}

private val ChannelPicture = 48.dp

@Composable
private fun ChannelNames(row: ChannelRowUi, events: TelegramChannelsEvents) {
    val details by produceState<TelegramChannelDetails?>(null, row.id) { value = events.detailsOf(row.id) }
    val picture = remember(details) { details?.photo?.toByteArray() }
    PictureAvatar(row.title, picture, size = ChannelPicture)
    Column {
        Text(row.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
        // why: the line is there before the count arrives, so the rows below do not move
        Text(details?.subscribers?.let { pluralStringResource(Res.plurals.telegram_subscribers, it, compactCount(it.toLong())) }.orEmpty(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Whether a chosen channel's episodes are put into series, and what its files are shown as and who it is for, each a chip with a menu. */
@Composable
private fun ChannelOptions(pick: TelegramPick, onShow: (TelegramPick) -> Unit) = FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
    if (pick.content.hasSeries) {
        FilterChip(
            pick.series,
            { onShow(pick.copy(series = !pick.series)) },
            { Text(stringResource(CoreRes.string.feed_kind_series)) },
            Modifier.testTag("telegram-series-${pick.id}"),
            leadingIcon = if (pick.series) ({ Icon(Icons.Default.Check, null, Modifier.size(FilterChipDefaults.IconSize)) }) else null,
        )
    }
    ChoiceChip(stringResource(Res.string.telegram_shown_as), "telegram-content-${pick.id}", TelegramContent.entries, pick.content, { it.label }) { onShow(pick.copy(content = it)) }
    ChoiceChip(stringResource(Res.string.telegram_audience), "telegram-audience-${pick.id}", Audience.entries, pick.audience, { it.label }) { onShow(pick.copy(audience = it)) }
}

@Composable
private fun <T> ChoiceChip(what: String, tag: String, choices: List<T>, picked: T, labelOf: (T) -> StringResource, onPick: (T) -> Unit) = Box {
    var open by remember { mutableStateOf(false) }
    val value = stringResource(labelOf(picked))
    FilterChip(
        false,
        { open = true },
        { Text(value) },
        Modifier.testTag(tag).semantics {
            role = Role.DropdownList
            contentDescription = what
            stateDescription = value
        },
        trailingIcon = { Icon(Icons.Default.ArrowDropDown, null, Modifier.size(FilterChipDefaults.IconSize)) },
    )
    DropdownMenu(open, { open = false }) {
        choices.forEach { choice ->
            DropdownMenuItem(
                { Text(stringResource(labelOf(choice))) },
                {
                    open = false
                    onPick(choice)
                },
                Modifier.semantics { selected = choice == picked },
                trailingIcon = if (choice == picked) {
                    { Icon(Icons.Default.Check, null) }
                } else {
                    null
                },
            )
        }
    }
}

private val TelegramContent.label: StringResource get() = when (this) {
    TelegramContent.AUTOMATIC -> Res.string.telegram_content_automatic
    TelegramContent.VIDEO -> Res.string.telegram_content_video
    TelegramContent.MUSIC -> Res.string.telegram_content_music
    TelegramContent.AUDIOBOOK -> Res.string.telegram_content_audiobook
    TelegramContent.BOOK -> Res.string.telegram_content_book
    TelegramContent.COMICS -> Res.string.telegram_content_comics
}

private val Audience.label: StringResource get() = when (this) {
    Audience.GENERAL -> Res.string.telegram_audience_general
    Audience.MIXED -> Res.string.telegram_audience_mixed
    Audience.ADULT -> Res.string.telegram_audience_adult
}

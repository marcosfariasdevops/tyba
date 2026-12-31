package io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FilterNone
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Series
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.SubscriptionsRes
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.channel_works_empty
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.channel_works_empty_hint
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.WorksState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentVisibility
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HiddenBy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.CardShape
import io.gitlab.marcosfariasdev.tyba.sharedui.core.EmptyState
import io.gitlab.marcosfariasdev.tyba.sharedui.core.GateOrEmpty
import io.gitlab.marcosfariasdev.tyba.sharedui.core.GridLayout
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalCompactWindow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalGridMargin
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Terms
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Thumbnail
import io.gitlab.marcosfariasdev.tyba.sharedui.core.WorksNotice
import io.gitlab.marcosfariasdev.tyba.sharedui.core.contrastOutline
import io.gitlab.marcosfariasdev.tyba.sharedui.core.entryCountText
import io.gitlab.marcosfariasdev.tyba.sharedui.core.hoverTone
import io.gitlab.marcosfariasdev.tyba.sharedui.core.incomplete
import io.gitlab.marcosfariasdev.tyba.sharedui.core.loadFailed
import io.gitlab.marcosfariasdev.tyba.sharedui.core.loadingSkeletons
import io.gitlab.marcosfariasdev.tyba.sharedui.core.masked
import io.gitlab.marcosfariasdev.tyba.sharedui.core.sfwBlur
import io.gitlab.marcosfariasdev.tyba.sharedui.core.wideNotice
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_season_count
import io.gitlab.marcosfariasdev.tyba.uicore.resources.sfw_blurred
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** What the series of a channel do, as plain functions (docs/ui.md). */
internal class ChannelWorksEvents(val onRetry: () -> Unit, val onOlder: () -> Unit, val onOpen: (Series) -> Unit, val onSfwOff: () -> Unit)

/** The series of a channel as its page draws them: [shown] are what the gate and the search leave, each with whether it is blurred. */
internal class ChannelWorksView(
    val source: String,
    val state: WorksState,
    val shown: List<Pair<Series, Boolean>>,
    /** Why the gate emptied the list, or null. */
    val hiddenBy: HiddenBy?,
    val search: ChannelSearch?,
    val events: ChannelWorksEvents,
)

@Composable
internal fun rememberWorksView(source: String, creatorId: String, state: WorksState, gate: ContentGate, search: ChannelSearch?, events: ChannelWorksEvents): ChannelWorksView {
    val works = state.works?.works.orEmpty()
    val shown = remember(works, source, creatorId, gate, search) {
        works.mapNotNull { s ->
            val visibility = gate.visibility(source, s.contentRating, creatorId)
            (s to (visibility == ContentVisibility.BLUR)).takeIf { visibility != ContentVisibility.HIDE && (search == null || search.finds(s.title)) }
        }
    }
    val hiddenBy = remember(works, source, creatorId, gate) { gate.emptiedBy(works, { source }, { it.contentRating }, { creatorId }) }
    return ChannelWorksView(source, state, shown, hiddenBy, search, events)
}

private const val COMPACT_COLUMNS = 2
private const val MOST_COLUMNS = 8
private val WORK_WIDTH = 170.dp

/** The grid of covers, [width] wide. */
@Composable
@ReadOnlyComposable
internal fun worksGridLayout(width: Dp): GridLayout {
    val compact = LocalCompactWindow.current
    return GridLayout(FeedDensity.AUTO, width, margin = LocalGridMargin.current, fixedColumns = if (compact) COMPACT_COLUMNS else (width / WORK_WIDTH).toInt().coerceIn(COMPACT_COLUMNS, MOST_COLUMNS), compactWindow = compact)
}

/** The rows of [view]: how far back the channel was read, then a cover for each series. */
internal fun LazyGridScope.channelWorks(view: ChannelWorksView, layout: GridLayout) {
    val state = view.state
    val works = state.works ?: return
    val error = state.error
    if (works.incomplete) {
        wide("works-notice", "note") {
            val type = ContentType.COMIC.takeIf { works.works.isNotEmpty() && works.works.all { it.type == ContentType.COMIC } }
            WorksNotice(state, view.events.onOlder, type, layout.width.wideNotice, Modifier.padding(horizontal = layout.inset, vertical = Spacing.sm))
        }
    } else if (error != null) {
        loadFailed("works-error", layout, error, view.events.onRetry)
    }
    when {
        works.works.isEmpty() && state.loading -> loadingSkeletons(layout, layout.columns * 2, CardShape.PORTRAIT)

        works.works.isEmpty() -> if (error == null) {
            wide("works-empty", "empty") { EmptyRoom { EmptyState(Icons.Default.FilterNone, stringResource(SubscriptionsRes.string.channel_works_empty_hint), title = stringResource(SubscriptionsRes.string.channel_works_empty)) } }
        }

        view.hiddenBy != null -> wide("works-hidden", "empty") { EmptyRoom { GateOrEmpty(view.hiddenBy, view.events.onSfwOff) {} } }

        view.shown.isEmpty() -> view.search?.let { noneFound(it) }

        else -> items(view.shown, key = { (work, _) -> "work/${work.id}" }, contentType = { "work" }) { (work, blurred) -> WorkCard(view.source, work, blurred) { view.events.onOpen(work) } }
    }
}

private fun LazyGridScope.wide(key: String, type: String, content: @Composable () -> Unit) = item(key = key, span = { GridItemSpan(maxLineSpan) }, contentType = type) { content() }

@Composable
private fun WorkCard(source: String, work: Series, blurred: Boolean, onOpen: () -> Unit) {
    val type = work.type
    val shape = MaterialTheme.shapes.largeIncreased
    val interaction = remember { MutableInteractionSource() }
    val hidden = stringResource(CoreRes.string.sfw_blurred)
    Column(
        Modifier.testTag("work-card").clip(shape).contrastOutline(shape).background(hoverTone(interaction)).clickable(interaction, LocalIndication.current, role = Role.Button, onClick = onOpen)
            .semantics(mergeDescendants = true) { if (blurred) contentDescription = hidden }.padding(Spacing.sm),
    ) {
        Thumbnail(listOfNotNull(work.poster), type, Modifier.fillMaxWidth(), aspect = CardShape.PORTRAIT.aspect, itemSource = source, decorative = true, blurred = blurred)
        Text(
            if (blurred) work.title.masked() else work.title,
            Modifier.padding(top = Spacing.sm).sfwBlur(blurred),
            style = MaterialTheme.typography.titleSmall,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Text(measure(work, type), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** "4 seasons · 32 episodes"; without the seasons where no name says one. */
@Composable
private fun measure(work: Series, type: ContentType): String {
    val seasons = work.sections.size.takeIf { type != ContentType.COMIC && work.sections.any { it.number != null } }
    val entries = entryCountText(Terms.of(type).entry, work.sections.sumOf { it.entryCount ?: 0 })
    return listOfNotNull(seasons?.let { pluralStringResource(CoreRes.plurals.series_season_count, it, it) }, entries).joinToString(" · ")
}

package io.gitlab.marcosfariasdev.tyba.sharedui.tracking

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.sharedlogic.artwork.KeptImage
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.CardShape
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.progress
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.readable
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.onboarding.Hint
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.ContinueItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.isFilm
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.WorkInfo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.seriesInfo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.workInfo
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AiMarked
import io.gitlab.marcosfariasdev.tyba.sharedui.core.CardIndicator
import io.gitlab.marcosfariasdev.tyba.sharedui.core.HintTip
import io.gitlab.marcosfariasdev.tyba.sharedui.core.HorizontalScrollFrame
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalHints
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Terms
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Thumbnail
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Tip
import io.gitlab.marcosfariasdev.tyba.sharedui.core.begunFraction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.entryLabel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.entryPlace
import io.gitlab.marcosfariasdev.tyba.sharedui.core.masked
import io.gitlab.marcosfariasdev.tyba.sharedui.core.pageProgress
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberCardText
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberThumbnailCandidates
import io.gitlab.marcosfariasdev.tyba.sharedui.core.sfwBlur
import io.gitlab.marcosfariasdev.tyba.sharedui.core.timeLeft
import io.gitlab.marcosfariasdev.tyba.sharedui.history.historyMeta
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_continue
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_continue_after
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_continue_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_continue_hint_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.sfw_blurred
import org.jetbrains.compose.resources.stringResource

/** What tells [this] from the others in the row. */
internal val ContinueItem.id: String get() = work?.let { "work/${it.source}/${it.seriesId}" } ?: "item/${last.source}/${last.itemId}"

/**
 * What to carry on with, the last opened first (docs/library.md); a tap goes to [onContinue]. A card whose item is [blurred] shows no name or art, and
 * the one whose [id] is [opening] is waiting for its next entry. The row stands in a grid padded by [inset] on each side and reaches over it, so its
 * cards scroll to the edges of the pane. [info] is what the history of translations keeps of the work of one.
 */
@Composable
internal fun ContinueRow(items: List<ContinueItem>, covers: Map<Pair<String, String>, KeptImage>, blurred: (ContinueItem) -> Boolean, info: (ContinueItem) -> WorkInfo, opening: String?, inset: Dp, onContinue: (ContinueItem) -> Unit) {
    val row = rememberLazyListState()
    val hints = LocalHints.current
    Column(
        Modifier.testTag("continue-row").layout { measurable, constraints ->
            val over = inset.roundToPx()
            val width = constraints.maxWidth + 2 * over
            val placeable = measurable.measure(constraints.copy(minWidth = width, maxWidth = width))
            layout(constraints.maxWidth, placeable.height) { placeable.place(-over, 0) }
        },
    ) {
        CollectionHeading(stringResource(Res.string.tracking_continue), Modifier.padding(start = inset, end = inset, bottom = Spacing.sm))
        BoxWithConstraints {
            // why: with a large font on a phone the card would push its button out of the window
            val width = (CARD_WIDTH * fontGrowth()).coerceAtMost((maxWidth - inset * 2).coerceAtLeast(0.dp))
            HorizontalScrollFrame(row) {
                LazyRow(state = row, contentPadding = PaddingValues(horizontal = inset), horizontalArrangement = Arrangement.spacedBy(cardGap())) {
                    items(items, key = { it.id }) { c ->
                        ContinueCard(c, c.work?.let { covers[it.source to it.seriesId] }, blurred(c), info(c), opening == c.id, c.id == items.first().id, Modifier.width(width)) {
                            hints?.close(Hint.LIBRARY_CONTINUE)
                            onContinue(c)
                        }
                    }
                }
            }
        }
    }
}

/** One card: the work's poster, or the item's own square art, then its name, where it stopped, how far that is and the button that goes on, which a tap anywhere on the card does too. */
@Composable
private fun ContinueCard(c: ContinueItem, custom: KeptImage?, blurred: Boolean, info: WorkInfo, opening: Boolean, teaches: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val work = c.work
    val name = if (work == null) rememberCardText(remember(c.last) { c.last.toPlayItem() }, c.last.title) else rememberSavedText(work, info, blurred)
    val title = name.title
    val line = if (work == null) listOfNotNull(timeLeft(c.last).takeUnless { c.last.finished }, historyMeta(c.last)).joinToString(" · ") else entryLine(work, c.last)
    val blurredLabel = stringResource(CoreRes.string.sfw_blurred)
    Card(
        modifier,
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer, contentColor = MaterialTheme.colorScheme.onSurface),
    ) {
        Row(
            Modifier.fillMaxWidth().clickable(onClickLabel = stringResource(Res.string.tracking_continue), role = Role.Button, onClick = onClick).testTag("continue-card").padding(start = Spacing.sm, top = Spacing.sm, end = Spacing.md, bottom = Spacing.sm)
                .then(if (blurred) Modifier.clearAndSetSemantics { contentDescription = blurredLabel } else Modifier),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (work == null) {
                Thumbnail(
                    rememberThumbnailCandidates(c.last.toPlayItem(), CardShape.SQUARE), c.last.type, Modifier.height(ART_HEIGHT), shape = MaterialTheme.shapes.small, aspect = CardShape.SQUARE.aspect,
                    itemSource = c.last.source, decorative = true, blurred = blurred, typeBadge = false,
                )
            } else {
                WorkPoster(work, custom, blurred, Modifier.height(ART_HEIGHT), MaterialTheme.shapes.small)
            }
            Column(Modifier.weight(1f).padding(start = Spacing.lg, end = Spacing.md), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(if (blurred) title.masked() else title, Modifier.sfwBlur(blurred), style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                AiMarked(name.translated, spoken = true) {
                    Text(
                        if (blurred) line.masked() else line,
                        Modifier.sfwBlur(blurred),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                // why: beside the button a bar would leave the text no room; while the entry is looked up the bar is the one that waits
                val fraction = begunFraction(c.last.progress.fraction, c.last.finished)
                if (opening || fraction != null) {
                    Box(Modifier.padding(top = Spacing.md).then(if (opening) Modifier.testTag("continue-busy") else Modifier)) {
                        CardIndicator(fraction, Modifier.fillMaxWidth().height(4.dp), indeterminate = opening)
                    }
                }
            }
            // why: the card is the one control for a keyboard and a screen reader, since the button does the same
            // why: the first card alone, so the row has one hint
            HintTip(Hint.LIBRARY_CONTINUE, stringResource(Res.string.tracking_continue_hint_title), stringResource(Res.string.tracking_continue_hint), enabled = teaches) {
                Box(Modifier.clearAndSetSemantics { testTag = "continue-action" }) {
                    Tip(stringResource(Res.string.tracking_continue)) {
                        FilledTonalIconButton(onClick, Modifier.focusProperties { canFocus = false }) {
                            Icon(if (c.last.type.readable) Icons.AutoMirrored.Outlined.MenuBook else Icons.Outlined.PlayArrow, null)
                        }
                    }
                }
            }
        }
    }
}

// why: one height for a portrait poster and a square cover, so the cards of a row are as tall
private val ART_HEIGHT = 80.dp

// why: three cards fill an expanded window's detail pane, and on a phone the next one shows
private val CARD_WIDTH = 274.dp

/** The entry of [work] left open with how far it is, or the entry finished [last]. */
@Composable
private fun entryLine(work: TrackedWork, last: HistoryEntry): String {
    // why: a film is its one entry, whose title is over this line already
    if (work.isFilm) return entryPlace(last).orEmpty()
    val entry = entryLabel(Terms.of(work.type), last.entry?.section, last.entry?.number) ?: last.title
    return if (last.finished) stringResource(Res.string.tracking_continue_after, entry) else listOfNotNull(entry, pageProgress(last) ?: entryPlace(last)).joinToString(" · ")
}

package io.gitlab.marcosfariasdev.tyba.sharedui.reader

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Series
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.ReaderRes
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.reader_info
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookDocument
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.LinkContext
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.CardShape
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.isWebUrl
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AdaptiveDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.GateEmptyState
import io.gitlab.marcosfariasdev.tyba.sharedui.core.IconAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemMenuEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LinkEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalShell
import io.gitlab.marcosfariasdev.tyba.sharedui.core.OverflowAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.OverflowItem
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PlayerUi
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.core.WatchStartOverflow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.compactCount
import io.gitlab.marcosfariasdev.tyba.sharedui.core.openWeb
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberThumbnailCandidates
import io.gitlab.marcosfariasdev.tyba.sharedui.core.sourceLabel
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailAbout
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailAboutContent
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailAction
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailActions
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailArt
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailFact
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailFactKind
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailHeader
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailIdentity
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailModel
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailSynopsis
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailTag
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.detailCreators
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.detailWork
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_close
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_open
import io.gitlab.marcosfariasdev.tyba.uicore.resources.watch_together
import org.jetbrains.compose.resources.stringResource

/** What Info asks of a reader's ViewModel: what the links of its description do, and SFW mode turned off. */
class ReaderInfoEvents(val links: LinkEvents, val menu: ItemMenuEvents, val onSfwOff: () -> Unit)

/** The work an open publication belongs to, as far as it is known: [series] is null while it is [loading] and for a publication of its own. */
@Immutable
data class InfoWork(val series: Series? = null, val loading: Boolean = false)

/**
 * What a reader states about the open [item] in the shared detail contract (docs/ui.md, "Detail pages"). It reads what is known already, the item, its
 * [work] and the [document] once the reader has it open, so it never opens, parses or fetches the publication. A chapter has no description of its own,
 * so it shows its work's, under the work's name; the work's year and status stay on the work's page.
 */
@Composable
fun readerDetail(item: PlayItem, work: InfoWork, sourceName: String?, events: ReaderInfoEvents, onPlay: (PlayItem) -> Unit, document: BookDocument? = null): DetailModel {
    val uri = LocalUriHandler.current
    val series = work.series
    val entry = detailWork(item)
    val covers = (listOfNotNull(series?.poster) + rememberThumbnailCandidates(item, CardShape.PORTRAIT)).distinct()
    val creators = listOfNotNull(series?.creator).ifEmpty { document?.authors.orEmpty().map { CreatorRef("", it) } }
    val own = document?.description?.takeIf { it.isNotBlank() }
    val description = own ?: series?.description?.takeIf { it.isNotBlank() }
    return DetailModel(
        DetailIdentity(
            title = item.title,
            source = item.source,
            art = if (covers.isEmpty()) null else DetailArt.Cover(covers, item.type, CardShape.PORTRAIT),
            rating = item.contentRating ?: series?.contentRating,
            ratingPending = work.loading && item.contentRating == null,
            sourceName = sourceName,
            creators = detailCreators(item, creators),
            type = item.type,
        ),
        DetailActions(secondary = listOfNotNull(entry?.onOpen?.let { DetailAction(stringResource(CoreRes.string.series_open), Icons.AutoMirrored.Filled.MenuBook, onClick = it) })),
        about = DetailAbout(
            synopsis = description?.let {
                DetailSynopsis(it, LinkContext(item.source, item.sourceId), events.links, events.menu, work = item.entry?.seriesTitle.takeIf { own == null }, onPlay = onPlay)
            },
            facts = listOfNotNull(
                entry,
                item.stats?.views?.let { DetailFact(DetailFactKind.VIEWS, compactCount(it)) },
                item.stats?.likes?.let { DetailFact(DetailFactKind.LIKES, compactCount(it)) },
            ),
            // why: only the work's page knows whether the source lists by tag, so here they are names
            tags = series?.let { s -> (s.tags.map { it.name } + s.genres).distinct().map { DetailTag(it) } }.orEmpty(),
            onOpenSource = if (isWebUrl(item.url)) ({ uri.openWeb(item.url) }) else null,
            tagKind = DetailFactKind.GENRES,
        ),
    )
}

/** Info over a reader: [readerDetail] of the open [item] in [ReaderInfoDialog]. A link that plays something closes it first; one that opens a page closes the reader ([onClose]) with it. */
@Composable
internal fun ReaderInfo(
    item: PlayItem,
    work: InfoWork,
    extensions: ExtensionRepository,
    events: ReaderInfoEvents,
    player: PlayerUi,
    onClose: () -> Unit,
    onDismiss: () -> Unit,
    document: BookDocument? = null,
) {
    val installed by remember(extensions) { extensions.installed() }.collectAsStateWithLifecycle(emptyList())
    val onPlay: (PlayItem) -> Unit = {
        onDismiss()
        player.open(it)
    }
    val model = readerDetail(item, work, sourceLabel(item.source, installed, missing = "").ifEmpty { null }, events, onPlay, document)
    ReaderInfoDialog(model, events.onSfwOff, onClose, onDismiss)
}

/** [model] as a dialog, or a sheet on a compact window: the shared header, then the shared About (docs/ui.md). [onClose] closes the reader, for the way to a setting. */
@Composable
fun ReaderInfoDialog(model: DetailModel, onSfwOff: () -> Unit, onClose: () -> Unit, onDismiss: () -> Unit) {
    val nav = LocalShell.current.nav
    val hiddenBy = LocalContentGate.current.emptiedBy(listOf(model.identity), { it.source.orEmpty() }, { it.rating })
    AdaptiveDialog(
        stringResource(ReaderRes.string.reader_info),
        onDismiss,
        confirmButton = { TextButton(onDismiss) { Text(stringResource(CoreRes.string.common_close)) } },
        tag = "reader-info",
    ) {
        if (hiddenBy == null) {
            BoxWithConstraints(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                val width = maxWidth
                Column {
                    DetailHeader(model, width, inset = 0.dp, onSfwOff)
                    DetailAboutContent(model, titled = true)
                }
            }
        } else {
            GateEmptyState(hiddenBy, onSfwOff, {
                onClose()
                nav.openSettings(SettingsSection.RATING)
            })
        }
    }
}

/**
 * The end of a reader's top bar: Info, and Watch together where a session can start. Two of them share one overflow, so the bar of a phone keeps
 * room for the title.
 */
@Composable
internal fun ReaderMore(onInfo: (() -> Unit)?, onWatch: (() -> Unit)?) {
    val info = stringResource(ReaderRes.string.reader_info)
    when {
        onInfo == null -> onWatch?.let { WatchStartOverflow(it) }

        onWatch == null -> IconAction(Icons.Outlined.Info, info, onInfo, Modifier.testTag("reader-info-open"))

        else -> OverflowAction { close ->
            OverflowItem(info, Icons.Outlined.Info) {
                close()
                onInfo()
            }
            OverflowItem(stringResource(CoreRes.string.watch_together), Icons.Default.Group) {
                close()
                onWatch()
            }
        }
    }
}

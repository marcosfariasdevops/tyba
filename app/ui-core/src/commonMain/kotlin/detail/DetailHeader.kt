package io.gitlab.marcosfariasdev.tyba.sharedui.detail

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.LibraryAdd
import androidx.compose.material.icons.filled.LibraryAddCheck
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalToggleButton
import androidx.compose.material3.FilledTonalToggleButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonColors
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButtonShapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryTerm
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentVisibility
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.sfwModeOffered
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.CardShape
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.readable
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.squareArt
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ActionTile
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Avatar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BarAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.GroupedOverflowAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalTileSlot
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Mosaic
import io.gitlab.marcosfariasdev.tyba.sharedui.core.RoundAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Sizes
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Thumbnail
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TileContent
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TileGap
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TileSlot
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TitleWithAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TybaTheme
import io.gitlab.marcosfariasdev.tyba.sharedui.core.atLeastMedium
import io.gitlab.marcosfariasdev.tyba.sharedui.core.entryCountText
import io.gitlab.marcosfariasdev.tyba.sharedui.core.masked
import io.gitlab.marcosfariasdev.tyba.sharedui.core.pageActionColors
import io.gitlab.marcosfariasdev.tyba.sharedui.core.paneSizeClass
import io.gitlab.marcosfariasdev.tyba.sharedui.core.tileShape
import io.gitlab.marcosfariasdev.tyba.sharedui.core.typeLabel
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.a11y_sr_loading
import io.gitlab.marcosfariasdev.tyba.uicore.resources.detail_continue
import io.gitlab.marcosfariasdev.tyba.uicore.resources.detail_follow
import io.gitlab.marcosfariasdev.tyba.uicore.resources.detail_following
import io.gitlab.marcosfariasdev.tyba.uicore.resources.detail_listen_again
import io.gitlab.marcosfariasdev.tyba.uicore.resources.detail_progress_finished
import io.gitlab.marcosfariasdev.tyba.uicore.resources.detail_progress_of
import io.gitlab.marcosfariasdev.tyba.uicore.resources.detail_read
import io.gitlab.marcosfariasdev.tyba.uicore.resources.detail_read_again
import io.gitlab.marcosfariasdev.tyba.uicore.resources.detail_save
import io.gitlab.marcosfariasdev.tyba.uicore.resources.detail_save_short
import io.gitlab.marcosfariasdev.tyba.uicore.resources.detail_start_listening
import io.gitlab.marcosfariasdev.tyba.uicore.resources.detail_start_reading
import io.gitlab.marcosfariasdev.tyba.uicore.resources.detail_start_watching
import io.gitlab.marcosfariasdev.tyba.uicore.resources.detail_status_complete
import io.gitlab.marcosfariasdev.tyba.uicore.resources.detail_status_ongoing
import io.gitlab.marcosfariasdev.tyba.uicore.resources.detail_watch_again
import io.gitlab.marcosfariasdev.tyba.uicore.resources.error_try_again
import io.gitlab.marcosfariasdev.tyba.uicore.resources.gate_empty_sfw_off
import io.gitlab.marcosfariasdev.tyba.uicore.resources.player_play
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_cover_view
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_unavailable
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_unavailable_reason
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** What the content gate does with a page about this. */
@Composable
@ReadOnlyComposable
fun DetailIdentity.visibility(): ContentVisibility {
    val gate = LocalContentGate.current
    val key = source.orEmpty()
    val now = gate.visibility(key, gate.ratingOf(this), creatorId)
    // why: a guess masks and never hides, or a safe page would flash the gate's empty state on every load
    return if (now == ContentVisibility.HIDE && gate.visibility(key, rating, creatorId) != ContentVisibility.HIDE) ContentVisibility.BLUR else now
}

/**
 * The rating the page and its rows go by. While it loads and nothing is stored, SFW mode takes the strictest; the age limit alone needs no guess, since
 * the host drops what a source lists above it, and a limit that leaves SFW mode nothing to mask ([sfwModeOffered]) needs none either.
 */
internal fun ContentGate.ratingOf(identity: DetailIdentity): ContentRating? = identity.rating ?: ContentRating.PORNOGRAPHIC.takeIf { identity.ratingPending && sfwMode && sfwModeOffered(max) }

internal val PublicationStatus.label: StringResource
    get() = when (this) {
        PublicationStatus.ONGOING -> CoreRes.string.detail_status_ongoing
        PublicationStatus.COMPLETE -> CoreRes.string.detail_status_complete
    }

/** Where a [DetailHeader] is drawn: that decides how it is arranged and which of the actions it leaves to the page's bar. */
enum class DetailHeaderPlace {
    /** The first row of a page in one column, whose bar has the actions that are not labelled ([DetailMoreActions]). */
    COLUMN,

    /** A supporting pane, one part under the other. */
    PANE,

    /** Over something that is not a page (a reader), with no bar of its own to leave an action to. */
    ALONE,
}

/** Text so large that names beside a cover would break inside their words on a phone. */
internal const val LARGE_TEXT = 1.5f

/**
 * A detail page's header (docs/ui.md): the art, the whole title, what identifies it, the primary action, the other actions and the user's
 * progress, in a header [width] wide whose text starts at [inset]. A page's header of a creator with a banner is a [CreatorHeader]. The art is beside the rest, or above it for large
 * text on a phone or in a [DetailHeaderPlace.PANE]. [DetailPage] draws it; a surface that is not a page (the player's details) can draw it alone.
 *
 * It reads the content gate itself: hidden, it draws nothing; blurred, it keeps the media family, a masked title and the actions, without the
 * creator, source, counts, entry labels, messages or notice, and offers [onSfwOff].
 *
 * [search] is the button of the contents' own search, in the row of actions of a creator in one column.
 */
@Composable
fun DetailHeader(
    model: DetailModel,
    width: Dp,
    inset: Dp,
    onSfwOff: () -> Unit,
    modifier: Modifier = Modifier,
    place: DetailHeaderPlace = DetailHeaderPlace.ALONE,
    search: DetailAction? = null,
    onArt: (url: String) -> Unit = {},
) {
    val identity = model.identity
    val visibility = identity.visibility()
    if (visibility == ContentVisibility.HIDE) return
    val blurred = visibility == ContentVisibility.BLUR
    val end: @Composable () -> Unit = {
        if (blurred) {
            TextButton(onSfwOff) { ButtonContent(Icons.Default.Visibility, stringResource(CoreRes.string.gate_empty_sfw_off)) }
        } else {
            model.notice?.invoke()
        }
    }
    // why: with no page around it there is nothing for the banner to be across
    val creator = identity.bannered.takeUnless { place == DetailHeaderPlace.ALONE }
    if (creator != null) return CreatorHeader(model, creator, width, inset, pane = place == DetailHeaderPlace.PANE, blurred, search, onArt, modifier, end)
    // why: docs/ui.md, the header can sit in a pane, so its own width decides
    val wide = paneSizeClass(width).atLeastMedium
    // why: the pane puts the art beside the names, and only text too large for that stacks them
    val stacked = (place == DetailHeaderPlace.PANE || !wide) && LocalDensity.current.fontScale >= LARGE_TEXT
    val progress = model.progress.takeUnless { blurred }
    val cornered: @Composable (@Composable () -> Unit) -> Unit = { content ->
        if (place == DetailHeaderPlace.PANE && model.actions.tiled) {
            Box(modifier) {
                content()
                Box(Modifier.align(Alignment.TopEnd).padding(end = Spacing.xs)) { DetailMoreActions(model.actions, round = false) }
            }
        } else {
            Box(modifier) { content() }
        }
    }
    cornered {
        Column(
            Modifier.fillMaxWidth().padding(start = inset, top = Spacing.xs, end = inset, bottom = Spacing.sm).testTag("detail-header"),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
            horizontalAlignment = if (stacked) Alignment.CenterHorizontally else Alignment.Start,
        ) {
            // why: on a phone the year and the source are in About, so the names stay as high as the cover
            val brief = place == DetailHeaderPlace.COLUMN && !wide && model.about != null
            val sources = model.sources.takeUnless { blurred || place == DetailHeaderPlace.PANE }
            when {
                stacked -> StackedHeader(model, blurred, more = place != DetailHeaderPlace.COLUMN, sources, onArt)

                wide && place != DetailHeaderPlace.PANE -> Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xl)) {
                    identity.art?.let { DetailArtwork(it, identity, ArtSize.LARGE, blurred, onArt) }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                        DetailNames(identity, blurred, brief, sources = sources)
                        progress?.let { DetailProgressSummary(it, ActionsWidth) }
                        Spacer(Modifier)
                        model.actions.primary?.let { DetailPrimaryAction(it, blurred, ActionsWidth) }
                        DetailActionRow(model.actions, ActionsWidth, more = place != DetailHeaderPlace.COLUMN)
                    }
                }

                else -> {
                    // why: a pane's overflow is in the card's corner, which the title keeps clear of
                    val corner = place == DetailHeaderPlace.PANE && model.actions.tiled
                    Row(Modifier.padding(bottom = Spacing.sm), horizontalArrangement = Arrangement.spacedBy(Spacing.lg)) {
                        val art = identity.art
                        if (art != null) DetailArtwork(art, identity, ArtSize.SMALL, blurred, onArt)
                        Column(Modifier.weight(1f).heightIn(min = art?.height(ArtSize.SMALL) ?: 0.dp), Arrangement.SpaceBetween) {
                            DetailNames(identity, blurred, brief, sources = sources, titleEnd = if (corner) Spacing.xxl else 0.dp)
                            progress?.let { DetailProgressSummary(it, Modifier.padding(top = Spacing.sm)) }
                        }
                    }
                    model.actions.primary?.let { DetailPrimaryAction(it, blurred) }
                    if (place == DetailHeaderPlace.PANE) PaneActions(model.actions) else DetailActionRow(model.actions, more = place != DetailHeaderPlace.COLUMN)
                }
            }
            end()
        }
    }
}

/** What the buttons and the progress fill of a wide page or a stacked header, across which they would be bars; elsewhere they fill it all. */
internal val ActionsWidth = Modifier.widthIn(max = Sizes.textMax).fillMaxWidth()

/** The labelled buttons and the icons on one line where there are few, else the icons on a line of their own, so none is left over alone. */
@Composable
private fun PaneActions(actions: DetailActions) {
    if (actions.tiled) return ActionTiles(actions, Modifier.fillMaxWidth())
    val bell = actions.bell
    val icons = (if (bell == null) 0 else 1) + actions.moreIcons
    if (actions.labels + icons <= ONE_LINE) return DetailActionRow(actions, Modifier.fillMaxWidth())
    LabelledActions(actions, Modifier.fillMaxWidth())
    if (icons > 0) {
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
            bell?.button?.invoke()
            DetailMoreActions(actions, round = true)
        }
    }
}

/** The art over the names and both over the buttons, for text too large to sit beside the art. */
@Composable
private fun StackedHeader(model: DetailModel, blurred: Boolean, more: Boolean, sources: DetailSources?, onArt: (url: String) -> Unit) {
    val identity = model.identity
    identity.art?.let { DetailArtwork(it, identity, ArtSize.LARGE, blurred, onArt) }
    DetailNames(identity, blurred, brief = false, Modifier.padding(vertical = Spacing.sm), centred = true, sources = sources)
    model.actions.primary?.let { DetailPrimaryAction(it, blurred, ActionsWidth) }
    if (model.actions.tiled) {
        ActionTiles(model.actions, ActionsWidth)
        model.progress.takeUnless { blurred }?.let { DetailProgressSummary(it, ActionsWidth) }
        return
    }
    val bell = model.actions.bell
    val buttons = model.actions.labels + (if (bell == null) 0 else 1) + (if (more) model.actions.moreIcons else 0)
    val icons = buttons - model.actions.labels
    val oneLine = buttons <= ONE_LINE
    if (oneLine) DetailActionRow(model.actions, ActionsWidth, more) else LabelledActions(model.actions, ActionsWidth)
    if (icons > 0 && !oneLine) {
        Row(ActionsWidth, Arrangement.spacedBy(Spacing.sm), Alignment.CenterVertically) {
            bell?.button?.invoke()
            if (more) DetailMoreActions(model.actions, round = true)
        }
    }
    model.progress.takeUnless { blurred }?.let { DetailProgressSummary(it, ActionsWidth) }
}

/** The art beside a phone's names, or the large one of a pane and a wide page; the widths of each shape, whose heights follow. */
private enum class ArtSize(val portrait: Dp, val square: Dp, val landscape: Dp, val avatar: Dp) {
    SMALL(112.dp, 128.dp, 144.dp, Sizes.avatarLarge),
    LARGE(144.dp, 176.dp, 240.dp, 120.dp),
    ;

    fun width(shape: CardShape): Dp = when (shape) {
        CardShape.PORTRAIT -> portrait
        CardShape.SQUARE -> square
        CardShape.LANDSCAPE -> landscape
    }
}

private fun DetailArt.height(size: ArtSize): Dp = when (this) {
    is DetailArt.Cover -> size.width(shape) / shape.aspect
    is DetailArt.Portrait -> size.avatar
    is DetailArt.Collage -> size.square
}

@Composable
private fun DetailArtwork(art: DetailArt, identity: DetailIdentity, size: ArtSize, blurred: Boolean, onArt: (url: String) -> Unit) {
    val shape = if (size == ArtSize.LARGE) MaterialTheme.shapes.large else MaterialTheme.shapes.medium
    when (art) {
        is DetailArt.Cover -> {
            val view = stringResource(CoreRes.string.series_cover_view)
            val open = art.onOpen.takeUnless { blurred }
            val opens = if (open == null) Modifier else Modifier.clip(shape).clickable(role = Role.Button, onClick = open).semantics { contentDescription = view }
            Thumbnail(
                art.candidates,
                art.type,
                Modifier.width(size.width(art.shape)).then(opens).testTag("detail-cover"),
                shape = shape,
                aspect = art.shape.aspect,
                itemSource = identity.source,
                decorative = true,
                pinned = art.pinned,
                blurred = blurred,
                typeBadge = false,
                onLoaded = onArt,
            )
        }

        // why: an initial or a face would name a blurred creator, and a mosaic shows its covers, so a blurred page draws neither
        is DetailArt.Portrait -> Avatar(if (blurred) "" else identity.title, art.imageUrl.takeUnless { blurred }, size = size.avatar, source = art.source ?: identity.source, onLoaded = onArt)

        is DetailArt.Collage -> Box(Modifier.size(size.square).clip(shape).testTag("detail-collage")) {
            val thumbnails = if (blurred) emptyList() else art.thumbnails
            Mosaic(thumbnails, art.emptyIcon, Modifier.matchParentSize(), thumbnails.indices.map { art.sources.getOrNull(it) ?: identity.source }, onArt)
        }
    }
}

/** The names a header has room for; About lists every one. */
private const val HEADER_CREATORS = 3

/** The title, up to [HEADER_CREATORS] creators, then in one [line] what it is; [brief] leaves the year and the source to About, and [sources] have a button under it instead. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DetailNames(
    identity: DetailIdentity,
    blurred: Boolean,
    brief: Boolean,
    modifier: Modifier = Modifier,
    centred: Boolean = false,
    sources: DetailSources? = null,
    titleEnd: Dp = 0.dp,
    title: TextStyle = MaterialTheme.typography.headlineSmall,
    line: TextStyle = if (centred) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyMedium,
) = Column(
    modifier,
    horizontalAlignment = if (centred) Alignment.CenterHorizontally else Alignment.Start,
) {
    val align = if (centred) TextAlign.Center else TextAlign.Start
    val creatorStyle = MaterialTheme.typography.labelLarge
    // why: a creator's touch target reaches over the texts above and below, which are no targets of their own, by all but a gap of the room its text leaves
    val overhang = ((Sizes.touchTarget - with(LocalDensity.current) { creatorStyle.lineHeight.toDp() }) / 2 - Spacing.xs).coerceAtLeast(0.dp)
    // why: only a phone's page is brief, and its names go to the margin
    TitleWithAction(title, identity.titleAction.takeUnless { blurred }, Modifier.padding(end = titleEnd), edge = brief) { m ->
        Text(
            if (blurred) identity.title.masked() else identity.title,
            m.semantics { heading() }.testTag("detail-title"),
            style = title.copy(fontWeight = FontWeight.SemiBold),
            textAlign = align,
        )
    }
    val creators = if (blurred) emptyList() else identity.creators.take(HEADER_CREATORS)
    if (creators.isNotEmpty()) {
        FlowRow(
            Modifier.tightened(overhang),
            horizontalArrangement = if (centred) Arrangement.spacedBy(Spacing.md, Alignment.CenterHorizontally) else Arrangement.spacedBy(Spacing.md),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            creators.forEach { c ->
                val open = c.onOpen
                val target = if (open == null) Modifier else Modifier.clip(MaterialTheme.shapes.small).clickable(role = Role.Button, onClick = open)
                Text(
                    c.name,
                    target.heightIn(min = Sizes.touchTarget).widthIn(min = Sizes.touchTarget).wrapContentHeight(),
                    style = creatorStyle,
                    color = if (open == null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.primary,
                    textAlign = align,
                )
            }
        }
    }
    val facts = listOfNotNull(
        identity.type?.let { stringResource(typeLabel(it)) },
        identity.year?.toString().takeUnless { blurred || brief },
        identity.status.takeUnless { blurred }?.let { stringResource(it.label) },
        identity.summary.takeUnless { blurred },
        identity.sourceName.takeUnless { blurred || brief || sources != null },
    )
    if (facts.isNotEmpty()) {
        Text(
            facts.joinToString(" · "),
            style = line,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = align,
        )
    }
    identity.genres.takeUnless { blurred }?.let { Text(it, style = line, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = align) }
    sources?.let { DetailSourcesChip(it) }
}

/** Takes [by] less room above and below than it is drawn and touched in. */
private fun Modifier.tightened(by: Dp) = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    val over = by.roundToPx()
    layout(placeable.width, (placeable.height - over * 2).coerceAtLeast(0)) { placeable.place(0, -over) }
}

@Composable
internal fun ButtonContent(icon: ImageVector, label: String) {
    Icon(icon, null, Modifier.size(ButtonDefaults.IconSize))
    Spacer(Modifier.width(ButtonDefaults.IconSpacing))
    Text(label, textAlign = TextAlign.Center)
}

private fun verb(step: DetailStep, type: ContentType?): StringResource = when (step) {
    DetailStep.OPEN -> if (type?.readable == true) CoreRes.string.detail_read else CoreRes.string.player_play

    DetailStep.START -> when {
        type?.readable == true -> CoreRes.string.detail_start_reading
        type?.squareArt == true -> CoreRes.string.detail_start_listening
        else -> CoreRes.string.detail_start_watching
    }

    // why: its icon says whether it is read or played, which leaves the label room for the place
    DetailStep.CONTINUE -> CoreRes.string.detail_continue

    DetailStep.AGAIN -> when {
        type?.readable == true -> CoreRes.string.detail_read_again
        type?.squareArt == true -> CoreRes.string.detail_listen_again
        else -> CoreRes.string.detail_watch_again
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun DetailPrimaryAction(primary: DetailPrimary, blurred: Boolean, modifier: Modifier = Modifier) = Column(modifier, verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
    val button = Modifier.fillMaxWidth().heightIn(min = ButtonDefaults.MediumContainerHeight).testTag("detail-primary")
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    when (primary) {
        is DetailPrimary.Ready -> {
            val place = listOfNotNull(primary.target, primary.resume).takeUnless { blurred }.orEmpty().joinToString(", ").ifEmpty { null }
            val label = listOfNotNull(primary.label ?: stringResource(verb(primary.step, primary.type)), place).joinToString(" · ")
            Button(primary.onClick, ButtonDefaults.shapes(), button) { ButtonContent(if (primary.type?.readable == true) Icons.AutoMirrored.Filled.MenuBook else Icons.Default.PlayArrow, label) }
        }

        // why: the page's own loading bar moves; the button only holds its place
        DetailPrimary.Loading -> Button({}, button, enabled = false) { Text(stringResource(CoreRes.string.a11y_sr_loading)) }

        is DetailPrimary.Failed -> {
            primary.message.takeUnless { blurred }?.let {
                Text(it, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
            }
            Button(primary.onRetry, ButtonDefaults.shapes(), button) { ButtonContent(Icons.Default.Refresh, stringResource(CoreRes.string.error_try_again)) }
        }

        is DetailPrimary.Unavailable -> Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
            val reason = primary.reason.takeUnless { blurred }
            Icon(Icons.Default.Block, null, Modifier.size(ButtonDefaults.IconSize), tint = quiet)
            Text(
                if (reason == null) stringResource(CoreRes.string.series_unavailable) else stringResource(CoreRes.string.series_unavailable_reason, reason),
                style = MaterialTheme.typography.bodyMedium,
                color = quiet,
            )
        }
    }
}

/** The labelled buttons under the primary one, Save and Follow included: a third would wrap a phone's header. */
private const val LABELS = 2

/** The most buttons, labelled or not, that share a line of a pane. */
private const val ONE_LINE = 3

/** The most tiles in a row, and the fewest actions that are drawn as tiles. */
private const val TILES = 4
private const val TILED_FROM = 3

/** Save, Follow and its bell, which have their tiles before any other action. */
private val DetailActions.fixed: Int get() = listOfNotNull(save, follow, bell).size

/** A page with a primary button and enough actions under it draws them as equal tiles. */
private val DetailActions.tiled: Boolean get() = primary != null && fixed + secondary.size >= TILED_FROM

private val DetailActions.labels: Int get() = listOfNotNull(save, follow).size + labelled.size
private val DetailActions.labelled: List<DetailAction> get() = secondary.take((if (tiled) TILES - fixed else LABELS - listOfNotNull(save, follow).size).coerceAtLeast(0))
private val DetailActions.unlabelled: List<DetailAction> get() = secondary.drop(labelled.size)
private val DetailActions.bell: DetailBell? get() = follow?.takeIf { it.followed && !it.pending }?.bell

/** How many buttons [DetailMoreActions] draws: the first action without a label, and the overflow with the others. */
private val DetailActions.moreIcons: Int
    get() = when {
        tiled -> if (unlabelled.isEmpty() && overflow.isEmpty()) 0 else 1
        else -> (if (unlabelled.isEmpty()) 0 else 1) + (if (unlabelled.size > 1 || overflow.isNotEmpty()) 1 else 0)
    }

/**
 * Everything in [actions] but the primary one, as [DetailHeader] lays them out: the labelled buttons, [tall] ones where no primary is over them, the bell, the
 * contents' [search], and with [more] what has no label. A page of several objects (a media link) draws it alone for the one that shows.
 */
@Composable
fun DetailActionRow(actions: DetailActions, modifier: Modifier = Modifier, more: Boolean = true, search: DetailAction? = null, tall: Boolean = false) {
    val searchButton: @Composable () -> Unit = { search?.let { RoundAction(it.icon, it.label, it.onClick, Modifier.testTag("detail-search"), it.enabled) } }
    if (actions.tiled) {
        Row(modifier, Arrangement.spacedBy(Spacing.sm), Alignment.CenterVertically) {
            ActionTiles(actions, Modifier.weight(1f))
            searchButton()
            if (more) DetailMoreActions(actions, round = true)
        }
        return
    }
    LabelledActions(actions, modifier, tall) {
        actions.bell?.button?.invoke()
        searchButton()
        if (more) DetailMoreActions(actions, round = true)
    }
}

/** Save, Follow, its bell and the first other actions as tiles of one width; two to a line where the text is too large for four. */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ActionTiles(actions: DetailActions, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val tiles = buildList<@Composable (TileSlot) -> Unit> {
        actions.save?.let { save ->
            add { slot ->
                val saved = save.status != null
                val label = save.status ?: stringResource(CoreRes.string.detail_save)
                ActionTile(if (saved) Icons.Default.LibraryAddCheck else Icons.Default.LibraryAdd, save.status ?: stringResource(CoreRes.string.detail_save_short), label, slot, save.onClick, Modifier.testTag("detail-save"), on = saved, enabled = save.enabled)
            }
        }
        actions.follow?.let { follow ->
            add { slot ->
                val size = slot.modifier.fillMaxWidth().heightIn(min = TileHeight)
                if (follow.pending) {
                    FilledTonalButton({}, size.testTag("detail-follow-pending"), enabled = false, shape = slot.shape) { Text(stringResource(CoreRes.string.a11y_sr_loading)) }
                } else {
                    val words = stringResource(if (follow.followed) CoreRes.string.detail_following else CoreRes.string.detail_follow)
                    FilledTonalToggleButton(
                        follow.followed,
                        follow.onChange,
                        size.testTag("detail-follow"),
                        enabled = follow.enabled,
                        shapes = ToggleButtonShapes(slot.shape, slot.shape, slot.shape),
                        colors = FilledTonalToggleButtonDefaults.colors(scheme.surfaceContainerHighest, scheme.onSurface, checkedContainerColor = scheme.secondaryContainer, checkedContentColor = scheme.onSecondaryContainer),
                        contentPadding = PaddingValues(Spacing.xs),
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Spacing.xs)) { TileContent(if (follow.followed) Icons.Default.Check else Icons.Default.Add, words, words) }
                    }
                }
            }
        }
        actions.bell?.let { bell -> add { slot -> CompositionLocalProvider(LocalTileSlot provides slot) { bell.button() } } }
        actions.labelled.forEach { a -> add { slot -> ActionTile(a.icon, a.short ?: a.label, a.label, slot, a.onClick, Modifier.testTag("detail-secondary"), enabled = a.enabled) } }
    }
    val line = if (LocalDensity.current.fontScale >= LARGE_TEXT) 2 else TILES
    Column(modifier.testTag("detail-actions"), Arrangement.spacedBy(TileGap)) {
        tiles.chunked(line).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(TileGap)) {
                row.forEachIndexed { i, tile -> tile(TileSlot(Modifier.weight(1f), tileShape(i, row.size))) }
            }
        }
    }
}

private val TileHeight = 64.dp

/** Save, Follow and what [labelled] leaves room for, as wide as each other, then [trailing] on the same line where it fits. */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun LabelledActions(actions: DetailActions, modifier: Modifier = Modifier, tall: Boolean = false, trailing: (@Composable () -> Unit)? = null) {
    val save = actions.save
    val follow = actions.follow
    val labelled = actions.labelled
    if (save == null && follow == null && labelled.isEmpty() && (trailing == null || actions.moreIcons == 0)) return
    FlowRow(
        modifier.testTag("detail-actions"),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        val button = Modifier.weight(1f).heightIn(min = if (tall) ButtonDefaults.MediumContainerHeight else Sizes.touchTarget)
        val padding = PaddingValues(horizontal = Spacing.lg, vertical = Spacing.xs)
        save?.let {
            FilledTonalButton(it.onClick, ButtonDefaults.shapes(), button.testTag("detail-save"), enabled = it.enabled, contentPadding = padding) {
                ButtonContent(if (it.status == null) Icons.Default.LibraryAdd else Icons.Default.LibraryAddCheck, it.status ?: stringResource(CoreRes.string.detail_save))
            }
        }
        // why: as wide and tall as the button to come, so what is known later moves nothing
        if (follow?.pending == true) FilledTonalButton({}, button.testTag("detail-follow-pending"), enabled = false, contentPadding = padding) { Text(stringResource(CoreRes.string.a11y_sr_loading)) }
        follow?.takeUnless { it.pending }?.let {
            val scheme = MaterialTheme.colorScheme
            FilledTonalToggleButton(
                it.followed,
                it.onChange,
                button.testTag("detail-follow"),
                enabled = it.enabled,
                // why: Follow and Save are a pair in one look, and the words and the icon say which is on
                shapes = FilledTonalToggleButtonDefaults.shapesFor(FilledTonalToggleButtonDefaults.size).copy(checkedShape = ButtonDefaults.shape),
                colors = FilledTonalToggleButtonDefaults.colors(scheme.secondaryContainer, scheme.onSecondaryContainer, checkedContainerColor = scheme.secondaryContainer, checkedContentColor = scheme.onSecondaryContainer),
                contentPadding = padding,
            ) {
                ButtonContent(if (it.followed) Icons.Default.Check else Icons.Default.Add, stringResource(if (it.followed) CoreRes.string.detail_following else CoreRes.string.detail_follow))
            }
        }
        labelled.forEach { FilledTonalButton(it.onClick, ButtonDefaults.shapes(), button.testTag("detail-secondary"), enabled = it.enabled, contentPadding = padding) { ButtonContent(it.icon, it.label) } }
        trailing?.invoke()
    }
}

/**
 * The actions without a label: the first of them as an icon, then the overflow, which starts with [before]. In the page's bar, or [round] among the header's
 * buttons and over an image, in [colors].
 */
@Composable
internal fun DetailMoreActions(actions: DetailActions, round: Boolean, before: List<DetailAction> = emptyList(), colors: IconButtonColors = pageActionColors()) {
    // why: tiles are under their names, so what has none is a row of the overflow rather than a bare icon
    val first = if (actions.tiled) null else actions.unlabelled.firstOrNull()
    val overflow = before + actions.unlabelled.drop(if (first == null) 0 else 1) + actions.overflow
    if (first == null && overflow.isEmpty()) return
    Row(Modifier.testTag("detail-more"), Arrangement.spacedBy(if (round) Spacing.sm else 0.dp)) {
        first?.let { if (round) RoundAction(it.icon, it.label, it.onClick, enabled = it.enabled, colors = colors) else BarAction(it.icon, it.label, it.onClick, it.enabled) }
        if (overflow.isNotEmpty()) {
            GroupedOverflowAction(overflow, round, colors)
        }
    }
}

@Composable
private fun DetailProgressSummary(progress: DetailProgress, modifier: Modifier = Modifier, align: Alignment.Horizontal = Alignment.Start) {
    val term = progress.term
    val total = progress.knownTotal
    val counted = when {
        term == null -> progress.label
        total != null -> stringResource(CoreRes.string.detail_progress_of, progress.finished, entryCountText(term, total))
        progress.finished > 0 -> stringResource(CoreRes.string.detail_progress_finished, entryCountText(term, progress.finished))
        else -> null
    }
    val words = listOfNotNull(counted, progress.location?.takeIf { it.isNotBlank() }).joinToString(" · ")
    val fraction = progress.fraction
    if (words.isEmpty() && fraction == null) return
    Column(modifier.testTag("detail-progress"), Arrangement.spacedBy(Spacing.xs), align) {
        if (words.isNotEmpty()) Text(words, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        fraction?.let { LinearProgressIndicator({ it }, Modifier.fillMaxWidth()) }
    }
}

@Preview
@Composable
private fun DetailHeaderPreview() = TybaTheme {
    Surface {
        DetailHeader(
            DetailModel(
                DetailIdentity("Lantern Street", "preview", DetailArt.Cover(emptyList(), ContentType.COMIC, CardShape.PORTRAIT), type = ContentType.COMIC, year = 2019, status = PublicationStatus.ONGOING),
                DetailActions(DetailPrimary.Ready(DetailStep.CONTINUE, ContentType.COMIC, "Ch. 4") {}, DetailSave(null) {}, DetailFollow(false, {})),
                DetailProgress(3, 12, EntryTerm.CHAPTER),
            ),
            width = 411.dp,
            inset = Spacing.gutter,
            onSfwOff = {},
        )
    }
}

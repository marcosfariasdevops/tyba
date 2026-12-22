package io.gitlab.marcosfariasdev.tyba.sharedui.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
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
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedToggleButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryTerm
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentVisibility
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.sfwModeOffered
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.CardShape
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.readable
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.squareArt
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Avatar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Mosaic
import io.gitlab.marcosfariasdev.tyba.sharedui.core.NotifyBellAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.OverflowAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.OverflowItem
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Sizes
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Thumbnail
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TybaTheme
import io.gitlab.marcosfariasdev.tyba.sharedui.core.atLeastMedium
import io.gitlab.marcosfariasdev.tyba.sharedui.core.entryCountText
import io.gitlab.marcosfariasdev.tyba.sharedui.core.masked
import io.gitlab.marcosfariasdev.tyba.sharedui.core.mediaCorrection
import io.gitlab.marcosfariasdev.tyba.sharedui.core.paneSizeClass
import io.gitlab.marcosfariasdev.tyba.sharedui.core.sourceImageModel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.typeLabel
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.a11y_sr_loading
import io.gitlab.marcosfariasdev.tyba.uicore.resources.detail_continue_listening
import io.gitlab.marcosfariasdev.tyba.uicore.resources.detail_continue_reading
import io.gitlab.marcosfariasdev.tyba.uicore.resources.detail_continue_watching
import io.gitlab.marcosfariasdev.tyba.uicore.resources.detail_follow
import io.gitlab.marcosfariasdev.tyba.uicore.resources.detail_following
import io.gitlab.marcosfariasdev.tyba.uicore.resources.detail_listen_again
import io.gitlab.marcosfariasdev.tyba.uicore.resources.detail_progress_finished
import io.gitlab.marcosfariasdev.tyba.uicore.resources.detail_progress_of
import io.gitlab.marcosfariasdev.tyba.uicore.resources.detail_read
import io.gitlab.marcosfariasdev.tyba.uicore.resources.detail_read_again
import io.gitlab.marcosfariasdev.tyba.uicore.resources.detail_save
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
internal fun DetailIdentity.visibility(): ContentVisibility {
    val gate = LocalContentGate.current
    val key = source.orEmpty()
    val now = gate.visibility(key, gate.ratingOf(this))
    // why: a guess masks and never hides, or a safe page would flash the gate's empty state on every load
    return if (now == ContentVisibility.HIDE && gate.visibility(key, rating) != ContentVisibility.HIDE) ContentVisibility.BLUR else now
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

/**
 * A detail page's header (docs/ui.md): the art, the whole title, what identifies it, the primary action, the other actions and the user's
 * progress, in a header [width] wide whose text starts at [inset]. [DetailPage] draws it; a surface that is not a page (the player's details) can draw it alone.
 *
 * It reads the content gate itself: hidden, it draws nothing; blurred, it keeps the media family, a masked title and the actions, without the
 * creator, source, counts, entry labels, messages or notice, and offers [onSfwOff].
 */
@Composable
fun DetailHeader(model: DetailModel, width: Dp, inset: Dp, onSfwOff: () -> Unit, modifier: Modifier = Modifier) {
    val identity = model.identity
    val visibility = identity.visibility()
    if (visibility == ContentVisibility.HIDE) return
    val blurred = visibility == ContentVisibility.BLUR
    // why: docs/ui.md, the header can sit in a pane, so its own width decides
    val wide = paneSizeClass(width).atLeastMedium
    Column(modifier.padding(horizontal = inset, vertical = Spacing.md).testTag("detail-header"), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
        if (!blurred) identity.banner?.let { DetailBanner(it, identity.source, ((width - inset * 2) / 6).coerceAtMost(BannerMaxHeight)) }
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.lg)) {
            identity.art?.let { DetailArtwork(it, identity, wide, blurred) }
            DetailNames(identity, blurred, Modifier.weight(1f))
        }
        model.actions.primary?.let { DetailPrimaryAction(it, wide, blurred) }
        DetailActionRow(model.actions, wide)
        if (blurred) {
            TextButton(onSfwOff) { ButtonContent(Icons.Default.Visibility, stringResource(CoreRes.string.gate_empty_sfw_off)) }
        } else {
            model.progress?.let { DetailProgressSummary(it) }
            model.notice?.invoke()
        }
    }
}

private val BannerMaxHeight = 120.dp

@Composable
private fun DetailBanner(url: String, source: String?, height: Dp) {
    var failed by remember(url) { mutableStateOf(false) }
    if (failed) return
    Box(Modifier.fillMaxWidth().height(height).clip(MaterialTheme.shapes.large).background(MaterialTheme.colorScheme.surfaceContainerHigh).testTag("detail-banner")) {
        AsyncImage(
            sourceImageModel(LocalPlatformContext.current, url, source),
            null,
            Modifier.fillMaxSize().mediaCorrection(),
            onError = { failed = true },
            contentScale = ContentScale.Crop,
        )
    }
}

@Composable
private fun DetailArtwork(art: DetailArt, identity: DetailIdentity, wide: Boolean, blurred: Boolean) {
    when (art) {
        is DetailArt.Cover -> {
            val view = stringResource(CoreRes.string.series_cover_view)
            val shape = MaterialTheme.shapes.medium
            val open = art.onOpen.takeUnless { blurred }
            val opens = if (open == null) Modifier else Modifier.clip(shape).clickable(role = Role.Button, onClick = open).semantics { contentDescription = view }
            Thumbnail(
                art.candidates,
                art.type,
                Modifier.width(artWidth(art.shape, wide)).then(opens).testTag("detail-cover"),
                shape = shape,
                aspect = art.shape.aspect,
                itemSource = identity.source,
                decorative = true,
                pinned = art.pinned,
                blurred = blurred,
                typeBadge = false,
            )
        }

        // why: an initial or a face would name a blurred creator, and a mosaic shows its covers, so a blurred page draws neither
        is DetailArt.Portrait -> Avatar(if (blurred) "" else identity.title, art.imageUrl.takeUnless { blurred }, Sizes.avatarLarge, art.source ?: identity.source)

        is DetailArt.Collage -> Box(Modifier.width(artWidth(CardShape.LANDSCAPE, wide)).aspectRatio(CardShape.LANDSCAPE.aspect).clip(MaterialTheme.shapes.large)) {
            val thumbnails = if (blurred) emptyList() else art.thumbnails
            Mosaic(thumbnails, Icons.AutoMirrored.Filled.PlaylistPlay, Modifier.matchParentSize(), thumbnails.map { identity.source })
        }
    }
}

private fun artWidth(shape: CardShape, wide: Boolean): Dp = when (shape) {
    CardShape.LANDSCAPE -> if (wide) 240.dp else 144.dp
    CardShape.PORTRAIT, CardShape.SQUARE -> if (wide) 144.dp else 104.dp
}

/** The names a header has room for; About lists every one. */
private const val HEADER_CREATORS = 3

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DetailNames(identity: DetailIdentity, blurred: Boolean, modifier: Modifier = Modifier) = Column(modifier) {
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    Text(if (blurred) identity.title.masked() else identity.title, Modifier.semantics { heading() }.testTag("detail-title"), style = MaterialTheme.typography.headlineSmall)
    val creators = if (blurred) emptyList() else identity.creators.take(HEADER_CREATORS)
    if (creators.isNotEmpty()) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.md), itemVerticalAlignment = Alignment.CenterVertically) {
            creators.forEach { c ->
                val open = c.onOpen
                if (open == null) Text(c.name, style = MaterialTheme.typography.bodyMedium) else TextButton(open, contentPadding = PaddingValues(0.dp)) { Text(c.name) }
            }
        }
    }
    val facts = listOfNotNull(
        identity.type?.let { stringResource(typeLabel(it)) },
        identity.year?.toString().takeUnless { blurred },
        identity.status.takeUnless { blurred }?.let { stringResource(it.label) },
        identity.summary.takeUnless { blurred },
    )
    if (facts.isNotEmpty()) Text(facts.joinToString(" · "), style = MaterialTheme.typography.bodyMedium, color = quiet)
    identity.sourceName.takeUnless { blurred }?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = quiet) }
}

@Composable
private fun ButtonContent(icon: ImageVector, label: String) {
    Icon(icon, null, Modifier.size(ButtonDefaults.IconSize))
    Spacer(Modifier.width(ButtonDefaults.IconSpacing))
    Text(label)
}

private fun verb(step: DetailStep, type: ContentType?): StringResource = when (step) {
    DetailStep.OPEN -> if (type?.readable == true) CoreRes.string.detail_read else CoreRes.string.player_play

    DetailStep.START -> when {
        type?.readable == true -> CoreRes.string.detail_start_reading
        type?.squareArt == true -> CoreRes.string.detail_start_listening
        else -> CoreRes.string.detail_start_watching
    }

    DetailStep.CONTINUE -> when {
        type?.readable == true -> CoreRes.string.detail_continue_reading
        type?.squareArt == true -> CoreRes.string.detail_continue_listening
        else -> CoreRes.string.detail_continue_watching
    }

    DetailStep.AGAIN -> when {
        type?.readable == true -> CoreRes.string.detail_read_again
        type?.squareArt == true -> CoreRes.string.detail_listen_again
        else -> CoreRes.string.detail_watch_again
    }
}

@Composable
private fun DetailPrimaryAction(primary: DetailPrimary, wide: Boolean, blurred: Boolean) = Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
    // why: a compact header's one main action spans it; from medium that would be a bar across the page
    val button = (if (wide) Modifier else Modifier.fillMaxWidth()).testTag("detail-primary")
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    when (primary) {
        is DetailPrimary.Ready -> {
            val label = listOfNotNull(primary.label ?: stringResource(verb(primary.step, primary.type)), primary.target.takeUnless { blurred }).joinToString(" · ")
            Button(primary.onClick, button) { ButtonContent(if (primary.type?.readable == true) Icons.AutoMirrored.Filled.MenuBook else Icons.Default.PlayArrow, label) }
            primary.resume.takeUnless { blurred }?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = quiet) }
        }

        // why: the page's own loading bar moves; the button only holds its place
        DetailPrimary.Loading -> Button({}, button, enabled = false) { Text(stringResource(CoreRes.string.a11y_sr_loading)) }

        is DetailPrimary.Failed -> {
            primary.message.takeUnless { blurred }?.let {
                Text(it, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
            }
            Button(primary.onRetry, button) { ButtonContent(Icons.Default.Refresh, stringResource(CoreRes.string.error_try_again)) }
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

/** The most labelled buttons beside the primary one, Save and Follow included. */
private const val WIDE_LABELS = 3
private const val NARROW_LABELS = 2

/**
 * Everything in [actions] but the primary one, as [DetailHeader] lays them out; [wide] is a surface of medium width or more. A page of several
 * objects (a media link) draws it alone for the one that shows.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DetailActionRow(actions: DetailActions, wide: Boolean, modifier: Modifier = Modifier) {
    val save = actions.save
    val follow = actions.follow
    val bell = follow?.bell?.takeIf { follow.followed }
    // why: three labelled buttons wrap a narrow header to one per line, so the least used of them move to the overflow
    val room = (if (wide) WIDE_LABELS else NARROW_LABELS) - listOfNotNull(save, follow).size
    val inline = actions.secondary.take(room)
    val overflow = actions.secondary.drop(room) + actions.overflow
    if (save == null && follow == null && inline.isEmpty() && overflow.isEmpty()) return
    FlowRow(modifier.testTag("detail-actions"), horizontalArrangement = Arrangement.spacedBy(Spacing.sm), itemVerticalAlignment = Alignment.CenterVertically) {
        save?.let {
            FilledTonalButton(it.onClick, Modifier.testTag("detail-save"), enabled = it.enabled) {
                ButtonContent(if (it.status == null) Icons.Default.LibraryAdd else Icons.Default.LibraryAddCheck, it.status ?: stringResource(CoreRes.string.detail_save))
            }
        }
        follow?.let {
            OutlinedToggleButton(it.followed, it.onChange, Modifier.testTag("detail-follow"), enabled = it.enabled) {
                ButtonContent(if (it.followed) Icons.Default.Check else Icons.Default.Add, stringResource(if (it.followed) CoreRes.string.detail_following else CoreRes.string.detail_follow))
            }
        }
        inline.forEach { OutlinedButton(it.onClick, Modifier.testTag("detail-secondary"), enabled = it.enabled) { ButtonContent(it.icon, it.label) } }
        // why: the icon buttons wrap together, so a narrow pane never leaves the overflow alone on its own line
        if (bell != null || overflow.isNotEmpty()) {
            Row {
                bell?.let { NotifyBellAction(it.mode, it.onMode, it.inInbox, it.onInbox) }
                if (overflow.isNotEmpty()) DetailOverflow(overflow)
            }
        }
    }
}

@Composable
private fun DetailOverflow(actions: List<DetailAction>) = OverflowAction { close ->
    actions.forEach { a ->
        OverflowItem(a.label, a.icon, a.enabled) {
            close()
            a.onClick()
        }
    }
}

@Composable
private fun DetailProgressSummary(progress: DetailProgress) {
    val term = progress.term
    val total = progress.knownTotal
    val counted = when {
        term == null -> null
        total != null -> stringResource(CoreRes.string.detail_progress_of, progress.finished, entryCountText(term, total))
        progress.finished > 0 -> stringResource(CoreRes.string.detail_progress_finished, entryCountText(term, progress.finished))
        else -> null
    }
    val words = listOfNotNull(counted, progress.location?.takeIf { it.isNotBlank() }).joinToString(" · ")
    val fraction = progress.fraction
    if (words.isEmpty() && fraction == null) return
    Column(Modifier.widthIn(max = Sizes.textMax).testTag("detail-progress"), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        if (words.isNotEmpty()) Text(words, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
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

@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package io.gitlab.marcosfariasdev.tyba.sharedui.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.extensionapi.Chapter
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.PlayerRes
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.comments_load
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_details_collapsed
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_details_expanded
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_details_hide
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_details_show
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_read_by
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_through
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_views
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.ListEnd
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ChannelTarget
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.channelLabel
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.NowPlaying
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.rated
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ConfirmDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.IconAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Sizes
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SubscribeDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Terms
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TitleLanguageActions
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TitleWithAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TranslateAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.atLeastExpanded
import io.gitlab.marcosfariasdev.tyba.sharedui.core.atLeastMedium
import io.gitlab.marcosfariasdev.tyba.sharedui.core.compactCount
import io.gitlab.marcosfariasdev.tyba.sharedui.core.creatorLink
import io.gitlab.marcosfariasdev.tyba.sharedui.core.paneSizeClass
import io.gitlab.marcosfariasdev.tyba.sharedui.core.reduceMotion
import io.gitlab.marcosfariasdev.tyba.sharedui.core.relativeTime
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberBranded
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberSeriesTitle
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberTitleLanguage
import io.gitlab.marcosfariasdev.tyba.sharedui.core.sectionName
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailAboutContent
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailModel
import io.gitlab.marcosfariasdev.tyba.sharedui.itemdialogs.ChannelListScreen
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.channel_open
import io.gitlab.marcosfariasdev.tyba.uicore.resources.channel_subscribe
import io.gitlab.marcosfariasdev.tyba.uicore.resources.channel_unsubscribe
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_open
import io.gitlab.marcosfariasdev.tyba.uicore.resources.subs_unsub_body
import io.gitlab.marcosfariasdev.tyba.uicore.resources.subs_unsub_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.subs_unsubscribe
import org.jetbrains.compose.resources.stringResource

/**
 * Under the video (docs/player.md): the title, one line that says where the item is from and leads there, the actions, the About and the comments.
 * On a wide page the actions are beside the title. The About is a card with the start of the description; on a phone it opens from the title's arrow.
 * It starts closed while the item has comments below, open when it has none (the source offers none or a switch turned them off).
 *
 * Comments sit in the page's own scroll ([page]), which loads their pages. A page without room for the panel beside it passes [onComments]: a card
 * then opens them and takes [commentsFocus], and [next] draws what plays next under it, given how far the page's content is from its edge.
 */
@Composable
fun VideoDetails(
    n: NowPlaying,
    comments: CommentsUi,
    channel: PlayerChannel,
    onSeek: (Long) -> Unit,
    onUseChapters: (String, String, List<Chapter>) -> Unit,
    onStopChapters: () -> Unit,
    page: ScrollState,
    modifier: Modifier = Modifier,
    titleLanguages: TitleLanguageActions? = null,
    kept: List<String> = emptyList(),
    onComments: (() -> Unit)? = null,
    commentsFocus: FocusRequester? = null,
    next: @Composable (inset: Dp) -> Unit = {},
) = BoxWithConstraints(modifier.fillMaxWidth(), Alignment.TopCenter) {
    val width = paneSizeClass(maxWidth)
    val compact = !width.atLeastMedium
    val inset = if (compact) Spacing.lg else Spacing.xl
    // why: the user's pick wins; until then the details open by themselves only once the item is known to have no comments below
    var picked by remember(n.item) { mutableStateOf<Boolean?>(null) }
    val expanded = picked ?: (comments.belowOff != null)
    val d = n.detail
    val titleLanguage = rememberTitleLanguage(titleLanguages, n.item.source, n.item.itemId, d?.item, d, kept)
    val ai = rememberPlayingTexts(n, titleLanguage)
    val text = ai.over(titleLanguage.text, rememberBranded(n.item).title)
    val about = playerDetail(n, onSeek, text)
    val aboutShown = showsAbout(n)
    // why: a button in the line, or in the title's row, needs its own room; a line of text alone sits close to the title, as text does
    val translates = ai.offers(titleLanguage)
    val loose = followShown(n, channel) || translates
    val arrowShown = compact && aboutShown
    val head = @Composable { m: Modifier ->
        Column(m) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val style = if (compact) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold)
                TitleWithAction(style, if (translates) ({ TranslateAction(ai, titleLanguage) }) else null, Modifier.weight(1f, fill = compact)) { m ->
                    Text(playingTitle(n, text), m.semantics { heading() }, style = style)
                }
                if (arrowShown) AboutArrow(expanded, if (loose) Modifier else Modifier.tightened()) { picked = !expanded }
            }
            // why: the tightened line reaches into the title's row, so it ends before the arrow there
            SourceLine(n, channel, compact, if (loose) Modifier else Modifier.padding(end = if (arrowShown) Sizes.touchTarget else 0.dp).tightened())
            val muted = MaterialTheme.colorScheme.onSurfaceVariant
            partLabel(n)?.let { Text("$it · ${n.part?.title.orEmpty()}", style = MaterialTheme.typography.bodyMedium, color = muted) }
            n.relay?.let { Text(stringResource(PlayerRes.string.player_through, it.deviceName), Modifier.testTag("player-through"), style = MaterialTheme.typography.bodyMedium, color = muted) }
            // why: docs/library.md, who reads an audiobook sits next to its author
            n.narrators.takeIf { it.isNotEmpty() }?.let { names ->
                Text(stringResource(PlayerRes.string.player_read_by, names.joinToString(", ")), Modifier.testTag("details-narrators"), style = MaterialTheme.typography.bodyMedium, color = muted)
            }
        }
    }
    Column(Modifier.widthIn(max = Sizes.playerColumnMax).fillMaxWidth().padding(top = if (loose && compact) Spacing.sm else Spacing.lg, bottom = Spacing.lg)) {
        Column(Modifier.padding(horizontal = inset)) {
            if (width.atLeastExpanded) {
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.lg)) {
                    head(Modifier.weight(1f))
                    PlayerActions(n, compact = false)
                }
            } else {
                head(Modifier)
                PlayerActions(n, compact = false, Modifier.padding(top = if (loose) Spacing.sm else Spacing.md))
            }
            if (aboutShown) AboutCard(about, loading = d == null && n.error == null, expanded, preview = !compact) { picked = !expanded }
            // why: docs/player.md, the comments' place shows from the start with a loading indicator, and goes only once the item is known to have none below
            if (comments.below != null || comments.belowPending) {
                if (onComments != null) CommentsCard(comments, rememberCommentLanguage(n), onComments, Modifier.padding(top = Spacing.lg).then(if (commentsFocus != null) Modifier.focusRequester(commentsFocus) else Modifier)) else PageComments(n, comments, onSeek, onUseChapters, onStopChapters, page, Modifier.padding(top = Spacing.sm))
            }
        }
        next(inset)
    }
}

@Composable
private fun AboutArrow(expanded: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val state = stringResource(if (expanded) PlayerRes.string.player_details_expanded else PlayerRes.string.player_details_collapsed)
    IconAction(
        if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
        stringResource(if (expanded) PlayerRes.string.player_details_hide else PlayerRes.string.player_details_show),
        onClick,
        modifier.testTag("details-expand").semantics { stateDescription = state },
    )
}

/** The About: with [preview] a card that is always there, with the start of the description until it is [expanded]; without, only while [expanded]. */
@Composable
private fun AboutCard(about: DetailModel, loading: Boolean, expanded: Boolean, preview: Boolean, onToggle: () -> Unit) {
    val reduce = reduceMotion()
    val description = about.about?.synopsis?.text
    val start = remember(description) { description?.lineSequence()?.filter { it.isNotBlank() }?.joinToString("\n") }
    val whole = @Composable {
        AnimatedVisibility(
            expanded,
            enter = if (reduce) EnterTransition.None else fadeIn() + expandVertically(),
            exit = if (reduce) ExitTransition.None else shrinkVertically() + fadeOut(),
        ) {
            Box(Modifier.fillMaxWidth().testTag("details-description")) {
                if (loading) DetailsLoading() else DetailAboutContent(about, titled = false, Modifier.padding(start = Spacing.lg, end = Spacing.lg, top = Spacing.sm))
            }
        }
    }
    if (!preview) {
        Surface(Modifier.padding(top = if (expanded) Spacing.md else 0.dp), shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainer) { whole() }
        return
    }
    Surface(Modifier.padding(top = Spacing.md).fillMaxWidth().testTag("details-about"), shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainer) {
        // why: the whole closed card opens for a pointer, and the button is what a keyboard and a screen reader find
        val open by rememberUpdatedState(onToggle)
        Column(if (expanded) Modifier else Modifier.pointerHoverIcon(PointerIcon.Hand).pointerInput(Unit) { detectTapGestures { open() } }) {
            val previewed = !expanded && (loading || !start.isNullOrEmpty())
            if (previewed) {
                // why: a blank line holds the place of the description while the details load
                Text(start.orEmpty(), Modifier.padding(start = Spacing.lg, end = Spacing.lg, top = TARGET_OVER_TEXT), style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            whole()
            val state = stringResource(if (expanded) PlayerRes.string.player_details_expanded else PlayerRes.string.player_details_collapsed)
            TextButton(onToggle, Modifier.padding(horizontal = Spacing.xs).then(if (previewed) Modifier.padding(bottom = TARGET_OVER_TEXT).tightened() else Modifier).testTag("details-expand").semantics { stateDescription = state }, contentPadding = PaddingValues(horizontal = Spacing.md)) {
                Text(stringResource(if (expanded) PlayerRes.string.player_details_hide else PlayerRes.string.player_details_show))
            }
        }
    }
}

/** Whether the item has a channel to follow. While the subscriptions load it has none to show, so an already-followed channel never flashes Follow. */
private fun followShown(n: NowPlaying, channel: PlayerChannel): Boolean = n.item.creatorName != null && (channel.targets.size > 1 || (channel.targets.size == 1 && channel.subscriptions != null))

/** How far a line of text that is a control reaches over the text around it, which is none: it is drawn as a line and touched as a button. */
private val TARGET_OVER_TEXT = 10.dp

/** Takes [TARGET_OVER_TEXT] less room above and below than it is touched in. */
internal fun Modifier.tightened() = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    val over = TARGET_OVER_TEXT.roundToPx()
    layout(placeable.width, (placeable.height - over * 2).coerceAtLeast(0)) { placeable.place(0, -over) }
}

/**
 * Where the item is from, in one line that opens it (docs/ui.md): an episode's work, section and date, anything else's channel, views and date; then Follow or
 * Unfollow. An item with several channels opens their list. A [compact] page leaves an episode's date to the About.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SourceLine(n: NowPlaying, channel: PlayerChannel, compact: Boolean, modifier: Modifier = Modifier) {
    // why: a multi-channel item opens the channel list instead of jumping to the primary (docs/library.md)
    var channelsDialog by remember(n.item) { mutableStateOf<List<ChannelTarget>?>(null) }
    var confirmUnsub by remember(n.item) { mutableStateOf(false) }
    val targets = channel.targets
    val primary = targets.singleOrNull()
    val entry = n.entryRef ?: n.item.entry
    val name = n.item.creatorName
    val series = rememberSeriesTitle(n.rated(), entry)
    val published = n.detail?.item?.publishedAtMillis?.let { relativeTime(it) }
    val line = if (entry != null) {
        listOfNotNull(series, entry.section?.let { sectionName(Terms.of(n.item.type).section, it) }, published.takeIf { !compact })
    } else {
        listOfNotNull(
            name?.let { targets.map { t -> t.creator }.channelLabel().ifEmpty { it } },
            n.detail?.views?.let { stringResource(PlayerRes.string.player_views, compactCount(it)) },
            published,
        )
    }.joinToString(" · ")
    val open = if (entry == null && targets.size > 1) ({ channelsDialog = targets }) else creatorLink(n.item.copy(entry = entry)).takeIf { entry != null || name != null }
    val isSubscribed = primary != null && channel.subscriptions.orEmpty().any { it.source == primary.source && it.creatorId == primary.creator.id }
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(Spacing.md), itemVerticalAlignment = Alignment.CenterVertically) {
        if (line.isNotEmpty()) {
            val link = if (open == null) {
                Modifier.padding(vertical = Spacing.xs)
            } else {
                val label = stringResource(if (entry == null) CoreRes.string.channel_open else CoreRes.string.series_open)
                Modifier.clip(MaterialTheme.shapes.small).clickable(onClickLabel = label, role = Role.Button, onClick = open).heightIn(min = Sizes.touchTarget).wrapContentHeight()
            }
            Text(
                line,
                Modifier.testTag("details-channel").then(link),
                style = MaterialTheme.typography.labelLarge,
                color = if (open == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (followShown(n, channel)) {
            when {
                targets.size > 1 -> FilledTonalButton({ channelsDialog = targets }) { Text(stringResource(CoreRes.string.channel_subscribe)) }
                primary == null -> Unit
                isSubscribed -> OutlinedButton({ confirmUnsub = true }) { Text(stringResource(CoreRes.string.channel_unsubscribe)) }
                else -> FilledTonalButton({ channel.onSubscribing(primary) }) { Text(stringResource(CoreRes.string.channel_subscribe)) }
            }
        }
    }
    channel.subscribing?.let { t -> SubscribeDialog(channel.groups, t.source, t.creator, onDismiss = { channel.onSubscribing(null) }) { ids, names -> channel.onSubscribe(t, ids, names) } }
    if (confirmUnsub) {
        primary?.let { one ->
            ConfirmDialog(
                title = stringResource(CoreRes.string.subs_unsub_title),
                text = stringResource(CoreRes.string.subs_unsub_body, one.creator.name),
                confirmLabel = stringResource(CoreRes.string.subs_unsubscribe),
                destructive = true,
                onConfirm = { channel.onUnsubscribe(one) },
                onDismiss = { confirmUnsub = false },
            )
        }
    }
    channelsDialog?.let { ChannelListScreen(it, onDismiss = { channelsDialog = null }) }
}

/** The comments with their heading, in the scroll of [page]; with autoload off a button holds their place until it is pressed. */
@Composable
fun PageComments(
    n: NowPlaying,
    comments: CommentsUi,
    onSeek: (Long) -> Unit,
    onUseChapters: (String, String, List<Chapter>) -> Unit,
    onStopChapters: () -> Unit,
    page: ScrollState,
    modifier: Modifier = Modifier,
) = Column(modifier.fillMaxWidth().testTag("details-comments")) {
    val host = LocalPlayerActions.current
    val below = comments.below
    if (below == null) {
        CommentsHeading(comments.order, null)
        DetailsLoading()
        return@Column
    }
    val end by below.end.collectAsStateWithLifecycle()
    val loaded by below.loaded.collectAsStateWithLifecycle()
    val waiting = loaded == 0 && end == ListEnd.BUTTON
    CommentsHeading(comments.order, comments.onOrder.takeIf { !waiting })
    if (waiting) {
        Box(Modifier.fillMaxWidth().padding(Spacing.lg), contentAlignment = Alignment.Center) {
            FilledTonalButton(below::loadMore, Modifier.testTag("comments-load")) { Text(stringResource(PlayerRes.string.comments_load)) }
        }
    } else {
        CommentsBelow(
            below, n.item, onSeek, page, remember(host) { CommentLinks(host.links, host.menu, host.open) }, order = comments.order, offered = comments.offered,
            chapters = n.commentChapters, onUseChapters = { c, list -> onUseChapters(c.id, c.author?.name.orEmpty(), list) }, onStopChapters = onStopChapters,
            language = rememberCommentLanguage(n),
        )
    }
}

@Composable
private fun DetailsLoading() {
    Box(Modifier.fillMaxWidth().padding(Spacing.lg).testTag("details-loading"), contentAlignment = Alignment.Center) { LoadingIndicator() }
}

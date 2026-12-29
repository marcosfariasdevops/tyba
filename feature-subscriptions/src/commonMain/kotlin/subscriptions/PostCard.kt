package io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import io.gitlab.marcosfariasdev.tyba.extensionapi.Post
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.SubscriptionsRes
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.channel_poll_votes
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.channel_post_comments
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.channel_post_image
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.channel_post_show_more
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentVisibility
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.LinkContext
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.CardShape
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.channelLabel
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Avatar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ChannelRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemMenuEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LinkEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LinkedText
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalShell
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MaskedArt
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MaskedText
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MediaItemUi
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MediaRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MembersOnlyBadge
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SfwCover
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Sizes
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SkeletonBlock
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SkeletonLines
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ThumbnailSkeleton
import io.gitlab.marcosfariasdev.tyba.sharedui.core.compactCount
import io.gitlab.marcosfariasdev.tyba.sharedui.core.localized
import io.gitlab.marcosfariasdev.tyba.sharedui.core.mediaCorrection
import io.gitlab.marcosfariasdev.tyba.sharedui.core.membersOnlyOutline
import io.gitlab.marcosfariasdev.tyba.sharedui.core.openWeb
import io.gitlab.marcosfariasdev.tyba.sharedui.core.relativeTime
import io.gitlab.marcosfariasdev.tyba.sharedui.core.sourceImageModel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.text
import io.gitlab.marcosfariasdev.tyba.sharedui.itemdialogs.ChannelListScreen
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.channel_post_likes
import org.jetbrains.compose.resources.stringResource

/** Measures like [PostCard]: the avatar header, three text lines and a 16:9 media block. */
@Composable
fun PostCardSkeleton(modifier: Modifier = Modifier) {
    val type = MaterialTheme.typography
    OutlinedCard(modifier.testTag("post-card-skeleton").fillMaxWidth().clearAndSetSemantics {}) {
        Column(Modifier.padding(Spacing.md), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SkeletonBlock(Modifier.size(Sizes.avatar), CircleShape)
                SkeletonLines(type.titleSmall, Modifier.weight(1f).padding(horizontal = Spacing.md), 0.6f)
                SkeletonBlock(Modifier.size(width = 40.dp, height = 16.dp))
            }
            SkeletonLines(type.bodyMedium, Modifier, 1f, 0.9f, 0.6f)
            ThumbnailSkeleton(Modifier.fillMaxWidth(), MaterialTheme.shapes.medium, CardShape.LANDSCAPE.aspect)
        }
    }
}

/**
 * A read-only community post; the card opens the post's page in the browser. Its video's menu does what [menu] says, its text's links go
 * through [links], and [onPlay] plays the video or a linked one. [creatorId] is the channel the content gate goes by.
 */
@Composable
fun PostCard(post: Post, source: String, menu: ItemMenuEvents, links: LinkEvents, onPlay: (PlayItem) -> Unit, modifier: Modifier = Modifier, creatorId: String? = post.creator?.id) {
    // why: a post carries no rating of its own, so it follows the attached video's rating, or else the source's default
    val visibility = LocalContentGate.current.visibility(source, post.video?.contentRating, creatorId)
    if (visibility == ContentVisibility.HIDE) return
    val blurred = visibility == ContentVisibility.BLUR
    val uri = LocalUriHandler.current
    val shell = LocalShell.current
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    // why: a post can credit several channels; the row opens the list when it does (docs/library.md)
    val channels = post.creators.ifEmpty { listOfNotNull(post.creator) }
    var channelsOpen by remember(post.id) { mutableStateOf(false) }
    // why: the post's video may have linked copies on other sources, whose channels the list loads; with one channel it opens that channel's page
    val openChannels: () -> Unit = {
        if (channels.size > 1 || post.video != null) {
            channelsOpen = true
        } else {
            channels.firstOrNull()?.let { c -> shell.nav.openChannel(ChannelRoute(source, c.id, c.name, c.avatar)) }
        }
    }
    OutlinedCard({ uri.openWeb(post.url) }, modifier.fillMaxWidth().membersOnlyOutline(post.membersOnly, CardDefaults.outlinedShape)) {
        Column(Modifier.padding(Spacing.md), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val name = post.creator?.name.orEmpty()
                Row(Modifier.weight(1f).clickable(enabled = channels.isNotEmpty(), onClick = openChannels), verticalAlignment = Alignment.CenterVertically) {
                    // why: an initial or a face would name a blurred creator
                    Avatar(if (blurred) "" else name, post.creator?.avatar.takeUnless { blurred }, Sizes.avatar, source = source)
                    MaskedText(channels.channelLabel().ifEmpty { name }, blurred, Modifier.padding(horizontal = Spacing.md), style = MaterialTheme.typography.titleSmall, maxLines = 1)
                }
                post.publishedAtMillis?.let { Text(relativeTime(it), style = MaterialTheme.typography.bodySmall, color = muted) }
                if (post.membersOnly) Box(Modifier.padding(start = Spacing.sm)) { MembersOnlyBadge() }
            }
            if (channelsOpen) ChannelListScreen(source, post.video?.id, channels, blurred, onDismiss = { channelsOpen = false })
            if (post.text.isNotBlank() && blurred) {
                // why: without its links, whose own words and menus would name what is masked
                MaskedText(post.text, blurred = true, style = MaterialTheme.typography.bodyMedium, maxLines = 6)
            } else if (post.text.isNotBlank()) {
                var expanded by remember(post.id) { mutableStateOf(false) }
                var overflow by remember(post.id) { mutableStateOf(false) }
                LinkedText(
                    post.text,
                    LinkContext(source),
                    links,
                    menu,
                    onPlay,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = if (expanded) Int.MAX_VALUE else 6,
                    overflow = TextOverflow.Ellipsis,
                    onTextLayout = { if (!expanded) overflow = it.hasVisualOverflow },
                )
                if (overflow && !expanded) TextButton({ expanded = true }) { Text(stringResource(SubscriptionsRes.string.channel_post_show_more)) }
            }
            when (post.images.size) {
                0 -> {}

                1 -> PostImage(post.images[0], source, blurred, whole = false, Modifier.fillMaxWidth().aspectRatio(16f / 9f))

                else -> Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    post.images.forEach { PostImage(it, source, blurred, whole = true, Modifier.height(200.dp)) }
                }
            }
            post.video?.let { v ->
                val play = v.toPlayItem(source)
                // why: a post's video shows no watched mark or progress, as it never has
                MediaRow(MediaItemUi(play), menu, { onPlay(play) })
            }
            post.poll?.let { poll ->
                poll.choices.forEach { c ->
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            MaskedText(c.text, blurred, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                            c.votePercent?.let { Text(localized("%.0f%%", it), style = MaterialTheme.typography.bodySmall, color = muted) }
                        }
                        c.votePercent?.let { LinearProgressIndicator({ (it / 100).toFloat().coerceIn(0f, 1f) }, Modifier.fillMaxWidth()) }
                    }
                }
                poll.totalVotes?.let { Text(stringResource(SubscriptionsRes.string.channel_poll_votes, compactCount(it)), style = MaterialTheme.typography.bodySmall, color = muted) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md), verticalAlignment = Alignment.CenterVertically) {
                post.likes?.let { Stat(Icons.Outlined.ThumbUp, stringResource(CoreRes.string.channel_post_likes, compactCount(it)), compactCount(it)) }
                post.comments?.let { Stat(Icons.Outlined.ChatBubbleOutline, stringResource(SubscriptionsRes.string.channel_post_comments, compactCount(it)), compactCount(it)) }
            }
        }
    }
}

/** A picture of a post in the frame [modifier] gives: cropped to it, or [whole], in a frame as wide as the picture then is. [blurred] by the content gate, only its masked copy is drawn. */
@Composable
private fun PostImage(url: String, source: String, blurred: Boolean, whole: Boolean, modifier: Modifier) {
    val art = sourceImageModel(LocalPlatformContext.current, url, source)
    val description = stringResource(SubscriptionsRes.string.channel_post_image)
    val shape = MaterialTheme.shapes.medium
    if (blurred) {
        Box(modifier.testTag("post-image").clip(shape)) {
            MaskedArt(art, (if (whole) Modifier.fillMaxHeight() else Modifier.fillMaxSize()).mediaCorrection(), description, sized = whole)
            SfwCover()
        }
    } else {
        AsyncImage(art, description, modifier.testTag("post-image").clip(shape).mediaCorrection(), contentScale = if (whole) ContentScale.Fit else ContentScale.Crop)
    }
}

@Composable
private fun Stat(icon: androidx.compose.ui.graphics.vector.ImageVector, description: String, text: String) {
    Row(Modifier.clearAndSetSemantics { contentDescription = description }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        Icon(icon, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

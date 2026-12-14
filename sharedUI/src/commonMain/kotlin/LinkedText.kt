package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import io.gitlab.marcosfariasdev.tyba.extensionapi.UrlKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.errorText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.sourceKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.LinkClaim
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.LinkContext
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.LinkResolution
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.linkDomain
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.URL_PATTERN
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.timestampsIn
import io.gitlab.marcosfariasdev.tyba.sharedui.BrowseResultsRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.ChannelRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemMenuEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LinkEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LinkTrustUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.player.LocalPlayerUi
import io.gitlab.marcosfariasdev.tyba.sharedui.remoteplaylist.RemotePlaylistRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.channel_show_less
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.channel_show_more
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.common_cancel
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_open_in_browser
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.link_copied
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.link_copy
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.link_dont_ask
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.link_open
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.link_open_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.link_open_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.link_play
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.link_playlist
import io.gitlab.marcosfariasdev.tyba.sharedui.series.SeriesRoute
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** A tappable span of free text: a web link, a timestamp in the current item, or a `@handle` mention. */
internal sealed interface TextLink {
    val start: Int
    val end: Int
}

internal data class UrlLink(override val start: Int, override val end: Int, val url: String) : TextLink
internal data class TimeLink(override val start: Int, override val end: Int, val seconds: Long) : TextLink
internal data class HandleLink(override val start: Int, override val end: Int, val handle: String) : TextLink

private const val TRAILING = ".,;:!?'\"*"
private const val HANDLE_OPENERS = "([{<'\"«“‘"
private val HANDLE_PATTERN = Regex("""@[\p{L}\p{N}_][\p{L}\p{N}._-]{0,63}""")

/** The `http(s)://` and bare `www.` links in [text], trailing punctuation left out, `@handle` mentions outside them, and with [timestamps] the `m:ss` / `h:mm:ss` outside URLs. */
internal fun findLinks(text: String, timestamps: Boolean): List<TextLink> {
    val urls = URL_PATTERN.findAll(text).mapNotNull { m ->
        val raw = trimUrl(m.value)
        if (raw.length <= "www.".length || raw.equals("http://", true) || raw.equals("https://", true)) return@mapNotNull null
        val url = if (raw.startsWith("www.", ignoreCase = true)) "https://$raw" else raw
        UrlLink(m.range.first, m.range.first + raw.length, url)
    }.toList()
    val times = if (timestamps) timestampsIn(text).map { TimeLink(it.start, it.end, it.seconds) } else emptyList()
    val occupied = urls + times
    val handles = HANDLE_PATTERN.findAll(text).mapNotNull { m ->
        val start = m.range.first
        if (start > 0) {
            val prev = text[start - 1]
            if (!prev.isWhitespace() && prev !in HANDLE_OPENERS) return@mapNotNull null
        }
        val raw = m.value.trimEnd('.', '-')
        if (raw.length < 2) return@mapNotNull null
        val end = start + raw.length
        if (text.getOrNull(end) == '@') return@mapNotNull null
        if (occupied.any { o -> start < o.end && end > o.start }) return@mapNotNull null
        HandleLink(start, end, raw)
    }.toList()
    return (occupied + handles).sortedBy { it.start }
}

private fun trimUrl(s: String): String {
    var u = s
    while (u.isNotEmpty()) {
        val last = u.last()
        u = when {
            last in TRAILING -> u.dropLast(1)
            last == ')' && u.count { it == '(' } < u.count { it == ')' } -> u.dropLast(1)
            last == ']' && u.count { it == '[' } < u.count { it == ']' } -> u.dropLast(1)
            else -> return u
        }
    }
    return u
}

private const val SPINNER = "link-spinner"

/**
 * [text] with its links tappable (ADR 0003): a link an extension claims opens in the app (a video: the item menu at the tap, with Play on top),
 * others open in the browser after a confirmation, unless their domain is trusted. With [onSeek], timestamps seek [current],
 * and so does a link to [current] that carries a time. [context] decides which extension wins a link several claim.
 */
@Composable
internal fun LinkedText(
    text: String,
    context: LinkContext,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    color: Color = Color.Unspecified,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
    current: PlayItem? = null,
    onSeek: ((Long) -> Unit)? = null,
    onTextLayout: (TextLayoutResult) -> Unit = {},
) {
    val player = LocalPlayerUi.current
    LinkedText(text, context, rememberLinkEvents(), rememberItemMenuEvents(), player::open, modifier, style, color, maxLines, overflow, current, onSeek, onTextLayout)
}

/** The link events over the app's link resolver and trusted domains, for the forms that take no [LinkEvents] from a ViewModel. */
@Composable
internal fun rememberLinkEvents(): LinkEvents {
    val player = LocalPlayerUi.current
    return remember(player) { LinkTrustUseCase(player.links, player.library.gatekeeper).events() }
}

/**
 * [LinkedText] whose links resolve and open through [links] (a ViewModel's `LinkTrustUseCase.events`); a claimed video's menu does what [menu]
 * says, and its Play hands it to [onPlay].
 */
@Composable
// why: the modifier goes to the Text, so callers and tests address the text itself; the Box only anchors the link chooser menu
@Suppress("ModifierNotUsedAtRoot")
internal fun LinkedText(
    text: String,
    context: LinkContext,
    links: LinkEvents,
    menu: ItemMenuEvents,
    onPlay: (PlayItem) -> Unit,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    color: Color = Color.Unspecified,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
    current: PlayItem? = null,
    onSeek: ((Long) -> Unit)? = null,
    onTextLayout: (TextLayoutResult) -> Unit = {},
) {
    val shell = LocalShell.current
    val notices = LocalNotices.current
    val uri = LocalUriHandler.current
    val scope = rememberCoroutineScope()
    val found = remember(text, onSeek != null) { findLinks(text, timestamps = onSeek != null) }
    var resolving by remember { mutableStateOf<String?>(null) }
    var confirming by remember { mutableStateOf<String?>(null) }
    var menuItem by remember { mutableStateOf<PlayItem?>(null) }
    var menuOpen by remember { mutableStateOf(false) }
    var tap by remember { mutableStateOf(Offset.Zero) }
    var menuAt by remember { mutableStateOf(Offset.Zero) }
    val browser = stringResource(Res.string.feed_open_in_browser)
    val playlistFallback = stringResource(Res.string.link_playlist)

    fun openOutside(url: String) = uri.openWeb(url)

    suspend fun openClaim(claim: LinkClaim, url: String) {
        val t = claim.target
        when (t.kind) {
            UrlKind.ITEM -> {
                val time = t.timeSeconds
                if (onSeek != null && current != null && time != null && claim.source == current.source && t.id == current.itemId) {
                    onSeek((time * 1000).toLong())
                    return
                }
                val item = links.item(claim)
                menuItem = item
                menuAt = tap
                menuOpen = true
            }

            UrlKind.CREATOR -> shell.nav.openChannel(ChannelRoute(claim.source, t.id))

            UrlKind.PLAYLIST -> {
                val ref = links.playlist(claim, url)
                shell.nav.openPlaylist(
                    RemotePlaylistRoute(
                        claim.source,
                        t.id,
                        ref?.title?.ifBlank { null } ?: playlistFallback,
                        ref?.thumbnail,
                        ref?.itemCount ?: -1L,
                        ref?.creator?.id,
                        ref?.creator?.name,
                        ref?.creator?.avatar,
                    ),
                )
            }

            UrlKind.SERIES -> shell.nav.openSeries(SeriesRoute(claim.source, t.id))

            UrlKind.OTHER -> openOutside(url)
        }
    }

    fun open(url: String) {
        if (resolving != null) return
        resolving = url
        scope.launch {
            try {
                when (val r = links.resolve(url, context)) {
                    is LinkResolution.Claimed -> openClaim(r.claim, url)
                    is LinkResolution.Failed -> notices.show(r.error, browser) { openOutside(url) }
                    LinkResolution.Unclaimed -> if (links.isTrusted(url)) openOutside(url) else confirming = url
                }
            } catch (e: CancellationException) {
                throw e
            } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
                // why: the failure is reported, never fatal here; CancellationException is rethrown above
                notices.show(e.errorText(), browser) { openOutside(url) }
            } finally {
                resolving = null
            }
        }
    }

    fun openHandle(handle: String) {
        if (resolving != null) return
        val source = context.source ?: return
        resolving = handle
        scope.launch {
            try {
                when (val r = links.resolveHandle(handle, context)) {
                    is LinkResolution.Claimed -> openClaim(r.claim, handle)
                    is LinkResolution.Failed -> notices.show(r.error)
                    LinkResolution.Unclaimed -> shell.nav.openBrowseResults(BrowseResultsRoute(sourceKey(source, context.sourceId), handle))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
                // why: the failure is reported, never fatal here; CancellationException is rethrown above
                notices.show(e.errorText())
            } finally {
                resolving = null
            }
        }
    }

    val linkStyle = TextLinkStyles(SpanStyle(color = MaterialTheme.colorScheme.primary, textDecoration = TextDecoration.Underline))
    val annotated = remember(text, found, resolving, linkStyle, context.source, context.sourceId) {
        buildAnnotatedString {
            var at = 0
            for (link in found) {
                append(text, at, link.start)
                val shown = text.substring(link.start, link.end)
                when (link) {
                    is UrlLink -> {
                        withLink(LinkAnnotation.Clickable(link.url, linkStyle) { open(link.url) }) { append(shown) }
                        if (resolving == link.url) appendInlineContent(SPINNER, "…")
                    }

                    is TimeLink -> withLink(LinkAnnotation.Clickable("t${link.seconds}", linkStyle) { onSeek?.invoke(link.seconds * 1000) }) { append(shown) }

                    is HandleLink -> if (context.source != null) {
                        withLink(LinkAnnotation.Clickable("h:${link.start}:${link.handle}", linkStyle) { openHandle(link.handle) }) { append(shown) }
                        if (resolving == link.handle) appendInlineContent(SPINNER, "…")
                    } else {
                        append(shown)
                    }
                }
                at = link.end
            }
            append(text, at, text.length)
        }
    }
    val spinner = remember {
        mapOf(
            SPINNER to InlineTextContent(Placeholder(1.em, 1.em, PlaceholderVerticalAlign.TextCenter)) {
                CircularProgressIndicator(Modifier.fillMaxSize().padding(start = 4.dp), strokeWidth = 2.dp)
            },
        )
    }
    Box {
        SelectionContainer {
            Text(
                annotated,
                modifier.pointerInput(Unit) {
                    awaitPointerEventScope {
                        // why: a link reports no position, and the chooser opens where the user tapped
                        while (true) awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.pressed }?.let { tap = it.position }
                    }
                },
                color = color,
                style = style,
                maxLines = maxLines,
                overflow = overflow,
                inlineContent = spinner,
                onTextLayout = onTextLayout,
            )
        }
        menuItem?.let { item ->
            Box(Modifier.offset { IntOffset(menuAt.x.toInt(), menuAt.y.toInt()) }) {
                ItemMenu(
                    menuOpen,
                    { menuOpen = false },
                    item,
                    menu,
                    extra = listOf(ItemAction(stringResource(Res.string.link_play, item.title.take(60)), Icons.Default.PlayArrow) { onPlay(item) }),
                )
            }
        }
    }
    confirming?.let { url ->
        ExternalLinkDialog(url, onDismiss = { confirming = null }, onOpen = { trust ->
            confirming = null
            linkDomain(url)?.takeIf { trust }?.let { d -> scope.launch { links.trust(d) } }
            openOutside(url)
        })
    }
}

/** Asks before leaving the app: the full link with its domain in bold, Open, Copy, Cancel, and "Don't ask again for <domain>". */
@Composable
private fun ExternalLinkDialog(url: String, onDismiss: () -> Unit, onOpen: (trust: Boolean) -> Unit) {
    val domain = linkDomain(url)
    var trust by remember(url) { mutableStateOf(false) }
    val copyText = rememberTextCopier()
    val notices = LocalNotices.current
    val copied = stringResource(Res.string.link_copied)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.link_open_title)) },
        text = {
            Column {
                Text(stringResource(Res.string.link_open_hint), Modifier.padding(bottom = Spacing.sm), style = MaterialTheme.typography.bodyMedium)
                Text(boldDomain(url, domain), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (domain != null) {
                    Row(
                        Modifier.fillMaxWidth().padding(top = Spacing.md).toggleable(trust, role = Role.Checkbox) { trust = it },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(trust, null)
                        Text(stringResource(Res.string.link_dont_ask, domain), Modifier.padding(start = Spacing.sm), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        },
        confirmButton = { ConfirmButton(stringResource(Res.string.link_open), Icons.AutoMirrored.Filled.OpenInNew, { onOpen(trust) }) },
        dismissButton = {
            Row {
                TextButton({
                    copyText(url)
                    onDismiss()
                    notices.show(copied)
                }) { Text(stringResource(Res.string.link_copy)) }
                TextButton(onDismiss) { Text(stringResource(Res.string.common_cancel)) }
            }
        },
    )
}

private fun boldDomain(url: String, domain: String?): AnnotatedString = buildAnnotatedString {
    val at = domain?.let { url.indexOf(it, ignoreCase = true) } ?: -1
    if (domain == null || at < 0) {
        append(url)
        return@buildAnnotatedString
    }
    append(url, 0, at)
    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(url, at, at + domain.length) }
    append(url, at + domain.length, url.length)
}

/**
 * A page header's description, clamped to three lines behind Show more. [startExpanded] opens it at first, for a header in the side pane
 * where there is room (#159); Show less is offered only when the text runs past three lines.
 */
@Composable
internal fun HeaderDescription(text: String, context: LinkContext, startExpanded: Boolean) {
    val player = LocalPlayerUi.current
    HeaderDescription(text, context, rememberLinkEvents(), rememberItemMenuEvents(), player::open, startExpanded)
}

/** [HeaderDescription] whose links go through [links], a claimed video's menu through [menu] and its Play to [onPlay], as [LinkedText]'s. */
@Composable
internal fun HeaderDescription(text: String, context: LinkContext, links: LinkEvents, menu: ItemMenuEvents, onPlay: (PlayItem) -> Unit, startExpanded: Boolean) {
    var expanded by rememberSaveable(text, startExpanded) { mutableStateOf(startExpanded) }
    var long by remember(text) { mutableStateOf(false) }
    LinkedText(
        text,
        context,
        links,
        menu,
        onPlay,
        Modifier.padding(top = Spacing.md),
        style = MaterialTheme.typography.bodyMedium,
        maxLines = if (expanded) Int.MAX_VALUE else 3,
        overflow = TextOverflow.Ellipsis,
        onTextLayout = { long = if (expanded) it.lineCount > 3 else it.hasVisualOverflow },
    )
    if (long) TextButton({ expanded = !expanded }) { Text(stringResource(if (expanded) Res.string.channel_show_less else Res.string.channel_show_more)) }
}

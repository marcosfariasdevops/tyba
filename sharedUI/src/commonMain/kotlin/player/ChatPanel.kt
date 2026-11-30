package io.gitlab.marcosfariasdev.tyba.sharedui.player

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import coil3.compose.AsyncImage
import io.gitlab.marcosfariasdev.tyba.extensionapi.ChatMessage
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ChatEvent
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.appendChat
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.chat
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedui.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.mediaCorrection
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.chat_connecting
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.chat_failed
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.chat_latest
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.chat_reconnecting
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.chat_unavailable
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.chat_waiting
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** Live chat state for one item; [messages] holds at most CHAT_BUFFER, oldest first. */
@Stable
internal class ChatState {
    var messages by mutableStateOf<List<ChatMessage>>(emptyList())
    var status by mutableStateOf<ChatEvent>(ChatEvent.Connecting)
}

/** Collects [Library.chat] for [item] while [enabled] and in composition; restarts on a new item. */
@Composable
internal fun rememberChatState(library: Library, item: PlayItem, enabled: Boolean): ChatState {
    val state = remember(item.source, item.itemId) { ChatState() }
    LaunchedEffect(item.source, item.itemId, enabled) {
        if (!enabled) return@LaunchedEffect
        library.chat(item.source, item.itemId).collect { ev ->
            if (ev is ChatEvent.Messages) state.messages = appendChat(state.messages, ev.messages) else state.status = ev
        }
    }
    return state
}

@Composable
internal fun ChatPanel(state: ChatState, modifier: Modifier = Modifier) {
    val list = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val atBottom by remember {
        derivedStateOf {
            val info = list.layoutInfo
            info.totalItemsCount == 0 || (info.visibleItemsInfo.lastOrNull()?.index ?: -1) >= info.totalItemsCount - 2
        }
    }
    LaunchedEffect(state.messages.lastOrNull()?.id) {
        if (atBottom && state.messages.isNotEmpty()) list.scrollToItem(state.messages.lastIndex)
    }
    val status = state.status
    val statusText = when {
        status is ChatEvent.Connecting -> stringResource(Res.string.chat_connecting)
        status is ChatEvent.Connected && state.messages.isEmpty() -> stringResource(Res.string.chat_waiting)
        status is ChatEvent.Reconnecting -> stringResource(Res.string.chat_reconnecting, (status.inMillis / 1000).toInt())
        status is ChatEvent.Failed -> stringResource(Res.string.chat_failed) + status.reason.takeIf { it.isNotBlank() }?.let { ": $it" }.orEmpty()
        status is ChatEvent.Unavailable -> stringResource(Res.string.chat_unavailable) + ": " + status.reason
        else -> null
    }
    Box(modifier) {
        Column(Modifier.fillMaxSize()) {
            statusText?.let {
                Text(
                    it,
                    Modifier.fillMaxWidth().padding(horizontal = Spacing.sm, vertical = Spacing.xs),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            LazyColumn(Modifier.weight(1f), list, contentPadding = PaddingValues(Spacing.sm)) {
                items(state.messages, key = { it.id }) { ChatRow(it) }
            }
        }
        if (!atBottom) {
            FilledTonalButton(
                onClick = { scope.launch { list.scrollToItem(state.messages.lastIndex) } },
                modifier = Modifier.align(Alignment.BottomCenter).padding(Spacing.sm),
            ) { Text(stringResource(Res.string.chat_latest)) }
        }
    }
}

@Composable
private fun ChatRow(m: ChatMessage) {
    val label = MaterialTheme.colorScheme.surfaceContainerHighest
    val badgeSize = MaterialTheme.typography.labelSmall.fontSize
    val fallback = MaterialTheme.colorScheme.primary
    val inline = HashMap<String, InlineTextContent>()
    fun image(id: String, url: String, name: String, size: Float) {
        inline.getOrPut(id) {
            InlineTextContent(Placeholder(size.em, size.em, PlaceholderVerticalAlign.Center)) { AsyncImage(url, name, Modifier.fillMaxSize().mediaCorrection()) }
        }
    }
    val text = buildAnnotatedString {
        m.badges.forEach { b ->
            val badgeImage = b.image
            if (badgeImage != null) {
                image("b:$badgeImage", badgeImage, b.name, 1.2f)
                appendInlineContent("b:$badgeImage")
            } else {
                withStyle(SpanStyle(fontSize = badgeSize, background = label)) { append(b.name) }
            }
            append(" ")
        }
        withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = parseChatColor(m.color) ?: fallback)) { append(m.author) }
        append(": ")
        m.parts.forEach { p ->
            p.text?.let { append(it) }
            p.emote?.let { e ->
                image("e:${e.image}", e.image, e.name, 1.6f)
                appendInlineContent("e:${e.image}")
            }
        }
    }
    Text(text, Modifier.padding(vertical = 2.dp), style = MaterialTheme.typography.bodyMedium, inlineContent = inline)
}

/** `#RRGGBB` (or `#AARRGGBB`) to a colour; null when absent or malformed. */
internal fun parseChatColor(hex: String?): Color? {
    val h = hex?.removePrefix("#") ?: return null
    val v = h.toLongOrNull(16) ?: return null
    return when (h.length) {
        6 -> Color(0xFF000000 or v)
        8 -> Color(v)
        else -> null
    }
}

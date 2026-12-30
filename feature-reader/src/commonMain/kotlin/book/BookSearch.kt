package io.gitlab.marcosfariasdev.tyba.sharedui.book

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExpandedDockedSearchBar
import androidx.compose.material3.ExpandedFullScreenSearchBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SearchBar
import androidx.compose.material3.SearchBarDefaults
import androidx.compose.material3.SearchBarValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSearchBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.ReaderRes
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.book_search_chapter
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.book_search_empty
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.book_search_hint
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.book_search_limited
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.book_search_pending
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.book_search_results
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookDocument
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookSearchResults
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.searchBook
import io.gitlab.marcosfariasdev.tyba.sharedui.core.IconAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ListScrollbar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalShell
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalVoiceTyping
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SearchHint
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SearchVoicePanel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.atLeastMedium
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberQueryState
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberSpokenField
import io.gitlab.marcosfariasdev.tyba.sharedui.core.searchTrailing
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.search_close
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

private const val SEARCH_DELAY_MS = 150L

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BookSearch(doc: BookDocument, onDismiss: () -> Unit, onPick: (Int) -> Unit, modifier: Modifier = Modifier) {
    val state = rememberSearchBarState(initialValue = SearchBarValue.Expanded)
    val target = state.targetValue
    val dismissNow by rememberUpdatedState(onDismiss)
    if (target == SearchBarValue.Collapsed) SideEffect { dismissNow() }

    var query by remember { mutableStateOf("") }
    val needle = query.trim()
    val results by key(doc, needle) {
        produceState<BookSearchResults?>(null) {
            if (needle.isNotEmpty()) {
                delay(SEARCH_DELAY_MS)
                value = doc.searchBook(needle)
            }
        }
    }
    val select: (Int) -> Unit = { offset ->
        onPick(offset)
        onDismiss()
    }
    val hint = stringResource(ReaderRes.string.book_search_hint)
    val text = rememberQueryState({ query }) { query = it }
    val voice = rememberSpokenField(text)
    val input: @Composable () -> Unit = {
        SearchBarDefaults.InputField(
            state = text,
            onSearch = { results?.chapters?.firstOrNull()?.matches?.firstOrNull()?.let { select(it.offset) } },
            expanded = true,
            onExpandedChange = { if (!it) onDismiss() },
            modifier = Modifier.testTag("book-search-input").semantics { contentDescription = hint }.onPreviewKeyEvent { event ->
                val escape = event.type == KeyEventType.KeyDown && event.key == Key.Escape
                if (escape) onDismiss()
                escape
            },
            placeholder = { SearchHint(hint) },
            leadingIcon = { IconAction(Icons.AutoMirrored.Filled.ArrowBack, stringResource(CoreRes.string.search_close), onDismiss) },
            trailingIcon = searchTrailing(voice, LocalVoiceTyping.current != null, query, { query = "" }),
        )
    }
    val panel: @Composable ColumnScope.() -> Unit = {
        SearchVoicePanel(voice)
        if (needle.isNotEmpty()) BookSearchResultsList(doc, results, select)
    }
    Box(modifier.windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))) {
        if (LocalShell.current.window.atLeastMedium) {
            // why: inside the top bar's pill, whose end it covers
            SearchBar(state, input, Modifier.padding(Spacing.lg + Spacing.xs).widthIn(min = 360.dp, max = 560.dp))
            ExpandedDockedSearchBar(state = state, inputField = input, content = panel)
        } else {
            ExpandedFullScreenSearchBar(state = state, inputField = input, content = panel)
        }
    }
}

@Composable
private fun BookSearchResultsList(
    doc: BookDocument,
    results: BookSearchResults?,
    onPick: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val list = rememberLazyListState()
    Box(modifier.fillMaxWidth().heightIn(max = 480.dp)) {
        LazyColumn(state = list, modifier = Modifier.fillMaxWidth().testTag("book-search-results")) {
            when {
                results == null -> item { BookSearchStatus(stringResource(ReaderRes.string.book_search_pending)) }

                results.chapters.isEmpty() -> item { BookSearchStatus(stringResource(ReaderRes.string.book_search_empty)) }

                else -> {
                    item {
                        val count = results.chapters.sumOf { it.matches.size }
                        val status = if (results.hasMore) {
                            stringResource(ReaderRes.string.book_search_limited)
                        } else {
                            pluralStringResource(ReaderRes.plurals.book_search_results, count, count)
                        }
                        BookSearchStatus(status)
                    }
                    for (group in results.chapters) {
                        item(key = "chapter-${group.chapter}") {
                            val title = doc.chapters[group.chapter].title?.takeIf { it.isNotBlank() }
                                ?: stringResource(ReaderRes.string.book_search_chapter, group.chapter + 1)
                            Text(
                                title,
                                Modifier.padding(horizontal = Spacing.gutter, vertical = Spacing.sm).semantics { heading() },
                                style = MaterialTheme.typography.titleSmall,
                            )
                        }
                        items(group.matches, key = { it.offset }) { hit ->
                            ListItem(
                                headlineContent = {
                                    val highlight = SpanStyle(
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        background = MaterialTheme.colorScheme.secondaryContainer,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Text(
                                        buildAnnotatedString {
                                            append(hit.snippet)
                                            addStyle(highlight, hit.matchStart, hit.matchEnd)
                                        },
                                    )
                                },
                                modifier = Modifier.clickable(role = Role.Button) { onPick(hit.offset) },
                                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            )
                        }
                    }
                }
            }
        }
        ListScrollbar(list, Modifier.align(Alignment.CenterEnd))
    }
}

@Composable
private fun BookSearchStatus(message: String, modifier: Modifier = Modifier) {
    Text(message, modifier.padding(Spacing.gutter).semantics { liveRegion = LiveRegionMode.Polite })
}

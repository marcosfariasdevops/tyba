package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.AssistChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.core.extension.errorText
import io.gitlab.marcosfariasdev.tyba.core.library.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.density
import io.gitlab.marcosfariasdev.tyba.core.library.tagged
import io.gitlab.marcosfariasdev.tyba.core.library.toPlayItem
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.Tag
import io.gitlab.marcosfariasdev.tyba.ui.player.LocalPlayerUi
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import org.jetbrains.compose.resources.stringResource

/** The works a source lists under one of its tags (ADR 0082). */
@Serializable
internal data class TagRoute(val source: String, val tagId: String, val name: String) : PushedRoute

/**
 * A series' genres and tags as chips (ADR 0082). A tag with an id opens its works when [browsable] (the source implements `tagged`);
 * the others only name the genre.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TagChips(tags: List<Tag>, browsable: Boolean, modifier: Modifier = Modifier, open: (Tag) -> Unit) {
    if (tags.isEmpty()) return
    FlowRow(modifier.testTag("series-tags"), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        tags.forEach { t ->
            if (browsable && t.id.isNotEmpty()) {
                val label = stringResource(Res.string.series_tag_open, t.name)
                AssistChip({ open(t) }, { Text(t.name) }, Modifier.semantics { contentDescription = label })
            } else Surface(
                Modifier.padding(vertical = Spacing.sm).height(32.dp), shape = MaterialTheme.shapes.small,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), color = MaterialTheme.colorScheme.surface,
            ) {
                Box(Modifier.padding(horizontal = Spacing.lg), contentAlignment = androidx.compose.ui.Alignment.Center) {
                    Text(t.name, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
internal fun TagScreen(library: Library, route: TagRoute, onBack: () -> Unit) {
    val density by remember { library.density(LayoutScreen.BROWSE) }.collectAsState(null)
    val player = LocalPlayerUi.current
    val scope = rememberCoroutineScope()
    var items by remember(route) { mutableStateOf<List<Item>?>(null) }
    var cursor by remember(route) { mutableStateOf<String?>(null) }
    var loading by remember(route) { mutableStateOf(false) }
    var error by remember(route) { mutableStateOf<String?>(null) }

    fun load(more: Boolean) {
        if (loading) return
        scope.launch {
            loading = true
            error = null
            try {
                val page = library.tagged(route.source, route.tagId, if (more) cursor else null)
                items = if (more) (items.orEmpty() + page.items).distinctBy { it.id } else page.items
                cursor = page.nextCursor
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = e.errorText()
                if (items == null) items = emptyList()
            } finally {
                loading = false
            }
        }
    }
    LaunchedEffect(route) { load(more = false) }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val width = maxWidth
        val scroll = rememberBarScroll(BarKind.Small)
        Column(Modifier.fillMaxSize().barScroll(scroll)) {
            AppBar(route.name, onBack = onBack, scroll = scroll) { ViewAction(library, LayoutScreen.BROWSE, density, width) }
            LoadingBar(loading)
            val d = density ?: return@Column
            val layout = gridLayout(d, width)
            RefreshBox(loading, { load(more = false) }) {
                MediaGrid(layout) {
                    error?.let { msg ->
                        item(key = "error", span = { GridItemSpan(maxLineSpan) }) {
                            Text(stringResource(Res.string.series_failed, msg), Modifier.padding(layout.inset), color = MaterialTheme.colorScheme.error)
                        }
                    }
                    val list = items
                    when {
                        list == null -> loadingSkeletons(layout)
                        list.isEmpty() -> if (error == null) item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
                            EmptyState(Icons.Outlined.VideoLibrary, stringResource(Res.string.series_tag_empty), Modifier.heightIn(max = 320.dp))
                        }
                        else -> items(list, key = { it.id }, contentType = { "item" }) {
                            val play = it.toPlayItem(route.source)
                            MediaEntry(play, { player.open(play) }, layout, portrait = it.type == ContentType.COMIC)
                        }
                    }
                    cursor?.let { more ->
                        if (items != null) item(key = "more", span = { GridItemSpan(maxLineSpan) }, contentType = "more") {
                            // why: coming into view pulls the next page, and again when it lands while the footer is still in view
                            LaunchedEffect(more) { load(more = true) }
                            Box(Modifier.fillMaxWidth().height(48.dp))
                        }
                    }
                }
            }
        }
    }
}

package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.Tag
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.portraitArt
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.tagged
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedui.player.LocalPlayerUi
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_failed
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_tag_empty
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_tag_open
import kotlinx.serialization.Serializable
import org.jetbrains.compose.resources.stringResource

/** The works a source lists under one of its tags (docs/library.md). */
@Serializable
internal data class TagRoute(val source: String, val tagId: String, val name: String) : PushedRoute

/**
 * A series' genres and tags as chips (docs/library.md). A tag with an id opens its works when [browsable] (the source implements `tagged`);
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
            } else {
                Surface(
                    Modifier.padding(vertical = Spacing.sm).height(32.dp),
                    shape = MaterialTheme.shapes.small,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    color = MaterialTheme.colorScheme.surface,
                ) {
                    Box(Modifier.padding(horizontal = Spacing.lg), contentAlignment = androidx.compose.ui.Alignment.Center) {
                        Text(t.name, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
internal fun TagScreen(library: Library, route: TagRoute, onBack: () -> Unit) {
    val density = rememberDensity(library, LayoutScreen.BROWSE)
    val player = LocalPlayerUi.current
    var items by remember(route) { mutableStateOf<List<Item>?>(null) }
    var cursor by remember(route) { mutableStateOf<String?>(null) }
    val loader = rememberActionRunner(route)

    fun load(more: Boolean) {
        loader.runIfIdle {
            try {
                val page = library.tagged(route.source, route.tagId, if (more) cursor else null)
                items = if (more) (items.orEmpty() + page.items).distinctBy { it.id } else page.items
                cursor = page.nextCursor
            } finally {
                if (items == null) items = emptyList()
            }
        }
    }
    DisposableEffect(route) {
        load(more = false)
        onDispose {}
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val width = maxWidth
        val scroll = rememberBarScroll(BarKind.Small)
        Column(Modifier.fillMaxSize().barScroll(scroll)) {
            AppBar(route.name, onBack = onBack, scroll = scroll) { ViewAction(library, LayoutScreen.BROWSE, density, width) }
            LoadingBar(loader.busy)
            val d = density
            val layout = gridLayout(d, width)
            val shownItems = items?.withoutHidden({ route.source }, { it.contentRating })
            RefreshBox(loader.busy, { load(more = false) }) {
                MediaGrid(layout) {
                    loader.error?.let { msg ->
                        item(key = "error", span = { GridItemSpan(maxLineSpan) }) {
                            Text(stringResource(Res.string.series_failed, msg), Modifier.padding(layout.inset), color = MaterialTheme.colorScheme.error)
                        }
                    }
                    val list = shownItems
                    when {
                        list == null -> loadingSkeletons(layout)

                        list.isEmpty() -> if (loader.error == null) {
                            item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
                                GateOrEmpty(library, LocalContentGate.current.emptiedBy(items.orEmpty(), { route.source }, { it.contentRating })) {
                                    EmptyState(Icons.Outlined.VideoLibrary, stringResource(Res.string.series_tag_empty), Modifier.heightIn(max = 320.dp))
                                }
                            }
                        }

                        else -> items(list, key = { it.id }, contentType = { "item" }) {
                            val play = it.toPlayItem(route.source)
                            MediaEntry(play, { player.open(play) }, layout, portrait = it.type.portraitArt)
                        }
                    }
                    cursor?.let { more ->
                        if (items != null) {
                            item(key = "more", span = { GridItemSpan(maxLineSpan) }, contentType = "more") {
                                // why: coming into view pulls the next page, and again when it lands while the footer is still in view
                                DisposableEffect(more) {
                                    load(more = true)
                                    onDispose {}
                                }
                                Box(Modifier.fillMaxWidth().height(48.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

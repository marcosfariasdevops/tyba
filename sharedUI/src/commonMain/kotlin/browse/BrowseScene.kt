package io.gitlab.marcosfariasdev.tyba.sharedui.browse

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.togetherWith
import androidx.compose.material3.adaptive.layout.PaneExpansionAnchor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.scene.Scene
import androidx.navigation3.scene.SceneStrategy
import androidx.navigation3.scene.SceneStrategyScope
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ListDetail
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.navEnter
import io.gitlab.marcosfariasdev.tyba.sharedui.core.navExit

/** The metadata of Browse's own page in the back stack. */
internal val BrowseHomePage: Map<String, Any> = mapOf(PAGE to BrowsePage(null, home = true))

/** The metadata of a page about [source] that shows beside Browse's list of sources. */
internal fun browsePage(source: String): Map<String, Any> = mapOf(PAGE to BrowsePage(source, home = false))

private const val PAGE = "browse"

/** A page of Browse in the back stack: the [source] it is about, null on Browse's own. */
private data class BrowsePage(val source: String?, val home: Boolean)

private val NavEntry<NavKey>.browsePage: BrowsePage? get() = metadata[PAGE] as? BrowsePage

/**
 * Shows Browse's pages beside the list of sources (docs/ui.md) while [twoPanes] fit: one scene for all of them, so the list stays as it is while the pages change
 * beside it. It takes the pages over Browse's own only; the same source opened from another place fills the window, as any other page does.
 */
internal class BrowseSceneStrategy(private val twoPanes: Boolean, private val session: BrowseViewModel, private val reduceMotion: Boolean) : SceneStrategy<NavKey> {
    override fun SceneStrategyScope<NavKey>.calculateScene(entries: List<NavEntry<NavKey>>): Scene<NavKey>? {
        val top = entries.lastOrNull() ?: return null
        val page = top.browsePage ?: return null
        if (!twoPanes || entries.none { it.browsePage?.home == true }) return null
        return BrowseScene(top, page.source, entries.dropLast(1), session, reduceMotion)
    }
}

private data class BrowseScene(
    private val page: NavEntry<NavKey>,
    private val source: String?,
    override val previousEntries: List<NavEntry<NavKey>>,
    private val session: BrowseViewModel,
    private val reduceMotion: Boolean,
) : Scene<NavKey> {
    override val key: Any = PAGE
    override val entries: List<NavEntry<NavKey>> = listOf(page)
    override val content: @Composable () -> Unit = {
        BrowsePanes(session, source) {
            AnimatedContent(page, transitionSpec = { navEnter(reduceMotion) togetherWith navExit(reduceMotion) }, contentKey = { it.contentKey }) { it.Content() }
        }
    }
}

/** The list of sources, with [open] picked in it, beside [page]. */
@Composable
internal fun BrowsePanes(session: BrowseViewModel, open: String?, page: @Composable () -> Unit) = ListDetail(
    selected = Unit,
    onSelect = {},
    tag = "browse",
    listWidth = SourcesWidth,
    anchors = SourcesAnchors,
    cardGap = Spacing.sm,
    list = { pane -> SourcesPane(session, open, pane) },
    detail = { _, _ -> CompositionLocalProvider(LocalSourcesPane provides true, content = page) },
)

private val SourcesWidth = 296.dp

// why: the pane's width snaps to the list's own width or a wider one, for long names
private val SourcesAnchors = listOf(PaneExpansionAnchor.Offset.fromStart(SourcesWidth), PaneExpansionAnchor.Offset.fromStart(360.dp))

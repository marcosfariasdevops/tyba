package io.gitlab.marcosfariasdev.tyba.sharedui.browse

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.CatalogSection
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.CatalogSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.SectionFeed
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DeviceState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HiddenBy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.browseSources
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.parseSourceKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.cardShape
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BrowsePlace
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BrowseSourceRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ChipSegment
import io.gitlab.marcosfariasdev.tyba.sharedui.core.EmptyState
import io.gitlab.marcosfariasdev.tyba.sharedui.core.GateOrEmpty
import io.gitlab.marcosfariasdev.tyba.sharedui.core.InstalledSources
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LoadingBar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalExtensionTexts
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalGridMargin
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalShell
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MediaGrid
import io.gitlab.marcosfariasdev.tyba.sharedui.core.OverflowChipRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.RowChip
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SfwAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SkeletonBlock
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.atLeastMedium
import io.gitlab.marcosfariasdev.tyba.sharedui.core.gridLayout
import io.gitlab.marcosfariasdev.tyba.sharedui.core.lastCardShapePref
import io.gitlab.marcosfariasdev.tyba.sharedui.core.loadingSkeletons
import io.gitlab.marcosfariasdev.tyba.sharedui.core.majorityCardShape
import io.gitlab.marcosfariasdev.tyba.sharedui.core.masked
import io.gitlab.marcosfariasdev.tyba.sharedui.core.nativeLanguageName
import io.gitlab.marcosfariasdev.tyba.sharedui.core.pagedTail
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberPref
import io.gitlab.marcosfariasdev.tyba.sharedui.core.withoutHiddenSourced
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.MoreMediaMenu
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_hint_source
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_hint_source_go
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_languages
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_more_sections_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_pair
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_sections
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_source_no_search
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_source_no_sections
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_source_pin
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_source_unpin
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.distractions_explore_hidden
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.explore_empty
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

/** A source's page: a search field that asks only this source, what the source is, and one of its sections at a time. Beside the list of sources the list says which one is open; without it a chip does, which opens the list. */
@Composable
internal fun BrowseSourceScreen(session: BrowseViewModel, route: BrowseSourceRoute, onPlay: (PlayItem) -> Unit, onBack: () -> Unit) {
    val ui by session.uiState.collectAsStateWithLifecycle()
    val extensions = koinInject<ExtensionRepository>()
    val device = koinInject<DeviceState>()
    val prefs = koinInject<PrefStore>()
    val browse = ui.sources.browseSources.orEmpty()
    val source = browse.firstOrNull { it.key == route.source }
    val view = rememberCatalogView(session, browse.feedable())
    val texts = LocalExtensionTexts.current
    val hiddenBy = remember(ui.sources, route.source, ui.sfw.offered) { ui.sources.hiddenBy(route.source, ui.sfw.offered) }
    // why: what hides the source hides its name too
    val name = source?.let { texts.of(it.extensionId, it.name) } ?: if (hiddenBy != null) (ui.sources.names[parseSourceKey(route.source).first] ?: route.source).masked() else route.source
    val cat = view.state.sources.firstOrNull { it.key == route.source }
    val searchable = source != null && Capability.SEARCH in source.capabilities
    val beside = LocalSourcesPane.current
    val sources = rememberSourceList(session, ui, view, route.source)
    var managing by rememberSaveable { mutableStateOf(false) }
    BrowseFrame(
        session.field,
        ui,
        session.frame,
        BrowsePlace.Source(route.source),
        if (searchable) listOf(route.source) else emptyList(),
        // why: a phone's field has room for what is searched only
        hint = stringResource(if (LocalShell.current.window.atLeastMedium) Res.string.browse_hint_source_go else Res.string.browse_hint_source, name),
        where = name,
        title = name,
        onPlay = onPlay,
        // why: the list beside the page is the way out of it, as it was the way in
        onBack = onBack.takeUnless { beside },
        actions = { width ->
            val pinned = route.source in ui.sourcePins
            PinButton(pinned, stringResource(if (pinned) Res.string.browse_source_unpin else Res.string.browse_source_pin)) { session.toggleSourcePin(route.source) }
            SfwAction(ui.sfw, session::setSfw)
            BrowseActions(ui.density, width, { managing = true }.takeIf { view.shelvesCanChange }, ui.sfw, session::setSfw) { session.setDensity(LayoutScreen.BROWSE, it) }
        },
        header = {
            val about = sourceAbout(cat?.types ?: source?.types.orEmpty(), source?.languages.orEmpty(), cat?.sections?.size)
            SourcePageHeader(name, about, searchable || source == null, sources.takeUnless { beside })
        },
        extensions = extensions,
        device = device,
        prefs = prefs,
    ) { env ->
        when {
            // why: the catalog can still hold a source that was just hidden or removed
            source == null -> GateOrEmpty(hiddenBy, session::turnSfwOff) { EmptyState(Icons.Default.Explore, stringResource(Res.string.explore_empty)) }

            cat != null -> {
                LoadingBar(view.provisional || (cat.sections == null && cat.error == null))
                SourcePageBody(view, cat, env, extensions, device) { section ->
                    SectionGrid(remember(session, section.id) { session.catalog.section(cat.key, section.id) }, cat.key, section.id, section.type, env, prefs, extensions, device, session::turnSfwOff)
                }
            }

            Capability.FEED !in source.capabilities -> EmptyState(Icons.Default.Explore, stringResource(Res.string.browse_source_no_sections))

            else -> LoadingBar(true)
        }
    }
    if (managing) ManageShelves(ui, view, cat?.types.orEmpty().minByOrNull { it.ordinal }) { managing = false }
}

/** Why the installed source [key] is not among the listed ones: SFW mode where it is offered ([sfwOffered]), as the age limit then lets adult sources through, else the age limit; null while it is listed, or is not installed. */
internal fun InstalledSources.hiddenBy(key: String, sfwOffered: Boolean): HiddenBy? = when {
    browseSources.orEmpty().any { it.key == key } || installed.orEmpty().none { ext -> ext.browseSources().any { it.key == key } } -> null
    sfwOffered -> HiddenBy.SFW_MODE
    else -> HiddenBy.AGE_LIMIT
}

/** What the page says of a source under its name: the [types] it has and the [languages] it publishes in, or how many [sections] it has while it does not say which languages; null while none is known. */
@Composable
internal fun sourceAbout(types: Set<ContentType>, languages: List<String>, sections: Int?): String? {
    val spoken = remember(languages) { sourceLanguages(languages) }
    val what = types.sortedBy { it.ordinal }.map { browseTypeName(it) }.joinToString(", ").ifEmpty { null }
    val more = when {
        spoken.size > NAMED_LANGUAGES -> pluralStringResource(Res.plurals.browse_languages, spoken.size, spoken.size)
        spoken.isNotEmpty() -> spoken.joinToString(", ")
        sections != null -> pluralStringResource(Res.plurals.browse_sections, sections, sections)
        else -> null
    }
    return if (what != null && more != null) stringResource(Res.string.browse_pair, what, more) else what ?: more
}

/** How many languages of a source are named; more are counted. */
private const val NAMED_LANGUAGES = 2

/** The languages of [tags] by the name each has for itself, a language once however many of its regions are listed; a tag that names none is left out. */
internal fun sourceLanguages(tags: List<String>): List<String> = tags.map { it.substringBefore('-').substringBefore('_').lowercase() }.mapNotNull(::nativeLanguageName).distinct()

/** The source's [name], or the chip that says it and opens the list of [sources] where the list has no pane, over what the source is ([about]). */
@Composable
internal fun SourcePageHeader(name: String, about: String?, searchable: Boolean, sources: SourceList?) = Column(Modifier.fillMaxWidth().padding(horizontal = LocalGridMargin.current).padding(top = Spacing.xs, bottom = Spacing.sm)) {
    if (sources == null) {
        Text(name, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
    } else {
        SourcesChip(sources, name)
    }
    if (about != null) Text(about, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    // why: the bar has no search field then, and nothing else says that it is the source that cannot
    if (!searchable) Text(stringResource(Res.string.browse_source_no_search), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** The body of a source's page: its sections as chips, the first one picked until the user picks another, over the picked one, which [content] draws; why it shows nothing when its sections could not be listed. */
@Composable
internal fun SourcePageBody(
    view: CatalogView,
    source: CatalogSource,
    env: ShelfEnv,
    extensions: ExtensionRepository? = null,
    device: DeviceState? = null,
    content: @Composable (CatalogSection) -> Unit,
) = Column(Modifier.fillMaxSize()) {
    val shell = LocalShell.current
    val texts = LocalExtensionTexts.current
    val ext = parseSourceKey(source.key).first
    var picked by rememberSaveable { mutableStateOf<String?>(null) }
    // why: each section keeps its own scroll while another one shows
    val states = rememberSaveableStateHolder()
    if (view.state.hidden) {
        Text(stringResource(Res.string.distractions_explore_hidden), Modifier.padding(LocalGridMargin.current), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        return@Column
    }
    source.error?.let { msg ->
        BrowseInlineError(
            msg,
            sourceName = env.names[source.key] ?: texts.of(ext, source.key),
            needsSetup = source.needsSetup,
            onOpenSettings = { openExtensionSettings(shell, source.key) },
            onRetry = { view.retrySource(source.key) },
            tag = "source-error-${source.key}",
            errorCause = source.errorCause,
            extensions = extensions,
            device = device,
        )
    }
    val sections = source.sections
    if (sections == null) {
        if (source.error == null) {
            Row(Modifier.padding(horizontal = LocalGridMargin.current, vertical = Spacing.xs), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                repeat(3) { SkeletonBlock(Modifier.testTag("chip-skeleton").size(width = 96.dp, height = 32.dp), MaterialTheme.shapes.small) }
            }
        }
        return@Column
    }
    val shown = sections.firstOrNull { it.id == picked } ?: sections.firstOrNull()
    if (shown == null) {
        if (source.error == null) EmptyState(Icons.Default.Explore, stringResource(Res.string.explore_empty))
        return@Column
    }
    // why: one section leaves nothing to pick
    if (sections.size > 1) SectionChips(sections, shown, { texts.of(ext, it.title) }) { picked = it.id }
    states.SaveableStateProvider(shown.id) { content(shown) }
}

/** The [sections] of a source as chips, [shown] the picked one; [name] is what a section is called. The ones that do not fit wait in the menu of a More chip. */
@Composable
internal fun SectionChips(sections: List<CatalogSection>, shown: CatalogSection, name: (CatalogSection) -> String, onPick: (CatalogSection) -> Unit) = OverflowChipRow(
    listOf(
        ChipSegment(
            sections.map { s ->
                RowChip(s.id, s == shown) {
                    FilterChip(
                        s == shown,
                        { onPick(s) },
                        { Text(name(s), maxLines = 1, softWrap = false) },
                        leadingIcon = if (s == shown) {
                            { Icon(Icons.Default.Check, null, Modifier.size(FilterChipDefaults.IconSize)) }
                        } else {
                            null
                        },
                    )
                }
            },
            collapseRank = 0,
        ),
    ),
    Modifier.padding(bottom = Spacing.xs),
    // why: one section shows at a time, so a pick closes the menu; the popup of the filter rows stays open for the next one
    more = { hidden ->
        MoreMediaMenu("chips-more", hidden.isNotEmpty(), stringResource(Res.string.browse_more_sections_title)) { close ->
            sections.filter { it.id in hidden }.forEach { s ->
                DropdownMenuItem(
                    { Text(name(s)) },
                    {
                        close()
                        onPick(s)
                    },
                )
            }
        }
    },
)

/** The items of one section of [source] as a paged grid of [env]'s width: skeletons while its first page loads, its error over what is there, and why it is empty. [type] is what the section holds, null when it does not say. */
@Composable
internal fun SectionGrid(
    feed: SectionFeed,
    source: String,
    sectionId: String,
    type: ContentType?,
    env: ShelfEnv,
    prefs: PrefStore,
    extensions: ExtensionRepository?,
    device: DeviceState?,
    onSfwOff: () -> Unit,
) = Column(Modifier.fillMaxSize()) {
    val shell = LocalShell.current
    val st by feed.state.collectAsStateWithLifecycle()
    val end by feed.end.collectAsStateWithLifecycle()
    val more by feed.more.collectAsStateWithLifecycle()
    LoadingBar(st.loading)
    st.error?.let { msg ->
        BrowseInlineError(
            msg,
            sourceName = env.names[source] ?: source,
            onOpenSettings = { openExtensionSettings(shell, source) },
            onRetry = { feed.loadMore() },
            tag = "section-error",
            errorCause = st.errorCause,
            extensions = extensions,
            device = device,
        )
    }
    val layout = gridLayout(env.density, env.width)
    val shapePref = lastCardShapePref("shelf/$source/$sectionId")
    val lastShape = rememberPref(prefs, shapePref)
    val shape = type?.let { cardShape(it) } ?: lastShape.value
    val written = remember(source, sectionId) { mutableStateOf(false) }
    LaunchedEffect(st.items, st.loading, type) {
        if (st.loading || st.items.isEmpty() || type != null || written.value) return@LaunchedEffect
        val majority = majorityCardShape(st.items.map { it.item.cardShape }) ?: return@LaunchedEffect
        written.value = true
        if (lastShape.value != majority) prefs.set(shapePref, majority)
    }
    val gateHid = LocalContentGate.current.emptiedBy(st.items, { it.source }, { it.item.contentRating })
    when {
        st.loading && st.loaded == 0 -> MediaGrid(layout) { loadingSkeletons(layout, shape = shape) }

        st.loaded == 0 && st.error == null -> EmptyState(Icons.Default.Explore, stringResource(Res.string.explore_empty))

        gateHid != null -> GateOrEmpty(gateHid, onSfwOff) {}

        else -> {
            val shown = st.items.withoutHiddenSourced()
            val tellSeries = shown.tellSeries()
            MediaGrid(layout, rememberLazyGridState()) {
                sourcedItems(shown, layout, env, showSource = false, seriesBadge = tellSeries)
                pagedTail(feed, more, end, shown.size, layout, shape = shape)
            }
        }
    }
}

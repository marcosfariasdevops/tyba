// PROTOTYPE round 2, throwaway: inside a type (Comics, Videos...) with several sources, how to search only that type and how to see one source.
// Every variant scopes the search to where you are ("Search comics", "Search MangaDex"). They differ in how a source is picked and how results show:
// A: source chips under the type bar, results as one shelf per source. B: source page opened from a shelf's source name, results as one grid with
// source filter chips and counts. C: a strip of source tiles on the type's home, a source page of shelves, results as a list grouped by source.
// Mock data, no real search. Lives on proto/browse-shelves only.
package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import io.gitlab.marcosfariasdev.tyba.core.library.FeedDensity
import io.gitlab.marcosfariasdev.tyba.core.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType

/** PROTOTYPE switch and in-memory state. */
public object ProtoBrowse {
    public val names: List<String> = listOf("A · Source chips", "B · Source page + one grid", "C · Source tiles + grouped list")
    public var variant: Int by mutableIntStateOf(0)
    /** Mock thumbnails; the shots set them to fixture images (16:9 and square). */
    public var thumbs: List<String?> = List(8) { null }
    public var squares: List<String?> = List(8) { null }
    public var type: ContentType by mutableStateOf(ContentType.COMIC)
    /** A: the source chip picked; null = every source of the type. */
    public var source: String? by mutableStateOf(null)
    /** B and C: the source page open. */
    public var openSource: String? by mutableStateOf(null)
    /** B's source page: the section chip picked. */
    public var pageSection: String? by mutableStateOf(null)
    /** The submitted search, in place of a real one. */
    public var query: String? by mutableStateOf(null)
    /** B's results: the source filter picked. */
    public var resultSource: String? by mutableStateOf(null)
    public var managing: Boolean by mutableStateOf(false)
    public var openSection: String? by mutableStateOf(null)
    /** "See all" of one source's results. */
    public var openResults: String? by mutableStateOf(null)
    public val pinned: MutableList<String> = mutableStateListOf("yt/trending", "bili/popular", "tw/chatting", "kick/top", "ytm/charts", "md/updated", "ck/hot", "wt/originals")

    /** Where a search goes, said in the field. */
    public fun hint(): String = (openSource ?: source)?.let { "Search $it" } ?: "Search ${typeName(type).lowercase()}"

    public fun reset(v: Int) {
        variant = v; type = ContentType.COMIC; source = null; openSource = null; pageSection = null; query = null
        resultSource = null; managing = false; openSection = null; openResults = null
    }
}

internal class ProtoSection(val id: String, val source: String, val title: String, val type: ContentType)

private val protoSections = listOf(
    ProtoSection("yt/trending", "YouTube", "Trending", ContentType.VIDEO),
    ProtoSection("yt/gaming", "YouTube", "Gaming", ContentType.VIDEO),
    ProtoSection("yt/music", "YouTube", "Music videos", ContentType.VIDEO),
    ProtoSection("yt/news", "YouTube", "News", ContentType.VIDEO),
    ProtoSection("yt/sports", "YouTube", "Sports", ContentType.VIDEO),
    ProtoSection("yt/learning", "YouTube", "Learning", ContentType.VIDEO),
    ProtoSection("bili/popular", "Bilibili", "Popular", ContentType.VIDEO),
    ProtoSection("bili/anime", "Bilibili", "Anime", ContentType.VIDEO),
    ProtoSection("pt/recent", "PeerTube", "Recently added", ContentType.VIDEO),
    ProtoSection("od/new", "Odysee", "New", ContentType.VIDEO),
    ProtoSection("tw/chatting", "Twitch", "Just Chatting", ContentType.LIVE),
    ProtoSection("tw/games", "Twitch", "Top games", ContentType.LIVE),
    ProtoSection("kick/top", "Kick", "Top live", ContentType.LIVE),
    ProtoSection("ytl/live", "YouTube Live", "Live now", ContentType.LIVE),
    ProtoSection("ytm/charts", "YouTube Music", "Charts", ContentType.MUSIC),
    ProtoSection("ytm/new", "YouTube Music", "New releases", ContentType.MUSIC),
    ProtoSection("sc/trending", "SoundCloud", "Trending", ContentType.MUSIC),
    ProtoSection("md/updated", "MangaDex", "Recently updated", ContentType.COMIC),
    ProtoSection("md/popular", "MangaDex", "Popular", ContentType.COMIC),
    ProtoSection("md/added", "MangaDex", "Recently added", ContentType.COMIC),
    ProtoSection("ck/hot", "Comick", "Hot", ContentType.COMIC),
    ProtoSection("ck/latest", "Comick", "Latest chapters", ContentType.COMIC),
    ProtoSection("mp/top", "MangaPlus", "Top", ContentType.COMIC),
    ProtoSection("mp/updates", "MangaPlus", "Updates", ContentType.COMIC),
    ProtoSection("wt/originals", "Webtoon", "Originals", ContentType.COMIC),
    ProtoSection("wt/trending", "Webtoon", "Trending", ContentType.COMIC),
)

private val protoTypes = listOf(ContentType.VIDEO, ContentType.LIVE, ContentType.MUSIC, ContentType.COMIC)

internal fun typeName(t: ContentType) = when (t) {
    ContentType.VIDEO -> "Videos"; ContentType.LIVE -> "Live"; ContentType.MUSIC -> "Music"; ContentType.COMIC -> "Comics"; ContentType.PODCAST -> "Podcasts"
}

private fun typeIcon(t: ContentType): ImageVector = when (t) {
    ContentType.LIVE -> Icons.Default.LiveTv; ContentType.MUSIC -> Icons.Default.MusicNote; ContentType.COMIC -> Icons.AutoMirrored.Filled.MenuBook
    else -> Icons.Default.VideoLibrary
}

private fun sourcesOf(t: ContentType) = protoSections.filter { it.type == t }.map { it.source }.distinct()
private fun sectionsOf(source: String) = protoSections.filter { it.source == source }
private fun typeOfSource(source: String) = protoSections.first { it.source == source }.type

private val creators = listOf("Ch. 112", "Ch. 48", "Vol. 3 Ch. 21", "Ep. 7", "Ch. 1040", "Ch. 9")
private val people = listOf("Retro Bytes", "Linus Tech Notes", "Cozy Kitchen", "Night Owl Science", "pixelqueen", "Neon Harbor")

private val titles = mapOf(
    ContentType.VIDEO to listOf("Building a 6502 computer on a breadboard", "Why old CRTs still look better", "One-pan pasta in 15 minutes", "The quietest place on Earth", "Restoring a 1989 laptop", "How sourdough actually works"),
    ContentType.LIVE to listOf("Chill chat + coffee", "Speedrun practice: any%", "Late night vinyl set", "Building a city, day 40", "Ranked grind to diamond"),
    ContentType.MUSIC to listOf("Harbour Lights", "Saltwater", "Low Orbit", "Paper Boats", "Glasshouse"),
    ContentType.COMIC to listOf("Iron Lantern", "The Last Orchard", "Moonlit Courier", "Clockwork Sea", "Ashes of Spring", "Paper Dragons"),
)

private fun seedOf(s: String) = s.hashCode().let { if (it < 0) -it else it }

private fun mock(id: String, type: ContentType, title: String, by: String, i: Int, seed: Int) = PlayItem(
    "proto", id, type, title, "https://example.com/$id", "c$i", by,
    (if (type == ContentType.MUSIC) ProtoBrowse.squares else ProtoBrowse.thumbs)[(i + seed) % 8],
    if (type == ContentType.LIVE || type == ContentType.COMIC) null else (180L + i * 97),
)

private fun itemsOf(s: ProtoSection, n: Int = 10): List<PlayItem> {
    val ts = titles.getValue(s.type)
    val seed = seedOf(s.id)
    val by = if (s.type == ContentType.COMIC) creators else people
    return List(n) { i -> mock("${s.id}/$i", s.type, ts[(i + seed) % ts.size], by[(i + seed) % by.size], i, seed) }
}

private val resultShapes = listOf("%s", "%s: Colored", "%s Party", "Return of %s", "%s Side Story", "%s (Official)", "Before %s", "%s Academy", "%s: Film Red", "%s Novel")

/** Mock results of [source] for [q]: a different count per source, so the counts read as real. */
private fun resultsOf(source: String, q: String, n: Int? = null): List<PlayItem> {
    val seed = seedOf(source)
    val count = n ?: (4 + seed % 14)
    val name = q.split(' ').joinToString(" ") { w -> w.replaceFirstChar { it.uppercase() } }
    val type = typeOfSource(source)
    val by = if (type == ContentType.COMIC) creators else people
    return List(count) { i -> mock("r/$source/$i", type, resultShapes[i % resultShapes.size].format(name), by[(i + seed) % by.size], i, seed) }
}

private fun sectionOf(id: String) = protoSections.first { it.id == id }

/** Browse below the search bar while no real search is showing. */
@Composable
internal fun ProtoExplore(width: Dp) {
    val p = ProtoBrowse
    val section = p.openSection
    val results = p.openResults
    val q = p.query
    when {
        section != null -> ProtoSectionPage(sectionOf(section), width)
        results != null && q != null -> ProtoResultsPage(results, q, width)
        else -> Column(Modifier.fillMaxSize()) {
            val page = p.openSource
            if (page != null && p.variant != 0) SourcePageHeader(page)
            else {
                TypeBar()
                if (p.variant == 0) SourceChips()
            }
            when {
                q != null -> when (p.variant) {
                    0 -> ResultsA(q, width)
                    1 -> ResultsB(q, width)
                    else -> ResultsC(q, width)
                }
                page != null && p.variant == 1 -> SourcePageB(page, width)
                page != null -> SourcePageC(page, width)
                p.variant == 0 && p.source != null -> SourceShelves(p.source!!, width)
                else -> TypeHome(width)
            }
        }
    }
    if (p.managing) ProtoManageShelves(width)
}

/** The extra top-bar action: edit which shelves show. */
@Composable
internal fun ProtoManageAction() {
    IconButton({ ProtoBrowse.managing = true }) { Icon(Icons.Default.Edit, "Manage shelves") }
}

@Composable
private fun TypeBar() {
    OverflowChipRow(listOf(ChipSegment(protoTypes.map { t ->
        RowChip(t, ProtoBrowse.type == t, pinned = true) {
            FilterChip(
                ProtoBrowse.type == t, { ProtoBrowse.type = t; ProtoBrowse.source = null; ProtoBrowse.resultSource = null }, { Text(typeName(t)) },
                leadingIcon = { Icon(typeIcon(t), null, Modifier.size(FilterChipDefaults.IconSize)) },
            )
        }
    })), Modifier.padding(vertical = Spacing.xs))
}

// A: a second row of chips, one per source of the type; picking one shows all its sections and scopes the search to it
@Composable
private fun SourceChips() {
    val p = ProtoBrowse
    val srcs = sourcesOf(p.type)
    if (srcs.size < 2) return
    OverflowChipRow(listOf(
        ChipSegment(listOf(RowChip("all", p.source == null, pinned = true) {
            FilterChip(p.source == null, { p.source = null }, { Text("All sources") })
        })),
        ChipSegment(srcs.map { s ->
            RowChip(s, p.source == s) {
                FilterChip(p.source == s, { p.source = if (p.source == s) null else s }, { Text(s) },
                    leadingIcon = { ExtensionIcon(s, null, FilterChipDefaults.IconSize) })
            }
        }, collapseRank = 0, title = "Sources", divider = true),
    ), Modifier.padding(bottom = Spacing.xs))
}

@Composable
private fun TypeHome(width: Dp) {
    val p = ProtoBrowse
    val shelves = p.pinned.map(::sectionOf).filter { it.type == p.type }
    val others = protoSections.count { it.type == p.type && it.id !in p.pinned }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 96.dp)) {
        if (p.variant == 2) item { SourceTiles() }
        items(shelves, key = { it.id }) { Shelf(it, width, sourceLink = p.variant != 0) }
        item { MoreShelvesRow(others) }
    }
}

// C: the type's sources as tiles above the shelves, each opening the source's own page
@Composable
private fun SourceTiles() {
    val p = ProtoBrowse
    val margin = LocalGridMargin.current
    Text("Sources", Modifier.padding(start = margin, top = Spacing.md), style = MaterialTheme.typography.titleMedium)
    LazyRow(contentPadding = PaddingValues(horizontal = margin, vertical = Spacing.sm), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        items(sourcesOf(p.type)) { s ->
            Surface({ p.openSource = s }, shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                Row(Modifier.padding(horizontal = Spacing.md, vertical = Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
                    ExtensionIcon(s, null, 36.dp)
                    Spacer(Modifier.width(Spacing.md))
                    Column {
                        Text(s, style = MaterialTheme.typography.titleSmall)
                        Text("${sectionsOf(s).size} sections", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Spacer(Modifier.width(Spacing.xs))
                    Icon(Icons.Default.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun MoreShelvesRow(others: Int) {
    val margin = LocalGridMargin.current
    Row(Modifier.fillMaxWidth().padding(horizontal = margin, vertical = Spacing.lg), verticalAlignment = Alignment.CenterVertically) {
        Text(
            if (others == 0) "Every section is on a shelf" else "$others more sections you can pin",
            Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedButton({ ProtoBrowse.managing = true }) {
            Icon(Icons.Default.Edit, null, Modifier.size(18.dp)); Spacer(Modifier.width(Spacing.sm)); Text("Manage shelves")
        }
    }
}

/** A shelf header: title, the source under it, and a trailing action. [sourceLink]: the source name opens its page. */
@Composable
private fun ShelfHeader(title: String, source: String?, sourceLink: Boolean, trailing: @Composable () -> Unit) {
    val margin = LocalGridMargin.current
    Row(Modifier.fillMaxWidth().padding(start = margin, end = Spacing.sm, top = Spacing.lg), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            if (source != null) Row(
                (if (sourceLink) Modifier.clickable { ProtoBrowse.openSource = source } else Modifier).padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ExtensionIcon(source, null, 16.dp)
                Spacer(Modifier.width(Spacing.xs))
                Text(source, style = MaterialTheme.typography.bodySmall, color = if (sourceLink) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                if (sourceLink) Icon(Icons.Default.ChevronRight, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
            }
        }
        trailing()
    }
}

@Composable
private fun ShelfRow(items: List<PlayItem>, type: ContentType, width: Dp) {
    val margin = LocalGridMargin.current
    val portrait = type == ContentType.COMIC
    val cardW = when {
        portrait || type == ContentType.MUSIC -> if (width < 600.dp) 132.dp else 160.dp
        else -> if (width < 600.dp) 260.dp else 300.dp
    }
    val layout = remember(cardW) { GridLayout(FeedDensity(columns = 1), cardW + Spacing.sm * 2, fixedColumns = 1) }
    LazyRow(contentPadding = PaddingValues(horizontal = maxOf(0.dp, margin - Spacing.sm))) {
        items(items, key = { it.itemId }) { item ->
            Box(Modifier.width(cardW + Spacing.sm * 2)) { MediaEntry(item, {}, layout, meta = item.creatorName, portrait = portrait) }
        }
    }
}

@Composable
private fun Shelf(s: ProtoSection, width: Dp, sourceLink: Boolean, showSource: Boolean = true) = Column(Modifier.fillMaxWidth()) {
    ShelfHeader(s.title, if (showSource) s.source else null, sourceLink) { TextButton({ ProtoBrowse.openSection = s.id }) { Text("See all") } }
    ShelfRow(itemsOf(s), s.type, width)
}

// A, one source picked: every section of it as a shelf, pinned or not, each with its pin
@Composable
private fun SourceShelves(source: String, width: Dp) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 96.dp)) {
        items(sectionsOf(source), key = { it.id }) { s ->
            Column {
                ShelfHeader(s.title, null, false) {
                    PinButton(s.id)
                    TextButton({ ProtoBrowse.openSection = s.id }) { Text("See all") }
                }
                ShelfRow(itemsOf(s), s.type, width)
            }
        }
    }
}

@Composable
private fun PinButton(id: String) {
    val p = ProtoBrowse
    val pinned = id in p.pinned
    IconButton({ if (pinned) p.pinned.remove(id) else p.pinned.add(id) }) {
        Icon(if (pinned) Icons.Default.PushPin else Icons.Outlined.PushPin, if (pinned) "Unpin shelf" else "Pin shelf",
            tint = if (pinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

// ---------- source pages (B, C) ----------
@Composable
private fun SourcePageHeader(source: String) {
    val p = ProtoBrowse
    Row(Modifier.fillMaxWidth().padding(horizontal = Spacing.xs, vertical = Spacing.xs), verticalAlignment = Alignment.CenterVertically) {
        IconButton({ p.openSource = null; p.pageSection = null; p.query = null }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
        ExtensionIcon(source, null, 40.dp)
        Spacer(Modifier.width(Spacing.md))
        Column(Modifier.weight(1f)) {
            Text(source, style = MaterialTheme.typography.titleLarge)
            Text("${typeName(typeOfSource(source))} · ${sectionsOf(source).size} sections", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

// B: the source's sections as chips over one grid, as the source's own Browse
@Composable
private fun SourcePageB(source: String, width: Dp) = Column(Modifier.fillMaxSize()) {
    val p = ProtoBrowse
    val secs = sectionsOf(source)
    val picked = p.pageSection ?: secs.first().id
    OverflowChipRow(listOf(ChipSegment(secs.map { s ->
        RowChip(s.id, picked == s.id) {
            FilterChip(picked == s.id, { p.pageSection = s.id }, { Text(s.title) }, trailingIcon = if (s.id in p.pinned) ({
                Icon(Icons.Default.PushPin, "Pinned", Modifier.size(FilterChipDefaults.IconSize))
            }) else null)
        }
    }, collapseRank = 0, title = "Sections")), Modifier.padding(bottom = Spacing.xs))
    val sec = sectionOf(picked)
    val layout = gridLayout(FeedDensity.AUTO, width)
    MediaGrid(layout) {
        items(itemsOf(sec, 24), key = { it.itemId }) { MediaEntry(it, {}, layout, meta = it.creatorName, portrait = sec.type == ContentType.COMIC) }
        item(span = { GridItemSpan(maxLineSpan) }) { Spacer(Modifier.height(96.dp)) }
    }
}

// C: the pinned sections of the source open as shelves; the rest are chips that open the section's page, where it can be pinned
@Composable
private fun SourcePageC(source: String, width: Dp) = Column(Modifier.fillMaxSize()) {
    val p = ProtoBrowse
    val secs = sectionsOf(source)
    val pinned = p.pinned.filter { id -> secs.any { it.id == id } }.map(::sectionOf)
    val rest = secs.filter { it.id !in p.pinned }
    if (rest.isNotEmpty()) OverflowChipRow(listOf(ChipSegment(rest.map { s ->
        RowChip(s.id, false) {
            FilterChip(false, { p.openSection = s.id }, { Text(s.title) },
                trailingIcon = { Icon(Icons.Default.ChevronRight, null, Modifier.size(FilterChipDefaults.IconSize)) })
        }
    }, collapseRank = 0, title = "More sections")), Modifier.padding(bottom = Spacing.xs))
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 96.dp)) {
        if (pinned.isEmpty()) item {
            Text("Pin a section to keep it open here and on " + typeName(typeOfSource(source)) + ".",
                Modifier.padding(LocalGridMargin.current), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        items(pinned, key = { it.id }) { s ->
            Column {
                ShelfHeader(s.title, null, false) {
                    PinButton(s.id)
                    TextButton({ p.openSection = s.id }) { Text("See all") }
                }
                ShelfRow(itemsOf(s), s.type, width)
            }
        }
    }
}

// ---------- results ----------
@Composable
private fun ResultsHead(q: String, total: Int) {
    val p = ProtoBrowse
    val margin = LocalGridMargin.current
    val where = (p.openSource ?: p.source) ?: typeName(p.type).lowercase()
    Row(Modifier.fillMaxWidth().padding(start = margin, end = Spacing.sm, top = Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
        Text("$total results for “$q” in $where", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        TextButton({}) { Text("Search everywhere") }
    }
}

private fun scopeSources(): List<String> = (ProtoBrowse.openSource ?: ProtoBrowse.source)?.let { listOf(it) } ?: sourcesOf(ProtoBrowse.type)

// A: one shelf per source, in source order; one source in scope: a plain grid
@Composable
private fun ResultsA(q: String, width: Dp) {
    val srcs = scopeSources()
    if (srcs.size == 1) return ResultsGrid(q, srcs.single(), width)
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 96.dp)) {
        item { ResultsHead(q, srcs.sumOf { resultsOf(it, q).size }) }
        items(srcs) { s ->
            val r = resultsOf(s, q)
            Column {
                ShelfHeader(s, null, false) { TextButton({ ProtoBrowse.openResults = s }) { Text("See all ${r.size}") } }
                ShelfRow(r, typeOfSource(s), width)
            }
        }
    }
}

@Composable
private fun ResultsGrid(q: String, source: String, width: Dp) {
    val r = resultsOf(source, q, 24)
    val layout = gridLayout(FeedDensity.AUTO, width)
    MediaGrid(layout) {
        item(span = { GridItemSpan(maxLineSpan) }) { ResultsHead(q, r.size) }
        items(r, key = { it.itemId }) { MediaEntry(it, {}, layout, meta = it.creatorName, portrait = it.type == ContentType.COMIC) }
        item(span = { GridItemSpan(maxLineSpan) }) { Spacer(Modifier.height(96.dp)) }
    }
}

// B: one grid; source chips with counts filter it
@Composable
private fun ResultsB(q: String, width: Dp) = Column(Modifier.fillMaxSize()) {
    val p = ProtoBrowse
    val srcs = scopeSources()
    if (srcs.size > 1) OverflowChipRow(listOf(
        ChipSegment(listOf(RowChip("all", p.resultSource == null, pinned = true) {
            FilterChip(p.resultSource == null, { p.resultSource = null }, { Text("All · ${srcs.sumOf { resultsOf(it, q).size }}") })
        })),
        ChipSegment(srcs.map { s ->
            RowChip(s, p.resultSource == s) {
                FilterChip(p.resultSource == s, { p.resultSource = s }, { Text("$s · ${resultsOf(s, q).size}") },
                    leadingIcon = { ExtensionIcon(s, null, FilterChipDefaults.IconSize) })
            }
        }, collapseRank = 0, title = "Sources", divider = true),
    ), Modifier.padding(bottom = Spacing.xs))
    val shown = p.resultSource?.let { listOf(it) } ?: srcs
    val lists = shown.map { resultsOf(it, q) }
    // why: the sources take turns, so the first screen shows every source
    val merged = (0 until (lists.maxOfOrNull { it.size } ?: 0)).flatMap { i -> lists.mapNotNull { it.getOrNull(i) } }
    val layout = gridLayout(FeedDensity.AUTO, width)
    MediaGrid(layout) {
        item(span = { GridItemSpan(maxLineSpan) }) { ResultsHead(q, merged.size) }
        items(merged, key = { it.itemId }) { item ->
            val src = item.itemId.split('/')[1]
            MediaEntry(item, {}, layout, meta = item.creatorName, source = SourceBadge(src, null), portrait = item.type == ContentType.COMIC)
        }
        item(span = { GridItemSpan(maxLineSpan) }) { Spacer(Modifier.height(96.dp)) }
    }
}

// C: a list grouped by source, the first rows of each with "See all"
@Composable
private fun ResultsC(q: String, width: Dp) {
    val srcs = scopeSources()
    val list = gridLayout(FeedDensity.LIST, width)
    MediaGrid(list) {
        item(span = { GridItemSpan(maxLineSpan) }) { ResultsHead(q, srcs.sumOf { resultsOf(it, q).size }) }
        srcs.forEach { s ->
            val r = resultsOf(s, q)
            item(key = "h/$s", span = { GridItemSpan(maxLineSpan) }) {
                Row(Modifier.fillMaxWidth().padding(start = LocalGridMargin.current, end = Spacing.sm, top = Spacing.lg), verticalAlignment = Alignment.CenterVertically) {
                    ExtensionIcon(s, null, 24.dp)
                    Spacer(Modifier.width(Spacing.sm))
                    Text(s, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    TextButton({ ProtoBrowse.openResults = s }) { Text("See all ${r.size}") }
                }
            }
            items(r.take(if (srcs.size == 1) 24 else 3), key = { it.itemId }) { MediaEntry(it, {}, list, meta = it.creatorName) }
        }
        item(span = { GridItemSpan(maxLineSpan) }) { Spacer(Modifier.height(96.dp)) }
    }
}

@Composable
private fun ProtoResultsPage(source: String, q: String, width: Dp) = Column(Modifier.fillMaxSize()) {
    Row(Modifier.fillMaxWidth().padding(horizontal = Spacing.xs, vertical = Spacing.xs), verticalAlignment = Alignment.CenterVertically) {
        IconButton({ ProtoBrowse.openResults = null }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
        ExtensionIcon(source, null, 32.dp)
        Spacer(Modifier.width(Spacing.md))
        Text("“$q” in $source", style = MaterialTheme.typography.titleLarge)
    }
    val layout = gridLayout(FeedDensity.AUTO, width)
    MediaGrid(layout) {
        items(resultsOf(source, q), key = { it.itemId }) { MediaEntry(it, {}, layout, meta = it.creatorName, portrait = it.type == ContentType.COMIC) }
        item(span = { GridItemSpan(maxLineSpan) }) { Spacer(Modifier.height(96.dp)) }
    }
}

@Composable
private fun ProtoSectionPage(s: ProtoSection, width: Dp) = Column(Modifier.fillMaxSize()) {
    Row(Modifier.fillMaxWidth().padding(horizontal = Spacing.xs, vertical = Spacing.xs), verticalAlignment = Alignment.CenterVertically) {
        IconButton({ ProtoBrowse.openSection = null }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
        Column(Modifier.weight(1f)) {
            Text(s.title, style = MaterialTheme.typography.titleLarge)
            Text("${s.source} · ${typeName(s.type)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        PinButton(s.id)
    }
    val layout = gridLayout(FeedDensity.AUTO, width)
    MediaGrid(layout) {
        items(itemsOf(s, 24), key = { it.itemId }) { MediaEntry(it, {}, layout, meta = it.creatorName, portrait = s.type == ContentType.COMIC) }
        item(span = { GridItemSpan(maxLineSpan) }) { Spacer(Modifier.height(96.dp)) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProtoManageShelves(width: Dp) {
    val close = { ProtoBrowse.managing = false }
    val body: @Composable (Modifier) -> Unit = { m ->
        Column(m) {
            Text("Shelves", style = MaterialTheme.typography.headlineSmall)
            Text("Pin the sections you want on Browse. Each type shows its pinned shelves in this order.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Column(Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState()).padding(top = Spacing.md)) {
                protoTypes.forEach { t ->
                    SectionHeader(typeName(t), inset = 0.dp)
                    protoSections.filter { it.type == t }.sortedBy { ProtoBrowse.pinned.indexOf(it.id).let { i -> if (i < 0) Int.MAX_VALUE else i } }.forEach { s ->
                        val pinned = s.id in ProtoBrowse.pinned
                        Row(
                            Modifier.fillMaxWidth().clickable { if (pinned) ProtoBrowse.pinned.remove(s.id) else ProtoBrowse.pinned.add(s.id) }.padding(vertical = Spacing.sm),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            ExtensionIcon(s.source, null, 32.dp)
                            Spacer(Modifier.width(Spacing.md))
                            Column(Modifier.weight(1f)) {
                                Text(s.title, style = MaterialTheme.typography.bodyLarge)
                                Text(s.source, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Icon(if (pinned) Icons.Default.PushPin else Icons.Outlined.PushPin, null, tint = if (pinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                            if (pinned) { Spacer(Modifier.width(Spacing.sm)); Icon(Icons.Default.DragHandle, "Reorder", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                        }
                    }
                }
            }
            HorizontalDivider()
            Row(Modifier.fillMaxWidth().padding(top = Spacing.sm), horizontalArrangement = Arrangement.End) { TextButton(close) { Text("Done") } }
        }
    }
    if (width >= 600.dp) BasicAlertDialog(close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.width(560.dp), shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainerHigh) { body(Modifier.padding(Spacing.xl)) }
    } else ModalBottomSheet(close) { body(Modifier.padding(horizontal = Spacing.gutter).padding(bottom = Spacing.xxl)) }
}

@Composable
internal fun ProtoBrowseSwitcher(modifier: Modifier) {
    Surface(modifier.padding(Spacing.lg).shadow(8.dp, CircleShape), shape = CircleShape, color = Color(0xFFFFD54F), contentColor = Color.Black) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val n = ProtoBrowse.names.size
            val go = { d: Int -> val q = ProtoBrowse.query; val t = ProtoBrowse.type; ProtoBrowse.reset((ProtoBrowse.variant + n + d) % n); ProtoBrowse.query = q; ProtoBrowse.type = t }
            IconButton({ go(-1) }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Previous variant") }
            Text("PROTO " + ProtoBrowse.names[ProtoBrowse.variant], style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, maxLines = 1)
            IconButton({ go(1) }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Next variant") }
        }
    }
}

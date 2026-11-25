// PROTOTYPE, throwaway: three variants of Browse's Explore view (no query), switched by the floating bar at the bottom.
// A: type bar + shelves per section + pinned shelves; B: type bar + one grid per type with section chips; C: pinned shelves only, no type split.
// Mock sections and items, no mutations beyond in-memory pins. Lives on proto/browse-shelves only.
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
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.runtime.rememberCoroutineScope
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
import kotlinx.coroutines.launch

/** PROTOTYPE switch and in-memory state. */
public object ProtoBrowse {
    public val names: List<String> = listOf("A · Types + shelves + pins", "B · Types + one grid", "C · Pinned shelves only")
    public var variant: Int by mutableIntStateOf(0)
    /** Mock thumbnails; the shots set them to fixture images (16:9 and square). */
    public var thumbs: List<String?> = List(8) { null }
    public var squares: List<String?> = List(8) { null }
    public var type: ContentType by mutableStateOf(ContentType.VIDEO)
    public var managing: Boolean by mutableStateOf(false)
    public var openSection: String? by mutableStateOf(null)
    /** B's picked section within the type; null = all of the type. */
    public var bSection: String? by mutableStateOf(null)
    public val pinned: MutableList<String> = mutableStateListOf("yt/trending", "tw/chatting", "md/updated", "ytm/charts", "kick/top", "bili/popular")
}

internal class ProtoSection(val id: String, val source: String, val title: String, val type: ContentType)

private val protoSections = listOf(
    ProtoSection("yt/trending", "YouTube", "Trending", ContentType.VIDEO),
    ProtoSection("yt/gaming", "YouTube", "Gaming", ContentType.VIDEO),
    ProtoSection("bili/popular", "Bilibili", "Popular", ContentType.VIDEO),
    ProtoSection("pt/recent", "PeerTube", "Recently added", ContentType.VIDEO),
    ProtoSection("od/new", "Odysee", "New", ContentType.VIDEO),
    ProtoSection("tw/chatting", "Twitch", "Just Chatting", ContentType.LIVE),
    ProtoSection("tw/games", "Twitch", "Top games", ContentType.LIVE),
    ProtoSection("kick/top", "Kick", "Top live", ContentType.LIVE),
    ProtoSection("yt/live", "YouTube", "Live now", ContentType.LIVE),
    ProtoSection("ytm/charts", "YouTube Music", "Charts", ContentType.MUSIC),
    ProtoSection("ytm/new", "YouTube Music", "New releases", ContentType.MUSIC),
    ProtoSection("md/updated", "MangaDex", "Recently updated", ContentType.COMIC),
    ProtoSection("md/popular", "MangaDex", "Popular", ContentType.COMIC),
)

private val protoTypes = listOf(ContentType.VIDEO, ContentType.LIVE, ContentType.MUSIC, ContentType.COMIC)

private fun typeName(t: ContentType) = when (t) {
    ContentType.VIDEO -> "Videos"; ContentType.LIVE -> "Live"; ContentType.MUSIC -> "Music"; ContentType.COMIC -> "Comics"; ContentType.PODCAST -> "Podcasts"
}

private fun typeIcon(t: ContentType): ImageVector = when (t) {
    ContentType.LIVE -> Icons.Default.LiveTv; ContentType.MUSIC -> Icons.Default.MusicNote; ContentType.COMIC -> Icons.AutoMirrored.Filled.MenuBook
    else -> Icons.Default.VideoLibrary
}

private val creators = mapOf(
    "YouTube" to listOf("Retro Bytes", "Linus Tech Notes", "Cozy Kitchen", "Night Owl Science"),
    "Bilibili" to listOf("Lantern Studio", "Pixel Garden", "Mochi Talks"),
    "PeerTube" to listOf("Framasoft", "Open Lab"), "Odysee" to listOf("Quiet Woods", "Sky Notes"),
    "Twitch" to listOf("pixelqueen", "slowrunner", "coffeecat", "nightdj"), "Kick" to listOf("arenafox", "lofi_lou", "kartking"),
    "YouTube Music" to listOf("Neon Harbor", "Slow Tide", "Paper Moons"), "MangaDex" to listOf("Ch. 112", "Ch. 48", "Vol. 3 Ch. 21"),
)

private val titles = mapOf(
    ContentType.VIDEO to listOf("Building a 6502 computer on a breadboard", "Why old CRTs still look better", "One-pan pasta in 15 minutes", "The quietest place on Earth", "Restoring a 1989 laptop", "How sourdough actually works"),
    ContentType.LIVE to listOf("Chill chat + coffee", "Speedrun practice: any%", "Late night vinyl set", "Building a city, day 40", "Ranked grind to diamond"),
    ContentType.MUSIC to listOf("Harbour Lights", "Saltwater", "Low Orbit", "Paper Boats", "Glasshouse"),
    ContentType.COMIC to listOf("Iron Lantern", "The Last Orchard", "Moonlit Courier", "Clockwork Sea", "Ashes of Spring"),
)

private fun itemsOf(s: ProtoSection, n: Int = 10): List<PlayItem> {
    val ts = titles.getValue(s.type)
    val cs = creators.getValue(s.source)
    val seed = s.id.hashCode().let { if (it < 0) -it else it }
    return List(n) { i ->
        val square = s.type == ContentType.MUSIC
        PlayItem(
            "proto", "${s.id}/$i", s.type, ts[(i + seed) % ts.size], "https://example.com/${s.id}/$i", "c$i", cs[(i + seed) % cs.size],
            (if (square) ProtoBrowse.squares else ProtoBrowse.thumbs)[(i + seed) % 8], if (s.type == ContentType.LIVE) null else (180L + i * 97),
        )
    }
}

private fun sectionOf(id: String) = protoSections.first { it.id == id }

/** The Explore view while no search is showing. */
@Composable
internal fun ProtoExplore(width: Dp) {
    val open = ProtoBrowse.openSection
    if (open != null) ProtoSectionPage(sectionOf(open), width)
    else when (ProtoBrowse.variant) {
        0 -> VariantA(width)
        1 -> VariantB(width)
        else -> VariantC(width)
    }
    if (ProtoBrowse.managing) ProtoManageShelves(width, byType = ProtoBrowse.variant == 0)
}

/** The extra top-bar action of A and C: edit which shelves show. */
@Composable
internal fun ProtoManageAction() {
    if (ProtoBrowse.variant == 1) return
    IconButton({ ProtoBrowse.managing = true }) { Icon(Icons.Default.Edit, "Manage shelves") }
}

@Composable
private fun TypeBar() {
    OverflowChipRow(listOf(ChipSegment(protoTypes.map { t ->
        RowChip(t, ProtoBrowse.type == t, pinned = true) {
            FilterChip(
                ProtoBrowse.type == t, { ProtoBrowse.type = t; ProtoBrowse.bSection = null }, { Text(typeName(t)) },
                leadingIcon = { Icon(typeIcon(t), null, Modifier.size(FilterChipDefaults.IconSize)) },
            )
        }
    })), Modifier.padding(vertical = Spacing.xs))
}

// ---------- A ----------
@Composable
private fun VariantA(width: Dp) = Column(Modifier.fillMaxSize()) {
    TypeBar()
    val shelves = ProtoBrowse.pinned.map(::sectionOf).filter { it.type == ProtoBrowse.type }
    val others = protoSections.count { it.type == ProtoBrowse.type && it.id !in ProtoBrowse.pinned }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 96.dp)) {
        items(shelves, key = { it.id }) { Shelf(it, width, showType = false) }
        item { MoreShelvesRow(others) }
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

@Composable
private fun Shelf(s: ProtoSection, width: Dp, showType: Boolean) = Column(Modifier.fillMaxWidth()) {
    val margin = LocalGridMargin.current
    Row(Modifier.fillMaxWidth().padding(start = margin, end = Spacing.sm, top = Spacing.lg), verticalAlignment = Alignment.CenterVertically) {
        if (showType) {
            Icon(typeIcon(s.type), null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(Spacing.sm))
        }
        Column(Modifier.weight(1f)) {
            Text(s.title, style = MaterialTheme.typography.titleMedium)
            Row(verticalAlignment = Alignment.CenterVertically) {
                ExtensionIcon(s.source, null, 16.dp)
                Spacer(Modifier.width(Spacing.xs))
                Text(s.source, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        TextButton({ ProtoBrowse.openSection = s.id }) { Text("See all") }
    }
    val portrait = s.type == ContentType.COMIC
    val square = s.type == ContentType.MUSIC
    val cardW = when {
        portrait || square -> if (width < 600.dp) 140.dp else 168.dp
        else -> if (width < 600.dp) 260.dp else 300.dp
    }
    val layout = remember(cardW) { GridLayout(FeedDensity(columns = 1), cardW + Spacing.sm * 2, fixedColumns = 1) }
    LazyRow(contentPadding = PaddingValues(horizontal = maxOf(0.dp, margin - Spacing.sm))) {
        items(itemsOf(s), key = { it.itemId }) { item ->
            Box(Modifier.width(cardW + Spacing.sm * 2)) {
                MediaEntry(item, {}, layout, meta = item.creatorName, portrait = portrait)
            }
        }
    }
}

// ---------- B ----------
@Composable
private fun VariantB(width: Dp) = Column(Modifier.fillMaxSize()) {
    TypeBar()
    val secs = protoSections.filter { it.type == ProtoBrowse.type }
    OverflowChipRow(listOf(
        ChipSegment(listOf(RowChip("all", ProtoBrowse.bSection == null, pinned = true) {
            FilterChip(ProtoBrowse.bSection == null, { ProtoBrowse.bSection = null }, { Text("All") })
        })),
        ChipSegment(secs.map { s ->
            RowChip(s.id, ProtoBrowse.bSection == s.id) {
                FilterChip(
                    ProtoBrowse.bSection == s.id, { ProtoBrowse.bSection = s.id }, { Text(s.title) },
                    leadingIcon = { ExtensionIcon(s.source, null, FilterChipDefaults.IconSize) },
                )
            }
        }, collapseRank = 0, title = "Sections", divider = true),
    ), Modifier.padding(bottom = Spacing.xs))
    val shown = ProtoBrowse.bSection?.let { listOf(sectionOf(it)) } ?: secs
    // why: under "All" each section contributes in turn, so one source cannot crowd out the rest
    val merged = shown.map { itemsOf(it, 8) }.let { ls -> (0 until 8).flatMap { i -> ls.map { it[i] } } }
    val layout = gridLayout(FeedDensity.AUTO, width)
    MediaGrid(layout) {
        items(merged, key = { it.itemId }) { item ->
            val sec = sectionOf(item.itemId.substringBeforeLast('/'))
            MediaEntry(item, {}, layout, meta = item.creatorName, source = SourceBadge(sec.source, null), portrait = item.type == ContentType.COMIC)
        }
        item(span = { GridItemSpan(maxLineSpan) }) { Spacer(Modifier.height(96.dp)) }
    }
}

// ---------- C ----------
@Composable
private fun VariantC(width: Dp) = Column(Modifier.fillMaxSize()) {
    val shelves = ProtoBrowse.pinned.map(::sectionOf)
    // why: a jump strip stands in for the type bar: one tap scrolls to a pinned shelf, whatever its type
    val margin = LocalGridMargin.current
    val state = rememberLazyListState()
    val scope = rememberCoroutineScope()
    LazyRow(contentPadding = PaddingValues(horizontal = margin), horizontalArrangement = Arrangement.spacedBy(Spacing.sm), modifier = Modifier.padding(vertical = Spacing.xs)) {
        items(shelves, key = { "jump/" + it.id }) { s ->
            FilterChip(false, { scope.launch { state.animateScrollToItem(shelves.indexOf(s)) } }, { Text(s.title) },
                leadingIcon = { Icon(typeIcon(s.type), null, Modifier.size(FilterChipDefaults.IconSize)) })
        }
    }
    LazyColumn(Modifier.fillMaxSize(), state, contentPadding = PaddingValues(bottom = 96.dp)) {
        items(shelves, key = { it.id }) { Shelf(it, width, showType = true) }
        item { MoreShelvesRow(protoSections.size - shelves.size) }
    }
}

// ---------- shared ----------
@Composable
private fun ProtoSectionPage(s: ProtoSection, width: Dp) = Column(Modifier.fillMaxSize()) {
    Row(Modifier.fillMaxWidth().padding(horizontal = Spacing.xs, vertical = Spacing.xs), verticalAlignment = Alignment.CenterVertically) {
        IconButton({ ProtoBrowse.openSection = null }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
        Column(Modifier.weight(1f)) {
            Text(s.title, style = MaterialTheme.typography.titleLarge)
            Text("${s.source} · ${typeName(s.type)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        val pinned = s.id in ProtoBrowse.pinned
        IconButton({ if (pinned) ProtoBrowse.pinned.remove(s.id) else ProtoBrowse.pinned.add(s.id) }) {
            Icon(if (pinned) Icons.Default.PushPin else Icons.Outlined.PushPin, if (pinned) "Unpin shelf" else "Pin shelf")
        }
    }
    val layout = gridLayout(FeedDensity.AUTO, width)
    MediaGrid(layout) {
        items(itemsOf(s, 24), key = { it.itemId }) { MediaEntry(it, {}, layout, meta = it.creatorName, portrait = s.type == ContentType.COMIC) }
        item(span = { GridItemSpan(maxLineSpan) }) { Spacer(Modifier.height(96.dp)) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProtoManageShelves(width: Dp, byType: Boolean) {
    val close = { ProtoBrowse.managing = false }
    val body: @Composable (Modifier) -> Unit = { m ->
        Column(m) {
            Text("Shelves", style = MaterialTheme.typography.headlineSmall)
            Text(
                if (byType) "Pin the sections you want on Browse. Each type shows its pinned shelves in this order." else "Pin the sections you want on Browse, in the order they show.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Column(Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState()).padding(top = Spacing.md)) {
                val groups = if (byType) protoTypes.map { t -> typeName(t) to protoSections.filter { it.type == t } }
                else listOf("Pinned" to ProtoBrowse.pinned.map(::sectionOf), "Not pinned" to protoSections.filter { it.id !in ProtoBrowse.pinned })
                groups.forEach { (head, secs) ->
                    SectionHeader(head, inset = 0.dp)
                    val ordered = secs.sortedBy { ProtoBrowse.pinned.indexOf(it.id).let { i -> if (i < 0) Int.MAX_VALUE else i } }
                    ordered.forEach { s ->
                        val pinned = s.id in ProtoBrowse.pinned
                        Row(
                            Modifier.fillMaxWidth().clickable { if (pinned) ProtoBrowse.pinned.remove(s.id) else ProtoBrowse.pinned.add(s.id) }.padding(vertical = Spacing.sm),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            ExtensionIcon(s.source, null, 32.dp)
                            Spacer(Modifier.width(Spacing.md))
                            Column(Modifier.weight(1f)) {
                                Text(s.title, style = MaterialTheme.typography.bodyLarge)
                                Text(if (byType) s.source else "${s.source} · ${typeName(s.type)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
            val go = { d: Int -> ProtoBrowse.variant = (ProtoBrowse.variant + n + d) % n; ProtoBrowse.openSection = null; ProtoBrowse.managing = false }
            IconButton({ go(-1) }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Previous variant") }
            Text("PROTO " + ProtoBrowse.names[ProtoBrowse.variant], style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, maxLines = 1)
            IconButton({ go(1) }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Next variant") }
        }
    }
}

// PROTOTYPE (series volumes), throwaway: three layouts of a comic's chapters grouped by volume on the series page, switched by the
// floating bar at the bottom. Mock volumes and chapters, no mutations. Lives on proto/series-volumes only.
package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.core.library.FeedDensity
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType

/** PROTOTYPE switch: the variant shown (0 = A); [on] false shows today's page. */
public object ProtoVolumes {
    public val names: List<String> = listOf("A · Volume cards", "B · Volume shelf", "C · Number tiles", "Today")
    public var variant: Int by mutableIntStateOf(0)
    /** Mock volume covers; the shots set them to fixture images. */
    public var covers: List<String?> = listOf(null)
    /** Volumes expanded in A, by number (0 = no volume); the one being read starts open. */
    internal val open = mutableStateMapOf(4 to true)
    internal var selected: Int by mutableIntStateOf(4)
    val on: Boolean get() = variant < 3
}

internal class PCh(val n: Int, val title: String, val date: String, val pages: Int, val read: Boolean, val page: Int?, val downloaded: Boolean)
internal class PVol(val number: Int, val chapters: List<PCh>) {
    val read get() = chapters.count { it.read }
    val done get() = read == chapters.size
    val reading get() = chapters.any { it.page != null }
    val downloaded get() = chapters.count { it.downloaded }
    val name get() = if (number == 0) "No volume" else "Volume $number"
    val short get() = if (number == 0) "New" else "Vol. $number"
    val range get() = "Ch. ${chapters.first().n}–${chapters.last().n}"
}

private val words = listOf("The Gate", "Ash Market", "Night Shift", "Old Debts", "Iron Vow", "The Drop", "Low Tide", "Glass Hands", "Second Wind", "Paper Crown", "Long Road", "Smoke", "Rivals", "The Bridge", "Ember", "Undertow", "Home", "Fault Lines", "Last Light", "Echoes", "The Vault", "Stormfront", "Thaw", "New Moon")
private val months = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

/** Nine volumes of 8 to 11 chapters, then the chapters not yet in a volume; read up to 33, reading 34, volumes 4 and 5 downloaded. */
internal val protoVols: List<PVol> by lazy {
    val sizes = listOf(9, 10, 8, 11, 10, 9, 10, 11, 8, 6)
    var n = 0
    sizes.mapIndexed { i, size ->
        PVol(if (i == sizes.lastIndex) 0 else i + 1, (1..size).map {
            n++
            val m = n / 2
            PCh(n, words[(n * 7) % words.size], "${months[m % 12]} ${2021 + m / 12}", 36 + (n * 5) % 12, n <= 33, if (n == 34) 12 else null, i == 3 || i == 4)
        })
    }
}

private fun cover(v: PVol): String? = ProtoVolumes.covers.let { it.getOrNull(v.number % it.size.coerceAtLeast(1)) }

/** The grid the prototype lays out in: A and C put volume cards two across on a wide pane, B one full-width block. */
@Composable
internal fun protoVolumesLayout(width: Dp): GridLayout =
    GridLayout(FeedDensity.AUTO, width, margin = LocalGridMargin.current, fixedColumns = if (ProtoVolumes.variant != 1 && width >= 840.dp) 2 else 1)

internal fun LazyGridScope.protoVolumes(layout: GridLayout) {
    when (ProtoVolumes.variant) {
        0 -> volumeCards(layout)
        1 -> item(key = "shelf", span = { GridItemSpan(maxLineSpan) }) { VolumeShelf(layout) }
        else -> numberTiles(layout)
    }
    // why: room under the last volume for the floating prototype bar
    item(key = "proto-pad", span = { GridItemSpan(maxLineSpan) }) { Spacer(Modifier.height(88.dp)) }
}

@Composable
private fun SummaryRow(layout: GridLayout, trailing: @Composable () -> Unit = {}) {
    val total = protoVols.sumOf { it.chapters.size }
    Row(Modifier.fillMaxWidth().padding(start = layout.inset + Spacing.sm, end = layout.inset, top = Spacing.lg, bottom = Spacing.xs), verticalAlignment = Alignment.CenterVertically) {
        Text("${protoVols.size - 1} volumes · $total chapters · 33 read", Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        trailing()
    }
}

/** Read count as text and a thin bar; a finished volume shows a check instead. */
@Composable
private fun VolumeProgress(v: PVol, modifier: Modifier = Modifier) {
    Column(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (v.done) Icon(Icons.Default.CheckCircle, null, Modifier.size(14.dp).padding(end = 2.dp), tint = MaterialTheme.colorScheme.primary)
            Text(
                when { v.done -> "Read"; v.reading -> "Reading · ${v.read} of ${v.chapters.size}"; v.read == 0 -> "${v.chapters.size} unread"; else -> "${v.read} of ${v.chapters.size} read" },
                style = MaterialTheme.typography.bodySmall,
                color = if (v.reading) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (v.downloaded > 0) {
                Icon(Icons.Default.DownloadDone, "Downloaded", Modifier.padding(start = Spacing.sm).size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (!v.done && v.read > 0) LinearProgressIndicator(
            { (v.read + 0.3f) / v.chapters.size }, Modifier.padding(top = Spacing.xs).fillMaxWidth().height(Sizes.progressBar),
            drawStopIndicator = {}, gapSize = 0.dp,
        )
    }
}

/** One chapter as a dense line: number, title, date or the page reached, and its download state. */
@Composable
private fun ChapterLine(c: PCh, inset: Dp = Spacing.lg) {
    val dim = if (c.read) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
    Row(
        Modifier.fillMaxWidth().clickable {}.heightIn(min = 56.dp).padding(start = inset, end = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("${c.n}", Modifier.width(40.dp), style = MaterialTheme.typography.titleSmall, color = if (c.page != null) MaterialTheme.colorScheme.primary else dim)
        Column(Modifier.weight(1f)) {
            Text(c.title, style = MaterialTheme.typography.bodyLarge, color = dim, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                if (c.page != null) "Reading · p. ${c.page}/${c.pages}" else "${c.date} · ${c.pages} pages",
                style = MaterialTheme.typography.bodySmall,
                color = if (c.page != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (c.downloaded) Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) { Icon(Icons.Default.DownloadDone, "Downloaded", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
        else IconButton({}) { Icon(Icons.Default.Download, "Download", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

@Composable
private fun VolumeCover(v: PVol, width: Dp) =
    Thumbnail(cover(v), ContentType.COMIC, Modifier.width(width), shape = MaterialTheme.shapes.small, aspect = PORTRAIT_ASPECT, watched = v.done)

/** A: each volume is a card; its header (cover, range, progress) toggles a list of dense chapter lines. */
private fun LazyGridScope.volumeCards(layout: GridLayout) {
    item(key = "summary", span = { GridItemSpan(maxLineSpan) }) {
        SummaryRow(layout) {
            val all = protoVols.all { ProtoVolumes.open[it.number] == true }
            TextButton({ protoVols.forEach { v -> ProtoVolumes.open[v.number] = !all } }) { Text(if (all) "Collapse all" else "Expand all") }
        }
    }
    protoVols.forEach { v ->
        item(key = "vol/${v.number}") {
            val open = ProtoVolumes.open[v.number] == true
            Surface(Modifier.fillMaxWidth().padding(Spacing.sm), shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerLow) {
                Column {
                    Row(
                        Modifier.fillMaxWidth().clickable { ProtoVolumes.open[v.number] = !open }.padding(Spacing.md),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        VolumeCover(v, 48.dp)
                        Column(Modifier.weight(1f).padding(horizontal = Spacing.md)) {
                            Text(v.name, style = MaterialTheme.typography.titleMedium)
                            Text("${v.range} · ${v.chapters.size} chapters", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            VolumeProgress(v, Modifier.padding(top = Spacing.xs))
                        }
                        if (v.downloaded < v.chapters.size) IconButton({}) { Icon(Icons.Default.Download, "Download volume") }
                        Icon(if (open) Icons.Default.ExpandLess else Icons.Default.ExpandMore, if (open) "Collapse" else "Expand")
                    }
                    if (open) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        v.chapters.forEach { ChapterLine(it) }
                    }
                }
            }
        }
    }
}

/** B: the volumes as a shelf of covers, the chosen one's chapters beneath (beside, on a wide pane). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VolumeShelf(layout: GridLayout) {
    val v = protoVols.first { it.number == ProtoVolumes.selected }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val wide = maxWidth >= 720.dp
        val chapters: @Composable (Modifier) -> Unit = { m ->
            Column(m) {
                Row(Modifier.fillMaxWidth().padding(start = Spacing.lg, end = Spacing.xs, top = Spacing.md), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(v.name, style = MaterialTheme.typography.titleMedium)
                        Text("${v.range} · ${v.chapters.size} chapters", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (v.downloaded < v.chapters.size) TextButton({}) { Icon(Icons.Default.Download, null, Modifier.size(18.dp)); Spacer(Modifier.width(Spacing.sm)); Text("Download") }
                }
                v.chapters.forEach { ChapterLine(it) }
            }
        }
        val book: @Composable (PVol, Dp) -> Unit = { b, w ->
            val sel = b.number == ProtoVolumes.selected
            Column(
                Modifier.width(w + Spacing.sm * 2).clip(MaterialTheme.shapes.medium).clickable { ProtoVolumes.selected = b.number }.padding(Spacing.sm),
            ) {
                Box(Modifier.then(if (sel) Modifier.border(BorderStroke(3.dp, MaterialTheme.colorScheme.primary), MaterialTheme.shapes.small) else Modifier)) { VolumeCover(b, w) }
                Text(b.short, Modifier.padding(top = Spacing.xs), style = MaterialTheme.typography.labelLarge, color = if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                Text(if (b.done) "Read" else "${b.read}/${b.chapters.size}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (wide) Row(Modifier.fillMaxWidth()) {
            Column(Modifier.weight(0.45f)) {
                SummaryRow(layout)
                FlowRow(Modifier.padding(horizontal = Spacing.sm)) { protoVols.forEach { book(it, 88.dp) } }
            }
            Surface(Modifier.weight(0.55f).padding(Spacing.sm), shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerLow) { chapters(Modifier.padding(bottom = Spacing.sm)) }
        } else Column {
            SummaryRow(layout)
            LazyRow(contentPadding = PaddingValues(horizontal = layout.inset)) { itemsIndexed(protoVols) { _, b -> book(b, 72.dp) } }
            chapters(Modifier)
        }
    }
}

/** C: each volume is a card of numbered tiles; the tile's fill tells read, reading and unread, a dot tells downloaded. */
@OptIn(ExperimentalLayoutApi::class)
private fun LazyGridScope.numberTiles(layout: GridLayout) {
    item(key = "summary", span = { GridItemSpan(maxLineSpan) }) {
        Column {
            SummaryRow(layout)
            Row(Modifier.padding(horizontal = layout.inset + Spacing.sm), horizontalArrangement = Arrangement.spacedBy(Spacing.lg)) {
                listOf("Read" to 0, "Reading" to 1, "Unread" to 2, "Downloaded" to 3).forEach { (l, k) ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(12.dp).then(if (k == 3) Modifier.background(MaterialTheme.colorScheme.tertiary, CircleShape) else tileLook(k == 0, k == 1)))
                        Text(l, Modifier.padding(start = Spacing.xs), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
    protoVols.forEach { v ->
        item(key = "tiles/${v.number}") {
            Surface(Modifier.fillMaxWidth().padding(Spacing.sm), shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerLow) {
                Column(Modifier.padding(Spacing.md)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        VolumeCover(v, 40.dp)
                        Column(Modifier.weight(1f).padding(horizontal = Spacing.md)) {
                            Text(v.name, style = MaterialTheme.typography.titleMedium)
                            VolumeProgress(v)
                        }
                        if (v.downloaded < v.chapters.size) IconButton({}) { Icon(Icons.Default.Download, "Download volume") }
                    }
                    FlowRow(Modifier.padding(top = Spacing.md), horizontalArrangement = Arrangement.spacedBy(Spacing.sm), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                        v.chapters.forEach { c -> Tile(c) }
                    }
                }
            }
        }
    }
}

@Composable
private fun tileLook(read: Boolean, reading: Boolean): Modifier {
    val shape = MaterialTheme.shapes.small
    return when {
        reading -> Modifier.background(MaterialTheme.colorScheme.primaryContainer, shape).border(2.dp, MaterialTheme.colorScheme.primary, shape)
        read -> Modifier.background(MaterialTheme.colorScheme.surfaceContainerHighest, shape)
        else -> Modifier.border(1.dp, MaterialTheme.colorScheme.outline, shape)
    }
}

@Composable
private fun Tile(c: PCh) {
    Box(Modifier.size(52.dp, 44.dp).clip(MaterialTheme.shapes.small).then(tileLook(c.read, c.page != null)).clickable {}, contentAlignment = Alignment.Center) {
        Text(
            "${c.n}", style = MaterialTheme.typography.titleSmall,
            fontWeight = if (c.read) FontWeight.Normal else FontWeight.SemiBold,
            color = when { c.page != null -> MaterialTheme.colorScheme.onPrimaryContainer; c.read -> MaterialTheme.colorScheme.onSurfaceVariant; else -> MaterialTheme.colorScheme.onSurface },
        )
        if (c.downloaded) Box(Modifier.align(Alignment.TopEnd).padding(5.dp).size(6.dp).background(MaterialTheme.colorScheme.tertiary, CircleShape))
        if (c.page != null) LinearProgressIndicator(
            { c.page.toFloat() / c.pages }, Modifier.align(Alignment.BottomCenter).padding(horizontal = 8.dp, vertical = 5.dp).fillMaxWidth().height(3.dp),
            drawStopIndicator = {}, gapSize = 0.dp,
        )
    }
}

/** The floating bar: previous, the variant's name, next. Not part of the design. */
@Composable
internal fun ProtoVolumesBar(modifier: Modifier) {
    Surface(modifier.padding(Spacing.lg).shadow(8.dp, CircleShape), shape = CircleShape, color = Color(0xFFFFD54F), contentColor = Color.Black) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val n = ProtoVolumes.names.size
            IconButton({ ProtoVolumes.variant = (ProtoVolumes.variant + n - 1) % n }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Previous variant") }
            Text("PROTO " + ProtoVolumes.names[ProtoVolumes.variant], style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, maxLines = 1)
            IconButton({ ProtoVolumes.variant = (ProtoVolumes.variant + 1) % n }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Next variant") }
        }
    }
}

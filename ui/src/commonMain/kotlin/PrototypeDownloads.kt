// PROTOTYPE (#150), throwaway: three variants of the Downloads screen's comics and of a series page's chapter picker,
// switched by the floating bar at the bottom. Mock comic data, no mutations. Lives on proto/downloads only.
package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType

/** PROTOTYPE switch: the variant shown (0 = A), and whether the mock series page is open instead of the Downloads list. */
public object ProtoDownloads {
    public val names: List<String> = listOf("A · Grouped cards", "B · Covers + detail pane", "C · Queue first")
    public var variant: Int by mutableIntStateOf(0)
    /** Mock covers; the shots set them to fixture thumbnails. */
    public var covers: List<String?> = listOf(null, null, null)
    public var seriesOpen: Boolean by mutableStateOf(false)
    public var pickerOpen: Boolean by mutableStateOf(false)
}

internal enum class PState { DONE, RUNNING, QUEUED, PAUSED, FAILED }
internal class PChapter(val number: Int, val title: String, val pages: Int, val state: PState?, val pagesDone: Int = 0, val read: Boolean = false, val mb: Int = pages)
internal class PSeries(val title: String, val source: String, val cover: String?, val chapters: List<PChapter>) {
    val downloaded get() = chapters.filter { it.state != null }
    val done get() = chapters.count { it.state == PState.DONE }
    val active get() = chapters.filter { it.state == PState.RUNNING || it.state == PState.QUEUED || it.state == PState.PAUSED }
    val mb get() = chapters.filter { it.state == PState.DONE }.sumOf { it.mb }
    val running get() = chapters.firstOrNull { it.state == PState.RUNNING }
    val failed get() = chapters.count { it.state == PState.FAILED }
}

private val titles = listOf("The Gate", "Ash Market", "Night Shift", "Old Debts", "Iron Vow", "The Drop", "Low Tide", "Glass Hands", "Second Wind", "Paper Crown", "Long Road", "Smoke", "Rivals", "The Bridge", "Ember", "Undertow", "Home", "Fault Lines", "Last Light", "Echoes", "The Vault", "Stormfront", "Thaw", "New Moon")

internal fun protoSeries(): List<PSeries> {
    val c = ProtoDownloads.covers
    val ink = (1..24).map { n ->
        val st = when { n <= 14 -> PState.DONE; n == 15 -> PState.RUNNING; else -> PState.QUEUED }
        PChapter(n, titles[n - 1], 30 + (n * 7) % 14, st, pagesDone = if (n == 15) 12 else 0, read = n <= 10, mb = 38 + (n * 5) % 9)
    }
    val bakery = (1..6).map { PChapter(it, titles[(it + 5) % 24], 22, PState.DONE, read = it <= 2, mb = 24) }
    val signal = listOf(PChapter(1, "Static", 40, PState.DONE, read = true, mb = 51), PChapter(2, "Relay", 44, PState.FAILED, mb = 0), PChapter(3, "Dead Air", 41, PState.PAUSED, pagesDone = 9, mb = 0))
    return listOf(PSeries("Ink & Iron", "Fake Channel", c.getOrNull(0), ink), PSeries("Moonlit Bakery", "Fake Sources", c.getOrNull(1), bakery), PSeries("Signal Lost", "Fake Channel", c.getOrNull(2), signal))
}

/** "Ch. 1–14, 16" from chapter numbers. */
internal fun ranges(ns: List<Int>): String {
    if (ns.isEmpty()) return ""
    val out = mutableListOf<String>()
    var start = ns.first(); var prev = start
    for (n in ns.drop(1) + Int.MIN_VALUE) {
        if (n == prev + 1) { prev = n; continue }
        out += if (start == prev) "$start" else "$start–$prev"
        start = n; prev = n
    }
    return "Ch. " + out.joinToString(", ")
}

private fun stateLine(c: PChapter): String = when (c.state) {
    PState.DONE -> "${c.pages} pages · ${c.mb} MB"
    PState.RUNNING -> "${c.pagesDone} / ${c.pages} pages"
    PState.QUEUED -> "Queued"
    PState.PAUSED -> "Paused · ${c.pagesDone} / ${c.pages}"
    PState.FAILED -> "Failed: HTTP 503"
    null -> "${c.pages} pages"
}

@Composable
private fun Cover(url: String?, width: androidx.compose.ui.unit.Dp, modifier: Modifier = Modifier) =
    Thumbnail(url, ContentType.COMIC, modifier.width(width), shape = MaterialTheme.shapes.small, aspect = PORTRAIT_ASPECT)

@Composable
private fun Overflow(items: List<Pair<String, androidx.compose.ui.graphics.vector.ImageVector>>) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton({ open = true }) { Icon(Icons.Default.MoreVert, "More") }
        DropdownMenu(open, { open = false }) {
            items.forEach { (l, i) -> DropdownMenuItem({ Text(l) }, { open = false }, leadingIcon = { Icon(i, null) }) }
        }
    }
}

/** One compact chapter line: number, title, state, a trailing action; 48dp tall. */
@Composable
private fun ChapterLine(c: PChapter, modifier: Modifier = Modifier, leading: (@Composable () -> Unit)? = null, trailing: @Composable () -> Unit = { ChapterAction(c) }) {
    val err = c.state == PState.FAILED
    Row(modifier.fillMaxWidth().heightIn(min = 48.dp).padding(start = if (leading == null) Spacing.md else 0.dp), verticalAlignment = Alignment.CenterVertically) {
        leading?.invoke()
        Text("${c.number}", Modifier.width(32.dp), style = MaterialTheme.typography.titleSmall, color = if (c.read) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface)
        Column(Modifier.weight(1f)) {
            Text(c.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium, color = if (c.read) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface)
            Text(stateLine(c) + if (c.read) " · Read" else "", style = MaterialTheme.typography.bodySmall, color = if (err) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            if (c.state == PState.RUNNING || c.state == PState.PAUSED) LinearProgressIndicator({ c.pagesDone / c.pages.toFloat() }, Modifier.fillMaxWidth().padding(top = 2.dp, end = Spacing.sm).height(Sizes.progressBar))
        }
        trailing()
    }
}

@Composable
private fun ChapterAction(c: PChapter) = when (c.state) {
    PState.RUNNING, PState.QUEUED, PState.PAUSED -> IconButton({}) { Icon(Icons.Default.Close, "Cancel") }
    PState.FAILED -> IconButton({}) { Icon(Icons.Default.Refresh, "Retry") }
    PState.DONE -> IconButton({}) { Icon(Icons.Default.Delete, "Delete", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
    null -> IconButton({}) { Icon(Icons.Default.Download, "Download") }
}


private fun summary(s: PSeries): String = buildList {
    add("${s.done} of ${s.downloaded.size} chapters")
    add("${s.mb} MB")
    if (s.active.isNotEmpty()) add("${s.active.size} left")
    if (s.failed > 0) add("${s.failed} failed")
}.joinToString(" · ")

// ---------- A: one card per series, expandable to compact chapter rows ----------

internal fun LazyGridScope.protoComicsA(series: List<PSeries>, layout: GridLayout) {
    sectionHeader("p/comics", layout) { "Comics · ${series.sumOf { it.mb }} MB" }
    series.forEachIndexed { i, s ->
        item(key = "pa/${s.title}", span = { GridItemSpan(maxLineSpan) }) {
            var open by remember { mutableStateOf(i == 0) }
            Surface(Modifier.fillMaxWidth().padding(horizontal = layout.inset, vertical = Spacing.xs), shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainer) {
                Column {
                    Row(Modifier.fillMaxWidth().clickable { open = !open }.padding(Spacing.md), verticalAlignment = Alignment.CenterVertically) {
                        Cover(s.cover, 56.dp)
                        Column(Modifier.weight(1f).padding(horizontal = Spacing.md)) {
                            Text(s.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(s.source, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(summary(s), style = MaterialTheme.typography.bodySmall, color = if (s.failed > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
                            s.running?.let { r ->
                                Text("Downloading ch. ${r.number} · ${r.pagesDone}/${r.pages} pages", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = Spacing.xs))
                                LinearProgressIndicator({ s.done / s.downloaded.size.toFloat() }, Modifier.fillMaxWidth().padding(top = Spacing.xs).height(Sizes.progressBar))
                            }
                        }
                        if (s.active.isNotEmpty()) IconButton({}) { Icon(Icons.Default.Pause, "Pause all") }
                        Overflow(listOf("Cancel ${s.active.size} queued" to Icons.Default.Close, "Delete read chapters" to Icons.Default.Delete, "Delete all" to Icons.Default.Delete))
                        Icon(if (open) Icons.Default.ExpandLess else Icons.Default.ExpandMore, null)
                    }
                    if (open) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        val shown = s.downloaded.sortedWith(compareBy({ it.state == PState.DONE }, { it.number }))
                        shown.take(6).forEach { ChapterLine(it) }
                        if (shown.size > 6) TextButton({}, Modifier.padding(start = Spacing.sm)) { Text("Show ${shown.size - 6} more · ${ranges(shown.drop(6).map { it.number }.sorted())}") }
                    }
                }
            }
        }
    }
}

// ---------- B: a shelf of covers; the picked series opens in a detail pane (list-detail) ----------

@Composable
internal fun ProtoComicsB(series: List<PSeries>, videos: @Composable (Modifier) -> Unit) {
    var filter by remember { mutableIntStateOf(0) }
    var picked by remember { mutableStateOf<PSeries?>(null) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 840.dp
        val sel = picked ?: if (wide) series.first() else null
        Row(Modifier.fillMaxSize()) {
            if (wide || sel == null) Column(Modifier.weight(1f).fillMaxHeight()) {
                Row(Modifier.padding(horizontal = Spacing.gutter, vertical = Spacing.sm), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    listOf("All", "Comics", "Videos", "In progress · 12").forEachIndexed { i, l -> FilterChip(filter == i, { filter = i }, { Text(l) }) }
                }
                LazyVerticalGrid(GridCells.Adaptive(120.dp), Modifier.weight(1f), contentPadding = PaddingValues(horizontal = Spacing.gutter, vertical = Spacing.sm), horizontalArrangement = Arrangement.spacedBy(Spacing.md), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                    if (filter != 2) {
                        item(span = { GridItemSpan(maxLineSpan) }) { SectionHeader("Comics · 3 series · ${series.sumOf { it.mb }} MB", inset = 0.dp) }
                        items(series) { s ->
                            Column(Modifier.clip(MaterialTheme.shapes.medium).clickable { picked = s }.background(if (s == sel && wide) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent).padding(Spacing.xs)) {
                                Box {
                                    Cover(s.cover, 200.dp, Modifier.fillMaxWidth())
                                    Surface(Modifier.align(Alignment.TopEnd).padding(6.dp), shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer) {
                                        Text("${s.done}", Modifier.padding(horizontal = Spacing.sm, vertical = 2.dp), style = MaterialTheme.typography.labelMedium)
                                    }
                                    if (s.active.isNotEmpty()) Box(Modifier.align(Alignment.BottomStart).padding(6.dp).size(32.dp).background(Color(0xB3000000), CircleShape), contentAlignment = Alignment.Center) {
                                        CircularProgressIndicator({ s.done / s.downloaded.size.toFloat() }, Modifier.size(24.dp), strokeWidth = 3.dp)
                                    }
                                }
                                Text(s.title, Modifier.padding(top = Spacing.xs), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${s.downloaded.size} ch · ${s.mb} MB", style = MaterialTheme.typography.bodySmall, color = if (s.failed > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    if (filter != 1) item(span = { GridItemSpan(maxLineSpan) }) { videos(Modifier) }
                }
            }
            if (sel != null) SeriesPane(sel, if (wide) Modifier.width(420.dp).fillMaxHeight() else Modifier.fillMaxSize(), onBack = if (wide) null else ({ picked = null }))
        }
    }
}

@Composable
private fun SeriesPane(s: PSeries, modifier: Modifier, onBack: (() -> Unit)?) {
    Surface(modifier.padding(if (onBack == null) Spacing.sm else 0.dp), shape = if (onBack == null) MaterialTheme.shapes.extraLarge else MaterialTheme.shapes.extraSmall, color = MaterialTheme.colorScheme.surfaceContainerLow) {
        LazyColumn(contentPadding = PaddingValues(bottom = Spacing.lg)) {
            item {
                Row(Modifier.padding(Spacing.md), verticalAlignment = Alignment.CenterVertically) {
                    if (onBack != null) IconButton(onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                    Cover(s.cover, 72.dp)
                    Column(Modifier.weight(1f).padding(start = Spacing.md)) {
                        Text(s.title, style = MaterialTheme.typography.titleLarge)
                        Text(summary(s), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Row(Modifier.padding(horizontal = Spacing.md), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    if (s.active.isNotEmpty()) FilledTonalButton({}) { Icon(Icons.Default.Pause, null, Modifier.size(18.dp)); Text("Pause", Modifier.padding(start = Spacing.xs)) }
                    if (s.active.isNotEmpty()) OutlinedButton({}) { Icon(Icons.Default.Close, null, Modifier.size(18.dp)); Text("Cancel ${s.active.size}", Modifier.padding(start = Spacing.xs)) }
                    Overflow(listOf("Delete read chapters" to Icons.Default.Delete, "Delete all" to Icons.Default.Delete, "Open series" to Icons.AutoMirrored.Filled.KeyboardArrowRight))
                }
            }
            val active = s.downloaded.filter { it.state != PState.DONE }
            if (active.isNotEmpty()) {
                item { SectionHeader("In progress · ${active.size}") }
                items(active) { ChapterLine(it, Modifier.padding(horizontal = Spacing.xs)) }
            }
            item { SectionHeader("Downloaded · ${ranges(s.downloaded.filter { it.state == PState.DONE }.map { it.number })}") }
            items(s.downloaded.filter { it.state == PState.DONE }) { ChapterLine(it, Modifier.padding(horizontal = Spacing.xs)) }
        }
    }
}

// ---------- C: what is moving on top, the finished library below, one row per series ----------

@OptIn(ExperimentalLayoutApi::class)
internal fun LazyGridScope.protoComicsC(series: List<PSeries>, layout: GridLayout) {
    val active = series.flatMap { s -> s.active.map { s to it } } + series.flatMap { s -> s.chapters.filter { it.state == PState.FAILED }.map { s to it } }
    item(key = "pc/queue", span = { GridItemSpan(maxLineSpan) }) {
        var all by remember { mutableStateOf(false) }
        Surface(Modifier.fillMaxWidth().padding(horizontal = layout.inset, vertical = Spacing.sm), shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.secondaryContainer) {
            Column(Modifier.padding(vertical = Spacing.md)) {
                Row(Modifier.padding(horizontal = Spacing.lg), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Downloading · ${active.size} chapters", style = MaterialTheme.typography.titleMedium)
                        Text("Ink & Iron ch. 15 · about 6 min left", style = MaterialTheme.typography.bodySmall)
                    }
                    FilledTonalButton({}) { Icon(Icons.Default.Pause, null, Modifier.size(18.dp)); Text("Pause all", Modifier.padding(start = Spacing.xs)) }
                    TextButton({}) { Text("Cancel all") }
                }
                LinearProgressIndicator({ 0.12f }, Modifier.fillMaxWidth().padding(horizontal = Spacing.lg, vertical = Spacing.sm).height(Sizes.progressBar))
                (if (all) active else active.take(3)).forEach { (s, c) ->
                    ChapterLine(c, Modifier.padding(horizontal = Spacing.xs), leading = { Cover(s.cover, 28.dp, Modifier.padding(start = Spacing.sm, end = Spacing.sm)) })
                }
                if (active.size > 3) TextButton({ all = !all }, Modifier.padding(start = Spacing.sm)) { Text(if (all) "Show less" else "Show ${active.size - 3} more") }
            }
        }
    }
    sectionHeader("pc/lib", layout) { "Comics · ${series.sumOf { it.mb }} MB" }
    items(series, key = { "pc/${it.title}" }, span = { GridItemSpan(maxLineSpan) }) { s ->
        val done = s.chapters.filter { it.state == PState.DONE }
        val unread = done.count { !it.read }
        Row(Modifier.fillMaxWidth().clickable { ProtoDownloads.seriesOpen = true }.padding(horizontal = layout.inset, vertical = Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
            Cover(s.cover, 48.dp)
            Column(Modifier.weight(1f).padding(horizontal = Spacing.md)) {
                Text(s.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${done.size} chapters · ${s.mb} MB · $unread unread", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(Modifier.padding(top = Spacing.xs), horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    Surface(shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.surfaceContainerHigh) { Text(ranges(done.map { it.number }), Modifier.padding(horizontal = Spacing.sm, vertical = 2.dp), style = MaterialTheme.typography.labelMedium) }
                }
            }
            if (unread > 0) FilledTonalButton({}) { Icon(Icons.Default.PlayArrow, null, Modifier.size(18.dp)); Text("Ch. ${done.first { !it.read }.number}", Modifier.padding(start = Spacing.xs)) }
            Overflow(listOf("Delete read chapters" to Icons.Default.Delete, "Delete all" to Icons.Default.Delete, "Open series" to Icons.AutoMirrored.Filled.KeyboardArrowRight))
        }
    }
}

// ---------- the series page: compact chapter list and the three pickers ----------

private class Pick(val label: String, val chapters: List<PChapter>)

private fun picks(s: PSeries): List<Pick> {
    val notHere = s.chapters.filter { it.state == null }
    val unread = notHere.filter { !it.read }
    return listOf(
        Pick("Next 5 unread", unread.take(5)), Pick("Next 10 unread", unread.take(10)), Pick("Next 20 unread", unread.take(20)),
        Pick("All unread", unread), Pick("All read", notHere.filter { it.read }), Pick("All", notHere),
    )
}

/** A long-running series with nothing downloaded yet, read up to 18 of 60. */
private fun pickerSeries(): PSeries = PSeries("Ink & Iron", "Fake Channel", ProtoDownloads.covers.getOrNull(0),
    (1..60).map { n -> PChapter(n, titles[(n - 1) % 24], 30 + (n * 7) % 14, if (n in 1..4) PState.DONE else null, read = n <= 18, mb = 40) })

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ProtoSeriesPage(onBack: () -> Unit) {
    val s = remember { pickerSeries() }
    val v = ProtoDownloads.variant
    var selecting by remember { mutableStateOf(v == 2) }
    var selected by remember { mutableStateOf((19..28).toSet()) }
    var menu by remember { mutableStateOf(ProtoDownloads.pickerOpen && v == 0) }
    var sheet by remember { mutableStateOf(ProtoDownloads.pickerOpen && v == 1) }
    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 96.dp)) {
            item {
                Row(Modifier.padding(Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                    Text(if (selecting) "${selected.size} selected" else s.title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                    if (selecting) TextButton({ selecting = false }) { Text("Done") }
                }
                Row(Modifier.padding(horizontal = Spacing.gutter), verticalAlignment = Alignment.CenterVertically) {
                    Cover(s.cover, 96.dp)
                    Column(Modifier.weight(1f).padding(start = Spacing.lg)) {
                        Text("Fake Channel · Ongoing · 60 chapters", style = MaterialTheme.typography.bodyMedium)
                        Text("Read 18 · 4 downloaded", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(Modifier.padding(top = Spacing.md), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                            Button({}) { Icon(Icons.Default.PlayArrow, null, Modifier.size(18.dp)); Text("Read ch. 19", Modifier.padding(start = Spacing.xs)) }
                            when (v) {
                                0 -> Box {
                                    // why: an M3 split button: the leading half downloads the next 5 unread, the trailing half opens the choices
                                    Row {
                                        FilledTonalButton({}, shape = MaterialTheme.shapes.extraLarge.copy(topEnd = androidx.compose.foundation.shape.CornerSize(4.dp), bottomEnd = androidx.compose.foundation.shape.CornerSize(4.dp))) {
                                            Icon(Icons.Default.Download, null, Modifier.size(18.dp)); Text("Next 5", Modifier.padding(start = Spacing.xs))
                                        }
                                        Spacer(Modifier.width(2.dp))
                                        FilledTonalButton({ menu = true }, shape = MaterialTheme.shapes.extraLarge.copy(topStart = androidx.compose.foundation.shape.CornerSize(4.dp), bottomStart = androidx.compose.foundation.shape.CornerSize(4.dp)), contentPadding = PaddingValues(horizontal = Spacing.sm)) {
                                            Icon(Icons.Default.ArrowDropDown, "Download options")
                                        }
                                    }
                                    DropdownMenu(menu, { menu = false }) {
                                        picks(s).forEachIndexed { i, p ->
                                            if (i == 3) HorizontalDivider()
                                            DropdownMenuItem({ Text(p.label) }, { menu = false }, trailingIcon = { Text("${p.chapters.size} · ${ranges(p.chapters.map { it.number }).removePrefix("Ch. ")}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) })
                                        }
                                        HorizontalDivider()
                                        DropdownMenuItem({ Text("Select chapters…") }, { menu = false; selecting = true }, leadingIcon = { Icon(Icons.Default.CheckCircle, null) })
                                    }
                                }
                                1 -> FilledTonalButton({ sheet = true }) { Icon(Icons.Default.Download, null, Modifier.size(18.dp)); Text("Download…", Modifier.padding(start = Spacing.xs)) }
                                else -> FilledTonalButton({ selecting = true }) { Icon(Icons.Default.CheckCircle, null, Modifier.size(18.dp)); Text("Select", Modifier.padding(start = Spacing.xs)) }
                            }
                        }
                    }
                }
                if (selecting) FlowRow(Modifier.padding(horizontal = Spacing.gutter, vertical = Spacing.md), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    picks(s).forEach { p -> FilterChip(selected == p.chapters.map { it.number }.toSet(), { selected = p.chapters.map { it.number }.toSet() }, { Text(p.label) }) }
                }
                SectionHeader("Chapters · newest last")
            }
            items(s.chapters.take(32)) { c ->
                ChapterLine(c, Modifier.padding(horizontal = Spacing.sm).clickable(enabled = selecting) { selected = if (c.number in selected) selected - c.number else selected + c.number },
                    leading = if (selecting) ({ Checkbox(c.number in selected, { on -> selected = if (on) selected + c.number else selected - c.number }, enabled = c.state == null) }) else null,
                    trailing = {
                        if (c.state == PState.DONE) Icon(Icons.Default.DownloadDone, "Downloaded", Modifier.padding(Spacing.md), tint = MaterialTheme.colorScheme.primary)
                        else if (!selecting) ChapterAction(c)
                    })
            }
        }
        if (selecting) ExtendedFloatingActionButton(text = { Text("Download ${selected.size} · about ${selected.size * 40} MB") }, icon = { Icon(Icons.Default.Download, null) }, onClick = { selecting = false }, modifier = Modifier.align(Alignment.BottomEnd).padding(end = Spacing.lg, bottom = 72.dp))
        if (sheet) DownloadSheet(s, { sheet = false }, Modifier.align(Alignment.BottomCenter))
    }
}

/** B's picker: an M3 bottom sheet (drawn in place, so the headless shots show it) with which chapters and how many. */
@Composable
private fun DownloadSheet(s: PSeries, onClose: () -> Unit, modifier: Modifier) {
    var which by remember { mutableIntStateOf(0) }
    var count by remember { mutableIntStateOf(1) }
    val notHere = s.chapters.filter { it.state == null }
    val pool = when (which) { 0 -> notHere.filter { !it.read }; 1 -> notHere.filter { it.read }; else -> notHere }
    val chosen = when (count) { 0 -> pool.take(5); 1 -> pool.take(10); 2 -> pool.take(20); else -> pool }
    Box(Modifier.fillMaxSize().background(Color(0x99000000)).clickable(onClick = onClose))
    Surface(modifier.widthIn(max = 640.dp).fillMaxWidth(), shape = MaterialTheme.shapes.extraLarge.copy(bottomStart = androidx.compose.foundation.shape.CornerSize(0.dp), bottomEnd = androidx.compose.foundation.shape.CornerSize(0.dp)), color = MaterialTheme.colorScheme.surfaceContainerLow, tonalElevation = 1.dp) {
        Column(Modifier.padding(horizontal = Spacing.xl).padding(bottom = Spacing.xl)) {
            Box(Modifier.align(Alignment.CenterHorizontally).padding(vertical = Spacing.md).size(32.dp, 4.dp).background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f), CircleShape))
            Text("Download chapters", style = MaterialTheme.typography.titleLarge)
            Text("Chapters", Modifier.padding(top = Spacing.lg, bottom = Spacing.sm), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                listOf("Unread", "Read", "All").forEachIndexed { i, l -> SegmentedButton(which == i, { which = i }, SegmentedButtonDefaults.itemShape(i, 3)) { Text(l) } }
            }
            Text("How many", Modifier.padding(top = Spacing.lg, bottom = Spacing.sm), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                listOf("5", "10", "20", "All ${pool.size}").forEachIndexed { i, l -> SegmentedButton(count == i, { count = i }, SegmentedButtonDefaults.itemShape(i, 4)) { Text(l) } }
            }
            Surface(Modifier.fillMaxWidth().padding(top = Spacing.lg), shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerHighest) {
                Column(Modifier.padding(Spacing.md)) {
                    Text("${chosen.size} chapters · ${ranges(chosen.map { it.number })}", style = MaterialTheme.typography.bodyLarge)
                    Text("About ${chosen.size * 40} MB · already downloaded chapters are skipped", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = Spacing.lg), horizontalArrangement = Arrangement.End) {
                TextButton(onClose) { Text("Cancel") }
                Button(onClose, Modifier.padding(start = Spacing.sm)) { Icon(Icons.Default.Download, null, Modifier.size(18.dp)); Text("Download ${chosen.size}", Modifier.padding(start = Spacing.xs)) }
            }
        }
    }
}

/** The floating bar: previous, the variant's name, next; and a jump to the mock series page. Not part of the design. */
@Composable
internal fun ProtoSwitcher(modifier: Modifier) {
    Surface(modifier.padding(Spacing.lg).shadow(8.dp, CircleShape), shape = CircleShape, color = Color(0xFFFFD54F), contentColor = Color.Black) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val n = ProtoDownloads.names.size
            IconButton({ ProtoDownloads.variant = (ProtoDownloads.variant + n - 1) % n }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Previous variant") }
            Text("PROTO " + ProtoDownloads.names[ProtoDownloads.variant].substringBefore(" ·"), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, maxLines = 1)
            IconButton({ ProtoDownloads.variant = (ProtoDownloads.variant + 1) % n }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Next variant") }
            TextButton({ ProtoDownloads.seriesOpen = !ProtoDownloads.seriesOpen }) { Text(if (ProtoDownloads.seriesOpen) "Downloads" else "Series", color = Color.Black, maxLines = 1) }
        }
    }
}


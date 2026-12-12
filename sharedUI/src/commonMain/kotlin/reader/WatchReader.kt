package io.gitlab.marcosfariasdev.tyba.sharedui.reader

import androidx.compose.foundation.MutatePriority
import androidx.compose.foundation.gestures.stopScroll
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.pager.PagerState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import coil3.network.HttpException
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRejected
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.toWire
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.Command
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.LoadFailure
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.ReaderPosition
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.Readiness
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.SessionControl
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.SessionState
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.withIndex
import kotlinx.coroutines.launch
import kotlin.math.abs

private const val PAGE_UNITS = 1000L
private const val VERTICAL_SETTLE_MS = 300L
private val notFoundStatus = Regex("\\b404\\b")

internal data class ComicPosition(val page: Int, val thousandths: Long = 0) {
    fun watchSlice(count: Int): Int = (thousandths * count / PAGE_UNITS).toInt()
}

internal fun ReaderLayout.watchPosition(screen: Int): ComicPosition? =
    screens.getOrNull(screen)?.let { ComicPosition(it.min()) }

internal fun ReaderLayout.watchPosition(shared: ComicPosition): ComicPosition =
    ComicPosition(pageOf(screenOf(shared.page)))

internal fun ColumnItem.watchPosition(scrolled: Int, height: Int): ComicPosition {
    val withinSlice = scrolled.coerceIn(0, height).toLong() * PAGE_UNITS / height.coerceAtLeast(1)
    val withinPage = (slice * PAGE_UNITS + withinSlice) / count
    return ComicPosition(page, withinPage.coerceAtMost(PAGE_UNITS - 1))
}

internal fun ColumnItem.watchScrollOffset(thousandths: Long, height: Int): Int {
    val withinSlice = thousandths * count - slice * PAGE_UNITS
    return ((withinSlice * height + PAGE_UNITS / 2) / PAGE_UNITS).toInt().coerceIn(0, (height - 1).coerceAtLeast(0))
}

@OptIn(FlowPreview::class)
internal fun watchPageChanges(shown: Flow<ComicPosition?>, followed: ComicPosition, settleMillis: Long): Flow<ComicPosition> = flow {
    // why: the first viewport belongs to the host's update, even when rounding or scroll bounds prevent an exact match
    var baseline: ComicPosition? = null
    shown.withIndex().map { (index, position) ->
        if (index == 0) baseline = position
        position?.takeUnless { it == followed || it == baseline }
    }.debounce(settleMillis).filterNotNull().collect { emit(it) }
}

internal fun watchLoadFailure(error: Throwable): LoadFailure {
    val causes = generateSequence(error) { t -> t.cause?.takeIf { it !== t } }.take(8).toList()
    return when {
        causes.any { it is ExtensionRejected && it.message.orEmpty().startsWith("extension not installed:") } -> LoadFailure.EXTENSION_MISSING
        causes.any { t ->
            val message = t.message.orEmpty()
            (t is HttpException && t.response.code == 404) ||
                message.contains("not found", ignoreCase = true) ||
                message.contains("no such file", ignoreCase = true) ||
                notFoundStatus.containsMatchIn(message)
        } -> LoadFailure.NOT_FOUND
        else -> LoadFailure.OTHER
    }
}

@Composable
internal fun rememberWatchReader(library: Library, chapter: PlayItem): WatchReader? {
    val session by library.watchTogether.session.collectAsState()
    val control = session ?: return null
    val matching = remember(control, chapter.source, chapter.itemId) { control.state.map { it.isShowing(chapter) }.distinctUntilChanged() }
    val showing by matching.collectAsState(control.state.value.isShowing(chapter))
    if (!showing) return null
    return remember(control, chapter.source, chapter.itemId) { WatchReader(control, chapter) }
}

private fun SessionState?.isShowing(chapter: PlayItem): Boolean =
    this?.item?.let { it.source == chapter.source && it.itemId == chapter.itemId } == true

internal class WatchReader(private val session: SessionControl, private val chapter: PlayItem) {
    private val images = mutableStateMapOf<WatchImage, Readiness>()

    private fun SessionState?.position(): ComicPosition? {
        if (!isShowing(chapter)) return null
        return this?.reader?.let { ComicPosition(it.section, it.offset.coerceIn(0, PAGE_UNITS - 1)) } ?: ComicPosition(0)
    }

    val position: ComicPosition? get() = session.state.value.position()

    fun positions(): Flow<ComicPosition?> = session.state.map { it.position() }.distinctUntilChanged()

    // why: any refused command leaves the session where it was, so snapping back to its page is right whichever command it was
    fun rejections(): Flow<ComicPosition?> = session.rejections.map { position }

    suspend fun turn(position: ComicPosition, item: PlayItem? = null) {
        if (this.position != null) session.command(Command.Page(ReaderPosition(position.page, position.thousandths), item?.toWire()))
    }

    suspend fun report(readiness: Readiness) {
        if (position != null) session.ready(readiness)
    }

    fun readiness(required: List<WatchImage>): Readiness {
        val states = required.map { images[it] }
        return states.filterIsInstance<Readiness.Failed>().firstOrNull()
            ?: if (states.isNotEmpty() && states.all { it == Readiness.Ready }) Readiness.Ready else Readiness.Loading
    }

    fun show(image: WatchImage, readiness: Readiness) {
        images[image] = readiness
    }

    fun hide(image: WatchImage) {
        images.remove(image)
    }
}

internal data class WatchImage(val page: Int, val part: Int, val column: Boolean = false)

@Composable
internal fun WatchReader?.ReportImage(image: WatchImage, loading: Boolean, error: Throwable?) {
    val watch = this ?: return
    val status = when {
        error != null -> Readiness.Failed(watchLoadFailure(error))
        loading -> Readiness.Loading
        else -> Readiness.Ready
    }
    DisposableEffect(watch, image, status) {
        watch.show(image, status)
        onDispose { watch.hide(image) }
    }
}

@Composable
internal fun WatchReader?.ReportReadiness(readiness: Readiness) {
    val watch = this ?: return
    LaunchedEffect(watch, readiness) { watch.report(readiness) }
}

internal data class ComicUpdate(val position: ComicPosition?, val rejected: Boolean = false)

internal suspend fun followComicPositions(
    updates: Flow<ComicUpdate>,
    settled: Flow<ComicPosition?>,
    localPosition: (ComicPosition) -> ComicPosition,
    settleMillis: Long,
    jump: suspend (ComicPosition, Boolean) -> Unit,
    send: suspend (ComicPosition, ComicPosition) -> Unit,
) {
    updates.collectLatest { (shared, rejected) ->
        if (shared == null) return@collectLatest
        val followed = localPosition(shared)
        if (rejected || settled.first() != followed) jump(shared, rejected)
        watchPageChanges(settled, followed, settleMillis).collect { send(shared, it) }
    }
}

private suspend fun WatchReader.follow(
    settled: () -> ComicPosition?,
    localPosition: (ComicPosition) -> ComicPosition,
    settleMillis: Long,
    jump: suspend (ComicPosition, Boolean) -> Unit,
) {
    val updates = merge(positions().map { ComicUpdate(it) }, rejections().map { ComicUpdate(it, rejected = true) })
    followComicPositions(updates, snapshotFlow { settled() }, localPosition, settleMillis, jump) { shared, shown ->
        if (position == shared) turn(shown)
    }
}

@Composable
internal fun WatchReader?.FollowPaged(pager: PagerState, layout: ReaderLayout) {
    val watch = this ?: return
    val layoutNow by rememberUpdatedState(layout)
    val motion = MaterialTheme.motionScheme
    LaunchedEffect(watch, pager, layout.screens, motion) {
        watch.follow(
            settled = { layoutNow.watchPosition(pager.settledPage - LEAD) },
            localPosition = { layoutNow.watchPosition(it) },
            settleMillis = 0,
        ) { shared, rejected ->
            val current = layoutNow.watchPosition(pager.settledPage - LEAD)
            val target = layoutNow.screenOf(shared.page) + LEAD
            if (!rejected && !pager.isScrollInProgress && current != null && abs(current.page - shared.page) == 1 && abs(pager.currentPage - target) == 1) {
                // why: if a gesture interrupts the animation, the watcher can still apply the session position
                coroutineScope { launch { pager.animateScrollToPage(target, animationSpec = motion.defaultSpatialSpec()) } }
                if (pager.settledPage == target) return@follow
            }
            // why: both halves of a split page represent the same position
            val screen = if (current == layoutNow.watchPosition(shared)) pager.settledPage else target
            pager.stopScroll(MutatePriority.PreventUserInput)
            pager.scrollToPage(screen)
        }
    }
    val shared = watch.displayedPosition() ?: return
    val target = layout.screenOf(shared.page)
    val current = pager.settledPage - LEAD
    val screen = if (layout.watchPosition(current) == layout.watchPosition(shared)) current else target
    val images = layout.screens.getOrNull(screen).orEmpty().map { WatchImage(it, layout.halfOf(screen)) }
    watch.ReportReadiness(watch.readiness(images))
}

private fun LazyListState.comicPosition(column: ColumnLayout, gapPx: Int): ComicPosition? {
    if (isScrollInProgress) return null
    val index = firstVisibleItemIndex
    val piece = column.items.getOrNull(index - LEAD) ?: return null
    val measured = layoutInfo.visibleItemsInfo.firstOrNull { it.index == index } ?: return null
    return piece.watchPosition(firstVisibleItemScrollOffset, column.imageHeight(piece, measured.size, gapPx))
}

private fun ColumnLayout.imageHeight(piece: ColumnItem, itemHeight: Int, gapPx: Int): Int {
    val hasGap = piece.slice == piece.count - 1 && piece.page != items.lastOrNull()?.page
    return (itemHeight - if (hasGap) gapPx else 0).coerceAtLeast(1)
}

private fun ColumnLayout.watchItem(position: ComicPosition): Int {
    val first = itemOf(position.page)
    val count = items[first].count
    return first + position.watchSlice(count)
}

@Composable
internal fun WatchReader?.FollowColumn(list: LazyListState, column: ColumnLayout, shown: List<PageSize?>, columnPx: Int, gapPx: Int) {
    val watch = this ?: return
    val shared = watch.displayedPosition() ?: return
    val target = column.items[column.watchItem(shared)]
    LaunchedEffect(watch, list, column.items, columnPx, gapPx, shown.getOrNull(target.page)) {
        watch.follow(
            settled = { list.comicPosition(column, gapPx) },
            localPosition = { it.copy(page = column.pageAt(column.itemOf(it.page))) },
            settleMillis = VERTICAL_SETTLE_MS,
        ) { position, _ ->
            list.stopScroll(MutatePriority.PreventUserInput)
            val index = column.watchItem(position)
            val piece = column.items[index]
            val item = index + LEAD
            val measured = list.layoutInfo.visibleItemsInfo.firstOrNull { it.index == item } ?: run {
                list.scrollToItem(item)
                list.layoutInfo.visibleItemsInfo.firstOrNull { it.index == item }
            }
            val height = measured?.let { column.imageHeight(piece, it.size, gapPx) } ?: 1
            list.scrollToItem(item, piece.watchScrollOffset(position.thousandths, height))
        }
    }
    watch.ReportReadiness(watch.readiness(listOf(WatchImage(target.page, target.slice, column = true))))
}

@Composable
private fun WatchReader.displayedPosition(): ComicPosition? {
    val updates = remember(this) { positions() }
    return updates.collectAsState(position).value
}

internal suspend fun WatchReader?.movePaged(pager: PagerState, layout: ReaderLayout, target: Int, animate: Boolean) {
    val shared = this?.position
    val outgoing = layout.watchPosition(target - LEAD)
    if (this != null && shared != null && outgoing != null && outgoing != layout.watchPosition(shared) && outgoing != layout.watchPosition(pager.currentPage - LEAD)) {
        turn(outgoing)
    } else if (animate) {
        pager.animateScrollToPage(target)
    } else {
        pager.scrollToPage(target)
    }
}

package io.gitlab.marcosfariasdev.tyba.sharedui.reader

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.request.SuccessResult
import coil3.request.maxBitmapSize
import coil3.size.Size
import coil3.toBitmap
import io.gitlab.marcosfariasdev.tyba.extensionapi.PageImage
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.ReaderRes
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.reader_page_copy
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.reader_page_save
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.reader_page_share
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingContained
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PageActions
import io.gitlab.marcosfariasdev.tyba.sharedui.core.encodePng
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource

/** The page [page] of a chapter as PNG bytes, decoded at its own size; null when it cannot be loaded or encoded. */
suspend fun pagePng(loader: ImageLoader, context: PlatformContext, page: PageImage, headers: Map<String, String>, source: String? = null, dispatcher: CoroutineDispatcher = Dispatchers.Default): ByteArray? = withContext(dispatcher) {
    // why: user-triggered (a page menu); decoding a page that is too large or damaged can fail with an Error as well, and that is no PNG, not a crash
    runCatchingContained {
        val request = pageRequest(context, page, headers, source = source).newBuilder().size(Size.ORIGINAL)
        // why: the descramble decoder enforces its own canvas cap and exports the reconstructed page at its original resolution
        if (page.descramble != null) request.maxBitmapSize(Size.ORIGINAL)
        val result = loader.execute(request.build())
        (result as? SuccessResult)?.image?.toBitmap()?.let(::encodePng)
    }.getOrNull()
}

/** The page a menu was asked for, and where the pointer was (in the reader's coordinates). */
data class PageMenuTarget(val page: Int, val at: Offset)

/** What a page's menu offers. */
enum class PageAction { SAVE, SHARE, COPY }

/** The actions [PageActions] can do, in menu order. */
fun PageActions.available(): List<PageAction> = buildList {
    if (canSave) add(PageAction.SAVE)
    if (canShare) add(PageAction.SHARE)
    if (canCopy) add(PageAction.COPY)
}

/**
 * Asks for the page menu on a right click (desktop) or a long press (touch), without taking part in the gestures under it: a long press that
 * turns into a drag or a zoom is cancelled by the page's own handling, and a right click is consumed so it does not also show the bars.
 */
fun Modifier.pageMenuGesture(key: Any?, onMenu: (at: Offset, size: IntSize) -> Unit): Modifier = pointerInput(key) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        if (currentEvent.buttons.isSecondaryPressed) {
            down.consume()
            onMenu(down.position, size)
        } else if (awaitLongPressOrCancellation(down.id) != null) {
            onMenu(down.position, size)
        }
    }
}

/** The page of a spread (listed as drawn, left to right) under a pointer at [fraction] of its width. */
fun pageAtFraction(screen: List<Int>, fraction: Float): Int = screen[(fraction * screen.size).toInt().coerceIn(0, screen.size - 1)]

/** The dropdown of page actions at [target]; [onPick] is called with the chosen action, and the menu closes either way. */
@Composable
fun PageMenu(target: PageMenuTarget, actions: List<PageAction>, onPick: (PageAction) -> Unit, onDismiss: () -> Unit) {
    Box(Modifier.offset { IntOffset(target.at.x.toInt(), target.at.y.toInt()) }) {
        DropdownMenu(true, onDismiss, modifier = Modifier.testTag("reader-page-menu")) {
            actions.forEach { action ->
                val (label, icon) = when (action) {
                    PageAction.SAVE -> ReaderRes.string.reader_page_save to Icons.Default.Download
                    PageAction.SHARE -> ReaderRes.string.reader_page_share to Icons.Default.Share
                    PageAction.COPY -> ReaderRes.string.reader_page_copy to Icons.Default.ContentCopy
                }
                DropdownMenuItem(
                    text = { Text(stringResource(label)) },
                    leadingIcon = { Icon(icon, null) },
                    onClick = { onPick(action) },
                    modifier = Modifier.testTag("reader-page-${action.name.lowercase()}"),
                )
            }
        }
    }
}

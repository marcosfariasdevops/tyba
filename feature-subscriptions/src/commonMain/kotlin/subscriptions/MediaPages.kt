package io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BrokenImage
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.outlined.BrokenImage
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.compose.AsyncImage
import coil3.compose.AsyncImagePainter
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.size.Size
import coil3.toBitmap
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.SubscriptionsRes
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.viewer_back_channel
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.viewer_back_list
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.viewer_end
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.viewer_end_first
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.viewer_end_newer
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.viewer_end_older
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.viewer_failed
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.MediaFilter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.MediaKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.MediaState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingContained
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AdAtEnd
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MediaViewing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Thumbnail
import io.gitlab.marcosfariasdev.tyba.sharedui.core.encodePng
import io.gitlab.marcosfariasdev.tyba.sharedui.core.mediaCorrection
import io.gitlab.marcosfariasdev.tyba.sharedui.core.sourceImageModel
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.a11y_sr_loading
import io.gitlab.marcosfariasdev.tyba.uicore.resources.channel_load_more
import io.gitlab.marcosfariasdev.tyba.uicore.resources.error_try_again
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource

/** What the page after the last picture or video says. */
internal enum class MediaTail { LOADING, FAILED, MORE, END }

/** The picture of [stop], or the still of a video that does not play yet. */
@Composable
internal fun MediaStill(stop: MediaStop, source: String, zoom: MediaZoom, onTap: () -> Unit, onDone: () -> Unit) {
    val description = described(stop.piece, stop.blurred)
    if (stop.blurred) {
        Box(Modifier.fillMaxSize().pointerInput(onTap) { detectTapGestures { onTap() } }, contentAlignment = Alignment.Center) {
            Thumbnail(listOfNotNull(stop.piece.thumbnail), ContentType.VIDEO, Modifier.widthIn(max = BLURRED_MAX).semantics { contentDescription = description }, itemSource = source, decorative = true, blurred = true, typeBadge = false)
        }
        SideEffect(stop.key) { onDone() }
        return
    }
    var attempt by remember(stop.key) { mutableIntStateOf(0) }
    var loading by remember(stop.key) { mutableStateOf(true) }
    var failed by remember(stop.key) { mutableStateOf(false) }
    val picture = stop.piece.kind == MediaKind.PICTURE
    val whole = if (picture) stop.piece.picture ?: stop.piece.thumbnail else stop.piece.thumbnail
    val touch = if (picture) Modifier.mediaZoom(zoom, onTap) else Modifier.pointerInput(onTap) { detectTapGestures { onTap() } }
    Box(Modifier.fillMaxSize().then(touch), contentAlignment = Alignment.Center) {
        // why: the small picture is already here, and stands in until the whole one is
        if (loading && picture) StillImage(stop.piece.thumbnail, source, null, Modifier.fillMaxSize())
        key(attempt) {
            StillImage(whole, source, description, Modifier.fillMaxSize().testTag("viewer-picture")) { state ->
                loading = state is AsyncImagePainter.State.Loading
                failed = state is AsyncImagePainter.State.Error
                if (state is AsyncImagePainter.State.Success || failed) onDone()
            }
        }
        // why: only what is looked at closely is worth decoding at its own size
        if (picture && zoom.zoomed) StillImage(whole, source, null, Modifier.fillMaxSize(), original = true)
    }
    if (picture && loading) ViewerSpinner()
    if (picture && failed) ViewerFailed { attempt++ }
}

private val BLURRED_MAX = 320.dp

@Composable
private fun StillImage(url: String?, source: String, description: String?, modifier: Modifier, original: Boolean = false, onState: (AsyncImagePainter.State) -> Unit = {}) {
    val context = LocalPlatformContext.current
    val request = remember(url, source, original) { url?.let { pictureRequest(context, it, source, original) } }
    AsyncImage(request, description, modifier.mediaCorrection(), onState = onState, contentScale = ContentScale.Fit)
}

@Composable
internal fun ViewerSpinner() {
    val label = stringResource(CoreRes.string.a11y_sr_loading)
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { ContainedLoadingIndicator(Modifier.semantics { contentDescription = label }) }
}

@Composable
internal fun ViewerFailed(onRetry: () -> Unit) = Column(Modifier.fillMaxSize().testTag("viewer-failed"), Arrangement.spacedBy(Spacing.md, Alignment.CenterVertically), Alignment.CenterHorizontally) {
    Icon(Icons.Default.BrokenImage, null, Modifier.size(48.dp))
    Text(stringResource(SubscriptionsRes.string.viewer_failed), Modifier.padding(horizontal = Spacing.xl), textAlign = TextAlign.Center)
    FilledTonalButton(onRetry) { Text(stringResource(CoreRes.string.error_try_again)) }
}

/** After the last one: what is still to come, or that there is no more. */
@Composable
internal fun MediaTailPage(tail: MediaTail, viewing: MediaViewing, state: MediaState, onMore: () -> Unit, onBack: () -> Unit) = when (tail) {
    MediaTail.LOADING -> ViewerSpinner()

    MediaTail.FAILED -> ViewerFailed(onMore)

    MediaTail.MORE -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { FilledTonalButton(onMore) { Text(stringResource(CoreRes.string.channel_load_more)) } }

    MediaTail.END -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = Spacing.lg).testTag("viewer-end"), Arrangement.Center, Alignment.CenterHorizontally) {
        Surface(Modifier.size(80.dp), MaterialTheme.shapes.extraLarge, MaterialTheme.colorScheme.surfaceContainerHigh) { Icon(Icons.Default.Check, null, Modifier.padding(Spacing.xl), tint = MaterialTheme.colorScheme.primary) }
        Text(stringResource(SubscriptionsRes.string.viewer_end), Modifier.padding(top = Spacing.xl).semantics { heading() }, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        val whole = viewing.creator != null && viewing.search.isBlank() && state.filter == MediaFilter.ALL
        val hint = when {
            state.oldestFirst -> SubscriptionsRes.string.viewer_end_newer
            whole -> SubscriptionsRes.string.viewer_end_first
            else -> SubscriptionsRes.string.viewer_end_older
        }
        Text(stringResource(hint), Modifier.padding(top = Spacing.sm), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        FilledTonalButton(onBack, Modifier.padding(top = Spacing.xxl).heightIn(min = 48.dp), contentPadding = ButtonDefaults.ButtonWithIconContentPadding) {
            Icon(Icons.Default.GridView, null, Modifier.size(ButtonDefaults.IconSize))
            Spacer(Modifier.width(ButtonDefaults.IconSpacing))
            Text(stringResource(if (viewing.creator == null) SubscriptionsRes.string.viewer_back_list else SubscriptionsRes.string.viewer_back_channel))
        }
        viewing.ads?.let { AdAtEnd(it, Modifier.padding(top = Spacing.xxl), inViewer = true) }
    }
}

private fun pictureRequest(context: PlatformContext, url: String, source: String, original: Boolean): ImageRequest {
    val model = sourceImageModel(context, url, source)
    val request = model as? ImageRequest ?: ImageRequest.Builder(context).data(model).build()
    return if (original) request.newBuilder().size(Size.ORIGINAL).build() else request
}

/** The picture at [url] as PNG bytes, at its own size; null when it cannot be loaded or encoded. */
internal suspend fun picturePng(loader: ImageLoader, context: PlatformContext, url: String, source: String, dispatcher: CoroutineDispatcher = Dispatchers.Default): ByteArray? = withContext(dispatcher) {
    // why: a picture that is too large or damaged can fail with an Error as well, and that is no PNG, not a crash
    runCatchingContained { (loader.execute(pictureRequest(context, url, source, original = true)) as? SuccessResult)?.image?.toBitmap()?.let(::encodePng) }.getOrNull()
}

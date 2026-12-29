package io.gitlab.marcosfariasdev.tyba.sharedui.detail

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.transformations
import coil3.toBitmap
import com.materialkolor.quantize.QuantizerCelebi
import com.materialkolor.score.Score
import io.gitlab.marcosfariasdev.tyba.sharedlogic.artwork.KeptImage
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BackdropBlur
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalAccessibility
import io.gitlab.marcosfariasdev.tyba.sharedui.core.bitmapHeight
import io.gitlab.marcosfariasdev.tyba.sharedui.core.bitmapPixels
import io.gitlab.marcosfariasdev.tyba.sharedui.core.bitmapWidth
import io.gitlab.marcosfariasdev.tyba.sharedui.core.contrastRatio
import io.gitlab.marcosfariasdev.tyba.sharedui.core.extensionSource
import io.gitlab.marcosfariasdev.tyba.sharedui.core.keptImageModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Whether a detail page shows its cover's colour behind its header (Settings > Appearance); the app root provides it. */
val LocalCoverColours = staticCompositionLocalOf { true }

/** How far down the page's cover colour reaches: under the header of one column and over the contents beside it. */
internal val ColumnBackdrop = 480.dp
internal val ContentsBackdrop = 420.dp

/** How much of the colour is left at each share of the way down: it eases out, so no line shows where it ends. */
private val FADE = listOf(0f to 1f, 0.2f to 0.84f, 0.4f to 0.58f, 0.6f to 0.32f, 0.8f to 0.12f, 1f to 0f)

/** [top] fading out from [startY] to [endY]. */
private fun fade(top: Color, startY: Float, endY: Float) = Brush.verticalGradient(*FADE.map { (at, left) -> at to top.copy(alpha = top.alpha * left) }.toTypedArray(), startY = startY, endY = endY)

/** The most of the cover's colour the backdrop shows, where the text over it allows as much. */
private const val STRONGEST = 0.55f
private const val STRENGTH_STEPS = 55

/** WCAG 2's contrast for text (AA), and the one the high contrast theme keeps (AAA). */
private const val READABLE = 4.5
private const val READABLE_HIGH = 7.0

private const val SWATCHES = 32
private const val SAMPLE_PX = 64

/** The colour that stands for a cover of these ARGB [pixels]: its most telling one, or for a cover in greys the grey there is most of. Null without an opaque pixel. */
fun coverColour(pixels: IntArray): Color? {
    val opaque = pixels.filter { it ushr 24 == 0xFF }.toIntArray()
    if (opaque.isEmpty()) return null
    val swatches = QuantizerCelebi.quantize(opaque, SWATCHES)
    val most = swatches.maxByOrNull { it.value }?.key ?: return null
    return Color(Score.score(swatches, 1, most, true).first())
}

/**
 * How strong a backdrop of [colour] can be over [surface], at most [STRONGEST]: every one of [texts] keeps a contrast of [ratio] on it there and at each
 * weaker strength, since the backdrop fades out under the text. A text with less than that on the bare [surface] keeps what it has.
 */
fun backdropStrength(colour: Color, surface: Color, texts: List<Color>, ratio: Double): Float {
    val floors = texts.map { it to minOf(ratio, contrastRatio(it, surface)) }
    return (1..STRENGTH_STEPS).map { STRONGEST * it / STRENGTH_STEPS }
        .takeWhile { strength ->
            val under = colour.copy(alpha = strength).compositeOver(surface)
            floors.all { (text, floor) -> contrastRatio(text, under) >= floor }
        }
        .lastOrNull() ?: 0f
}

/**
 * The backdrop's colour for [art], as strong as the page's text allows; transparent until the header has drawn the art, [loaded] being the image it drew,
 * without any, and while it is [blurred]. Once a creator's banner is the image [drawn] over the page, the colour is the banner's. It fades in, so it is read where it is drawn.
 */
@Composable
fun backdropColour(art: DetailArt?, source: String?, blurred: Boolean, loaded: String?, drawn: String? = null): () -> Color {
    val scheme = MaterialTheme.colorScheme
    val ratio = if (LocalAccessibility.current.highContrast) READABLE_HIGH else READABLE
    // why: a cover's colour would tell a blurred page's work as its art does
    val colour = artColour(art.takeUnless { blurred || !LocalCoverColours.current }, source, loaded, drawn)
    val shown = remember(colour, scheme, ratio) {
        colour?.let { it.copy(alpha = backdropStrength(it, scheme.surface, listOf(scheme.onSurface, scheme.onSurfaceVariant, scheme.primary, scheme.error), ratio)) }
    }
    val faded = animateColorAsState(shown ?: Color.Transparent, MaterialTheme.motionScheme.slowEffectsSpec())
    return remember(faded) { { faded.value } }
}

@Composable
private fun artColour(art: DetailArt?, source: String?, loaded: String?, drawn: String?): Color? {
    val context = LocalPlatformContext.current
    val pinned = (art as? DetailArt.Cover)?.pinned
    val images = when (art) {
        is DetailArt.Cover -> art.candidates.map { it to source }
        is DetailArt.Portrait -> listOfNotNull(art.imageUrl?.let { it to (art.source ?: source) })
        is DetailArt.Collage -> art.thumbnails.mapIndexedNotNull { i, url -> url?.let { it to (art.sources.getOrNull(i) ?: source) } }.take(1)
        null -> emptyList()
    }
    // why: only the image the header drew, which is in the cache by then: the header tries it again after a failure, and one fetch serves both
    val banner = (art as? DetailArt.Portrait)?.banner?.imageUrl?.takeIf { it == drawn }
    val image = if (banner != null) banner to source else images.firstOrNull { it.first == loaded }
    // why: a page builds its art again on every state, so the load goes by what the art is
    val colour by produceState<Color?>(null, context, pinned, image) {
        value = if (pinned != null) loadColour(context, pinned, null) else image?.let { (url, from) -> loadColour(context, url, from) }
    }
    return colour
}

private val SAMPLE = BackdropBlur(radius = 2)

private suspend fun loadColour(context: PlatformContext, data: Any, source: String?, dispatcher: CoroutineDispatcher = Dispatchers.Default): Color? {
    // why: Android decodes into memory the app cannot read unless the request transforms the image, and a blurred copy also spares the count the noise
    val art = if (data is KeptImage) keptImageModel(context, data).newBuilder() else ImageRequest.Builder(context).data(data)
    val request = art.size(SAMPLE_PX).transformations(SAMPLE).apply { if (data is String) extensionSource(source, data) }.build()
    val image = (SingletonImageLoader.get(context).execute(request) as? SuccessResult)?.image ?: return null
    return withContext(dispatcher) {
        val bitmap = image.toBitmap()
        val pixel = bitmapPixels(bitmap)
        val width = bitmapWidth(bitmap)
        coverColour(IntArray(width * bitmapHeight(bitmap)) { pixel(it % width, it / width) })
    }
}

/** The cover's [colour] behind the top [height] of a page, fading to nothing; [offset] is how far the page's header has scrolled up from under the bar, null once it is gone. */
@Composable
fun Backdrop(colour: () -> Color, height: Dp, modifier: Modifier = Modifier, offset: () -> Int? = { 0 }) {
    if (!LocalCoverColours.current) return
    Box(
        modifier.fillMaxWidth().height(height).testTag("detail-backdrop").drawBehind {
            val up = offset() ?: return@drawBehind
            val top = colour()
            drawRect(fade(top, -up.toFloat(), size.height - up))
        },
    )
}

/** What is left of the cover's colour at the foot of the pane's header card. */
private const val CARD_FOOT = 0.15f

/** The cover's [colour] over [surface] on the pane's header card: strongest at the top and still there at the foot, so the card keeps its edge. */
internal fun Modifier.cardBackdrop(colour: () -> Color, surface: Color): Modifier = drawBehind {
    val top = colour()
    // why: the colour is as strong as the text allows over the surface, so it goes over that and not over the card's container
    if (top.alpha > 0f) drawRect(Brush.verticalGradient(listOf(top.compositeOver(surface), top.copy(alpha = top.alpha * CARD_FOOT).compositeOver(surface))))
}

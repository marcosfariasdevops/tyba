package io.gitlab.marcosfariasdev.tyba.sharedui.book

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookFont
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookLineSpacing
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookMargins
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookTextSize
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookTheme

// why: reading surfaces, not theme colours: a book's paper and ink are fixed by the reader's choice, whatever the app theme is
internal val LightPaper = Color(0xFFFFFFFF)
internal val LightInk = Color(0xFF1C1B1F)
internal val SepiaPaper = Color(0xFFF4ECD8)
internal val SepiaInk = Color(0xFF5B4636)
internal val DarkPaper = Color(0xFF121212)
internal val DarkInk = Color(0xFFE6E1E5)

// why: reading surfaces, not theme colours: links on the fixed papers need a contrast the app's primary may not give
private val LightLink = Color(0xFF1A5FB4)
private val SepiaLink = Color(0xFF8A4B1F)
private val DarkLink = Color(0xFF8AB4F8)

private val HEADING_SCALES = listOf(1.6f, 1.4f, 1.25f, 1.15f, 1.05f, 1.0f)
private const val CAPTION_SCALE = 0.85f
private const val MONO_SCALE = 0.9f
private const val GAP_OF_LINE = 0.6f

/** How a book is drawn: a [TextStyle] per block kind, the colours of the chosen theme and the page's margins. */
@Immutable
internal data class BookStyle(
    val body: TextStyle,
    val headings: List<TextStyle>,
    val caption: TextStyle,
    val mono: TextStyle,
    val background: Color,
    val content: Color,
    val link: Color,
    val margin: Dp,
    val paragraphGap: Dp,
    val maxColumn: Dp = 680.dp,
    val indentStep: Dp = 24.dp,
)

// why: the measurer and the Text must resolve line heights the same way, so the style says it all and nothing is inherited
private val LineHeights = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None)

private fun fontStyle(family: FontFamily, sizeSp: Float, lineSp: Float, color: Color, weight: FontWeight? = null, italic: Boolean = false) = TextStyle(
    color = color,
    fontFamily = family,
    fontSize = sizeSp.sp,
    lineHeight = lineSp.sp,
    fontWeight = weight ?: FontWeight.Normal,
    fontStyle = if (italic) FontStyle.Italic else FontStyle.Normal,
    lineHeightStyle = LineHeights,
)

@Composable
internal fun bookStyle(font: BookFont, size: BookTextSize, spacing: BookLineSpacing, margins: BookMargins, theme: BookTheme): BookStyle {
    val scheme = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val (background, content, link) = when (theme) {
        BookTheme.APP -> Triple(scheme.surface, scheme.onSurface, scheme.primary)
        BookTheme.LIGHT -> Triple(LightPaper, LightInk, LightLink)
        BookTheme.SEPIA -> Triple(SepiaPaper, SepiaInk, SepiaLink)
        BookTheme.DARK -> Triple(DarkPaper, DarkInk, DarkLink)
    }
    return remember(font, size, spacing, margins, theme, background, content, link, density) {
        val family = if (font == BookFont.SERIF) FontFamily.Serif else FontFamily.SansSerif
        val bodySp = size.sp.toFloat()
        val lineSp = bodySp * spacing.multiplier
        BookStyle(
            body = fontStyle(family, bodySp, lineSp, content),
            headings = HEADING_SCALES.map { fontStyle(family, bodySp * it, lineSp * it, content, FontWeight.Bold) },
            caption = fontStyle(family, bodySp * CAPTION_SCALE, lineSp * CAPTION_SCALE, content, italic = true),
            mono = fontStyle(FontFamily.Monospace, bodySp * MONO_SCALE, lineSp * MONO_SCALE, content),
            background = background,
            content = content,
            link = link,
            margin = margins.dp.dp,
            paragraphGap = with(density) { (lineSp * GAP_OF_LINE).sp.toDp() },
        )
    }
}

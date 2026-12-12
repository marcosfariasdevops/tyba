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
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BOOK_TEXT_SIZE_MAX
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BOOK_TEXT_SIZE_MIN
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookAlignment
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookColumnWidth
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookFont
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookLineSpacing
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookMargins
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookParagraphSpacing
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookTheme
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.atkinson_hyperlegible_next_bold
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.atkinson_hyperlegible_next_bold_italic
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.atkinson_hyperlegible_next_italic
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.atkinson_hyperlegible_next_regular
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.inter_bold
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.inter_bold_italic
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.inter_italic
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.inter_regular
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lexend_bold
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lexend_regular
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.literata_bold
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.literata_bold_italic
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.literata_italic
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.literata_regular
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.source_serif_4_bold
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.source_serif_4_bold_italic
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.source_serif_4_italic
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.source_serif_4_regular
import org.jetbrains.compose.resources.Font
import org.jetbrains.compose.resources.FontResource

// why: reading surfaces, not theme colours: a book's paper and ink are fixed by the reader's choice, whatever the app theme is
internal val LightPaper = Color(0xFFFFFFFF)
internal val LightInk = Color(0xFF1C1B1F)
internal val CreamPaper = Color(0xFFFAF6EE)
internal val CreamInk = Color(0xFF2A2520)
internal val SepiaPaper = Color(0xFFF4ECD8)
internal val SepiaInk = Color(0xFF5B4636)
internal val SlatePaper = Color(0xFF23272E)
internal val SlateInk = Color(0xFFD7DCE2)
internal val DarkPaper = Color(0xFF121212)
internal val DarkInk = Color(0xFFE6E1E5)
internal val BlackPaper = Color(0xFF000000)
internal val BlackInk = Color(0xFFDCDCDC)

// why: reading surfaces, not theme colours: links on the fixed papers need a contrast the app's primary may not give
private val LightLink = Color(0xFF1A5FB4)
private val CreamLink = Color(0xFF8A4B1F)
private val SepiaLink = Color(0xFF8A4B1F)
private val SlateLink = Color(0xFF8AB4F8)
private val DarkLink = Color(0xFF8AB4F8)
private val BlackLink = Color(0xFF8AB4F8)

private val HEADING_SCALES = listOf(1.6f, 1.4f, 1.25f, 1.15f, 1.05f, 1.0f)
private const val CAPTION_SCALE = 0.85f
private const val MONO_SCALE = 0.9f

/** Paper, ink and link colours for a fixed [BookTheme], or null when [BookTheme.APP] follows the Material theme. */
internal fun bookThemeColors(theme: BookTheme): Triple<Color, Color, Color>? = when (theme) {
    BookTheme.APP -> null
    BookTheme.LIGHT -> Triple(LightPaper, LightInk, LightLink)
    BookTheme.CREAM -> Triple(CreamPaper, CreamInk, CreamLink)
    BookTheme.SEPIA -> Triple(SepiaPaper, SepiaInk, SepiaLink)
    BookTheme.SLATE -> Triple(SlatePaper, SlateInk, SlateLink)
    BookTheme.DARK -> Triple(DarkPaper, DarkInk, DarkLink)
    BookTheme.BLACK -> Triple(BlackPaper, BlackInk, BlackLink)
}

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

/**
 * This style with automatic hyphenation on the body text in the book's [language], when [enabled] and the body is justified (a ragged edge
 * needs none). Headings and captions never hyphenate. The measurer and the drawing take the same style, so the pages agree.
 */
internal fun BookStyle.hyphenated(language: String?, enabled: Boolean): BookStyle {
    if (!enabled || body.textAlign != TextAlign.Justify) return this
    // why: Android only hyphenates under the high-quality (paragraph) break strategy
    return copy(body = body.copy(hyphens = Hyphens.Auto, lineBreak = LineBreak.Paragraph, localeList = language?.takeIf { it.isNotBlank() }?.let(::LocaleList)))
}

// why: the measurer and the Text must resolve line heights the same way, so the style says it all and nothing is inherited
private val LineHeights = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None)

private fun fontStyle(
    family: FontFamily,
    sizeSp: Float,
    lineSp: Float,
    color: Color,
    weight: FontWeight? = null,
    italic: Boolean = false,
    textAlign: TextAlign = TextAlign.Unspecified,
) = TextStyle(
    color = color,
    fontFamily = family,
    fontSize = sizeSp.sp,
    lineHeight = lineSp.sp,
    fontWeight = weight ?: FontWeight.Normal,
    fontStyle = if (italic) FontStyle.Italic else FontStyle.Normal,
    textAlign = textAlign,
    lineHeightStyle = LineHeights,
)

@Composable
private fun bookFontFamily(
    regular: FontResource,
    bold: FontResource,
    italic: FontResource? = null,
    boldItalic: FontResource? = null,
): FontFamily {
    val r = Font(regular, FontWeight.Normal, FontStyle.Normal)
    val b = Font(bold, FontWeight.Bold, FontStyle.Normal)
    val i = italic?.let { Font(it, FontWeight.Normal, FontStyle.Italic) }
    val bi = boldItalic?.let { Font(it, FontWeight.Bold, FontStyle.Italic) }
    return remember(r, b, i, bi) { FontFamily(listOfNotNull(r, b, i, bi)) }
}

/** Resolves [BookFont] to its Compose [FontFamily], loading bundled SIL OFL 1.1 resources when selected. */
@Composable
internal fun BookFont.toFontFamily(): FontFamily = when (this) {
    BookFont.SERIF -> FontFamily.Serif

    BookFont.SANS -> FontFamily.SansSerif

    BookFont.LITERATA -> bookFontFamily(
        Res.font.literata_regular,
        Res.font.literata_bold,
        Res.font.literata_italic,
        Res.font.literata_bold_italic,
    )

    BookFont.SOURCE_SERIF -> bookFontFamily(
        Res.font.source_serif_4_regular,
        Res.font.source_serif_4_bold,
        Res.font.source_serif_4_italic,
        Res.font.source_serif_4_bold_italic,
    )

    BookFont.INTER -> bookFontFamily(
        Res.font.inter_regular,
        Res.font.inter_bold,
        Res.font.inter_italic,
        Res.font.inter_bold_italic,
    )

    BookFont.ATKINSON -> bookFontFamily(
        Res.font.atkinson_hyperlegible_next_regular,
        Res.font.atkinson_hyperlegible_next_bold,
        Res.font.atkinson_hyperlegible_next_italic,
        Res.font.atkinson_hyperlegible_next_bold_italic,
    )

    BookFont.LEXEND -> bookFontFamily(
        Res.font.lexend_regular,
        Res.font.lexend_bold,
    )
}

@Composable
internal fun bookStyle(
    font: BookFont,
    sizeSp: Int,
    spacing: BookLineSpacing,
    margins: BookMargins,
    theme: BookTheme,
    alignment: BookAlignment = BookAlignment.LEFT,
    paragraphSpacing: BookParagraphSpacing = BookParagraphSpacing.NORMAL,
    columnWidth: BookColumnWidth = BookColumnWidth.NORMAL,
    custom: FontFamily? = null,
): BookStyle {
    val scheme = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val family = custom ?: font.toFontFamily()
    val (background, content, link) = bookThemeColors(theme) ?: Triple(scheme.surface, scheme.onSurface, scheme.primary)
    return remember(family, sizeSp, spacing, margins, alignment, paragraphSpacing, columnWidth, background, content, link, density) {
        val bodySp = sizeSp.coerceIn(BOOK_TEXT_SIZE_MIN, BOOK_TEXT_SIZE_MAX).toFloat()
        val lineSp = bodySp * spacing.multiplier
        val bodyAlign = if (alignment == BookAlignment.JUSTIFIED) TextAlign.Justify else TextAlign.Start
        BookStyle(
            body = fontStyle(family, bodySp, lineSp, content, textAlign = bodyAlign),
            headings = HEADING_SCALES.map { fontStyle(family, bodySp * it, lineSp * it, content, FontWeight.Bold) },
            caption = fontStyle(family, bodySp * CAPTION_SCALE, lineSp * CAPTION_SCALE, content, italic = true),
            mono = fontStyle(FontFamily.Monospace, bodySp * MONO_SCALE, lineSp * MONO_SCALE, content),
            background = background,
            content = content,
            link = link,
            margin = margins.dp.dp,
            paragraphGap = with(density) { (lineSp * paragraphSpacing.multiplier).sp.toDp() },
            maxColumn = columnWidth.dp.dp,
        )
    }
}

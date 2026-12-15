package io.gitlab.marcosfariasdev.tyba.sharedlogic.book

import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PagesPerScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ReaderFullscreenPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ReaderOrientationPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.TapZonesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.VolumeKeysPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.boolPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.enumPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.stringPref

public const val BOOK_TEXT_SIZE_MIN: Int = 12
public const val BOOK_TEXT_SIZE_MAX: Int = 36
public const val BOOK_TEXT_SIZE_DEFAULT: Int = 18
public const val BOOK_TEXT_SIZE_STEP: Int = 1

public enum class BookFlow { PAGED, SCROLL }

public enum class BookFont { SERIF, SANS, LITERATA, SOURCE_SERIF, INTER, ATKINSON, LEXEND }

public enum class BookLineSpacing(public val multiplier: Float) { TIGHT(1.3f), NORMAL(1.5f), LOOSE(1.8f) }

public enum class BookMargins(public val dp: Int) { NARROW(12), NORMAL(24), WIDE(48) }

public enum class BookTheme { APP, LIGHT, CREAM, SEPIA, SLATE, DARK, BLACK }

public enum class BookAlignment { LEFT, JUSTIFIED }

public enum class BookParagraphSpacing(public val multiplier: Float) { TIGHT(0.35f), NORMAL(0.6f), LOOSE(1.0f) }

public enum class BookColumnWidth(public val dp: Int) { NARROW(560), NORMAL(680), WIDE(820) }

/**
 * Decodes [BookTextSizePref]: an integer in [BOOK_TEXT_SIZE_MIN]..[BOOK_TEXT_SIZE_MAX], or one of the legacy
 * six-step enum names (`XS`..`XXL`) so existing synced preferences migrate cleanly (docs/reader.md).
 */
public fun decodeBookTextSize(raw: String): Int? = when (raw) {
    "XS" -> 14
    "S" -> 16
    "M" -> 18
    "L" -> 20
    "XL" -> 24
    "XXL" -> 28
    else -> raw.toIntOrNull()?.takeIf { it in BOOK_TEXT_SIZE_MIN..BOOK_TEXT_SIZE_MAX }
}

public val BookFlowPref: Pref<BookFlow> = enumPref("reader.book.flow", PrefScope.SYNCED, BookFlow.PAGED)
public val BookPagesPerScreenPref: Pref<PagesPerScreen> = enumPref("reader.book.pagesPerScreen", PrefScope.SYNCED, PagesPerScreen.AUTO)
public val BookFontPref: Pref<BookFont> = enumPref("reader.book.font", PrefScope.SYNCED, BookFont.SERIF)

/** An imported font ([customFontRef]); empty means [BookFontPref] decides. A device without the file shows Serif and says so. */
public val BookCustomFontPref: Pref<String> = stringPref("reader.book.customFont", PrefScope.SYNCED)

/** Automatic hyphenation of justified text; has no effect on a platform that cannot hyphenate (docs/reader.md). */
public val BookHyphenationPref: Pref<Boolean> = boolPref("reader.book.hyphenation", PrefScope.SYNCED, true)
public val BookTextSizePref: Pref<Int> = Pref("reader.book.size", PrefScope.SYNCED, BOOK_TEXT_SIZE_DEFAULT, Int::toString, ::decodeBookTextSize)
public val BookAlignmentPref: Pref<BookAlignment> = enumPref("reader.book.alignment", PrefScope.SYNCED, BookAlignment.LEFT)
public val BookLineSpacingPref: Pref<BookLineSpacing> = enumPref("reader.book.lineSpacing", PrefScope.SYNCED, BookLineSpacing.NORMAL)
public val BookParagraphSpacingPref: Pref<BookParagraphSpacing> = enumPref("reader.book.paragraphSpacing", PrefScope.SYNCED, BookParagraphSpacing.NORMAL)
public val BookMarginsPref: Pref<BookMargins> = enumPref("reader.book.margins", PrefScope.SYNCED, BookMargins.NORMAL)
public val BookColumnWidthPref: Pref<BookColumnWidth> = enumPref("reader.book.columnWidth", PrefScope.SYNCED, BookColumnWidth.NORMAL)
public val BookThemePref: Pref<BookTheme> = enumPref("reader.book.theme", PrefScope.SYNCED, BookTheme.APP)
public val BookStatusBarPref: Pref<Boolean> = boolPref("reader.book.statusBar", PrefScope.SYNCED, true)

/** The book settings a work can hold its own value of (docs/reader.md, docs/reader.md, docs/reader.md); tap zones, fullscreen, orientation and volume keys are shared with comics. */
public val BookReaderPrefs: List<Pref<*>> = listOf(
    BookFlowPref,
    BookPagesPerScreenPref,
    BookFontPref,
    BookCustomFontPref,
    BookTextSizePref,
    BookAlignmentPref,
    BookHyphenationPref,
    BookLineSpacingPref,
    BookParagraphSpacingPref,
    BookMarginsPref,
    BookColumnWidthPref,
    BookThemePref,
    BookStatusBarPref,
    TapZonesPref,
    ReaderFullscreenPref,
    ReaderOrientationPref,
    VolumeKeysPref,
)

package io.gitlab.marcosfariasdev.tyba.sharedlogic.book

import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.TapZonesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.enumPref

public enum class BookFlow { PAGED, SCROLL }

public enum class BookFont { SERIF, SANS }

public enum class BookTextSize(public val sp: Int) { XS(14), S(16), M(18), L(20), XL(24), XXL(28) }

public enum class BookLineSpacing(public val multiplier: Float) { TIGHT(1.3f), NORMAL(1.5f), LOOSE(1.8f) }

public enum class BookMargins(public val dp: Int) { NARROW(12), NORMAL(24), WIDE(48) }

public enum class BookTheme { APP, LIGHT, SEPIA, DARK }

public val BookFlowPref: Pref<BookFlow> = enumPref("reader.book.flow", PrefScope.SYNCED, BookFlow.PAGED)
public val BookFontPref: Pref<BookFont> = enumPref("reader.book.font", PrefScope.SYNCED, BookFont.SERIF)
public val BookTextSizePref: Pref<BookTextSize> = enumPref("reader.book.size", PrefScope.SYNCED, BookTextSize.M)
public val BookLineSpacingPref: Pref<BookLineSpacing> = enumPref("reader.book.lineSpacing", PrefScope.SYNCED, BookLineSpacing.NORMAL)
public val BookMarginsPref: Pref<BookMargins> = enumPref("reader.book.margins", PrefScope.SYNCED, BookMargins.NORMAL)
public val BookThemePref: Pref<BookTheme> = enumPref("reader.book.theme", PrefScope.SYNCED, BookTheme.APP)

/** The book settings a work can hold its own value of (ADR 0122, ADR 0104); [TapZonesPref] is shared with comics. */
public val BookReaderPrefs: List<Pref<*>> = listOf(BookFlowPref, BookFontPref, BookTextSizePref, BookLineSpacingPref, BookMarginsPref, BookThemePref, TapZonesPref)

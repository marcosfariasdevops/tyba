package io.gitlab.marcosfariasdev.tyba.sharedui.book

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookCustomFontPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookHyphenationPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedui.ActionRow
import io.gitlab.marcosfariasdev.tyba.sharedui.SwitchRow
import io.gitlab.marcosfariasdev.tyba.sharedui.rememberPref
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_font_custom
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_font_custom_active
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_font_custom_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_font_custom_missing
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_font_import
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_font_import_failed
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_font_remove
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_hyphenation
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_hyphenation_hint
import org.jetbrains.compose.resources.stringResource

/** Settings > Reading > Books: import a .ttf or .otf font, or remove the imported one (the default for every book). */
@Composable
internal fun CustomFontSetting(library: Library) {
    val pref = rememberPref(library, BookCustomFontPref)
    val custom = rememberCustomFont(library, pref.value)
    var failed by remember { mutableStateOf(false) }
    val import = rememberFontImporter(library) { ref ->
        failed = ref == null
        if (ref != null) pref.set(ref)
    }
    val hint = stringResource(
        when {
            failed -> Res.string.book_font_import_failed
            custom == CustomFont.Missing -> Res.string.book_font_custom_missing
            custom is CustomFont.Ready -> Res.string.book_font_custom_active
            else -> Res.string.book_font_custom_hint
        },
    )
    ActionRow(
        stringResource(Res.string.book_font_custom),
        hint,
        action = stringResource(Res.string.book_font_import),
        secondary = if (custom == CustomFont.None) null else stringResource(Res.string.book_font_remove),
        onSecondary = {
            failed = false
            pref.set("")
        },
    ) { import() }
}

/** The default of automatic hyphenation; shown only where the platform can hyphenate. */
@Composable
internal fun HyphenationSetting(library: Library) {
    if (!hyphenationSupported) return
    val pref = rememberPref(library, BookHyphenationPref)
    SwitchRow(stringResource(Res.string.book_hyphenation), stringResource(Res.string.book_hyphenation_hint), pref.value, onChange = pref::set)
}

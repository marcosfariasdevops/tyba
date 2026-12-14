package io.gitlab.marcosfariasdev.tyba.sharedui.book

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookCustomFontPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedui.Setting
import io.gitlab.marcosfariasdev.tyba.sharedui.player.LocalPlayerUi
import io.gitlab.marcosfariasdev.tyba.sharedui.rememberPref
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_font_custom_active
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_font_custom_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_font_custom_missing
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_font_import
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_font_import_failed
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_font_remove
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.ActionRow
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.SwitchRow
import org.jetbrains.compose.resources.stringResource

/** Settings > Reading > Books: import a .ttf or .otf font, or remove the imported one (the default for every book). */
@Composable
internal fun CustomFontSetting() {
    // why: the custom font's files and importer still take Library until the reader's split from it (#716); the page itself no longer does
    val library = LocalPlayerUi.current.library
    val pref = rememberPref(library.prefs, BookCustomFontPref)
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
        Setting.bookCustomFont,
        action = stringResource(Res.string.book_font_import),
        secondary = if (custom == CustomFont.None) null else stringResource(Res.string.book_font_remove),
        onSecondary = {
            failed = false
            pref.set("")
        },
        hint = hint,
    ) { import() }
}

/** The default of automatic hyphenation; shown only where the platform can hyphenate. */
@Composable
internal fun HyphenationSetting(prefs: PrefStore) {
    if (!hyphenationSupported) return
    SwitchRow(Setting.bookHyphenation, prefs)
}

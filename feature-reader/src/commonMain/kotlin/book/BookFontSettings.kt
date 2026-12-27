package io.gitlab.marcosfariasdev.tyba.sharedui.book

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.ReaderRes
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.book_font_custom_active
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.book_font_custom_missing
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.book_font_import
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.book_font_import_failed
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.book_font_remove
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookCustomFontPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ActionRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Setting
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsModel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SwitchRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberPref
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.book_font_custom_hint
import org.jetbrains.compose.resources.stringResource

/** Settings > Reading > Books: import a .ttf or .otf font, or remove the imported one (the default for every book). */
@Composable
fun CustomFontSetting(model: SettingsModel) {
    val pref = rememberPref(model.prefs, BookCustomFontPref)
    val custom = rememberCustomFont(pref.value, model::fontFile)
    var failed by remember { mutableStateOf(false) }
    val import = rememberFontImporter(model::importFont) { ref ->
        failed = ref == null
        if (ref != null) pref.set(ref)
    }
    val hint = stringResource(
        when {
            failed -> ReaderRes.string.book_font_import_failed
            custom == CustomFont.Missing -> ReaderRes.string.book_font_custom_missing
            custom is CustomFont.Ready -> ReaderRes.string.book_font_custom_active
            else -> CoreRes.string.book_font_custom_hint
        },
    )
    ActionRow(
        Setting.bookCustomFont,
        action = stringResource(ReaderRes.string.book_font_import),
        secondary = if (custom == CustomFont.None) null else stringResource(ReaderRes.string.book_font_remove),
        onSecondary = {
            failed = false
            pref.set("")
        },
        hint = hint,
    ) { import() }
}

/** The default of automatic hyphenation; shown only where the platform can hyphenate. */
@Composable
fun HyphenationSetting(prefs: PrefStore) {
    if (!hyphenationSupported) return
    SwitchRow(Setting.bookHyphenation, prefs)
}

package io.gitlab.marcosfariasdev.tyba.sharedui.reader

import androidx.compose.runtime.Composable
import io.gitlab.marcosfariasdev.tyba.extensionapi.ReadingMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookAlignment
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookColumnWidth
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookFlow
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookFont
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookLineSpacing
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookMargins
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookParagraphSpacing
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookTheme
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.PageDim
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.PageFit
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.PageGap
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.PagesPerScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.ReaderBackground
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.ReaderOrientation
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.TapZones
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.VolumeKeys
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.ZoomStart
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.ChapterBlockPresets
import io.gitlab.marcosfariasdev.tyba.sharedui.book.CustomFontSetting
import io.gitlab.marcosfariasdev.tyba.sharedui.book.HyphenationSetting
import io.gitlab.marcosfariasdev.tyba.sharedui.book.label
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ChoiceRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.GroupSizeRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalDesktop
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Section
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Setting
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsModel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SwitchRow
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.book_size_sp
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

private val BOOK_SIZE_PRESETS = listOf(12, 14, 16, 18, 20, 22, 24, 28, 32, 36)

/**
 * Settings › Reading: the reader defaults, every section under its header when [shown] is null, or [shown] alone. Settings draws it through
 * the slot the app shell passes.
 * why: these are the defaults every work opens with until it gets its own value in the reader (docs/reader.md).
 */
@Composable
fun ReaderDefaultsSettings(model: SettingsModel, shown: SettingsSection?) {
    Section(SettingsSection.READER_READING, shown) {
        ChoiceRow(Setting.readerMode, model.prefs, labelled(ReadingMode.entries) { it.label })
        ChoiceRow(Setting.readerTapZones, model.prefs, labelled(TapZones.entries) { it.label })
        SwitchRow(Setting.readerSkipRead, model.prefs)
        if (Setting.readerVolumeKeys.shownOn(LocalDesktop.current)) {
            ChoiceRow(Setting.readerVolumeKeys, model.prefs, labelled(VolumeKeys.entries) { it.label })
            ChoiceRow(Setting.readerOrientation, model.prefs, labelled(ReaderOrientation.entries) { it.label })
        }
        GroupSizeRow(Setting.readerPerGroup, model.prefs, ChapterBlockPresets)
    }
    Section(SettingsSection.READER_LAYOUT, shown) {
        ChoiceRow(Setting.readerGap, model.prefs, labelled(PageGap.entries) { it.label })
        ChoiceRow(Setting.readerPerScreen, model.prefs, labelled(PagesPerScreen.entries) { it.label })
        ChoiceRow(Setting.readerFit, model.prefs, labelled(PageFit.entries) { it.label })
        ChoiceRow(Setting.readerZoomStart, model.prefs, labelled(ZoomStart.entries) { it.label })
        SwitchRow(Setting.readerFirstAlone, model.prefs)
        SwitchRow(Setting.readerSplitWide, model.prefs)
        SwitchRow(Setting.readerCropBorders, model.prefs)
    }
    Section(SettingsSection.READER_DISPLAY, shown) {
        ChoiceRow(Setting.readerBackground, model.prefs, labelled(ReaderBackground.entries) { it.label })
        SwitchRow(Setting.readerPageChip, model.prefs)
        SwitchRow(Setting.readerGrayscale, model.prefs)
        SwitchRow(Setting.readerInvert, model.prefs)
        ChoiceRow(Setting.readerDim, model.prefs, labelled(PageDim.entries) { it.label })
        SwitchRow(Setting.readerFullscreen, model.prefs)
    }
    Section(SettingsSection.READER_BOOKS, shown) {
        ChoiceRow(Setting.bookFlow, model.prefs, labelled(BookFlow.entries) { it.label })
        ChoiceRow(Setting.bookPagesPerScreen, model.prefs, labelled(PagesPerScreen.entries) { it.label })
        ChoiceRow(Setting.bookFont, model.prefs, labelled(BookFont.entries) { it.label })
        CustomFontSetting(model)
        ChoiceRow(Setting.bookSize, model.prefs, BOOK_SIZE_PRESETS.map { it to stringResource(CoreRes.string.book_size_sp, it) })
        ChoiceRow(Setting.bookAlignment, model.prefs, labelled(BookAlignment.entries) { it.label })
        HyphenationSetting(model.prefs)
        ChoiceRow(Setting.bookLineSpacing, model.prefs, labelled(BookLineSpacing.entries) { it.label })
        ChoiceRow(Setting.bookParagraphSpacing, model.prefs, labelled(BookParagraphSpacing.entries) { it.label })
        ChoiceRow(Setting.bookMargins, model.prefs, labelled(BookMargins.entries) { it.label })
        ChoiceRow(Setting.bookColumnWidth, model.prefs, labelled(BookColumnWidth.entries) { it.label })
        ChoiceRow(Setting.bookTheme, model.prefs, labelled(BookTheme.entries) { it.label })
        SwitchRow(Setting.bookStatusBar, model.prefs)
    }
}

@Composable
private fun <T> labelled(options: List<T>, label: (T) -> StringResource): List<Pair<T, String>> = options.map { it to stringResource(label(it)) }

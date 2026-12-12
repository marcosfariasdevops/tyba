package io.gitlab.marcosfariasdev.tyba.sharedui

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
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ChapterBlockPresets
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PageDim
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PageFit
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PageGap
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PagesPerScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ReaderBackground
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ReaderOrientation
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.TapZones
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.VolumeKeys
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ZoomStart
import io.gitlab.marcosfariasdev.tyba.sharedui.book.CustomFontSetting
import io.gitlab.marcosfariasdev.tyba.sharedui.book.HyphenationSetting
import io.gitlab.marcosfariasdev.tyba.sharedui.book.label
import io.gitlab.marcosfariasdev.tyba.sharedui.reader.label
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_size_sp
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

private val BOOK_SIZE_PRESETS = listOf(12, 14, 16, 18, 20, 22, 24, 28, 32, 36)

// why: these are the defaults every work opens with until it gets its own value in the reader (docs/reader.md).
@Composable
internal fun ReaderDefaultsSettings(library: Library, shown: SettingsSection?) {
    Section(SettingsSection.READER_READING, shown) {
        ChoiceRow(Setting.readerMode, library, labelled(ReadingMode.entries) { it.label })
        ChoiceRow(Setting.readerTapZones, library, labelled(TapZones.entries) { it.label })
        SwitchRow(Setting.readerSkipRead, library)
        if (!LocalDesktop.current) {
            ChoiceRow(Setting.readerVolumeKeys, library, labelled(VolumeKeys.entries) { it.label })
            ChoiceRow(Setting.readerOrientation, library, labelled(ReaderOrientation.entries) { it.label })
        }
        GroupSizeRow(Setting.readerPerGroup, library, ChapterBlockPresets)
    }
    Section(SettingsSection.READER_LAYOUT, shown) {
        ChoiceRow(Setting.readerGap, library, labelled(PageGap.entries) { it.label })
        ChoiceRow(Setting.readerPerScreen, library, labelled(PagesPerScreen.entries) { it.label })
        ChoiceRow(Setting.readerFit, library, labelled(PageFit.entries) { it.label })
        ChoiceRow(Setting.readerZoomStart, library, labelled(ZoomStart.entries) { it.label })
        SwitchRow(Setting.readerFirstAlone, library)
        SwitchRow(Setting.readerSplitWide, library)
        SwitchRow(Setting.readerCropBorders, library)
    }
    Section(SettingsSection.READER_DISPLAY, shown) {
        ChoiceRow(Setting.readerBackground, library, labelled(ReaderBackground.entries) { it.label })
        SwitchRow(Setting.readerPageChip, library)
        SwitchRow(Setting.readerGrayscale, library)
        SwitchRow(Setting.readerInvert, library)
        ChoiceRow(Setting.readerDim, library, labelled(PageDim.entries) { it.label })
        SwitchRow(Setting.readerFullscreen, library)
    }
    Section(SettingsSection.READER_BOOKS, shown) {
        ChoiceRow(Setting.bookFlow, library, labelled(BookFlow.entries) { it.label })
        ChoiceRow(Setting.bookPagesPerScreen, library, labelled(PagesPerScreen.entries) { it.label })
        ChoiceRow(Setting.bookFont, library, labelled(BookFont.entries) { it.label })
        CustomFontSetting(library)
        ChoiceRow(Setting.bookSize, library, BOOK_SIZE_PRESETS.map { it to stringResource(Res.string.book_size_sp, it) })
        ChoiceRow(Setting.bookAlignment, library, labelled(BookAlignment.entries) { it.label })
        HyphenationSetting(library)
        ChoiceRow(Setting.bookLineSpacing, library, labelled(BookLineSpacing.entries) { it.label })
        ChoiceRow(Setting.bookParagraphSpacing, library, labelled(BookParagraphSpacing.entries) { it.label })
        ChoiceRow(Setting.bookMargins, library, labelled(BookMargins.entries) { it.label })
        ChoiceRow(Setting.bookColumnWidth, library, labelled(BookColumnWidth.entries) { it.label })
        ChoiceRow(Setting.bookTheme, library, labelled(BookTheme.entries) { it.label })
        SwitchRow(Setting.bookStatusBar, library)
    }
}

@Composable
private fun <T> labelled(options: List<T>, label: (T) -> StringResource): List<Pair<T, String>> = options.map { it to stringResource(label(it)) }

package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.runtime.Composable
import io.gitlab.marcosfariasdev.tyba.extensionapi.ReadingMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PageFit
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PageGap
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PagesPerScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ReaderBackground
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.TapZones
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ZoomStart
import io.gitlab.marcosfariasdev.tyba.sharedui.reader.label
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** Settings > Reader: the defaults every work opens with until it is given its own value in the reader (ADR 0104). */
@Composable
internal fun ReaderDefaultsSettings(library: Library, shown: SettingsSection?) {
    Section(SettingsSection.READER_READING, shown) {
        ChoiceRow(Setting.readerMode, library, labelled(ReadingMode.entries) { it.label })
        ChoiceRow(Setting.readerTapZones, library, labelled(TapZones.entries) { it.label })
        SwitchRow(Setting.readerSkipRead, library)
        ChoiceRow(Setting.readerPerGroup, library, ChaptersPerGroupOptions.map { it to it.toString() })
    }
    Section(SettingsSection.READER_LAYOUT, shown) {
        ChoiceRow(Setting.readerGap, library, labelled(PageGap.entries) { it.label })
        ChoiceRow(Setting.readerPerScreen, library, labelled(PagesPerScreen.entries) { it.label })
        ChoiceRow(Setting.readerFit, library, labelled(PageFit.entries) { it.label })
        ChoiceRow(Setting.readerZoomStart, library, labelled(ZoomStart.entries) { it.label })
        SwitchRow(Setting.readerFirstAlone, library)
    }
    Section(SettingsSection.READER_DISPLAY, shown) {
        ChoiceRow(Setting.readerBackground, library, labelled(ReaderBackground.entries) { it.label })
        SwitchRow(Setting.readerPageChip, library)
    }
}

@Composable
private fun <T> labelled(options: List<T>, label: (T) -> StringResource): List<Pair<T, String>> = options.map { it to stringResource(label(it)) }

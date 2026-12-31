package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.SettingsRes
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.feed_start_last_used
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedStart
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.RecentWindow
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.EpisodeBlockPresets
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ChoiceRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.GroupSizeRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LibrarySection
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Section
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Setting
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsModel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SwitchRow
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_kind_all
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_kind_audiobooks
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_kind_automatic
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_kind_books
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_kind_comics
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_kind_music
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_kind_podcasts
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_kind_series
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_kind_videos
import io.gitlab.marcosfariasdev.tyba.uicore.resources.updates_days
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** Feed & library › Feed: the type the Feed opens on, and how many days Recent goes back, whether it hides what is finished and whether Also new shows. */
@Composable
fun FeedSection(model: SettingsModel, shown: SettingsSection?) = Section(SettingsSection.FEED, shown) {
    ChoiceRow(Setting.feedStart, model.prefs, FeedStart.entries.map { it to stringResource(it.label) })
    ChoiceRow(Setting.feedRecentWindow, model.prefs, RecentWindow.entries.map { it to stringResource(CoreRes.string.updates_days, it.days) })
    SwitchRow(Setting.feedHideFinished, model.prefs)
    SwitchRow(Setting.feedAlsoNew, model.prefs)
}

/** Feed & library › Library: the section it opens on, and how many episodes a series' groups hold. */
@Composable
fun LibraryDefaultsSection(model: SettingsModel, shown: SettingsSection?) = Section(SettingsSection.LIBRARY, shown) {
    // why: To link leaves Library while nothing waits there, so it is no place to start on
    val sections = LibrarySection.entries.filter { it != LibrarySection.TO_LINK && (it != LibrarySection.TORRENTS || model.torrentAccess != null) && (it != LibrarySection.TELEGRAM || model.hasTelegram) }
    Box(Modifier.testTag("library-start")) { ChoiceRow(Setting.libraryStart, model.prefs, sections.map { it to stringResource(it.label) }) }
    GroupSizeRow(Setting.seriesEpisodesPerGroup, model.prefs, EpisodeBlockPresets)
}

private val FeedStart.label: StringResource
    get() = when (this) {
        FeedStart.LAST_USED -> SettingsRes.string.feed_start_last_used
        FeedStart.AUTOMATIC -> CoreRes.string.feed_kind_automatic
        FeedStart.DYNAMIC -> CoreRes.string.feed_kind_all
        FeedStart.VIDEOS -> CoreRes.string.feed_kind_videos
        FeedStart.SERIES -> CoreRes.string.feed_kind_series
        FeedStart.COMICS -> CoreRes.string.feed_kind_comics
        FeedStart.MUSIC -> CoreRes.string.feed_kind_music
        FeedStart.PODCASTS -> CoreRes.string.feed_kind_podcasts
        FeedStart.BOOKS -> CoreRes.string.feed_kind_books
        FeedStart.AUDIOBOOKS -> CoreRes.string.feed_kind_audiobooks
    }

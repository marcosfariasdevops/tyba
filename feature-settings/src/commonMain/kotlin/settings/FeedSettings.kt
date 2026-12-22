package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.runtime.Composable
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.SettingsRes
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.feed_start_last_used
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedStart
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ChoiceRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Section
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Setting
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsModel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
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
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** Library & feed › Feed: the type the Feed opens on. */
@Composable
fun FeedSection(model: SettingsModel, shown: SettingsSection?) = Section(SettingsSection.FEED, shown) {
    ChoiceRow(Setting.feedStart, model.prefs, FeedStart.entries.map { it to stringResource(it.label) })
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

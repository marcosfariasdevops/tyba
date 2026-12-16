package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedStart
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_kind_automatic
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_kind_comics
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_kind_dynamic
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_kind_music
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_kind_videos
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_start_last_used
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** Library & feed › Feed: the type the Feed opens on. */
@Composable
internal fun FeedSection(model: SettingsModel, shown: SettingsSection?) = Section(SettingsSection.FEED, shown) {
    Box(Modifier.testTag("feed-start")) {
        ChoiceRow(Setting.feedStart, model.prefs, FeedStart.entries.map { it to stringResource(it.label) })
    }
}

private val FeedStart.label: StringResource
    get() = when (this) {
        FeedStart.LAST_USED -> Res.string.feed_start_last_used
        FeedStart.AUTOMATIC -> Res.string.feed_kind_automatic
        FeedStart.DYNAMIC -> Res.string.feed_kind_dynamic
        FeedStart.VIDEOS -> Res.string.feed_kind_videos
        FeedStart.COMICS -> Res.string.feed_kind_comics
        FeedStart.MUSIC -> Res.string.feed_kind_music
    }

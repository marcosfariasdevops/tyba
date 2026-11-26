package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import io.gitlab.marcosfariasdev.tyba.core.library.CommentsBelowPref
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.core.library.HideExploreFeedsPref
import io.gitlab.marcosfariasdev.tyba.core.library.HideLivesPref
import io.gitlab.marcosfariasdev.tyba.core.library.HideMembersOnlyPref
import io.gitlab.marcosfariasdev.tyba.core.library.HideShortsPref
import io.gitlab.marcosfariasdev.tyba.core.library.HideUpNextPref
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.Pref
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun DistractionsSettings(library: Library, shown: SettingsSection?) {
    Section(SettingsSection.DISTRACTIONS, shown) {
        PrefSwitch(library, "hide-shorts", Setting.distractionsShorts)
        PrefSwitch(library, "hide-lives", Setting.distractionsLives)
        PrefSwitch(library, "hide-up-next", Setting.distractionsUpNext)
        PrefSwitch(library, "hide-explore", Setting.distractionsExplore)
        PrefSwitch(library, "hide-members-only", Setting.distractionsMembersOnly)
        PrefSwitch(library, "comments-below", Setting.distractionsComments)
        Box(Modifier.testTag("age-rating")) { ChoiceRow(Setting.ageRating, library, ContentRating.entries.map { it to stringResource(it.label) }) }
        HiddenWordsSettings(library)
    }
}

internal val ContentRating.label get() = when (this) {
    ContentRating.SAFE -> Res.string.rating_safe
    ContentRating.SUGGESTIVE -> Res.string.rating_suggestive
    ContentRating.EROTICA -> Res.string.rating_erotica
    ContentRating.PORNOGRAPHIC -> Res.string.rating_pornographic
}

@Composable
private fun PrefSwitch(library: Library, tag: String, setting: Setting) {
    Box(Modifier.testTag(tag)) { SwitchRow(setting, library) }
}

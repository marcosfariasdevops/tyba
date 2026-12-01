package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.rating_erotica
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.rating_pornographic
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.rating_safe
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.rating_suggestive
import org.jetbrains.compose.resources.stringResource

/** Content & filters › Hide: what the feed, the player and search leave out. */
@Composable
internal fun DistractionsSettings(library: Library, shown: SettingsSection?) {
    Section(SettingsSection.DISTRACTIONS, shown) {
        PrefSwitch(library, "hide-shorts", Setting.distractionsShorts)
        PrefSwitch(library, "hide-lives", Setting.distractionsLives)
        PrefSwitch(library, "hide-up-next", Setting.distractionsUpNext)
        PrefSwitch(library, "hide-explore", Setting.distractionsExplore)
        PrefSwitch(library, "hide-members-only", Setting.distractionsMembersOnly)
        HiddenWordsSettings(library)
    }
}

/** Content & filters › Content rating. */
@Composable
internal fun RatingSection(library: Library, shown: SettingsSection?) = Section(SettingsSection.RATING, shown) {
    Box(Modifier.testTag("age-rating")) { ChoiceRow(Setting.ageRating, library, ContentRating.entries.map { it to stringResource(it.label) }) }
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

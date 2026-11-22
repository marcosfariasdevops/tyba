package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import io.gitlab.marcosfariasdev.tyba.core.library.CommentsBelowPref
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
        PrefSwitch(library, HideShortsPref, "hide-shorts", Setting.distractionsShorts)
        PrefSwitch(library, HideLivesPref, "hide-lives", Setting.distractionsLives)
        PrefSwitch(library, HideUpNextPref, "hide-up-next", Setting.distractionsUpNext)
        PrefSwitch(library, HideExploreFeedsPref, "hide-explore", Setting.distractionsExplore)
        PrefSwitch(library, HideMembersOnlyPref, "hide-members-only", Setting.distractionsMembersOnly)
        PrefSwitch(library, CommentsBelowPref, "comments-below", Setting.distractionsComments)
        HiddenWordsSettings(library)
    }
}

@Composable
private fun PrefSwitch(library: Library, pref: Pref<Boolean>, tag: String, setting: Setting) {
    val on = rememberPref(library, pref)
    Box(Modifier.testTag(tag)) { SwitchRow(setting, on.value) { on.set(it) } }
}

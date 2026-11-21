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
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun DistractionsSettings(library: Library, shown: SettingsSection?) {
    Section(SettingsSection.DISTRACTIONS, shown) {
        PrefSwitch(library, HideShortsPref, "hide-shorts", Res.string.distractions_shorts, Res.string.distractions_shorts_hint)
        PrefSwitch(library, HideLivesPref, "hide-lives", Res.string.distractions_lives, Res.string.distractions_lives_hint)
        PrefSwitch(library, HideUpNextPref, "hide-up-next", Res.string.distractions_up_next, Res.string.distractions_up_next_hint)
        PrefSwitch(library, HideExploreFeedsPref, "hide-explore", Res.string.distractions_explore, Res.string.distractions_explore_hint)
        PrefSwitch(library, HideMembersOnlyPref, "hide-members-only", Res.string.distractions_members_only, Res.string.distractions_members_only_hint)
        PrefSwitch(library, CommentsBelowPref, "comments-below", Res.string.distractions_comments, Res.string.distractions_comments_hint)
        HiddenWordsSettings(library)
    }
}

@Composable
private fun PrefSwitch(library: Library, pref: Pref<Boolean>, tag: String, title: StringResource, hint: StringResource) {
    val on = rememberPref(library, pref)
    Box(Modifier.testTag(tag)) { SwitchRow(stringResource(title), stringResource(hint), on.value) { on.set(it) } }
}

/** Distractions settings, searched from Settings. */
internal val DistractionsSearch = listOf(
    SettingEntry(SettingsSection.DISTRACTIONS, Res.string.distractions_shorts, Res.string.distractions_shorts_hint),
    SettingEntry(SettingsSection.DISTRACTIONS, Res.string.distractions_lives, Res.string.distractions_lives_hint),
    SettingEntry(SettingsSection.DISTRACTIONS, Res.string.distractions_up_next, Res.string.distractions_up_next_hint),
    SettingEntry(SettingsSection.DISTRACTIONS, Res.string.distractions_explore, Res.string.distractions_explore_hint),
    SettingEntry(SettingsSection.DISTRACTIONS, Res.string.distractions_members_only, Res.string.distractions_members_only_hint),
    SettingEntry(SettingsSection.DISTRACTIONS, Res.string.distractions_comments, Res.string.distractions_comments_hint),
    SettingEntry(SettingsSection.DISTRACTIONS, Res.string.hidden_words_title, Res.string.hidden_words_hint),
    SettingEntry(SettingsSection.DISTRACTIONS, Res.string.hidden_channels_title, Res.string.hidden_channels_hint),
)

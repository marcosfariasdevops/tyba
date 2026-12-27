package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.SettingsRes
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.distractions_note
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.sfw_style_blur
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.sfw_style_hide
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.MaxContentRatingPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwStyle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.sfwModeOffered
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ChoiceRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Section
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Setting
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingNote
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsModel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SwitchRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.label
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberPref
import org.jetbrains.compose.resources.stringResource

/** Content & languages › Hide: what the feed, the player and search leave out. */
@Composable
fun DistractionsSettings(model: SettingsModel, shown: SettingsSection?) {
    Section(SettingsSection.DISTRACTIONS, shown) {
        SettingNote(stringResource(SettingsRes.string.distractions_note))
        PrefSwitch(model, "hide-shorts", Setting.distractionsShorts)
        PrefSwitch(model, "hide-lives", Setting.distractionsLives)
        PrefSwitch(model, "hide-up-next", Setting.distractionsUpNext)
        PrefSwitch(model, "hide-explore", Setting.distractionsExplore)
        PrefSwitch(model, "hide-members-only", Setting.distractionsMembersOnly)
        HiddenWordsSettings(model)
    }
}

/** Content & languages › Content rating. */
@Composable
fun RatingSection(model: SettingsModel, shown: SettingsSection?) = Section(SettingsSection.RATING, shown) {
    Box(Modifier.testTag("age-rating")) { ChoiceRow(Setting.ageRating, model.prefs, ContentRating.entries.map { it to stringResource(it.label) }) }
    // why: SFW mode is only offered while the limit lets adult content through (docs/library.md)
    if (sfwModeOffered(rememberPref(model.prefs, MaxContentRatingPref).value)) {
        PrefSwitch(model, "sfw-mode", Setting.sfwMode)
        Box(Modifier.testTag("sfw-style")) {
            ChoiceRow(Setting.sfwStyle, model.prefs, listOf(SfwStyle.BLUR to stringResource(SettingsRes.string.sfw_style_blur), SfwStyle.HIDE to stringResource(SettingsRes.string.sfw_style_hide)))
        }
    }
}

@Composable
private fun PrefSwitch(model: SettingsModel, tag: String, setting: Setting) {
    Box(Modifier.testTag(tag)) { SwitchRow(setting, model.prefs) }
}

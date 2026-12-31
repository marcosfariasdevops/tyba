package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.SettingsRes
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.appearance_quality_high
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.appearance_quality_low
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.appearance_quality_medium
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.appearance_quality_original
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.datasaver_metered_hint
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.datasaver_metered_now
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.datasaver_same
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.MeteredImagesOffPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ImageKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ImageQuality
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.AudioQuality
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ChoiceRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Section
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Setting
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingNote
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsModel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SwitchRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberPref
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.appearance_images_hint
import org.jetbrains.compose.resources.stringResource

private fun ImageKind.setting(metered: Boolean): Setting = when (this) {
    ImageKind.THUMBNAIL -> if (metered) Setting.appearanceImagesThumbnailsMetered else Setting.appearanceImagesThumbnails
    ImageKind.AVATAR -> if (metered) Setting.appearanceImagesAvatarsMetered else Setting.appearanceImagesAvatars
    ImageKind.BANNER -> if (metered) Setting.appearanceImagesBannersMetered else Setting.appearanceImagesBanners
}

@Composable
private fun imageQualityOptions(): List<Pair<ImageQuality, String>> = listOf(
    ImageQuality.LOW to stringResource(SettingsRes.string.appearance_quality_low),
    ImageQuality.MEDIUM to stringResource(SettingsRes.string.appearance_quality_medium),
    ImageQuality.HIGH to stringResource(SettingsRes.string.appearance_quality_high),
    ImageQuality.ORIGINAL to stringResource(SettingsRes.string.appearance_quality_original),
)

@Composable
fun audioQualityOptions(): List<Pair<AudioQuality, String>> = listOf(
    AudioQuality.HIGH to stringResource(SettingsRes.string.appearance_quality_high),
    AudioQuality.MEDIUM to stringResource(SettingsRes.string.appearance_quality_medium),
    AudioQuality.LOW to stringResource(SettingsRes.string.appearance_quality_low),
)

@Composable
private fun <T> withSame(options: List<Pair<T, String>>): List<Pair<T?, String>> = listOf<Pair<T?, String>>(null to stringResource(SettingsRes.string.datasaver_same)) + options

/** Downloads & storage › Image quality. */
@Composable
fun ImagesSection(model: SettingsModel, shown: SettingsSection?) = Section(SettingsSection.IMAGES, shown) { ImageRows(model) }

/** Downloads & storage › On mobile data. */
@Composable
fun MeteredSection(model: SettingsModel, shown: SettingsSection?) = Section(SettingsSection.METERED, shown) { MeteredRows(model) }

@Composable
private fun ImageRows(model: SettingsModel) {
    SettingNote(stringResource(CoreRes.string.appearance_images_hint))
    ImageKind.entries.forEach { kind ->
        Box(Modifier.testTag("image-quality-${kind.name}")) {
            ChoiceRow(kind.setting(metered = false), model.prefs, imageQualityOptions())
        }
    }
}

@Composable
private fun MeteredRows(model: SettingsModel) {
    val metered by model.metered.collectAsStateWithLifecycle()
    val imagesOff = rememberPref(model.prefs, MeteredImagesOffPref)
    SettingNote(stringResource(if (metered) SettingsRes.string.datasaver_metered_now else SettingsRes.string.datasaver_metered_hint))
    Box(Modifier.testTag("metered-video")) {
        ChoiceRow(Setting.datasaverVideo, model.prefs, withSame(qualityOptions()))
    }
    Box(Modifier.testTag("metered-audio")) {
        ChoiceRow(Setting.datasaverAudio, model.prefs, withSame(audioQualityOptions()))
    }
    Box(Modifier.testTag("metered-images-off")) {
        SwitchRow(Setting.datasaverImagesOff, model.prefs)
    }
    ImageKind.entries.forEach { kind ->
        Box(Modifier.testTag("metered-image-${kind.name}")) {
            ChoiceRow(kind.setting(metered = true), model.prefs, withSame(imageQualityOptions()), enabled = !imagesOff.value)
        }
    }
}

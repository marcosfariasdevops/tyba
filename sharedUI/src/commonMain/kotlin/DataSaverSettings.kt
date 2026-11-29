package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ImageKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ImageQuality
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.imageQualityPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.MeteredAudioQualityPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.MeteredImagesOffPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.MeteredQualityPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.meteredImagePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.AudioQuality
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.appearance_images_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.appearance_quality_high
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.appearance_quality_low
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.appearance_quality_medium
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.appearance_quality_original
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.datasaver_metered_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.datasaver_metered_now
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.datasaver_same
import org.jetbrains.compose.resources.stringResource

private fun ImageKind.setting(metered: Boolean): Setting = when (this) {
    ImageKind.THUMBNAIL -> if (metered) Setting.appearanceImagesThumbnailsMetered else Setting.appearanceImagesThumbnails
    ImageKind.AVATAR -> if (metered) Setting.appearanceImagesAvatarsMetered else Setting.appearanceImagesAvatars
    ImageKind.BANNER -> if (metered) Setting.appearanceImagesBannersMetered else Setting.appearanceImagesBanners
}

@Composable
private fun imageQualityOptions(): List<Pair<ImageQuality, String>> = listOf(
    ImageQuality.LOW to stringResource(Res.string.appearance_quality_low),
    ImageQuality.MEDIUM to stringResource(Res.string.appearance_quality_medium),
    ImageQuality.HIGH to stringResource(Res.string.appearance_quality_high),
    ImageQuality.ORIGINAL to stringResource(Res.string.appearance_quality_original),
)

@Composable
internal fun audioQualityOptions(): List<Pair<AudioQuality, String>> = listOf(
    AudioQuality.HIGH to stringResource(Res.string.appearance_quality_high),
    AudioQuality.MEDIUM to stringResource(Res.string.appearance_quality_medium),
    AudioQuality.LOW to stringResource(Res.string.appearance_quality_low),
)

@Composable
private fun <T> withSame(options: List<Pair<T, String>>): List<Pair<T?, String>> = listOf<Pair<T?, String>>(null to stringResource(Res.string.datasaver_same)) + options

@Composable
internal fun DataSaverSettings(library: Library, shown: SettingsSection?) {
    Section(SettingsSection.IMAGES, shown) { ImageRows(library) }
    Section(SettingsSection.METERED, shown) { MeteredRows(library) }
}

@Composable
private fun ImageRows(library: Library) {
    SettingNote(stringResource(Res.string.appearance_images_hint))
    ImageKind.entries.forEach { kind ->
        Box(Modifier.testTag("image-quality-${kind.name}")) {
            ChoiceRow(kind.setting(metered = false), library, imageQualityOptions())
        }
    }
}

@Composable
private fun MeteredRows(library: Library) {
    val metered by library.metered.collectAsState()
    val imagesOff = rememberPref(library, MeteredImagesOffPref)
    SettingNote(stringResource(if (metered) Res.string.datasaver_metered_now else Res.string.datasaver_metered_hint))
    Box(Modifier.testTag("metered-video")) {
        ChoiceRow(Setting.datasaverVideo, library, withSame(qualityOptions()))
    }
    Box(Modifier.testTag("metered-audio")) {
        ChoiceRow(Setting.datasaverAudio, library, withSame(audioQualityOptions()))
    }
    Box(Modifier.testTag("metered-images-off")) {
        SwitchRow(Setting.datasaverImagesOff, library)
    }
    ImageKind.entries.forEach { kind ->
        Box(Modifier.testTag("metered-image-${kind.name}")) {
            ChoiceRow(kind.setting(metered = true), library, withSame(imageQualityOptions()), enabled = !imagesOff.value)
        }
    }
}

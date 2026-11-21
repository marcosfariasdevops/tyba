package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import io.gitlab.marcosfariasdev.tyba.core.extension.ImageKind
import io.gitlab.marcosfariasdev.tyba.core.extension.ImageQuality
import io.gitlab.marcosfariasdev.tyba.core.extension.imageQualityPref
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.MeteredQualityPref
import io.gitlab.marcosfariasdev.tyba.core.library.MeteredAudioQualityPref
import io.gitlab.marcosfariasdev.tyba.core.library.MeteredImagesOffPref
import io.gitlab.marcosfariasdev.tyba.core.library.meteredImagePref
import io.gitlab.marcosfariasdev.tyba.core.library.pref
import io.gitlab.marcosfariasdev.tyba.core.player.AudioQuality
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

private val ImageKind.title: StringResource
    get() = when (this) {
        ImageKind.THUMBNAIL -> Res.string.appearance_images_thumbnails
        ImageKind.AVATAR -> Res.string.appearance_images_avatars
        ImageKind.BANNER -> Res.string.appearance_images_banners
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
private fun <T> withSame(options: List<Pair<T, String>>): List<Pair<T?, String>> =
    listOf<Pair<T?, String>>(null to stringResource(Res.string.datasaver_same)) + options

@Composable
internal fun DataSaverSettings(library: Library, shown: SettingsSection?) {
    Section(SettingsSection.IMAGES, shown) { ImageRows(library) }
    Section(SettingsSection.METERED, shown) { MeteredRows(library) }
}


@Composable
private fun ImageRows(library: Library) {
    SettingNote(stringResource(Res.string.appearance_images_hint))
    ImageKind.entries.forEach { kind ->
        val quality = rememberPref(library, imageQualityPref(kind))
        Box(Modifier.testTag("image-quality-${kind.name}")) {
            ChoiceRow(stringResource(kind.title), null, imageQualityOptions(), quality.value) { quality.set(it) }
        }
    }
}

@Composable
private fun MeteredRows(library: Library) {
    val metered by library.metered.collectAsState()
    val video = rememberPref(library, MeteredQualityPref)
    val audio = rememberPref(library, MeteredAudioQualityPref)
    val imagesOff = rememberPref(library, MeteredImagesOffPref)
    SettingNote(stringResource(if (metered) Res.string.datasaver_metered_now else Res.string.datasaver_metered_hint))
    Box(Modifier.testTag("metered-video")) {
        ChoiceRow(stringResource(Res.string.datasaver_video), stringResource(Res.string.playback_quality_hint), withSame(qualityOptions()), video.value) { video.set(it) }
    }
    Box(Modifier.testTag("metered-audio")) {
        ChoiceRow(stringResource(Res.string.datasaver_audio), stringResource(Res.string.playback_audio_quality_hint), withSame(audioQualityOptions()), audio.value) { audio.set(it) }
    }
    Box(Modifier.testTag("metered-images-off")) {
        SwitchRow(stringResource(Res.string.datasaver_images_off), stringResource(Res.string.datasaver_images_off_hint), imagesOff.value) { imagesOff.set(it) }
    }
    ImageKind.entries.forEach { kind ->
        val image = rememberPref(library, meteredImagePref(kind))
        Box(Modifier.testTag("metered-image-${kind.name}")) {
            ChoiceRow(stringResource(kind.title), stringResource(Res.string.appearance_images_hint), withSame(imageQualityOptions()), image.value, enabled = !imagesOff.value) {
                image.set(it)
            }
        }
    }
}

/** Data saver settings, searched from Settings. */
internal val DataSaverSearch = listOf(
    SettingEntry(SettingsSection.IMAGES, Res.string.appearance_images_thumbnails, Res.string.appearance_images_hint),
    SettingEntry(SettingsSection.IMAGES, Res.string.appearance_images_avatars, Res.string.appearance_images_hint),
    SettingEntry(SettingsSection.IMAGES, Res.string.appearance_images_banners, Res.string.appearance_images_hint),
    SettingEntry(SettingsSection.METERED, Res.string.datasaver_video, Res.string.playback_quality_hint),
    SettingEntry(SettingsSection.METERED, Res.string.datasaver_audio, Res.string.playback_audio_quality_hint),
    SettingEntry(SettingsSection.METERED, Res.string.datasaver_images_off, Res.string.datasaver_images_off_hint),
    SettingEntry(SettingsSection.METERED, Res.string.appearance_images_thumbnails, Res.string.appearance_images_hint),
    SettingEntry(SettingsSection.METERED, Res.string.appearance_images_avatars, Res.string.appearance_images_hint),
    SettingEntry(SettingsSection.METERED, Res.string.appearance_images_banners, Res.string.appearance_images_hint),
)

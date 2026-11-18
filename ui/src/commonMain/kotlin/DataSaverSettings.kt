package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import io.gitlab.marcosfariasdev.tyba.core.extension.ImageKind
import io.gitlab.marcosfariasdev.tyba.core.extension.ImagePrefs
import io.gitlab.marcosfariasdev.tyba.core.extension.ImageQuality
import io.gitlab.marcosfariasdev.tyba.core.extension.imagePrefs
import io.gitlab.marcosfariasdev.tyba.core.extension.setImageQuality
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.meteredAudioQuality
import io.gitlab.marcosfariasdev.tyba.core.library.meteredImageQuality
import io.gitlab.marcosfariasdev.tyba.core.library.meteredImagesOff
import io.gitlab.marcosfariasdev.tyba.core.library.meteredQuality
import io.gitlab.marcosfariasdev.tyba.core.library.setMeteredAudioQuality
import io.gitlab.marcosfariasdev.tyba.core.library.setMeteredImageQuality
import io.gitlab.marcosfariasdev.tyba.core.library.setMeteredImagesOff
import io.gitlab.marcosfariasdev.tyba.core.library.setMeteredQuality
import io.gitlab.marcosfariasdev.tyba.core.player.AudioQuality
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import kotlinx.coroutines.launch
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
    val prefs by remember { library.imagePrefs() }.collectAsState(ImagePrefs())
    val scope = rememberCoroutineScope()
    SettingNote(stringResource(Res.string.appearance_images_hint))
    ImageKind.entries.forEach { kind ->
        Box(Modifier.testTag("image-quality-${kind.name}")) {
            ChoiceRow(stringResource(kind.title), null, imageQualityOptions(), prefs[kind]) { scope.launch { library.setImageQuality(kind, it) } }
        }
    }
}

@Composable
private fun MeteredRows(library: Library) {
    val scope = rememberCoroutineScope()
    val metered by library.metered.collectAsState()
    val video by remember { library.meteredQuality() }.collectAsState(null)
    val audio by remember { library.meteredAudioQuality() }.collectAsState(null)
    val imagesOff by remember { library.meteredImagesOff() }.collectAsState(false)
    val images by remember { library.meteredImageQuality() }.collectAsState(emptyMap())
    SettingNote(stringResource(if (metered) Res.string.datasaver_metered_now else Res.string.datasaver_metered_hint))
    Box(Modifier.testTag("metered-video")) {
        ChoiceRow(stringResource(Res.string.datasaver_video), stringResource(Res.string.playback_quality_hint), withSame(qualityOptions()), video) {
            scope.launch { library.setMeteredQuality(it) }
        }
    }
    Box(Modifier.testTag("metered-audio")) {
        ChoiceRow(stringResource(Res.string.datasaver_audio), stringResource(Res.string.playback_audio_quality_hint), withSame(audioQualityOptions()), audio) {
            scope.launch { library.setMeteredAudioQuality(it) }
        }
    }
    Box(Modifier.testTag("metered-images-off")) {
        SwitchRow(stringResource(Res.string.datasaver_images_off), stringResource(Res.string.datasaver_images_off_hint), imagesOff) {
            scope.launch { library.setMeteredImagesOff(it) }
        }
    }
    ImageKind.entries.forEach { kind ->
        Box(Modifier.testTag("metered-image-${kind.name}")) {
            ChoiceRow(stringResource(kind.title), stringResource(Res.string.appearance_images_hint), withSame(imageQualityOptions()), images[kind], enabled = !imagesOff) {
                scope.launch { library.setMeteredImageQuality(kind, it) }
            }
        }
    }
}

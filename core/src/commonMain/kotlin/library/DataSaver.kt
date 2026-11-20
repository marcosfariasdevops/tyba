package io.gitlab.marcosfariasdev.tyba.core.library

import io.gitlab.marcosfariasdev.tyba.core.extension.ImageKind
import io.gitlab.marcosfariasdev.tyba.core.extension.ImagePrefs
import io.gitlab.marcosfariasdev.tyba.core.extension.ImageQuality
import io.gitlab.marcosfariasdev.tyba.core.extension.imagePrefs
import io.gitlab.marcosfariasdev.tyba.core.player.AudioQuality
import io.gitlab.marcosfariasdev.tyba.core.player.Quality
import io.gitlab.marcosfariasdev.tyba.core.player.decodeAudioQuality
import io.gitlab.marcosfariasdev.tyba.core.player.decodeQuality
import io.gitlab.marcosfariasdev.tyba.core.player.defaultAudioQuality
import io.gitlab.marcosfariasdev.tyba.core.player.defaultQuality
import io.gitlab.marcosfariasdev.tyba.core.player.encode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first

// why: every data saver key unset (or a null value below) means "same as on Wi-Fi", so a fresh install changes nothing
public const val SAVER_VIDEO_SETTING: String = "datasaver.video"
public const val SAVER_AUDIO_SETTING: String = "datasaver.audio"
public const val SAVER_IMAGES_OFF_SETTING: String = "datasaver.images_off"

public fun saverImageKey(k: ImageKind): String = "datasaver.images.${k.name.lowercase()}"

public val MeteredQualityPref: Pref<Quality?> = Pref(SAVER_VIDEO_SETTING, PrefScope.SYNCED, null, { it!!.encode() }) { decodeQuality(it) }
public val MeteredAudioQualityPref: Pref<AudioQuality?> = Pref(SAVER_AUDIO_SETTING, PrefScope.SYNCED, null, { it!!.name }) { decodeAudioQuality(it) }
public val MeteredImagesOffPref: Pref<Boolean> = boolPref(SAVER_IMAGES_OFF_SETTING, PrefScope.SYNCED, false)

public fun meteredImagePref(k: ImageKind): Pref<ImageQuality?> =
    Pref(saverImageKey(k), PrefScope.SYNCED, null, { it!!.name }) { v -> ImageQuality.entries.firstOrNull { it.name == v } }

public fun Library.meteredImageQuality(): Flow<Map<ImageKind, ImageQuality>> =
    combine(ImageKind.entries.map { pref(meteredImagePref(it)) }) { qs ->
        ImageKind.entries.zip(qs).mapNotNull { (k, q) -> q?.let { k to it } }.toMap()
    }

public fun Library.networkImagesBlocked(): Flow<Boolean> = combine(metered, pref(MeteredImagesOffPref)) { m, off -> m && off }

public suspend fun Library.playbackQuality(): Quality =
    (if (metered.value) prefValue(MeteredQualityPref) else null) ?: defaultQuality().first()

public suspend fun Library.playbackAudioQuality(): AudioQuality =
    (if (metered.value) prefValue(MeteredAudioQualityPref) else null) ?: defaultAudioQuality().first()

public suspend fun Library.currentImagePrefs(): ImagePrefs {
    val base = imagePrefs().first()
    return if (metered.value) ImagePrefs(base.quality + meteredImageQuality().first()) else base
}

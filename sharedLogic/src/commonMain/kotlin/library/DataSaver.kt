package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ImageKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ImagePrefs
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ImageQuality
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.imagePrefs
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.AudioQuality
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.AudioQualityPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.Quality
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.QualityPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.decodeAudioQuality
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.decodeQuality
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.encode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first

// why: every data saver key unset (or a null value below) means "same as on Wi-Fi", so a fresh install changes nothing
public const val SAVER_VIDEO_SETTING: String = "datasaver.video"
public const val SAVER_AUDIO_SETTING: String = "datasaver.audio"
public const val SAVER_IMAGES_OFF_SETTING: String = "datasaver.images_off"

public fun saverImageKey(k: ImageKind): String = "datasaver.images.${k.name.lowercase()}"

public val MeteredQualityPref: Pref<Quality?> = Pref(SAVER_VIDEO_SETTING, PrefScope.SYNCED, null, { checkNotNull(it).encode() }) { decodeQuality(it) }
public val MeteredAudioQualityPref: Pref<AudioQuality?> = Pref(SAVER_AUDIO_SETTING, PrefScope.SYNCED, null, { checkNotNull(it).name }) { decodeAudioQuality(it) }
public val MeteredImagesOffPref: Pref<Boolean> = boolPref(SAVER_IMAGES_OFF_SETTING, PrefScope.SYNCED, false)

public fun meteredImagePref(k: ImageKind): Pref<ImageQuality?> = Pref(saverImageKey(k), PrefScope.SYNCED, null, { checkNotNull(it).name }) { v -> ImageQuality.entries.firstOrNull { it.name == v } }

public fun Library.meteredImageQuality(): Flow<Map<ImageKind, ImageQuality>> = combine(ImageKind.entries.map { pref(meteredImagePref(it)) }) { qs ->
    ImageKind.entries.zip(qs).mapNotNull { (k, q) -> q?.let { k to it } }.toMap()
}

public fun Library.networkImagesBlocked(): Flow<Boolean> = combine(metered, pref(MeteredImagesOffPref)) { m, off -> m && off }

public suspend fun Library.playbackQuality(): Quality = (if (metered.value) prefValue(MeteredQualityPref) else null) ?: prefValue(QualityPref)

public suspend fun Library.playbackAudioQuality(): AudioQuality = (if (metered.value) prefValue(MeteredAudioQualityPref) else null) ?: prefValue(AudioQualityPref)

public suspend fun Library.currentImagePrefs(): ImagePrefs {
    val base = imagePrefs().first()
    return if (metered.value) ImagePrefs(base.quality + meteredImageQuality().first()) else base
}

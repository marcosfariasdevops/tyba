package io.gitlab.marcosfariasdev.tyba.sharedlogic.core

import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ImageKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ImagePrefs
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ImageQuality
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.imageQualityPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.AudioQuality
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.AudioQualityPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.Quality
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.QualityPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.decodeAudioQuality
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.decodeQuality
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.encode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.boolPref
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

/** The image quality per kind as set, before the Data saver applies. */
public fun PrefStore.imagePrefs(): Flow<ImagePrefs> = combine(ImageKind.entries.map { k -> pref(imageQualityPref(k)) }) { qs -> ImagePrefs(ImageKind.entries.zip(qs).toMap()) }

public fun PrefStore.meteredImageQuality(): Flow<Map<ImageKind, ImageQuality>> = combine(ImageKind.entries.map { pref(meteredImagePref(it)) }) { qs ->
    ImageKind.entries.zip(qs).mapNotNull { (k, q) -> q?.let { k to it } }.toMap()
}

/** The quality to play at: the Data saver's on a [metered] network, else [picked] in the item's series, else the usual one. */
public suspend fun PrefStore.playbackQuality(metered: Boolean, picked: Quality? = null): Quality = (if (metered) prefValue(MeteredQualityPref) else null) ?: picked ?: prefValue(QualityPref)

public suspend fun PrefStore.playbackAudioQuality(metered: Boolean): AudioQuality = (if (metered) prefValue(MeteredAudioQualityPref) else null) ?: prefValue(AudioQualityPref)

public suspend fun PrefStore.currentImagePrefs(metered: Boolean): ImagePrefs {
    val base = imagePrefs().first()
    return if (metered) ImagePrefs(base.quality + meteredImageQuality().first()) else base
}

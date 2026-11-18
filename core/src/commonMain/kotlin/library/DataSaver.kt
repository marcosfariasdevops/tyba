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
import kotlinx.coroutines.flow.map

// why: every data saver key unset (or a null value below) means "same as on Wi-Fi", so a fresh install changes nothing
public const val SAVER_VIDEO_SETTING: String = "datasaver.video"
public const val SAVER_AUDIO_SETTING: String = "datasaver.audio"
public const val SAVER_IMAGES_OFF_SETTING: String = "datasaver.images_off"

public fun saverImageKey(k: ImageKind): String = "datasaver.images.${k.name.lowercase()}"

public fun Library.meteredQuality(): Flow<Quality?> = db.settings().observe(SAVER_VIDEO_SETTING).map { it?.let(::decodeQuality) }

public suspend fun Library.setMeteredQuality(q: Quality?) {
    if (q == null) db.settings().delete(SAVER_VIDEO_SETTING) else db.settings().put(Setting(SAVER_VIDEO_SETTING, q.encode()))
}

public fun Library.meteredAudioQuality(): Flow<AudioQuality?> = db.settings().observe(SAVER_AUDIO_SETTING).map(::decodeAudioQuality)

public suspend fun Library.setMeteredAudioQuality(q: AudioQuality?) {
    if (q == null) db.settings().delete(SAVER_AUDIO_SETTING) else db.settings().put(Setting(SAVER_AUDIO_SETTING, q.name))
}

public fun Library.meteredImageQuality(): Flow<Map<ImageKind, ImageQuality>> =
    combine(ImageKind.entries.map { k -> db.settings().observe(saverImageKey(k)).map { v -> ImageQuality.entries.firstOrNull { it.name == v } } }) { qs ->
        ImageKind.entries.zip(qs).mapNotNull { (k, q) -> q?.let { k to it } }.toMap()
    }

public suspend fun Library.setMeteredImageQuality(k: ImageKind, q: ImageQuality?) {
    if (q == null) db.settings().delete(saverImageKey(k)) else db.settings().put(Setting(saverImageKey(k), q.name))
}

public fun Library.meteredImagesOff(): Flow<Boolean> = db.settings().observe(SAVER_IMAGES_OFF_SETTING).map { it == "true" }

public suspend fun Library.setMeteredImagesOff(off: Boolean) {
    if (off) db.settings().put(Setting(SAVER_IMAGES_OFF_SETTING, "true")) else db.settings().delete(SAVER_IMAGES_OFF_SETTING)
}

public fun Library.networkImagesBlocked(): Flow<Boolean> = combine(metered, meteredImagesOff()) { m, off -> m && off }

public suspend fun Library.playbackQuality(): Quality =
    (if (metered.value) meteredQuality().first() else null) ?: defaultQuality().first()

public suspend fun Library.playbackAudioQuality(): AudioQuality =
    (if (metered.value) meteredAudioQuality().first() else null) ?: defaultAudioQuality().first()

public suspend fun Library.currentImagePrefs(): ImagePrefs {
    val base = imagePrefs().first()
    return if (metered.value) ImagePrefs(base.quality + meteredImageQuality().first()) else base
}

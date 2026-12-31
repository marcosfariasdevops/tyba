package io.gitlab.marcosfariasdev.tyba.sharedlogic.download

import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.Quality
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.QualityPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.decodeQuality
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.encode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.boolPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.enumPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.optionalStringPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.stringPref
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/** Unset = follow the playback default ("player.quality"), grill §2. */
public const val DOWNLOAD_QUALITY_SETTING: String = "downloads.quality"

/** Which subtitles a download keeps, manual and archive alike. */
public val DownloadSubtitlesPref: Pref<SubtitleKeep> = enumPref("downloads.subtitles", PrefScope.SYNCED, SubtitleKeep.MINE)

/** The languages of [SubtitleKeep.CHOSEN], comma-separated; empty = the languages the user reads. */
public val DownloadSubtitleLanguagesPref: Pref<String> = stringPref("downloads.subtitleLanguages", PrefScope.SYNCED)

/** "true" = archive as you go (grill §4); off by default. */
public const val ARCHIVE_SETTING: String = "downloads.archive"
public const val ARCHIVE_CAP_SETTING: String = "downloads.capBytes"

/** "false" lets archive downloads use metered networks; default Wi-Fi only (grill §8). */
public const val ARCHIVE_WIFI_ONLY_SETTING: String = "downloads.archiveWifiOnly"

/** "true" once the feed's one-time "Archive what you watch?" card was answered (grill §11). */
public const val ARCHIVE_CARD_SETTING: String = "downloads.archiveCardDone"

/** Path of the chosen DownloadLocation; device-only (the `device.` prefix keeps it out of backups). */
public const val DOWNLOAD_LOCATION_SETTING: String = "device.downloads.location"
public val DownloadLocationPref: Pref<String?> = optionalStringPref(DOWNLOAD_LOCATION_SETTING, PrefScope.DEVICE)
public const val DEFAULT_ARCHIVE_CAP_BYTES: Long = 10_000_000_000L

/** null = follow the playback default. */
public val DownloadQualityPref: Pref<Quality?> = Pref(DOWNLOAD_QUALITY_SETTING, PrefScope.SYNCED, null, { checkNotNull(it).encode() }) { decodeQuality(it) }
public val ArchivePref: Pref<Boolean> = boolPref(ARCHIVE_SETTING, PrefScope.SYNCED, false)
public val ArchiveCapPref: Pref<Long> =
    Pref(ARCHIVE_CAP_SETTING, PrefScope.SYNCED, DEFAULT_ARCHIVE_CAP_BYTES, Long::toString) { it.toLongOrNull()?.takeIf { v -> v > 0 } }
public val ArchiveWifiOnlyPref: Pref<Boolean> = boolPref(ARCHIVE_WIFI_ONLY_SETTING, PrefScope.SYNCED, true)

/** A download the user or the cap removed; archiving skips it until it is restored. [contentRating] is for the content gate, null when it had none or was removed before it was kept. */
@Serializable
public data class RemovedDownload(val source: String, val itemId: String, val title: String = "", val creatorName: String? = null, val removedAtMillis: Long = 0, val contentRating: ContentRating? = null) {
    val key: String get() = downloadKey(source, itemId)
}

private val removedCodec = ListSerializer(RemovedDownload.serializer())

/** Newest first. Device-only, like the files. */
public val RemovedDownloadsPref: Pref<List<RemovedDownload>> = Pref(
    "device.downloads.removed",
    PrefScope.DEVICE,
    emptyList(),
    { Json.encodeToString(removedCodec, it) },
) { v -> readStoredOrNull { Json.decodeFromString(removedCodec, v) } ?: legacyRemoved(v) }

// why: before #71 the value was one "source/itemId" key per line, with no title
private fun legacyRemoved(v: String): List<RemovedDownload> = v.lines().mapNotNull { line ->
    val slash = line.indexOf('/')
    if (slash <= 0) null else RemovedDownload(line.substring(0, slash), line.substring(slash + 1))
}

/** Lets archiving save [key] again. */
public suspend fun PrefStore.restoreRemovedDownload(key: String): Unit = set(RemovedDownloadsPref, prefValue(RemovedDownloadsPref).filterNot { it.key == key })
public val ArchiveCardPref: Pref<Boolean> = boolPref(ARCHIVE_CARD_SETTING, PrefScope.SYNCED, false)

public fun PrefStore.downloadQuality(): Flow<Quality> = combine(pref(DownloadQualityPref), pref(QualityPref)) { d, p -> d ?: p }
public fun PrefStore.downloadQualityFollowsPlayback(): Flow<Boolean> = pref(DownloadQualityPref).map { it == null }

/** True until the feed's one-time archive offer is accepted or declined. */
public fun PrefStore.archiveOfferShown(): Flow<Boolean> = pref(ArchiveCardPref).map { !it }

/** Later on the feed's archive offer: retires it and leaves archiving off. */
public suspend fun PrefStore.declineArchiveOffer(): Unit = set(ArchiveCardPref, true)

/** Yes to the feed's one-time archive offer: turns archiving on and retires the offer, together. */
public suspend fun PrefStore.acceptArchiveOffer() {
    db.useWriterConnection { tx ->
        tx.immediateTransaction {
            set(ArchivePref, true)
            declineArchiveOffer()
        }
    }
}

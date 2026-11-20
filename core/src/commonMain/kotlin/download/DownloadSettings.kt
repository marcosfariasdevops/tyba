package io.gitlab.marcosfariasdev.tyba.core.download

import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import io.gitlab.marcosfariasdev.tyba.core.library.set
import io.gitlab.marcosfariasdev.tyba.core.library.pref
import io.gitlab.marcosfariasdev.tyba.core.library.boolPref
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.Pref
import io.gitlab.marcosfariasdev.tyba.core.library.optionalStringPref
import io.gitlab.marcosfariasdev.tyba.core.library.SubKey
import io.gitlab.marcosfariasdev.tyba.core.player.Quality
import io.gitlab.marcosfariasdev.tyba.core.player.decodeQuality
import io.gitlab.marcosfariasdev.tyba.core.player.defaultQuality
import io.gitlab.marcosfariasdev.tyba.core.player.encode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

/** Unset = follow the playback default ("player.quality"), grill §2. */
public const val DOWNLOAD_QUALITY_SETTING: String = "downloads.quality"
/** "true" = archive as you go (grill §4); off by default. */
public const val ARCHIVE_SETTING: String = "downloads.archive"
public const val ARCHIVE_CAP_SETTING: String = "downloads.capBytes"
/** "false" lets archive downloads use metered networks; default Wi-Fi only (grill §8). */
public const val ARCHIVE_WIFI_ONLY_SETTING: String = "downloads.archiveWifiOnly"
/** "true" once the feed's one-time "Archive what you watch?" card was answered (grill §11). */
public const val ARCHIVE_CARD_SETTING: String = "downloads.archiveCardDone"
/** Path of the chosen DownloadLocation; device-only (the `device.` prefix keeps it out of backups). */
public const val DOWNLOAD_LOCATION_SETTING: String = "device.downloads.location"
public val DownloadLocationPref: Pref<String?> = optionalStringPref(DOWNLOAD_LOCATION_SETTING)
public const val DEFAULT_ARCHIVE_CAP_BYTES: Long = 10_000_000_000L

public val DownloadQualityPref: Pref<Quality?> = Pref(DOWNLOAD_QUALITY_SETTING, null, { it!!.encode() }) { decodeQuality(it) }
public val ArchivePref: Pref<Boolean> = boolPref(ARCHIVE_SETTING, false)
public val ArchiveCapPref: Pref<Long> =
    Pref(ARCHIVE_CAP_SETTING, DEFAULT_ARCHIVE_CAP_BYTES, Long::toString) { it.toLongOrNull()?.takeIf { v -> v > 0 } }
public val ArchiveWifiOnlyPref: Pref<Boolean> = boolPref(ARCHIVE_WIFI_ONLY_SETTING, true)
public val ArchiveCardPref: Pref<Boolean> = boolPref(ARCHIVE_CARD_SETTING, false)

public fun Library.downloadQuality(): Flow<Quality> = combine(pref(DownloadQualityPref), defaultQuality()) { d, p -> d ?: p }
public fun Library.downloadQualityFollowsPlayback(): Flow<Boolean> = pref(DownloadQualityPref).map { it == null }
/** null = follow the playback default. */
public suspend fun Library.setDownloadQuality(q: Quality?): Unit = set(DownloadQualityPref, q)

public fun Library.archiveEnabled(): Flow<Boolean> = pref(ArchivePref)
public suspend fun Library.setArchiveEnabled(on: Boolean): Unit = set(ArchivePref, on)

public fun Library.archiveCapBytes(): Flow<Long> = pref(ArchiveCapPref)
public suspend fun Library.setArchiveCapBytes(bytes: Long): Unit = set(ArchiveCapPref, bytes)

public fun Library.archiveWifiOnly(): Flow<Boolean> = pref(ArchiveWifiOnlyPref)
public suspend fun Library.setArchiveWifiOnly(on: Boolean): Unit = set(ArchiveWifiOnlyPref, on)

public fun Library.archiveCardDone(): Flow<Boolean> = pref(ArchiveCardPref)
public suspend fun Library.setArchiveCardDone(): Unit = set(ArchiveCardPref, true)

/** Yes to the feed's one-time archive offer: turns archiving on and retires the offer, together. */
public suspend fun Library.acceptArchiveOffer() {
    db.useWriterConnection { tx ->
        tx.immediateTransaction {
            setArchiveEnabled(true)
            setArchiveCardDone()
        }
    }
}

/** Sets or clears "always archive" for a subscription; only items published after now are archived (grill §5). */
public suspend fun Library.setAlwaysArchive(key: SubKey, on: Boolean): Unit =
    db.subscriptions().setAlwaysArchive(key.source, key.creatorId, if (on) clock() else null)

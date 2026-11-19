package io.gitlab.marcosfariasdev.tyba.core.download

import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.Pref
import io.gitlab.marcosfariasdev.tyba.core.library.optionalStringPref
import io.gitlab.marcosfariasdev.tyba.core.library.Setting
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

public fun Library.downloadQuality(): Flow<Quality> =
    combine(db.settings().observe(DOWNLOAD_QUALITY_SETTING), defaultQuality()) { d, p -> if (d == null) p else decodeQuality(d) }
public fun Library.downloadQualityFollowsPlayback(): Flow<Boolean> = db.settings().observe(DOWNLOAD_QUALITY_SETTING).map { it == null }
/** null = follow the playback default. */
public suspend fun Library.setDownloadQuality(q: Quality?) {
    if (q == null) db.settings().delete(DOWNLOAD_QUALITY_SETTING) else db.settings().put(Setting(DOWNLOAD_QUALITY_SETTING, q.encode()))
}

public fun Library.archiveEnabled(): Flow<Boolean> = db.settings().observe(ARCHIVE_SETTING).map { it == "true" }
public suspend fun Library.setArchiveEnabled(on: Boolean): Unit = db.settings().put(Setting(ARCHIVE_SETTING, on.toString()))

public fun Library.archiveCapBytes(): Flow<Long> =
    db.settings().observe(ARCHIVE_CAP_SETTING).map { v -> v?.toLongOrNull()?.takeIf { it > 0 } ?: DEFAULT_ARCHIVE_CAP_BYTES }
public suspend fun Library.setArchiveCapBytes(bytes: Long): Unit = db.settings().put(Setting(ARCHIVE_CAP_SETTING, bytes.toString()))

public fun Library.archiveWifiOnly(): Flow<Boolean> = db.settings().observe(ARCHIVE_WIFI_ONLY_SETTING).map { it != "false" }
public suspend fun Library.setArchiveWifiOnly(on: Boolean): Unit = db.settings().put(Setting(ARCHIVE_WIFI_ONLY_SETTING, on.toString()))

public fun Library.archiveCardDone(): Flow<Boolean> = db.settings().observe(ARCHIVE_CARD_SETTING).map { it == "true" }
public suspend fun Library.setArchiveCardDone(): Unit = db.settings().put(Setting(ARCHIVE_CARD_SETTING, "true"))

/** Sets or clears "always archive" for a subscription; only items published after now are archived (grill §5). */
public suspend fun Library.setAlwaysArchive(key: SubKey, on: Boolean): Unit =
    db.subscriptions().setAlwaysArchive(key.source, key.creatorId, if (on) clock() else null)

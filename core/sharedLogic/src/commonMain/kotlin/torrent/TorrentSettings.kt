package io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent

import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.boolPref

public const val DEFAULT_TORRENT_SPACE_BYTES: Long = 10_000_000_000L

/** How much of a file is sent back for each byte fetched, before sharing stops. */
public const val DEFAULT_TORRENT_RATIO: Double = 1.0

// why: turning torrents on shows this device's address to strangers, so a backup or another device never does it
public val TorrentsOnPref: Pref<Boolean> = boolPref("device.torrents.on", PrefScope.DEVICE, false)

/** Torrents wait while neither a proxy nor the tunnel is on. */
public val TorrentsRoutedOnlyPref: Pref<Boolean> = boolPref("device.torrents.routedOnly", PrefScope.DEVICE, false)
public val TorrentsWifiOnlyPref: Pref<Boolean> = boolPref("device.torrents.wifiOnly", PrefScope.DEVICE, true)

/** The most a watched file may take on this device. */
public val TorrentSpacePref: Pref<Long> =
    Pref("device.torrents.spaceBytes", PrefScope.DEVICE, DEFAULT_TORRENT_SPACE_BYTES, Long::toString) { it.toLongOrNull()?.takeIf { v -> v > 0 } }

/** 0 stops sharing as soon as a download ends. */
public val TorrentRatioPref: Pref<Double> =
    Pref("device.torrents.ratio", PrefScope.DEVICE, DEFAULT_TORRENT_RATIO, Double::toString) { it.toDoubleOrNull()?.takeIf { v -> v >= 0 && v.isFinite() } }

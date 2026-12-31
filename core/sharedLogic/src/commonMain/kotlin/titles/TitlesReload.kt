package io.gitlab.marcosfariasdev.tyba.sharedlogic.titles

import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.stringPref

/** Gap between two background reloads of one source's works (docs/library.md). */
public const val TITLES_REST_GAP_MILLIS: Long = 5_000

/** Gap before a reload of a work on screen, after the source's last reload. */
public const val TITLES_SHOWN_GAP_MILLIS: Long = 1_000

/** When [source]'s titles language last changed on this device: text fetched before it is in the old language (docs/library.md); 0 = never. */
public fun titlesStaleBeforePref(source: String): Pref<Long> = Pref("device.content.titlesStaleBefore.$source", PrefScope.DEVICE, 0L, Long::toString) { v -> v.toLongOrNull()?.takeIf { it >= 0 } }

/** The `contentLanguage` [source] ran with when this device last looked; empty = not looked yet. */
public fun titlesSeenLanguagePref(source: String): Pref<String> = stringPref("device.content.titlesSeen.$source", PrefScope.DEVICE)

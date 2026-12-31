package io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers

import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.lenientJson
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.LocalKeys
import kotlinx.serialization.encodeToString

/** What was last sent per work to [service]: LocalKeys.tracked key to TrackerEntry.fingerprint(). Device-only (ADR 0005). */
public fun trackerPushedPref(service: TrackerService): Pref<Map<String, String>> = Pref(
    "device.trackers.${service.scheme}.pushed",
    PrefScope.DEVICE,
    emptyMap(),
    { lenientJson.encodeToString<Map<String, String>>(it) },
) { runCatching { lenientJson.decodeFromString<Map<String, String>>(it) }.getOrNull() }

/** How one pass went: [sent] is the number of requests that succeeded per service, [failed] the services whose pass stopped early (for a sign-in refusal too). */
public data class TrackerPushReport(val sent: Map<TrackerService, Int>, val failed: Set<TrackerService>)

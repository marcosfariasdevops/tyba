package io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InboxEvent
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.DAY_MILLIS

/** When this event counts from: its publication, or its discovery when it has no date or one more than a day after it was first seen. */
public val InboxEvent.eventAtMillis: Long
    get() = publishedAtMillis?.takeIf { it <= firstSeenAtMillis + DAY_MILLIS } ?: firstSeenAtMillis

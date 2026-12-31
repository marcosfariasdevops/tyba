package io.gitlab.marcosfariasdev.tyba.sharedlogic.work

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem

// why: a source with two releases of an entry gives only its newest to a group, as in a media link
internal val newestRelease: Comparator<FeedItem> = compareBy({ it.publishedAtMillis ?: Long.MIN_VALUE }, { it.fetchedAtMillis }, { it.itemId })

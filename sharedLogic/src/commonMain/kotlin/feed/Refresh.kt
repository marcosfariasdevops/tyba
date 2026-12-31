package io.gitlab.marcosfariasdev.tyba.sharedlogic.feed

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey

/** [skipped]: subscriptions smart updates left for a later round. [leftToPeer]: another device holds the feed lease or the group refreshed recently, so this round did not run. */
public data class RefreshResult(val refreshed: Int, val failed: Map<SubKey, String>, val noExtension: Int, val skipped: Int = 0, val leftToPeer: Boolean = false)

public data class RefreshProgress(val done: Int, val total: Int)

/** The refresh as the whole app sees it: whether a round runs, how far it got and, per source under heavy load, its channels done of due. */
public data class UpdatesState(val running: Boolean = false, val progress: RefreshProgress? = null, val heavy: Map<String, RefreshProgress> = emptyMap())

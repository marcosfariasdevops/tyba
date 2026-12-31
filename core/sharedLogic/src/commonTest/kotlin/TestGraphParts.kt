package io.gitlab.marcosfariasdev.tyba.sharedlogic

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DefaultDispatcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.StoreWrites
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedWrites
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.Copies
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerPush
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.CoroutineDispatcher

// why: these parts are internal to sharedLogic, which the `testing` module cannot see, so the graph of a sharedLogic test reads them here
internal val TestGraph.storeWrites: StoreWrites get() = get()
internal val TestGraph.feedWrites: FeedWrites get() = get()
internal val TestGraph.copies: Copies get() = get()
internal val TestGraph.trackerPush: TrackerPush get() = get()
internal val TestGraph.defaultDispatcher: CoroutineDispatcher get() = get(DefaultDispatcher)

package io.gitlab.marcosfariasdev.tyba.sharedlogic.watch

import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemRow

/** Probes whether this device can load a queued media reference with its own extensions and files; never plays or sends content. */
public interface WatchProbe {
    /** Null when this device can load [item]; otherwise why it cannot. */
    public suspend fun probe(item: ItemRow): LoadFailure?
}

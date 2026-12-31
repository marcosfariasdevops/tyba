package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

/** Work that goes through another device, which has no way out while device sync is closed. */
public interface RelayedWork {
    /** Stops it, as if it had not started, until [goOnRelayed]. */
    public suspend fun holdRelayed()

    /** Device sync is back: lets go on what has a device to go through now, and keeps the rest waiting. Called again whenever a device offers to relay, or no longer does. */
    public suspend fun goOnWhereRelayed()
    public suspend fun goOnRelayed()
}

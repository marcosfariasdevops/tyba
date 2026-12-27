package io.gitlab.marcosfariasdev.tyba.sharedlogic.item

/**
 * What every list shows on an item: watched (finished), the watch progress bar, the downloaded badge, whether its download is waiting, running or paused
 * ([downloading]), and whether its source turned out to give nothing to download ([undownloadable]).
 */
public data class ItemStatus(
    val watched: Boolean = false,
    val progress: Float? = null,
    val downloaded: Boolean = false,
    val downloading: Boolean = false,
    val undownloadable: Boolean = false,
) {
    public companion object {
        public val NONE: ItemStatus = ItemStatus()
    }
}

// why: a bar is drawn in whole percents at most, so finer steps of a playback tick must not make a new status
internal fun Float.drawn(): Float = kotlin.math.round(this * 100f) / 100f

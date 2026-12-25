package layer

import kotlinx.coroutines.flow.first

/** The rule lives above the engines, so every engine shares the same amount. */
suspend fun Torrent.shareUntil(ratio: Double, size: Long) {
    status.first { it.uploaded >= size * ratio }
    stopSharing()
}

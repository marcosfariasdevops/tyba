package io.gitlab.marcosfariasdev.tyba.ios

import io.gitlab.marcosfariasdev.tyba.sharedui.core.PairRequest
import kotlinx.coroutines.flow.MutableStateFlow

private const val SCHEME = "tyba://"
private const val PAIR = "${SCHEME}pair?"
private const val WATCH = "${SCHEME}watch?"

/** The app's links (docs/sync.md, docs/watch-together.md) on their way to the screen, which shows each once the app is unlocked. */
// why: per process, so a link that starts the app is still there when its screen is
internal class AppLinks {
    val pair = MutableStateFlow<PairRequest?>(null)
    val watch = MutableStateFlow<String?>(null)

    /** Takes [link] if it is one of the app's; one that was not [scanned] came from outside, and asks before it connects. */
    fun open(link: String, scanned: Boolean) {
        when {
            isWatchLink(link) -> watch.value = link

            // why: the pairing dialog says so when a link means nothing
            link.startsWith(SCHEME) -> pair.value = PairRequest(link, scanned)
        }
    }

    companion object {
        fun isPairLink(text: String) = text.startsWith(PAIR)
        fun isWatchLink(text: String) = text.startsWith(WATCH)
    }
}

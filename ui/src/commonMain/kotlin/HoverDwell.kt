package io.gitlab.marcosfariasdev.tyba.ui

internal const val HOVER_DWELL_MILLIS = 800L
internal const val HOVER_GRACE_MILLIS = 250L

/**
 * When a card's hover preview is open: after the pointer rests on the card for [dwellMillis], and until it has been off both the card and the preview for [graceMillis].
 * Times are caller-supplied so the rules test without a clock; [update] on every hover change and again after [waitMillis].
 */
internal class HoverDwell(private val dwellMillis: Long = HOVER_DWELL_MILLIS, private val graceMillis: Long = HOVER_GRACE_MILLIS) {
    var open = false
        private set
    private var cardSince: Long? = null
    private var idleSince: Long? = null
    private var dismissed = false

    fun update(card: Boolean, preview: Boolean, now: Long): Boolean {
        if (!card && !preview) dismissed = false
        if (!open) {
            idleSince = null
            if (card && !dismissed) {
                val since = cardSince ?: now.also { cardSince = it }
                if (now - since >= dwellMillis) open = true
            } else cardSince = null
        } else if (card || preview) {
            idleSince = null
        } else {
            val since = idleSince ?: now.also { idleSince = it }
            if (now - since >= graceMillis) { open = false; cardSince = null; idleSince = null }
        }
        return open
    }

    /** The pointer moved on the card: a closed preview starts its dwell over. */
    fun moved(now: Long) {
        if (!open && cardSince != null) cardSince = now
    }

    /** Closes at once and stays closed until the pointer has left the card and the preview. */
    fun dismiss() {
        open = false
        dismissed = true
        cardSince = null
        idleSince = null
    }

    /** How long until [update] could change its answer with no hover change; null when only a hover change can. */
    fun waitMillis(now: Long): Long? = when {
        !open -> cardSince?.let { (dwellMillis - (now - it)).coerceAtLeast(0) }
        else -> idleSince?.let { (graceMillis - (now - it)).coerceAtLeast(0) }
    }
}

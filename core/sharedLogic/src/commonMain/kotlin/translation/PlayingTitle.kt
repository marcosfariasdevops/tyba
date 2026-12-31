package io.gitlab.marcosfariasdev.tyba.sharedlogic.translation

import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PART_SEPARATOR

/** The title of what plays: as its item has it ([sent]), and as the system's own controls write it ([shown]). */
public data class PlayingTitle(public val sent: String, public val shown: String) {
    /** What to write in place of [loaded], the title the engine got for what it plays, which names the part too when the item has several; null when it is of another item. */
    public fun over(loaded: String): String? = when {
        loaded == sent -> shown
        loaded.startsWith(sent + PART_SEPARATOR) -> shown + loaded.removePrefix(sent)
        else -> null
    }
}

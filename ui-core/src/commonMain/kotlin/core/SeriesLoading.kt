package io.gitlab.marcosfariasdev.tyba.sharedui.core

import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.ShelfWalk

/** The entries a page opens on are still on their way, so it neither settles its place nor calls the list empty (docs/ui.md). */
val SeriesBody.loadingEntries: Boolean get() {
    val series = info?.series ?: return true
    val st = shelfState
    return when {
        // why: a known series opens its first section only after the first frame, so its own sections say there is something to wait for
        !shelved -> page == null && series.sections.isNotEmpty()

        st == null -> true

        else -> st.walk == ShelfWalk.WALKING || listOfNotNull(st.open, st.volumes.firstOrNull()).any { it.complete == null }
    }
}

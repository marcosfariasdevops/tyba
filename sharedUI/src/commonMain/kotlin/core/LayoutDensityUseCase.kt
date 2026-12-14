package io.gitlab.marcosfariasdev.tyba.sharedui.core

import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.densityState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import kotlinx.coroutines.flow.StateFlow

/** Each screen's layout (docs/ui.md): grid or list and the column count its View button picks, stored per screen. */
internal class LayoutDensityUseCase(private val prefs: PrefStore) {
    /** The layout [screen] shows, holding the stored one from the start, so the screen's grid is laid out once when it opens (#433). */
    fun density(screen: LayoutScreen): StateFlow<FeedDensity> = prefs.densityState(screen)

    /** Stores [density] as [screen]'s layout, the View button's pick. */
    suspend fun setDensity(screen: LayoutScreen, density: FeedDensity) = prefs.set(screen.pref, density)
}

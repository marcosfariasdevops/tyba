package io.gitlab.marcosfariasdev.tyba.sharedui.core

import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.densityState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import kotlinx.coroutines.flow.StateFlow

/**
 * Each screen's layout (docs/ui.md): grid or list and the column count its View button picks, stored per screen. The ViewModel stores a pick
 * with `prefs.set(screen.pref, density)`.
 */
internal class LayoutDensityUseCase(private val prefs: PrefStore) {
    /** The layout [screen] shows, holding the stored one from the start, so the screen's grid is laid out once when it opens (#433). */
    fun density(screen: LayoutScreen): StateFlow<FeedDensity> = prefs.densityState(screen)
}

package io.gitlab.marcosfariasdev.tyba.sharedui.tracking

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.TrackingRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

private const val STOP_AFTER_MILLIS = 5_000L

/** The saved works by series, with the entry counts Library shows, for the cards outside Library that say where the person is in one. */
internal class SavedWorksViewModel(tracking: TrackingRepository) : ViewModel() {
    val bySeries: StateFlow<Map<SubKey, TrackedWork>> = tracking.savedWorks()
        .map { saved -> saved.works.associateBy { SubKey(it.source, it.seriesId) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), emptyMap())
}

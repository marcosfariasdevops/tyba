package io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions

import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Group
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.CategoryMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.GroupRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.GroupedSubscriptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.HiddenCategoriesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedui.core.InstalledSources
import io.gitlab.marcosfariasdev.tyba.sharedui.core.InstalledSourcesUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LayoutDensityUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.group
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * What Groups draws (docs/ui.md). [grouped] and [mode] are null until loaded, so the first frame is not the empty state; [selected] is the group in the editor
 * ([NEW_GROUP] for a new one); [channelCategories] is read only while the editor is open; [deleting], [channelsOf] and [confirmDiscard] are the open dialogs.
 */
@Immutable
data class GroupsUiState(
    val grouped: GroupedSubscriptions? = null,
    val mode: CategoryMode? = null,
    val hidden: Set<String> = emptySet(),
    val channelCategories: Map<SubKey, Set<String>> = emptyMap(),
    val selected: Long? = null,
    val deleting: Group? = null,
    val channelsOf: Group? = null,
    val confirmDiscard: Boolean = false,
    val density: FeedDensity = LayoutScreen.GROUPS.default,
    /** The installed sources, for the media links' member icons. */
    val sources: InstalledSources = InstalledSources(),
)

/** What the groups and categories list changes, as plain functions (docs/ui.md); [GroupsViewModel] does it. */
class GroupsListEvents(
    /** Opens the channels of a group or category; null closes them. */
    val onShowChannels: (Group?) -> Unit,
    val onMove: (id: Long, toIndex: Int) -> Unit,
    val onSetCategoryHidden: (category: String, hide: Boolean) -> Unit,
    /** Copies a category into a group of your own; the last function gets the new group's name. */
    val onCopyCategory: (id: Long, name: String, onCopied: (String) -> Unit) -> Unit,
    val onRemoveFromCategory: (id: Long, key: SubKey) -> Unit,
)

/** The group id [GroupsUiState.selected] holds for a group not saved yet. */
const val NEW_GROUP = -1L

/**
 * The groups and categories list and the group editor's page (docs/ui.md). The group being edited and the open dialogs live in [handle], so they survive process
 * death; the editor's draft is [GroupDraft], which the screen keeps with its own saver.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class GroupsViewModel(
    private val groups: GroupRepository,
    private val prefs: PrefStore,
    layout: LayoutDensityUseCase,
    installedSources: InstalledSourcesUseCase,
    handle: SavedStateHandle,
) : ViewModel() {
    private val selected = handle.getMutableStateFlow<Long?>(SELECTED, null)
    private val deleting = handle.getMutableStateFlow<Long?>(DELETING, null)
    private val channelsOf = handle.getMutableStateFlow<Long?>(CHANNELS_OF, null)
    private val confirmDiscard = handle.getMutableStateFlow(CONFIRM_DISCARD, false)

    private val categories = selected.flatMapLatest { if (it == null) flowOf(emptyMap()) else groups.channelCategories() }

    private val dialogs = combine(selected, deleting, channelsOf, confirmDiscard) { s, d, c, q -> Dialogs(s, d, c, q) }

    private val data = combine(groups.grouped(), groups.categoryMode(), prefs.pref(HiddenCategoriesPref), categories) { grouped, mode, hidden, cats -> Data(grouped, mode, hidden, cats) }

    private val density = layout.density(LayoutScreen.GROUPS)

    private val shown = combine(density, installedSources.sources()) { d, sources -> Shown(d, sources) }

    val uiState: StateFlow<GroupsUiState> = combine(data, dialogs, shown) { d, dlg, shown ->
        val all = d.grouped
        GroupsUiState(
            all,
            d.mode,
            d.hidden,
            d.channelCategories,
            dlg.selected,
            all.userGroups.firstOrNull { it.id == dlg.deleting },
            (all.userGroups + all.categories).firstOrNull { it.id == dlg.channelsOf },
            dlg.confirmDiscard,
            shown.density,
            shown.sources,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), GroupsUiState(density = density.value))

    /** Opens the editor on group [id], or on a new one when null. */
    fun openEditor(id: Long?) {
        selected.value = id ?: NEW_GROUP
    }

    fun closeEditor() {
        selected.value = null
        confirmDiscard.value = false
    }

    /** Asks whether to drop the editor's unsaved changes. */
    fun askDiscard(ask: Boolean) {
        confirmDiscard.value = ask
    }

    fun askDelete(group: Group?) {
        deleting.value = group?.id
    }

    fun delete(group: Group) {
        deleting.value = null
        viewModelScope.launch {
            groups.delete(group.id)
            if (selected.value == group.id) closeEditor()
        }
    }

    /** Opens the channels of group or category [group]; null closes it. */
    fun showChannels(group: Group?) {
        channelsOf.value = group?.id
    }

    /** Stores the View button's pick as the Groups list's layout. */
    fun setDensity(density: FeedDensity) {
        viewModelScope.launch { prefs.set(LayoutScreen.GROUPS.pref, density) }
    }

    fun move(id: Long, toIndex: Int) {
        viewModelScope.launch { groups.move(id, toIndex) }
    }

    fun setCategoryHidden(category: String, hide: Boolean) {
        viewModelScope.launch { groups.setCategoryHidden(category, hide) }
    }

    /** Copies category [id] into a group of your own named after [name]; [onCopied] gets the new group's name. */
    fun copyCategory(id: Long, name: String, onCopied: (String) -> Unit) {
        viewModelScope.launch { onCopied(groups.copyCategoryToGroup(id, name).name) }
    }

    fun removeFromCategory(id: Long, key: SubKey) {
        viewModelScope.launch { groups.removeFromCategory(id, key) }
    }

    /** The list's changes. */
    val listEvents: GroupsListEvents = GroupsListEvents(::showChannels, ::move, ::setCategoryHidden, ::copyCategory, ::removeFromCategory)

    /** Saves [draft]; false with its error set when the library refuses it. */
    suspend fun save(draft: GroupDraft): Boolean = draft.save(groups)

    private class Data(val grouped: GroupedSubscriptions, val mode: CategoryMode, val hidden: Set<String>, val channelCategories: Map<SubKey, Set<String>>)

    private class Shown(val density: FeedDensity, val sources: InstalledSources)

    private class Dialogs(val selected: Long?, val deleting: Long?, val channelsOf: Long?, val confirmDiscard: Boolean)

    private companion object {
        const val SELECTED = "selected"
        const val DELETING = "deleting"
        const val CHANNELS_OF = "channelsOf"
        const val CONFIRM_DISCARD = "confirmDiscard"

        // why: the list keeps running through a configuration change, then stops once nothing reads it
        const val STOP_AFTER_MILLIS = 5_000L
    }
}

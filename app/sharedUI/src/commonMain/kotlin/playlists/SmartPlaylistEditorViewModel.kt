package io.gitlab.marcosfariasdev.tyba.sharedui.playlists

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Playlist
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.errorText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.GroupRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.playlists.PlaylistRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.playlists.SmartChannel
import io.gitlab.marcosfariasdev.tyba.sharedlogic.playlists.SmartRules
import io.gitlab.marcosfariasdev.tyba.sharedlogic.playlists.TitleCondition
import io.gitlab.marcosfariasdev.tyba.sharedlogic.playlists.TitleOp
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * What the smart playlist editor starts from: the playlist it edits, or null for a new one. The destination hands it to Koin as a parameter.
 */
// why: public, so the platform modules' Koin checks can name it as the parameter the destination passes
data class SmartEditorStart(val playlist: Playlist?)

/** One title condition of the draft. */
internal data class TitleDraft(val op: TitleOp, val text: String, val negate: Boolean)

/** What the editor draws besides its text fields: [subscriptions] is null until the channels load. */
@Immutable
internal data class SmartEditorUiState(
    val subscriptions: List<Subscription>? = null,
    val allChannels: Boolean = true,
    val channels: Set<SmartChannel> = emptySet(),
    val types: Set<ContentType> = emptySet(),
    val error: String? = null,
    val confirmDiscard: Boolean = false,
)

/**
 * The smart playlist editor's draft over [playlists] and [groups] (docs/ui.md), started from [start]. The draft lives in [handle], so it survives process
 * death; the text fields are Compose state, which the ViewModel writes through to the handle.
 */
internal class SmartPlaylistEditorViewModel(private val playlists: PlaylistRepository, groups: GroupRepository, private val handle: SavedStateHandle, start: SmartEditorStart) : ViewModel() {
    private val playlist = start.playlist
    private val startRules = playlist?.rules ?: SmartRules()
    private val startName = playlist?.name.orEmpty()

    /** The playlist's name. */
    // why: a text field must read its text synchronously, so the fields read Compose state; a StateFlow collected in the UI would lag a keystroke and move the cursor
    var name: String by mutableStateOf(handle[NAME] ?: startName)
        private set

    var minMinutes: String by mutableStateOf(handle[MIN] ?: minutes(startRules.minDurationSeconds))
        private set

    var maxMinutes: String by mutableStateOf(handle[MAX] ?: minutes(startRules.maxDurationSeconds))
        private set

    val title = mutableStateListOf<TitleDraft>().apply {
        val saved = handle.get<ArrayList<String>>(TITLES)
        addAll(saved?.map(::decodeTitle) ?: startRules.title.map { TitleDraft(it.op, it.text, it.negate) })
    }

    private val allChannels = handle.getMutableStateFlow(ALL_CHANNELS, startRules.channels.isEmpty())
    private val channels = handle.getMutableStateFlow(CHANNELS, ArrayList(startRules.channels.map(::encodeChannel)))
    private val types = handle.getMutableStateFlow(TYPES, ArrayList(startRules.types.map { it.name }))
    private val discarding = handle.getMutableStateFlow(DISCARD, false)
    private val error = MutableStateFlow<String?>(null)

    private val choices = combine(allChannels, channels, types) { all, picked, kinds -> Triple(all, picked.map(::decodeChannel).toSet(), kinds.map(ContentType::valueOf).toSet()) }

    val uiState: StateFlow<SmartEditorUiState> = combine(groups.grouped().map { it.subscriptions }, choices, error, discarding) { subs, (all, picked, kinds), message, discard ->
        SmartEditorUiState(subs, all, picked, kinds, message, discard)
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS),
        // why: the first frame already shows what the handle restored, before the channels load
        SmartEditorUiState(
            allChannels = allChannels.value,
            channels = channels.value.map(::decodeChannel).toSet(),
            types = types.value.map(ContentType::valueOf).toSet(),
            confirmDiscard = discarding.value,
        ),
    )

    private fun rules() = SmartRules(
        channels = if (allChannels.value) emptySet() else channels.value.map(::decodeChannel).toSet(),
        types = types.value.map(ContentType::valueOf).toSet(),
        title = title.map { TitleCondition(it.op, it.text.trim(), it.negate) },
        minDurationSeconds = minMinutes.trim().toLongOrNull()?.times(SECONDS_PER_MINUTE),
        maxDurationSeconds = maxMinutes.trim().toLongOrNull()?.times(SECONDS_PER_MINUTE),
    )

    /** Whether the draft differs from what the editor started with, so leaving asks first. */
    val dirty: Boolean get() = name != startName || rules() != startRules

    fun rename(text: String) {
        name = text
        handle[NAME] = text
        error.value = null
    }

    /** Keeps the digits of [text]. */
    fun setMin(text: String) {
        minMinutes = text.filter(Char::isDigit)
        handle[MIN] = minMinutes
        error.value = null
    }

    fun setMax(text: String) {
        maxMinutes = text.filter(Char::isDigit)
        handle[MAX] = maxMinutes
        error.value = null
    }

    fun addTitle() {
        title += TitleDraft(TitleOp.CONTAINS, "", false)
        saveTitles()
    }

    fun removeTitle(index: Int) {
        title.removeAt(index)
        error.value = null
        saveTitles()
    }

    fun editTitle(index: Int, change: (TitleDraft) -> TitleDraft) {
        title[index] = change(title[index])
        saveTitles()
    }

    fun toggleType(type: ContentType) {
        val on = types.value
        types.value = ArrayList(if (type.name in on) on - type.name else on + type.name)
    }

    fun setAllChannels(all: Boolean) {
        allChannels.value = all
    }

    fun toggleChannel(channel: SmartChannel) {
        val key = encodeChannel(channel)
        val on = channels.value
        // why: an ArrayList, the list type a saved state takes on every platform
        channels.value = ArrayList(if (key in on) on - key else on + key)
    }

    fun confirmDiscard(show: Boolean) {
        discarding.value = show
    }

    /** Creates the playlist, or saves the edit; [onDone] gets its id. A draft the rules refuse shows as [SmartEditorUiState.error]. */
    fun save(onDone: (Long) -> Unit) {
        viewModelScope.launch {
            try {
                val id = if (playlist == null) {
                    playlists.createSmartPlaylist(name, rules())
                } else {
                    if (name.trim() != playlist.name) playlists.renamePlaylist(playlist.id, name)
                    playlists.setSmartRules(playlist.id, rules())
                    playlist.id
                }
                onDone(id)
            } catch (e: IllegalArgumentException) {
                error.value = e.errorText()
            }
        }
    }

    private fun saveTitles() {
        error.value = null
        // why: an ArrayList, the list type a saved state takes on every platform
        handle[TITLES] = ArrayList(title.map(::encodeTitle))
    }

    private companion object {
        const val NAME = "name"
        const val MIN = "min"
        const val MAX = "max"
        const val TITLES = "titles"
        const val ALL_CHANNELS = "all-channels"
        const val CHANNELS = "channels"
        const val TYPES = "types"
        const val DISCARD = "discard"
        const val SECONDS_PER_MINUTE = 60L
        const val SEPARATOR = '|'
        const val TITLE_PARTS = 3

        // why: the editor lives while the page is open, then stops reading the channels
        const val STOP_AFTER_MILLIS = 5_000L

        fun minutes(seconds: Long?): String = seconds?.let { (it / SECONDS_PER_MINUTE).toString() }.orEmpty()

        // why: a saved state holds strings; the text comes last in a title, so it may hold the separator
        fun encodeTitle(t: TitleDraft): String = "${t.op.name}$SEPARATOR${if (t.negate) 1 else 0}$SEPARATOR${t.text}"

        fun decodeTitle(s: String): TitleDraft {
            val parts = s.split(SEPARATOR, limit = TITLE_PARTS)
            return TitleDraft(TitleOp.valueOf(parts[0]), parts[2], parts[1] == "1")
        }

        // why: a source name holds no separator, so the channel id is everything after the first one
        fun encodeChannel(c: SmartChannel): String = "${c.source}$SEPARATOR${c.creatorId}"

        fun decodeChannel(s: String): SmartChannel = SmartChannel(s.substringBefore(SEPARATOR), s.substringAfter(SEPARATOR))
    }
}
